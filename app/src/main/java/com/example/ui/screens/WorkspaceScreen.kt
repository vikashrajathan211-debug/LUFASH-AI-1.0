package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.ai.EngineInfo
import com.example.data.ai.MotionAndOpticsPresets
import com.example.data.ai.VerifiedVideoModelSpec
import com.example.data.model.GenerationMode
import com.example.data.model.ReferenceImageItem
import com.example.data.model.SessionMode
import com.example.data.model.VideoAspectRatio
import com.example.data.network.LiveConnectivityState
import com.example.ui.components.CinemaModeCard
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassChipPill
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.GlassLogoHalo
import com.example.ui.components.CinematicVideoLoadingScreen
import com.example.ui.components.EngineDropdownSelector
import com.example.ui.components.LiquidGenerationCard
import com.example.ui.components.LiquidRenderPhase
import com.example.ui.components.WaterDropletAccent
import com.example.data.model.ReferenceUploadStatus
import com.example.ui.permissions.rememberRenderNotificationGate
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentContainer
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassBorderSubtle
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
import com.example.ui.viewmodel.GenerationUiState
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.StudioWorkspaceState

@Composable
fun WorkspaceScreen(
    viewModel: StudioViewModel,
    sessionMode: SessionMode,
    workspace: StudioWorkspaceState,
    generationState: GenerationUiState,
    onNavigateToPreview: () -> Unit,
    onOpenCreations: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    showGenerationOverlay: Boolean = false,
    onOpenLocalModels: () -> Unit = {}
) {
    val context = LocalContext.current
    val connectivity by viewModel.connectivityState.collectAsStateWithLifecycle()
    val mobileCapability by viewModel.mobileCapability.collectAsStateWithLifecycle()
    var replacingRefId by remember { mutableStateOf<String?>(null) }
    var pendingExperimentalOverride by remember { mutableStateOf(false) }
    var showExperimentalWarningDialog by remember { mutableStateOf(false) }

    val requestNotificationAndGenerate = rememberRenderNotificationGate {
        val useOverride = pendingExperimentalOverride
        pendingExperimentalOverride = false
        viewModel.generateVideo(context, onNavigateToPreview, experimentalOverride = useOverride)
    }

    if (showExperimentalWarningDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showExperimentalWarningDialog = false },
            containerColor = GlassPureWhite,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Experimental Generation Mode",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This device is marked ${mobileCapability?.verdict?.label ?: "EXPERIMENTAL — NOT OFFICIALLY COMPATIBLE"}.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = StatusWarning
                    )
                    Text(
                        text = "Attempting local generation may cause slow performance, high memory usage, overheating, or generation failure. Automatic Low-Resource Mode and crash protection will stay active. No server fallback or fake zoom/slideshow video will be used.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    mobileCapability?.lowResourceProfile?.let { profile ->
                        Text(
                            text = "Safe config: ${profile.targetResolution.label} · ${profile.targetFps} fps · batch ${profile.batchSize} · ${profile.executionBackend}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            },
            confirmButton = {
                GlassGradientButton(
                    onClick = {
                        showExperimentalWarningDialog = false
                        pendingExperimentalOverride = true
                        requestNotificationAndGenerate()
                    },
                    height = 48.dp,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("experimental_warning_confirm_button")
                ) {
                    Text(
                        text = "Proceed Anyway",
                        color = TextOnGradient,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { showExperimentalWarningDialog = false },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("experimental_warning_cancel_button")
                ) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    // Zero-permission Android Photo Pickers
    val firstFramePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.setFirstFrame(it.toString()) }
    }

    val lastFramePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.setLastFrame(it.toString()) }
    }

    val multiRefPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = StudioViewModel.MAX_REFERENCE_IMAGES
        )
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addReferenceImages(uris.map { it.toString() })
        }
    }

    val singleRefAddPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.addReferenceImages(listOf(it.toString())) }
    }

    val replaceRefPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val id = replacingRefId
        if (uri != null && id != null) {
            viewModel.replaceReferenceImage(id, uri.toString())
        }
        replacingRefId = null
    }

    // Full-screen cinematic liquid-glass live generation timeline while actively watching
    if (generationState is GenerationUiState.Generating && showGenerationOverlay) {
        CinematicVideoLoadingScreen(
            estimatedRemainingSeconds = generationState.estimatedRemainingSeconds,
            jobId = generationState.operationName.ifBlank { generationState.jobId },
            providerTaskId = generationState.providerTaskId,
            startedAtMillis = generationState.startedAtMillis,
            connectionWarning = generationState.connectionWarning,
            thumbnailUri = generationState.thumbnailUri,
            stage = generationState.stage,
            progressPercent = generationState.progressPercent,
            statusMessage = generationState.statusMessage,
            onContinueInBackground = viewModel::continueInBackground,
            onBackCancel = { viewModel.cancelActiveGeneration(context) }
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Unified Frosted Glass Top Bar: Logo, App Name, Status, Creations/Settings/Profile
        StudioTopBar(
            sessionMode = sessionMode,
            onOpenCreations = onOpenCreations,
            onOpenSettings = onOpenSettings,
            onOpenProfile = onOpenProfile
        )

        // Main Workspace:
        // Mode-specific image uploads (only when required by mode)
        // -> Duration -> Aspect Ratio -> Video Quality -> Select Model -> Cinema Mode -> Prompt -> Generate Video
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (generationState is GenerationUiState.Generating && !showGenerationOverlay) {
                BackgroundRenderBanner(
                    state = generationState,
                    onOpenTimeline = viewModel::reopenGenerationTimeline
                )
            }

            // COMPACT EXPANDABLE ENGINE DROPDOWN (LUFASH 1.0.0 — SELECT ENGINE ▼)
            EngineDropdownSelector(
                hasConfirmedVersion = workspace.hasConfirmedVersion,
                selectedEngineId = workspace.selectedEngineId,
                connectivity = connectivity,
                mobileCapability = mobileCapability,
                onSelectServer = {
                    viewModel.confirmSelectedVersion(
                        com.example.data.ai.VideoModelRegistry.ENGINE_SERVER_ID,
                        null
                    )
                },
                onSelectMobile = {
                    val report = com.example.data.local.MobileDeviceCapabilityScanner.scan(context)
                    viewModel.confirmSelectedVersion(
                        com.example.data.ai.VideoModelRegistry.ENGINE_MOBILE_ID,
                        report
                    )
                }
            )

            // Minimal real-time status line once an engine is selected
            if (workspace.hasConfirmedVersion) {
                if (workspace.isSelectedEngineOnDevice) {
                    val report = mobileCapability
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = (if (report?.supportsLocalGenerativeVideo == true) StatusSuccessContainer else StatusErrorContainer).copy(alpha = 0.78f),
                        border = BorderStroke(
                            1.dp,
                            (if (report?.supportsLocalGenerativeVideo == true) StatusSuccess else StatusError).copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mobile_engine_status_strip")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = report?.let { "${it.verdict.label} · ${it.deviceModel}" }
                                    ?: "Scanning device compatibility...",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (report?.supportsLocalGenerativeVideo == true) StatusSuccess else StatusError
                            )
                            Text(
                                text = report?.compatibilityMessage
                                    ?: "Checking local runtime and hardware capabilities.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            report?.lowResourceProfile?.let { profile ->
                                val plan = report.dynamicQualityPlan
                                val enhancedTag = when {
                                    report.enhancedModeEnabled -> "Enhanced ON"
                                    plan.ramProfile.isSixGbPlusTier -> "Enhanced gated (hardware/model check failed)"
                                    else -> "Standard optimization"
                                }
                                Text(
                                    text = "${plan.ramProfile.label} · Safe AI budget: ${plan.safeAiBudgetLabel} · $enhancedTag",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AccentViolet
                                )
                                Text(
                                    text = "Runtime: ${report.runtimeSelection.selectedLabel} · Self-test: ${report.selfTestReport.summary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                profile.thermalWarning?.let { tw ->
                                    Text(
                                        text = tw,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusWarning
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LiveConnectionStatusCard(
                        connectivity = connectivity,
                        selectedEngineId = workspace.selectedEngineId,
                        selectedEngineName = workspace.selectedEngineDisplayName,
                        onRefresh = viewModel::refreshConnectivity
                    )
                }
            }

            // Mode-specific Frame / Reference Uploads
            if (workspace.mode.supportsFirstFrame || workspace.mode.supportsLastFrame) {
                GlassEntrance {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp),
                        elevation = 10.dp
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (workspace.mode.supportsFirstFrame) {
                                val firstLabel = if (workspace.mode == GenerationMode.FIRST_LAST_FRAME) {
                                    "First Frame"
                                } else {
                                    "Image"
                                }
                                FrameUploadSlot(
                                    label = firstLabel,
                                    imageUri = workspace.firstFrameUri,
                                    onPick = {
                                        firstFramePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemove = { viewModel.setFirstFrame(null) },
                                    testTag = "first_frame_upload"
                                )
                            }
                            if (workspace.mode.supportsLastFrame) {
                                FrameUploadSlot(
                                    label = "Last Frame",
                                    imageUri = workspace.lastFrameUri,
                                    onPick = {
                                        lastFramePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemove = { viewModel.setLastFrame(null) },
                                    testTag = "last_frame_upload"
                                )
                            }
                        }
                    }
                }
            }

            if (workspace.mode.supportsReferenceImages) {
                val refLabel = if (workspace.mode == GenerationMode.CHARACTER_REFERENCE) {
                    "Character References"
                } else {
                    "Reference Images"
                }
                GlassEntrance {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp),
                        elevation = 10.dp
                    ) {
                        ReferenceStripSection(
                            label = refLabel,
                            items = workspace.referenceImages,
                            maxItems = StudioViewModel.MAX_REFERENCE_IMAGES,
                            modelMaxItems = workspace.selectedEngineMaxReferenceImages,
                            modelName = workspace.selectedEngineDisplayName,
                            onAdd = {
                                val remaining = StudioViewModel.MAX_REFERENCE_IMAGES - workspace.referenceImages.size
                                if (remaining <= 0) return@ReferenceStripSection
                                if (remaining == 1) {
                                    singleRefAddPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } else {
                                    multiRefPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            },
                            onReplace = { id ->
                                replacingRefId = id
                                replaceRefPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRemove = { id -> viewModel.removeReferenceImage(id) },
                            onRetry = { id ->
                                viewModel.updateReferenceUploadStatus(id, ReferenceUploadStatus.IDLE, null)
                                requestNotificationAndGenerate()
                            }
                        )
                    }
                }
            }

            // Floating 3D Crystal Panel: 1. Duration -> 2. Aspect Ratio -> 3. Video Quality -> 4. Select Model
            GlassEntrance(delayMillis = 40) {
                GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    elevation = 16.dp,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Duration Selector (strictly derived from active engine capabilities)
                        MinimalSettingRow(label = "Duration") {
                            val allDurations = MotionAndOpticsPresets.ALL_DURATION_CHOICES
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                allDurations.forEach { sec ->
                                    val supported = sec in workspace.supportedDurations
                                    StudioOptionPill(
                                        label = "${sec}s",
                                        selected = workspace.durationSeconds == sec,
                                        enabled = supported,
                                        onClick = { viewModel.updateDuration(sec) },
                                        modifier = Modifier
                                            .width(62.dp)
                                            .testTag("duration_${sec}s")
                                    )
                                }
                            }
                            Text(
                                text = "${workspace.selectedEngineDisplayName} strictly targets ${workspace.supportedDurations.joinToString(", ") { "${it}s" }} (no frame duplication or slowdown).",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        // Aspect Ratio Selector (strictly per active engine)
                        MinimalSettingRow(label = "Aspect Ratio") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VideoAspectRatio.entries.forEach { ratio ->
                                    val supported = ratio in workspace.supportedAspectRatios
                                    StudioOptionPill(
                                        label = ratio.label,
                                        selected = workspace.aspectRatio == ratio,
                                        enabled = supported,
                                        onClick = { viewModel.updateAspectRatio(ratio) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("aspect_${ratio.label}")
                                    )
                                }
                            }
                        }

                        // Resolution Selector (strictly per active engine)
                        if (workspace.supportedResolutions.isNotEmpty()) {
                            MinimalSettingRow(label = "Resolution") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    workspace.supportedResolutions.forEach { res ->
                                        StudioOptionPill(
                                            label = res.label,
                                            selected = workspace.resolution == res,
                                            onClick = { viewModel.updateResolution(res) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("quality_${res.label}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cinema Mode & Real Film Lens Selector (separate Motion Control panels removed)
            GlassEntrance(delayMillis = 80) {
                CinemaModeCard(
                    enabled = workspace.cinemaMode,
                    selectedLens = workspace.cinemaLens,
                    isCharacterMode = workspace.mode == GenerationMode.CHARACTER_REFERENCE,
                    onToggle = viewModel::toggleCinemaMode,
                    onSelectLens = viewModel::selectCinemaLens,
                    selectedLensGearId = workspace.selectedLensGearId,
                    selectedLensFocalMm = workspace.selectedLensFocalMm,
                    selectedCameraGearId = workspace.selectedCameraGearId,
                    apertureLook = workspace.apertureLook,
                    focusBehavior = workspace.focusBehavior,
                    framingComposition = workspace.framingComposition,
                    onSelectLensGear = viewModel::selectLensGear,
                    onSelectCameraGear = viewModel::selectCameraGear,
                    onSelectApertureLook = viewModel::updateApertureLook,
                    onSelectFocusBehavior = viewModel::updateFocusBehavior,
                    onSelectFramingComposition = viewModel::updateFramingComposition
                )
            }

            // 5. Prompt Input 3D Crystal Card
            GlassEntrance(delayMillis = 110) {
                GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    showEdgeLight = workspace.prompt.isNotBlank(),
                    elevation = 16.dp,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Prompt",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            Surface(
                                shape = CircleShape,
                                color = AccentContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, GlassPureWhite.copy(alpha = 0.85f))
                            ) {
                                Text(
                                    text = "${workspace.prompt.length}/2000",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentViolet,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = workspace.prompt,
                            onValueChange = viewModel::updatePrompt,
                            placeholder = {
                                Text(
                                    text = "Describe the scene you want to create...",
                                    color = TextMuted
                                )
                            },
                            minLines = 4,
                            maxLines = 7,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentViolet,
                                unfocusedBorderColor = GlassBorderCool,
                                focusedContainerColor = GlassPureWhite.copy(alpha = 0.92f),
                                unfocusedContainerColor = GlassPureWhite.copy(alpha = 0.72f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = AccentBlue
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("prompt_input_field")
                        )
                    }
                }
            }

            // Liquid-Glass Real Generation State Card (only when active/completed/error)
            GenerationStatusBanner(
                generationState = generationState,
                onCancel = { viewModel.cancelActiveGeneration(context) },
                onRetry = { viewModel.retryLastGeneration(context, onNavigateToPreview) },
                onOpenPreview = onNavigateToPreview,
                onOpenLocalModels = onOpenLocalModels
            )

            // 6. Generate Video 3D Liquid Glass Button — never hard-blocks Mobile Device experimental attempts
            val isMobileEngine = workspace.isSelectedEngineOnDevice
            val isMobileExperimental = isMobileEngine && mobileCapability?.supportsLocalGenerativeVideo != true
            val engineBlocker = when {
                !workspace.hasConfirmedVersion -> "Select an engine using the dropdown at the top."
                isMobileEngine -> null // Allow user to attempt Experimental Mode after warning
                else -> connectivity.readinessBlockerForModel(
                    modelId = workspace.selectedEngineId,
                    modelDisplayName = workspace.selectedEngineDisplayName
                )
            }
            val buttonEnabled = generationState !is GenerationUiState.Generating && engineBlocker == null
            if (engineBlocker != null && generationState !is GenerationUiState.Generating) {
                Text(
                    text = engineBlocker,
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusWarning,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            } else if (isMobileExperimental && workspace.hasConfirmedVersion && generationState !is GenerationUiState.Generating) {
                Text(
                    text = "${mobileCapability?.verdict?.label ?: "EXPERIMENTAL — NOT OFFICIALLY COMPATIBLE"} · Warning will appear before attempting local generation.",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusWarning,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            GlassGradientButton(
                onClick = {
                    if (isMobileExperimental) {
                        showExperimentalWarningDialog = true
                    } else {
                        pendingExperimentalOverride = false
                        requestNotificationAndGenerate()
                    }
                },
                enabled = buttonEnabled,
                shape = RoundedCornerShape(18.dp),
                height = 56.dp,
                showEdgeLight = buttonEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (isMobileExperimental) "try_generating_anyway_button" else "generate_video_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = null,
                    tint = TextOnGradient,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        generationState is GenerationUiState.Generating -> "Generating..."
                        !workspace.hasConfirmedVersion -> "Select Engine First"
                        isMobileExperimental -> "TRY GENERATING ANYWAY"
                        engineBlocker != null -> "SERVER OFFLINE"
                        else -> "Generate Video"
                    },
                    color = TextOnGradient,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        // Frosted Glass Bottom Generation Mode Selector
        BottomModeSelector(
            selectedMode = workspace.mode,
            onSelectMode = viewModel::selectMode
        )
    }
}


@Composable
private fun LiveConnectionStatusCard(
    connectivity: LiveConnectivityState,
    selectedEngineId: String,
    selectedEngineName: String,
    onRefresh: () -> Unit
) {
    val isReady = connectivity.isModelAvailable(selectedEngineId)
    val badgeColor = when {
        isReady -> StatusSuccess
        connectivity.deviceOnline && connectivity.backendReachable -> StatusWarning
        else -> StatusError
    }
    val badgeBg = when {
        isReady -> StatusSuccessContainer
        connectivity.deviceOnline && connectivity.backendReachable -> StatusWarningContainer
        else -> StatusErrorContainer
    }
    GlassCard(
        shape = RoundedCornerShape(18.dp),
        elevation = 8.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_connection_status_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = if (isReady) "LUFASH 1.0.0 — SERVER ONLINE" else "SERVER OFFLINE",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isReady) StatusSuccess else badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_connectivity_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh Connection Status",
                        tint = AccentViolet,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusMicroPill(
                    label = if (connectivity.deviceOnline) connectivity.transport.label else "Offline",
                    ok = connectivity.deviceOnline
                )
                StatusMicroPill(
                    label = when {
                        !connectivity.backendConfigured -> "No Server URL"
                        isReady -> "Server Online"
                        else -> "Server Offline"
                    },
                    ok = isReady
                )
            }
            if (!isReady) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeBg.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = connectivity.readinessBlockerForModel(selectedEngineId, selectedEngineName).orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusMicroPill(label: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = (if (ok) StatusSuccessContainer else StatusErrorContainer).copy(alpha = 0.78f),
        border = BorderStroke(1.dp, (if (ok) StatusSuccess else StatusError).copy(alpha = 0.25f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (ok) StatusSuccess else StatusError,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}





@Composable
private fun StudioTopBar(
    sessionMode: SessionMode,
    onOpenCreations: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Surface(
        color = GlassPureWhite.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, GlassPureWhite.copy(alpha = 0.90f)),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Official Logo inside Glass Halo + App Name + Status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    GlassLogoHalo(size = 44.dp) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_studio_emblem),
                            contentDescription = "Lufash AI",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Column {
                        Text(
                            text = "Lufash AI",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (sessionMode is SessionMode.Guest) AccentPink else StatusSuccess)
                            )
                            Text(
                                text = when (sessionMode) {
                                    is SessionMode.Authenticated -> sessionMode.displayName
                                        .substringBefore(" ")
                                        .ifBlank { sessionMode.phoneNumber.ifBlank { "Signed In" } }
                                    is SessionMode.Guest -> "Guest"
                                    else -> "Studio"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sessionMode is SessionMode.Guest) AccentViolet else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Action Icons: My Creations, Settings, Profile (all 48dp touch targets)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenCreations,
                        modifier = Modifier.testTag("topbar_creations_button")
                    ) {
                        GlassIconBadge(
                            icon = Icons.Outlined.VideoLibrary,
                            contentDescription = "My Creations",
                            containerSize = 36.dp,
                            iconSize = 19.dp,
                            tint = AccentBlue,
                            gradient = GlassBrushes.iconSoftCyanBlue
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("topbar_settings_button")
                    ) {
                        GlassIconBadge(
                            icon = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            containerSize = 36.dp,
                            iconSize = 19.dp,
                            tint = TextPrimary,
                            gradient = GlassBrushes.iconSoftBlueViolet
                        )
                    }
                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier.testTag("topbar_profile_button")
                    ) {
                        GlassIconBadge(
                            icon = Icons.Outlined.AccountCircle,
                            contentDescription = "Profile",
                            containerSize = 36.dp,
                            iconSize = 20.dp,
                            tint = AccentViolet,
                            gradient = GlassBrushes.iconSoftVioletPink
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GlassBorderSubtle)
            )
        }
    }
}

@Composable
private fun FrameUploadSlot(
    label: String,
    imageUri: String?,
    onPick: () -> Unit,
    onRemove: () -> Unit,
    testTag: String
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            if (imageUri != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onPick,
                        modifier = Modifier.testTag("${testTag}_replace")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Replace $label",
                            tint = AccentViolet,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("${testTag}_remove")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove $label",
                            tint = StatusError,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            GlassPureWhite.copy(alpha = 0.88f),
                            AccentBlue.copy(alpha = 0.05f),
                            AccentLavender.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(
                    width = if (imageUri != null) 1.6.dp else 1.dp,
                    brush = if (imageUri != null) GlassBrushes.activeCrystalBorder else Brush.linearGradient(
                        listOf(GlassPureWhite, GlassBorderCool)
                    ),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onPick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            if (imageUri != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageUri)
                        .crossfade(true)
                        .build(),
                    contentDescription = label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // Delicate top-edge crystal glass sheen over uploaded frame
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    GlassPureWhite.copy(alpha = 0.24f),
                                    Color.Transparent,
                                    Color.Transparent
                                )
                            )
                        )
                )
            } else {
                WaterDropletAccent(
                    dropletCount = 3,
                    modifier = Modifier.fillMaxSize()
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassIconBadge(
                        icon = Icons.Filled.AddPhotoAlternate,
                        contentDescription = "Upload $label",
                        containerSize = 50.dp,
                        iconSize = 24.dp,
                        tint = AccentViolet,
                        gradient = GlassBrushes.iconSoftBlueViolet,
                        shape = RoundedCornerShape(16.dp)
                    )
                    Text(
                        text = "Upload $label",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceStripSection(
    label: String,
    items: List<ReferenceImageItem>,
    maxItems: Int,
    modelMaxItems: Int,
    modelName: String,
    onAdd: () -> Unit,
    onReplace: (String) -> Unit,
    onRemove: (String) -> Unit,
    onRetry: (String) -> Unit
) {
    val context = LocalContext.current
    val atMaxLimit = items.size >= maxItems

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary
                )
                Text(
                    text = "JPG, JPEG, PNG, WEBP",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Surface(
                shape = CircleShape,
                color = if (atMaxLimit) StatusErrorContainer else AccentContainer.copy(alpha = 0.78f),
                border = BorderStroke(
                    1.dp,
                    if (atMaxLimit) StatusError.copy(alpha = 0.35f) else GlassPureWhite
                ),
                modifier = Modifier.testTag("reference_count_badge")
            ) {
                Text(
                    text = "${items.size}/$maxItems",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (atMaxLimit) StatusError else AccentViolet,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (modelMaxItems < maxItems) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StatusErrorContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_reference_limit_notice")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = StatusError,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$modelName supports up to $modelMaxItems reference image(s).",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusError
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items.forEachIndexed { index, item ->
                val isFailed = item.uploadStatus == ReferenceUploadStatus.FAILED
                Box(
                    modifier = Modifier
                        .size(128.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassPureWhite.copy(alpha = 0.90f))
                        .border(
                            width = if (isFailed) 1.6.dp else 1.2.dp,
                            brush = if (isFailed) {
                                Brush.linearGradient(listOf(StatusError, AccentPink))
                            } else {
                                GlassBrushes.secondaryAccent
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                        .testTag("reference_thumbnail_$index")
                ) {
                    // ContentScale.Fit ensures full original image preview without cropping
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.uriString)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Reference image ${index + 1}",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .clickable { onReplace(item.id) },
                        contentScale = ContentScale.Fit
                    )

                    // Order badge (1..5) preserving reference sequence
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = CircleShape,
                        color = GlassPureWhite.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, GlassBorderCool)
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AccentViolet,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // Frosted white replace & remove controls (48dp touch targets preserved)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(GlassPureWhite.copy(alpha = 0.90f))
                            .border(1.dp, GlassPureWhite, CircleShape),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (isFailed) onRetry(item.id) else onReplace(item.id) },
                            modifier = Modifier.testTag("replace_reference_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = if (isFailed) "Retry upload" else "Replace reference ${index + 1}",
                                tint = if (isFailed) StatusError else AccentViolet,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRemove(item.id) },
                            modifier = Modifier.testTag("remove_reference_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove reference ${index + 1}",
                                tint = StatusError,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (item.uploadStatus == ReferenceUploadStatus.UPLOADED) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp),
                            shape = CircleShape,
                            color = StatusSuccessContainer
                        ) {
                            Text(
                                text = "✓",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = StatusSuccess,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            // Add tile — disabled cleanly after reaching 5 images
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        GlassPureWhite.copy(alpha = if (atMaxLimit) 0.42f else 0.78f)
                    )
                    .border(
                        1.dp,
                        if (atMaxLimit) GlassBorderSubtle else GlassBorderCool,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable(enabled = !atMaxLimit, onClick = onAdd)
                    .testTag("add_reference_images_button"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(8.dp)
                ) {
                    GlassIconBadge(
                        icon = Icons.Filled.Add,
                        contentDescription = if (atMaxLimit) "Maximum 5 images allowed" else "Add reference images",
                        containerSize = 36.dp,
                        iconSize = 20.dp,
                        tint = if (atMaxLimit) TextMuted else AccentViolet,
                        gradient = GlassBrushes.iconSoftVioletPink
                    )
                    Text(
                        text = if (atMaxLimit) "Max 5/5" else "Add Image",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (atMaxLimit) TextMuted else TextSecondary
                    )
                }
            }
        }

        if (atMaxLimit) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AccentContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, GlassPureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("max_reference_images_notice")
            ) {
                Text(
                    text = "Maximum $maxItems images allowed",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AccentViolet,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun MinimalSettingRow(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary
        )
        content()
    }
}

@Composable
private fun StudioOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    GlassChipPill(
        onClick = onClick,
        selected = selected,
        enabled = enabled,
        shape = RoundedCornerShape(13.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = when {
                !enabled -> TextMuted.copy(alpha = 0.55f)
                selected -> AccentViolet
                else -> TextSecondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BackgroundRenderBanner(
    state: GenerationUiState.Generating,
    onOpenTimeline: () -> Unit
) {
    val label = when (state.stage.uppercase()) {
        "RENDERING" -> "Rendering"
        "FINALIZING" -> "Finalizing"
        "COMPLETED" -> "Completed"
        "FAILED" -> "Failed"
        else -> "Processing"
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenTimeline)
            .testTag("background_render_banner"),
        shape = RoundedCornerShape(18.dp),
        borderBrush = GlassBrushes.activeCrystalBorder,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        elevation = 10.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$label · Job ${(state.operationName.ifBlank { state.jobId }).take(14)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val isLocalJob = state.operationName.startsWith("local_")
                    Text(
                        text = state.progressPercent?.let { "$it% · Tap to view live timeline" }
                            ?: if (isLocalJob) {
                                "Running on device · Tap to view live timeline"
                            } else {
                                "Running on server · Tap to view live timeline"
                            },
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentViolet
                    )
                }
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = "Open Timeline",
                    tint = AccentViolet,
                    modifier = Modifier.size(20.dp)
                )
            }
            val pct = state.progressPercent
            if (pct != null) {
                LinearProgressIndicator(
                    progress = { pct.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = AccentViolet,
                    trackColor = AccentContainer
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = AccentViolet,
                    trackColor = AccentContainer
                )
            }
        }
    }
}

@Composable
private fun GenerationStatusBanner(
    generationState: GenerationUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenLocalModels: () -> Unit = {}
) {
    when (generationState) {
        GenerationUiState.Idle -> Unit

        is GenerationUiState.Generating -> {
            val lowerMsg = generationState.statusMessage.lowercase()
            val phase = when {
                lowerMsg.contains("waiting") ||
                    lowerMsg.contains("queued") ||
                    lowerMsg.contains("connecting") ||
                    lowerMsg.contains("initializing") -> LiquidRenderPhase.WAITING
                else -> LiquidRenderPhase.PROCESSING
            }
            // Show numeric percentage ONLY when the backend actually supplies it.
            LiquidGenerationCard(
                phase = phase,
                statusMessage = generationState.statusMessage,
                reportedProgress = generationState.progressPercent,
                onCancel = onCancel
            )
        }

        is GenerationUiState.ConfigurationRequired -> {
            GlassCard(
                modifier = Modifier.testTag("generation_unavailable_banner"),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(16.dp),
                borderBrush = Brush.linearGradient(
                    listOf(GlassPureWhite, AccentLavender.copy(alpha = 0.55f), AccentBlue.copy(alpha = 0.35f))
                ),
                elevation = 10.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = generationState.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AccentViolet
                    )
                    Text(
                        text = generationState.guidance,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onOpenLocalModels,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = GlassPureWhite.copy(alpha = 0.88f),
                            contentColor = AccentViolet
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_local_models_from_banner")
                    ) {
                        Text(
                            text = "Open Local AI Models",
                            color = AccentViolet,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        is GenerationUiState.Error -> {
            LiquidGenerationCard(
                phase = LiquidRenderPhase.FAILED,
                statusMessage = generationState.message,
                onRetry = onRetry
            )
        }

        is GenerationUiState.Success -> {
            LiquidGenerationCard(
                phase = LiquidRenderPhase.COMPLETED,
                statusMessage = "Quality verified. Ready to preview.",
                onOpenPreview = onOpenPreview
            )
        }
    }
}

@Composable
private fun BottomModeSelector(
    selectedMode: GenerationMode,
    onSelectMode: (GenerationMode) -> Unit
) {
    Surface(
        color = GlassPureWhite.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, GlassPureWhite.copy(alpha = 0.92f)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                GlassBorderCool,
                                AccentPink.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GenerationMode.entries.forEach { mode ->
                    val selected = selectedMode == mode
                    GlassChipPill(
                        onClick = { onSelectMode(mode) },
                        selected = selected,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("bottom_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) AccentViolet else TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
