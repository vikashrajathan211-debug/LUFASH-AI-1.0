package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigoAdmin
import com.example.ui.theme.AccentIndigoDeep
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentPinkSoft
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.CrystalInnerShadow
import com.example.ui.theme.CrystalShadowCausticBlue
import com.example.ui.theme.CrystalShadowCausticPink
import com.example.ui.theme.CrystalShadowCausticViolet
import com.example.ui.theme.CrystalShadowDeep
import com.example.ui.theme.CrystalTopHighlight
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.GlassShadowAmbient
import com.example.ui.theme.GlassShadowSpot
import com.example.ui.theme.GlassSurfaceStrong
import com.example.ui.theme.TextOnGradient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.cos
import kotlin.math.sin

object GlassBrushes {
    val primaryAction = Brush.linearGradient(
        colors = listOf(AccentBlue, AccentViolet, AccentPink)
    )

    val secondaryAccent = Brush.linearGradient(
        colors = listOf(AccentCyan, AccentBlue, AccentLavender)
    )

    val adminAction = Brush.linearGradient(
        colors = listOf(AccentIndigoDeep, AccentIndigoAdmin, AccentBlue)
    )

    val cardSheen = Brush.linearGradient(
        colors = listOf(
            Color(0xF7FFFFFF),
            Color(0xE0FBFBFF),
            Color(0xDAF3F5FF),
            Color(0xE6FDF7FC)
        )
    )

    val adminCardSheen = Brush.linearGradient(
        colors = listOf(
            Color(0xF5F6F8FF),
            Color(0xE8F1F4FF),
            Color(0xE6F4F2FF)
        )
    )

    val specularBorder = Brush.linearGradient(
        colors = listOf(
            CrystalTopHighlight,
            AccentBlue.copy(alpha = 0.22f),
            AccentLavender.copy(alpha = 0.30f),
            CrystalTopHighlight.copy(alpha = 0.88f),
            AccentPink.copy(alpha = 0.20f)
        )
    )

    val activeCrystalBorder = Brush.linearGradient(
        colors = listOf(
            CrystalTopHighlight,
            AccentBlue.copy(alpha = 0.85f),
            AccentViolet.copy(alpha = 0.85f),
            AccentPink.copy(alpha = 0.72f)
        )
    )

    val adminBorder = Brush.linearGradient(
        colors = listOf(
            CrystalTopHighlight,
            AccentIndigoAdmin.copy(alpha = 0.38f),
            AccentBlue.copy(alpha = 0.26f),
            CrystalTopHighlight.copy(alpha = 0.85f)
        )
    )

    val iconSoftBlueViolet = Brush.linearGradient(
        colors = listOf(
            Color(0xF0FFFFFF),
            AccentBlue.copy(alpha = 0.18f),
            AccentViolet.copy(alpha = 0.18f)
        )
    )

    val iconSoftVioletPink = Brush.linearGradient(
        colors = listOf(
            Color(0xF0FFFFFF),
            AccentViolet.copy(alpha = 0.16f),
            AccentPink.copy(alpha = 0.20f)
        )
    )

    val iconSoftCyanBlue = Brush.linearGradient(
        colors = listOf(
            Color(0xF0FFFFFF),
            AccentCyan.copy(alpha = 0.20f),
            AccentBlue.copy(alpha = 0.16f)
        )
    )
}

fun isLowPerformanceOrReducedMotion(context: Context): Boolean {
    val lowMemory = com.example.data.device.DeviceCompatibilityScanner.isLowMemoryCondition(context)
    val animatorScale = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    } catch (_: Exception) {
        1f
    }
    return lowMemory || animatorScale == 0f
}

