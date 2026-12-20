package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.ai.EngineGenerationResult
import com.example.data.ai.EngineInfo
import com.example.data.ai.HybridBrainOrchestrator
import com.example.data.ai.PromptDirectorRepository
import com.example.data.ai.VerifiedVideoModelSpec
import com.example.data.ai.VideoEngineRegistry
import com.example.data.ai.VideoModelRegistry
import com.example.data.auth.GuestSessionManager
import com.example.data.backend.JobQueueManager
import com.example.data.backend.ServerConfigStore
import com.example.data.backend.VideoGenerationApi
import com.example.data.local.LocalRenderService
import com.example.data.local.MobileDeviceCapabilityReport
import com.example.data.local.MobileDeviceCapabilityScanner
import com.example.data.network.ConnectivityMonitor
import com.example.data.network.LiveConnectivityState
import com.example.data.model.CinemaCameraGear
import com.example.data.model.CinemaGearCatalog
import com.example.data.model.CinemaLens
import com.example.data.model.CinemaLensGear
import com.example.data.model.GenerationMode
import com.example.data.model.JobStatus
import com.example.data.model.ModeDraftState
import com.example.data.model.ReferenceImageItem
import com.example.data.model.ReferenceRole
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoCreation
import com.example.data.model.VideoGenerationJob
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
import com.example.data.notifications.RenderNotificationHelper
import com.example.data.repository.CreationsRepository
import com.example.data.repository.GuestProjectStore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

data class StudioWorkspaceState(
    val mode: GenerationMode = GenerationMode.TEXT_TO_VIDEO,
    val title: String = "",
    val modeDrafts: Map<GenerationMode, ModeDraftState> = GenerationMode.entries.associateWith { ModeDraftState() },
    val negativePrompt: String = "",
    val cameraMovement: String = "",
    val characterMovement: String = "",
    val environmentalMotion: String = "",
    val lightingStyle: String = "",
    val durationSeconds: Int = 8,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.RATIO_16_9,
    val resolution: VideoResolution = VideoResolution.RES_1080P,
    val quality: VideoQuality = VideoQuality.CINEMATIC,
    val selectedEngineId: String = VideoModelRegistry.DEFAULT_MODEL_ID,
    val hasConfirmedVersion: Boolean = false,
    val availableEngines: List<EngineInfo> = emptyList(),
    val generateAudio: Boolean = true,
    val cinemaMode: Boolean = false,
    val cinemaLens: CinemaLens = CinemaLens.MM_35,
    val selectedLensGearId: String = CinemaGearCatalog.LENSES.first().id,
    val selectedLensFocalMm: Int = CinemaGearCatalog.LENSES.first().primaryFocalMm,
    val selectedCameraGearId: String = CinemaGearCatalog.CAMERAS.first().id,
    val apertureLook: String = "",
    val focusBehavior: String = "",
    val framingComposition: String = "",
    val cinemaModeAutoSuggested: Boolean = false
) {
    private val currentDraft: ModeDraftState
        get() = modeDrafts[mode] ?: ModeDraftState()

    val prompt: String
        get() = currentDraft.prompt

    val firstFrameUri: String?
        get() = currentDraft.firstFrameUri

    val lastFrameUri: String?
        get() = currentDraft.lastFrameUri

    val referenceImages: List<ReferenceImageItem>
        get() = currentDraft.referenceImages

    val selectedModelSpec: VerifiedVideoModelSpec?
        get() = VideoModelRegistry.findModel(selectedEngineId)

    val selectedEngineDisplayName: String
        get() = availableEngines.firstOrNull { it.id == selectedEngineId }?.displayName
            ?: selectedModelSpec?.displayName
            ?: "Select Model"

    val isSelectedEngineOnDevice: Boolean
        get() = selectedEngineId == VideoModelRegistry.ENGINE_MOBILE_ID

    val supportedDurations: List<Int>
        get() = selectedModelSpec?.supportedDurations ?: listOf(5, 6, 8, 10)

    val supportedAspectRatios: List<VideoAspectRatio>
        get() = selectedModelSpec?.supportedAspectRatios ?: listOf(VideoAspectRatio.RATIO_16_9, VideoAspectRatio.RATIO_9_16)

    val supportedResolutions: List<VideoResolution>
        get() = selectedModelSpec?.supportedResolutions
            ?: availableEngines.firstOrNull { it.id == selectedEngineId }?.supportedResolutions
            ?: listOf(VideoResolution.RES_720P, VideoResolution.RES_1080P)

    val selectedEngineMaxReferenceImages: Int
        get() = selectedModelSpec?.maxReferenceImages
            ?: availableEngines.firstOrNull { it.id == selectedEngineId }?.maxReferenceImages
            ?: StudioViewModel.MAX_REFERENCE_IMAGES
}

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Generating(
        val jobId: String,
        val progress: Int,
        val statusMessage: String,
        val operationName: String = "",
        val providerTaskId: String = "",
        val estimatedRemainingSeconds: Int? = null,
        val stage: String = "CONNECTING",
        val progressPercent: Int? = null,
        val thumbnailUri: String? = null,
        val startedAtMillis: Long = System.currentTimeMillis(),
        val connectionWarning: String? = null,
        val supportsCancel: Boolean = false
    ) : GenerationUiState

    data class Success(
        val creation: VideoCreation,
        val localFile: File?
    ) : GenerationUiState

    data class ConfigurationRequired(
        val engineName: String,
        val title: String,
        val guidance: String
    ) : GenerationUiState

    data class Error(
        val message: String,
        val jobId: String? = null,
        val operationName: String? = null
    ) : GenerationUiState
}

sealed interface PromptEnhanceState {
    data object Idle : PromptEnhanceState
    data object Loading : PromptEnhanceState
    data class Error(val message: String) : PromptEnhanceState
}

sealed interface CreationsUiState {
    data object GuestLocked : CreationsUiState
    data object Loading : CreationsUiState
    data class Success(val items: List<VideoCreation>) : CreationsUiState
    data class Error(val message: String) : CreationsUiState
}

data class GuestPromptState(
    val visible: Boolean = false,
    val featureName: String = ""
)

