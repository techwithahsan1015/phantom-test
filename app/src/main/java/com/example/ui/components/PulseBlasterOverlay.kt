package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.game.DetectedWorldTarget
import com.example.game.WeaponType
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EliminationCrimson
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Computes the exact normalized muzzle tip coordinate of the first-person sci-fi
 * pulse blaster so laser beams and plasma bolts always originate straight out of the barrel.
 */
fun computeBlasterMuzzleNorm(
    isLandscape: Boolean,
    aimDownSights: Boolean,
    recoil: Float,
    weaponType: WeaponType = WeaponType.PULSE_PISTOL
): Offset {
    val baseX = if (aimDownSights) 0.50f else if (isLandscape) 0.64f else 0.66f
    val baseY = (if (aimDownSights) {
        if (isLandscape) 0.59f else 0.65f
    } else {
        if (isLandscape) 0.57f else 0.63f
    }) + weaponType.muzzleYOffsetNorm
    return Offset(
        x = baseX,
        y = (baseY - recoil * 0.032f * weaponType.recoilScale).coerceIn(0.36f, 0.85f)
    )
}

/**
 * Draws strict human-only ML Kit pose overlays: tight torso polygon, skeleton wireframe,
 * and circular HEADSHOT (50 dmg) ring directly matching the exact hit-detection geometry.
 */
@Composable
fun WorldDetectionOverlay(
    targets: List<DetectedWorldTarget>,
    reticleX: Float,
    reticleY: Float,
    modifier: Modifier = Modifier
) {
    if (targets.isEmpty()) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        targets.filter { it.isPerson }.forEach { target ->
            val head = target.headRect
            val headAimed = target.containsHead(reticleX, reticleY)
            val bodyAimed = !headAimed && target.containsBody(reticleX, reticleY)

            // Draw tight anatomical torso polygon (never a sloppy background box!)
            if (target.torsoPolygon.size >= 3) {
                val polyPath = Path().apply {
                    val first = target.torsoPolygon.first()
                    moveTo(first.x * w, first.y * h)
                    for (i in 1 until target.torsoPolygon.size) {
                        val pt = target.torsoPolygon[i]
                        lineTo(pt.x * w, pt.y * h)
                    }
                    close()
                }
                val torsoColor = if (bodyAimed) HazardAmber else NeonCyan
                drawPath(
                    path = polyPath,
                    color = torsoColor.copy(alpha = if (bodyAimed) 0.24f else 0.11f)
                )
                drawPath(
                    path = polyPath,
                    color = torsoColor.copy(alpha = if (bodyAimed) 0.92f else 0.62f),
                    style = Stroke(width = (if (bodyAimed) 2.5.dp else 1.5.dp).toPx())
                )
            }

            // Draw tight circular HEADSHOT target ring matching containsHead()
            if (head != null) {
                val hcx = head.centerX * w
                val hcy = head.centerY * h
                val hr = (maxOf(head.width * w, head.height * h) * 0.52f).coerceIn(16.dp.toPx(), 72.dp.toPx())
                val headColor = if (headAimed) HazardAmber else EliminationCrimson

                drawCircle(
                    color = headColor.copy(alpha = if (headAimed) 0.30f else 0.14f),
                    radius = hr,
                    center = Offset(hcx, hcy)
                )
                drawCircle(
                    color = headColor,
                    radius = hr,
                    center = Offset(hcx, hcy),
                    style = Stroke(width = (if (headAimed) 3.dp else 2.dp).toPx())
                )
                drawLine(headColor, Offset(hcx - hr - 7.dp.toPx(), hcy), Offset(hcx - hr + 5.dp.toPx(), hcy), 2.dp.toPx())
                drawLine(headColor, Offset(hcx + hr - 5.dp.toPx(), hcy), Offset(hcx + hr + 7.dp.toPx(), hcy), 2.dp.toPx())
                drawLine(headColor, Offset(hcx, hcy - hr - 7.dp.toPx()), Offset(hcx, hcy - hr + 5.dp.toPx()), 2.dp.toPx())
                drawLine(headColor, Offset(hcx, hcy + hr - 5.dp.toPx()), Offset(hcx, hcy + hr + 7.dp.toPx()), 2.dp.toPx())
            }

            // Draw limb/skeleton segments (also valid BODY hit zones)
            val skelColor = if (bodyAimed) HazardAmber else NeonCyan
            target.skeletonSegments.forEach { (a, b) ->
                val p1 = Offset(a.x * w, a.y * h)
                val p2 = Offset(b.x * w, b.y * h)
                drawLine(
                    color = skelColor.copy(alpha = if (bodyAimed) 0.90f else 0.72f),
                    start = p1,
                    end = p2,
                    strokeWidth = (if (bodyAimed) 2.8.dp else 2.2.dp).toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(color = IceWhite.copy(alpha = 0.85f), radius = 3.dp.toPx(), center = p1)
                drawCircle(color = IceWhite.copy(alpha = 0.85f), radius = 3.dp.toPx(), center = p2)
            }
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color,
    strokeWidth: Float,
    cornerLen: Float
) {
    val len = minOf(cornerLen, (right - left) * 0.35f, (bottom - top) * 0.35f).coerceAtLeast(8f)
    drawLine(color, Offset(left, top), Offset(left + len, top), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, top), Offset(left, top + len), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, top), Offset(right - len, top), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, top), Offset(right, top + len), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, bottom), Offset(left + len, bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(left, bottom), Offset(left, bottom - len), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, bottom), Offset(right - len, bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(right, bottom), Offset(right, bottom - len), strokeWidth, StrokeCap.Round)
}