/**
 * Physically raised 3D Crystal-Glass Card with:
 * - Multi-layer contact + ambient + subtle caustic color shadows underneath
 * - Curved bevel-like outer and inner specular borders
 * - Inset top crystal highlight & lower edge thickness shade
 * - Optional animated thin light line travelling along the glass rim
 * - Optional smooth selection elevation rise
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundBrush: Brush = GlassBrushes.cardSheen,
    borderBrush: Brush = GlassBrushes.specularBorder,
    borderWidth: Dp = 1.2.dp,
    elevation: Dp = 16.dp,
    shadowTint: Color = GlassShadowAmbient,
    spotTint: Color = GlassShadowSpot,
    selected: Boolean = false,
    showEdgeLight: Boolean = false,
    showInnerSheen: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    val useLightweightFallback = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val density = LocalDensity.current

    val liftScale by animateFloatAsState(
        targetValue = if (!useLightweightFallback && selected) 1.012f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "crystal_card_scale"
    )
    val liftOffsetY by animateDpAsState(
        targetValue = if (!useLightweightFallback && selected) (-2).dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "crystal_card_lift"
    )

    val cornerPx = remember(shape, density) {
        if (shape is RoundedCornerShape) {
            with(density) { 24.dp.toPx() }
        } else {
            with(density) { 20.dp.toPx() }
        }
    }

    val effectiveElevation = if (selected) elevation + 6.dp else elevation
    val effectiveBorder = if (selected) GlassBrushes.activeCrystalBorder else borderBrush

    val animateLight = (showEdgeLight || selected) && !useLightweightFallback
    val beamAngle = if (animateLight) {
        val transition = rememberInfiniteTransition(label = "edge_light_beam")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "beam_angle"
        ).value
    } else 0f

    val sheenProgress = if (showInnerSheen && !useLightweightFallback && (showEdgeLight || selected)) {
        val transition = rememberInfiniteTransition(label = "glass_sheen")
        transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sheen_pos"
        ).value
    } else -1f

    val nativeShadowModifier = if (useLightweightFallback) {
        Modifier
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = effectiveElevation,
            shape = shape,
            clip = false,
            ambientColor = shadowTint,
            spotColor = if (selected) CrystalShadowCausticViolet else spotTint
        )
    } else {
        Modifier.shadow(
            elevation = effectiveElevation * 0.55f,
            shape = shape,
            clip = false
        )
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = liftScale
                scaleY = liftScale
                translationY = liftOffsetY.toPx()
            }
            // Layered physical contact shadow & subtle caustic color pool underneath
            .drawBehind {
                if (!useLightweightFallback) {
                    val cr = CornerRadius(cornerPx, cornerPx)
                    // Deep tight contact shadow directly under bottom crystal lip
                    drawRoundRect(
                        color = CrystalShadowDeep.copy(alpha = if (selected) 0.14f else 0.09f),
                        topLeft = Offset(3.dp.toPx(), 6.dp.toPx()),
                        size = Size(size.width - 6.dp.toPx(), size.height - 2.dp.toPx()),
                        cornerRadius = cr
                    )
                    // Subtle colored caustic glow under left/right bottom bevel
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                CrystalShadowCausticBlue.copy(alpha = if (selected) 0.24f else 0.12f),
                                CrystalShadowCausticViolet.copy(alpha = if (selected) 0.28f else 0.14f),
                                CrystalShadowCausticPink.copy(alpha = if (selected) 0.22f else 0.10f)
                            )
                        ),
                        topLeft = Offset(6.dp.toPx(), 8.dp.toPx()),
                        size = Size(size.width - 12.dp.toPx(), size.height - 3.dp.toPx()),
                        cornerRadius = cr
                    )
                }
            }
            .then(nativeShadowModifier)
            .clip(shape)
            .background(
                if (useLightweightFallback) {
                    Brush.linearGradient(listOf(GlassSurfaceStrong, GlassSurfaceStrong))
                } else {
                    backgroundBrush
                }
            )
            // Inset crystal dome highlight, bottom thickness shadow, and travelling edge beam
            .drawWithContent {
                drawContent()

                // Upper glossy specular crescent sheen
                if (!useLightweightFallback) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to CrystalTopHighlight.copy(alpha = 0.68f),
                                0.18f to CrystalTopHighlight.copy(alpha = 0.16f),
                                0.78f to Color.Transparent,
                                0.94f to CrystalInnerShadow.copy(alpha = 0.07f),
                                1.0f to CrystalInnerShadow.copy(alpha = 0.14f)
                            )
                        )
                    )
                }

                // Moving diagonal crystal light reflection
                if (sheenProgress in -0.25f..1.25f) {
                    val beamW = size.width * 0.42f
                    val startX = (sheenProgress * (size.width + beamW)) - beamW
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrystalTopHighlight.copy(alpha = 0.26f),
                                AccentBlue.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(startX + beamW, size.height * 0.85f)
                        )
                    )
                }

                // Crisp inner bevel rim highlight
                val insetStroke = 1.dp.toPx()
                val cr = CornerRadius(
                    (cornerPx - insetStroke).coerceAtLeast(4f),
                    (cornerPx - insetStroke).coerceAtLeast(4f)
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            CrystalTopHighlight.copy(alpha = 0.96f),
                            Color.Transparent,
                            CrystalInnerShadow.copy(alpha = 0.12f)
                        )
                    ),
                    topLeft = Offset(insetStroke, insetStroke),
                    size = Size(size.width - insetStroke * 2f, size.height - insetStroke * 2f),
                    cornerRadius = cr,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Thin travelling blue-violet-pink light beam along card perimeter
                if (animateLight) {
                    val strokeW = 1.8.dp.toPx()
                    val radiusRad = Math.toRadians(beamAngle.toDouble())
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val span = maxOf(size.width, size.height) * 0.65f
                    val dx = (cos(radiusRad) * span).toFloat()
                    val dy = (sin(radiusRad) * span).toFloat()
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                AccentBlue.copy(alpha = 0.72f),
                                AccentViolet.copy(alpha = 0.82f),
                                AccentPink.copy(alpha = 0.72f),
                                Color.Transparent
                            ),
                            start = Offset(cx - dx, cy - dy),
                            end = Offset(cx + dx, cy + dy)
                        ),
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = Size(size.width - strokeW, size.height - strokeW),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokeW)
                    )
                }
            }
            .border(width = borderWidth, brush = effectiveBorder, shape = shape)
    ) {
        // Fine top crystal prism highlight line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            CrystalTopHighlight,
                            AccentPinkSoft.copy(alpha = 0.35f),
                            CrystalTopHighlight,
                            Color.Transparent
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Physically raised 3D crystal icon badge with curved bevel rim and subtle shadow underneath.
 */
