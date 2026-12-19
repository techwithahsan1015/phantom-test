package com.example.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal data class MuzzleSmokePuff(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val startRadius: Float,
    val maxRadius: Float,
    var age: Float = 0f,
    val maxAge: Float,
    val peakAlpha: Float,
    val drag: Float,
    val buoyancy: Float,
    val curlFreq: Float,
    val curlAmp: Float,
    val phase: Float,
    val baseColor: Color,
    val flashTintStrength: Float,
    val isBackgroundLayer: Boolean
)

internal data class MuzzleSpark(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var age: Float = 0f,
    val maxAge: Float,
    val drag: Float,
    val gravity: Float,
    val strokePx: Float,
    val tailScale: Float,
    val startColor: Color,
    val endColor: Color
)

internal data class MuzzleShockBurst(
    val origin: Offset,
    val forward: Offset,
    val right: Offset,
    val scale: Float,
    var age: Float = 0f,
    val maxAge: Float,
    val forwardLen: Float,
    val sideLen: Float,
    val leftJetLen: Float,
    val rightJetLen: Float,
    val skew: Float,
    val flareAnglesRad: List<Float>,
    val flareLengths: List<Float>
)

internal class MuzzleParticleEngine {
    val smokePuffs = mutableListOf<MuzzleSmokePuff>()
    val sparks = mutableListOf<MuzzleSpark>()
    val bursts = mutableListOf<MuzzleShockBurst>()

    var barrelHeat: Float = 0f
        private set
    private var wispTimer: Float = 0f
    private var clock: Float = 0f
    private val rng = Random(System.nanoTime())

    val hasActiveEffects: Boolean
        get() = smokePuffs.isNotEmpty() || sparks.isNotEmpty() || bursts.isNotEmpty() || barrelHeat > 0.04f

