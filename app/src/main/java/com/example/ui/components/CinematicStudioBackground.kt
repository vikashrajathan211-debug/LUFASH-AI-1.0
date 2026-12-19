package com.example.ui.components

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
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.CrystalTopHighlight
import com.example.ui.theme.GlassMistLavender
import com.example.ui.theme.GlassMistRose
import com.example.ui.theme.GlassMistSky
import com.example.ui.theme.GlassPearlBase
import com.example.ui.theme.GlassPureWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientDroplet(
    val baseX: Float,
    val baseY: Float,
    val radiusDp: Float,
    val speed: Float,
    val driftAmplitude: Float,
    val phase: Float,
    val tintIndex: Int,
    val maxAlpha: Float
)

/**
 * Luminous pearl-white 3D atmospheric canvas featuring slow-drifting electric-blue,
 * violet, lavender, and pink light pools, delicate flowing refraction light lines,
 * and subtle transparent rising water-droplet reflections.
 * Respects reduced-motion and low-RAM settings with a clean static pearl fallback.
 */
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

    val droplets = remember {
        List(14) { idx ->
            val seed = idx * 1.6180339f
            AmbientDroplet(
                baseX = ((idx * 37 + 9) % 94 + 3) / 100f,
                baseY = ((idx * 53 + 13) % 100) / 100f,
                radiusDp = 3.2f + (idx % 4) * 1.7f,
                speed = 0.007f + (idx % 3) * 0.003f,
                driftAmplitude = 0.015f + (idx % 3) * 0.007f,
                phase = seed * 2f,
                tintIndex = idx % 4,
                maxAlpha = 0.24f + (idx % 3) * 0.06f
            )
        }
    }
    val ribbonOne = remember { Path() }
    val ribbonTwo = remember { Path() }
    val ribbonThree = remember { Path() }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // Dimensional pearl-white glass base wash
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        GlassPureWhite,
                        GlassPearlBase,
                        GlassMistSky.copy(alpha = 0.65f),
                        GlassMistLavender.copy(alpha = 0.56f),
                        GlassMistRose.copy(alpha = 0.42f)
                    )
                )
            )

            val t = if (useStaticFallback) 0.8f else elapsedSeconds
            val maxDim = maxOf(w, h)

            // Electric-blue / cyan luminous depth pool (top-left)
            val blueCenter = Offset(
                x = w * (0.16f + 0.14f * cos(t * 0.14f)),
                y = h * (0.14f + 0.08f * sin(t * 0.11f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentBlue.copy(alpha = 0.21f),
                        AccentCyan.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = blueCenter,
                    radius = maxDim * 0.58f
                ),
                center = blueCenter,
                radius = maxDim * 0.58f
            )

            // Rich violet / lavender atmospheric pool (mid-right)
            val violetCenter = Offset(
                x = w * (0.86f + 0.10f * sin(t * 0.12f + 1.1f)),
                y = h * (0.40f + 0.10f * cos(t * 0.10f + 0.6f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentLavender.copy(alpha = 0.25f),
                        AccentViolet.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = violetCenter,
                    radius = maxDim * 0.56f
                ),
                center = violetCenter,
                radius = maxDim * 0.56f
            )

            // Soft rose / pastel pink luminous pool (bottom-left)
            val pinkCenter = Offset(
                x = w * (0.24f + 0.14f * sin(t * 0.10f + 2.3f)),
                y = h * (0.82f + 0.08f * cos(t * 0.13f + 0.4f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentPink.copy(alpha = 0.18f),
                        GlassMistRose.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = pinkCenter,
                    radius = maxDim * 0.54f
                ),
                center = pinkCenter,
                radius = maxDim * 0.54f
            )

            // Flowing iridescent glass light lines (lightweight 3-path stroke)
            ribbonOne.reset()
            ribbonTwo.reset()
            ribbonThree.reset()
            val steps = 22
            val stepX = w / steps
            for (i in 0..steps) {
                val nx = i.toFloat() / steps
                val x = i * stepX
                val y1 = h * 0.28f +
                    sin(nx * 2f * PI.toFloat() + t * 0.22f) * (h * 0.044f) +
                    cos(nx * 3.5f * PI.toFloat() - t * 0.15f) * (h * 0.015f)
                val y2 = h * 0.54f +
                    cos(nx * 2.1f * PI.toFloat() - t * 0.19f + 1.0f) * (h * 0.040f)
                val y3 = h * 0.78f +
                    sin(nx * 1.9f * PI.toFloat() + t * 0.16f + 2.1f) * (h * 0.032f)
                if (i == 0) {
                    ribbonOne.moveTo(x, y1)
                    ribbonTwo.moveTo(x, y2)
                    ribbonThree.moveTo(x, y3)
                } else {
                    ribbonOne.lineTo(x, y1)
                    ribbonTwo.lineTo(x, y2)
                    ribbonThree.lineTo(x, y3)
                }
            }

            drawPath(
                path = ribbonOne,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        AccentBlue.copy(alpha = 0.16f),
                        AccentViolet.copy(alpha = 0.18f),
                        AccentPink.copy(alpha = 0.14f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = ribbonTwo,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        AccentCyan.copy(alpha = 0.14f),
                        AccentLavender.copy(alpha = 0.17f),
                        AccentPink.copy(alpha = 0.11f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = ribbonThree,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        AccentPink.copy(alpha = 0.13f),
                        AccentBlue.copy(alpha = 0.14f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Refined translucent rising water-droplet reflections (paused on reduced-motion)
            if (!useStaticFallback) {
                droplets.forEach { drop ->
                    val yNorm = ((drop.baseY - t * drop.speed) % 1f + 1f) % 1f
                    val xNorm = (drop.baseX + sin(t * 0.28f + drop.phase) * drop.driftAmplitude)
                        .coerceIn(0.04f, 0.96f)
                    val edgeFade = sin(yNorm * PI.toFloat()).coerceIn(0f, 1f)
                    val alpha = drop.maxAlpha * edgeFade
                    if (alpha > 0.02f) {
                        val center = Offset(xNorm * w, yNorm * h)
                        val r = drop.radiusDp.dp.toPx()
                        val tint = when (drop.tintIndex) {
                            0 -> AccentBlue
                            1 -> AccentLavender
                            2 -> AccentPink
                            else -> AccentCyan
                        }
                        // Translucent sphere body
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    CrystalTopHighlight.copy(alpha = alpha * 1.4f),
                                    tint.copy(alpha = alpha * 0.45f),
                                    Color.Transparent
                                ),
                                center = Offset(center.x - r * 0.28f, center.y - r * 0.28f),
                                radius = r * 1.3f
                            ),
                            radius = r,
                            center = center
                        )
                        // Thin refractive glass rim
                        drawCircle(
                            color = CrystalTopHighlight.copy(alpha = alpha * 1.15f),
                            radius = r,
                            center = center,
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                        // Crisp specular glint
                        drawCircle(
                            color = CrystalTopHighlight.copy(alpha = (alpha * 2.2f).coerceAtMost(0.9f)),
                            radius = r * 0.24f,
                            center = Offset(center.x - r * 0.30f, center.y - r * 0.30f)
                        )
                    }
                }
            }
        }
    }
}
