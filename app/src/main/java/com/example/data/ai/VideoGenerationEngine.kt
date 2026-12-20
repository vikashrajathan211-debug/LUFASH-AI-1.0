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
import com.example.data.model.MediaQualityReport
import com.example.data.model.ReferenceUploadStatus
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
import java.io.IOException

sealed interface EngineGenerationResult {
    data class Success(
        val localVideoFile: File,
        val remoteVideoUrl: String,
        val operationName: String,
        val providerTaskId: String = "",
        val mediaQualityReport: MediaQualityReport? = null
    ) : EngineGenerationResult

    data class ConfigurationRequired(
        val engineName: String,
        val title: String,
        val guidance: String
    ) : EngineGenerationResult

    data class Failure(
        val message: String,
        val operationName: String = "",
        val disconnected: Boolean = false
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
    ),
    val maxReferenceImages: Int = LufashPrivateVideoEngine.MAX_REFERENCE_IMAGES,
    val isOnDevice: Boolean = false,
    val supportsOffline: Boolean = false,
    val provider: String = "lufash_server",
    val supportsCancel: Boolean = false,
    val supportsNativeAudio: Boolean = false,
    val supportsProgressPercent: Boolean = false
)

interface VideoGenerationEngine {
    val info: EngineInfo

    suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int?, statusMessage: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit = {},
        onReferenceStatusChanged: suspend (refId: String, status: ReferenceUploadStatus, error: String?) -> Unit = { _, _, _ -> },
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit = { _, _, _ -> },
        onProviderTaskStarted: suspend (providerTaskId: String) -> Unit = {},
        onConnectionChanged: suspend (connected: Boolean, warning: String?) -> Unit = { _, _ -> }
    ): EngineGenerationResult
}

/**
 * Remote AI video adapter connecting Lufash AI Android strictly to the user's
 * own configured LUFASH 1.0.0 — SERVER backend (`/api/v1` endpoints).
 *
 * NEVER connects to third-party video providers. NEVER generates fake/offline
 * slideshow videos. NEVER invents progress percentages or ETA countdowns.
 */
