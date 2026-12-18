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
import androidx.compose.runtime.remember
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
import com.example.game.VirtualTarget
import com.example.ui.components.ArCameraViewport
import com.example.ui.components.StatusBadge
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
    onMatchComplete: () -> Unit
) {
    BackHandler(onBack = onExitBattle)
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val haptics = LocalHapticFeedback.current
    var reticleX by remember { mutableFloatStateOf(0.5f) }
    var reticleY by remember { mutableFloatStateOf(0.42f) }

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

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(AbyssVoid)) {
        val isLandscape = maxWidth > maxHeight
        // 1. Live CameraX Feed or Simulated Tactical AR Arena Grid
        ArCameraViewport(
            cameraEnabled = hud.cameraActive,
            overlayIntensity = overlayIntensity,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Interactive Battlefield Canvas (targets, tracers, hit markers, reticle)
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
                        val hit = onFire(nx, ny)
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(
                                if (hit) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                            )
                        }
                    }
                }
        ) {
            val nowMs = System.currentTimeMillis()
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Draw virtual projectile tracers from bottom center muzzle to shot point
                hud.tracers.forEach { tracer ->
                    val age = ((nowMs - tracer.createdAtMs).coerceIn(0L, 240L)) / 240f
                    val alpha = (1f - age).coerceIn(0f, 1f)
                    val end = Offset(tracer.targetNormX * w, tracer.targetNormY * h)
                    val start = Offset(w * 0.5f, h * 0.86f)
                    val beamColor = if (tracer.hit) NeonCyan else ElectricBlue
                    drawLine(
                        color = beamColor.copy(alpha = alpha * 0.9f),
                        start = start,
                        end = end,
                        strokeWidth = (if (tracer.hit) 4.dp else 2.5.dp).toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = (if (tracer.hit) HazardAmber else NeonCyan).copy(alpha = alpha),
                        radius = (if (tracer.hit) 14.dp else 6.dp).toPx() * (0.6f + age * 0.8f),
                        center = end
                    )
                }

                // Draw Virtual Opponents / Targets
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
            }

            // Target Callsign Labels positioned in sync with Canvas targets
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

                // Center Bottom: Compact HP & Shield Strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AbyssVoid.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        .widthIn(max = 320.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    text = "${hud.playerHp}/100",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hud.playerHp <= 25) EliminationCrimson else IceWhite
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { (hud.playerHp / 100f).coerceIn(0f, 1f) },
                                color = if (hud.playerHp <= 25) EliminationCrimson else NeonCyan,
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
                        color = if (hud.reloading) SteelSlate.copy(alpha = 0.35f) else NeonCyan,
                        shadowElevation = 8.dp,
                        border = BorderStroke(3.dp, IceWhite.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !hud.matchFinished) {
                                val hit = onFire(reticleX, reticleY)
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(
                                        if (hit) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                                    )
                                }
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
                                text = "FIRE",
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
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            color = if (hud.reloading) SteelSlate.copy(alpha = 0.35f) else NeonCyan,
                            shadowElevation = 8.dp,
                            border = BorderStroke(3.dp, IceWhite.copy(alpha = 0.85f)),
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !hud.matchFinished) {
                                    val hit = onFire(reticleX, reticleY)
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(
                                            if (hit) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                                        )
                                    }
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
                                    text = "FIRE",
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
                                    text = "${hud.playerHp}/100",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hud.playerHp <= 25) EliminationCrimson else IceWhite
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (hud.playerHp / 100f).coerceIn(0f, 1f) },
                                color = if (hud.playerHp <= 25) EliminationCrimson else NeonCyan,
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
