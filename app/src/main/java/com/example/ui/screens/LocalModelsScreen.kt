package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.local.CinematicRenderPlan
import com.example.data.local.CinematicRenderPlanner
import com.example.data.local.DeviceResourceMonitor
import com.example.data.local.DeviceResourceSnapshot
import com.example.data.local.InstalledLocalModelRecord
import com.example.data.local.LocalModelManager
import com.example.data.local.LocalVideoModelSpec
import com.example.data.local.MediaTekDeviceProfile
import com.example.data.local.MediaTekHardwareProfiler
import com.example.data.local.ModelCompatibilityLevel
import com.example.data.local.ModelDownloadState
import com.example.data.local.RenderSafetyLevel
import com.example.data.local.RuntimeCompatibilityRow
import com.example.data.local.RuntimeSupportStatus
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalModelsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadState by LocalModelManager.downloadState.collectAsStateWithLifecycle()

    var resources by remember { mutableStateOf<DeviceResourceSnapshot?>(null) }
    var deviceProfile by remember { mutableStateOf<MediaTekDeviceProfile?>(null) }
    var samplePlan by remember { mutableStateOf<CinematicRenderPlan?>(null) }
    var installedRecords by remember { mutableStateOf<Map<String, InstalledLocalModelRecord>>(emptyMap()) }
    var activeModelId by remember { mutableStateOf(LocalModelManager.getActiveModelId(context)) }
    var totalStoredBytes by remember { mutableStateOf(0L) }
    var downloadDialogSpec by remember { mutableStateOf<LocalVideoModelSpec?>(null) }
    var pendingImportModelId by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    fun refreshState() {
        scope.launch {
            val snap = withContext(Dispatchers.Default) { DeviceResourceMonitor.captureSnapshot(context) }
            val profile = withContext(Dispatchers.Default) { MediaTekHardwareProfiler.inspect(context, snap) }
            val plan = withContext(Dispatchers.Default) {
                CinematicRenderPlanner.createPlan(
                    resolution = VideoResolution.RES_720P,
                    aspectRatio = VideoAspectRatio.RATIO_16_9,
                    quality = VideoQuality.CINEMATIC,
                    durationSeconds = 10,
                    safeAppMemoryBudgetBytes = profile.safeAppMemoryBudgetBytes,
                    referenceCount = 3
                )
            }
            val installed = withContext(Dispatchers.IO) { LocalModelManager.listInstalledRecords(context) }
            val bytes = withContext(Dispatchers.IO) { LocalModelManager.getTotalStoredModelBytes(context) }
            resources = snap
            deviceProfile = profile
            samplePlan = plan
            installedRecords = installed
            totalStoredBytes = bytes
            activeModelId = LocalModelManager.getActiveModelId(context)
        }
    }

    LaunchedEffect(Unit) {
        refreshState()
    }

    LaunchedEffect(downloadState) {
        when (val st = downloadState) {
            is ModelDownloadState.Completed -> {
                statusNotice = st.message
                refreshState()
            }
            is ModelDownloadState.Error -> {
                statusNotice = st.message
            }
            else -> Unit
        }
    }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val modelId = pendingImportModelId
        pendingImportModelId = null
        if (uri != null && !modelId.isNullOrBlank()) {
            scope.launch {
                LocalModelManager.importLocalModelFile(context, modelId, uri)
                refreshState()
            }
        }
    }

    downloadDialogSpec?.let { spec ->
        DownloadUrlDialog(
            spec = spec,
            onDismiss = { downloadDialogSpec = null },
            onStartDownload = { url, sha256 ->
                downloadDialogSpec = null
                scope.launch {
                    LocalModelManager.downloadModelFromHttpsUrl(
                        context = context,
                        modelId = spec.id,
                        httpsUrl = url,
                        expectedSha256 = sha256.takeIf { it.isNotBlank() }
                    )
                    refreshState()
                }
            }
        )
    }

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
                        modifier = Modifier.testTag("local_models_back_button")
                    ) {
                        GlassIconBadge(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            containerSize = 38.dp,
                            iconSize = 20.dp,
                            tint = TextPrimary,
                            gradient = GlassBrushes.cardSheen,
                            shape = CircleShape
                        )
                    }
                    Column {
                        Text(
                            text = "Local AI Models",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "On-device video engine & offline storage",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = { refreshState() },
                    modifier = Modifier.testTag("local_models_refresh_button")
                ) {
                    GlassIconBadge(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Refresh Resources",
                        containerSize = 38.dp,
                        iconSize = 19.dp,
                        tint = AccentViolet,
                        gradient = GlassBrushes.cardSheen,
                        shape = CircleShape
                    )
                }
            }
        }

        // Live Device Resources Card
        resources?.let { snap ->
            val safety = DeviceResourceMonitor.evaluateRenderSafety(snap)
            item {
                GlassEntrance {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        showEdgeLight = true,
                        contentPadding = PaddingValues(18.dp),
                        elevation = 16.dp
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                    GlassIconBadge(
                                        icon = Icons.Filled.OfflineBolt,
                                        contentDescription = null,
                                        containerSize = 42.dp,
                                        iconSize = 22.dp,
                                        tint = AccentViolet,
                                        gradient = GlassBrushes.iconSoftBlueViolet,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Device AI Readiness",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = safety.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                SafetyBadge(safety.level)
                            }

                            ResourceRow(
                                icon = Icons.Filled.Memory,
                                label = "RAM Headroom",
                                value = "${DeviceCompatibilityScanner.formatBytes(snap.availableRamBytes)} free / ${DeviceCompatibilityScanner.formatBytes(snap.totalRamBytes)}"
                            )
                            ResourceRow(
                                icon = Icons.Filled.Storage,
                                label = "Internal Storage",
                                value = "${DeviceCompatibilityScanner.formatBytes(snap.availableStorageBytes)} free (${DeviceCompatibilityScanner.formatBytes(totalStoredBytes)} used by models)"
                            )
                            ResourceRow(
                                icon = Icons.Filled.Speed,
                                label = "GPU & Encoder",
                                value = "${snap.gpuAccelerationLabel} · ${snap.encoderLabel}"
                            )
                            ResourceRow(
                                icon = Icons.Filled.OfflineBolt,
                                label = "NPU / NNAPI",
                                value = snap.npuAccelerationLabel
                            )
                            ResourceRow(
                                icon = Icons.Filled.DeviceThermostat,
                                label = "Thermal State",
                                value = snap.thermalState.label
                            )
                            ResourceRow(
                                icon = Icons.Filled.BatteryChargingFull,
                                label = "Battery & Power",
                                value = buildString {
                                    if (snap.batteryPercent >= 0) append("${snap.batteryPercent}%") else append("Unknown")
                                    if (snap.isCharging) append(" · Charging")
                                    if (snap.isPowerSaveMode) append(" · Battery Saver")
                                }
                            )

                            Text(
                                text = "Supported local encode qualities: ${snap.supportedLocalResolutions.joinToString(" · ") { it.label }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AccentBlue
                            )
                        }
                    }
                }
            }
        }

        // Target Hardware, GPU Probe & Runtime Compatibility Matrix
        deviceProfile?.let { profile ->
            item {
                GlassEntrance(delayMillis = 30) {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "SoC & GPU Runtime Probe",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = profile.profileSummary,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AccentBlue
                            )
                            ResourceRow(
                                icon = Icons.Filled.Speed,
                                label = "OpenGL ES / GPU Renderer",
                                value = buildString {
                                    if (profile.gpu.vendor.isNotBlank()) append("${profile.gpu.vendor} · ")
                                    append(profile.gpu.renderer.ifBlank { profile.gpu.family.label })
                                    if (profile.gpu.vulkanVersionLabel.isNotBlank()) {
                                        append(" · ${profile.gpu.vulkanVersionLabel}")
                                    }
                                }
                            )
                            ResourceRow(
                                icon = Icons.Filled.Memory,
                                label = "Safe App Memory Budget",
                                value = "${DeviceCompatibilityScanner.formatBytes(profile.safeAppMemoryBudgetBytes)} (reserves ~2.0 GB for Android OS)"
                            )
                            Text(
                                text = "Inference Runtime Matrix",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            profile.runtimeMatrix.forEach { row ->
                                RuntimeMatrixRowCard(row)
                            }
                        }
                    }
                }
            }
        }

        // Tiled Memory & Progressive Chunk Plan (720p / 10s Target)
        samplePlan?.let { plan ->
            item {
                GlassEntrance(delayMillis = 35) {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Cinematic Tiled Plan (720p · 10s)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (plan.fitsInMemoryBudget) StatusSuccessContainer else StatusWarningContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        (if (plan.fitsInMemoryBudget) StatusSuccess else StatusWarning).copy(alpha = 0.28f)
                                    )
                                ) {
                                    Text(
                                        text = if (plan.fitsInMemoryBudget) "FITS BUDGET" else "TIGHT RAM",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (plan.fitsInMemoryBudget) StatusSuccess else StatusWarning,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                InfoTag("${plan.width}×${plan.height} · ${plan.fps} fps")
                                InfoTag("${plan.tileCountY} strips × ${plan.tileHeightPx}px")
                                InfoTag("${plan.totalChunks} chunks (${plan.chunkFrames}f ea)")
                                InfoTag("Est. ${DeviceCompatibilityScanner.formatBytes(plan.estimatedPeakWorkingRamBytes)} RAM")
                            }
                            Text(
                                text = "Neural latent target: ${plan.neuralLatentTarget}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = AccentViolet
                            )
                            Text(
                                text = plan.explanation,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (plan.requiresPhysicalDeviceVerification) StatusWarning else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Honest Local Capability Summary
        item {
            GlassEntrance(delayMillis = 40) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "On-Device Capability Status",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Ready Offline Now: Guest Mode, isolated local storage, Image-to-Video (MediaCodec tiled MP4), First/Last Frame transitions, Multi-Reference OmniFrame storyboard MP4 with tone consistency, live progress, notifications & thermal guard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusSuccess
                        )
                        Text(
                            text = "Requires Native Diffusion Runtime: Pure Text-to-Video neural live-action synthesis requires both quantized weights (e.g. SD 1.5 Q4_K_M + AnimateDiff) and a compiled native runtime (stable-diffusion.cpp Vulkan or LiteRT NeuroPilot) linked into the APK. Qualcomm QNN is incompatible with MediaTek Dimensity 7050.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusWarning
                        )
                    }
                }
            }
        }

        // Status / Error Feedback
        if (!statusNotice.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GlassPureWhite.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusNotice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                statusNotice = null
                                LocalModelManager.clearDownloadState()
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("OK", color = AccentViolet)
                        }
                    }
                }
            }
        }

        // Model Catalog
        items(LocalModelManager.MODEL_CATALOG, key = { it.id }) { spec ->
            val snap = resources
            val compat = snap?.let { LocalModelManager.evaluateCompatibility(spec, it) }
            val record = installedRecords[spec.id]
            val isInstalled = spec.isBuiltIn || record != null
            val isSelected = activeModelId == spec.id
            val isDownloadingThis = downloadState is ModelDownloadState.Downloading &&
                (downloadState as ModelDownloadState.Downloading).modelId == spec.id
            val isVerifyingThis = downloadState is ModelDownloadState.Verifying &&
                (downloadState as ModelDownloadState.Verifying).modelId == spec.id

            GlassEntrance(delayMillis = 60) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    borderBrush = if (isSelected) GlassBrushes.activeCrystalBorder else GlassBrushes.specularBorder,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.testTag("local_model_card_${spec.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = spec.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${spec.family} · ${spec.license}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            if (compat != null) {
                                CompatChip(compat.level)
                            }
                        }

                        Text(
                            text = spec.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InfoTag(if (spec.isBuiltIn) "Built-in (0 MB)" else DeviceCompatibilityScanner.formatBytes(spec.sizeBytes))
                            InfoTag("RAM ${DeviceCompatibilityScanner.formatBytes(spec.minRamBytes)}+")
                            InfoTag("Free ${DeviceCompatibilityScanner.formatBytes(spec.minFreeStorageBytes)}+")
                            if (spec.requires64Bit) InfoTag("64-bit")
                            if (spec.requiresVulkan) InfoTag("Vulkan")
                            InfoTag(spec.recommendedRuntime.displayName)
                        }

                        if (spec.targetOutputHint.isNotBlank()) {
                            Text(
                                text = "Output target: ${spec.targetOutputHint}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AccentViolet
                            )
                        }

                        Text(
                            text = "Modes: ${spec.supportedModes.joinToString(", ") { it.shortTitle }}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = AccentBlue
                        )

                        if (compat != null && compat.reasons.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                compat.reasons.forEach { reason ->
                                    Text(
                                        text = "• $reason",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (compat.level == ModelCompatibilityLevel.INCOMPATIBLE) StatusError else StatusWarning
                                    )
                                }
                            }
                        }

                        if (spec.runtimeNote.isNotBlank()) {
                            Text(
                                text = spec.runtimeNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        if (record != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StatusSuccessContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Stored locally: ${record.fileName} (${DeviceCompatibilityScanner.formatBytes(record.fileSizeBytes)})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = StatusSuccess,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Source: ${record.sourceLabel} · SHA-256: ${record.sha256.take(16)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        if (isDownloadingThis) {
                            val dl = downloadState as ModelDownloadState.Downloading
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val pct = dl.progressPercent
                                if (pct != null) {
                                    LinearProgressIndicator(
                                        progress = { pct / 100f },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                        color = AccentViolet,
                                        trackColor = AccentContainer
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                        color = AccentViolet,
                                        trackColor = AccentContainer
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${DeviceCompatibilityScanner.formatBytes(dl.bytesReceived)}${if (dl.totalBytes > 0) " / ${DeviceCompatibilityScanner.formatBytes(dl.totalBytes)}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentViolet
                                    )
                                    TextButton(
                                        onClick = { LocalModelManager.cancelActiveDownload() },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Cancel", color = StatusError)
                                    }
                                }
                            }
                        } else if (isVerifyingThis) {
                            Text(
                                text = "Verifying SHA-256 checksum & storing offline...",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AccentViolet
                            )
                        }

                        // Action Buttons
                        if (spec.isBuiltIn) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) StatusSuccessContainer else AccentContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, if (isSelected) StatusSuccess.copy(alpha = 0.3f) else GlassBorderCool),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = StatusSuccess,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isSelected) "Active Offline Engine" else "Installed · Tap to Activate",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSelected) StatusSuccess else AccentViolet
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isInstalled) {
                                    GlassGradientButton(
                                        onClick = { downloadDialogSpec = spec },
                                        enabled = compat?.level != ModelCompatibilityLevel.INCOMPATIBLE && !isDownloadingThis,
                                        height = 48.dp,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier.weight(1f).testTag("download_model_${spec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDownload,
                                            contentDescription = null,
                                            tint = TextOnGradient,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "HTTPS URL",
                                            color = TextOnGradient,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingImportModelId = spec.id
                                            importPicker.launch(arrayOf("*/*"))
                                        },
                                        shape = RoundedCornerShape(13.dp),
                                        border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = GlassPureWhite.copy(alpha = 0.86f),
                                            contentColor = AccentViolet
                                        ),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("import_model_${spec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            tint = AccentViolet,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Import File", fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            LocalModelManager.setActiveModelId(context, spec.id)
                                            activeModelId = spec.id
                                        },
                                        shape = RoundedCornerShape(13.dp),
                                        border = BorderStroke(1.dp, if (isSelected) StatusSuccess else AccentViolet.copy(alpha = 0.45f)),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text(
                                            text = if (isSelected) "Selected" else "Select Slot",
                                            color = if (isSelected) StatusSuccess else AccentViolet,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            LocalModelManager.deleteInstalledModel(context, spec.id)
                                            statusNotice = "Removed ${spec.displayName} weights from device."
                                            refreshState()
                                        },
                                        shape = RoundedCornerShape(13.dp),
                                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.40f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = StatusErrorContainer.copy(alpha = 0.72f),
                                            contentColor = StatusError
                                        ),
                                        modifier = Modifier.height(48.dp).testTag("delete_model_${spec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete Model",
                                            tint = StatusError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun DownloadUrlDialog(
    spec: LocalVideoModelSpec,
    onDismiss: () -> Unit,
    onStartDownload: (url: String, sha256: String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var sha256 by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GlassPureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Download ${spec.displayName}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a direct HTTPS URL to compatible quantized weights (${spec.supportedExtensions.joinToString(", ") { ".$it" }}). The file is stored offline and never executes native code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("HTTPS Weights URL") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentViolet,
                        unfocusedBorderColor = GlassBorderCool,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("model_download_url_input")
                )
                OutlinedTextField(
                    value = sha256,
                    onValueChange = { sha256 = it },
                    label = { Text("Expected SHA-256 (Optional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentViolet,
                        unfocusedBorderColor = GlassBorderCool,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onStartDownload(url.trim(), sha256.trim()) },
                enabled = url.trim().startsWith("https://", ignoreCase = true),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Download", color = AccentViolet, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ResourceRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GlassPureWhite.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, GlassBorderCool),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
            }
        }
    }
}

