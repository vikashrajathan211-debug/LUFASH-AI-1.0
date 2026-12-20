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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.GenerationMode
import com.example.data.model.ReferenceImageItem
import com.example.data.model.SessionMode
import com.example.data.model.VideoAspectRatio
import com.example.ui.components.CinemaModeCard
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassChipPill
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.GlassLogoHalo
import com.example.ui.components.CinematicVideoLoadingScreen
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
    var replacingRefId by remember { mutableStateOf<String?>(null) }

    val requestNotificationAndGenerate = rememberRenderNotificationGate {
        viewModel.generateVideo(context, onNavigateToPreview)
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
                        // 1. Duration Selector: 5, 6, 8, 10 seconds
                        MinimalSettingRow(label = "Duration") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(5, 6, 8, 10).forEach { sec ->
                                    StudioOptionPill(
                                        label = "${sec}s",
                                        selected = workspace.durationSeconds == sec,
                                        onClick = { viewModel.updateDuration(sec) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("duration_${sec}s")
                                    )
                                }
                            }
                        }

                        // 2. Aspect Ratio Selector: 16:9, 9:16, 1:1
                        MinimalSettingRow(label = "Aspect Ratio") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VideoAspectRatio.entries.forEach { ratio ->
                                    StudioOptionPill(
                                        label = ratio.label,
                                        selected = workspace.aspectRatio == ratio,
                                        onClick = { viewModel.updateAspectRatio(ratio) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("aspect_${ratio.label}")
                                    )
                                }
                            }
                        }

                        // 3. Video Quality (Resolution): 720p, 1080p (when supported by selected model)
                        if (workspace.supportedResolutions.isNotEmpty()) {
                            MinimalSettingRow(label = "Video Quality") {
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

                        // 4. Select Model Dropdown
                        SelectModelDropdown(
                            engines = workspace.availableEngines,
                            selectedEngineId = workspace.selectedEngineId,
                            selectedEngineName = workspace.selectedEngineDisplayName,
                            onSelectEngine = viewModel::selectEngine,
                            isOnDevice = workspace.isSelectedEngineOnDevice
                        )
                    }
                }
            }

            // 4b. Cinema Mode & Real Film Lens Selector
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
                    onSelectLensGear = viewModel::selectLensGear,
                    onSelectCameraGear = viewModel::selectCameraGear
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

            // 6. Generate Video 3D Liquid Glass Button (available to both Guest & Registered Users)
            GlassGradientButton(
                onClick = requestNotificationAndGenerate,
                enabled = generationState !is GenerationUiState.Generating,
                shape = RoundedCornerShape(18.dp),
                height = 56.dp,
                showEdgeLight = generationState !is GenerationUiState.Generating,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_video_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.MovieCreation,
                    contentDescription = null,
                    tint = TextOnGradient,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (generationState is GenerationUiState.Generating) "Generating..." else "Generate Video",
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
private fun SelectModelDropdown(
    engines: List<EngineInfo>,
    selectedEngineId: String,
    selectedEngineName: String,
    onSelectEngine: (String) -> Unit,
    isOnDevice: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }
    var triggerWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Select Model",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            if (isOnDevice) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StatusSuccessContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = "On-Device · Offline",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = StatusSuccess,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .onGloballyPositioned { coords ->
                        triggerWidthPx = coords.size.width
                    }
                    .testTag("select_model_dropdown"),
                shape = RoundedCornerShape(14.dp),
                color = GlassPureWhite.copy(alpha = 0.78f),
                border = BorderStroke(
                    width = if (expanded) 1.4.dp else 1.dp,
                    brush = if (expanded) GlassBrushes.secondaryAccent else Brush.linearGradient(
                        listOf(GlassBorder, GlassBorderCool)
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = selectedEngineName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = "Select Model",
                        tint = AccentViolet,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .then(
                        if (triggerWidthPx > 0) {
                            Modifier.width(with(density) { triggerWidthPx.toDp() })
                        } else {
                            Modifier
                        }
                    )
                    .background(GlassPureWhite)
            ) {
                engines.forEach { engine ->
                    val isSelected = engine.id == selectedEngineId
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = engine.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) AccentViolet else TextPrimary
                            )
                        },
                        onClick = {
                            onSelectEngine(engine.id)
                            expanded = false
                        },
                        modifier = Modifier.testTag("model_option_${engine.id}")
                    )
                }
            }
        }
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
    modifier: Modifier = Modifier
) {
    GlassChipPill(
        onClick = onClick,
        selected = selected,
        shape = RoundedCornerShape(13.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) AccentViolet else TextSecondary,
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
