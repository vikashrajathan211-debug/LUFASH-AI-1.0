package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.auth.GuestSessionManager
import com.example.data.backend.FileUploadManager
import com.example.data.backend.GenerationErrorHandler
import com.example.data.backend.GenerationRequestManager
import com.example.data.backend.GenerationStatusManager
import com.example.data.backend.VideoGenerationApi
import com.example.data.backend.VideoOutputManager
import com.example.data.model.JobStatus
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResolution
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import java.io.File

sealed interface EngineGenerationResult {
    data class Success(
        val localVideoFile: File,
        val remoteVideoUrl: String,
        val operationName: String
    ) : EngineGenerationResult

    data class ConfigurationRequired(
        val engineName: String,
        val title: String,
        val guidance: String
    ) : EngineGenerationResult

    data class Failure(
        val message: String,
        val operationName: String = ""
    ) : EngineGenerationResult
}

data class EngineInfo(
    val id: String,
    val displayName: String,
    val description: String,
    val isConfigured: Boolean,
    val supportedResolutions: List<VideoResolution> = listOf(
        VideoResolution.RES_480P,
        VideoResolution.RES_720P,
        VideoResolution.RES_1080P
    ),
    val maxReferenceImages: Int = LufashPrivateVideoEngine.MAX_REFERENCE_IMAGES,
    val isOnDevice: Boolean = false,
    val supportsOffline: Boolean = false
)

interface VideoGenerationEngine {
    val info: EngineInfo

    suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int, statusMessage: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit = {},
        onReferenceStatusChanged: suspend (refId: String, status: com.example.data.model.ReferenceUploadStatus, error: String?) -> Unit = { _, _, _ -> },
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit = { _, _, _ -> }
    ): EngineGenerationResult
}

/**
 * Dedicated Lufash 1.0 Model Adapter connecting the Smart Mode Brain Orchestrator
 * to the modular VideoGenerationApi, FileUploadManager, GenerationRequestManager,
 * GenerationStatusManager, VideoOutputManager, and GenerationErrorHandler.
 */