@Composable
fun GlassIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    containerSize: Dp = 38.dp,
    iconSize: Dp = 19.dp,
    tint: Color = AccentViolet,
    gradient: Brush = GlassBrushes.iconSoftBlueViolet,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val context = LocalContext.current
    val lightweight = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val shadowMod = if (lightweight) {
        Modifier
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = 6.dp,
            shape = shape,
            clip = false,
            ambientColor = CrystalShadowDeep.copy(alpha = 0.14f),
            spotColor = AccentViolet.copy(alpha = 0.22f)
        )
    } else {
        Modifier.shadow(elevation = 3.dp, shape = shape, clip = false)
    }

    Box(
        modifier = modifier
            .then(shadowMod)
            .size(containerSize)
            .clip(shape)
            .background(gradient)
            .drawWithContent {
                drawContent()
                // Tiny top dome reflection inside the icon lens
                drawArc(
                    brush = Brush.verticalGradient(
                        listOf(CrystalTopHighlight.copy(alpha = 0.85f), Color.Transparent)
                    ),
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.14f, size.height * 0.08f),
                    size = Size(size.width * 0.72f, size.height * 0.42f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            .border(
                width = 1.1.dp,
                brush = Brush.verticalGradient(
                    listOf(CrystalTopHighlight, AccentLavender.copy(alpha = 0.22f), CrystalInnerShadow.copy(alpha = 0.18f))
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Ultra-premium 3D Liquid Glass CTA button:
 * - Multi-layer colored caustic shadow underneath
 * - Bright top crystal bevel & lower inset thickness shadow
 * - Real press compression (scale + vertical settle + shadow tuck)
 * - Liquid ripple spreading outward from the exact touch point
 * - Smooth glossy sheen sweeping across the button face on press
 */
@Composable
fun GlassGradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    brush: Brush = GlassBrushes.primaryAction,
    glowColor: Color = AccentViolet.copy(alpha = 0.36f),
    shape: Shape = RoundedCornerShape(16.dp),
    height: Dp = 54.dp,
    showEdgeLight: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    content: @Composable RowScope.() -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    var lastPressOrigin by remember { mutableStateOf(Offset.Zero) }
    var rippleTrigger by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(interactionSource, reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        interactionSource.interactions.collectLatest { interaction ->
            if (interaction is PressInteraction.Press) {
                lastPressOrigin = interaction.pressPosition
                rippleTrigger = 1f
                delay(560L)
                rippleTrigger = 0f
            }
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed && enabled) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquid_btn_scale"
    )
    val pressOffsetY by animateDpAsState(
        targetValue = if (!reducedMotion && isPressed && enabled) 2.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "liquid_btn_press_y"
    )
    val rippleProgress by animateFloatAsState(
        targetValue = rippleTrigger,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "liquid_ripple_radius"
    )

    val sheenSlide by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "liquid_sheen_sweep"
    )

    val beamAngle = if (showEdgeLight && enabled && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "cta_edge_light")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cta_beam_angle"
        ).value
    } else 0f

    val shadowElevation = if (!enabled) 0.dp else if (isPressed) 4.dp else 14.dp
    val shadowMod = if (!enabled || reducedMotion) {
        Modifier
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = glowColor,
            spotColor = glowColor
        )
    } else {
        Modifier.shadow(elevation = shadowElevation * 0.5f, shape = shape, clip = false)
    }

    val backgroundBrush = if (enabled) {
        brush
    } else {
        Brush.linearGradient(
            colors = listOf(
                AccentBlue.copy(alpha = 0.38f),
                AccentViolet.copy(alpha = 0.34f)
            )
        )
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = pressOffsetY.toPx()
            }
            .drawBehind {
                if (enabled && !reducedMotion) {
                    val cr = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                    // Tight physical contact shadow below the button
                    drawRoundRect(
                        color = CrystalShadowDeep.copy(alpha = if (isPressed) 0.14f else 0.22f),
                        topLeft = Offset(4.dp.toPx(), if (isPressed) 3.dp.toPx() else 7.dp.toPx()),
                        size = Size(size.width - 8.dp.toPx(), size.height - 2.dp.toPx()),
                        cornerRadius = cr
                    )
                }
            }
            .then(shadowMod)
            .height(height)
            .clip(shape)
            .background(backgroundBrush)
            .drawWithContent {
                drawContent()

                // Upper crystal dome specular gloss
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to CrystalTopHighlight.copy(alpha = if (enabled) 0.44f else 0.16f),
                            0.36f to CrystalTopHighlight.copy(alpha = 0.06f),
                            0.78f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = if (enabled) 0.20f else 0.06f)
                        )
                    )
                )

                // Moving reflection sweep across glass surface during press
                if (!reducedMotion && sheenSlide > 0.01f) {
                    val w = size.width
                    val beamW = w * 0.48f
                    val startX = (sheenSlide * (w + beamW)) - beamW
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrystalTopHighlight.copy(alpha = 0.42f * (1f - sheenSlide * 0.35f)),
                                Color.Transparent
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(startX + beamW, size.height)
                        )
                    )
                }

                // Liquid expanding ripple wave from touch point
                if (!reducedMotion && rippleProgress > 0.01f) {
                    val origin = if (lastPressOrigin == Offset.Zero) center else lastPressOrigin
                    val maxR = maxOf(size.width, size.height) * 0.95f
                    val r = maxR * rippleProgress
                    val fade = (1f - rippleProgress).coerceIn(0f, 1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrystalTopHighlight.copy(alpha = 0.36f * fade),
                                AccentCyan.copy(alpha = 0.22f * fade),
                                Color.Transparent
                            ),
                            center = origin,
                            radius = r.coerceAtLeast(1f)
                        ),
                        radius = r,
                        center = origin
                    )
                }

                // Optional travelling bright rim light line for flagship CTAs
                if (showEdgeLight && enabled && !reducedMotion) {
                    val sw = 1.8.dp.toPx()
                    val rad = Math.toRadians(beamAngle.toDouble())
                    val span = maxOf(size.width, size.height) * 0.65f
                    val dx = (cos(rad) * span).toFloat()
                    val dy = (sin(rad) * span).toFloat()
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                CrystalTopHighlight.copy(alpha = 0.95f),
                                AccentPinkSoft.copy(alpha = 0.85f),
                                Color.Transparent
                            ),
                            start = Offset(center.x - dx, center.y - dy),
                            end = Offset(center.x + dx, center.y + dy)
                        ),
                        topLeft = Offset(sw / 2f, sw / 2f),
                        size = Size(size.width - sw, size.height - sw),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                        style = Stroke(width = sw)
                    )
                }
            }
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        CrystalTopHighlight.copy(alpha = if (enabled) 0.78f else 0.32f),
                        CrystalTopHighlight.copy(alpha = 0.24f),
                        Color.Black.copy(alpha = 0.12f)
                    )
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = TextOnGradient.copy(alpha = 0.22f)),
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/**
 * Physically raised 3D crystal selector pill with liquid press feedback,
 * curved specular bevel, and luminous active elevation rise.
 */