    fun emitShot(
        origin: Offset,
        forward: Offset,
        right: Offset,
        scale: Float,
        density: Float,
        flashScale: Float = 1f,
        smokeScale: Float = 1f
    ) {
        val px = density * scale
        val fPx = px * flashScale
        val sPx = px * smokeScale
        barrelHeat = (barrelHeat + 0.45f * flashScale).coerceAtMost(1f)

        // 1. Keep burst list bounded for steady 60+ FPS during rapid fire
        if (bursts.size >= 4) bursts.removeAt(0)

        val flareCount = 7
        val flareAngles = ArrayList<Float>(flareCount)
        val flareLengths = ArrayList<Float>(flareCount)
        for (i in 0 until flareCount) {
            val spread = if (i == 0) {
                rngBetween(-6f, 6f)
            } else {
                rngBetween(-68f, 68f)
            }
            flareAngles.add(spread * (PI / 180.0).toFloat())
            val baseLen = when (i) {
                0 -> rngBetween(68f, 96f)
                1, 2 -> rngBetween(42f, 66f)
                else -> rngBetween(24f, 44f)
            }
            flareLengths.add(baseLen * fPx)
        }

        bursts.add(
            MuzzleShockBurst(
                origin = origin,
                forward = forward,
                right = right,
                scale = scale * flashScale,
                maxAge = rngBetween(0.095f, 0.135f),
                forwardLen = rngBetween(68f, 94f) * fPx,
                sideLen = rngBetween(20f, 30f) * fPx,
                leftJetLen = rngBetween(48f, 70f) * fPx,
                rightJetLen = rngBetween(48f, 70f) * fPx,
                skew = rngBetween(-0.18f, 0.18f),
                flareAnglesRad = flareAngles,
                flareLengths = flareLengths
            )
        )

        // 2. Incandescent streaked spark particles (forward cone + side compensator vents)
        val sparkCount = (18 * flashScale).toInt().coerceIn(12, 30)
        for (i in 0 until sparkCount) {
            val isSideVent = i >= 13
            val dir = if (isSideVent) {
                val side = if (i % 2 == 0) 1f else -1f
                val ventAngle = rngBetween(-26f, 18f) * (PI / 180.0).toFloat()
                rotateDir(Offset(right.x * side, right.y * side), ventAngle)
            } else {
                val coneAngle = rngBetween(-38f, 38f) * (PI / 180.0).toFloat()
                rotateDir(forward, coneAngle)
            }
            val speed = if (isSideVent) {
                rngBetween(260f, 560f) * px
            } else {
                rngBetween(340f, 790f) * px
            }
            val isPlasmaAccent = i % 6 == 0
            sparks.add(
                MuzzleSpark(
                    x = origin.x + dir.x * rngBetween(2f, 10f) * px,
                    y = origin.y + dir.y * rngBetween(2f, 10f) * px,
                    vx = dir.x * speed,
                    vy = dir.y * speed,
                    maxAge = rngBetween(0.18f, 0.38f),
                    drag = rngBetween(3.4f, 5.4f),
                    gravity = rngBetween(240f, 440f) * density,
                    strokePx = rngBetween(1.4f, 2.9f) * density,
                    tailScale = rngBetween(0.022f, 0.042f),
                    startColor = if (isPlasmaAccent) IceWhite else Color(0xFFFFF1B8),
                    endColor = if (isPlasmaAccent) NeonCyan else Color(0xFFFF6A1A)
                )
            )
        }
        trimOld(sparks, maxCount = 96)

        // 3. Multi-layered volumetric blast smoke clouds (forward plume + side vent puffs)
        val puffCount = (9 * smokeScale).toInt().coerceIn(7, 15)
        for (i in 0 until puffCount) {
            val kind = when {
                i < 5 -> 0 // Forward expanding plume
                i < 8 -> 1 // Side compensator gas cloud
                else -> 2  // Dense close backlit smoke core
            }
            val dir = when (kind) {
                0 -> rotateDir(forward, rngBetween(-26f, 26f) * (PI / 180.0).toFloat())
                1 -> {
                    val side = if (i % 2 == 0) 1f else -1f
                    rotateDir(Offset(right.x * side, right.y * side), rngBetween(-22f, 14f) * (PI / 180.0).toFloat())
                }
                else -> rotateDir(forward, rngBetween(-14f, 14f) * (PI / 180.0).toFloat())
            }
            val speed = when (kind) {
                0 -> rngBetween(115f, 245f) * sPx
                1 -> rngBetween(110f, 210f) * sPx
                else -> rngBetween(42f, 95f) * sPx
            }
            val offsetDist = if (kind == 1) rngBetween(8f, 16f) * sPx else rngBetween(2f, 10f) * sPx
            val baseTone = when (rng.nextInt(3)) {
                0 -> Color(0xFFB8C4D0)
                1 -> Color(0xFF93A1B0)
                else -> Color(0xFF7D8B99)
            }
            smokePuffs.add(
                MuzzleSmokePuff(
                    x = origin.x + dir.x * offsetDist,
                    y = origin.y + dir.y * offsetDist,
                    vx = dir.x * speed,
                    vy = dir.y * speed,
                    startRadius = (if (kind == 2) rngBetween(10f, 16f) else rngBetween(7f, 13f)) * sPx,
                    maxRadius = (if (kind == 0) rngBetween(44f, 70f) else if (kind == 1) rngBetween(34f, 54f) else rngBetween(30f, 46f)) * sPx,
                    maxAge = if (kind == 1) rngBetween(0.48f, 0.85f) else rngBetween(0.85f, 1.52f),
                    peakAlpha = when (kind) {
                        0 -> rngBetween(0.22f, 0.34f)
                        1 -> rngBetween(0.18f, 0.28f)
                        else -> rngBetween(0.28f, 0.40f)
                    },
                    drag = if (kind == 1) rngBetween(3.1f, 4.2f) else rngBetween(2.3f, 3.2f),
                    buoyancy = rngBetween(34f, 68f) * density,
                    curlFreq = rngBetween(2.2f, 4.4f),
                    curlAmp = rngBetween(18f, 36f) * density,
                    phase = rngBetween(0f, (2f * PI).toFloat()),
                    baseColor = baseTone,
                    flashTintStrength = if (kind == 2) 1f else rngBetween(0.45f, 0.82f),
                    isBackgroundLayer = (i % 3 == 0)
                )
            )
        }
        trimOld(smokePuffs, maxCount = 60)
    }

