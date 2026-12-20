package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.device.CompatibilitySectionResult
import com.example.data.device.CompatibilityStatus
import com.example.data.device.DeviceCompatibilityReport
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.device.VideoCodecSupport
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentContainer
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceCompatibilityScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var report by remember { mutableStateOf<DeviceCompatibilityReport?>(null) }
    var isScanning by remember { mutableStateOf(false) }

    val runScan: () -> Unit = {
        if (!isScanning) {
            isScanning = true
            scope.launch {
                val scanned = withContext(Dispatchers.Default) {
                    DeviceCompatibilityScanner.scanDevice(context)
                }
                report = scanned
                isScanning = false
            }
        }
    }

    LaunchedEffect(Unit) {
        runScan()
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("device_compat_back_button")
                    ) {
                        GlassIconBadge(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Settings",
                            containerSize = 38.dp,
                            iconSize = 20.dp,
                            tint = TextPrimary,
                            gradient = GlassBrushes.cardSheen,
                            shape = CircleShape
                        )
                    }
                    Text(
                        text = "Device Compatibility",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusSuccessContainer,
                    border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "LOCAL ONLY",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = StatusSuccess
                        )
                    }
                }
            }
        }

        // Overall Hero Card + Scan Device Button
        item {
            GlassEntrance {
                GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    showEdgeLight = true,
                    contentPadding = PaddingValues(20.dp),
                    elevation = 18.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val currentReport = report
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    containerSize = 48.dp,
                                    iconSize = 24.dp,
                                    tint = AccentViolet,
                                    gradient = GlassBrushes.iconSoftBlueViolet,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                Column {
                                    Text(
                                        text = "Overall Compatibility Result",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = when {
                                            isScanning && currentReport == null -> "Scanning local capabilities..."
                                            currentReport != null -> currentReport.overallCompatibility.summary
                                            else -> "Tap Scan Device to inspect this phone"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            if (currentReport != null) {
                                CompatibilityBadge(status = currentReport.overallCompatibility.status)
                            }
                        }

                        if (currentReport != null) {
                            Text(
                                text = currentReport.overallCompatibility.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Last scan: ${timeFormat.format(Date(currentReport.snapshot.scannedAtMillis))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary.copy(alpha = 0.85f)
                            )
                        }

                        GlassGradientButton(
                            onClick = runScan,
                            enabled = !isScanning,
                            height = 52.dp,
                            shape = RoundedCornerShape(16.dp),
                            showEdgeLight = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_device_button")
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    color = TextOnGradient,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Scanning Device...",
                                    color = TextOnGradient,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = TextOnGradient,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Scan Device",
                                    color = TextOnGradient,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }
        }

        val currentReport = report
        if (currentReport != null) {
            // Core Compatibility Checklist Sections (7 categories; Overall is shown in hero)
            item {
                GlassEntrance(delayMillis = 35) {
                    SectionCard(
                        icon = Icons.Filled.PhoneAndroid,
                        section = currentReport.deviceDetected,
                        iconTint = AccentBlue
                    )
                }
            }
            item {
                GlassEntrance(delayMillis = 55) {
                    SectionCard(
                        icon = Icons.Filled.Android,
                        section = currentReport.androidCompatibility,
                        iconTint = StatusSuccess
                    )
                }
            }
            item {
                GlassEntrance(delayMillis = 70) {
                    SectionCard(
                        icon = Icons.Filled.Screenshot,
                        section = currentReport.screenCompatibility,
                        iconTint = AccentViolet
                    )
                }
            }
            item {
                GlassEntrance(delayMillis = 85) {
                    SectionCard(
                        icon = Icons.Filled.Memory,
                        section = currentReport.memoryStatus,
                        iconTint = AccentBlue
                    )
                }
            }
            item {
                GlassEntrance(delayMillis = 100) {
                    SectionCard(
                        icon = Icons.Filled.Speed,
                        section = currentReport.graphicsCompatibility,
                        iconTint = AccentPink
                    )
                }
            }

            // Video Playback & Codecs Card
            item {
                GlassEntrance(delayMillis = 115) {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionHeaderRow(
                                icon = Icons.Filled.Movie,
                                section = currentReport.videoPlaybackCompatibility,
                                iconTint = AccentViolet
                            )
                            if (currentReport.snapshot.codecs.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    currentReport.snapshot.codecs.forEach { codec ->
                                        CodecChip(codec = codec)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                GlassEntrance(delayMillis = 130) {
                    SectionCard(
                        icon = Icons.Filled.Storage,
                        section = currentReport.storageStatus,
                        iconTint = AccentBlue
                    )
                }
            }

            // Network, Camera Hardware & Permissions Card
            item {
                GlassEntrance(delayMillis = 145) {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Filled.Wifi,
                                    contentDescription = null,
                                    containerSize = 36.dp,
                                    iconSize = 18.dp,
                                    tint = AccentBlue,
                                    gradient = GlassBrushes.iconSoftCyanBlue
                                )
                                Text(
                                    text = "Network, Camera & Permissions",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                            }

                            val net = currentReport.snapshot.networkStatus
                            InfoPillRow(
                                icon = Icons.Filled.Wifi,
                                title = "Network Connectivity",
                                value = if (net.isConnected) {
                                    "${net.transportLabel}${if (net.hasValidatedInternet) " · Internet Ready" else " · Limited"}"
                                } else {
                                    net.transportLabel
                                },
                                status = if (net.isConnected) CompatibilityStatus.COMPATIBLE else CompatibilityStatus.LIMITED
                            )

                            val cam = currentReport.snapshot.cameraCapabilities
                            val camDetails = buildList {
                                if (cam.hasAnyCamera) add("Rear/Any")
                                if (cam.hasFrontCamera) add("Front")
                                if (cam.hasAutoFocus) add("Auto-Focus")
                                if (cam.hasFlash) add("Flash")
                            }.joinToString(" · ").ifBlank { "No camera feature reported" }
                            InfoPillRow(
                                icon = Icons.Filled.CameraAlt,
                                title = "Camera Hardware (No Permission Requested)",
                                value = camDetails,
                                status = if (cam.hasAnyCamera) CompatibilityStatus.COMPATIBLE else CompatibilityStatus.LIMITED
                            )

                            currentReport.snapshot.permissions.forEach { perm ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = GlassPureWhite.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, GlassBorderCool)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = perm.name,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = perm.note,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                        Text(
                                            text = perm.statusLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (perm.isGranted) StatusSuccess else StatusWarning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Limitations & Active Optimizations
            if (currentReport.limitations.isNotEmpty() || currentReport.adaptationsApplied.isNotEmpty()) {
                item {
                    GlassEntrance(delayMillis = 160) {
                        GlassCard(
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    GlassIconBadge(
                                        icon = Icons.Filled.Tune,
                                        contentDescription = null,
                                        containerSize = 36.dp,
                                        iconSize = 18.dp,
                                        tint = AccentViolet,
                                        gradient = GlassBrushes.iconSoftVioletPink
                                    )
                                    Text(
                                        text = "Optimizations & Notes",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary
                                    )
                                }
                                currentReport.adaptationsApplied.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                                currentReport.limitations.forEach { note ->
                                    Text(
                                        text = "! $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusWarning
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Honest Privacy & Cloud Generation Notice
        item {
            GlassEntrance(delayMillis = 175) {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Privacy & Generation Note",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "This scan runs strictly on your device only when opened or when you tap Scan Device. Lufash AI never reads your IMEI, contacts, messages, call logs, passwords, or personal files, and never uploads scan results to a server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Lufash AI defaults to offline on-device rendering using Android MediaCodec H.264 hardware encoding for image/keyframe/reference reels, with an optional remote cloud backend (VIDEO_BACKEND_URL). Scanning optimizes local animations, layout, playback handling, and memory/storage checks without silently altering your chosen duration, aspect ratio, resolution, or quality.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SectionCard(
    icon: ImageVector,
    section: CompatibilitySectionResult,
    iconTint: Color
) {
    GlassCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        SectionHeaderRow(icon = icon, section = section, iconTint = iconTint)
    }
}

@Composable
private fun SectionHeaderRow(
    icon: ImageVector,
    section: CompatibilitySectionResult,
    iconTint: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassIconBadge(
            icon = icon,
            contentDescription = null,
            containerSize = 38.dp,
            iconSize = 19.dp,
            tint = iconTint,
            gradient = GlassBrushes.cardSheen,
            shape = RoundedCornerShape(12.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                CompatibilityBadge(status = section.status)
            }
            Text(
                text = section.summary,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            Text(
                text = section.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun CompatibilityBadge(status: CompatibilityStatus) {
    val (bg, fg, icon) = when (status) {
        CompatibilityStatus.COMPATIBLE -> Triple(StatusSuccessContainer, StatusSuccess, Icons.Filled.CheckCircle)
        CompatibilityStatus.LIMITED -> Triple(StatusWarningContainer, StatusWarning, Icons.Filled.WarningAmber)
        CompatibilityStatus.UNSUPPORTED -> Triple(StatusErrorContainer, StatusError, Icons.Filled.ErrorOutline)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.label,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = fg
            )
        }
    }
}

@Composable
private fun CodecChip(codec: VideoCodecSupport) {
    val bg = when {
        !codec.isSupported -> StatusErrorContainer
        codec.supports1080p -> StatusSuccessContainer
        else -> StatusWarningContainer
    }
    val fg = when {
        !codec.isSupported -> StatusError
        codec.supports1080p -> StatusSuccess
        else -> StatusWarning
    }
    val resText = when {
        !codec.isSupported -> "Missing"
        codec.supports4k -> "4K HW/SW"
        codec.supports1080p -> "1080p${if (codec.isHardwareAccelerated) " HW" else " SW"}"
        codec.supports720p -> "720p${if (codec.isHardwareAccelerated) " HW" else " SW"}"
        else -> "Basic"
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = codec.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = resText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg
            )
        }
    }
}

@Composable
private fun InfoPillRow(
    icon: ImageVector,
    title: String,
    value: String,
    status: CompatibilityStatus
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = GlassPureWhite.copy(alpha = 0.74f),
        border = BorderStroke(1.dp, GlassBorderCool)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AccentContainer.copy(alpha = 0.65f)
            ) {
                Text(
                    text = if (status == CompatibilityStatus.COMPATIBLE) "OK" else "Info",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (status == CompatibilityStatus.COMPATIBLE) StatusSuccess else StatusWarning,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}
