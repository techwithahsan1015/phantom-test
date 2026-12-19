package com.example.ui.screens

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.findActivity
import com.example.game.BattleHudState
import com.example.game.DetectedWorldTarget
import com.example.game.LiveVisionDetector
import com.example.game.VirtualTarget
import com.example.game.WeaponType
import com.example.game.WorldHitResult
import com.example.game.WorldHitZone
import com.example.ui.components.ArCameraViewport
import com.example.ui.components.PulseBlasterOverlay
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorldDetectionOverlay
import com.example.ui.components.computeBlasterMuzzleNorm
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EliminationCrimson
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.SteelSlate
import kotlinx.coroutines.delay

private data class FloatingDamageTag(
    val id: Long,
    val normX: Float,
    val normY: Float,
    val text: String,
    val isHeadshot: Boolean,
    val createdAtMs: Long
)

@Composable
fun ArBattleScreen(
    hud: BattleHudState,
    hapticsEnabled: Boolean,
    overlayIntensity: Float,
    targetScale: Float,
    onFire: (normX: Float, normY: Float) -> Boolean,
    onToggleAim: () -> Unit,
    onReload: () -> Unit,
    onExitBattle: () -> Unit,
    onMatchComplete: () -> Unit,
    onWorldHit: (normX: Float, normY: Float, hit: WorldHitResult) -> Unit = { _, _, _ -> },
    strictHumanOnly: Boolean = false,
    onMissShot: (normX: Float, normY: Float) -> Unit = { _, _ -> },
    onSelectWeapon: (WeaponType) -> Unit = {}
) {
    BackHandler(onBack = onExitBattle)
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val haptics = LocalHapticFeedback.current
    var reticleX by remember { mutableFloatStateOf(0.5f) }
    var reticleY by remember { mutableFloatStateOf(0.42f) }
    var gunRecoil by remember { mutableFloatStateOf(0f) }
    var muzzleFlash by remember { mutableFloatStateOf(0f) }
    var shotTrigger by remember { mutableIntStateOf(0) }
    var isFireHeld by remember { mutableStateOf(false) }
    var localTracerSeq by remember { mutableStateOf(0L) }
    var localImpactPoint by remember { mutableStateOf<Pair<Offset, Long>?>(null) }
    var localWorldTargets by remember { mutableStateOf<List<DetectedWorldTarget>>(emptyList()) }
    val damagePopups = remember { mutableStateListOf<FloatingDamageTag>() }

    // Real-time offline ML Kit Pose + Object detector attached to live CameraX stream
    val visionDetector = remember(hud.cameraActive) {
        if (hud.cameraActive) {
            LiveVisionDetector { detected -> localWorldTargets = detected }
        } else null
    }
    DisposableEffect(visionDetector) {
        onDispose { visionDetector?.close() }
    }

    // Smoothly decay gun recoil, muzzle flash, and expired floating damage popups (~60 FPS)
    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            if (gunRecoil > 0.01f) gunRecoil = (gunRecoil - 0.12f).coerceAtLeast(0f)
            if (muzzleFlash > 0.01f) muzzleFlash = (muzzleFlash - 0.16f).coerceAtLeast(0f)
            val now = System.currentTimeMillis()
            damagePopups.removeAll { now - it.createdAtMs > 900L }
            localImpactPoint?.let { (_, ts) -> if (now - ts > 240L) localImpactPoint = null }
        }
    }

    // Restore natural orientation whenever leaving the AR Battle screen
    DisposableEffect(activity) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(hud.matchFinished) {
        if (hud.matchFinished) {
            delay(1100L)
            onMatchComplete()
        }
    }

    fun triggerShot(nx: Float, ny: Float) {
        if (hud.matchFinished) return
        val now = System.currentTimeMillis()
        // Trigger immediate blaster recoil + blazing muzzle flash
        if (!hud.reloading && hud.ammo > 0) {
            gunRecoil = 1f
            muzzleFlash = 1f
            shotTrigger += 1
            localImpactPoint = Offset(nx, ny) to now
        }

        // Strict human-only ML Kit Pose hit classification (zero background object hits)
        val worldHit = if (hud.cameraActive) {
            LiveVisionDetector.classifyHit(localWorldTargets, nx, ny)
        } else null

        if (worldHit != null && !hud.reloading && hud.ammo > 0) {
            onWorldHit(nx, ny, worldHit)
            val isHead = worldHit.zone == WorldHitZone.HEAD
            damagePopups.add(
                FloatingDamageTag(
                    id = ++localTracerSeq,
                    normX = nx,
                    normY = ny,
                    text = if (isHead) "HEADSHOT -${worldHit.zone.damage}" else "BODY -${worldHit.zone.damage}",
                    isHeadshot = isHead,
                    createdAtMs = now
                )
            )
            if (hapticsEnabled) {
                haptics.performHapticFeedback(
                    if (isHead) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                )
            }
            return
        }

        // In live camera multiplayer mode, firing anywhere off the detected human body is a strict MISS
        if (strictHumanOnly) {
            if (!hud.reloading && hud.ammo > 0) {
                onMissShot(nx, ny)
                if (hapticsEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            return
        }

        // Solo Practice / non-camera mode: run virtual target hit logic
        val virtualHit = onFire(nx, ny)
        if (virtualHit) {
            val isHeadVirtual = hud.targets.any { t ->
                !t.eliminated && ny <= t.normY - 0.025f &&
                    kotlin.math.abs(nx - t.normX) <= 0.12f
            }
            damagePopups.add(
                FloatingDamageTag(
                    id = ++localTracerSeq,
                    normX = nx,
                    normY = ny,
                    text = if (isHeadVirtual) "HEADSHOT -50" else "HIT -20",
                    isHeadshot = isHeadVirtual,
                    createdAtMs = now
                )
            )
            if (hapticsEnabled) {
                haptics.performHapticFeedback(
                    if (isHeadVirtual) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                )
            }
        } else if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val latestHud by rememberUpdatedState(hud)
    val latestReticleX by rememberUpdatedState(reticleX)
    val latestReticleY by rememberUpdatedState(reticleY)
    val latestTriggerShot by rememberUpdatedState(::triggerShot)

    // Hold-to-fire loop for full-auto weapons (Vector SMG & Apex Rifle) until ammo runs out
    LaunchedEffect(isFireHeld) {
        if (!isFireHeld) return@LaunchedEffect
        while (isFireHeld && !latestHud.matchFinished) {
            val weapon = latestHud.selectedWeapon
            if (!weapon.isFullAuto) break
            delay(weapon.cooldownMs + 8L)
            if (!isFireHeld || latestHud.matchFinished || !latestHud.selectedWeapon.isFullAuto) break
            if (latestHud.reloading || latestHud.ammo <= 0) break
            latestTriggerShot(latestReticleX, latestReticleY)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(AbyssVoid)) {
        val isLandscape = maxWidth > maxHeight
        // 1. Live CameraX Feed + Real-Time On-Device ML Kit Pose/Object Analyzer
        ArCameraViewport(
            cameraEnabled = hud.cameraActive,
            overlayIntensity = overlayIntensity,
            visionAnalyzer = visionDetector,
            onViewportSizeChanged = { vw, vh -> visionDetector?.updateViewportSize(vw, vh) },
            modifier = Modifier.fillMaxSize()
        )

        // 1b. Real-World AR Bounding Boxes, Skeleton Wireframe & HEAD/BODY Hit Zones
        if (hud.cameraActive && localWorldTargets.isNotEmpty()) {
            WorldDetectionOverlay(
                targets = localWorldTargets,
                reticleX = reticleX,
                reticleY = reticleY,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Interactive Battlefield Canvas (targets, blaster-origin tracers, hit markers, reticle)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLandscape) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val w = size.width.coerceAtLeast(1)
                        val h = size.height.coerceAtLeast(1)
                        reticleX = (reticleX + dragAmount.x / w).coerceIn(0.08f, 0.92f)
                        reticleY = (reticleY + dragAmount.y / h).coerceIn(0.14f, if (isLandscape) 0.78f else 0.72f)
                    }
                }
                .pointerInput(isLandscape) {
                    detectTapGestures { pos ->
                        val w = size.width.coerceAtLeast(1)
                        val h = size.height.coerceAtLeast(1)
                        val nx = (pos.x / w).coerceIn(0.08f, 0.92f)
                        val ny = (pos.y / h).coerceIn(0.14f, if (isLandscape) 0.78f else 0.72f)
                        reticleX = nx
                        reticleY = ny
                        triggerShot(nx, ny)
                    }
                }
        ) {
            val nowMs = System.currentTimeMillis()
            val muzzleNorm = computeBlasterMuzzleNorm(isLandscape, hud.aimDownSights, gunRecoil, hud.selectedWeapon)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val muzzleStart = Offset(muzzleNorm.x * w, muzzleNorm.y * h)

                // Draw glowing plasma beams straight from the gun barrel tip to the shot point!
                hud.tracers.forEach { tracer ->
                    val age = ((nowMs - tracer.createdAtMs).coerceIn(0L, 240L)) / 240f
                    val alpha = (1f - age).coerceIn(0f, 1f)
                    val end = Offset(tracer.targetNormX * w, tracer.targetNormY * h)
                    val beamOuter = if (tracer.hit) HazardAmber else NeonCyan
                    drawLine(
                        color = beamOuter.copy(alpha = alpha * 0.48f),
                        start = muzzleStart,
                        end = end,
                        strokeWidth = (if (tracer.hit) 10.dp else 7.dp).toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = IceWhite.copy(alpha = alpha * 0.95f),
                        start = muzzleStart,
                        end = end,
                        strokeWidth = (if (tracer.hit) 3.5.dp else 2.2.dp).toPx(),
                        cap = StrokeCap.Round
                    )
                    // Impact fire burst at destination
                    drawCircle(
                        color = (if (tracer.hit) HazardAmber else NeonCyan).copy(alpha = alpha),
                        radius = (if (tracer.hit) 20.dp else 9.dp).toPx() * (0.55f + age * 0.9f),
                        center = end
                    )
                }

                // Instant muzzle-to-impact laser flash on every shot
                localImpactPoint?.let { (pt, ts) ->
                    val age = ((nowMs - ts).coerceIn(0L, 220L)) / 220f
                    val alpha = (1f - age).coerceIn(0f, 1f)
                    val end = Offset(pt.x * w, pt.y * h)
                    drawLine(
                        color = HazardAmber.copy(alpha = alpha * 0.6f),
                        start = muzzleStart,
                        end = end,
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = IceWhite.copy(alpha = alpha),
                        start = muzzleStart,
                        end = end,
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Draw Virtual Opponents / Targets (hidden during strict live-camera human-body combat)
                if (!strictHumanOnly) {
                    hud.targets.filter { !it.eliminated }.forEach { target ->
                    val cx = target.normX * w
                    val cy = target.normY * h
                    val r = (30.dp.toPx() * targetScale * (if (hud.aimDownSights) 1.15f else 1f))
                    val recentlyHit = (nowMs - target.lastHitAtMs) < 180L
                    val ringColor = when {
                        recentlyHit -> HazardAmber
                        target.isRemotePlayer -> EliminationCrimson
                        else -> NeonCyan
                    }

                    // Outer lock-on bracket
                    drawCircle(
                        color = ringColor.copy(alpha = 0.16f),
                        radius = r * 1.18f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = ringColor,
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    // Tactical diamond core silhouette
                    drawRect(
                        color = ringColor.copy(alpha = 0.4f),
                        topLeft = Offset(cx - r * 0.36f, cy - r * 0.52f),
                        size = Size(r * 0.72f, r * 1.04f)
                    )
                    drawCircle(
                        color = IceWhite,
                        radius = 4.dp.toPx(),
                        center = Offset(cx, cy - r * 0.18f)
                    )

                    // Floating HP + Shield bar above target
                    val barW = r * 2.2f
                    val barLeft = cx - barW / 2f
                    val hpTop = cy - r - 18.dp.toPx()
                    val shieldTop = hpTop - 7.dp.toPx()

                    drawRoundRect(
                        color = AbyssVoid.copy(alpha = 0.85f),
                        topLeft = Offset(barLeft - 2f, shieldTop - 2f),
                        size = Size(barW + 4f, 16.dp.toPx()),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    val shFrac = (target.shield.toFloat() / VirtualTarget.MAX_SHIELD).coerceIn(0f, 1f)
                    drawRect(
                        color = AegisTeal,
                        topLeft = Offset(barLeft, shieldTop),
                        size = Size(barW * shFrac, 4.dp.toPx())
                    )
                    val hpFrac = (target.hp.toFloat() / VirtualTarget.MAX_HP).coerceIn(0f, 1f)
                        drawRect(
                            color = if (hpFrac > 0.4f) EliminationCrimson else HazardAmber,
                            topLeft = Offset(barLeft, hpTop),
                            size = Size(barW * hpFrac, 6.dp.toPx())
                        )
                    }
                }

                // Draw Dynamic Aiming Reticle / Crosshair
                val rx = reticleX * w
                val ry = reticleY * h
                val crossR = (if (hud.aimDownSights) 20.dp else 30.dp).toPx()
                val gap = (if (hud.aimDownSights) 6.dp else 10.dp).toPx()
                val retColor = if (hud.aimDownSights) HazardAmber else NeonCyan

                drawCircle(
                    color = retColor.copy(alpha = 0.75f),
                    radius = crossR,
                    center = Offset(rx, ry),
                    style = Stroke(width = (if (hud.aimDownSights) 2.2.dp else 1.5.dp).toPx())
                )
                drawLine(retColor, Offset(rx - crossR - 10f, ry), Offset(rx - gap, ry), 2.5.dp.toPx())
                drawLine(retColor, Offset(rx + gap, ry), Offset(rx + crossR + 10f, ry), 2.5.dp.toPx())
                drawLine(retColor, Offset(rx, ry - crossR - 10f), Offset(rx, ry - gap), 2.5.dp.toPx())
                drawLine(retColor, Offset(rx, ry + gap), Offset(rx, ry + crossR + 10f), 2.5.dp.toPx())
                drawCircle(color = IceWhite, radius = 2.5.dp.toPx(), center = Offset(rx, ry))

                // Hit Confirmation X-Marker
                if (hud.hitMarkerAlpha > 0.02f) {
                    val hmColor = (if (hud.hitMarkerWasElimination) EliminationCrimson else HazardAmber)
                        .copy(alpha = hud.hitMarkerAlpha)
                    val d1 = 9.dp.toPx()
                    val d2 = 22.dp.toPx()
                    drawLine(hmColor, Offset(rx - d2, ry - d2), Offset(rx - d1, ry - d1), 3.dp.toPx())
                    drawLine(hmColor, Offset(rx + d2, ry - d2), Offset(rx + d1, ry - d1), 3.dp.toPx())
                    drawLine(hmColor, Offset(rx - d2, ry + d2), Offset(rx - d1, ry + d1), 3.dp.toPx())
                    drawLine(hmColor, Offset(rx + d2, ry + d2), Offset(rx + d1, ry + d1), 3.dp.toPx())
                }

                // Weapon-specific reticle details (Shotgun wide spread / Rail Sniper ADS scope)
                if (hud.selectedWeapon == WeaponType.SCATTER_SHOTGUN) {
                    val spreadR = (if (hud.aimDownSights) 34.dp else 46.dp).toPx()
                    drawCircle(
                        color = HazardAmber.copy(alpha = 0.55f),
                        radius = spreadR,
                        center = Offset(rx, ry),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                } else if (hud.selectedWeapon == WeaponType.RAIL_SNIPER && hud.aimDownSights) {
                    val scopeR = minOf(w, h) * 0.34f
                    // Dark peripheral tunnel outside sniper optic
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.62f to Color.Transparent,
                                0.72f to AbyssVoid.copy(alpha = 0.88f),
                                1.0f to AbyssVoid.copy(alpha = 0.96f)
                            ),
                            center = Offset(rx, ry),
                            radius = maxOf(w, h) * 0.75f
                        ),
                        radius = maxOf(w, h) * 0.75f,
                        center = Offset(rx, ry)
                    )
                    drawCircle(
                        color = NeonCyan.copy(alpha = 0.85f),
                        radius = scopeR,
                        center = Offset(rx, ry),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    // Precision hairline crossbars with mil-dot ticks
                    drawLine(NeonCyan.copy(alpha = 0.75f), Offset(rx - scopeR, ry), Offset(rx + scopeR, ry), 1.dp.toPx())
                    drawLine(NeonCyan.copy(alpha = 0.75f), Offset(rx, ry - scopeR), Offset(rx, ry + scopeR), 1.dp.toPx())
                    for (t in 1..3) {
                        val offsetPx = scopeR * (t * 0.22f)
                        drawLine(IceWhite.copy(alpha = 0.8f), Offset(rx - 4.dp.toPx(), ry + offsetPx), Offset(rx + 4.dp.toPx(), ry + offsetPx), 1.2.dp.toPx())
                        drawLine(IceWhite.copy(alpha = 0.8f), Offset(rx + offsetPx, ry - 4.dp.toPx()), Offset(rx + offsetPx, ry + 4.dp.toPx()), 1.2.dp.toPx())
                        drawLine(IceWhite.copy(alpha = 0.8f), Offset(rx - offsetPx, ry - 4.dp.toPx()), Offset(rx - offsetPx, ry + 4.dp.toPx()), 1.2.dp.toPx())
                    }
                }
            }

            // Target Callsign Labels positioned in sync with Canvas targets
            if (!strictHumanOnly) {
                hud.targets.filter { !it.eliminated }.forEach { target ->
                    val xDp = maxWidth * target.normX
                    val yDp = maxHeight * target.normY
                    Text(
                        text = "${target.callsign} · ${target.distanceMeters.toInt()}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceWhite,
                        modifier = Modifier
                            .padding(
                                start = (xDp - 52.dp).coerceAtLeast(4.dp),
                                top = (yDp + 34.dp * targetScale).coerceAtLeast(40.dp)
                            )
                            .clip(RoundedCornerShape(4.dp))
                            .background(AbyssVoid.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            // Real-world detected human body HEAD & BODY lock label
            if (hud.cameraActive) {
                localWorldTargets.filter { it.isPerson }.forEach { wt ->
                    val topY = (wt.headRect?.top ?: wt.bodyRect.top)
                    val xDp = maxWidth * wt.bodyRect.centerX
                    val yDp = maxHeight * topY
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = AbyssVoid.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, EliminationCrimson),
                        modifier = Modifier.padding(
                            start = (xDp - 66.dp).coerceAtLeast(6.dp),
                            top = (yDp - 24.dp).coerceAtLeast(52.dp)
                        )
                    ) {
                        Text(
                            text = "PLAYER LOCKED · HEAD 50 · BODY 20",
                            style = MaterialTheme.typography.labelSmall,
                            color = HazardAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (strictHumanOnly && localWorldTargets.none { it.isPerson }) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = AbyssVoid.copy(alpha = 0.74f),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 68.dp)
                    ) {
                        Text(
                            text = "SCAN PLAYER BODY TO LOCK · OBJECTS IGNORED",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Floating Damage Popups (-50 HEADSHOT / -20 BODY)
            damagePopups.forEach { pop ->
                val age = ((nowMs - pop.createdAtMs).coerceIn(0L, 900L)) / 900f
                val pxDp = (maxWidth * pop.normX - 58.dp).coerceAtLeast(8.dp)
                val pyDp = (maxHeight * pop.normY - 28.dp - (age * 46f).dp).coerceAtLeast(56.dp)
                Text(
                    text = pop.text,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = (if (pop.isHeadshot) HazardAmber else NeonCyan).copy(alpha = (1f - age).coerceIn(0f, 1f)),
                    modifier = Modifier
                        .padding(start = pxDp, top = pyDp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(AbyssVoid.copy(alpha = 0.72f * (1f - age)))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // 2b. First-Person Futuristic Sci-Fi Energy Pulse Blaster (with Muzzle Flash & Recoil)
        PulseBlasterOverlay(
            isLandscape = isLandscape,
            aimDownSights = hud.aimDownSights,
            recoil = gunRecoil,
            muzzleFlashAlpha = muzzleFlash,
            ammoFraction = (hud.ammo.toFloat() / hud.maxAmmo.coerceAtLeast(1)).coerceIn(0f, 1f),
            reloading = hud.reloading,
            reloadProgress = hud.reloadProgress,
            shotTrigger = shotTrigger,
            weaponType = hud.selectedWeapon,
            modifier = Modifier.fillMaxSize()
        )

        // 3. Damage Vignette Flash Overlay
        if (hud.damageFlashAlpha > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                EliminationCrimson.copy(alpha = hud.damageFlashAlpha * 0.65f)
                            )
                        )
                    )
            )
        }

        // 4. Top Tactical HUD Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = if (isLandscape) 16.dp else 12.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AbyssVoid.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "ELIMS ${hud.eliminations}/${hud.targetGoal}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan
                        )
                        Text(
                            text = "${hud.elapsedSec}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = IceWhite
                        )
                        Text(
                            text = "${hud.accuracyPct}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = HazardAmber
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = {
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AbyssVoid.copy(alpha = 0.78f))
                            .testTag("toggle_landscape_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScreenRotation,
                            contentDescription = if (isLandscape) "Switch to portrait mode" else "Switch to landscape mode",
                            tint = NeonCyan
                        )
                    }
                    IconButton(
                        onClick = onExitBattle,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AbyssVoid.copy(alpha = 0.78f))
                            .testTag("exit_battle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "End Battle",
                            tint = EliminationCrimson
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge(
                    text = if (hud.cameraActive) "LIVE AR" else "SIM GRID",
                    color = if (hud.cameraActive) AegisTeal else ElectricBlue
                )
                if (hud.roomCode.isNotBlank()) {
                    StatusBadge(text = "ROOM ${hud.roomCode}", color = NeonCyan)
                }
                if (hud.aimDownSights) {
                    StatusBadge(text = "ADS LOCK", color = HazardAmber)
                }
                StatusBadge(
                    text = "${hud.selectedWeapon.shortName} · ${hud.selectedWeapon.rangeTag}",
                    color = if (hud.selectedWeapon.isHeavyAccent) HazardAmber else NeonCyan
                )
                if (hud.selectedWeapon.isFullAuto) {
                    StatusBadge(text = "AUTO", color = AegisTeal)
                }
                if (hud.cameraActive && localWorldTargets.isNotEmpty()) {
                    StatusBadge(text = "DETECTED ${localWorldTargets.size}", color = EliminationCrimson)
                }
            }

            // Kill / Hit Notification Banner
            AnimatedVisibility(
                visible = hud.feedBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .padding(top = 12.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                hud.feedBanner?.let { banner ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AbyssVoid.copy(alpha = 0.85f),
                        border = BorderStroke(
                            1.dp,
                            if (banner.isCritical) EliminationCrimson else HazardAmber
                        )
                    ) {
                        Text(
                            text = banner.text,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (banner.isCritical) EliminationCrimson else HazardAmber,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 5. Bottom Combat HUD — Dual-Thumb Landscape FPS layout vs Portrait stacked layout
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left Thumb Cluster: Aim (ADS) + Reload/Ammo
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (hud.aimDownSights) HazardAmber.copy(alpha = 0.25f) else GlassPanel.copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, if (hud.aimDownSights) HazardAmber else NeonCyan),
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleAim)
                            .testTag("aim_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FilterCenterFocus,
                                contentDescription = "Toggle Aim Down Sights",
                                tint = if (hud.aimDownSights) HazardAmber else NeonCyan,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GlassPanel.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(width = 88.dp, height = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onReload)
                                .testTag("reload_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reload",
                                    tint = if (hud.reloading) HazardAmber else NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (hud.reloading) "LOAD" else "${hud.ammo}/${hud.maxAmmo}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IceWhite
                                )
                            }
                        }
                        if (hud.reloading) {
                            LinearProgressIndicator(
                                progress = { hud.reloadProgress },
                                color = HazardAmber,
                                trackColor = AbyssVoid,
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }

                // Center Bottom: Compact Weapon Switcher + HP & Shield Strip
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    WeaponSelectorStrip(
                        selectedWeapon = hud.selectedWeapon,
                        onSelectWeapon = onSelectWeapon
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AbyssVoid.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.widthIn(max = 320.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Column(modifier = Modifier.weight(1.3f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Favorite, null, tint = EliminationCrimson, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("HP", style = MaterialTheme.typography.labelSmall, color = SteelSlate)
                                }
                                Text(
                                    text = "${hud.playerHp}/${VirtualTarget.MAX_HP}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hud.playerHp <= VirtualTarget.MAX_HP / 4) EliminationCrimson else IceWhite
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { (hud.playerHp.toFloat() / VirtualTarget.MAX_HP).coerceIn(0f, 1f) },
                                color = if (hud.playerHp <= VirtualTarget.MAX_HP / 4) EliminationCrimson else NeonCyan,
                                trackColor = GlassPanel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Shield, null, tint = AegisTeal, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("SHD", style = MaterialTheme.typography.labelSmall, color = SteelSlate)
                                }
                                Text(
                                    text = "${hud.playerShield}/50",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AegisTeal
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { (hud.playerShield / 50f).coerceIn(0f, 1f) },
                                color = AegisTeal,
                                trackColor = GlassPanel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                    }
                }

                // Right Thumb Cluster: Large FIRE Trigger
                Box(contentAlignment = Alignment.Center) {
                    if (hud.cooldownFraction > 0.02f) {
                        CircularProgressIndicator(
                            progress = { 1f - hud.cooldownFraction },
                            color = NeonCyan,
                            trackColor = Color.Transparent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(90.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = when {
                            hud.reloading -> SteelSlate.copy(alpha = 0.35f)
                            isFireHeld && hud.selectedWeapon.isFullAuto -> HazardAmber
                            else -> NeonCyan
                        },
                        shadowElevation = 8.dp,
                        border = BorderStroke(3.dp, IceWhite.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        if (!latestHud.matchFinished) {
                                            latestTriggerShot(latestReticleX, latestReticleY)
                                            isFireHeld = true
                                            try {
                                                awaitRelease()
                                            } finally {
                                                isFireHeld = false
                                            }
                                        }
                                    }
                                )
                            }
                            .testTag("fire_button")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = "Fire virtual pulse",
                                tint = OnNeonDark,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = if (hud.selectedWeapon.isFullAuto) "AUTO" else "FIRE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = OnNeonDark
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Weapon Switcher Strip (Shotgun / SMG / Pistol / Rifle / Sniper)
                WeaponSelectorStrip(
                    selectedWeapon = hud.selectedWeapon,
                    onSelectWeapon = onSelectWeapon,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                // Controls Row: Reload / Aim / Fire
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Reload + Ammo Counter
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GlassPanel.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(width = 88.dp, height = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onReload)
                                .testTag("reload_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reload",
                                    tint = if (hud.reloading) HazardAmber else NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (hud.reloading) "LOAD" else "${hud.ammo}/${hud.maxAmmo}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IceWhite
                                )
                            }
                        }
                        if (hud.reloading) {
                            LinearProgressIndicator(
                                progress = { hud.reloadProgress },
                                color = HazardAmber,
                                trackColor = AbyssVoid,
                                modifier = Modifier
                                    .width(88.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                        }
                    }

                    // Center: Aim ADS Button
                    Surface(
                        shape = CircleShape,
                        color = if (hud.aimDownSights) HazardAmber.copy(alpha = 0.25f) else GlassPanel.copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, if (hud.aimDownSights) HazardAmber else NeonCyan),
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleAim)
                            .testTag("aim_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.FilterCenterFocus,
                                contentDescription = "Toggle Aim Down Sights",
                                tint = if (hud.aimDownSights) HazardAmber else NeonCyan,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    // Right: Primary FIRE Trigger Button
                    Box(contentAlignment = Alignment.Center) {
                        if (hud.cooldownFraction > 0.02f) {
                            CircularProgressIndicator(
                                progress = { 1f - hud.cooldownFraction },
                                color = NeonCyan,
                                trackColor = Color.Transparent,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(92.dp)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = when {
                                hud.reloading -> SteelSlate.copy(alpha = 0.35f)
                                isFireHeld && hud.selectedWeapon.isFullAuto -> HazardAmber
                                else -> NeonCyan
                            },
                            shadowElevation = 8.dp,
                            border = BorderStroke(3.dp, IceWhite.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            if (!latestHud.matchFinished) {
                                                latestTriggerShot(latestReticleX, latestReticleY)
                                                isFireHeld = true
                                                try {
                                                    awaitRelease()
                                                } finally {
                                                    isFireHeld = false
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag("fire_button")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GpsFixed,
                                    contentDescription = "Fire virtual pulse",
                                    tint = OnNeonDark,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = if (hud.selectedWeapon.isFullAuto) "AUTO" else "FIRE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnNeonDark
                                )
                            }
                        }
                    }
                }

                // Health & Shield Bars
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AbyssVoid.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // HP Bar
                        Column(modifier = Modifier.weight(1.3f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Favorite, null, tint = EliminationCrimson, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("HP", style = MaterialTheme.typography.labelSmall, color = SteelSlate)
                                }
                                Text(
                                    text = "${hud.playerHp}/${VirtualTarget.MAX_HP}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hud.playerHp <= VirtualTarget.MAX_HP / 4) EliminationCrimson else IceWhite
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (hud.playerHp.toFloat() / VirtualTarget.MAX_HP).coerceIn(0f, 1f) },
                                color = if (hud.playerHp <= VirtualTarget.MAX_HP / 4) EliminationCrimson else NeonCyan,
                                trackColor = GlassPanel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        // Shield Bar
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Shield, null, tint = AegisTeal, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("SHD", style = MaterialTheme.typography.labelSmall, color = SteelSlate)
                                }
                                Text(
                                    text = "${hud.playerShield}/50",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AegisTeal
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (hud.playerShield / 50f).coerceIn(0f, 1f) },
                                color = AegisTeal,
                                trackColor = GlassPanel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }

        // Winner / Defeat Announcement Overlay before transitioning to Match Result Screen
        if (hud.matchFinished) {
            val won = hud.winnerLabel == "VICTORY"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AbyssVoid.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = hud.winnerLabel,
                        style = MaterialTheme.typography.displayLarge,
                        color = if (won) NeonCyan else EliminationCrimson
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "TRANSMITTING MATCH TELEMETRY...",
                        style = MaterialTheme.typography.labelMedium,
                        color = SteelSlate
                    )
                }
            }
        }
    }
}

@Composable
private fun WeaponSelectorStrip(
    selectedWeapon: WeaponType,
    onSelectWeapon: (WeaponType) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WeaponType.entries.forEach { weapon ->
            val selected = weapon == selectedWeapon
            val accent = if (weapon.isHeavyAccent) HazardAmber else NeonCyan
            // Reserve 48.dp touch target height while keeping visual pill sleek
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectWeapon(weapon) }
                    .testTag("weapon_chip_${weapon.name.lowercase()}")
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) accent.copy(alpha = 0.24f) else AbyssVoid.copy(alpha = 0.72f),
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent else SteelSlate.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = weapon.shortName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = if (selected) accent else IceWhite.copy(alpha = 0.85f),
                            maxLines = 1
                        )
                        Text(
                            text = weapon.rangeTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) IceWhite else SteelSlate,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