@Composable
fun GlassChipPill(
    onClick: () -> Unit,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            reducedMotion || !enabled -> 1f
            isPressed -> 0.94f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "chip_3d_scale"
    )
    val liftY by animateDpAsState(
        targetValue = when {
            reducedMotion || !enabled -> 0.dp
            isPressed -> 1.5.dp
            selected -> (-1.5).dp
            else -> 0.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chip_3d_lift"
    )

    val shadowMod = if (reducedMotion || !enabled) {
        Modifier
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = if (selected) 8.dp else 3.dp,
            shape = shape,
            clip = false,
            ambientColor = if (selected) CrystalShadowCausticViolet else CrystalShadowDeep.copy(alpha = 0.08f),
            spotColor = if (selected) AccentViolet.copy(alpha = 0.28f) else CrystalShadowDeep.copy(alpha = 0.12f)
        )
    } else {
        Modifier.shadow(elevation = if (selected) 4.dp else 1.dp, shape = shape, clip = false)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = liftY.toPx()
                alpha = if (enabled) 1f else 0.45f
            }
            .then(shadowMod)
            .height(48.dp)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.linearGradient(
                        colors = listOf(
                            GlassPureWhite,
                            Color(0xFFF0EEFF),
                            Color(0xFFF9EFFB)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            GlassPureWhite.copy(alpha = 0.88f),
                            GlassPureWhite.copy(alpha = 0.62f)
                        )
                    )
                }
            )
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to CrystalTopHighlight.copy(alpha = 0.72f),
                            0.32f to Color.Transparent,
                            0.85f to Color.Transparent,
                            1.0f to CrystalInnerShadow.copy(alpha = 0.12f)
                        )
                    )
                )
            }
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                brush = if (selected) GlassBrushes.activeCrystalBorder else Brush.verticalGradient(
                    listOf(GlassBorder, GlassBorderCool)
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = AccentViolet.copy(alpha = 0.18f)),
                onClick = onClick
            )
            .padding(horizontal = 10.dp)
    ) {
        content()
    }
}