    fun step(
        dtRaw: Float,
        currentCrown: Offset,
        currentForward: Offset,
        scale: Float,
        density: Float
    ) {
        val dt = dtRaw.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        clock += dt
        val px = density * scale

        // Update flash shockwave bursts
        val burstIter = bursts.iterator()
        while (burstIter.hasNext()) {
            val b = burstIter.next()
            b.age += dt
            if (b.age >= b.maxAge) burstIter.remove()
        }

        // Update streaked incandescent sparks
        val sparkIter = sparks.iterator()
        while (sparkIter.hasNext()) {
            val s = sparkIter.next()
            s.age += dt
            if (s.age >= s.maxAge) {
                sparkIter.remove()
                continue
            }
            val damping = exp(-s.drag * dt)
            s.vx *= damping
            s.vy = s.vy * damping + s.gravity * dt
            s.x += s.vx * dt
            s.y += s.vy * dt
        }

        // Update billowing smoke puffs with drag, rising buoyancy & gentle curl drift
        val smokeIter = smokePuffs.iterator()
        while (smokeIter.hasNext()) {
            val p = smokeIter.next()
            p.age += dt
            if (p.age >= p.maxAge) {
                smokeIter.remove()
                continue
            }
            val damping = exp(-p.drag * dt)
            p.vx *= damping
            p.vy = p.vy * damping - p.buoyancy * dt
            val curlX = sin(clock * p.curlFreq + p.phase) * p.curlAmp * dt
            p.x += p.vx * dt + curlX
            p.y += p.vy * dt
        }

        // Cool hot barrel and emit delicate lingering smoke wisps straight from the crown
        if (barrelHeat > 0f) {
            barrelHeat = (barrelHeat - dt * 0.44f).coerceAtLeast(0f)
            wispTimer += dt
            val emitInterval = if (barrelHeat > 0.45f) 0.085f else 0.135f
            if (wispTimer >= emitInterval && barrelHeat > 0.08f) {
                wispTimer = 0f
                val driftAngle = rngBetween(-18f, 18f) * (PI / 180.0).toFloat()
                val dir = rotateDir(currentForward, driftAngle)
                val riseSpeed = rngBetween(34f, 64f) * px
                smokePuffs.add(
                    MuzzleSmokePuff(
                        x = currentCrown.x + rngBetween(-2.5f, 2.5f) * px,
                        y = currentCrown.y + rngBetween(-2f, 2f) * px,
                        vx = dir.x * riseSpeed * 0.35f + rngBetween(-12f, 12f) * density,
                        vy = -riseSpeed,
                        startRadius = rngBetween(3.8f, 6.2f) * px,
                        maxRadius = rngBetween(20f, 34f) * px,
                        maxAge = rngBetween(0.95f, 1.55f),
                        peakAlpha = (0.09f + barrelHeat * 0.14f).coerceAtMost(0.24f),
                        drag = 1.6f,
                        buoyancy = rngBetween(28f, 52f) * density,
                        curlFreq = rngBetween(2.6f, 4.8f),
                        curlAmp = rngBetween(20f, 42f) * density,
                        phase = rngBetween(0f, (2f * PI).toFloat()),
                        baseColor = Color(0xFFC9D5E2),
                        flashTintStrength = 0f,
                        isBackgroundLayer = false
                    )
                )
                trimOld(smokePuffs, maxCount = 60)
            }
        }
    }

    private fun rngBetween(minVal: Float, maxVal: Float): Float =
        minVal + rng.nextFloat() * (maxVal - minVal)

    private fun <T> trimOld(list: MutableList<T>, maxCount: Int) {
        while (list.size > maxCount) {
            list.removeAt(0)
        }
    }
}

internal fun rotatePointAroundPivot(point: Offset, pivot: Offset, degrees: Float): Offset {
    val rad = degrees * (PI / 180.0).toFloat()
    val c = cos(rad)
    val s = sin(rad)
    val dx = point.x - pivot.x
    val dy = point.y - pivot.y
    return Offset(
        x = pivot.x + dx * c - dy * s,
        y = pivot.y + dx * s + dy * c
    )
}

internal fun rotateDir(dir: Offset, radians: Float): Offset {
    val c = cos(radians)
    val s = sin(radians)
    return Offset(dir.x * c - dir.y * s, dir.x * s + dir.y * c)
}

