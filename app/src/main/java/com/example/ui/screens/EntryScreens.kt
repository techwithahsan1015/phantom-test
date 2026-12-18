package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.ui.components.GlassCard
import com.example.ui.components.NeonPrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalBackground
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.AegisTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EliminationCrimson
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.SteelSlate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val transition = rememberInfiniteTransition(label = "splash_pulse")
    val ringScale by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
        label = "ring_scale"
    )
    val sweepY by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep_y"
    )

    LaunchedEffect(Unit) {
        delay(1200L)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize().background(AbyssVoid)) {
        Image(
            painter = painterResource(id = R.drawable.img_splash_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.65f
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            AbyssVoid.copy(alpha = 0.45f),
                            AbyssVoid.copy(alpha = 0.25f),
                            AbyssVoid.copy(alpha = 0.85f)
                        )
                    )
                )
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height * 0.42f
            val cx = size.width / 2f
            drawCircle(
                color = NeonCyan.copy(alpha = 0.22f),
                radius = 128.dp.toPx() * ringScale,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = ElectricBlue.copy(alpha = 0.16f),
                radius = 96.dp.toPx() * (2f - ringScale),
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx())
            )
            val lineY = size.height * sweepY
            drawLine(
                color = NeonCyan.copy(alpha = 0.28f),
                start = Offset(0f, lineY),
                end = Offset(size.width, lineY),
                strokeWidth = 2.dp.toPx()
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .border(2.dp, NeonCyan, CircleShape)
                    .background(AbyssVoid.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Phantom Strike Emblem",
                    tint = NeonCyan,
                    modifier = Modifier.size(62.dp)
                )
            }
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = "PHANTOM STRIKE",
                style = MaterialTheme.typography.displayLarge,
                color = IceWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            StatusBadge(text = "AR MULTIPLAYER BATTLE", color = NeonCyan)
            Spacer(modifier = Modifier.height(48.dp))
            CircularProgressIndicator(
                color = NeonCyan,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "INITIALIZING TACTICAL UPLINK",
                style = MaterialTheme.typography.labelSmall,
                color = SteelSlate
            )
        }
    }
}

private data class OnboardingPage(
    val tag: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val showCalibrationImage: Boolean = false
)

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    val pages = remember {
        listOf(
            OnboardingPage(
                tag = "PHASE 01 // AR COMBAT",
                title = "Virtual Battlefields Anywhere",
                description = "Transform your space with a live camera HUD, virtual targets, pulse tracers, 20-damage hit detection, shields, and eliminations.",
                icon = Icons.Default.MyLocation
            ),
            OnboardingPage(
                tag = "PHASE 02 // SQUAD SYNC",
                title = "Private Multiplayer Rooms",
                description = "Create a 6-character Room ID, invite 2–4 operators, sync Ready status, health, shields, and live combat events via Cloud Firestore.",
                icon = Icons.Default.Groups
            ),
            OnboardingPage(
                tag = "PHASE 03 // CALIBRATION & SAFETY",
                title = "Simulated AR Anchors & Privacy",
                description = "Zero real weapons or projectiles. Uses consent-only camera preview, manual or QR calibration fallback, and never tracks background location.",
                icon = Icons.Default.QrCodeScanner,
                showCalibrationImage = true
            )
        )
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()

    TacticalBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(text = "BRIEFING", color = NeonCyan)
                TextButton(
                    onClick = onComplete,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = "SKIP",
                        style = MaterialTheme.typography.labelLarge,
                        color = SteelSlate
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { pageIndex ->
                val page = pages[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (page.showCalibrationImage) {
                        Image(
                            painter = painterResource(id = R.drawable.img_ar_calibration),
                            contentDescription = "AR QR Calibration Grid",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.5.dp, GlassBorder, RoundedCornerShape(20.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(150.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(NeonCyan.copy(alpha = 0.25f), ElectricBlue.copy(alpha = 0.08f), Color.Transparent)
                                    )
                                )
                                .border(2.dp, NeonCyan.copy(alpha = 0.65f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = page.title,
                                tint = NeonCyan,
                                modifier = Modifier.size(68.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(30.dp))
                    Text(
                        text = page.tag,
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = page.title.uppercase(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = IceWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = SteelSlate,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 360.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 28.dp else 8.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) NeonCyan else SteelSlate.copy(alpha = 0.35f))
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            NeonPrimaryButton(
                text = if (pagerState.currentPage == pages.lastIndex) "Enter Command" else "Next Briefing",
                onClick = {
                    if (pagerState.currentPage == pages.lastIndex) {
                        onComplete()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                testTag = "onboarding_next_button"
            )
        }
    }
}

@Composable
fun AuthScreen(
    firebaseReady: Boolean = true,
    onAuthSuccess: () -> Unit,
    onPlayOfflinePractice: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        try {
            CredentialManager.create(context)
        } catch (_: Exception) {
            null
        }
    }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(firebaseReady) {
        if (firebaseReady && credentialManager != null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope,
                suggestAllAccountsFallback = true,
                onPromptStateChanged = { active -> isLoading = active }
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(AbyssVoid)) {
        Image(
            painter = painterResource(id = R.drawable.img_splash_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = 0.5f
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            AbyssVoid.copy(alpha = 0.55f),
                            AbyssVoid.copy(alpha = 0.72f),
                            AbyssVoid.copy(alpha = 0.94f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .border(2.dp, NeonCyan, CircleShape)
                        .background(AbyssVoid.copy(alpha = 0.75f)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_operator_avatar),
                        contentDescription = "Operator Emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "PHANTOM STRIKE",
                    style = MaterialTheme.typography.displayMedium,
                    color = IceWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "AUTHENTICATE TO DEPLOY",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan
                )
            }

            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                borderColor = NeonCyan.copy(alpha = 0.45f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = AegisTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "SECURE CLOUD IDENTITY",
                        style = MaterialTheme.typography.labelMedium,
                        color = AegisTeal
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (firebaseReady) {
                        "Sign in with Google for online cloud rooms and rankings, or play offline LAN multiplayer over Wi-Fi / Hotspot."
                    } else {
                        "Cloud sign-in is not bundled in this APK (missing google-services.json). Launch Offline Arena below to play Solo or LAN Multiplayer with friends over Wi-Fi / Hotspot."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SteelSlate
                )
                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = EliminationCrimson.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EliminationCrimson.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = EliminationCrimson,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                if (!firebaseReady) {
                    NeonPrimaryButton(
                        text = "Play Offline & LAN",
                        onClick = onPlayOfflinePractice,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "offline_practice_button"
                    )
                } else {
                    Button(
                        onClick = {
                            val cm = credentialManager
                            if (cm == null) {
                                errorMessage = "Credential Manager unavailable on this device."
                                return@Button
                            }
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = cm,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = OnNeonDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = OnNeonDark,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "SIGN IN WITH GOOGLE",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        onClick = onPlayOfflinePractice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_lan_secondary_button")
                    ) {
                        Text(
                            text = "OFFLINE LAN MULTIPLAYER (NO LOGIN)",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonCyan
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Simulated virtual combat only • No real weapons • Camera requires explicit consent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelSlate.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