/**
 * Refined transparent water-droplet cluster that subtly forms with realistic
 * specular pinpoints and soft refraction caustics — controlled and luxury, never cartoonish.
 */
@Composable
fun WaterDropletAccent(
    modifier: Modifier = Modifier,
    dropletCount: Int = 3
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }

    val phase = if (!reducedMotion) {
        val transition = rememberInfiniteTransition(label = "droplet_breath")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "droplet_phase"
        ).value
    } else 0.7f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val specs = listOf(
            Triple(0.18f, 0.36f, 0.18f),
            Triple(0.84f, 0.24f, 0.13f),
            Triple(0.76f, 0.76f, 0.20f),
            Triple(0.12f, 0.78f, 0.11f)
        ).take(dropletCount.coerceIn(1, 4))

        specs.forEachIndexed { idx, (bx, by, br) ->
            val driftY = if (reducedMotion) 0f else sin(phase + idx * 1.9f) * (h * 0.04f)
            val pulse = if (reducedMotion) 1f else 0.94f + 0.08f * cos(phase + idx * 1.4f)
            val center = Offset(w * bx, h * by + driftY)
            val radius = minOf(w, h) * br * pulse

            // Soft tinted caustic cast below droplet
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        when (idx % 3) {
                            0 -> AccentBlue.copy(alpha = 0.24f)
                            1 -> AccentViolet.copy(alpha = 0.22f)
                            else -> AccentPink.copy(alpha = 0.22f)
                        },
                        Color.Transparent
                    ),
                    center = Offset(center.x + radius * 0.15f, center.y + radius * 0.48f),
                    radius = radius * 1.25f
                ),
                radius = radius * 1.25f,
                center = Offset(center.x + radius * 0.15f, center.y + radius * 0.48f)
            )

            // Translucent spherical water body
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CrystalTopHighlight.copy(alpha = 0.76f),
                        GlassPureWhite.copy(alpha = 0.22f),
                        when (idx % 3) {
                            0 -> AccentBlue.copy(alpha = 0.20f)
                            1 -> AccentLavender.copy(alpha = 0.22f)
                            else -> AccentPink.copy(alpha = 0.18f)
                        }
                    ),
                    center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
                    radius = radius * 1.2f
                ),
                radius = radius,
                center = center
            )

            // Crisp curved specular rim
            drawCircle(
                brush = Brush.linearGradient(
                    listOf(
                        CrystalTopHighlight.copy(alpha = 0.95f),
                        AccentBlue.copy(alpha = 0.18f),
                        AccentPink.copy(alpha = 0.28f)
                    ),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius)
                ),
                radius = radius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Bright glass pinpoint reflection
            drawCircle(
                color = CrystalTopHighlight.copy(alpha = 0.96f),
                radius = radius * 0.24f,
                center = Offset(center.x - radius * 0.34f, center.y - radius * 0.34f)
            )
            // Secondary lower internal refraction dot
            drawCircle(
                color = CrystalTopHighlight.copy(alpha = 0.55f),
                radius = radius * 0.11f,
                center = Offset(center.x + radius * 0.32f, center.y + radius * 0.34f)
            )
        }
    }
}