internal fun DrawScope.drawSmokeLayer(
    puffs: List<MuzzleSmokePuff>,
    background: Boolean,
    ambientFlash: Float
) {
    for (i in puffs.indices) {
        val p = puffs[i]
        if (p.isBackgroundLayer != background) continue
        val t = (p.age / p.maxAge).coerceIn(0f, 1f)
        // Smooth fast rise then gentle long dissipation
        val fadeIn = min(1f, t / 0.14f)
        val fadeOut = (1f - t) * (1f - t * 0.45f)
        val alpha = (p.peakAlpha * fadeIn * fadeOut).coerceIn(0f, 0.55f)
        if (alpha <= 0.006f) continue

        // Ease-out expansion so puffs burst out fast then slowly swell
        val expand = 1f - (1f - t) * (1f - t)
        val radius = p.startRadius + (p.maxRadius - p.startRadius) * expand
        val center = Offset(p.x, p.y)

        // Blend warm incandescent muzzle glow into young close smoke puffs
        val hotLight = (max(ambientFlash, (1f - min(1f, p.age / 0.13f))) * p.flashTintStrength).coerceIn(0f, 1f)
        val litColor = lerpColor(p.baseColor, Color(0xFFFFB45A), hotLight * 0.65f)
        val edgeColor = lerpColor(p.baseColor, Color(0xFF3E4C5E), t * 0.45f)

        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to litColor.copy(alpha = alpha),
                    0.45f to lerpColor(litColor, edgeColor, 0.5f).copy(alpha = alpha * 0.62f),
                    0.78f to edgeColor.copy(alpha = alpha * 0.22f),
                    1.0f to Color.Transparent
                ),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
    }
}

