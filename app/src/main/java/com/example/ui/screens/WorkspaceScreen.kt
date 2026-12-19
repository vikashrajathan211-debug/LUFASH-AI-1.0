package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderSubtle
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.components.CinemaModeCard
import com.example.ui.permissions.rememberRenderNotificationGate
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
    onOpenProfile: () -> Unit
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

    val replaceRefPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val id = replacingRefId
        if (uri != null && id != null) {
            viewModel.replaceReferenceImage(id, uri.toString())
        }
        replacingRefId = null
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Unified Top Bar: Logo, App Name, Guest/Logged-In Status, Creations/Settings/Profile
        StudioTopBar(
            sessionMode = sessionMode,
            onOpenCreations = onOpenCreations,
            onOpenSettings = onOpenSettings,
            onOpenProfile = onOpenProfile
        )

        HorizontalDivider(color = StudioBorderSubtle)

        // Main Workspace:
        // Mode-specific image uploads (only when required by mode)
        // -> Duration -> Aspect Ratio -> Video Quality -> Select Model -> Prompt -> Generate Video
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Mode-specific Frame / Reference Uploads
            if (workspace.mode.supportsFirstFrame || workspace.mode.supportsLastFrame) {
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

            if (workspace.mode.supportsReferenceImages) {
                val refTitle = if (workspace.mode == GenerationMode.CHARACTER_REFERENCE) {
                    "Character References (${workspace.referenceImages.size}/${StudioViewModel.MAX_REFERENCE_IMAGES})"
                } else {
                    "Reference Images (${workspace.referenceImages.size}/${StudioViewModel.MAX_REFERENCE_IMAGES})"
                }
                ReferenceStripSection(
                    title = refTitle,
                    items = workspace.referenceImages,
                    maxItems = StudioViewModel.MAX_REFERENCE_IMAGES,
                    onAdd = {
                        multiRefPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onReplace = { id ->
                        replacingRefId = id
                        replaceRefPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemove = { id -> viewModel.removeReferenceImage(id) }
                )
            }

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

            // 4. Select Model Dropdown (Lufash 1.0 only, no subtitle)
            SelectModelDropdown(
                engines = workspace.availableEngines,
                selectedEngineId = workspace.selectedEngineId,
                selectedEngineName = workspace.selectedEngineDisplayName,
                onSelectEngine = viewModel::selectEngine
            )

            // 4b. Cinema Mode & Real Film Lens Selector
            CinemaModeCard(
                enabled = workspace.cinemaMode,
                selectedLens = workspace.cinemaLens,
                isCharacterMode = workspace.mode == GenerationMode.CHARACTER_REFERENCE,
                onToggle = viewModel::toggleCinemaMode,
                onSelectLens = viewModel::selectCinemaLens
            )

            // 5. Prompt Input Box
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Prompt",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "${workspace.prompt.length}/2000",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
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
                        focusedBorderColor = GoldPrimary,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = StudioCharcoal,
                        unfocusedContainerColor = StudioCharcoal,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = GoldBright
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_input_field")
                )
            }

            // Generation Status / Feedback Banner (only when active)
            GenerationStatusBanner(
                generationState = generationState,
                onCancel = viewModel::cancelActiveGeneration,
                onOpenPreview = onNavigateToPreview
            )

            // 6. Generate Video Button
            Button(
                onClick = {
                    if (viewModel.isGuest) {
                        viewModel.generateVideo(context, onNavigateToPreview)
                    } else {
                        requestNotificationAndGenerate()
                    }
                },
                enabled = generationState !is GenerationUiState.Generating,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("generate_video_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = StudioBlack,
                    disabledContainerColor = GoldPrimary.copy(alpha = 0.4f)
                )
            ) {
                Icon(
                    imageVector = if (viewModel.isGuest) Icons.Filled.Lock else Icons.Filled.MovieCreation,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (viewModel.isGuest) "Generate Video (Sign In Required)" else "Generate Video",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // Seedance-Inspired Bottom Generation Mode Selector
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
    onSelectEngine: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var triggerWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Select Model",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )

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
                color = StudioCharcoal,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (expanded) GoldPrimary else StudioBorder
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
                        tint = GoldBright,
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
                    .background(StudioPanelElevated)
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
                                color = if (isSelected) GoldBright else TextPrimary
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioCharcoal.copy(alpha = 0.88f))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Logo + App Name + Status
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_studio_emblem),
                contentDescription = "Lufash AI",
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Fit
            )
            Column {
                Text(
                    text = "Lufash AI",
                    style = MaterialTheme.typography.titleMedium,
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
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (sessionMode is SessionMode.Guest) GoldBright else StatusSuccess)
                    )
                    Text(
                        text = when (sessionMode) {
                            is SessionMode.Authenticated -> sessionMode.displayName
                                .substringBefore(" ")
                                .ifBlank { sessionMode.phoneNumber.ifBlank { "Signed In" } }
                            SessionMode.Guest -> "Guest"
                            else -> "Studio"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sessionMode is SessionMode.Guest) GoldBright else TextSecondary,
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
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = "My Creations",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("topbar_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onOpenProfile,
                modifier = Modifier.testTag("topbar_profile_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = "Profile",
                    tint = GoldBright,
                    modifier = Modifier.size(24.dp)
                )
            }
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
                style = MaterialTheme.typography.titleSmall,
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
                            tint = GoldBright,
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
                .clip(RoundedCornerShape(14.dp))
                .background(StudioCharcoal)
                .border(
                    width = 1.dp,
                    color = if (imageUri != null) GoldPrimary.copy(alpha = 0.65f) else StudioBorder,
                    shape = RoundedCornerShape(14.dp)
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
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = "Upload $label",
                        tint = GoldBright,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Upload $label",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ReferenceStripSection(
    title: String,
    items: List<ReferenceImageItem>,
    maxItems: Int,
    onAdd: () -> Unit,
    onReplace: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items.forEach { item ->
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioCharcoal)
                        .border(1.dp, GoldPrimary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.uriString)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Reference thumbnail",
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onReplace(item.id) },
                        contentScale = ContentScale.Crop
                    )
                    // Replace & Remove controls (48dp touch targets preserved)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(StudioBlack.copy(alpha = 0.72f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onReplace(item.id) },
                            modifier = Modifier.testTag("replace_reference_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Replace reference",
                                tint = GoldBright,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRemove(item.id) },
                            modifier = Modifier.testTag("remove_reference_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove reference",
                                tint = StatusError,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (items.size < maxItems) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioCharcoal)
                        .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        .clickable(onClick = onAdd)
                        .testTag("add_reference_images_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add reference",
                            tint = GoldBright,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Add Image",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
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
            style = MaterialTheme.typography.titleSmall,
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
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) GoldContainer else StudioPanel,
        border = BorderStroke(1.dp, if (selected) GoldPrimary else StudioBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) GoldBright else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GenerationStatusBanner(
    generationState: GenerationUiState,
    onCancel: () -> Unit,
    onOpenPreview: () -> Unit
) {
    when (generationState) {
        GenerationUiState.Idle -> Unit

        is GenerationUiState.Generating -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = StudioCharcoal,
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Generating Video",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${generationState.progress}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldBright
                        )
                    }
                    LinearProgressIndicator(
                        progress = { generationState.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = GoldPrimary,
                        trackColor = StudioPanelElevated
                    )
                    Text(
                        text = generationState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            }
        }

        is GenerationUiState.ConfigurationRequired -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generation_unavailable_banner"),
                shape = RoundedCornerShape(14.dp),
                color = StudioCharcoal,
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = generationState.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = GoldBright
                    )
                    Text(
                        text = generationState.guidance,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        is GenerationUiState.Error -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generation_error_banner"),
                shape = RoundedCornerShape(14.dp),
                color = StatusErrorContainer,
                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = StatusError,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = generationState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }
            }
        }

        is GenerationUiState.Success -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = StudioCharcoal,
                border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Video Ready",
                        style = MaterialTheme.typography.titleSmall,
                        color = StatusSuccess
                    )
                    Button(
                        onClick = onOpenPreview,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StatusSuccess,
                            contentColor = StudioBlack
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Open Player")
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomModeSelector(
    selectedMode: GenerationMode,
    onSelectMode: (GenerationMode) -> Unit
) {
    Surface(
        color = StudioCharcoal.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, StudioBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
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
                Surface(
                    onClick = { onSelectMode(mode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) GoldContainer else StudioPanel,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) GoldPrimary else StudioBorder
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("bottom_mode_${mode.name.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) GoldBright else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