@Composable
private fun SafetyBadge(level: RenderSafetyLevel) {
    val (bg, fg, text) = when (level) {
        RenderSafetyLevel.SAFE -> Triple(StatusSuccessContainer, StatusSuccess, "READY")
        RenderSafetyLevel.WARNING -> Triple(StatusWarningContainer, StatusWarning, "CAUTION")
        RenderSafetyLevel.BLOCKED -> Triple(StatusErrorContainer, StatusError, "BLOCKED")
    }
    Surface(shape = RoundedCornerShape(8.dp), color = bg, border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CompatChip(level: ModelCompatibilityLevel) {
    val (bg, fg, icon) = when (level) {
        ModelCompatibilityLevel.COMPATIBLE -> Triple(StatusSuccessContainer, StatusSuccess, Icons.Filled.CheckCircle)
        ModelCompatibilityLevel.LIMITED -> Triple(StatusWarningContainer, StatusWarning, Icons.Filled.WarningAmber)
        ModelCompatibilityLevel.INCOMPATIBLE -> Triple(StatusErrorContainer, StatusError, Icons.Filled.ErrorOutline)
    }
    Surface(shape = RoundedCornerShape(9.dp), color = bg, border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = level.label, tint = fg, modifier = Modifier.size(13.dp))
            Text(
                text = level.label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = fg
            )
        }
    }
}

@Composable
private fun RuntimeMatrixRowCard(row: RuntimeCompatibilityRow) {
    val (bg, fg) = when (row.status) {
        RuntimeSupportStatus.READY_NOW -> StatusSuccessContainer to StatusSuccess
        RuntimeSupportStatus.COMPATIBLE_NEEDS_BUNDLE -> AccentContainer to AccentViolet
        RuntimeSupportStatus.EXPERIMENTAL -> StatusWarningContainer to StatusWarning
        RuntimeSupportStatus.INCOMPATIBLE -> StatusErrorContainer to StatusError
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GlassPureWhite.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = row.runtime.displayName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = row.status.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = row.reason,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun InfoTag(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = AccentContainer.copy(alpha = 0.60f),
        border = BorderStroke(1.dp, GlassBorderCool)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