class LufashPrivateVideoEngine(
    private val modelSpec: VerifiedVideoModelSpec? = null,
    private val api: VideoGenerationApi = VideoGenerationApi(),
    private val fileUploadManager: FileUploadManager = FileUploadManager(api),
    private val requestManager: GenerationRequestManager = GenerationRequestManager(),
    private val statusManager: GenerationStatusManager = GenerationStatusManager(),
    private val outputManager: VideoOutputManager = VideoOutputManager(api)
) : VideoGenerationEngine {

    private val backendUrl: String
        get() = api.backendBaseUrl

    override val info: EngineInfo
        get() = if (modelSpec != null) {
            EngineInfo(
                id = modelSpec.id,
                displayName = modelSpec.displayName,
                description = modelSpec.description,
                isConfigured = if (modelSpec.isOnDevice) false else api.isBackendConfigured,
                supportedResolutions = modelSpec.supportedResolutions,
                maxReferenceImages = modelSpec.maxReferenceImages,
                isOnDevice = modelSpec.isOnDevice,
                supportsOffline = modelSpec.isOnDevice,
                provider = modelSpec.provider,
                supportsCancel = modelSpec.supportsCancel,
                supportsNativeAudio = modelSpec.supportsNativeAudio,
                supportsProgressPercent = modelSpec.supportsProgressPercent
            )
        } else {
            EngineInfo(
                id = VideoModelRegistry.ENGINE_SERVER_ID,
                displayName = "LUFASH 1.0.0 — SERVER",
                description = "Self-hosted Lufash AI inference server",
                isConfigured = api.isBackendConfigured,
                supportedResolutions = listOf(VideoResolution.RES_480P, VideoResolution.RES_720P, VideoResolution.RES_1080P),
                maxReferenceImages = MAX_REFERENCE_IMAGES,
                isOnDevice = false,
                supportsOffline = false,
                provider = "lufash_server",
                supportsCancel = true,
                supportsProgressPercent = true
            )
        }

    override suspend fun generateVideo(
        context: Context,
        request: VideoGenerationRequest,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onProgress: suspend (progress: Int?, statusMessage: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit,
        onReferenceStatusChanged: suspend (refId: String, status: ReferenceUploadStatus, error: String?) -> Unit,
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit,
        onProviderTaskStarted: suspend (providerTaskId: String) -> Unit,
        onConnectionChanged: suspend (connected: Boolean, warning: String?) -> Unit
    ): EngineGenerationResult {
        if (!api.isBackendConfigured) {
            return EngineGenerationResult.ConfigurationRequired(
                engineName = info.displayName,
                title = "SERVER OFFLINE",
                guidance = "Configure your self-hosted Lufash AI server URL in Settings. No fake video is generated when the server is offline."
            )
        }

        val activeSpec = modelSpec ?: VideoModelRegistry.findModel(request.engineId)
        if (activeSpec != null) {
            val specError = activeSpec.validateRequest(
                mode = request.mode,
                durationSeconds = request.durationSeconds,
                aspectRatio = request.aspectRatio,
                resolution = request.resolution,
                referenceCount = request.referenceImages.size
            )
            if (specError != null) {
                return EngineGenerationResult.Failure(specError)
            }
        }

        return try {
            onTelemetryChanged("CONNECTING", null, null)
            onProgress(null, "Connecting to secure video backend...")

            val idToken = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
                ?.takeIf { it.isNotBlank() }
                ?: run {
                    GuestSessionManager.ensureGuestSessionToken(context, backendUrl).token
                }

            val hasUploads = !request.firstFrameUri.isNullOrBlank() ||
                !request.lastFrameUri.isNullOrBlank() ||
                request.referenceImages.isNotEmpty()
            if (hasUploads) {
                onTelemetryChanged("UPLOADING_REFERENCES", null, null)
                onProgress(null, "Validating & uploading private frames...")
            }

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
                onReferenceStatusChanged(ref.id, ReferenceUploadStatus.UPLOADING, null)
                try {
                    val prepared = fileUploadManager.prepareValidatedUpload(
                        context = context,
                        uriString = ref.uriString,
                        category = "reference"
                    )
                    totalRefBytes += prepared.byteLength
                    if (totalRefBytes > FileUploadManager.MAX_TOTAL_UPLOAD_BYTES) {
                        val limitMsg = "Total reference upload size exceeds 25 MB limit."
                        onReferenceStatusChanged(ref.id, ReferenceUploadStatus.FAILED, limitMsg)
                        return EngineGenerationResult.Failure(limitMsg)
                    }
                    val uploadId = api.uploadImage(backendUrl, idToken, prepared)
                    referenceUploads.add(uploadId to ref.role.name)
                    onReferenceStatusChanged(ref.id, ReferenceUploadStatus.UPLOADED, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val errMsg = e.localizedMessage ?: "Failed to upload reference image."
                    onReferenceStatusChanged(ref.id, ReferenceUploadStatus.FAILED, errMsg)
                    return EngineGenerationResult.Failure("Reference image upload failed: $errMsg")
                }
            }

            onProgress(null, "Submitting request to ${info.displayName}...")
            val structuredPayload = requestManager.buildValidatedRequest(
                request = request,
                firstFrameUploadId = firstUploadId,
                lastFrameUploadId = lastUploadId,
                referenceUploads = referenceUploads
            )
            val createdJob = api.submitGeneration(backendUrl, idToken, structuredPayload)
            onOperationStarted(createdJob.jobId)
            if (createdJob.providerTaskId.isNotBlank()) {
                onProviderTaskStarted(createdJob.providerTaskId)
            }
            onEstimatedSecondsChanged(createdJob.estimatedRemainingSeconds)
            onTelemetryChanged(
                createdJob.stage ?: if (createdJob.status == JobStatus.PROCESSING) "PROCESSING" else "QUEUED",
                createdJob.progressPercent,
                createdJob.estimatedRemainingSeconds
            )

            var completedSnapshot = createdJob
            if (createdJob.status != JobStatus.COMPLETED) {
                var consecutiveNetworkErrors = 0
                for (attempt in 1..90) {
                    currentCoroutineContext().ensureActive()
                    delay(5_000L)
                    val snapshot = try {
                        val s = api.getJobStatus(backendUrl, idToken, createdJob.jobId)
                        if (consecutiveNetworkErrors > 0) {
                            consecutiveNetworkErrors = 0
                            onConnectionChanged(true, null)
                        }
                        s
                    } catch (io: IOException) {
                        consecutiveNetworkErrors += 1
                        onConnectionChanged(
                            false,
                            "Connection interrupted — cannot verify job status. Prompt & job ID preserved; retrying automatically..."
                        )
                        if (consecutiveNetworkErrors >= 12) {
                            return EngineGenerationResult.Failure(
                                message = "Lost connection while polling ${info.displayName}. Your job ID (${createdJob.jobId}) is saved for recovery when back online.",
                                operationName = createdJob.jobId,
                                disconnected = true
                            )
                        }
                        continue
                    }

                    if (snapshot.providerTaskId.isNotBlank()) {
                        onProviderTaskStarted(snapshot.providerTaskId)
                    }
                    onEstimatedSecondsChanged(snapshot.estimatedRemainingSeconds)
                    val reportedStage = snapshot.stage
                        ?: when (snapshot.status) {
                            JobStatus.COMPLETED -> "COMPLETED"
                            JobStatus.FAILED -> "FAILED"
                            JobStatus.CANCELLED -> "CANCELLED"
                            JobStatus.PROCESSING -> "PROCESSING"
                            else -> "QUEUED"
                        }
                    val reportedPct = snapshot.progressPercent ?: statusManager.progressForStatus(snapshot.status)
                    onTelemetryChanged(reportedStage, reportedPct, snapshot.estimatedRemainingSeconds)
                    onProgress(reportedPct, "${info.displayName}: ${snapshot.status.displayLabel}")

                    if (snapshot.status == JobStatus.CANCELLED) {
                        onEstimatedSecondsChanged(null)
                        onTelemetryChanged("CANCELLED", null, null)
                        return EngineGenerationResult.Failure(
                            message = snapshot.errorMessage ?: "Generation was cancelled.",
                            operationName = createdJob.jobId
                        )
                    }
                    if (snapshot.status == JobStatus.FAILED) {
                        onEstimatedSecondsChanged(null)
                        onTelemetryChanged("FAILED", null, null)
                        return EngineGenerationResult.Failure(
                            message = snapshot.errorMessage ?: "${info.displayName} generation failed.",
                            operationName = createdJob.jobId
                        )
                    }
                    if (snapshot.status == JobStatus.COMPLETED) {
                        onEstimatedSecondsChanged(0)
                        onTelemetryChanged("DOWNLOADING", null, 0)
                        completedSnapshot = snapshot
                        break
                    }
                }
            }

            val videoPath = completedSnapshot.videoPath
            if (completedSnapshot.status != JobStatus.COMPLETED || videoPath.isNullOrBlank()) {
                return EngineGenerationResult.Failure(
                    message = "${info.displayName} job did not complete within the polling window. Your job ID (${createdJob.jobId}) is preserved.",
                    operationName = createdJob.jobId
                )
            }

            onTelemetryChanged("DOWNLOADING", null, 0)
            onProgress(null, "Downloading generated MP4...")
            val savedFile = outputManager.fetchPrivateOutput(
                context = context,
                baseUrl = backendUrl,
                idToken = idToken,
                videoPath = videoPath
            )

            onTelemetryChanged("VERIFYING_MP4", null, 0)
            onProgress(null, "Verifying MP4 integrity, duration & motion...")
            EngineGenerationResult.Success(
                localVideoFile = savedFile,
                remoteVideoUrl = "$backendUrl$videoPath",
                operationName = createdJob.jobId,
                providerTaskId = completedSnapshot.providerTaskId,
                mediaQualityReport = completedSnapshot.mediaVerification
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "${info.displayName} adapter failure", e)
            GenerationErrorHandler.toEngineResult(e, info.displayName)
        }
    }

    companion object {
        const val ENGINE_ID = "lufash_1_0"
        const val MAX_REFERENCE_IMAGES = 5
        private const val TAG = "LufashPrivateEngine"
    }
}

/**
 * STRICTLY TWO-ENGINE REGISTRY:
 * 1. LUFASH 1.0.0 — SERVER (`lufash_server`)
 * 2. LUFASH 1.0.0 — MOBILE DEVICE (`lufash_mobile`)
 */
class VideoEngineRegistry(
    private val engines: List<VideoGenerationEngine> = listOf(
        LufashPrivateVideoEngine(modelSpec = VideoModelRegistry.MODELS[0]),
        com.example.data.local.LufashMobileDeviceEngine()
    )
) {
    fun listEngines(): List<EngineInfo> = engines.map { it.info }

    fun getEngine(engineId: String): VideoGenerationEngine =
        engines.firstOrNull { it.info.id == engineId }
            ?: error("Unknown engine \"$engineId\". Only LUFASH 1.0.0 — SERVER and MOBILE DEVICE exist.")

    fun findEngineOrNull(engineId: String): VideoGenerationEngine? =
        engines.firstOrNull { it.info.id == engineId }
}