internal fun DrawScope.drawShockBursts(bursts: List<MuzzleShockBurst>) {
    for (i in bursts.indices) {
        val b = bursts[i]
        val t = (b.age / b.maxAge).coerceIn(0f, 1f)
        val inv = (1f - t)
        val power = inv * inv
        if (power <= 0.01f) continue

        val o = b.origin
        val fwd = b.forward
        val rgt = b.right
        val s = b.scale

        // 1. Expanding supersonic pressure shockwave ring ahead of barrel crown
        val ringDist = (10f + t * 56f) * s * density
        val ringCenter = Offset(o.x + fwd.x * ringDist, o.y + fwd.y * ringDist)
        val ringRadius = (12f + t * 54f) * s * density
        drawCircle(
            color = Color(0xFFFFE6B8).copy(alpha = inv * 0.42f),
            radius = ringRadius,
            center = ringCenter,
            style = Stroke(width = (3.2f * inv + 0.8f) * density)
        )

        // 2. Soft volumetric air illumination bloom around the muzzle
        val bloomR = (68f * s * density) * (0.72f + (1f - t) * 0.55f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to IceWhite.copy(alpha = power * 0.96f),
                    0.22f to Color(0xFFFFDC7A).copy(alpha = power * 0.85f),
                    0.48f to Color(0xFFFF7A26).copy(alpha = power * 0.48f),
                    0.75f to NeonCyan.copy(alpha = power * 0.20f),
                    1.0f to Color.Transparent
                ),
                center = o,
                radius = bloomR
            ),
            radius = bloomR,
            center = o
        )

        // 3. Asymmetric forward flame plume (outer amber-orange + inner white-hot core)
        val plumeLen = b.forwardLen * (0.55f + inv * 0.65f)
        val halfW = b.sideLen * (0.55f + inv * 0.55f)
        val tip = Offset(
            o.x + fwd.x * plumeLen + rgt.x * (halfW * b.skew),
            o.y + fwd.y * plumeLen + rgt.y * (halfW * b.skew)
        )
        val leftShoulder = Offset(
            o.x + fwd.x * (plumeLen * 0.28f) - rgt.x * halfW,
            o.y + fwd.y * (plumeLen * 0.28f) - rgt.y * halfW
        )
        val rightShoulder = Offset(
            o.x + fwd.x * (plumeLen * 0.28f) + rgt.x * halfW,
            o.y + fwd.y * (plumeLen * 0.28f) + rgt.y * halfW
        )
        val outerPlume = Path().apply {
            moveTo(o.x - rgt.x * 5f * density, o.y - rgt.y * 5f * density)
            quadraticTo(leftShoulder.x, leftShoulder.y, tip.x, tip.y)
            quadraticTo(rightShoulder.x, rightShoulder.y, o.x + rgt.x * 5f * density, o.y + rgt.y * 5f * density)
            close()
        }
        drawPath(
            path = outerPlume,
            brush = Brush.linearGradient(
                colors = listOf(
                    IceWhite.copy(alpha = inv),
                    Color(0xFFFFCF5C).copy(alpha = inv * 0.92f),
                    Color(0xFFFF5E1A).copy(alpha = power * 0.55f),
                    Color.Transparent
                ),
                start = o,
                end = tip
            )
        )

        // Bright tighter inner core spear
        val coreTip = Offset(o.x + fwd.x * (plumeLen * 0.72f), o.y + fwd.y * (plumeLen * 0.72f))
        val innerPlume = Path().apply {
            moveTo(o.x - rgt.x * 3f * density, o.y - rgt.y * 3f * density)
            quadraticTo(
                o.x + fwd.x * (plumeLen * 0.22f) - rgt.x * (halfW * 0.42f),
                o.y + fwd.y * (plumeLen * 0.22f) - rgt.y * (halfW * 0.42f),
                coreTip.x,
                coreTip.y
            )
            quadraticTo(
                o.x + fwd.x * (plumeLen * 0.22f) + rgt.x * (halfW * 0.42f),
                o.y + fwd.y * (plumeLen * 0.22f) + rgt.y * (halfW * 0.42f),
                o.x + rgt.x * 3f * density,
                o.y + rgt.y * 3f * density
            )
            close()
        }
        drawPath(
            path = innerPlume,
            color = IceWhite.copy(alpha = (inv * 1.1f).coerceAtMost(1f))
        )

        // 4. Left & right muzzle compensator blast jets
        drawCompensatorJet(o, fwd, rgt, -1f, b.leftJetLen * (0.45f + inv * 0.65f), inv, density)
        drawCompensatorJet(o, fwd, rgt, 1f, b.rightJetLen * (0.45f + inv * 0.65f), inv, density)

        // 5. Crisp irregular directional flame rays
        for (k in b.flareAnglesRad.indices) {
            val dir = rotateDir(fwd, b.flareAnglesRad[k])
            val len = b.flareLengths[k] * (0.45f + inv * 0.65f)
            val end = Offset(o.x + dir.x * len, o.y + dir.y * len)
            drawLine(
                color = (if (k == 0) IceWhite else Color(0xFFFFCA5E)).copy(alpha = inv * 0.92f),
                start = o,
                end = end,
                strokeWidth = (if (k == 0) 4.4f else 2.2f) * density * (0.5f + inv * 0.5f),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawCompensatorJet(
    origin: Offset,
    forward: Offset,
    right: Offset,
    sideSign: Float,
    len: Float,
    alpha: Float,
    density: Float
) {
    val start = Offset(origin.x + right.x * sideSign * 6f * density, origin.y + right.y * sideSign * 6f * density)
    val tip = Offset(
        start.x + right.x * sideSign * len + forward.x * (len * 0.24f),
        start.y + right.y * sideSign * len + forward.y * (len * 0.24f)
    )
    val edgeTop = Offset(
        start.x + right.x * sideSign * (len * 0.42f) + forward.x * (12f * density),
        start.y + right.y * sideSign * (len * 0.42f) + forward.y * (12f * density)
    )
    val edgeBot = Offset(
        start.x + right.x * sideSign * (len * 0.36f) - forward.x * (7f * density),
        start.y + right.y * sideSign * (len * 0.36f) - forward.y * (7f * density)
    )
    val path = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(edgeTop.x, edgeTop.y, tip.x, tip.y)
        quadraticTo(edgeBot.x, edgeBot.y, start.x, start.y)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(
                IceWhite.copy(alpha = alpha * 0.92f),
                Color(0xFFFFB74D).copy(alpha = alpha * 0.72f),
                Color(0xFFFF6A1A).copy(alpha = alpha * 0.28f),
                Color.Transparent
            ),
            start = start,
            end = tip
        )
    )
}

internal fun DrawScope.drawMuzzleSparks(sparks: List<MuzzleSpark>) {
    for (i in sparks.indices) {
        val s = sparks[i]
        val t = (s.age / s.maxAge).coerceIn(0f, 1f)
        val alpha = ((1f - t) * (1f - t * 0.3f)).coerceIn(0f, 1f)
        if (alpha <= 0.02f) continue

        val head = Offset(s.x, s.y)
        val tail = Offset(s.x - s.vx * s.tailScale, s.y - s.vy * s.tailScale)
        val color = lerpColor(s.startColor, s.endColor, t)

        // Soft glowing outer ember halo
        drawLine(
            color = color.copy(alpha = alpha * 0.38f),
            start = tail,
            end = head,
            strokeWidth = s.strokePx * 2.4f,
            cap = StrokeCap.Round
        )
        // Bright sharp incandescent streak
        drawLine(
            color = lerpColor(IceWhite, color, t * 0.75f).copy(alpha = alpha),
            start = tail,
            end = head,
            strokeWidth = s.strokePx * (1f - t * 0.35f),
            cap = StrokeCap.Round
        )
    }
}

private fun lerpColor(a: Color, b: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t
    )
}