/**
 * Subtle fade + slight vertical lift reveal respecting Android reduced-motion settings.
 */
@Composable
fun GlassEntrance(
    delayMillis: Int = 0,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    if (reducedMotion) {
        content()
        return
    }

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        ) + slideInVertically(
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
            initialOffsetY = { it / 16 }
        )
    ) {
        content()
    }
}

/**
 * Raised 3D crystal circular halo framing the official Lufash AI logo without altering it,
 * accented with a delicate liquid light ring and crystal depth shadow.
 */
@Composable
fun GlassLogoHalo(
    size: Dp,
    modifier: Modifier = Modifier,
    animatedRing: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val ringRotation = if (animatedRing && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "logo_halo_ring")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "halo_ring_deg"
        ).value
    } else 0f

    val shadowMod = if (reducedMotion) {
        Modifier
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = 16.dp,
            shape = CircleShape,
            clip = false,
            ambientColor = CrystalShadowCausticBlue,
            spotColor = CrystalShadowCausticViolet
        )
    } else {
        Modifier.shadow(elevation = 8.dp, shape = CircleShape, clip = false)
    }

    Box(
        modifier = modifier
            .then(shadowMod)
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        CrystalTopHighlight,
                        Color(0xF0F4F6FF),
                        AccentLavender.copy(alpha = 0.22f),
                        AccentBlue.copy(alpha = 0.14f)
                    )
                )
            )
            .drawWithContent {
                drawContent()
                if (animatedRing && !reducedMotion) {
                    rotate(ringRotation) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    AccentBlue.copy(alpha = 0.72f),
                                    AccentViolet.copy(alpha = 0.85f),
                                    AccentPink.copy(alpha = 0.70f),
                                    Color.Transparent
                                )
                            ),
                            startAngle = 0f,
                            sweepAngle = 220f,
                            useCenter = false,
                            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                            size = Size(this.size.width - 4.dp.toPx(), this.size.height - 4.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }
            .border(1.6.dp, GlassBrushes.specularBorder, CircleShape)
            .padding(7.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
