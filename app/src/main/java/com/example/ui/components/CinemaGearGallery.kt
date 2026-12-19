package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CinemaCameraGear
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
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun CinemaGearSelectionSummary(
    selectedLens: CinemaLensGear?,
    selectedFocalMm: Int,
    selectedCamera: CinemaCameraGear?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        GlassPureWhite.copy(alpha = 0.92f),
                        Color(0xFFF3F0FF).copy(alpha = 0.85f),
                        Color(0xFFFFF4FA).copy(alpha = 0.82f)
                    )
                )
            )
            .border(1.dp, GlassBrushes.specularBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SummaryChip(
            icon = Icons.Filled.CameraAlt,
            label = "Lens",
            value = if (selectedLens != null) "${selectedLens.fullName} · ${selectedFocalMm}mm" else "Not selected",
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(28.dp)
                .background(GlassBorderCool.copy(alpha = 0.8f))
        )
        SummaryChip(
            icon = Icons.Filled.PhotoCamera,
            label = "Camera",
            value = selectedCamera?.fullName ?: "Not selected",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryChip(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentViolet,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextMuted,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CinemaLensGallerySection(
    lenses: List<CinemaLensGear>,
    selectedLensId: String,
    selectedFocalMm: Int,
    onSelectLens: (CinemaLensGear, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val initialIndex = remember(lenses) {
        lenses.indexOfFirst { it.id == selectedLensId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { lenses.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cinema_lens_gallery_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GallerySectionHeader(
            title = "Camera Lenses",
            subtitle = "Swipe to explore real cinema primes",
            currentIndex = pagerState.currentPage,
            totalCount = lenses.size,
            onPrevious = {
                if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                }
            },
            onNext = {
                if (pagerState.currentPage < lenses.lastIndex) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
            },
            prevTag = "lens_gallery_prev",
            nextTag = "lens_gallery_next"
        )

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 4.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cinema_lens_pager")
        ) { page ->
            val lens = lenses[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
            val isSelected = lens.id == selectedLensId

            GearShowcaseCard(
                brand = lens.brand,
                model = lens.model,
                primaryMeta = "${lens.formatLabel} · ${lens.tStopLabel}",
                secondaryMeta = "Pictured: ${lens.photographedLabel} · ${lens.sourceAttribution}",
                photoResId = lens.photoResId,
                photoContentDescription = "${lens.fullName} cinema lens product photograph",
                darkPhotoBackdrop = lens.darkPhotoBackdrop,
                placeholderIcon = Icons.Filled.CameraAlt,
                selected = isSelected,
                pageOffset = pageOffset,
                absOffset = absOffset,
                reducedMotion = reducedMotion,
                onClick = {
                    val targetFocal = if (isSelected) selectedFocalMm else lens.primaryFocalMm
                    onSelectLens(lens, targetFocal)
                },
                cardTag = "cinema_lens_card_${lens.id}",
                extraContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Available Focal Lengths",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = TextMuted
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lens.availableFocalLengthsMm.forEach { mm ->
                                val chipSelected = isSelected && selectedFocalMm == mm
                                FocalLengthChip(
                                    mm = mm,
                                    selected = chipSelected,
                                    onClick = { onSelectLens(lens, mm) },
                                    tag = "lens_focal_${lens.id}_$mm"
                                )
                            }
                        }
                    }
                }
            )
        }

        LiquidPageIndicator(
            count = lenses.size,
            currentPage = pagerState.currentPage,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
fun CinemaCameraGallerySection(
    cameras: List<CinemaCameraGear>,
    selectedCameraId: String,
    onSelectCamera: (CinemaCameraGear) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
    val initialIndex = remember(cameras) {
        cameras.indexOfFirst { it.id == selectedCameraId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { cameras.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cinema_camera_gallery_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GallerySectionHeader(
            title = "Professional Cinema Cameras",
            subtitle = "Swipe to choose your cinema body",
            currentIndex = pagerState.currentPage,
            totalCount = cameras.size,
            onPrevious = {
                if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                }
            },
            onNext = {
                if (pagerState.currentPage < cameras.lastIndex) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
            },
            prevTag = "camera_gallery_prev",
            nextTag = "camera_gallery_next"
        )

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 4.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cinema_camera_pager")
        ) { page ->
            val camera = cameras[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
            val isSelected = camera.id == selectedCameraId

            GearShowcaseCard(
                brand = camera.brand,
                model = camera.model,
                primaryMeta = camera.sensorSummary,
                secondaryMeta = camera.sourceAttribution,
                photoResId = camera.photoResId,
                photoContentDescription = "${camera.fullName} cinema camera product photograph",
                darkPhotoBackdrop = camera.darkPhotoBackdrop,
                placeholderIcon = Icons.Filled.PhotoCamera,
                selected = isSelected,
                pageOffset = pageOffset,
                absOffset = absOffset,
                reducedMotion = reducedMotion,
                onClick = { onSelectCamera(camera) },
                cardTag = "cinema_camera_card_${camera.id}"
            )
        }

        LiquidPageIndicator(
            count = cameras.size,
            currentPage = pagerState.currentPage,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun GallerySectionHeader(
    title: String,
    subtitle: String,
    currentIndex: Int,
    totalCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    prevTag: String,
    nextTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        Surface(
            shape = CircleShape,
            color = GlassPureWhite.copy(alpha = 0.84f),
            border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorderCool)
        ) {
            Text(
                text = "${currentIndex + 1} / $totalCount",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = AccentViolet,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        IconButton(
            onClick = onPrevious,
            enabled = currentIndex > 0,
            modifier = Modifier.testTag(prevTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Previous $title",
                tint = if (currentIndex > 0) AccentViolet else TextMuted.copy(alpha = 0.4f)
            )
        }
        IconButton(
            onClick = onNext,
            enabled = currentIndex < totalCount - 1,
            modifier = Modifier.testTag(nextTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Next $title",
                tint = if (currentIndex < totalCount - 1) AccentViolet else TextMuted.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun GearShowcaseCard(
    brand: String,
    model: String,
    primaryMeta: String,
    secondaryMeta: String,
    @DrawableRes photoResId: Int?,
    photoContentDescription: String,
    darkPhotoBackdrop: Boolean,
    placeholderIcon: ImageVector,
    selected: Boolean,
    pageOffset: Float,
    absOffset: Float,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    cardTag: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    val cardShape = RoundedCornerShape(22.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val scale = if (reducedMotion) 1f else 1f - (absOffset * 0.055f)
    val rotation = if (reducedMotion) 0f else (pageOffset * -7f).coerceIn(-10f, 10f)
    val alpha = if (reducedMotion) 1f else 1f - (absOffset * 0.22f)

    val selectAnim by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "gear_select"
    )

    val shadowMod = if (reducedMotion) {
        Modifier
    } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        Modifier.shadow(
            elevation = if (selected) 12.dp else 6.dp,
            shape = cardShape,
            clip = false,
            ambientColor = if (selected) CrystalShadowCausticViolet else CrystalShadowDeep.copy(alpha = 0.12f),
            spotColor = if (selected) AccentViolet.copy(alpha = 0.24f) else CrystalShadowDeep.copy(alpha = 0.12f)
        )
    } else {
        Modifier.shadow(elevation = if (selected) 6.dp else 3.dp, shape = cardShape, clip = false)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationY = rotation
                this.alpha = alpha
                cameraDistance = 16f * density
            }
            .then(shadowMod)
            .clip(cardShape)
            .background(
                if (selected) {
                    Brush.linearGradient(
                        listOf(GlassPureWhite, Color(0xFFF5F2FF), Color(0xFFFFF4FA))
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(GlassPureWhite.copy(alpha = 0.96f), Color(0xFFF8F9FD).copy(alpha = 0.92f))
                    )
                }
            )
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to CrystalTopHighlight.copy(alpha = 0.65f + (selectAnim * 0.2f)),
                            0.18f to Color.Transparent,
                            0.88f to Color.Transparent,
                            1.0f to CrystalInnerShadow.copy(alpha = 0.08f)
                        )
                    )
                )
            }
            .border(
                width = if (selected) 1.6.dp else 1.1.dp,
                brush = if (selected) GlassBrushes.activeCrystalBorder else GlassBrushes.specularBorder,
                shape = cardShape
            )
            .semantics {
                this.role = Role.RadioButton
                this.selected = selected
                this.contentDescription = "$brand $model. $primaryMeta. ${if (selected) "Selected" else "Tap to select"}"
            }
            .clickable(
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = ripple(color = AccentViolet.copy(alpha = 0.14f)),
                onClick = onClick
            )
            .testTag(cardTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Brand + Selected Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = AccentLavender.copy(alpha = 0.20f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AccentViolet.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = brand.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = AccentViolet,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = AccentViolet
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = GlassPureWhite,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Selected",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = GlassPureWhite
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = GlassPureWhite.copy(alpha = 0.80f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorderCool)
                    ) {
                        Text(
                            text = "Tap to select",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Full uncropped real product photograph frame (ContentScale.Fit ONLY!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (darkPhotoBackdrop) Color(0xFF141824) else GlassPureWhite
                    )
                    .border(
                        width = 1.dp,
                        color = if (darkPhotoBackdrop) Color(0xFF283044) else GlassBorderCool.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (photoResId != null) {
                    Image(
                        painter = painterResource(id = photoResId),
                        contentDescription = photoContentDescription,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    HonestGearPlaceholder(
                        icon = placeholderIcon,
                        label = "$brand $model"
                    )
                }
            }

            // Model name & concise verified metadata
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = model,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = primaryMeta,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = AccentBlue,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondaryMeta,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (extraContent != null) {
                extraContent()
            }
        }
    }
}

@Composable
private fun HonestGearPlaceholder(
    icon: ImageVector,
    label: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(12.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.ImageNotSupported,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(30.dp)
        )
        Text(
            text = "Verified real photo unavailable",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            textAlign = TextAlign.Center
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentLavender,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun FocalLengthChip(
    mm: Int,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AccentViolet else GlassPureWhite.copy(alpha = 0.85f),
        label = "focal_chip_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) GlassPureWhite else TextPrimary,
        label = "focal_chip_fg"
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = 1.dp,
                color = if (selected) AccentViolet else GlassBorderCool,
                shape = CircleShape
            )
            .clickable(
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "${mm}mm",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun LiquidPageIndicator(
    count: Int,
    currentPage: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(GlassPureWhite.copy(alpha = 0.70f))
            .border(0.8.dp, GlassBorder, CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val isActive = index == currentPage
            val width by animateDpAsState(
                targetValue = if (isActive) 18.dp else 6.dp,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "indicator_width"
            )
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(
                        if (isActive) {
                            Brush.horizontalGradient(listOf(AccentBlue, AccentViolet, AccentPink))
                        } else {
                            Brush.horizontalGradient(listOf(TextMuted.copy(alpha = 0.28f), TextMuted.copy(alpha = 0.28f)))
                        }
                    )
            )
        }
    }
}
