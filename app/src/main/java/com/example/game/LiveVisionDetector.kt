package com.example.game

import android.annotation.SuppressLint
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class NormPoint(val x: Float, val y: Float)

data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    fun contains(x: Float, y: Float, pad: Float = 0.01f): Boolean =
        x in (left - pad)..(right + pad) && y in (top - pad)..(bottom + pad)
}

data class DetectedWorldTarget(
    val id: String,
    val isPerson: Boolean,
    val label: String,
    val headRect: NormRect?,
    val bodyRect: NormRect,
    val torsoPolygon: List<NormPoint> = emptyList(),
    val skeletonSegments: List<Pair<NormPoint, NormPoint>> = emptyList(),
    val limbHitRadius: Float = 0.036f
) {
    /** Tight ellipse check against the detected human head silhouette (no sloppy wall hits). */
    fun containsHead(x: Float, y: Float): Boolean {
        val h = headRect ?: return false
        val rx = (h.width * 0.52f).coerceAtLeast(0.025f)
        val ry = (h.height * 0.54f).coerceAtLeast(0.025f)
        val dx = (x - h.centerX) / rx
        val dy = (y - h.centerY) / ry
        return (dx * dx + dy * dy) <= 1.05f
    }

    /** Strict human body check: shot must land on the torso polygon OR a tracked limb segment. */
    fun containsBody(x: Float, y: Float): Boolean {
        if (torsoPolygon.size >= 3 && pointInPolygon(x, y, torsoPolygon)) {
            return true
        }
        val r = limbHitRadius
        for ((a, b) in skeletonSegments) {
            if (distanceToSegment(x, y, a.x, a.y, b.x, b.y) <= r) {
                return true
            }
        }
        return false
    }
}

enum class WorldHitZone(val damage: Int, val label: String) {
    NONE(0, ""),
    BODY(20, "BODY"),
    HEAD(50, "HEADSHOT")
}

data class WorldHitResult(
    val target: DetectedWorldTarget,
    val zone: WorldHitZone
)

/**
 * Offline on-device CameraX analyzer strictly for human body detection via ML Kit Pose Detection.
 *
 * Background objects (chairs, tables, walls, bags, etc.) are intentionally ignored so shooting
 * anything other than a detected player's head, torso, or limbs never counts as a hit.
 */