class StudioViewModel(
    private val currentUserId: String?,
    private val repository: CreationsRepository,
    private val promptDirector: PromptDirectorRepository = PromptDirectorRepository(),
    private val engineRegistry: VideoEngineRegistry = VideoEngineRegistry(),
    private val orchestrator: HybridBrainOrchestrator = HybridBrainOrchestrator(engineRegistry),
    private val jobQueueManager: JobQueueManager = JobQueueManager(repository),
    private val guestId: String? = null,
    private val guestProjectStore: GuestProjectStore? = null,
    private val videoApi: VideoGenerationApi = VideoGenerationApi(),
    private val connectivityMonitor: ConnectivityMonitor? = null,
    private val appContext: Context? = null
) : ViewModel() {

    val isGuest: Boolean
        get() = currentUserId.isNullOrBlank()

    val effectiveGuestId: String
        get() = guestId.orEmpty()

    val connectivityState: StateFlow<LiveConnectivityState> = connectivityMonitor?.state
        ?: MutableStateFlow(
            LiveConnectivityState(
                backendConfigured = videoApi.isBackendConfigured,
                statusMessage = if (videoApi.isBackendConfigured) "Verifying connection..." else "VIDEO_BACKEND_URL not set"
            )
        ).asStateFlow()

    private val _workspace = MutableStateFlow(
        StudioWorkspaceState(availableEngines = engineRegistry.listEngines())
    )
    val workspace: StateFlow<StudioWorkspaceState> = _workspace.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _mobileCapability = MutableStateFlow<MobileDeviceCapabilityReport?>(null)
    val mobileCapability: StateFlow<MobileDeviceCapabilityReport?> = _mobileCapability.asStateFlow()

    init {
        if (appContext != null) {
            ServerConfigStore.loadFromPrefs(appContext)
        }
        connectivityMonitor?.start()
        if (appContext != null && videoApi.isBackendConfigured) {
            attemptRecoverActiveJob(appContext)
        }
    }

    override fun onCleared() {
        connectivityMonitor?.stop()
        super.onCleared()
    }

    fun refreshConnectivity() {
        connectivityMonitor?.refreshBackendStatus()
    }

    fun refreshMobileCapability(context: Context) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            _mobileCapability.value = MobileDeviceCapabilityScanner.scan(context.applicationContext)
        }
    }

    fun saveServerUrl(context: Context, rawUrl: String): Result<String> {
        val result = ServerConfigStore.saveCustomServerUrl(context, rawUrl)
        if (result.isSuccess) {
            _workspace.update { it.copy(availableEngines = engineRegistry.listEngines()) }
            connectivityMonitor?.refreshBackendStatus()
        }
        return result
    }

    fun confirmSelectedVersion(engineId: String, report: MobileDeviceCapabilityReport?) {
        if (report != null) {
            _mobileCapability.value = report
        }
        selectEngine(engineId)
        _workspace.update { it.copy(hasConfirmedVersion = true) }
        if (engineId == VideoModelRegistry.ENGINE_SERVER_ID) {
            connectivityMonitor?.refreshBackendStatus()
        }
    }

    private val _showGenerationOverlay = MutableStateFlow(false)
    val showGenerationOverlay: StateFlow<Boolean> = _showGenerationOverlay.asStateFlow()

    private val _promptEnhanceState = MutableStateFlow<PromptEnhanceState>(PromptEnhanceState.Idle)
    val promptEnhanceState: StateFlow<PromptEnhanceState> = _promptEnhanceState.asStateFlow()

    private val _guestPrompt = MutableStateFlow(GuestPromptState())
    val guestPrompt: StateFlow<GuestPromptState> = _guestPrompt.asStateFlow()

    private val _activePreviewCreation = MutableStateFlow<VideoCreation?>(null)
    val activePreviewCreation: StateFlow<VideoCreation?> = _activePreviewCreation.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var lastSubmittedTitle: String = ""

    val creationsState: StateFlow<CreationsUiState> = when {
        !currentUserId.isNullOrBlank() -> {
            repository.observeCreations(currentUserId)
                .map<List<VideoCreation>, CreationsUiState> { CreationsUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing creations", root)
                    emit(CreationsUiState.Error(root.message ?: "Failed to load creations"))
                }
        }
        guestProjectStore != null -> {
            guestProjectStore.creations
                .map<List<VideoCreation>, CreationsUiState> { CreationsUiState.Success(it) }
        }
        else -> flowOf(CreationsUiState.GuestLocked)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = when {
            !currentUserId.isNullOrBlank() -> CreationsUiState.Loading
            guestProjectStore != null -> CreationsUiState.Success(guestProjectStore.snapshotCreations())
            else -> CreationsUiState.GuestLocked
        }
    )

    val jobsState: StateFlow<List<VideoGenerationJob>> = when {
        !currentUserId.isNullOrBlank() -> {
            repository.observeJobs(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing jobs", firestoreError ?: error)
                    emit(emptyList())
                }
        }
        guestProjectStore != null -> guestProjectStore.jobs
        else -> flowOf(emptyList())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = guestProjectStore?.snapshotJobs().orEmpty()
    )

    private inline fun updateCurrentModeDraft(
        crossinline transform: (ModeDraftState) -> ModeDraftState
    ) {
        _workspace.update { current ->
            val existing = current.modeDrafts[current.mode] ?: ModeDraftState()
            val updated = transform(existing)
            current.copy(modeDrafts = current.modeDrafts + (current.mode to updated))
        }
    }

    fun selectMode(mode: GenerationMode) {
        _workspace.update { current ->
            val shouldSuggestCinema = mode == GenerationMode.CHARACTER_REFERENCE &&
                !current.cinemaMode &&
                !current.cinemaModeAutoSuggested
            current.copy(
                mode = mode,
                cinemaMode = if (shouldSuggestCinema) true else current.cinemaMode,
                cinemaModeAutoSuggested = current.cinemaModeAutoSuggested || shouldSuggestCinema
            )
        }
        if (_generationState.value is GenerationUiState.Error ||
            _generationState.value is GenerationUiState.ConfigurationRequired
        ) {
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun toggleCinemaMode(enabled: Boolean) {
        _workspace.update { it.copy(cinemaMode = enabled) }
    }

    fun selectCinemaLens(lens: CinemaLens) {
        val mmInt = lens.mm.toIntOrNull() ?: 35
        _workspace.update { current ->
            val currentGear = CinemaGearCatalog.findLens(current.selectedLensGearId)
            val updatedFocal = if (currentGear != null && mmInt in currentGear.availableFocalLengthsMm) {
                mmInt
            } else {
                current.selectedLensFocalMm
            }
            current.copy(
                cinemaLens = lens,
                selectedLensFocalMm = updatedFocal
            )
        }
    }

    fun selectLensGear(gear: CinemaLensGear, focalMm: Int = gear.primaryFocalMm) {
        val safeFocal = if (focalMm in gear.availableFocalLengthsMm) focalMm else gear.primaryFocalMm
        val mappedLens = gear.toClosestCinemaLens(safeFocal)
        _workspace.update {
            it.copy(
                selectedLensGearId = gear.id,
                selectedLensFocalMm = safeFocal,
                cinemaLens = mappedLens
            )
        }
    }

    fun selectCameraGear(camera: CinemaCameraGear) {
        _workspace.update { it.copy(selectedCameraGearId = camera.id) }
    }

    fun updateTitle(value: String) {
        _workspace.update { it.copy(title = value.take(120)) }
    }

    fun updatePrompt(value: String) {
        updateCurrentModeDraft { it.copy(prompt = value.take(2000)) }
        if (_generationState.value is GenerationUiState.Error) {
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun updateNegativePrompt(value: String) {
        _workspace.update { it.copy(negativePrompt = value.take(600)) }
    }

    fun updateCameraMovement(value: String) {
        _workspace.update { it.copy(cameraMovement = value.take(120)) }
    }

    fun updateCharacterMovement(value: String) {
        _workspace.update { it.copy(characterMovement = value.take(200)) }
    }

    fun updateEnvironmentalMotion(value: String) {
        _workspace.update { it.copy(environmentalMotion = value.take(200)) }
    }

    fun updateApertureLook(value: String) {
        _workspace.update { it.copy(apertureLook = value.take(120)) }
    }

    fun updateFocusBehavior(value: String) {
        _workspace.update { it.copy(focusBehavior = value.take(120)) }
    }

    fun updateFramingComposition(value: String) {
        _workspace.update { it.copy(framingComposition = value.take(120)) }
    }

    fun toggleGenerateAudio(enabled: Boolean) {
        _workspace.update { it.copy(generateAudio = enabled) }
    }

    fun updateLightingStyle(value: String) {
        _workspace.update { it.copy(lightingStyle = value.take(120)) }
    }

    fun updateDuration(seconds: Int) {
        val supported = _workspace.value.supportedDurations
        if (seconds in supported) {
            _workspace.update { it.copy(durationSeconds = seconds) }
        } else {
            _actionMessage.value = "${_workspace.value.selectedEngineDisplayName} strictly supports ${supported.joinToString(", ") { "${it}s" }} clips."
        }
    }

    fun updateAspectRatio(ratio: VideoAspectRatio) {
        val supported = _workspace.value.supportedAspectRatios
        if (ratio in supported) {
            _workspace.update { it.copy(aspectRatio = ratio) }
        } else {
            _actionMessage.value = "${_workspace.value.selectedEngineDisplayName} supports ${supported.joinToString(", ") { it.label }} only."
        }
    }

    fun updateResolution(resolution: VideoResolution) {
        val supported = _workspace.value.supportedResolutions
        if (resolution in supported) {
            _workspace.update { it.copy(resolution = resolution) }
        }
    }

    fun updateQuality(quality: VideoQuality) {
        _workspace.update { it.copy(quality = quality) }
    }

    fun selectEngine(engineId: String) {
        _workspace.update { current ->
            val spec = VideoModelRegistry.findModel(engineId)
            val nextMode = if (spec != null && current.mode !in spec.supportedModes) {
                spec.supportedModes.first()
            } else {
                current.mode
            }
            val nextResolution = if (spec != null && current.resolution !in spec.supportedResolutions) {
                spec.supportedResolutions.first()
            } else {
                current.resolution
            }
            val nextDuration = if (spec != null && current.durationSeconds !in spec.supportedDurations) {
                spec.defaultDuration
            } else {
                current.durationSeconds
            }
            val nextAspect = if (spec != null && current.aspectRatio !in spec.supportedAspectRatios) {
                spec.supportedAspectRatios.first()
            } else {
                current.aspectRatio
            }
            current.copy(
                mode = nextMode,
                selectedEngineId = engineId,
                resolution = nextResolution,
                durationSeconds = nextDuration,
                aspectRatio = nextAspect,
                generateAudio = false
            )
        }
        if (engineId == VideoModelRegistry.ENGINE_MOBILE_ID && appContext != null) {
            refreshMobileCapability(appContext)
        }
    }

    fun setFirstFrame(uriString: String?) {
        updateCurrentModeDraft { it.copy(firstFrameUri = uriString) }
        if (_generationState.value is GenerationUiState.Error) {
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun setLastFrame(uriString: String?) {
        updateCurrentModeDraft { it.copy(lastFrameUri = uriString) }
        if (_generationState.value is GenerationUiState.Error) {
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun addReferenceImages(uriStrings: List<String>) {
        if (uriStrings.isEmpty()) return
        val currentMode = _workspace.value.mode
        val existingCount = _workspace.value.referenceImages.size
        val remaining = (MAX_REFERENCE_IMAGES - existingCount).coerceAtLeast(0)
        if (remaining == 0) {
            _actionMessage.value = "Maximum $MAX_REFERENCE_IMAGES images allowed."
            return
        }
        val toAdd = uriStrings.take(remaining)
        if (uriStrings.size > remaining) {
            _actionMessage.value = "Maximum $MAX_REFERENCE_IMAGES images allowed. Added ${toAdd.size} image(s)."
        }
        val role = if (currentMode == GenerationMode.CHARACTER_REFERENCE) {
            ReferenceRole.CHARACTER
        } else {
            ReferenceRole.ASSET
        }
        updateCurrentModeDraft { draft ->
            val newItems = toAdd.map { uri ->
                ReferenceImageItem(
                    id = UUID.randomUUID().toString(),
                    uriString = uri,
                    role = role
                )
            }
            draft.copy(referenceImages = (draft.referenceImages + newItems).take(MAX_REFERENCE_IMAGES))
        }
        if (_generationState.value is GenerationUiState.Error) {
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun replaceReferenceImage(id: String, newUriString: String) {
        updateCurrentModeDraft { draft ->
            draft.copy(
                referenceImages = draft.referenceImages.map {
                    if (it.id == id) {
                        it.copy(
                            uriString = newUriString,
                            uploadStatus = com.example.data.model.ReferenceUploadStatus.IDLE,
                            uploadError = null
                        )
                    } else it
                }
            )
        }
    }

    fun updateReferenceUploadStatus(
        id: String,
        status: com.example.data.model.ReferenceUploadStatus,
        error: String? = null
    ) {
        updateCurrentModeDraft { draft ->
            draft.copy(
                referenceImages = draft.referenceImages.map {
                    if (it.id == id) it.copy(uploadStatus = status, uploadError = error) else it
                }
            )
        }
    }

    fun updateReferenceRole(id: String, role: ReferenceRole) {
        updateCurrentModeDraft { draft ->
            draft.copy(
                referenceImages = draft.referenceImages.map {
                    if (it.id == id) it.copy(role = role) else it
                }
            )
        }
    }

    fun removeReferenceImage(id: String) {
        updateCurrentModeDraft { draft ->
            draft.copy(referenceImages = draft.referenceImages.filterNot { it.id == id })
        }
    }

    fun requestGuestPrompt(featureName: String) {
        _guestPrompt.value = GuestPromptState(visible = true, featureName = featureName)
    }

    fun dismissGuestPrompt() {
        _guestPrompt.value = GuestPromptState(visible = false, featureName = "")
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun resetGenerationState() {
        _generationState.value = GenerationUiState.Idle
    }

    fun openCreationInPreview(creation: VideoCreation) {
        _activePreviewCreation.value = creation
    }

    fun enhancePromptWithAi() {
        if (isGuest) {
            requestGuestPrompt("AI Director Prompt Enhancer")
            return
        }
        val state = _workspace.value
        viewModelScope.launch {
            _promptEnhanceState.value = PromptEnhanceState.Loading
            val result = promptDirector.enhancePrompt(
                rawPrompt = state.prompt,
                mode = state.mode,
                cameraMovement = state.cameraMovement,
                characterMovement = state.characterMovement,
                lightingStyle = state.lightingStyle,
                existingNegative = state.negativePrompt
            )
            result.onSuccess { enhanced ->
                updateCurrentModeDraft { it.copy(prompt = enhanced.enhancedPrompt) }
                _workspace.update {
                    it.copy(
                        title = enhanced.title,
                        negativePrompt = enhanced.negativePrompt
                    )
                }
                _promptEnhanceState.value = PromptEnhanceState.Idle
                _actionMessage.value = "Prompt refined by AI Director"
            }.onFailure { err ->
                _promptEnhanceState.value = PromptEnhanceState.Error(
                    err.localizedMessage ?: "Failed to polish prompt."
                )
            }
        }
    }

    fun clearPromptEnhanceError() {
        if (_promptEnhanceState.value is PromptEnhanceState.Error) {
            _promptEnhanceState.value = PromptEnhanceState.Idle
        }
    }

    fun validateWorkspace(): String? {
        val w = _workspace.value
        when (w.mode) {
            GenerationMode.TEXT_TO_VIDEO -> {
                if (w.prompt.isBlank()) {
                    return "Enter a prompt describing the video you want to generate."
                }
            }

            GenerationMode.IMAGE_TO_VIDEO -> {
                if (w.firstFrameUri.isNullOrBlank()) {
                    return "Upload a starting image for Image to Video."
                }
                if (w.prompt.isBlank()) {
                    return "Enter a prompt describing how the image should animate."
                }
            }

            GenerationMode.REFERENCE_TO_VIDEO -> {
                if (w.referenceImages.isEmpty()) {
                    return "Upload at least one reference image for Omni Reference."
                }
                if (w.referenceImages.size > w.selectedEngineMaxReferenceImages) {
                    return "${w.selectedEngineDisplayName} supports up to ${w.selectedEngineMaxReferenceImages} reference image(s)."
                }
                if (w.prompt.isBlank()) {
                    return "Enter a prompt describing how to use your reference images."
                }
            }

            GenerationMode.FIRST_LAST_FRAME -> {
                if (w.firstFrameUri.isNullOrBlank() && w.lastFrameUri.isNullOrBlank()) {
                    return "Upload both a First Frame and a Last Frame image."
                }
                if (w.firstFrameUri.isNullOrBlank()) {
                    return "Upload a First Frame image before generating."
                }
                if (w.lastFrameUri.isNullOrBlank()) {
                    return "Upload a Last Frame image before generating."
                }
                if (w.prompt.isBlank()) {
                    return "Enter a prompt describing the transition between First Frame and Last Frame."
                }
            }

            GenerationMode.CHARACTER_REFERENCE -> {
                if (w.referenceImages.isEmpty()) {
                    return "Upload at least one character reference image."
                }
                if (w.referenceImages.size > w.selectedEngineMaxReferenceImages) {
                    return "${w.selectedEngineDisplayName} supports up to ${w.selectedEngineMaxReferenceImages} character reference image(s)."
                }
                if (w.prompt.isBlank()) {
                    return "Enter a prompt describing the character scene."
                }
            }
        }
        return null
    }

    fun generateVideo(
        context: Context,
        onNavigateToPreview: () -> Unit,
        experimentalOverride: Boolean = false
    ) {
        val validationError = validateWorkspace()
        if (validationError != null) {
            _generationState.value = GenerationUiState.Error(validationError)
            return
        }

        val w = _workspace.value
        val modelSpec = w.selectedModelSpec
        if (modelSpec != null) {
            val specError = modelSpec.validateRequest(
                mode = w.mode,
                durationSeconds = w.durationSeconds,
                aspectRatio = w.aspectRatio,
                resolution = w.resolution,
                referenceCount = w.referenceImages.size
            )
            if (specError != null) {
                _generationState.value = GenerationUiState.Error(specError)
                return
            }
        }

        val isMobileEngine = w.selectedEngineId == VideoModelRegistry.ENGINE_MOBILE_ID
        if (!isMobileEngine) {
            val connBlocker = connectivityState.value.readinessBlockerForModel(
                modelId = w.selectedEngineId,
                modelDisplayName = w.selectedEngineDisplayName
            )
            if (connBlocker != null) {
                _generationState.value = GenerationUiState.ConfigurationRequired(
                    engineName = w.selectedEngineDisplayName,
                    title = "SERVER OFFLINE",
                    guidance = connBlocker
                )
                return
            }
        }

        val ownerId = currentUserId?.takeIf { it.isNotBlank() } ?: effectiveGuestId
        if (ownerId.isBlank()) {
            _generationState.value = GenerationUiState.Error("Unable to determine user or guest identity.")
            return
        }

        val engine = engineRegistry.findEngineOrNull(w.selectedEngineId) ?: run {
            _generationState.value = GenerationUiState.Error(
                "Requested model \"${w.selectedEngineId}\" is unavailable. Refusing to silently substitute another model."
            )
            return
        }

        val request = VideoGenerationRequest(
            mode = w.mode,
            prompt = w.prompt.trim(),
            originalPrompt = w.prompt.trim(),
            enhancedPrompt = null,
            negativePrompt = w.negativePrompt.trim(),
            cameraMovement = w.cameraMovement.trim(),
            characterMovement = w.characterMovement.trim(),
            environmentalMotion = w.environmentalMotion.trim(),
            lightingStyle = w.lightingStyle.trim(),
            durationSeconds = w.durationSeconds,
            aspectRatio = w.aspectRatio,
            resolution = w.resolution,
            quality = w.quality,
            firstFrameUri = w.firstFrameUri,
            lastFrameUri = w.lastFrameUri,
            referenceImages = w.referenceImages,
            engineId = w.selectedEngineId,
            cinemaMode = w.cinemaMode,
            lensMm = if (w.cinemaMode) w.cinemaLens.mm else null,
            cameraProfileId = if (w.cinemaMode) w.selectedCameraGearId else null,
            lensProfileId = if (w.cinemaMode) w.selectedLensGearId else null,
            apertureLook = if (w.cinemaMode) w.apertureLook else "",
            focusBehavior = if (w.cinemaMode) w.focusBehavior else "",
            framingComposition = if (w.cinemaMode) w.framingComposition else "",
            generateAudio = w.generateAudio && (modelSpec?.supportsNativeAudio != false),
            characterLock = w.mode == GenerationMode.CHARACTER_REFERENCE,
            ownerId = ownerId,
            experimentalOverride = experimentalOverride && isMobileEngine
        )

        if (!isMobileEngine && !engine.info.isConfigured) {
            _generationState.value = GenerationUiState.ConfigurationRequired(
                engineName = engine.info.displayName,
                title = "SERVER OFFLINE",
                guidance = "Configure your self-hosted Lufash AI server URL in Settings. No fake video is generated when the server is offline."
            )
            return
        }

        val derivedTitle = w.title.ifBlank {
            request.prompt.split(Regex("\\s+")).take(5).joinToString(" ").take(60)
        }
        val previewThumbUri = request.firstFrameUri
            ?: request.referenceImages.firstOrNull()?.uriString
        lastSubmittedTitle = derivedTitle

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            val jobRecord = VideoGenerationJob(
                userId = ownerId,
                mode = request.mode.name,
                prompt = request.prompt,
                durationSeconds = request.durationSeconds.toLong(),
                aspectRatio = request.aspectRatio.label,
                resolution = request.resolution.label,
                quality = request.quality.name,
                engineName = engine.info.displayName,
                status = JobStatus.WAITING.name,
                progress = 0L
            )

            val jobId: String = if (isGuest) {
                val localStore = guestProjectStore ?: run {
                    _generationState.value = GenerationUiState.Error("Guest project storage is unavailable.")
                    return@launch
                }
                localStore.upsertJob(jobRecord).id
            } else {
                val jobIdResult = jobQueueManager.createInitialJob(jobRecord)
                val created = jobIdResult.getOrNull().orEmpty()
                if (jobIdResult.isFailure || created.isBlank()) {
                    _generationState.value = GenerationUiState.Error(
                        jobIdResult.exceptionOrNull()?.localizedMessage
                            ?: "Could not initialize generation job in Firestore."
                    )
                    return@launch
                }
                created
            }

            val startedAtMillis = System.currentTimeMillis()
            _showGenerationOverlay.value = true
            _generationState.value = GenerationUiState.Generating(
                jobId = jobId,
                progress = 0,
                statusMessage = "Connecting to ${engine.info.displayName}...",
                estimatedRemainingSeconds = null,
                stage = "CONNECTING",
                progressPercent = null,
                thumbnailUri = previewThumbUri,
                startedAtMillis = startedAtMillis,
                supportsCancel = engine.info.supportsCancel
            )
            RenderNotificationHelper.notifyRenderProgress(
                context = context.applicationContext,
                jobId = jobId,
                title = derivedTitle,
                stageLabel = "Connecting",
                progressPercent = null
            )

            val result = orchestrator.executePipeline(
                context = context.applicationContext,
                request = request,
                onStageChanged = { stage, _, msg ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(
                            statusMessage = "${stage.label}: $msg"
                        )
                    }
                },
                onOperationStarted = { opName ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(operationName = opName)
                    }
                    persistActiveBackendJob(
                        context = context.applicationContext,
                        backendJobId = opName,
                        localJobId = jobId,
                        title = derivedTitle,
                        engineName = engine.info.displayName,
                        startedAtMillis = startedAtMillis,
                        requestedDurationSeconds = request.durationSeconds
                    )
                    syncJobRecord(
                        localStore = guestProjectStore,
                        ownerId = ownerId,
                        jobId = jobId,
                        baseRecord = jobRecord,
                        status = JobStatus.PROCESSING,
                        progress = 0,
                        operationName = opName
                    )
                },
                onProviderTaskStarted = { providerTaskId ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(providerTaskId = providerTaskId)
                    }
                },
                onConnectionChanged = { connected, warning ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(
                            connectionWarning = if (connected) null else warning
                        )
                    }
                },
                onEstimatedSecondsChanged = { etaSec ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(estimatedRemainingSeconds = etaSec)
                    }
                },
                onReferenceStatusChanged = { refId, status, err ->
                    updateReferenceUploadStatus(refId, status, err)
                },
                onTelemetryChanged = { stageName, progressPct, etaSec ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    val validPct = progressPct?.coerceIn(0, 100)
                    if (current != null) {
                        _generationState.value = current.copy(
                            stage = stageName,
                            progressPercent = validPct,
                            progress = validPct ?: current.progress,
                            estimatedRemainingSeconds = etaSec
                        )
                    }
                    val stageLabel = formatStageLabel(stageName)
                    val activeNotifyId = current?.operationName?.ifBlank { jobId } ?: jobId
                    RenderNotificationHelper.notifyRenderProgress(
                        context = context.applicationContext,
                        jobId = activeNotifyId,
                        title = derivedTitle,
                        stageLabel = stageLabel,
                        progressPercent = validPct
                    )
                }
            )

            clearPersistedActiveBackendJob(context.applicationContext)
            handleGenerationResult(
                context = context.applicationContext,
                result = result,
                ownerId = ownerId,
                jobId = jobId,
                jobRecord = jobRecord,
                request = request,
                engineDisplayName = engine.info.displayName,
                derivedTitle = derivedTitle,
                onNavigateToPreview = onNavigateToPreview
            )
        }
    }

    fun continueInBackground() {
        _showGenerationOverlay.value = false
    }

    fun reopenGenerationTimeline() {
        if (_generationState.value is GenerationUiState.Generating) {
            _showGenerationOverlay.value = true
        }
    }

    fun retryLastGeneration(context: Context, onNavigateToPreview: () -> Unit) {
        val currentErr = _generationState.value as? GenerationUiState.Error
        val opId = currentErr?.operationName?.takeIf { it.isNotBlank() }
        if (opId != null && !opId.startsWith("local_") && videoApi.isBackendConfigured) {
            retryBackendJobById(
                context = context,
                backendJobId = opId,
                localJobRecord = null,
                onNavigateToPreview = onNavigateToPreview
            )
        } else {
            generateVideo(context, onNavigateToPreview)
        }
    }

    fun retryJob(context: Context, job: VideoGenerationJob, onNavigateToPreview: () -> Unit) {
        val opId = job.operationName.takeIf { it.isNotBlank() }
        if (opId != null && !opId.startsWith("local_") && videoApi.isBackendConfigured) {
            retryBackendJobById(
                context = context,
                backendJobId = opId,
                localJobRecord = job,
                onNavigateToPreview = onNavigateToPreview
            )
        } else {
            updatePrompt(job.prompt)
            selectMode(GenerationMode.safeValueOf(job.mode))
            generateVideo(context, onNavigateToPreview)
        }
    }

    private fun retryBackendJobById(
        context: Context,
        backendJobId: String,
        localJobRecord: VideoGenerationJob?,
        onNavigateToPreview: () -> Unit
    ) {
        val ownerId = currentUserId?.takeIf { it.isNotBlank() } ?: effectiveGuestId
        if (ownerId.isBlank()) {
            _generationState.value = GenerationUiState.Error("Unable to determine session identity for retry.")
            return
        }
        val baseUrl = videoApi.backendBaseUrl
        val jobId = localJobRecord?.id?.ifBlank { backendJobId } ?: backendJobId
        val title = (localJobRecord?.prompt ?: lastSubmittedTitle)
            .split(Regex("\\s+")).take(5).joinToString(" ").take(60)
            .ifBlank { "Retried Video" }

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _showGenerationOverlay.value = true
            _generationState.value = GenerationUiState.Generating(
                jobId = jobId,
                progress = 0,
                statusMessage = "Re-queuing job on Lufash 1.0...",
                operationName = backendJobId,
                stage = "PROCESSING",
                progressPercent = null
            )
            try {
                val idToken = resolveAuthBearerToken(context.applicationContext, baseUrl)
                val initial = videoApi.retryJob(baseUrl, idToken, backendJobId)
                val activeBackendJobId = initial.jobId.ifBlank { backendJobId }
                var latest = initial
                for (attempt in 1..48) {
                    currentCoroutineContext().ensureActive()
                    val stageName = latest.stage ?: when (latest.status) {
                        JobStatus.COMPLETED -> "COMPLETED"
                        JobStatus.FAILED -> "FAILED"
                        JobStatus.PROCESSING -> "RENDERING"
                        else -> "PROCESSING"
                    }
                    _generationState.value = GenerationUiState.Generating(
                        jobId = jobId,
                        progress = latest.progressPercent ?: 0,
                        statusMessage = "Lufash 1.0 status: ${latest.status.displayLabel}",
                        operationName = activeBackendJobId,
                        estimatedRemainingSeconds = latest.estimatedRemainingSeconds,
                        stage = stageName,
                        progressPercent = latest.progressPercent
                    )
                    RenderNotificationHelper.notifyRenderProgress(
                        context = context.applicationContext,
                        jobId = activeBackendJobId,
                        title = title,
                        stageLabel = formatStageLabel(stageName),
                        progressPercent = latest.progressPercent
                    )
                    if (latest.status == JobStatus.COMPLETED || latest.status == JobStatus.FAILED) {
                        break
                    }
                    delay(5_000L)
                    latest = videoApi.getJobStatus(baseUrl, idToken, activeBackendJobId)
                }

                if (latest.status == JobStatus.FAILED) {
                    val msg = latest.errorMessage ?: "Retry failed on the video server."
                    handleGenerationResult(
                        context = context.applicationContext,
                        result = EngineGenerationResult.Failure(msg, activeBackendJobId),
                        ownerId = ownerId,
                        jobId = jobId,
                        jobRecord = localJobRecord ?: VideoGenerationJob(
                            id = jobId,
                            userId = ownerId,
                            prompt = title,
                            engineName = "Lufash 1.0",
                            operationName = activeBackendJobId
                        ),
                        request = null,
                        engineDisplayName = "Lufash 1.0",
                        derivedTitle = title,
                        onNavigateToPreview = onNavigateToPreview
                    )
                    return@launch
                }

                val videoPath = latest.videoPath
                if (latest.status != JobStatus.COMPLETED || videoPath.isNullOrBlank()) {
                    _showGenerationOverlay.value = false
                    _generationState.value = GenerationUiState.Error(
                        message = "Retried job finished without a video output.",
                        jobId = jobId,
                        operationName = activeBackendJobId
                    )
                    return@launch
                }

                val file = videoApi.downloadCompletedVideo(context.applicationContext, baseUrl, idToken, videoPath)
                handleGenerationResult(
                    context = context.applicationContext,
                    result = EngineGenerationResult.Success(file, "$baseUrl$videoPath", activeBackendJobId),
                    ownerId = ownerId,
                    jobId = jobId,
                    jobRecord = localJobRecord ?: VideoGenerationJob(
                        id = jobId,
                        userId = ownerId,
                        prompt = title,
                        engineName = "Lufash 1.0",
                        operationName = activeBackendJobId
                    ),
                    request = null,
                    engineDisplayName = "Lufash 1.0",
                    derivedTitle = title,
                    onNavigateToPreview = onNavigateToPreview
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to retry video generation."
                _showGenerationOverlay.value = false
                _generationState.value = GenerationUiState.Error(msg, jobId = jobId, operationName = backendJobId)
                RenderNotificationHelper.notifyRenderFailed(context.applicationContext, msg, backendJobId)
            }
        }
    }

    private suspend fun resolveAuthBearerToken(context: Context, baseUrl: String): String {
        val firebaseToken = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        if (!firebaseToken.isNullOrBlank()) return firebaseToken
        return GuestSessionManager.ensureGuestSessionToken(context, baseUrl).token
    }

    private suspend fun handleGenerationResult(
        context: Context,
        result: EngineGenerationResult,
        ownerId: String,
        jobId: String,
        jobRecord: VideoGenerationJob,
        request: VideoGenerationRequest?,
        engineDisplayName: String,
        derivedTitle: String,
        onNavigateToPreview: () -> Unit
    ) {
        LocalRenderService.stop(context)
        when (result) {
            is EngineGenerationResult.Success -> {
                val notifyId = result.operationName.ifBlank { jobId }
                syncJobRecord(
                    localStore = guestProjectStore,
                    ownerId = ownerId,
                    jobId = jobId,
                    baseRecord = jobRecord,
                    status = JobStatus.COMPLETED,
                    progress = 100,
                    operationName = result.operationName,
                    videoUrl = result.remoteVideoUrl
                )
                val videosRoot = runCatching { File(context.filesDir, "videos").canonicalFile }.getOrNull()
                val canonicalOutput = runCatching { result.localVideoFile.canonicalFile }.getOrNull()
                val storedLocalName = if (videosRoot != null &&
                    canonicalOutput != null &&
                    canonicalOutput.path.startsWith(videosRoot.path + File.separator)
                ) {
                    canonicalOutput.relativeTo(videosRoot).path
                } else {
                    result.localVideoFile.name
                }
                val quality = result.mediaQualityReport
                val creation = VideoCreation(
                    id = if (isGuest) "gcr_${notifyId.take(20)}" else "",
                    userId = ownerId,
                    title = derivedTitle,
                    prompt = request?.prompt ?: jobRecord.prompt,
                    negativePrompt = request?.negativePrompt.orEmpty(),
                    mode = request?.mode?.name ?: jobRecord.mode,
                    durationSeconds = (request?.durationSeconds ?: jobRecord.durationSeconds.toInt()).toLong(),
                    aspectRatio = request?.aspectRatio?.label ?: jobRecord.aspectRatio,
                    resolution = request?.resolution?.label ?: jobRecord.resolution,
                    quality = request?.quality?.name ?: jobRecord.quality,
                    engineName = engineDisplayName,
                    videoUrl = result.remoteVideoUrl,
                    localFileName = storedLocalName,
                    thumbnailUrl = request?.firstFrameUri.orEmpty(),
                    cameraMovement = request?.cameraMovement.orEmpty(),
                    lightingStyle = request?.lightingStyle.orEmpty(),
                    providerTaskId = result.providerTaskId,
                    verifiedDurationSeconds = quality?.actualDurationSeconds,
                    verifiedDurationMatches = quality?.durationMatches,
                    verifiedWidth = quality?.width,
                    verifiedHeight = quality?.height,
                    verifiedFps = quality?.fps,
                    verifiedHasAudio = quality?.hasAudio,
                    temporalMotionScore = quality?.temporalMotionScore,
                    likelyStaticOrZoomOnly = quality?.likelyStaticOrZoomOnly,
                    qualityWarnings = quality?.warnings.orEmpty()
                )
                val savedCreation = if (isGuest) {
                    guestProjectStore?.saveCreation(creation) ?: creation
                } else {
                    val saveRes = repository.saveCreation(creation)
                    saveRes.getOrNull()?.let { creation.copy(id = it) } ?: creation
                }
                val wasWatching = _showGenerationOverlay.value
                _showGenerationOverlay.value = false
                _activePreviewCreation.value = savedCreation
                _generationState.value = GenerationUiState.Success(savedCreation, result.localVideoFile)
                RenderNotificationHelper.notifyRenderCompleted(
                    context = context,
                    title = derivedTitle,
                    jobId = notifyId
                )
                if (wasWatching) {
                    onNavigateToPreview()
                }
            }

            is EngineGenerationResult.ConfigurationRequired -> {
                syncJobRecord(
                    localStore = guestProjectStore,
                    ownerId = ownerId,
                    jobId = jobId,
                    baseRecord = jobRecord,
                    status = JobStatus.FAILED,
                    progress = 0,
                    errorMessage = result.guidance
                )
                RenderNotificationHelper.cancelProgressNotification(context, jobId)
                _showGenerationOverlay.value = false
                _generationState.value = GenerationUiState.ConfigurationRequired(
                    engineName = result.engineName,
                    title = result.title,
                    guidance = result.guidance
                )
            }

            is EngineGenerationResult.Failure -> {
                val notifyId = result.operationName.ifBlank { jobId }
                syncJobRecord(
                    localStore = guestProjectStore,
                    ownerId = ownerId,
                    jobId = jobId,
                    baseRecord = jobRecord,
                    status = JobStatus.FAILED,
                    progress = 0,
                    operationName = result.operationName,
                    errorMessage = result.message
                )
                _showGenerationOverlay.value = false
                _generationState.value = GenerationUiState.Error(
                    message = result.message,
                    jobId = jobId,
                    operationName = result.operationName.takeIf { it.isNotBlank() }
                )
                RenderNotificationHelper.notifyRenderFailed(
                    context = context,
                    reason = result.message,
                    jobId = notifyId
                )
            }
        }
    }

    private suspend fun syncJobRecord(
        localStore: GuestProjectStore?,
        ownerId: String,
        jobId: String,
        baseRecord: VideoGenerationJob,
        status: JobStatus,
        progress: Int,
        operationName: String? = null,
        videoUrl: String? = null,
        errorMessage: String? = null
    ) {
        if (isGuest && localStore != null) {
            localStore.upsertJob(
                baseRecord.copy(
                    id = jobId,
                    userId = ownerId,
                    status = status.name,
                    progress = progress.toLong(),
                    operationName = operationName ?: baseRecord.operationName,
                    videoUrl = videoUrl ?: baseRecord.videoUrl,
                    errorMessage = errorMessage ?: baseRecord.errorMessage
                )
            )
        } else if (!isGuest) {
            repository.updateJobStatus(
                jobId = jobId,
                status = status,
                progress = progress,
                operationName = operationName,
                videoUrl = videoUrl,
                errorMessage = errorMessage
            )
        }
    }

    fun openCreationByJobId(jobId: String): Boolean {
        if (jobId.isBlank()) return false
        val creations = (creationsState.value as? CreationsUiState.Success)?.items.orEmpty()
        val matchingJob = jobsState.value.firstOrNull {
            it.id == jobId || it.operationName == jobId
        }
        val matched = creations.firstOrNull {
            it.id == jobId ||
                it.id == "gcr_${jobId.take(20)}" ||
                (matchingJob != null && matchingJob.videoUrl.isNotBlank() && it.videoUrl == matchingJob.videoUrl)
        }
        if (matched != null) {
            _activePreviewCreation.value = matched
            return true
        }
        return false
    }

    fun cancelActiveGeneration(context: Context? = null) {
        val current = _generationState.value as? GenerationUiState.Generating
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _showGenerationOverlay.value = false
        _generationState.value = GenerationUiState.Idle
        if (context != null) {
            clearPersistedActiveBackendJob(context.applicationContext)
            LocalRenderService.stop(context)
            if (current != null) {
                val notifyId = current.operationName.ifBlank { current.jobId }
                RenderNotificationHelper.cancelProgressNotification(context, notifyId)
                if (current.operationName.isNotBlank() && videoApi.isBackendConfigured) {
                    val baseUrl = videoApi.backendBaseUrl
                    val opId = current.operationName
                    viewModelScope.launch {
                        runCatching {
                            val token = resolveAuthBearerToken(context.applicationContext, baseUrl)
                            videoApi.cancelJob(baseUrl, token, opId)
                        }
                    }
                }
            }
        }
    }

    private fun persistActiveBackendJob(
        context: Context,
        backendJobId: String,
        localJobId: String,
        title: String,
        engineName: String,
        startedAtMillis: Long,
        requestedDurationSeconds: Int
    ) {
        context.getSharedPreferences(PREFS_RECOVERY, Context.MODE_PRIVATE).edit()
            .putString(KEY_BACKEND_JOB_ID, backendJobId)
            .putString(KEY_LOCAL_JOB_ID, localJobId)
            .putString(KEY_JOB_TITLE, title)
            .putString(KEY_ENGINE_NAME, engineName)
            .putLong(KEY_STARTED_AT, startedAtMillis)
            .putInt(KEY_REQ_DURATION, requestedDurationSeconds)
            .apply()
    }

    private fun clearPersistedActiveBackendJob(context: Context) {
        context.getSharedPreferences(PREFS_RECOVERY, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun attemptRecoverActiveJob(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_RECOVERY, Context.MODE_PRIVATE)
        val backendJobId = prefs.getString(KEY_BACKEND_JOB_ID, null)?.takeIf { it.isNotBlank() } ?: return
        val localJobId = prefs.getString(KEY_LOCAL_JOB_ID, backendJobId).orEmpty()
        val title = prefs.getString(KEY_JOB_TITLE, "Recovered Video").orEmpty()
        val engineName = prefs.getString(KEY_ENGINE_NAME, "Cloud Video").orEmpty()
        val startedAt = prefs.getLong(KEY_STARTED_AT, System.currentTimeMillis())
        val baseUrl = videoApi.backendBaseUrl
        val ownerId = currentUserId?.takeIf { it.isNotBlank() } ?: effectiveGuestId

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _generationState.value = GenerationUiState.Generating(
                jobId = localJobId,
                progress = 0,
                statusMessage = "Resuming active job $backendJobId...",
                operationName = backendJobId,
                stage = "PROCESSING",
                progressPercent = null,
                startedAtMillis = startedAt
            )
            try {
                val idToken = resolveAuthBearerToken(context.applicationContext, baseUrl)
                for (attempt in 1..60) {
                    currentCoroutineContext().ensureActive()
                    val snapshot = videoApi.getJobStatus(baseUrl, idToken, backendJobId)
                    val cur = _generationState.value as? GenerationUiState.Generating
                    if (cur != null) {
                        _generationState.value = cur.copy(
                            stage = snapshot.stage ?: snapshot.status.name,
                            progressPercent = snapshot.progressPercent,
                            estimatedRemainingSeconds = snapshot.estimatedRemainingSeconds,
                            providerTaskId = snapshot.providerTaskId,
                            statusMessage = "$engineName: ${snapshot.status.displayLabel}"
                        )
                    }
                    if (snapshot.status == JobStatus.FAILED || snapshot.status == JobStatus.CANCELLED) {
                        clearPersistedActiveBackendJob(context.applicationContext)
                        _generationState.value = GenerationUiState.Error(
                            message = snapshot.errorMessage ?: "Recovered job ended: ${snapshot.status.displayLabel}",
                            jobId = localJobId,
                            operationName = backendJobId
                        )
                        return@launch
                    }
                    if (snapshot.status == JobStatus.COMPLETED && !snapshot.videoPath.isNullOrBlank()) {
                        val file = videoApi.downloadCompletedVideo(context.applicationContext, baseUrl, idToken, snapshot.videoPath)
                        clearPersistedActiveBackendJob(context.applicationContext)
                        handleGenerationResult(
                            context = context.applicationContext,
                            result = EngineGenerationResult.Success(
                                localVideoFile = file,
                                remoteVideoUrl = "$baseUrl${snapshot.videoPath}",
                                operationName = backendJobId,
                                providerTaskId = snapshot.providerTaskId,
                                mediaQualityReport = snapshot.mediaVerification
                            ),
                            ownerId = ownerId,
                            jobId = localJobId,
                            jobRecord = VideoGenerationJob(
                                id = localJobId,
                                userId = ownerId,
                                prompt = title,
                                engineName = engineName,
                                operationName = backendJobId
                            ),
                            request = null,
                            engineDisplayName = engineName,
                            derivedTitle = title,
                            onNavigateToPreview = {}
                        )
                        return@launch
                    }
                    delay(5_000L)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                val cur = _generationState.value as? GenerationUiState.Generating
                if (cur != null) {
                    _generationState.value = cur.copy(
                        connectionWarning = "Cannot reach backend to check job $backendJobId. It remains saved for recovery."
                    )
                }
            }
        }
    }

    fun saveCreationToLibrary(creation: VideoCreation) {
        if (isGuest) {
            val localStore = guestProjectStore
            if (localStore == null) {
                requestGuestPrompt("Save to My Creations")
                return
            }
            localStore.saveCreation(creation)
            _actionMessage.value = "Saved locally in Guest Library"
            return
        }
        viewModelScope.launch {
            val result = repository.saveCreation(creation)
            result.onSuccess {
                _actionMessage.value = "Saved to My Creations"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save creation."
            }
        }
    }

    fun deleteCreation(context: Context, creation: VideoCreation) {
        if (isGuest) {
            val localStore = guestProjectStore
            if (localStore == null) {
                requestGuestPrompt("Manage Creations")
                return
            }
            localStore.deleteCreation(creation)
            _actionMessage.value = "Project deleted"
            return
        }
        viewModelScope.launch {
            val result = repository.deleteCreation(context.applicationContext, creation)
            result.onSuccess {
                _actionMessage.value = "Project deleted"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to delete project."
            }
        }
    }

    fun downloadCreation(context: Context, creation: VideoCreation) {
        val localFile = repository.resolveLocalVideoFile(context.applicationContext, creation.localFileName)
        if (localFile == null) {
            _actionMessage.value = "Video file is remote or unavailable locally for export."
            return
        }
        viewModelScope.launch {
            val res = repository.exportVideoToGallery(
                context.applicationContext,
                localFile,
                creation.title
            )
            res.onSuccess {
                _actionMessage.value = "Saved MP4 to Movies/MyAIStudio"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Download failed."
            }
        }
    }

    fun resolveVideoUri(context: Context, creation: VideoCreation): String? {
        val localFile = repository.resolveLocalVideoFile(context.applicationContext, creation.localFileName)
        return localFile?.toURI()?.toString() ?: creation.videoUrl.takeIf { it.isNotBlank() }
    }

    private fun formatStageLabel(stage: String): String = when (stage.uppercase()) {
        "ANALYZING_PROMPT" -> "Analyzing Prompt"
        "SCANNING_CHARACTER" -> "Scanning Reference Character"
        "BUILDING_MOTION_PLAN" -> "Building Motion Plan"
        "PREPARING_TIMELINE" -> "Preparing Timeline"
        "SCANNING_DEVICE" -> "Scanning Device"
        "CHECKING_COMPATIBILITY" -> "Checking Model Compatibility"
        "LOADING_MODEL" -> "Loading Model"
        "PREPARING_MEMORY" -> "Preparing Memory"
        "CONNECTING" -> "Connecting"
        "UPLOADING_REFERENCES" -> "Uploading References"
        "QUEUED" -> "Queued"
        "ACCEPTED" -> "Accepted"
        "PROCESSING" -> "Processing"
        "GENERATING_FRAMES" -> "Generating Video"
        "RENDERING", "ENCODING_MP4" -> "Generating Video"
        "INSPECTING_VIDEO", "VERIFYING_MP4" -> "Inspecting Video"
        "EXPORTING_MP4" -> "Exporting MP4"
        "FINALIZING" -> "Finalizing"
        "DOWNLOADING" -> "Downloading"
        "COMPLETED" -> "Completed"
        "FAILED" -> "Failed"
        "CANCELLED" -> "Cancelled"
        else -> "Processing"
    }

    companion object {
        private const val TAG = "StudioViewModel"
        const val MAX_REFERENCE_IMAGES = 5
        private const val PREFS_RECOVERY = "active_generation_job_v2"
        private const val KEY_BACKEND_JOB_ID = "backend_job_id"
        private const val KEY_LOCAL_JOB_ID = "local_job_id"
        private const val KEY_JOB_TITLE = "job_title"
        private const val KEY_ENGINE_NAME = "engine_name"
        private const val KEY_STARTED_AT = "started_at"
        private const val KEY_REQ_DURATION = "requested_duration"

        fun provideFactory(
            currentUserId: String?,
            guestId: String? = null
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val resolvedGuestStore = if (currentUserId.isNullOrBlank() && !guestId.isNullOrBlank()) {
                    GuestProjectStore(app.applicationContext, guestId)
                } else {
                    null
                }
                val api = VideoGenerationApi()
                StudioViewModel(
                    currentUserId = currentUserId,
                    repository = CreationsRepository(db),
                    guestId = guestId,
                    guestProjectStore = resolvedGuestStore,
                    videoApi = api,
                    connectivityMonitor = ConnectivityMonitor(app.applicationContext, api),
                    appContext = app.applicationContext
                )
            }
        }
    }
}
