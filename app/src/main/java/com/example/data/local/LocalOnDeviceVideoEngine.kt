package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.data.ai.EngineGenerationResult
import com.example.data.ai.EngineInfo
import com.example.data.ai.VideoGenerationEngine
import com.example.data.model.GenerationMode
import com.example.data.model.ReferenceUploadStatus
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResolution
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Primary offline on-device video generation engine for Lufash AI.
 *
 * Does NOT require VIDEO_BACKEND_URL, GPU_SERVER_URL, or any external cloud server.
 *
 * Honest capability boundary:
 * - IMAGE_TO_VIDEO, FIRST_LAST_FRAME, REFERENCE_TO_VIDEO, CHARACTER_REFERENCE:
 *   Renders genuine H.264 MP4 videos directly on-device via Android MediaCodec + MediaMuxer
 *   using the user's real selected images, camera motion, lens look, and transitions.
 * - TEXT_TO_VIDEO:
 *   Requires a real compatible neural diffusion model AND a native diffusion runtime
 *   bundled into the APK. Never fabricates fake AI videos when missing.
 */
class LufashOnDeviceVideoEngine(
    private val resourceProvider: (Context) -> DeviceResourceSnapshot = DeviceResourceMonitor::captureSnapshot,
    private val safetyEvaluator: (DeviceResourceSnapshot, Long) -> RenderSafetyDecision = DeviceResourceMonitor::evaluateRenderSafety,
    private val neuralRuntimeAvailable: (Context, String) -> Boolean = LocalModelManager::canRunNeuralInference
) : VideoGenerationEngine {

    override val info: EngineInfo
        get() = EngineInfo(
            id = ENGINE_ID,
            displayName = "Lufash Local Engine",
            description = "On-device offline H.264 MP4 engine · No server required",
            isConfigured = true,
            supportedResolutions = listOf(
                VideoResolution.RES_480P,
                VideoResolution.RES_720P,
                VideoResolution.RES_1080P
            ),
            maxReferenceImages = MAX_REFERENCE_IMAGES,
            isOnDevice = true,
            supportsOffline = true
        )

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
    ): EngineGenerationResult = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext
        val localJobId = "local_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        // 1. Check Text-to-Video neural diffusion availability honestly BEFORE starting.
        if (request.mode == GenerationMode.TEXT_TO_VIDEO) {
            val activeModelId = LocalModelManager.getActiveModelId(appContext)
            if (!neuralRuntimeAvailable(appContext, activeModelId)) {
                return@withContext EngineGenerationResult.ConfigurationRequired(
                    engineName = info.displayName,
                    title = "Neural Text-to-Video Model Required",
                    guidance = "This APK build includes the offline H.264 Motion Engine for Image-to-Video, First/Last Frame, and Multi-Reference OmniFrame rendering. Pure Text-to-Video neural diffusion requires a compiled native runtime (e.g., stable-diffusion.cpp Vulkan for ARM Mali-G68) plus quantized weights such as SD 1.5 Q4_K_M + AnimateDiff. Larger models (Wan 2.1 1.3B / LTX-Video 2B) exceed 8 GB Android unified RAM. Open Settings → Local AI Models to inspect hardware compatibility."
                )
            }
        }

        // 2. Collect real local source image URIs for MediaCodec motion/transition rendering.
        val sourceUris = collectSourceImageUris(request)
        if (sourceUris.isEmpty()) {
            return@withContext EngineGenerationResult.Failure(
                message = "Select at least one image so Lufash Local Engine can render a real MP4 video on your device."
            )
        }
        if (request.referenceImages.size > MAX_REFERENCE_IMAGES) {
            return@withContext EngineGenerationResult.Failure(
                message = "${info.displayName} supports up to $MAX_REFERENCE_IMAGES reference image(s)."
            )
        }

        // 3. Hardware, RAM, storage, battery, and thermal pre-flight check.
        onTelemetryChanged("CHECKING_RESOURCES", 2, null)
        onProgress(2, "Checking RAM, storage, GPU encoder & thermal state...")
        val resources = resourceProvider(appContext)
        val estimatedBytes = LocalVideoEncoder.estimateOutputBytes(
            resolution = request.resolution,
            aspectRatio = request.aspectRatio,
            quality = request.quality,
            durationSeconds = request.durationSeconds
        )
        val safety = safetyEvaluator(resources, estimatedBytes)
        if (safety.level == RenderSafetyLevel.BLOCKED) {
            onTelemetryChanged("FAILED", null, null)
            return@withContext EngineGenerationResult.Failure(
                message = safety.message,
                operationName = localJobId
            )
        }
        if (safety.level == RenderSafetyLevel.WARNING) {
            onProgress(4, safety.message)
        }

        // 4. Mark reference images ready locally (no cloud upload needed!).
        request.referenceImages.forEach { ref ->
            onReferenceStatusChanged(ref.id, ReferenceUploadStatus.UPLOADED, null)
        }

        onOperationStarted(localJobId)
        val videosRoot = File(appContext.filesDir, "videos").apply { mkdirs() }
        val ownerFolder = request.ownerId.trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(48)
        val targetDir = if (ownerFolder.isNotBlank()) {
            File(videosRoot, ownerFolder).apply { mkdirs() }
        } else {
            videosRoot
        }
        val outputFile = File(targetDir, "lufash_${localJobId}.mp4")

        try {
            val savedFile = LocalVideoEncoder.encodeFromSourceImages(
                context = appContext,
                request = request,
                sourceUris = sourceUris,
                outputFile = outputFile,
                shouldThrottleInitially = safety.shouldThrottle,
                jobId = localJobId,
                onProgress = { encodeProgress ->
                    onEstimatedSecondsChanged(encodeProgress.estimatedRemainingSeconds)
                    onTelemetryChanged(
                        encodeProgress.stage,
                        encodeProgress.progressPercent,
                        encodeProgress.estimatedRemainingSeconds
                    )
                    onProgress(encodeProgress.progressPercent, encodeProgress.message)
                }
            )

            EngineGenerationResult.Success(
                localVideoFile = savedFile,
                remoteVideoUrl = "",
                operationName = localJobId
            )
        } catch (ce: CancellationException) {
            if (outputFile.exists()) outputFile.delete()
            throw ce
        } catch (e: OutOfMemoryError) {
            if (outputFile.exists()) outputFile.delete()
            Log.e(TAG, "OutOfMemoryError during on-device render", e)
            onTelemetryChanged("FAILED", null, null)
            EngineGenerationResult.Failure(
                message = "Not enough memory to render at ${request.resolution.label}. Switch to 480p or close background apps and retry.",
                operationName = localJobId
            )
        } catch (e: Exception) {
            if (outputFile.exists()) outputFile.delete()
            Log.e(TAG, "On-device render failed", e)
            onTelemetryChanged("FAILED", null, null)
            EngineGenerationResult.Failure(
                message = e.localizedMessage ?: "On-device MP4 encoding failed.",
                operationName = localJobId
            )
        }
    }

    internal fun collectSourceImageUris(request: VideoGenerationRequest): List<String> = when (request.mode) {
        GenerationMode.IMAGE_TO_VIDEO -> listOfNotNull(request.firstFrameUri?.takeIf { it.isNotBlank() })
        GenerationMode.FIRST_LAST_FRAME -> listOfNotNull(
            request.firstFrameUri?.takeIf { it.isNotBlank() },
            request.lastFrameUri?.takeIf { it.isNotBlank() }
        )
        GenerationMode.REFERENCE_TO_VIDEO,
        GenerationMode.CHARACTER_REFERENCE -> request.referenceImages.mapNotNull {
            it.uriString.takeIf { u -> u.isNotBlank() }
        }
        GenerationMode.TEXT_TO_VIDEO -> emptyList()
    }

    companion object {
        const val ENGINE_ID = "lufash_on_device"
        const val MAX_REFERENCE_IMAGES = 5
        private const val TAG = "LufashOnDeviceEngine"
    }
}
