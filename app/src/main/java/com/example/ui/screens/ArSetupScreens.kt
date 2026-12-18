package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.game.SimulatedArenaAnchor
import com.example.ui.components.ArCameraViewport
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonOutlineButton
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalBackground
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.HazardAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SteelSlate
import kotlinx.coroutines.delay

@Composable
fun CameraPermissionScreen(
    onPermissionResult: (granted: Boolean) -> Unit,
    onContinueSimulated: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var deniedOnce by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onPermissionResult(true)
        } else {
            deniedOnce = true
        }
    }

    LaunchedEffect(Unit) {
        val alreadyGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) {
            onPermissionResult(true)
        }
    }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Camera Access",
                subtitle = "AR Viewport Consent",
                onBack = onBack
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(NeonCyan.copy(alpha = 0.14f))
                        .border(1.5.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Camera Permission",
                        tint = NeonCyan,
                        modifier = Modifier.size(54.dp)
                    )
                }

                Text(
                    text = "ENABLE AR CAMERA VIEW",
                    style = MaterialTheme.typography.headlineLarge,
                    color = IceWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Phantom Strike displays a live camera backdrop so virtual opponents and tactical markers overlay your environment.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = SteelSlate,
                    textAlign = TextAlign.Center
                )

                GlassCard(borderColor = AegisTeal.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                    PrivacyBullet(Icons.Default.Lock, "Foreground only — never accesses camera in background.")
                    Spacer(modifier = Modifier.height(10.dp))
                    PrivacyBullet(Icons.Default.VideocamOff, "Zero recording or streaming without explicit opt-in.")
                    Spacer(modifier = Modifier.height(10.dp))
                    PrivacyBullet(Icons.Default.LocationOff, "No GPS or background location tracking required.")
                }

                if (deniedOnce) {
                    Surface(
                        color = HazardAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, HazardAmber.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Camera permission declined. You can continue immediately in Simulated Tactical AR Grid mode with all combat mechanics active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HazardAmber,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeonPrimaryButton(
                    text = "Allow AR Camera",
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    icon = Icons.Default.CameraAlt,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "grant_camera_button"
                )
                NeonOutlineButton(
                    text = "Continue Simulated Grid",
                    onClick = onContinueSimulated,
                    accentColor = SteelSlate,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "skip_camera_button"
                )
            }
        }
    }
}

@Composable
private fun PrivacyBullet(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = AegisTeal, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = IceWhite)
    }
}

