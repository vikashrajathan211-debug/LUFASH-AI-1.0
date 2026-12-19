package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.data.model.CinemaLens
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CinemaModeCard(
    enabled: Boolean,
    selectedLens: CinemaLens,
    isCharacterMode: Boolean,
    onToggle: (Boolean) -> Unit,
    onSelectLens: (CinemaLens) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = StudioCharcoal,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) GoldPrimary.copy(alpha = 0.65f) else StudioBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = if (enabled) GoldBright else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cinema Mode",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (enabled) GoldBright else TextPrimary
                    )
                    Text(
                        text = if (isCharacterMode) {
                            "Shoot it like a film, matched to your character references"
                        } else {
                            "Frame the shot using real cinema focal lengths"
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
                        checkedThumbColor = StudioBlack,
                        checkedTrackColor = GoldPrimary,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = StudioPanel,
                        uncheckedBorderColor = StudioBorder
                    )
                )
            }

            AnimatedVisibility(
                visible = enabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pick the lens this shot is framed with. Each focal length changes how wide, close, or compressed the scene feels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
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
    val coneStrokeColor = if (selected) GoldBright else GoldPrimary.copy(alpha = 0.6f)
    val coneFillColor = if (selected) GoldPrimary.copy(alpha = 0.24f) else GoldPrimary.copy(alpha = 0.11f)
    val dotColor = if (selected) GoldBright else TextSecondary

    Surface(
        onClick = onClick,
        modifier = modifier
            .semantics {
                this.role = Role.RadioButton
                this.selected = selected
                this.contentDescription = "${lens.label} lens: ${lens.description}"
            }
            .testTag("cinema_lens_${lens.mm}"),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) GoldContainer else StudioPanel,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) GoldPrimary else StudioBorder
        )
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
                color = if (selected) GoldBright else TextPrimary,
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

        // Draw upward-pointing field-of-view cone from the camera lens center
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
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = dotColor,
            radius = 3.2.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}
