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
import com.example.data.ai.LufashPrivateVideoEngine
import com.example.data.ai.PromptDirectorRepository
import com.example.data.ai.VideoEngineRegistry
import com.example.data.backend.JobQueueManager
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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
import java.io.File
import java.util.UUID

data class StudioWorkspaceState(
    val mode: GenerationMode = GenerationMode.TEXT_TO_VIDEO,
    val title: String = "",
    val modeDrafts: Map<GenerationMode, ModeDraftState> = GenerationMode.entries.associateWith { ModeDraftState() },
    val negativePrompt: String = "",
    val cameraMovement: String = "",
    val characterMovement: String = "",
    val lightingStyle: String = "",
    val durationSeconds: Int = 8,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.RATIO_16_9,
    val resolution: VideoResolution = VideoResolution.RES_720P,
    val quality: VideoQuality = VideoQuality.CINEMATIC,
    val selectedEngineId: String = LufashPrivateVideoEngine.ENGINE_ID,
    val availableEngines: List<EngineInfo> = emptyList(),
    val cinemaMode: Boolean = false,
    val cinemaLens: CinemaLens = CinemaLens.MM_35,
    val selectedLensGearId: String = CinemaGearCatalog.LENSES.first().id,
    val selectedLensFocalMm: Int = CinemaGearCatalog.LENSES.first().primaryFocalMm,
    val selectedCameraGearId: String = CinemaGearCatalog.CAMERAS.first().id,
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

    val selectedEngineDisplayName: String
        get() = availableEngines.firstOrNull { it.id == selectedEngineId }?.displayName ?: "Lufash 1.0"

    val supportedResolutions: List<VideoResolution>
        get() = availableEngines
            .firstOrNull { it.id == selectedEngineId }
            ?.supportedResolutions
            ?: listOf(VideoResolution.RES_720P, VideoResolution.RES_1080P)

    val selectedEngineMaxReferenceImages: Int
        get() = availableEngines
            .firstOrNull { it.id == selectedEngineId }
            ?.maxReferenceImages
            ?: StudioViewModel.MAX_REFERENCE_IMAGES
}

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Generating(
        val jobId: String,
        val progress: Int,
        val statusMessage: String,
        val operationName: String = "",
        val estimatedRemainingSeconds: Int? = null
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

    data class Error(val message: String) : GenerationUiState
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
    private val jobQueueManager: JobQueueManager = JobQueueManager(repository)
) : ViewModel() {

    val isGuest: Boolean
        get() = currentUserId.isNullOrBlank()

    private val _workspace = MutableStateFlow(
        StudioWorkspaceState(availableEngines = engineRegistry.listEngines())
    )
    val workspace: StateFlow<StudioWorkspaceState> = _workspace.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _promptEnhanceState = MutableStateFlow<PromptEnhanceState>(PromptEnhanceState.Idle)
    val promptEnhanceState: StateFlow<PromptEnhanceState> = _promptEnhanceState.asStateFlow()

    private val _guestPrompt = MutableStateFlow(GuestPromptState())
    val guestPrompt: StateFlow<GuestPromptState> = _guestPrompt.asStateFlow()

    private val _activePreviewCreation = MutableStateFlow<VideoCreation?>(null)
    val activePreviewCreation: StateFlow<VideoCreation?> = _activePreviewCreation.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var activeGenerationJob: Job? = null

    val creationsState: StateFlow<CreationsUiState> = if (currentUserId.isNullOrBlank()) {
        flowOf(CreationsUiState.GuestLocked)
    } else {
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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = if (currentUserId.isNullOrBlank()) CreationsUiState.GuestLocked else CreationsUiState.Loading
    )

    val jobsState: StateFlow<List<VideoGenerationJob>> = if (currentUserId.isNullOrBlank()) {
        flowOf(emptyList())
    } else {
        repository.observeJobs(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing jobs", firestoreError ?: error)
                emit(emptyList())
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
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

    fun updateLightingStyle(value: String) {
        _workspace.update { it.copy(lightingStyle = value.take(120)) }
    }

    fun updateDuration(seconds: Int) {
        if (seconds in listOf(5, 6, 8, 10)) {
            _workspace.update { it.copy(durationSeconds = seconds) }
        }
    }

    fun updateAspectRatio(ratio: VideoAspectRatio) {
        _workspace.update { it.copy(aspectRatio = ratio) }
    }

    fun updateResolution(resolution: VideoResolution) {
        _workspace.update { it.copy(resolution = resolution) }
    }

    fun updateQuality(quality: VideoQuality) {
        _workspace.update { it.copy(quality = quality) }
    }

    fun selectEngine(engineId: String) {
        _workspace.update { current ->
            val engineResolutions = current.availableEngines
                .firstOrNull { it.id == engineId }
                ?.supportedResolutions
                .orEmpty()
            val nextResolution = if (engineResolutions.isNotEmpty() && current.resolution !in engineResolutions) {
                engineResolutions.first()
            } else {
                current.resolution
            }
            current.copy(
                selectedEngineId = engineId,
                resolution = nextResolution
            )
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

    fun generateVideo(context: Context, onNavigateToPreview: () -> Unit) {
        if (isGuest || currentUserId.isNullOrBlank()) {
            requestGuestPrompt("AI Video Generation")
            return
        }

        val validationError = validateWorkspace()
        if (validationError != null) {
            _generationState.value = GenerationUiState.Error(validationError)
            return
        }

        val w = _workspace.value
        val engine = engineRegistry.getEngine(w.selectedEngineId)

        val effectiveCameraMovement = w.cameraMovement.trim().ifBlank {
            if (w.cinemaMode) "${w.cinemaLens.label} Cinema Lens" else ""
        }

        val request = VideoGenerationRequest(
            mode = w.mode,
            prompt = w.prompt.trim(),
            originalPrompt = w.prompt.trim(),
            enhancedPrompt = null,
            negativePrompt = w.negativePrompt.trim(),
            cameraMovement = effectiveCameraMovement,
            characterMovement = w.characterMovement.trim(),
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
            characterLock = w.mode == GenerationMode.CHARACTER_REFERENCE
        )

        if (!engine.info.isConfigured) {
            _generationState.value = GenerationUiState.ConfigurationRequired(
                engineName = engine.info.displayName,
                title = "Video Generation Not Yet Available",
                guidance = "Video generation is not yet available because the ${engine.info.displayName} backend server is not connected."
            )
            return
        }

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            val jobRecord = VideoGenerationJob(
                userId = currentUserId,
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

            val jobIdResult = jobQueueManager.createInitialJob(jobRecord)
            val jobId = jobIdResult.getOrNull().orEmpty()
            if (jobIdResult.isFailure || jobId.isBlank()) {
                _generationState.value = GenerationUiState.Error(
                    jobIdResult.exceptionOrNull()?.localizedMessage
                        ?: "Could not initialize generation job in Firestore."
                )
                return@launch
            }

            _generationState.value = GenerationUiState.Generating(
                jobId = jobId,
                progress = 8,
                statusMessage = "Connecting to ${engine.info.displayName}...",
                estimatedRemainingSeconds = null
            )

            val result = orchestrator.executePipeline(
                context = context.applicationContext,
                request = request,
                onStageChanged = { stage, progress, msg ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    _generationState.value = GenerationUiState.Generating(
                        jobId = jobId,
                        progress = progress,
                        statusMessage = "${stage.label}: $msg",
                        operationName = current?.operationName.orEmpty(),
                        estimatedRemainingSeconds = current?.estimatedRemainingSeconds
                    )
                },
                onOperationStarted = { opName ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(operationName = opName)
                    }
                    jobQueueManager.syncStatus(
                        jobId = jobId,
                        status = JobStatus.PROCESSING,
                        progress = 28,
                        operationName = opName
                    )
                },
                onEstimatedSecondsChanged = { etaSec ->
                    val current = _generationState.value as? GenerationUiState.Generating
                    if (current != null) {
                        _generationState.value = current.copy(estimatedRemainingSeconds = etaSec)
                    }
                },
                onReferenceStatusChanged = { refId, status, err ->
                    updateReferenceUploadStatus(refId, status, err)
                }
            )

            when (result) {
                is EngineGenerationResult.Success -> {
                    repository.updateJobStatus(
                        jobId = jobId,
                        status = JobStatus.COMPLETED,
                        progress = 100,
                        operationName = result.operationName,
                        videoUrl = result.remoteVideoUrl
                    )
                    val derivedTitle = w.title.ifBlank {
                        request.prompt.split(Regex("\\s+")).take(5).joinToString(" ").take(60)
                    }
                    val creation = VideoCreation(
                        userId = currentUserId,
                        title = derivedTitle,
                        prompt = request.prompt,
                        negativePrompt = request.negativePrompt,
                        mode = request.mode.name,
                        durationSeconds = request.durationSeconds.toLong(),
                        aspectRatio = request.aspectRatio.label,
                        resolution = request.resolution.label,
                        quality = request.quality.name,
                        engineName = engine.info.displayName,
                        videoUrl = result.remoteVideoUrl,
                        localFileName = result.localVideoFile.name,
                        thumbnailUrl = request.firstFrameUri.orEmpty(),
                        cameraMovement = request.cameraMovement,
                        lightingStyle = request.lightingStyle
                    )
                    _activePreviewCreation.value = creation
                    _generationState.value = GenerationUiState.Success(creation, result.localVideoFile)
                    RenderNotificationHelper.notifyRenderCompleted(
                        context = context.applicationContext,
                        title = derivedTitle,
                        jobId = jobId
                    )
                    onNavigateToPreview()
                }

                is EngineGenerationResult.ConfigurationRequired -> {
                    repository.updateJobStatus(
                        jobId = jobId,
                        status = JobStatus.FAILED,
                        progress = 0,
                        errorMessage = result.guidance
                    )
                    _generationState.value = GenerationUiState.ConfigurationRequired(
                        engineName = result.engineName,
                        title = result.title,
                        guidance = result.guidance
                    )
                }

                is EngineGenerationResult.Failure -> {
                    repository.updateJobStatus(
                        jobId = jobId,
                        status = JobStatus.FAILED,
                        progress = 0,
                        operationName = result.operationName,
                        errorMessage = result.message
                    )
                    _generationState.value = GenerationUiState.Error(result.message)
                    RenderNotificationHelper.notifyRenderFailed(
                        context = context.applicationContext,
                        reason = result.message,
                        jobId = jobId
                    )
                }
            }
        }
    }

    fun cancelActiveGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _generationState.value = GenerationUiState.Idle
    }

    fun saveCreationToLibrary(creation: VideoCreation) {
        if (isGuest) {
            requestGuestPrompt("Save to My Creations")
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
            requestGuestPrompt("Manage Creations")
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

    companion object {
        private const val TAG = "StudioViewModel"
        const val MAX_REFERENCE_IMAGES = 5

        fun provideFactory(currentUserId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StudioViewModel(
                    currentUserId = currentUserId,
                    repository = CreationsRepository(db)
                )
            }
        }
    }
}
