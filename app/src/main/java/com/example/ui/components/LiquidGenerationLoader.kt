package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigoDeep
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.CrystalShadowCausticBlue
import com.example.ui.theme.CrystalShadowCausticPink
import com.example.ui.theme.CrystalShadowCausticViolet
import com.example.ui.theme.CrystalTopHighlight
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class LiquidRenderPhase(val label: String) {
    WAITING("Waiting"),
    PROCESSING("Processing"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

/**
 * Dimensional 3D Liquid Glass Loading & Status Card.
 * Displays ONLY real generation states (Waiting, Processing, Completed, Failed).
 * Never displays invented percentages — numeric progress is only shown if `reportedProgress`
 * comes directly from real backend telemetry.
 */
@Composable
fun LiquidGenerationCard(
    phase: LiquidRenderPhase,
    statusMessage: String,
    reportedProgress: Int? = null,
    onCancel: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onOpenPreview: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isActive = phase == LiquidRenderPhase.WAITING || phase == LiquidRenderPhase.PROCESSING

    val borderBrush = when (phase) {
        LiquidRenderPhase.WAITING, LiquidRenderPhase.PROCESSING -> GlassBrushes.activeCrystalBorder
        LiquidRenderPhase.COMPLETED -> Brush.linearGradient(
            listOf(CrystalTopHighlight, StatusSuccess.copy(alpha = 0.65f), AccentCyan.copy(alpha = 0.45f))
        )
        LiquidRenderPhase.FAILED -> Brush.linearGradient(
            listOf(CrystalTopHighlight, StatusError.copy(alpha = 0.55f), AccentPink.copy(alpha = 0.35f))
        )
    }

    val (chipBg, chipColor) = when (phase) {
        LiquidRenderPhase.WAITING -> StatusWarningContainer to StatusWarning
        LiquidRenderPhase.PROCESSING -> GlassPureWhite.copy(alpha = 0.90f) to AccentViolet
        LiquidRenderPhase.COMPLETED -> StatusSuccessContainer to StatusSuccess
        LiquidRenderPhase.FAILED -> StatusErrorContainer to StatusError
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(
                when (phase) {
                    LiquidRenderPhase.FAILED -> "generation_error_banner"
                    else -> "liquid_generation_card"
                }
            ),
        shape = RoundedCornerShape(26.dp),
        borderBrush = borderBrush,
        borderWidth = 1.4.dp,
        showEdgeLight = isActive,
        selected = isActive,
        elevation = 18.dp,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LiquidGlassOrb(
                phase = phase,
                reportedProgress = reportedProgress,
                modifier = Modifier.size(144.dp)
            )

            Surface(
                shape = CircleShape,
                color = chipBg,
                border = BorderStroke(1.dp, chipColor.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (phase) {
                            LiquidRenderPhase.WAITING -> Icons.Filled.HourglassTop
                            LiquidRenderPhase.PROCESSING -> Icons.Filled.MovieCreation
                            LiquidRenderPhase.COMPLETED -> Icons.Filled.CheckCircle
                            LiquidRenderPhase.FAILED -> Icons.Filled.ErrorOutline
                        },
                        contentDescription = null,
                        tint = chipColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = phase.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = chipColor
                    )
                }
            }

            Text(
                text = when (phase) {
                    LiquidRenderPhase.WAITING -> "Waiting in Render Queue"
                    LiquidRenderPhase.PROCESSING -> "Creating Your Video"
                    LiquidRenderPhase.COMPLETED -> "Video Ready"
                    LiquidRenderPhase.FAILED -> "Generation Failed"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            if (statusMessage.isNotBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            if (isActive && onCancel != null) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GlassBorderCool),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = GlassPureWhite.copy(alpha = 0.80f),
                        contentColor = TextSecondary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("liquid_generation_cancel_button")
                ) {
                    Text("Cancel", fontWeight = FontWeight.Medium)
                }
            }

            if (phase == LiquidRenderPhase.FAILED && onRetry != null) {
                GlassGradientButton(
                    onClick = onRetry,
                    height = 48.dp,
                    shape = RoundedCornerShape(14.dp),
                    showEdgeLight = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("liquid_generation_retry_button")
                ) {
                    Text(
                        text = "Retry Generation",
                        color = TextOnGradient,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (phase == LiquidRenderPhase.COMPLETED && onOpenPreview != null) {
                GlassGradientButton(
                    onClick = onOpenPreview,
                    height = 50.dp,
                    shape = RoundedCornerShape(15.dp),
                    brush = Brush.linearGradient(listOf(StatusSuccess, AccentCyan, AccentBlue)),
                    glowColor = StatusSuccess.copy(alpha = 0.30f),
                    showEdgeLight = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("liquid_open_player_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MovieCreation,
                        contentDescription = null,
                        tint = TextOnGradient,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Open Player",
                        color = TextOnGradient,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassOrb(
    phase: LiquidRenderPhase,
    reportedProgress: Int?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val isActive = phase == LiquidRenderPhase.WAITING || phase == LiquidRenderPhase.PROCESSING

    val infiniteTransition = rememberInfiniteTransition(label = "liquid_orb_motion")
    val primaryAngle = if (isActive && !reducedMotion) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (phase == LiquidRenderPhase.WAITING) 3600 else 2300,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "liquid_primary_angle"
        ).value
    } else 40f

    val secondaryAngle = if (isActive && !reducedMotion) {
        infiniteTransition.animateFloat(
            initialValue = 360f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "liquid_secondary_angle"
        ).value
    } else 180f

    val breathPhase = if (isActive && !reducedMotion) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "liquid_droplet_phase"
        ).value
    } else 0.5f

    val ringColors = when (phase) {
        LiquidRenderPhase.WAITING -> listOf(
            Color.Transparent,
            AccentCyan.copy(alpha = 0.55f),
            AccentBlue.copy(alpha = 0.85f),
            AccentLavender.copy(alpha = 0.65f),
            Color.Transparent
        )
        LiquidRenderPhase.PROCESSING -> listOf(
            Color.Transparent,
            AccentBlue.copy(alpha = 0.85f),
            AccentViolet.copy(alpha = 0.95f),
            AccentPink.copy(alpha = 0.88f),
            CrystalTopHighlight,
            Color.Transparent
        )
        LiquidRenderPhase.COMPLETED -> listOf(
            StatusSuccess,
            AccentCyan,
            AccentBlue,
            StatusSuccess
        )
        LiquidRenderPhase.FAILED -> listOf(
            StatusError.copy(alpha = 0.80f),
            AccentPink.copy(alpha = 0.70f),
            StatusError.copy(alpha = 0.80f)
        )
    }

    val shadowMod = if (reducedMotion) {
        Modifier
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = 16.dp,
            shape = CircleShape,
            clip = false,
            ambientColor = CrystalShadowCausticBlue,
            spotColor = when (phase) {
                LiquidRenderPhase.COMPLETED -> StatusSuccess.copy(alpha = 0.30f)
                LiquidRenderPhase.FAILED -> StatusError.copy(alpha = 0.28f)
                else -> CrystalShadowCausticViolet
            }
        )
    } else {
        Modifier.shadow(elevation = 8.dp, shape = CircleShape, clip = false)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().then(shadowMod)) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val outerR = minOf(w, h) * 0.44f
            val ringRadius = outerR * 0.93f
            val innerOrbR = outerR * 0.74f

            // Soft layered colored caustic shadow below the floating orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        when (phase) {
                            LiquidRenderPhase.COMPLETED -> StatusSuccess.copy(alpha = 0.24f)
                            LiquidRenderPhase.FAILED -> StatusError.copy(alpha = 0.22f)
                            else -> CrystalShadowCausticViolet.copy(alpha = 0.32f)
                        },
                        CrystalShadowCausticPink.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy + outerR * 0.26f),
                    radius = outerR * 1.15f
                ),
                radius = outerR * 1.15f,
                center = Offset(cx, cy + outerR * 0.26f)
            )

            // Outer translucent crystal glass ring track
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GlassPureWhite.copy(alpha = 0.75f),
                        Color(0xD8F1F4FF),
                        Color(0xA6E8ECFF)
                    ),
                    center = Offset(cx - outerR * 0.18f, cy - outerR * 0.22f),
                    radius = outerR * 1.2f
                ),
                radius = outerR,
                center = Offset(cx, cy)
            )
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(
                        CrystalTopHighlight,
                        AccentLavender.copy(alpha = 0.28f),
                        AccentBlue.copy(alpha = 0.20f)
                    )
                ),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )

            // Primary flowing liquid light ring (or determinate ring only if real backend progress exists)
            val arcTopLeft = Offset(cx - ringRadius, cy - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            if (reportedProgress != null && reportedProgress in 0..100 && isActive) {
                val sweep = (reportedProgress / 100f) * 360f
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(AccentBlue, AccentViolet, AccentPink, AccentCyan, AccentBlue),
                        center = Offset(cx, cy)
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round)
                )
            } else if (isActive) {
                rotate(primaryAngle, pivot = Offset(cx, cy)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = ringColors,
                            center = Offset(cx, cy)
                        ),
                        startAngle = 0f,
                        sweepAngle = 290f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            } else {
                drawCircle(
                    brush = Brush.sweepGradient(colors = ringColors, center = Offset(cx, cy)),
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.6.dp.toPx())
                )
            }

            // Secondary thin counter-rotating light thread
            if (isActive && !reducedMotion) {
                val threadR = ringRadius * 0.87f
                rotate(secondaryAngle, pivot = Offset(cx, cy)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                AccentCyan.copy(alpha = 0.65f),
                                CrystalTopHighlight.copy(alpha = 0.90f),
                                AccentPink.copy(alpha = 0.55f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy)
                        ),
                        startAngle = 0f,
                        sweepAngle = 155f,
                        useCenter = false,
                        topLeft = Offset(cx - threadR, cy - threadR),
                        size = Size(threadR * 2f, threadR * 2f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Dimensional crystal-dome center sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CrystalTopHighlight,
                        Color(0xF5F6F7FF),
                        when (phase) {
                            LiquidRenderPhase.COMPLETED -> StatusSuccessContainer
                            LiquidRenderPhase.FAILED -> StatusErrorContainer
                            else -> Color(0xFFE8EDFF)
                        },
                        AccentLavender.copy(alpha = 0.24f)
                    ),
                    center = Offset(cx - innerOrbR * 0.26f, cy - innerOrbR * 0.30f),
                    radius = innerOrbR * 1.38f
                ),
                radius = innerOrbR,
                center = Offset(cx, cy)
            )

            // Curved upper glass reflection arc inside the dome
            drawArc(
                brush = Brush.verticalGradient(
                    listOf(CrystalTopHighlight.copy(alpha = 0.95f), Color.Transparent)
                ),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - innerOrbR * 0.78f, cy - innerOrbR * 0.84f),
                size = Size(innerOrbR * 1.56f, innerOrbR * 0.92f),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Crisp specular rim on center sphere
            drawCircle(
                brush = Brush.verticalGradient(
                    listOf(
                        CrystalTopHighlight,
                        Color.Transparent,
                        AccentIndigoDeep.copy(alpha = 0.12f)
                    )
                ),
                radius = innerOrbR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Transparent water droplets forming & merging into the flowing liquid ring
            if (isActive && !reducedMotion) {
                for (i in 0 until 6) {
                    val baseAngleRad = Math.toRadians((primaryAngle * 0.65 + i * 60.0))
                    val detachPulse = (sin(breathPhase + i * 1.15f) + 1f) / 2f // 0..1
                    val radialOffset = ringRadius + (detachPulse * outerR * 0.14f) - (outerR * 0.03f)
                    val dropCenter = Offset(
                        x = cx + (cos(baseAngleRad) * radialOffset).toFloat(),
                        y = cy + (sin(baseAngleRad) * radialOffset).toFloat()
                    )
                    val dropR = (2.8f + detachPulse * 3.0f).dp.toPx()
                    val dropTint = when (i % 3) {
                        0 -> AccentBlue
                        1 -> AccentViolet
                        else -> AccentPink
                    }

                    // Translucent water droplet body
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CrystalTopHighlight.copy(alpha = 0.95f),
                                dropTint.copy(alpha = 0.48f),
                                dropTint.copy(alpha = 0.14f)
                            ),
                            center = Offset(dropCenter.x - dropR * 0.28f, dropCenter.y - dropR * 0.28f),
                            radius = dropR * 1.3f
                        ),
                        radius = dropR,
                        center = dropCenter
                    )
                    // Specular rim & pinpoint highlight
                    drawCircle(
                        color = CrystalTopHighlight.copy(alpha = 0.90f),
                        radius = dropR,
                        center = dropCenter,
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                    drawCircle(
                        color = CrystalTopHighlight,
                        radius = dropR * 0.26f,
                        center = Offset(dropCenter.x - dropR * 0.30f, dropCenter.y - dropR * 0.30f)
                    )
                }
            }
        }

        // Honest center readout: percentage ONLY if real backend reportedProgress is supplied
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (reportedProgress != null && isActive) {
                Text(
                    text = "$reportedProgress%",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = AccentIndigoDeep
                )
            } else {
                Icon(
                    imageVector = when (phase) {
                        LiquidRenderPhase.WAITING -> Icons.Filled.HourglassTop
                        LiquidRenderPhase.PROCESSING -> Icons.Filled.MovieCreation
                        LiquidRenderPhase.COMPLETED -> Icons.Filled.CheckCircle
                        LiquidRenderPhase.FAILED -> Icons.Filled.ErrorOutline
                    },
                    contentDescription = phase.label,
                    tint = when (phase) {
                        LiquidRenderPhase.COMPLETED -> StatusSuccess
                        LiquidRenderPhase.FAILED -> StatusError
                        LiquidRenderPhase.WAITING -> AccentBlue
                        LiquidRenderPhase.PROCESSING -> AccentViolet
                    },
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

/**
 * Formats a non-negative second count as `MM:SS` (e.g., 155 -> "02:35").
 */
internal fun formatEstimatedMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

/**
 * Full-screen cinematic liquid-glass live video generation timeline.
 * Shows ONLY real backend telemetry:
 * - Job ID, optional reference/first-frame thumbnail
 * - 4-step status timeline (Processing → Rendering → Finalizing → Completed / Failed)
 * - Numeric progress percentage ONLY when supplied by the backend
 * - Reliable ETA (`MM:SS`) ONLY when supplied by the backend
 * - Continue in Background & Cancel (or Retry on Failed)
 */
@Composable
fun CinematicVideoLoadingScreen(
    estimatedRemainingSeconds: Int?,
    onBackCancel: () -> Unit,
    modifier: Modifier = Modifier,
    jobId: String = "",
    providerTaskId: String = "",
    startedAtMillis: Long = System.currentTimeMillis(),
    connectionWarning: String? = null,
    thumbnailUri: String? = null,
    stage: String = "CONNECTING",
    progressPercent: Int? = null,
    statusMessage: String = "",
    errorMessage: String? = null,
    onContinueInBackground: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null
) {
    androidx.activity.compose.BackHandler(
        onBack = onContinueInBackground ?: onBackCancel
    )

    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }

    // Real live elapsed generation timer (MM:SS) derived strictly from actual start time.
    val elapsedSecondsState = androidx.compose.runtime.remember(startedAtMillis) {
        androidx.compose.runtime.mutableStateOf(
            ((System.currentTimeMillis() - startedAtMillis) / 1000L).coerceAtLeast(0L).toInt()
        )
    }
    androidx.compose.runtime.LaunchedEffect(startedAtMillis, stage) {
        val term = stage.uppercase() in setOf("COMPLETED", "FAILED", "CANCELLED")
        if (term) return@LaunchedEffect
        while (true) {
            elapsedSecondsState.value = ((System.currentTimeMillis() - startedAtMillis) / 1000L).coerceAtLeast(0L).toInt()
            kotlinx.coroutines.delay(1_000L)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "cinematic_timer_wave")
    val wavePhase = if (!reducedMotion) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        ).value
    } else 0.8f

    val ringRotation = if (!reducedMotion) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ring_rotation"
        ).value
    } else 35f

    val counterRotation = if (!reducedMotion) {
        infiniteTransition.animateFloat(
            initialValue = 360f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "counter_rotation"
        ).value
    } else 180f

    val wavePath1 = remember { androidx.compose.ui.graphics.Path() }
    val wavePath2 = remember { androidx.compose.ui.graphics.Path() }
    val wavePath3 = remember { androidx.compose.ui.graphics.Path() }

    val deepNavyTop = Color(0xFF030716)
    val deepNavyMid = Color(0xFF07112B)
    val deepNavyBot = Color(0xFF0B0E2A)
    val liquidBlue = Color(0xFF3B82F6)
    val liquidCyan = Color(0xFF22D3EE)
    val liquidPurple = Color(0xFF8B5CF6)
    val crystalWhite = Color(0xFFFFFFFF)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("cinematic_loading_screen")
    ) {
        // Deep navy cinematic background with flowing blue, purple, and cyan liquid waves
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(deepNavyTop, deepNavyMid, deepNavyBot)
                )
            )

            // Ambient radial liquid glow pools
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(liquidBlue.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(w * (0.2f + 0.12f * cos(wavePhase)), h * 0.24f),
                    radius = maxOf(w, h) * 0.56f
                ),
                center = Offset(w * (0.2f + 0.12f * cos(wavePhase)), h * 0.24f),
                radius = maxOf(w, h) * 0.56f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(liquidPurple.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(w * (0.82f + 0.10f * sin(wavePhase)), h * 0.58f),
                    radius = maxOf(w, h) * 0.58f
                ),
                center = Offset(w * (0.82f + 0.10f * sin(wavePhase)), h * 0.58f),
                radius = maxOf(w, h) * 0.58f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(liquidCyan.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(w * 0.5f, h * (0.86f + 0.04f * sin(wavePhase * 1.2f))),
                    radius = maxOf(w, h) * 0.48f
                ),
                center = Offset(w * 0.5f, h * (0.86f + 0.04f * sin(wavePhase * 1.2f))),
                radius = maxOf(w, h) * 0.48f
            )

            fun fillWave(
                path: androidx.compose.ui.graphics.Path,
                baseYRatio: Float,
                ampRatio: Float,
                freq: Float,
                phaseShift: Float
            ) {
                path.reset()
                val steps = 36
                val stepX = w / steps
                path.moveTo(0f, h)
                for (i in 0..steps) {
                    val nx = i.toFloat() / steps
                    val x = i * stepX
                    val y = h * baseYRatio +
                        sin(nx * freq * PI.toFloat() + wavePhase + phaseShift) * (h * ampRatio) +
                        cos(nx * (freq * 1.4f) * PI.toFloat() - wavePhase * 0.7f) * (h * ampRatio * 0.35f)
                    path.lineTo(x, y)
                }
                path.lineTo(w, h)
                path.close()
            }

            fillWave(wavePath1, 0.72f, 0.045f, 2.0f, 0.0f)
            drawPath(
                path = wavePath1,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        liquidBlue.copy(alpha = 0.24f),
                        liquidPurple.copy(alpha = 0.28f),
                        liquidCyan.copy(alpha = 0.20f)
                    )
                )
            )
            drawPath(
                path = wavePath1,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        liquidCyan.copy(alpha = 0.45f),
                        liquidPurple.copy(alpha = 0.45f),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.6.dp.toPx())
            )

            fillWave(wavePath2, 0.79f, 0.038f, 2.4f, 1.8f)
            drawPath(
                path = wavePath2,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        liquidPurple.copy(alpha = 0.30f),
                        liquidBlue.copy(alpha = 0.26f),
                        liquidCyan.copy(alpha = 0.24f)
                    )
                )
            )

            fillWave(wavePath3, 0.87f, 0.028f, 1.8f, 3.4f)
            drawPath(
                path = wavePath3,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        liquidCyan.copy(alpha = 0.22f),
                        liquidBlue.copy(alpha = 0.28f),
                        liquidPurple.copy(alpha = 0.24f)
                    )
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Header: LUFASH AI Logo + Job ID + Optional Video Thumbnail
            Column(
                modifier = Modifier.padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.size(60.dp),
                    shape = CircleShape,
                    color = crystalWhite.copy(alpha = 0.08f),
                    border = BorderStroke(
                        1.4.dp,
                        Brush.linearGradient(
                            listOf(
                                crystalWhite.copy(alpha = 0.65f),
                                liquidCyan.copy(alpha = 0.55f),
                                liquidPurple.copy(alpha = 0.50f)
                            )
                        )
                    )
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.ic_studio_emblem),
                        contentDescription = "Lufash AI",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp)
                            .clip(CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                }

                if (jobId.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = crystalWhite.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, crystalWhite.copy(alpha = 0.22f)),
                        modifier = Modifier.testTag("timeline_job_id_badge")
                    ) {
                        Text(
                            text = buildString {
                                append("JOB · ${jobId.take(16)}")
                                if (providerTaskId.isNotBlank()) {
                                    append(" · TASK ${providerTaskId.takeLast(8)}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFD6E2FF),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                if (!connectionWarning.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusWarning.copy(alpha = 0.24f),
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .testTag("timeline_connection_warning")
                    ) {
                        Text(
                            text = connectionWarning,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = crystalWhite,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (!thumbnailUri.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = crystalWhite.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, crystalWhite.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .size(width = 112.dp, height = 64.dp)
                            .testTag("timeline_video_thumbnail")
                    ) {
                        coil.compose.AsyncImage(
                            model = thumbnailUri,
                            contentDescription = "Video reference thumbnail",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    }
                }
            }

            // 2. Large Animated 3D Circular Liquid-Glass Elapsed Timer in the center
            val etaSeconds = estimatedRemainingSeconds?.coerceAtLeast(0)
            val elapsedSeconds = elapsedSecondsState.value
            val normalizedStage = stage.uppercase()
            val isFailed = normalizedStage == "FAILED" || normalizedStage == "CANCELLED"
            val validPercent = progressPercent?.coerceIn(0, 100)

            Box(
                modifier = Modifier
                    .size(248.dp)
                    .testTag("cinematic_timer_circle"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = minOf(size.width, size.height) * 0.46f
                    val ringR = outerR * 0.92f
                    val innerR = outerR * 0.79f

                    // Outer soft neon liquid halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                (if (isFailed) StatusError else liquidCyan).copy(alpha = 0.24f),
                                liquidPurple.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = outerR * 1.18f
                        ),
                        radius = outerR * 1.18f,
                        center = Offset(cx, cy)
                    )

                    // Thick outer glass bezel body
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                crystalWhite.copy(alpha = 0.16f),
                                liquidBlue.copy(alpha = 0.12f),
                                Color(0xCC0A1332)
                            ),
                            center = Offset(cx - outerR * 0.22f, cy - outerR * 0.28f),
                            radius = outerR * 1.35f
                        ),
                        radius = outerR,
                        center = Offset(cx, cy)
                    )

                    // Thick glowing glass edge rim
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                crystalWhite.copy(alpha = 0.85f),
                                (if (isFailed) StatusError else liquidCyan).copy(alpha = 0.65f),
                                liquidPurple.copy(alpha = 0.65f),
                                crystalWhite.copy(alpha = 0.35f)
                            )
                        ),
                        radius = outerR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.6.dp.toPx())
                    )

                    // Real progress arc ONLY when backend reports progressPercent; otherwise indeterminate spin
                    if (validPercent != null && !isFailed) {
                        val sweep = (validPercent / 100f) * 360f
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(liquidBlue, liquidCyan, liquidPurple, liquidBlue),
                                center = Offset(cx, cy)
                            ),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(cx - ringR, cy - ringR),
                            size = Size(ringR * 2f, ringR * 2f),
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        )
                    } else if (!isFailed) {
                        rotate(ringRotation, pivot = Offset(cx, cy)) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        liquidCyan,
                                        liquidBlue,
                                        liquidPurple,
                                        crystalWhite.copy(alpha = 0.92f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, cy)
                                ),
                                startAngle = 0f,
                                sweepAngle = if (etaSeconds != null) 300f else 220f,
                                useCenter = false,
                                topLeft = Offset(cx - ringR, cy - ringR),
                                size = Size(ringR * 2f, ringR * 2f),
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Counter-rotating fine glass caustic filament
                    if (!reducedMotion && !isFailed) {
                        val threadR = ringR * 0.90f
                        rotate(counterRotation, pivot = Offset(cx, cy)) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        liquidPurple.copy(alpha = 0.72f),
                                        crystalWhite.copy(alpha = 0.88f),
                                        liquidCyan.copy(alpha = 0.60f),
                                        Color.Transparent
                                    ),
                                    center = Offset(cx, cy)
                                ),
                                startAngle = 0f,
                                sweepAngle = 140f,
                                useCenter = false,
                                topLeft = Offset(cx - threadR, cy - threadR),
                                size = Size(threadR * 2f, threadR * 2f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Deep translucent inner dome
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xD814214A),
                                Color(0xEB081028),
                                Color(0xF5040818)
                            ),
                            center = Offset(cx - innerR * 0.25f, cy - innerR * 0.30f),
                            radius = innerR * 1.45f
                        ),
                        radius = innerR,
                        center = Offset(cx, cy)
                    )

                    // Curved top specular glass reflection arc
                    drawArc(
                        brush = Brush.verticalGradient(
                            colors = listOf(crystalWhite.copy(alpha = 0.62f), Color.Transparent)
                        ),
                        startAngle = 205f,
                        sweepAngle = 130f,
                        useCenter = false,
                        topLeft = Offset(cx - innerR * 0.82f, cy - innerR * 0.86f),
                        size = Size(innerR * 1.64f, innerR * 0.94f),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Crisp inner bevel
                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                crystalWhite.copy(alpha = 0.45f),
                                Color.Transparent,
                                liquidCyan.copy(alpha = 0.28f)
                            )
                        ),
                        radius = innerR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier.padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isFailed) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = "Failed",
                            tint = StatusError,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "Generation Failed",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = crystalWhite,
                            textAlign = TextAlign.Center
                        )
                    } else if (validPercent != null) {
                        Text(
                            text = "$validPercent%",
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = crystalWhite,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("cinematic_timer_percent")
                        )
                        Text(
                            text = "Elapsed ${formatEstimatedMmSs(elapsedSeconds)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFBFD4FF),
                            modifier = Modifier.testTag("cinematic_timer_elapsed")
                        )
                    } else {
                        Text(
                            text = "ELAPSED",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFBFD4FF),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = formatEstimatedMmSs(elapsedSeconds),
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                            color = crystalWhite,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("cinematic_timer_elapsed")
                        )
                    }

                    if (!isFailed) {
                        Text(
                            text = if (etaSeconds != null) {
                                "Provider ETA ${formatEstimatedMmSs(etaSeconds)}"
                            } else {
                                "Estimated completion unavailable"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFBFD4FF),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("cinematic_timer_unavailable")
                        )
                    }

                    Text(
                        text = when (normalizedStage) {
                            "ANALYZING_PROMPT" -> "Analyzing prompt..."
                            "SCANNING_CHARACTER" -> "Scanning reference character..."
                            "BUILDING_MOTION_PLAN" -> "Building motion plan..."
                            "PREPARING_TIMELINE" -> "Preparing timeline..."
                            "SCANNING_DEVICE" -> "Scanning device hardware..."
                            "CHECKING_COMPATIBILITY" -> "Checking model compatibility..."
                            "CONNECTING" -> "Connecting to Lufash server..."
                            "UPLOADING_REFERENCES" -> "Uploading reference frames..."
                            "QUEUED" -> "Waiting in server queue..."
                            "ACCEPTED" -> "Accepted by Lufash server..."
                            "GENERATING_FRAMES" -> "Generating video..."
                            "RENDERING", "ENCODING_MP4" -> "Generating video..."
                            "INSPECTING_VIDEO", "VERIFYING_MP4" -> "Inspecting video..."
                            "EXPORTING_MP4" -> "Exporting MP4..."
                            "FINALIZING" -> "Finalizing video..."
                            "DOWNLOADING" -> "Downloading MP4..."
                            "COMPLETED" -> "Completed!"
                            "CANCELLED" -> "Cancelled"
                            "FAILED" -> errorMessage?.take(72) ?: "Generation failed. Check engine status and retry."
                            else -> "Processing..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD6E2FF).copy(alpha = 0.90f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 3. Live 4-Step Timeline + Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_generation_timeline"),
                    shape = RoundedCornerShape(18.dp),
                    color = crystalWhite.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, crystalWhite.copy(alpha = 0.18f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val steps = listOf(
                            "QUEUED" to "Queued",
                            "PROCESSING" to "Generating",
                            "VERIFYING_MP4" to "Verifying",
                            "COMPLETED" to "Completed"
                        )
                        val activeIndex = when (normalizedStage) {
                            "COMPLETED" -> 3
                            "DOWNLOADING", "VERIFYING_MP4", "FINALIZING" -> 2
                            "PROCESSING", "GENERATING_FRAMES", "GENERATING_AUDIO", "RENDERING", "ENCODING_MP4", "ACCEPTED" -> 1
                            "FAILED", "CANCELLED" -> 1
                            else -> 0
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            steps.forEachIndexed { idx, (_, label) ->
                                val isDone = idx < activeIndex || normalizedStage == "COMPLETED"
                                val isCurrent = idx == activeIndex && !isFailed && normalizedStage != "COMPLETED"
                                val isFailedDot = isFailed && idx == activeIndex
                                val dotColor = when {
                                    isFailedDot -> StatusError
                                    isDone -> StatusSuccess
                                    isCurrent -> liquidCyan
                                    else -> crystalWhite.copy(alpha = 0.30f)
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (isCurrent || isFailedDot) 12.dp else 9.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = if (isFailedDot) "Failed" else label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isCurrent || isDone || isFailedDot) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (isCurrent || isDone || isFailedDot) crystalWhite else Color(0xFFA8B9E0),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        if (statusMessage.isNotBlank()) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD6E2FF).copy(alpha = 0.84f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text(
                            text = "Generation runs on the remote AI provider via your secure backend. Numeric progress is shown only when reported by the provider.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9DB4E0),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isFailed && onRetry != null) {
                        GlassGradientButton(
                            onClick = onRetry,
                            height = 48.dp,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("timeline_retry_button")
                        ) {
                            Text("Retry", color = TextOnGradient, fontWeight = FontWeight.Bold)
                        }
                    } else if (onContinueInBackground != null) {
                        OutlinedButton(
                            onClick = onContinueInBackground,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, crystalWhite.copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = crystalWhite.copy(alpha = 0.12f),
                                contentColor = crystalWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("timeline_background_button")
                        ) {
                            Text("Background", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onBackCancel,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = StatusError.copy(alpha = 0.16f),
                            contentColor = crystalWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("timeline_cancel_button")
                    ) {
                        Text("Cancel", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

