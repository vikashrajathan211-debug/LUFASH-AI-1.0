package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.MotionAndOpticsPresets
import com.example.data.model.CinemaCameraGear
import com.example.data.model.CinemaGearCatalog
import com.example.data.model.CinemaLens
import com.example.data.model.CinemaLensGear
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.CrystalInnerShadow
import com.example.ui.theme.CrystalShadowCausticViolet
import com.example.ui.theme.CrystalShadowDeep
import com.example.ui.theme.CrystalTopHighlight
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinemaModeCard(
    enabled: Boolean,
    selectedLens: CinemaLens,
    isCharacterMode: Boolean,
    onToggle: (Boolean) -> Unit,
    onSelectLens: (CinemaLens) -> Unit,
    modifier: Modifier = Modifier,
    selectedLensGearId: String = CinemaGearCatalog.LENSES.first().id,
    selectedLensFocalMm: Int = CinemaGearCatalog.LENSES.first().primaryFocalMm,
    selectedCameraGearId: String = CinemaGearCatalog.CAMERAS.first().id,
    apertureLook: String = "",
    focusBehavior: String = "",
    framingComposition: String = "",
    onSelectLensGear: (CinemaLensGear, Int) -> Unit = { _, _ -> },
    onSelectCameraGear: (CinemaCameraGear) -> Unit = {},
    onSelectApertureLook: (String) -> Unit = {},
    onSelectFocusBehavior: (String) -> Unit = {},
    onSelectFramingComposition: (String) -> Unit = {}
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        selected = enabled,
        showEdgeLight = enabled,
        borderBrush = if (enabled) GlassBrushes.activeCrystalBorder else GlassBrushes.specularBorder,
        borderWidth = if (enabled) 1.35.dp else 1.15.dp,
        elevation = 12.dp,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassIconBadge(
                    icon = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = if (enabled) AccentViolet else TextMuted,
                    gradient = if (enabled) GlassBrushes.iconSoftBlueViolet else Brush.linearGradient(
                        listOf(GlassPureWhite.copy(alpha = 0.85f), GlassPureWhite.copy(alpha = 0.60f))
                    )
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cinema Mode",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enabled) AccentViolet else TextPrimary
                    )
                    Text(
                        text = if (isCharacterMode) {
                            "Shoot it like a film, matched to your character references"
                        } else {
                            "Frame the shot using real cinema cameras & lenses"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("cinema_mode_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = GlassPureWhite,
                        checkedTrackColor = AccentViolet,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = GlassPureWhite.copy(alpha = 0.78f),
                        uncheckedBorderColor = GlassBorderCool
                    )
                )
            }

            AnimatedVisibility(
                visible = enabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Clear summary of currently selected Lens + Camera
                    CinemaGearSelectionSummary(
                        selectedLens = CinemaGearCatalog.findLens(selectedLensGearId),
                        selectedFocalMm = selectedLensFocalMm,
                        selectedCamera = CinemaGearCatalog.findCamera(selectedCameraGearId)
                    )

                    // 1. Real Camera Lenses Swipe Gallery (FIRST section inside Cinema Mode)
                    CinemaLensGallerySection(
                        lenses = CinemaGearCatalog.LENSES,
                        selectedLensId = selectedLensGearId,
                        selectedFocalMm = selectedLensFocalMm,
                        onSelectLens = onSelectLensGear
                    )

                    // 2. Separate Professional Cinema Cameras Swipe Gallery directly below
                    CinemaCameraGallerySection(
                        cameras = CinemaGearCatalog.CAMERAS,
                        selectedCameraId = selectedCameraGearId,
                        onSelectCamera = onSelectCameraGear
                    )

                    // 3. Preserved Quick Field-of-View Focal Length Presets
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quick Field-of-View Presets",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        val rows = CinemaLens.entries.chunked(3)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowLenses ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowLenses.forEach { lens ->
                                        CinemaLensTile(
                                            lens = lens,
                                            selected = lens == selectedLens,
                                            onClick = { onSelectLens(lens) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Aperture / DOF, Focus Behavior & Framing Look
                    CinemaOpticsPresetGroup(
                        title = "Aperture / Depth-of-Field Look",
                        options = MotionAndOpticsPresets.APERTURE_LOOKS,
                        selected = apertureLook,
                        onSelect = { onSelectApertureLook(if (apertureLook == it) "" else it) }
                    )
                    CinemaOpticsPresetGroup(
                        title = "Focus Behavior",
                        options = MotionAndOpticsPresets.FOCUS_BEHAVIORS,
                        selected = focusBehavior,
                        onSelect = { onSelectFocusBehavior(if (focusBehavior == it) "" else it) }
                    )
                    CinemaOpticsPresetGroup(
                        title = "Framing & Composition",
                        options = MotionAndOpticsPresets.FRAMING_PRESETS,
                        selected = framingComposition,
                        onSelect = { onSelectFramingComposition(if (framingComposition == it) "" else it) }
                    )

                    Text(
                        text = "Cinematic emulation instructions are passed to the AI video model. They do not claim physical camera hardware or invent EXIF metadata.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CinemaOpticsPresetGroup(
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                val isSelected = selected == option
                GlassChipPill(
                    onClick = { onSelect(option) },
                    selected = isSelected,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = option,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) AccentViolet else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CinemaLensTile(
    lens: CinemaLens,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            reducedMotion -> 1f
            isPressed -> 0.95f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lens_tile_scale"
    )
    val liftY by animateDpAsState(
        targetValue = when {
            reducedMotion -> 0.dp
            isPressed -> 1.5.dp
            selected -> (-1.5).dp
            else -> 0.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lens_tile_lift"
    )

    val coneStrokeColor = if (selected) AccentViolet else AccentBlue.copy(alpha = 0.65f)
    val coneFillColor = if (selected) AccentViolet.copy(alpha = 0.18f) else AccentLavender.copy(alpha = 0.14f)
    val dotColor = if (selected) AccentPink else AccentBlue
    val shape = RoundedCornerShape(15.dp)

    val shadowMod = if (reducedMotion) {
        Modifier
    } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = if (selected) 8.dp else 3.dp,
            shape = shape,
            clip = false,
            ambientColor = if (selected) CrystalShadowCausticViolet else CrystalShadowDeep.copy(alpha = 0.08f),
            spotColor = if (selected) AccentViolet.copy(alpha = 0.28f) else CrystalShadowDeep.copy(alpha = 0.10f)
        )
    } else {
        Modifier.shadow(elevation = if (selected) 4.dp else 1.dp, shape = shape, clip = false)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = liftY.toPx()
            }
            .then(shadowMod)
            .clip(shape)
            .background(
                if (selected) {
                    Brush.linearGradient(
                        listOf(GlassPureWhite, Color(0xFFF2EFFF), Color(0xFFFCEFF8))
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(GlassPureWhite.copy(alpha = 0.88f), GlassPureWhite.copy(alpha = 0.62f))
                    )
                }
            )
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to CrystalTopHighlight.copy(alpha = 0.72f),
                            0.30f to Color.Transparent,
                            0.85f to Color.Transparent,
                            1.0f to CrystalInnerShadow.copy(alpha = 0.11f)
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
            .semantics {
                this.role = Role.RadioButton
                this.selected = selected
                this.contentDescription = "${lens.label} lens: ${lens.description}"
            }
            .clickable(
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = ripple(color = AccentViolet.copy(alpha = 0.16f)),
                onClick = onClick
            )
            .testTag("cinema_lens_${lens.mm}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CinemaLensFovIcon(
                fovDegrees = lens.fovDegrees,
                fillColor = coneFillColor,
                strokeColor = coneStrokeColor,
                dotColor = dotColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = lens.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (selected) AccentViolet else TextPrimary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = lens.description,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CinemaLensFovIcon(
    fovDegrees: Float,
    fillColor: Color,
    strokeColor: Color,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.background(Color.Transparent)) {
        val cx = size.width / 2f
        val cy = size.height * 0.86f
        val radius = minOf(size.width * 0.44f, size.height * 0.74f)

        val halfRad = (fovDegrees / 2f) * (PI / 180.0)
        val startAngleRad = (PI / 2.0) + halfRad
        val endAngleRad = (PI / 2.0) - halfRad

        val xLeft = cx + (radius * cos(startAngleRad)).toFloat()
        val yLeft = cy - (radius * sin(startAngleRad)).toFloat()
        val xRight = cx + (radius * cos(endAngleRad)).toFloat()
        val yRight = cy - (radius * sin(endAngleRad)).toFloat()

        val arcTopLeft = Offset(cx - radius, cy - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        // Upward-pointing field-of-view cone from the camera lens center
        val conePath = Path().apply {
            moveTo(cx, cy)
            lineTo(xLeft, yLeft)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(arcTopLeft, arcSize),
                startAngleDegrees = -90f - (fovDegrees / 2f),
                sweepAngleDegrees = fovDegrees,
                forceMoveTo = false
            )
            lineTo(xRight, yRight)
            close()
        }

        drawPath(path = conePath, color = fillColor)
        drawPath(
            path = conePath,
            color = strokeColor,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = dotColor,
            radius = 3.2.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}
