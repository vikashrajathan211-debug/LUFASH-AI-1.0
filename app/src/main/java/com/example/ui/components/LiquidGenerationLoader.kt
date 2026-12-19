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