class LufashPrivateVideoEngine(
    private val api: VideoGenerationApi = VideoGenerationApi(),
    private val fileUploadManager: FileUploadManager = FileUploadManager(api),
    private val requestManager: GenerationRequestManager = GenerationRequestManager(),
    private val statusManager: GenerationStatusManager = GenerationStatusManager(),
    private val outputManager: VideoOutputManager = VideoOutputManager(api)
) : VideoGenerationEngine {

    private val backendUrl: String
        get() = api.backendBaseUrl

    override val info: EngineInfo
        get() = EngineInfo(
            id = ENGINE_ID,
            displayName = "Lufash 1.0 (Optional Cloud)",
            description = "Optional remote GPU server backend · Requires VIDEO_BACKEND_URL",
            isConfigured = api.isBackendConfigured,
            supportedResolutions = listOf(VideoResolution.RES_720P, VideoResolution.RES_1080P),
            maxReferenceImages = MAX_REFERENCE_IMAGES,
            isOnDevice = false,
            supportsOffline = false
        )

    override suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int, statusMessage: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit,
        onReferenceStatusChanged: suspend (refId: String, status: com.example.data.model.ReferenceUploadStatus, error: String?) -> Unit,
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit
    ): EngineGenerationResult {
        if (!api.isBackendConfigured) {
            return EngineGenerationResult.ConfigurationRequired(
                engineName = info.displayName,
                title = "Video Generation Not Yet Available",
                guidance = "Video generation is not yet available. Connect the Lufash 1.0 backend server to enable rendering."
            )
        }

        return try {
            if (request.referenceImages.size > info.maxReferenceImages) {
                return EngineGenerationResult.Failure(
                    "${info.displayName} supports up to ${info.maxReferenceImages} reference image(s). Remove extra images before generating."
                )
            }

            // Use Firebase ID token for signed-in users, or a server-signed Guest Session token in Guest Mode.
            val idToken = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
                ?.takeIf { it.isNotBlank() }
                ?: run {
                    onProgress(8, "Creating secure guest session...")
                    GuestSessionManager.ensureGuestSessionToken(context, backendUrl).token
                }

            onProgress(10, "Validating & uploading private frames...")
            onTelemetryChanged("PROCESSING", null, null)
            val firstUploadId = request.firstFrameUri?.takeIf { it.isNotBlank() }?.let { uri ->
                fileUploadManager.validateAndUploadImage(
                    context = context,
                    baseUrl = backendUrl,
                    idToken = idToken,
                    uriString = uri,
                    category = "first_frame"
                )
            }
            val lastUploadId = request.lastFrameUri?.takeIf { it.isNotBlank() }?.let { uri ->
                fileUploadManager.validateAndUploadImage(
                    context = context,
                    baseUrl = backendUrl,
                    idToken = idToken,
                    uriString = uri,
                    category = "last_frame"
                )
            }
            val referenceUploads = mutableListOf<Pair<String, String>>()
            var totalRefBytes = 0
            for (ref in request.referenceImages) {
                onReferenceStatusChanged(ref.id, com.example.data.model.ReferenceUploadStatus.UPLOADING, null)
                try {
                    val prepared = fileUploadManager.prepareValidatedUpload(
                        context = context,
                        uriString = ref.uriString,
                        category = "reference"
                    )
                    totalRefBytes += prepared.byteLength
                    if (totalRefBytes > FileUploadManager.MAX_TOTAL_UPLOAD_BYTES) {
                        val limitMsg = "Total reference upload size exceeds 25 MB limit."
                        onReferenceStatusChanged(ref.id, com.example.data.model.ReferenceUploadStatus.FAILED, limitMsg)
                        return EngineGenerationResult.Failure(limitMsg)
                    }
                    val uploadId = api.uploadImage(backendUrl, idToken, prepared)
                    referenceUploads.add(uploadId to ref.role.name)
                    onReferenceStatusChanged(ref.id, com.example.data.model.ReferenceUploadStatus.UPLOADED, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val errMsg = e.localizedMessage ?: "Failed to upload reference image."
                    onReferenceStatusChanged(ref.id, com.example.data.model.ReferenceUploadStatus.FAILED, errMsg)
                    return EngineGenerationResult.Failure("Reference image upload failed: $errMsg")
                }
            }

            onProgress(18, "Submitting structured request to Lufash 1.0...")
            val structuredPayload = requestManager.buildValidatedRequest(
                request = request,
                firstFrameUploadId = firstUploadId,
                lastFrameUploadId = lastUploadId,
                referenceUploads = referenceUploads
            )
            val createdJob = api.submitGeneration(backendUrl, idToken, structuredPayload)
            onOperationStarted(createdJob.jobId)
            onEstimatedSecondsChanged(createdJob.estimatedRemainingSeconds)
            onTelemetryChanged(
                createdJob.stage ?: if (createdJob.status == JobStatus.PROCESSING) "RENDERING" else "PROCESSING",
                createdJob.progressPercent,
                createdJob.estimatedRemainingSeconds
            )

            var completedSnapshot = createdJob
            if (createdJob.status != JobStatus.COMPLETED) {
                for (attempt in 1..48) {
                    currentCoroutineContext().ensureActive()
                    delay(5_000L)
                    val snapshot = api.getJobStatus(backendUrl, idToken, createdJob.jobId)
                    onEstimatedSecondsChanged(snapshot.estimatedRemainingSeconds)
                    val reportedStage = snapshot.stage
                        ?: when (snapshot.status) {
                            JobStatus.COMPLETED -> "COMPLETED"
                            JobStatus.FAILED -> "FAILED"
                            JobStatus.PROCESSING -> "RENDERING"
                            else -> "PROCESSING"
                        }
                    onTelemetryChanged(
                        reportedStage,
                        snapshot.progressPercent,
                        snapshot.estimatedRemainingSeconds
                    )
                    val pct = snapshot.progressPercent ?: statusManager.progressForStatus(snapshot.status, attempt)
                    onProgress(pct, "Lufash 1.0 status: ${snapshot.status.displayLabel}")

                    if (snapshot.status == JobStatus.FAILED) {
                        onEstimatedSecondsChanged(null)
                        onTelemetryChanged("FAILED", null, null)
                        return EngineGenerationResult.Failure(
                            message = snapshot.errorMessage ?: "Lufash 1.0 generation failed.",
                            operationName = createdJob.jobId
                        )
                    }
                    if (snapshot.status == JobStatus.COMPLETED) {
                        onEstimatedSecondsChanged(0)
                        onTelemetryChanged("FINALIZING", snapshot.progressPercent ?: 95, 0)
                        completedSnapshot = snapshot
                        break
                    }
                }
            }

            val videoPath = completedSnapshot.videoPath
            if (completedSnapshot.status != JobStatus.COMPLETED || videoPath.isNullOrBlank()) {
                return EngineGenerationResult.Failure(
                    message = "Lufash 1.0 job finished without a completed video output.",
                    operationName = createdJob.jobId
                )
            }

            onTelemetryChanged("FINALIZING", null, 0)
            onProgress(92, "Downloading private video output...")
            val savedFile = outputManager.fetchPrivateOutput(
                context = context,
                baseUrl = backendUrl,
                idToken = idToken,
                videoPath = videoPath
            )

            onTelemetryChanged("COMPLETED", 100, 0)
            onProgress(100, "Render complete")
            EngineGenerationResult.Success(
                localVideoFile = savedFile,
                remoteVideoUrl = "$backendUrl$videoPath",
                operationName = createdJob.jobId
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Lufash 1.0 adapter failure", e)
            GenerationErrorHandler.toEngineResult(e, info.displayName)
        }
    }

    companion object {
        const val ENGINE_ID = "lufash_1_0"
        const val MAX_REFERENCE_IMAGES = 5
        private const val TAG = "LufashPrivateEngine"
    }
}

class VideoEngineRegistry(
    private val engines: List<VideoGenerationEngine> = listOf(
        com.example.data.local.LufashOnDeviceVideoEngine(),
        LufashPrivateVideoEngine()
    )
) {
    fun listEngines(): List<EngineInfo> = engines.map { it.info }

    fun getEngine(engineId: String): VideoGenerationEngine =
        engines.firstOrNull { it.info.id == engineId } ?: engines.first()
}
