package com.example.game

import android.annotation.SuppressLint
import android.graphics.Rect
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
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

    fun contains(x: Float, y: Float, pad: Float = 0.025f): Boolean =
        x in (left - pad)..(right + pad) && y in (top - pad)..(bottom + pad)
}

data class DetectedWorldTarget(
    val id: String,
    val isPerson: Boolean,
    val label: String,
    val headRect: NormRect?,
    val bodyRect: NormRect,
    val skeletonSegments: List<Pair<NormPoint, NormPoint>> = emptyList()
)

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
 * Offline on-device CameraX analyzer combining:
 * 1) ML Kit Pose Detection (full human silhouette, skeleton, distinct HEAD & BODY hitboxes)
 * 2) ML Kit Object Detection (real-world objects with upper/lower target zones)
 *
 * Requires zero internet, zero API keys, and zero Firebase setup.
 */
class LiveVisionDetector(
    private val onTargetsUpdated: (List<DetectedWorldTarget>) -> Unit
) : ImageAnalysis.Analyzer {

    private val poseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )

    private val isProcessing = AtomicBoolean(false)
    private val viewportWidthRef = AtomicInteger(1)
    private val viewportHeightRef = AtomicInteger(1)
    private val lastFrameMs = AtomicReference(0L)
    private var frameCounter = 0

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
        // Keep ~15 FPS vision processing to stay silky smooth and cool on mid-range phones
        if (now - lastFrameMs.get() < 65L || !isProcessing.compareAndSet(false, true)) {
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
        frameCounter++

        val runPoseFirst = true
        if (runPoseFirst) {
            poseDetector.process(inputImage)
                .addOnSuccessListener { pose ->
                    val personTarget = buildPersonTarget(pose, uprightW, uprightH, viewW, viewH)
                    if (personTarget != null && frameCounter % 3 != 0) {
                        onTargetsUpdated(listOf(personTarget))
                        isProcessing.set(false)
                        imageProxy.close()
                    } else {
                        objectDetector.process(inputImage)
                            .addOnSuccessListener { objects ->
                                val objTargets = objects.mapIndexedNotNull { idx, obj ->
                                    val label = obj.labels.firstOrNull()?.text?.uppercase() ?: "OBJECT"
                                    buildObjectTarget(
                                        id = "obj_${obj.trackingId ?: idx}",
                                        box = obj.boundingBox,
                                        label = label,
                                        uprightW = uprightW,
                                        uprightH = uprightH,
                                        viewW = viewW,
                                        viewH = viewH
                                    )
                                }
                                val combined = buildList {
                                    if (personTarget != null) add(personTarget)
                                    // Avoid duplicating a huge object box directly overlapping the detected person
                                    for (ot in objTargets) {
                                        val overlapsPerson = personTarget != null &&
                                            rectOverlapRatio(ot.bodyRect, personTarget.bodyRect) > 0.55f
                                        if (!overlapsPerson) add(ot)
                                    }
                                }.take(4)
                                onTargetsUpdated(combined)
                            }
                            .addOnFailureListener { e ->
                                Log.w("LiveVision", "Object detection failed: ${e.message}")
                                onTargetsUpdated(listOfNotNull(personTarget))
                            }
                            .addOnCompleteListener {
                                isProcessing.set(false)
                                imageProxy.close()
                            }
                    }
                }
                .addOnFailureListener { e ->
                    Log.w("LiveVision", "Pose detection failed: ${e.message}")
                    isProcessing.set(false)
                    imageProxy.close()
                }
        }
    }

    private fun buildPersonTarget(
        pose: Pose,
        imgW: Int,
        imgH: Int,
        viewW: Float,
        viewH: Float
    ): DetectedWorldTarget? {
        val visible = pose.allPoseLandmarks.filter { it.inFrameLikelihood >= 0.45f }
        if (visible.size < 4) return null

        fun mapPt(lm: PoseLandmark?): NormPoint? {
            if (lm == null || lm.inFrameLikelihood < 0.40f) return null
            return mapImageToViewNormalized(lm.position.x, lm.position.y, imgW, imgH, viewW, viewH)
        }

        val nose = mapPt(pose.getPoseLandmark(PoseLandmark.NOSE))
        val lEye = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_EYE))
        val rEye = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_EYE))
        val lEar = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_EAR))
        val rEar = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_EAR))
        val lShoulder = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER))
        val rShoulder = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER))
        val lElbow = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_ELBOW))
        val rElbow = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_ELBOW))
        val lWrist = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_WRIST))
        val rWrist = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_WRIST))
        val lHip = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_HIP))
        val rHip = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_HIP))
        val lKnee = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_KNEE))
        val rKnee = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_KNEE))
        val lAnkle = mapPt(pose.getPoseLandmark(PoseLandmark.LEFT_ANKLE))
        val rAnkle = mapPt(pose.getPoseLandmark(PoseLandmark.RIGHT_ANKLE))

        // Build precise HEAD hitbox
        val headPts = listOfNotNull(nose, lEye, rEye, lEar, rEar)
        val shoulderSpan = if (lShoulder != null && rShoulder != null) {
            abs(lShoulder.x - rShoulder.x).coerceIn(0.08f, 0.45f)
        } else 0.16f

        val headRect = if (headPts.isNotEmpty()) {
            val hcx = headPts.map { it.x }.average().toFloat()
            val hcy = headPts.map { it.y }.average().toFloat()
            val hw = max(shoulderSpan * 0.62f, (headPts.maxOf { it.x } - headPts.minOf { it.x }) * 1.6f)
                .coerceIn(0.08f, 0.34f)
            val hh = (hw * 1.15f).coerceIn(0.08f, 0.30f)
            NormRect(
                left = (hcx - hw / 2f).coerceIn(0f, 1f),
                top = (hcy - hh * 0.56f).coerceIn(0f, 1f),
                right = (hcx + hw / 2f).coerceIn(0f, 1f),
                bottom = (hcy + hh * 0.44f).coerceIn(0f, 1f)
            )
        } else null

        // Build full BODY hitbox covering shoulders down through detected torso/legs
        val allPts = visible.map { mapImageToViewNormalized(it.position.x, it.position.y, imgW, imgH, viewW, viewH) }
        val rawLeft = allPts.minOf { it.x }
        val rawRight = allPts.maxOf { it.x }
        val rawTop = allPts.minOf { it.y }
        val rawBottom = allPts.maxOf { it.y }

        val padX = ((rawRight - rawLeft) * 0.12f).coerceIn(0.02f, 0.06f)
        val bodyTop = (headRect?.bottom ?: rawTop).coerceAtMost(rawBottom - 0.05f)
        val bodyRect = NormRect(
            left = (rawLeft - padX).coerceIn(0f, 1f),
            top = bodyTop.coerceIn(0f, 1f),
            right = (rawRight + padX).coerceIn(0f, 1f),
            bottom = (rawBottom + 0.03f).coerceIn(0f, 1f)
        )
        if (bodyRect.width < 0.05f || (bodyRect.bottom - (headRect?.top ?: rawTop)) < 0.10f) return null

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

        return DetectedWorldTarget(
            id = "person_primary",
            isPerson = true,
            label = "TARGET LOCKED",
            headRect = headRect,
            bodyRect = bodyRect,
            skeletonSegments = segments
        )
    }

    private fun buildObjectTarget(
        id: String,
        box: Rect,
        label: String,
        uprightW: Int,
        uprightH: Int,
        viewW: Float,
        viewH: Float
    ): DetectedWorldTarget? {
        val tl = mapImageToViewNormalized(box.left.toFloat(), box.top.toFloat(), uprightW, uprightH, viewW, viewH)
        val br = mapImageToViewNormalized(box.right.toFloat(), box.bottom.toFloat(), uprightW, uprightH, viewW, viewH)
        val left = min(tl.x, br.x).coerceIn(0f, 1f)
        val right = max(tl.x, br.x).coerceIn(0f, 1f)
        val top = min(tl.y, br.y).coerceIn(0f, 1f)
        val bottom = max(tl.y, br.y).coerceIn(0f, 1f)
        val w = right - left
        val h = bottom - top
        if (w < 0.08f || h < 0.08f || (w > 0.92f && h > 0.92f)) return null

        // For real-world objects, top 24% acts as critical/head zone (50 dmg), lower 76% as body zone (20 dmg)
        val splitY = (top + h * 0.24f).coerceIn(top, bottom)
        return DetectedWorldTarget(
            id = id,
            isPerson = false,
            label = label,
            headRect = NormRect(left, top, right, splitY),
            bodyRect = NormRect(left, splitY, right, bottom)
        )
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
        return NormPoint(vx.coerceIn(0f, 1f), vy.coerceIn(0f, 1f))
    }

    private fun rectOverlapRatio(a: NormRect, b: NormRect): Float {
        val ix = (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
        val iy = (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)
        val inter = ix * iy
        val areaA = (a.width * a.height).coerceAtLeast(0.0001f)
        return inter / areaA
    }

    fun close() {
        closed = true
        try {
            poseDetector.close()
        } catch (_: Exception) {
        }
        try {
            objectDetector.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        fun classifyHit(
            targets: List<DetectedWorldTarget>,
            normX: Float,
            normY: Float
        ): WorldHitResult? {
            // Check HEAD / CRITICAL zones first so headshots always take priority
            for (t in targets) {
                val head = t.headRect
                if (head != null && head.contains(normX, normY, pad = 0.03f)) {
                    return WorldHitResult(t, WorldHitZone.HEAD)
                }
            }
            for (t in targets) {
                if (t.bodyRect.contains(normX, normY, pad = 0.025f)) {
                    return WorldHitResult(t, WorldHitZone.BODY)
                }
            }
            return null
        }
    }
}