/**
 * Premium 3D-shaded first-person futuristic sci-fi energy pulse handgun viewmodel:
 * - Subtle idle breathing/sway motion so the weapon feels alive in-hand
 * - Sculpted brushed-titanium upper slide with bevels, serrations & independent blowback
 * - Armored tactical glove gripping the ergonomic receiver handle
 * - Floating tinted holographic reflex sight with illuminated dot & glass glare
 * - Twin side-port plasma compensator + glowing energy chamber exposed on recoil
 * - Physics-driven muzzle flash bursts, shockwave ring, side vent jets, streaked sparks,
 *   volumetric billowing smoke plumes & curling hot-barrel wisps originating at the barrel tip
 * - Segmented LED ammo indicator embedded right into the backplate
 */
private class MuzzleAnchorState {
    var crown: Offset = Offset.Zero
    var forward: Offset = Offset(0f, -1f)
    var right: Offset = Offset(1f, 0f)
    var scale: Float = 1f
    var density: Float = 2.75f
    var initialized: Boolean = false
    var pendingEmits: Int = 0
    var flashScale: Float = 1f
    var smokeScale: Float = 1f
}

@Composable
fun PulseBlasterOverlay(
    isLandscape: Boolean,
    aimDownSights: Boolean,
    recoil: Float,
    muzzleFlashAlpha: Float,
    ammoFraction: Float,
    reloading: Boolean,
    reloadProgress: Float,
    shotTrigger: Int = 0,
    weaponType: WeaponType = WeaponType.PULSE_PISTOL,
    modifier: Modifier = Modifier
) {
    val densityPx = LocalDensity.current.density
    val particleEngine = remember { MuzzleParticleEngine() }
    val anchor = remember { MuzzleAnchorState() }
    var lastHandledShot by remember { mutableIntStateOf(shotTrigger) }
    var particleFrameTick by remember { mutableLongStateOf(0L) }
    var isSimulating by remember { mutableStateOf(false) }

    // Smooth quick weapon-swap drop & raise animation
    var swapVisibleKey by remember { mutableStateOf(weaponType) }
    var swapDip by remember { mutableStateOf(false) }
    LaunchedEffect(weaponType) {
        if (weaponType != swapVisibleKey) {
            swapDip = true
            kotlinx.coroutines.delay(95L)
            swapVisibleKey = weaponType
            swapDip = false
        }
    }
    val swapOffsetFrac by animateFloatAsState(
        targetValue = if (swapDip) 1f else 0f,
        animationSpec = tween(durationMillis = if (swapDip) 90 else 150),
        label = "weapon_swap_dip"
    )

    // Queue bursts whenever a shot is fired (never drops bursts during rapid fire)
    LaunchedEffect(shotTrigger) {
        if (shotTrigger > lastHandledShot) {
            val delta = (shotTrigger - lastHandledShot).coerceAtMost(3)
            lastHandledShot = shotTrigger
            anchor.pendingEmits += delta
            anchor.flashScale = weaponType.flashScale
            anchor.smokeScale = weaponType.smokeScale
            isSimulating = true
        } else if (shotTrigger < lastHandledShot) {
            lastHandledShot = shotTrigger
        }
    }

    // Drive delta-time particle & smoke physics only while effects or barrel heat remain active
    LaunchedEffect(isSimulating) {
        if (!isSimulating) return@LaunchedEffect
        var lastNanos = 0L
        while (anchor.pendingEmits > 0 || particleEngine.hasActiveEffects) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 1f / 60f else (frameNanos - lastNanos) / 1_000_000_000f
                lastNanos = frameNanos
                if (anchor.initialized) {
                    if (anchor.pendingEmits > 0) {
                        val toEmit = anchor.pendingEmits
                        anchor.pendingEmits = 0
                        repeat(toEmit) {
                            particleEngine.emitShot(
                                origin = anchor.crown,
                                forward = anchor.forward,
                                right = anchor.right,
                                scale = anchor.scale,
                                density = anchor.density,
                                flashScale = anchor.flashScale,
                                smokeScale = anchor.smokeScale
                            )
                        }
                    }
                    particleEngine.step(
                        dtRaw = dt,
                        currentCrown = anchor.crown,
                        currentForward = anchor.forward,
                        scale = anchor.scale,
                        density = anchor.density
                    )
                }
                particleFrameTick = frameNanos
            }
        }
        isSimulating = false
    }

    val idleTransition = rememberInfiniteTransition(label = "blaster_idle")
    val breath by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath_phase"
    )
    val corePulse by idleTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        // Subscribe draw phase to particle physics frames without triggering recomposition
        @Suppress("UNUSED_VARIABLE")
        val tick = particleFrameTick

        val activeWeapon = swapVisibleKey
        val w = size.width
        val h = size.height
        val muzzleNorm = computeBlasterMuzzleNorm(isLandscape, aimDownSights, recoil, activeWeapon)

        // Subtle organic hand breathing sway
        val swayAmp = if (aimDownSights) 2.dp.toPx() else 5.dp.toPx()
        val swayX = sin(breath) * swayAmp
        val swayY = cos(breath * 2f) * (swayAmp * 0.55f)

        val scale = if (isLandscape) 1.06f else 0.96f
        val baseAngle = if (aimDownSights) 0f else if (isLandscape) -12f else -14f
        val reloadTilt = if (reloading) sin(reloadProgress * PI.toFloat()) * 30f else 0f
        val swapDropY = swapOffsetFrac * 180.dp.toPx()
        val reloadDropY = (if (reloading) sin(reloadProgress * PI.toFloat()) * 42.dp.toPx() else 0f) + swapDropY
        val recoilKickY = recoil * 28.dp.toPx() * activeWeapon.recoilScale
        val recoilPitch = recoil * 6.5f * activeWeapon.recoilScale
        val slideBlowback = recoil * 20.dp.toPx() * scale * activeWeapon.recoilScale

        val muzzle = Offset(muzzleNorm.x * w + swayX, muzzleNorm.y * h + swayY + reloadDropY)
        val pivot = Offset(muzzle.x + if (aimDownSights) 0f else 36.dp.toPx() * scale, h + 30.dp.toPx())
        val totalAngleDeg = baseAngle + reloadTilt + recoilPitch
        val totalAngleRad = totalAngleDeg * (PI / 180.0).toFloat()

        val localCrown = Offset(muzzle.x, muzzle.y + recoilKickY + 2.dp.toPx() * scale)
        val worldCrown = rotatePointAroundPivot(localCrown, pivot, totalAngleDeg)
        val worldForward = rotateDir(Offset(0f, -1f), totalAngleRad)
        val worldRight = rotateDir(Offset(1f, 0f), totalAngleRad)

        // Keep anchor synced to exact rotated barrel crown so particles & wisps spawn from the tip
        anchor.crown = worldCrown
        anchor.forward = worldForward
        anchor.right = worldRight
        anchor.scale = scale
        anchor.density = densityPx
        anchor.initialized = true

        val accentColor = when {
            reloading -> HazardAmber
            ammoFraction <= 0.25f -> EliminationCrimson
            else -> NeonCyan
        }
        val flash = muzzleFlashAlpha.coerceIn(0f, 1f)
        val barrelHeat = particleEngine.barrelHeat

        // Soft ambient drop shadow anchored at bottom-right for realistic depth over camera feed
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AbyssVoid.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(muzzle.x + 24.dp.toPx() * scale, h - 18.dp.toPx()),
                radius = 128.dp.toPx() * scale
            ),
            radius = 128.dp.toPx() * scale,
            center = Offset(muzzle.x + 24.dp.toPx() * scale, h - 18.dp.toPx())
        )

        // 1. Background volumetric smoke plumes behind the weapon silhouette
        drawSmokeLayer(
            puffs = particleEngine.smokePuffs,
            background = true,
            ambientFlash = flash
        )

        // 2. SCULPTED 3D FIRST-PERSON SCI-FI WEAPON + TACTICAL GLOVE
        rotate(degrees = totalAngleDeg, pivot = pivot) {
            val cx = muzzle.x
            val topY = muzzle.y + recoilKickY + 2.dp.toPx()

            when (activeWeapon) {
                WeaponType.SCATTER_SHOTGUN -> drawScatterShotgun(
                    cx, topY, h, scale, slideBlowback, accentColor, flash, corePulse,
                    barrelHeat, ammoFraction, reloading, reloadProgress
                )
                WeaponType.VECTOR_SMG -> drawVectorSmg(
                    cx, topY, h, scale, slideBlowback, accentColor, flash, corePulse,
                    barrelHeat, ammoFraction, reloading, reloadProgress
                )
                WeaponType.APEX_RIFLE -> drawApexRifle(
                    cx, topY, h, scale, slideBlowback, accentColor, flash, corePulse,
                    barrelHeat, ammoFraction, reloading, reloadProgress
                )
                WeaponType.RAIL_SNIPER -> drawRailSniper(
                    cx, topY, h, scale, slideBlowback, accentColor, flash, corePulse,
                    barrelHeat, ammoFraction, reloading, reloadProgress
                )
                WeaponType.PULSE_PISTOL -> {

            // --- A. Armored Tactical Hand / Glove gripping receiver ---
            val handOffsetX = if (aimDownSights) 0f else 18.dp.toPx() * scale
            val glovePath = Path().apply {
                moveTo(cx - 46.dp.toPx() * scale + handOffsetX, h + 68.dp.toPx())
                lineTo(cx - 42.dp.toPx() * scale + handOffsetX, topY + 132.dp.toPx() * scale)
                lineTo(cx - 18.dp.toPx() * scale + handOffsetX, topY + 116.dp.toPx() * scale)
                lineTo(cx + 56.dp.toPx() * scale + handOffsetX, topY + 124.dp.toPx() * scale)
                lineTo(cx + 76.dp.toPx() * scale + handOffsetX, h + 68.dp.toPx())
                close()
            }
            drawPath(
                path = glovePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0C111A), Color(0xFF1E2634), Color(0xFF090D14)),
                    start = Offset(cx - 40.dp.toPx(), topY + 116.dp.toPx()),
                    end = Offset(cx + 68.dp.toPx(), h + 40.dp.toPx())
                )
            )
            // Carbon knuckle armor plates on glove
            for (k in 0..2) {
                val ky = topY + (138 + k * 20).dp.toPx() * scale
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFF283448), Color(0xFF3E4E68), Color(0xFF1A2230))
                    ),
                    topLeft = Offset(cx - 32.dp.toPx() * scale + handOffsetX, ky),
                    size = Size(68.dp.toPx() * scale, 12.dp.toPx() * scale),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.25f + flash * 0.45f),
                    start = Offset(cx - 26.dp.toPx() * scale + handOffsetX, ky + 1.dp.toPx()),
                    end = Offset(cx + 30.dp.toPx() * scale + handOffsetX, ky + 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            // Tactical cuff band
            drawRoundRect(
                color = Color(0xFF111826),
                topLeft = Offset(cx - 46.dp.toPx() * scale + handOffsetX, topY + 198.dp.toPx() * scale),
                size = Size(116.dp.toPx() * scale, 18.dp.toPx() * scale),
                cornerRadius = CornerRadius(5f, 5f)
            )
            drawLine(
                color = NeonCyan.copy(alpha = 0.55f),
                start = Offset(cx - 40.dp.toPx() * scale + handOffsetX, topY + 206.dp.toPx() * scale),
                end = Offset(cx + 62.dp.toPx() * scale + handOffsetX, topY + 206.dp.toPx() * scale),
                strokeWidth = 2.dp.toPx()
            )

            // --- B. Lower Polymer Chassis & Under-Barrel Tactical Laser Rail ---
            val frameLeft = cx - 42.dp.toPx() * scale
            val frameRight = cx + 42.dp.toPx() * scale
            val frameTop = topY + 56.dp.toPx() * scale
            val frameBottom = topY + 178.dp.toPx() * scale
            val chassisPath = Path().apply {
                moveTo(cx - 24.dp.toPx() * scale, topY + 16.dp.toPx() * scale)
                lineTo(cx + 24.dp.toPx() * scale, topY + 16.dp.toPx() * scale)
                lineTo(frameRight + 4.dp.toPx() * scale, frameTop + 26.dp.toPx() * scale)
                lineTo(frameRight + 6.dp.toPx() * scale, frameBottom)
                lineTo(frameLeft - 6.dp.toPx() * scale, frameBottom)
                lineTo(frameLeft - 4.dp.toPx() * scale, frameTop + 26.dp.toPx() * scale)
                close()
            }
            drawPath(
                path = chassisPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF0A101B), Color(0xFF1C283B), Color(0xFF0C1421), Color(0xFF070C14)),
                    startX = frameLeft,
                    endX = frameRight
                )
            )
            drawPath(
                path = chassisPath,
                color = Color(0xFF3A4F6D).copy(alpha = 0.7f),
                style = Stroke(width = 1.4.dp.toPx())
            )

            // Glowing Exposed Plasma Core Chamber (visible especially when upper slide blows back!)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(IceWhite, accentColor, Color(0xFF061626))
                ),
                topLeft = Offset(cx - 12.dp.toPx() * scale, topY + 18.dp.toPx() * scale),
                size = Size(24.dp.toPx() * scale, (32.dp.toPx() * scale + slideBlowback * 0.45f)),
                cornerRadius = CornerRadius(6f, 6f),
                alpha = (0.45f + recoil * 0.55f) * corePulse
            )

            // Under-barrel laser sight diode (subtle cyan dot on front bevel)
            drawCircle(
                color = accentColor.copy(alpha = 0.85f),
                radius = 3.5.dp.toPx() * scale,
                center = Offset(cx, topY + 12.dp.toPx() * scale)
            )

            // --- C. Sculpted Titanium Upper Slide (moves back independently on recoil!) ---
            val slideY = topY + slideBlowback
            val slideTopW = 30.dp.toPx() * scale
            val slideBotW = 46.dp.toPx() * scale
            val slideMidY = slideY + 54.dp.toPx() * scale
            val slideEndY = slideY + 132.dp.toPx() * scale

            // Main beveled titanium slide body
            val slidePath = Path().apply {
                moveTo(cx - slideTopW * 0.65f, slideY)
                lineTo(cx + slideTopW * 0.65f, slideY)
                lineTo(cx + slideTopW * 0.96f, slideY + 14.dp.toPx() * scale)
                lineTo(cx + slideBotW * 0.88f, slideMidY)
                lineTo(cx + slideBotW * 0.92f, slideEndY)
                lineTo(cx - slideBotW * 0.92f, slideEndY)
                lineTo(cx - slideBotW * 0.88f, slideMidY)
                lineTo(cx - slideTopW * 0.96f, slideY + 14.dp.toPx() * scale)
                close()
            }
            drawPath(
                path = slidePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF131C2B),
                        Color(0xFF2D3E58),
                        Color(0xFF475E80), // Top specular metal highlight ridge
                        Color(0xFF27364C),
                        Color(0xFF0E1522)
                    ),
                    startX = cx - slideBotW,
                    endX = cx + slideBotW
                )
            )

            // Side bevel shadow facets for crisp 3D depth
            val leftFacet = Path().apply {
                moveTo(cx - slideTopW * 0.65f, slideY)
                lineTo(cx - slideTopW * 0.25f, slideY + 8.dp.toPx() * scale)
                lineTo(cx - slideBotW * 0.56f, slideEndY)
                lineTo(cx - slideBotW * 0.92f, slideEndY)
                lineTo(cx - slideBotW * 0.88f, slideMidY)
                close()
            }
            drawPath(leftFacet, color = Color.Black.copy(alpha = 0.28f))

            val rightFacet = Path().apply {
                moveTo(cx + slideTopW * 0.65f, slideY)
                lineTo(cx + slideTopW * 0.25f, slideY + 8.dp.toPx() * scale)
                lineTo(cx + slideBotW * 0.56f, slideEndY)
                lineTo(cx + slideBotW * 0.92f, slideEndY)
                lineTo(cx + slideBotW * 0.88f, slideMidY)
                close()
            }
            drawPath(rightFacet, color = Color.White.copy(alpha = 0.08f))

            // Dynamic muzzle-flash warm specular reflection lighting the front slide bevel!
            if (flash > 0.05f) {
                drawPath(
                    path = slidePath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFD166).copy(alpha = flash * 0.55f),
                            NeonCyan.copy(alpha = flash * 0.18f),
                            Color.Transparent
                        ),
                        startY = slideY,
                        endY = slideEndY
                    )
                )
            }

            // Crisp metallic outer edge outline
            drawPath(
                path = slidePath,
                color = Color(0xFF6B85AA).copy(alpha = 0.55f + flash * 0.35f),
                style = Stroke(width = 1.4.dp.toPx())
            )

            // Front Compensator Muzzle Crown & Vent Ports (+ subtle residual ember glow when hot)
            drawRoundRect(
                color = Color(0xFF070C14),
                topLeft = Offset(cx - 11.dp.toPx() * scale, slideY - 3.dp.toPx() * scale),
                size = Size(22.dp.toPx() * scale, 10.dp.toPx() * scale),
                cornerRadius = CornerRadius(4f, 4f)
            )
            if (barrelHeat > 0.08f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF9248).copy(alpha = barrelHeat * 0.55f),
                            Color.Transparent
                        ),
                        center = Offset(cx, slideY + 2.dp.toPx() * scale),
                        radius = 16.dp.toPx() * scale
                    ),
                    radius = 16.dp.toPx() * scale,
                    center = Offset(cx, slideY + 2.dp.toPx() * scale)
                )
            }
            drawCircle(
                color = if (flash > 0.1f) IceWhite else if (barrelHeat > 0.35f) Color(0xFFFFA552) else accentColor,
                radius = 6.5.dp.toPx() * scale,
                center = Offset(cx, slideY + 2.dp.toPx() * scale)
            )
            drawCircle(
                color = AbyssVoid,
                radius = 3.dp.toPx() * scale,
                center = Offset(cx, slideY + 2.dp.toPx() * scale)
            )

            // Twin glowing side accelerator plasma rails along the slide
            for (side in listOf(-1f, 1f)) {
                val rStart = Offset(cx + side * 14.dp.toPx() * scale, slideY + 14.dp.toPx() * scale)
                val rEnd = Offset(cx + side * 24.dp.toPx() * scale, slideY + 66.dp.toPx() * scale)
                drawLine(
                    color = accentColor.copy(alpha = 0.32f * corePulse),
                    start = rStart,
                    end = rEnd,
                    strokeWidth = 7.dp.toPx() * scale,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = if (flash > 0.15f) IceWhite else accentColor,
                    start = rStart,
                    end = rEnd,
                    strokeWidth = 2.6.dp.toPx() * scale,
                    cap = StrokeCap.Round
                )
            }

            // Machined diagonal rear cocking serrations on both sides
            for (i in 0..3) {
                val sy = slideY + (74 + i * 10).dp.toPx() * scale
                drawLine(
                    color = Color(0xFF0A101B).copy(alpha = 0.85f),
                    start = Offset(cx - slideBotW * 0.82f, sy),
                    end = Offset(cx - slideBotW * 0.56f, sy + 5.dp.toPx() * scale),
                    strokeWidth = 2.6.dp.toPx() * scale,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF0A101B).copy(alpha = 0.85f),
                    start = Offset(cx + slideBotW * 0.82f, sy),
                    end = Offset(cx + slideBotW * 0.56f, sy + 5.dp.toPx() * scale),
                    strokeWidth = 2.6.dp.toPx() * scale,
                    cap = StrokeCap.Round
                )
            }

            // --- D. Floating 3D Holographic Reflex Sight (top rail) ---
            val sightW = 38.dp.toPx() * scale
            val sightH = 26.dp.toPx() * scale
            val sightTop = slideY + 46.dp.toPx() * scale
            // Glass hood outer frame
            drawRoundRect(
                color = Color(0xFF0E1726),
                topLeft = Offset(cx - sightW / 2f - 4.dp.toPx(), sightTop - 3.dp.toPx()),
                size = Size(sightW + 8.dp.toPx(), sightH + 6.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )
            // Tinted curved holo-glass lens
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(
                        NeonCyan.copy(alpha = 0.16f),
                        ElectricBlue.copy(alpha = 0.08f),
                        Color.Transparent
                    )
                ),
                topLeft = Offset(cx - sightW / 2f, sightTop),
                size = Size(sightW, sightH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF5D789C),
                topLeft = Offset(cx - sightW / 2f, sightTop),
                size = Size(sightW, sightH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Subtle glass diagonal glare reflection
            drawLine(
                color = IceWhite.copy(alpha = 0.22f),
                start = Offset(cx - sightW * 0.34f, sightTop + 3.dp.toPx()),
                end = Offset(cx - sightW * 0.08f, sightTop + sightH - 3.dp.toPx()),
                strokeWidth = 3.dp.toPx()
            )
            // Crisp holographic sight dot & tiny bracket inside lens
            val dotColor = if (aimDownSights) HazardAmber else NeonCyan
            val dotCenter = Offset(cx, sightTop + sightH * 0.52f)
            drawCircle(color = dotColor.copy(alpha = 0.35f), radius = 6.dp.toPx() * scale, center = dotCenter)
            drawCircle(color = IceWhite, radius = 2.dp.toPx() * scale, center = dotCenter)
            drawLine(dotColor, Offset(dotCenter.x - 8.dp.toPx(), dotCenter.y), Offset(dotCenter.x - 4.dp.toPx(), dotCenter.y), 1.4.dp.toPx())
            drawLine(dotColor, Offset(dotCenter.x + 4.dp.toPx(), dotCenter.y), Offset(dotCenter.x + 8.dp.toPx(), dotCenter.y), 1.4.dp.toPx())

            // --- E. Segmented Tactical Digital AMMO LED Bar on Slide Rear Backplate ---
            val segCount = 6
            val barTotalW = 54.dp.toPx() * scale
            val segGap = 2.5.dp.toPx() * scale
            val segW = (barTotalW - segGap * (segCount - 1)) / segCount
            val barY = slideY + 94.dp.toPx() * scale
            val barX = cx - barTotalW / 2f
            drawRoundRect(
                color = AbyssVoid.copy(alpha = 0.92f),
                topLeft = Offset(barX - 4.dp.toPx(), barY - 4.dp.toPx()),
                size = Size(barTotalW + 8.dp.toPx(), 16.dp.toPx() * scale),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            val fillFrac = if (reloading) reloadProgress else ammoFraction.coerceIn(0f, 1f)
            val litCount = (fillFrac * segCount).toInt().coerceIn(0, segCount)
            for (i in 0 until segCount) {
                val lit = i < litCount
                drawRoundRect(
                    color = if (lit) accentColor else Color(0xFF1F2D42),
                    topLeft = Offset(barX + i * (segW + segGap), barY),
                    size = Size(segW, 8.dp.toPx() * scale),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }

            // Rear machined bevel highlight lines
            drawLine(
                color = IceWhite.copy(alpha = 0.25f),
                start = Offset(cx - slideBotW * 0.72f, slideY + 124.dp.toPx() * scale),
                end = Offset(cx + slideBotW * 0.72f, slideY + 124.dp.toPx() * scale),
                strokeWidth = 1.dp.toPx()
            )
                }
            }
        }

        // 3. Explosive muzzle flash plumes, shockwave rings & side compensator gas jets
        drawShockBursts(particleEngine.bursts)

        // 4. Foreground billowing smoke clouds & curling hot-barrel wisps (backlit by flash)
        drawSmokeLayer(
            puffs = particleEngine.smokePuffs,
            background = false,
            ambientFlash = flash
        )

        // 5. Incandescent streaked sparks piercing through the smoke
        drawMuzzleSparks(particleEngine.sparks)
    }
}
