package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioCharcoal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class StudioParticle(
    val baseX: Float,
    val baseY: Float,
    val radiusDp: Float,
    val speed: Float,
    val driftAmplitude: Float,
    val phase: Float,
    val isBlue: Boolean,
    val maxAlpha: Float
)

private val StudioBlueGlow = Color(0xFF3B82F6)
private val StudioDeepBlue = Color(0xFF1D4ED8)

@Composable
fun CinematicStudioBackground(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val useStaticFallback = remember(context) {
        isLowPerformanceOrReducedMotion(context)
    }

    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner, useStaticFallback) {
        if (useStaticFallback) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val deltaSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        elapsedSeconds = (elapsedSeconds + deltaSec) % 3600f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    val particles = remember {
        List(26) { idx ->
            val seed = idx * 1.6180339f
            StudioParticle(
                baseX = ((idx * 37 + 13) % 100) / 100f,
                baseY = ((idx * 53 + 29) % 100) / 100f,
                radiusDp = 1.1f + (idx % 4) * 0.55f,
                speed = 0.012f + (idx % 5) * 0.004f,
                driftAmplitude = 0.018f + (idx % 3) * 0.009f,
                phase = seed * 2f,
                isBlue = idx % 3 == 1,
                maxAlpha = 0.09f + (idx % 4) * 0.04f
            )
        }
    }
    val wavePathOne = remember { Path() }
    val wavePathTwo = remember { Path() }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Base black & charcoal vertical gradient
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(StudioBlack, StudioCharcoal, StudioBlack)
                )
            )

            val t = if (useStaticFallback) 0.4f else elapsedSeconds

            // Soft flowing gold ambient light pool
            val goldCenter = Offset(
                x = w * (0.25f + 0.14f * cos(t * 0.18f)),
                y = h * (0.24f + 0.09f * sin(t * 0.14f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GoldPrimary.copy(alpha = 0.085f),
                        GoldBright.copy(alpha = 0.025f),
                        Color.Transparent
                    ),
                    center = goldCenter,
                    radius = maxOf(w, h) * 0.52f
                ),
                center = goldCenter,
                radius = maxOf(w, h) * 0.52f
            )

            // Soft flowing studio blue ambient light pool
            val blueCenter = Offset(
                x = w * (0.76f + 0.13f * sin(t * 0.15f + 1.4f)),
                y = h * (0.64f + 0.10f * cos(t * 0.12f + 0.8f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        StudioBlueGlow.copy(alpha = 0.085f),
                        StudioDeepBlue.copy(alpha = 0.025f),
                        Color.Transparent
                    ),
                    center = blueCenter,
                    radius = maxOf(w, h) * 0.56f
                ),
                center = blueCenter,
                radius = maxOf(w, h) * 0.56f
            )

            // Subtle abstract AI energy waves (lightweight 2-ribbon path)
            wavePathOne.reset()
            wavePathTwo.reset()
            val steps = 20
            val stepX = w / steps
            for (i in 0..steps) {
                val nx = i.toFloat() / steps
                val x = i * stepX
                val y1 = h * 0.42f +
                    sin(nx * 2f * PI.toFloat() + t * 0.35f) * (h * 0.045f) +
                    cos(nx * 4f * PI.toFloat() - t * 0.22f) * (h * 0.015f)
                val y2 = h * 0.54f +
                    cos(nx * 2.2f * PI.toFloat() - t * 0.28f + 1.1f) * (h * 0.04f)
                if (i == 0) {
                    wavePathOne.moveTo(x, y1)
                    wavePathTwo.moveTo(x, y2)
                } else {
                    wavePathOne.lineTo(x, y1)
                    wavePathTwo.lineTo(x, y2)
                }
            }

            drawPath(
                path = wavePathOne,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        GoldPrimary.copy(alpha = 0.07f),
                        StudioBlueGlow.copy(alpha = 0.075f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 2.2f.dp.toPx(), cap = StrokeCap.Round)
            )

            drawPath(
                path = wavePathTwo,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        StudioBlueGlow.copy(alpha = 0.06f),
                        GoldBright.copy(alpha = 0.055f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.6f.dp.toPx(), cap = StrokeCap.Round)
            )

            // Subtle drifting gold & blue micro-particles
            if (!useStaticFallback) {
                particles.forEach { p ->
                    val yNorm = ((p.baseY - t * p.speed) % 1f + 1f) % 1f
                    val xNorm = (p.baseX + sin(t * 0.45f + p.phase) * p.driftAmplitude).coerceIn(0.02f, 0.98f)
                    val edgeFade = sin(yNorm * PI.toFloat()).coerceIn(0f, 1f)
                    val alpha = p.maxAlpha * edgeFade
                    if (alpha > 0.005f) {
                        val color = if (p.isBlue) StudioBlueGlow else GoldBright
                        val center = Offset(xNorm * w, yNorm * h)
                        val r = p.radiusDp.dp.toPx()
                        drawCircle(
                            color = color.copy(alpha = alpha),
                            radius = r,
                            center = center
                        )
                    }
                }
            }
        }
    }
}

private fun isLowPerformanceOrReducedMotion(context: Context): Boolean {
    val lowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
        ?.isLowRamDevice == true
    val animatorScale = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    } catch (_: Exception) {
        1f
    }
    return lowRam || animatorScale == 0f
}