class LiveVisionDetector(
    private val onTargetsUpdated: (List<DetectedWorldTarget>) -> Unit
) : ImageAnalysis.Analyzer {

    private val poseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val isProcessing = AtomicBoolean(false)
    private val viewportWidthRef = AtomicInteger(1)
    private val viewportHeightRef = AtomicInteger(1)
    private val lastFrameMs = AtomicReference(0L)
    private var lastPersonTarget: DetectedWorldTarget? = null
    private var lastPersonSeenMs: Long = 0L

    @Volatile
    private var closed = false

    fun updateViewportSize(widthPx: Int, heightPx: Int) {
        if (widthPx > 0 && heightPx > 0) {
            viewportWidthRef.set(widthPx)
            viewportHeightRef.set(heightPx)
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        if (closed) {
            imageProxy.close()
            return
        }
        val now = System.currentTimeMillis()
        // ~16 FPS smooth human tracking with low battery/heat footprint
        if (now - lastFrameMs.get() < 60L || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }

        lastFrameMs.set(now)
        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val uprightH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
        val viewW = viewportWidthRef.get().toFloat()
        val viewH = viewportHeightRef.get().toFloat()
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        poseDetector.process(inputImage)
            .addOnSuccessListener { pose ->
                val detected = buildStrictPersonTarget(pose, uprightW, uprightH, viewW, viewH)
                val ts = System.currentTimeMillis()
                if (detected != null) {
                    lastPersonTarget = detected
                    lastPersonSeenMs = ts
                    onTargetsUpdated(listOf(detected))
                } else {
                    // Brief 160ms anti-flicker hold; clears immediately when person leaves frame
                    val recent = lastPersonTarget
                    if (recent != null && (ts - lastPersonSeenMs) <= 160L) {
                        onTargetsUpdated(listOf(recent))
                    } else {
                        lastPersonTarget = null
                        onTargetsUpdated(emptyList())
                    }
                }
            }
            .addOnFailureListener { e ->
                Log.w("LiveVision", "Pose detection failed: ${e.message}")
            }
            .addOnCompleteListener {
                isProcessing.set(false)
                imageProxy.close()
            }
    }

    private fun buildStrictPersonTarget(
        pose: Pose,
        imgW: Int,
        imgH: Int,
        viewW: Float,
        viewH: Float
    ): DetectedWorldTarget? {
        // Strict confidence threshold prevents hallucinating human bodies on chairs/curtains/walls
        val confidentLandmarks = pose.allPoseLandmarks.filter { it.inFrameLikelihood >= 0.62f }
        if (confidentLandmarks.size < 6) return null

        fun mapPt(lm: PoseLandmark?, minConfidence: Float = 0.58f): NormPoint? {
            if (lm == null || lm.inFrameLikelihood < minConfidence) return null
            val raw = mapImageToViewNormalized(lm.position.x, lm.position.y, imgW, imgH, viewW, viewH)
            return if (raw.x in -0.05f..1.05f && raw.y in -0.05f..1.05f) {
                NormPoint(raw.x.coerceIn(0f, 1f), raw.y.coerceIn(0f, 1f))
            } else {
                null
            }
        }

        val nose = mapPt(pose.getPoseLandmark(PoseLandmark.NOSE), 0.62f)
        val lEye = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_EYE), 0.60f)
        val rEye = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_EYE), 0.60f)
        val lEar = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_EAR), 0.58f)
        val rEar = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_EAR), 0.58f)
        val lShoulder = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER), 0.58f)
        val rShoulder = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER), 0.58f)
        val lElbow = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_ELBOW), 0.58f)
        val rElbow = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_ELBOW), 0.58f)
        val lWrist = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_WRIST), 0.58f)
        val rWrist = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_WRIST), 0.58f)
        val lHip = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_HIP), 0.58f)
        val rHip = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_HIP), 0.58f)
        val lKnee = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_KNEE), 0.58f)
        val rKnee = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_KNEE), 0.58f)
        val lAnkle = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_ANKLE), 0.58f)
        val rAnkle = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_ANKLE), 0.58f)

        val headPts = listOfNotNull(nose, lEye, rEye, lEar, rEar)
        val hasBothShoulders = lShoulder != null && rShoulder != null
        val hasTorsoAnchor = (lHip != null || rHip != null)
        // Must have recognizable human shoulder/torso anatomy (rejects random background objects)
        val validHumanAnatomy = hasBothShoulders ||
            ((lShoulder != null || rShoulder != null) && hasTorsoAnchor && headPts.isNotEmpty())
        if (!validHumanAnatomy) return null

        val shoulderSpan = if (lShoulder != null && rShoulder != null) {
            hypot(lShoulder.x - rShoulder.x, lShoulder.y - rShoulder.y)
        } else {
            0.16f
        }
        if (hasBothShoulders && (shoulderSpan < 0.055f || shoulderSpan > 0.72f)) return null

        // Build tight HEADSHOT oval/rect strictly around face landmarks
        val headRect = if (headPts.isNotEmpty()) {
            val hcx = headPts.map { it.x }.average().toFloat()
            val hcy = headPts.map { it.y }.average().toFloat()
            val faceSpreadX = (headPts.maxOf { it.x } - headPts.minOf { it.x })
            val hw = max(shoulderSpan * 0.52f, faceSpreadX * 1.42f).coerceIn(0.06f, 0.28f)
            val hh = (hw * 1.18f).coerceIn(0.065f, 0.26f)
            NormRect(
                left = (hcx - hw / 2f).coerceIn(0f, 1f),
                top = (hcy - hh * 0.58f).coerceIn(0f, 1f),
                right = (hcx + hw / 2f).coerceIn(0f, 1f),
                bottom = (hcy + hh * 0.42f).coerceIn(0f, 1f)
            )
        } else null

        // Build tight TORSO quadrilateral strictly tracing shoulders -> hips (no wide empty wall box!)
        val torsoPolygon = buildTorsoPolygon(lShoulder, rShoulder, lHip, rHip, shoulderSpan)
        val allPts = confidentLandmarks.map {
            mapImageToViewNormalized(it.position.x, it.position.y, imgW, imgH, viewW, viewH)
        }.map { NormPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }

        val minX = allPts.minOf { it.x }
        val maxX = allPts.maxOf { it.x }
        val minY = min(headRect?.top ?: allPts.minOf { it.y }, allPts.minOf { it.y })
        val maxY = allPts.maxOf { it.y }

        // Sanity filter for tiny distant noise
        if ((maxX - minX) < 0.065f || (maxY - minY) < 0.16f) return null

        val bodyTop = (torsoPolygon.minOfOrNull { it.y } ?: headRect?.bottom ?: minY).coerceIn(0f, 1f)
        val bodyBottom = max(torsoPolygon.maxOfOrNull { it.y } ?: maxY, maxY).coerceIn(bodyTop, 1f)
        val bodyLeft = min(torsoPolygon.minOfOrNull { it.x } ?: minX, minX).coerceIn(0f, 1f)
        val bodyRight = max(torsoPolygon.maxOfOrNull { it.x } ?: maxX, maxX).coerceIn(bodyLeft, 1f)

        val bodyRect = NormRect(bodyLeft, bodyTop, bodyRight, bodyBottom)

        val segments = buildList {
            fun connect(a: NormPoint?, b: NormPoint?) {
                if (a != null && b != null) add(a to b)
            }
            connect(lShoulder, rShoulder)
            connect(lShoulder, lElbow)
            connect(lElbow, lWrist)
            connect(rShoulder, rElbow)
            connect(rElbow, rWrist)
            connect(lShoulder, lHip)
            connect(rShoulder, rHip)
            connect(lHip, rHip)
            connect(lHip, lKnee)
            connect(lKnee, lAnkle)
            connect(rHip, rKnee)
            connect(rKnee, rAnkle)
            if (lShoulder != null && rShoulder != null && nose != null) {
                val neck = NormPoint((lShoulder.x + rShoulder.x) / 2f, (lShoulder.y + rShoulder.y) / 2f)
                add(nose to neck)
            }
        }

        val limbRadius = (shoulderSpan * 0.21f).coerceIn(0.025f, 0.048f)

        return DetectedWorldTarget(
            id = "person_primary",
            isPerson = true,
            label = "PLAYER LOCKED",
            headRect = headRect,
            bodyRect = bodyRect,
            torsoPolygon = torsoPolygon,
            skeletonSegments = segments,
            limbHitRadius = limbRadius
        )
    }

    private fun buildTorsoPolygon(
        lShoulder: NormPoint?,
        rShoulder: NormPoint?,
        lHip: NormPoint?,
        rHip: NormPoint?,
        shoulderSpan: Float
    ): List<NormPoint> {
        val marginX = (shoulderSpan * 0.08f).coerceIn(0.008f, 0.025f)
        return when {
            lShoulder != null && rShoulder != null && lHip != null && rHip != null -> {
                val leftTop = if (lShoulder.x <= rShoulder.x) lShoulder else rShoulder
                val rightTop = if (lShoulder.x <= rShoulder.x) rShoulder else lShoulder
                val leftBot = if (lHip.x <= rHip.x) lHip else rHip
                val rightBot = if (lHip.x <= rHip.x) rHip else lHip
                listOf(
                    NormPoint((leftTop.x - marginX).coerceIn(0f, 1f), leftTop.y.coerceIn(0f, 1f)),
                    NormPoint((rightTop.x + marginX).coerceIn(0f, 1f), rightTop.y.coerceIn(0f, 1f)),
                    NormPoint((rightBot.x + marginX).coerceIn(0f, 1f), (rightBot.y + 0.015f).coerceIn(0f, 1f)),
                    NormPoint((leftBot.x - marginX).coerceIn(0f, 1f), (leftBot.y + 0.015f).coerceIn(0f, 1f))
                )
            }
            lShoulder != null && rShoulder != null -> {
                // Waist-up portrait framing: extend downward tightly from both shoulders
                val leftTop = if (lShoulder.x <= rShoulder.x) lShoulder else rShoulder
                val rightTop = if (lShoulder.x <= rShoulder.x) rShoulder else lShoulder
                val estimatedTorsoH = (shoulderSpan * 1.45f).coerceIn(0.18f, 0.55f)
                val bottomY = (max(leftTop.y, rightTop.y) + estimatedTorsoH).coerceIn(0f, 1f)
                listOf(
                    NormPoint((leftTop.x - marginX).coerceIn(0f, 1f), leftTop.y.coerceIn(0f, 1f)),
                    NormPoint((rightTop.x + marginX).coerceIn(0f, 1f), rightTop.y.coerceIn(0f, 1f)),
                    NormPoint((rightTop.x + marginX * 0.5f).coerceIn(0f, 1f), bottomY),
                    NormPoint((leftTop.x - marginX * 0.5f).coerceIn(0f, 1f), bottomY)
                )
            }
            else -> {
                val topAnchor = lShoulder ?: rShoulder ?: return emptyList()
                val botAnchor = lHip ?: rHip ?: return emptyList()
                val halfW = (shoulderSpan * 0.42f).coerceIn(0.05f, 0.14f)
                val topY = min(topAnchor.y, botAnchor.y).coerceIn(0f, 1f)
                val botY = max(topAnchor.y, botAnchor.y).coerceIn(topY, 1f)
                val cx = (topAnchor.x + botAnchor.x) / 2f
                listOf(
                    NormPoint((cx - halfW).coerceIn(0f, 1f), topY),
                    NormPoint((cx + halfW).coerceIn(0f, 1f), topY),
                    NormPoint((cx + halfW).coerceIn(0f, 1f), botY),
                    NormPoint((cx - halfW).coerceIn(0f, 1f), botY)
                )
            }
        }
    }

    /**
     * Maps camera-frame pixels to normalized 0..1 coordinates matching PreviewView.ScaleType.FILL_CENTER.
     */
    private fun mapImageToViewNormalized(
        px: Float,
        py: Float,
        imgW: Int,
        imgH: Int,
        viewW: Float,
        viewH: Float
    ): NormPoint {
        if (imgW <= 0 || imgH <= 0 || viewW <= 0f || viewH <= 0f) {
            return NormPoint(0.5f, 0.5f)
        }
        val scale = max(viewW / imgW.toFloat(), viewH / imgH.toFloat())
        val scaledW = imgW * scale
        val scaledH = imgH * scale
        val offsetX = (scaledW - viewW) / 2f
        val offsetY = (scaledH - viewH) / 2f
        val vx = (px * scale - offsetX) / viewW
        val vy = (py * scale - offsetY) / viewH
        return NormPoint(vx, vy)
    }

    fun close() {
        closed = true
        try {
            poseDetector.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        /**
         * Classifies a shot strictly against verified human HEAD (50 dmg) and torso/limb BODY (20 dmg) zones.
         * Firing at empty air or surrounding background objects always returns null (miss).
         */
        fun classifyHit(
            targets: List<DetectedWorldTarget>,
            normX: Float,
            normY: Float
        ): WorldHitResult? {
            val humans = targets.filter { it.isPerson }
            // Check HEAD first so headshots always take priority
            for (t in humans) {
                if (t.containsHead(normX, normY)) {
                    return WorldHitResult(t, WorldHitZone.HEAD)
                }
            }
            for (t in humans) {
                if (t.containsBody(normX, normY)) {
                    return WorldHitResult(t, WorldHitZone.BODY)
                }
            }
            return null
        }
    }
}

private fun pointInPolygon(x: Float, y: Float, poly: List<NormPoint>): Boolean {
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
        val xi = poly[i].x
        val yi = poly[i].y
        val xj = poly[j].x
        val yj = poly[j].y
        val intersects = ((yi > y) != (yj > y)) &&
            (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + xi)
        if (intersects) inside = !inside
        j = i
    }
    return inside
}

private fun distanceToSegment(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float
): Float {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    if (lenSq <= 1e-6f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
    val cx = ax + t * abx
    val cy = ay + t * aby
    return hypot(px - cx, py - cy)
}