@Composable
fun ArenaCalibrationScreen(
    cameraEnabled: Boolean,
    initialAnchor: SimulatedArenaAnchor,
    onSaveAnchor: (yaw: Float, pitch: Float, scale: Float, qrLocked: Boolean) -> Unit,
    onDeployBattle: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var yaw by remember { mutableFloatStateOf(initialAnchor.yawOffsetDeg) }
    var pitch by remember { mutableFloatStateOf(initialAnchor.pitchOffsetDeg) }
    var scale by remember { mutableFloatStateOf(initialAnchor.scaleFactor) }
    var scanning by remember { mutableStateOf(false) }
    var qrLocked by remember { mutableStateOf(initialAnchor.qrLocked) }

    val transition = rememberInfiniteTransition(label = "qr_scan")
    val scanLine by transition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "scan_line"
    )

    LaunchedEffect(scanning) {
        if (scanning) {
            delay(1500L)
            scanning = false
            qrLocked = true
            onSaveAnchor(yaw, pitch, scale, true)
        }
    }

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TacticalTopBar(
                title = "Arena Calibration",
                subtitle = if (qrLocked) "QR Anchor Locked (Simulated)" else "Align Shared Marker",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live Camera / QR Viewfinder Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            1.5.dp,
                            if (qrLocked) AegisTeal else NeonCyan.copy(alpha = 0.65f),
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    if (cameraEnabled) {
                        ArCameraViewport(
                            cameraEnabled = true,
                            overlayIntensity = 0.7f,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_ar_calibration),
                            contentDescription = "Simulated AR calibration marker",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Corner bracket reticle
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val color = if (qrLocked) AegisTeal else NeonCyan
                        val margin = size.minDimension * 0.18f
                        val len = 28.dp.toPx()
                        val sw = 3.dp.toPx()
                        // Top-left
                        drawLine(color, Offset(margin, margin), Offset(margin + len, margin), sw)
                        drawLine(color, Offset(margin, margin), Offset(margin, margin + len), sw)
                        // Top-right
                        drawLine(color, Offset(size.width - margin, margin), Offset(size.width - margin - len, margin), sw)
                        drawLine(color, Offset(size.width - margin, margin), Offset(size.width - margin, margin + len), sw)
                        // Bottom-left
                        drawLine(color, Offset(margin, size.height - margin), Offset(margin + len, size.height - margin), sw)
                        drawLine(color, Offset(margin, size.height - margin), Offset(margin, size.height - margin - len), sw)
                        // Bottom-right
                        drawLine(color, Offset(size.width - margin, size.height - margin), Offset(size.width - margin - len, size.height - margin), sw)
                        drawLine(color, Offset(size.width - margin, size.height - margin), Offset(size.width - margin, size.height - margin - len), sw)

                        if (scanning) {
                            val y = margin + (size.height - 2 * margin) * scanLine
                            drawLine(NeonCyan, Offset(margin, y), Offset(size.width - margin, y), 2.5.dp.toPx())
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        StatusBadge(
                            text = if (qrLocked) "LOCKED" else if (scanning) "SCANNING..." else "SIMULATED ANCHOR",
                            color = if (qrLocked) AegisTeal else NeonCyan
                        )
                    }
                    if (qrLocked) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AbyssVoid.copy(alpha = 0.78f))
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = AegisTeal, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ARENA ANCHOR SYNCED", style = MaterialTheme.typography.labelMedium, color = AegisTeal)
                            }
                        }
                    }
                }

                // Transparent Engineering Note
                GlassCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                    Text(
                        text = "PROTOTYPE SPATIAL TRACKING NOTE",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricBlue
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "This MVP uses modular simulated shared arena positions and QR marker alignment. Ordinary camera feeds do not provide true metric 3D localization; the anchor interface is structured for drop-in Google ARCore / Unity AR Foundation upgrades.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSlate
                    )
                }

                // Manual Calibration Fallback Controls
                GlassCard(borderColor = GlassBorder) {
                    Text(
                        text = "MANUAL CALIBRATION FALLBACK",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    CalibrationSlider(
                        label = "Compass Yaw Offset",
                        valueText = "${yaw.toInt()}°",
                        value = yaw,
                        range = -45f..45f,
                        onChange = { yaw = it; onSaveAnchor(yaw, pitch, scale, qrLocked) }
                    )
                    CalibrationSlider(
                        label = "Horizon Pitch",
                        valueText = "${pitch.toInt()}°",
                        value = pitch,
                        range = -20f..20f,
                        onChange = { pitch = it; onSaveAnchor(yaw, pitch, scale, qrLocked) }
                    )
                    CalibrationSlider(
                        label = "Target Scale",
                        valueText = String.format("%.2fx", scale),
                        value = scale,
                        range = 0.7f..1.4f,
                        onChange = { scale = it; onSaveAnchor(yaw, pitch, scale, qrLocked) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeonOutlineButton(
                    text = if (scanning) "Scanning QR Marker..." else if (qrLocked) "Re-Scan QR Marker" else "Scan QR Arena Marker",
                    onClick = { scanning = true },
                    icon = Icons.Default.QrCodeScanner,
                    enabled = !scanning,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "scan_qr_button"
                )
                NeonPrimaryButton(
                    text = "Deploy To AR Battle",
                    onClick = {
                        onSaveAnchor(yaw, pitch, scale, qrLocked)
                        onDeployBattle()
                    },
                    icon = Icons.Default.PlayArrow,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "calibration_deploy_button"
                )
            }
        }
    }
}

@Composable
private fun CalibrationSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = IceWhite)
        Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = NeonCyan)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        colors = SliderDefaults.colors(
            thumbColor = NeonCyan,
            activeTrackColor = NeonCyan,
            inactiveTrackColor = ElectricBlue.copy(alpha = 0.3f)
        )
    )
}
