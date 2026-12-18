package com.example.data.ai

import android.content.Context
import android.util.Log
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
        VideoResolution.RES_720P,
        VideoResolution.RES_1080P
    )
)

interface VideoGenerationEngine {
    val info: EngineInfo

    suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int, statusMessage: String) -> Unit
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
            displayName = "Lufash 1.0",
            description = "Connects to your Lufash 1.0 private video generation backend",
            isConfigured = api.isBackendConfigured,
            supportedResolutions = listOf(VideoResolution.RES_720P, VideoResolution.RES_1080P)
        )

    override suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int, statusMessage: String) -> Unit
    ): EngineGenerationResult {
        if (!api.isBackendConfigured) {
            return EngineGenerationResult.ConfigurationRequired(
                engineName = info.displayName,
                title = "Video Generation Not Yet Available",
                guidance = "Video generation is not yet available. Connect the Lufash 1.0 backend server to enable rendering."
            )
        }

        return try {
            val idToken = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
                ?: return EngineGenerationResult.Failure("Authenticated account required for Lufash 1.0 backend.")

            onProgress(10, "Validating & uploading private frames...")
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
            val referenceUploads = request.referenceImages.map { ref ->
                val uploadId = fileUploadManager.validateAndUploadImage(
                    context = context,
                    baseUrl = backendUrl,
                    idToken = idToken,
                    uriString = ref.uriString,
                    category = "reference"
                )
                uploadId to ref.role.name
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

            var completedSnapshot = createdJob
            if (createdJob.status != JobStatus.COMPLETED) {
                for (attempt in 1..48) {
                    currentCoroutineContext().ensureActive()
                    delay(5_000L)
                    val snapshot = api.getJobStatus(backendUrl, idToken, createdJob.jobId)
                    val pct = statusManager.progressForStatus(snapshot.status, attempt)
                    onProgress(pct, "Lufash 1.0 status: ${snapshot.status.displayLabel}")

                    if (snapshot.status == JobStatus.FAILED) {
                        return EngineGenerationResult.Failure(
                            message = snapshot.errorMessage ?: "Lufash 1.0 generation failed.",
                            operationName = createdJob.jobId
                        )
                    }
                    if (snapshot.status == JobStatus.COMPLETED) {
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

            onProgress(92, "Downloading private video output...")
            val savedFile = outputManager.fetchPrivateOutput(
                context = context,
                baseUrl = backendUrl,
                idToken = idToken,
                videoPath = videoPath
            )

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
        private const val TAG = "LufashPrivateEngine"
    }
}

class VideoEngineRegistry(
    private val engines: List<VideoGenerationEngine> = listOf(
        LufashPrivateVideoEngine()
    )
) {
    fun listEngines(): List<EngineInfo> = engines.map { it.info }

    fun getEngine(engineId: String): VideoGenerationEngine =
        engines.firstOrNull { it.info.id == engineId } ?: engines.first()
}
