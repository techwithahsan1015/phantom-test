package com.example.ui.components

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import java.util.concurrent.Executors

/**
 * Reusable live CameraX viewfinder. Falls back gracefully to a futuristic
 * simulated AR grid arena whenever camera permission is denied or hardware
 * camera is unavailable (e.g., emulators without camera stream).
 */
@Composable
fun ArCameraViewport(
    cameraEnabled: Boolean,
    overlayIntensity: Float = 0.85f,
    visionAnalyzer: ImageAnalysis.Analyzer? = null,
    onViewportSizeChanged: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    if (cameraEnabled) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val previewView = remember {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }
        val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }

        DisposableEffect(lifecycleOwner, visionAnalyzer) {
            var provider: ProcessCameraProvider? = null
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val camProvider = future.get()
                    provider = camProvider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    camProvider.unbindAll()
                    if (visionAnalyzer != null) {
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { it.setAnalyzer(analyzerExecutor, visionAnalyzer) }
                        camProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    } else {
                        camProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview
                        )
                    }
                } catch (e: Exception) {
                    Log.w("ArCamera", "CameraX preview unavailable: ${e.message}")
                }
            }, ContextCompat.getMainExecutor(context))

            onDispose {
                try {
                    provider?.unbindAll()
                } catch (_: Exception) {
                }
            }
        }

        DisposableEffect(Unit) {
            onDispose { analyzerExecutor.shutdown() }
        }

        Box(modifier = modifier.onSizeChanged { onViewportSizeChanged(it.width, it.height) }) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            // Subtle tactical vignette tint over live feed for HUD readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                AbyssVoid.copy(alpha = 0.45f),
                                Color.Transparent,
                                AbyssVoid.copy(alpha = 0.55f)
                            )
                        )
                    )
            )
            SimulatedArGridOverlay(alpha = overlayIntensity * 0.28f)
        }
    } else {
        // Fallback Simulated Tactical AR Arena backdrop
        Box(
            modifier = modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF040D1B),
                        Color(0xFF091A30),
                        Color(0xFF030811)
                    )
                )
            )
        ) {
            SimulatedArGridOverlay(alpha = overlayIntensity * 0.72f)
        }
    }
}

@Composable
private fun SimulatedArGridOverlay(alpha: Float) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val horizonY = size.height * 0.46f
        val cyanLine = NeonCyan.copy(alpha = 0.22f * alpha)
        val blueLine = ElectricBlue.copy(alpha = 0.18f * alpha)

        // Perspective floor grid lines
        val columns = 10
        for (i in 0..columns) {
            val topX = size.width * (0.2f + (i.toFloat() / columns) * 0.6f)
            val botX = size.width * (-0.3f + (i.toFloat() / columns) * 1.6f)
            drawLine(cyanLine, Offset(topX, horizonY), Offset(botX, size.height), strokeWidth = 1.5f)
        }
        val rows = 7
        for (r in 1..rows) {
            val t = (r.toFloat() / rows)
            val y = horizonY + (size.height - horizonY) * (t * t)
            drawLine(cyanLine, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2f)
        }
        // Horizon line
        drawLine(
            NeonCyan.copy(alpha = 0.35f * alpha),
            Offset(0f, horizonY),
            Offset(size.width, horizonY),
            strokeWidth = 2f
        )
        // Subtle atmospheric corner arcs
        drawCircle(
            color = blueLine,
            radius = size.minDimension * 0.42f,
            center = Offset(size.width / 2f, horizonY)
        )
    }
}
