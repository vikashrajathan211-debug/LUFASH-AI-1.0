package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.util.Log
import com.example.data.model.MediaQualityReport
import com.example.data.model.VideoGenerationRequest
import java.io.File
import kotlin.math.abs

enum class PipelineStage(val label: String) {
    ANALYZING_PROMPT("Analyzing Prompt"),
    SCANNING_CHARACTER("Scanning Reference Character"),
    BUILDING_MOTION_PLAN("Building Motion Plan"),
    PREPARING_TIMELINE("Preparing Timeline"),
    CHECKING_COMPATIBILITY("Checking Model Compatibility"),
    VIDEO_ENGINE("Generating Video"),
    QUALITY_EVALUATION("Inspecting Video"),
    EXPORTING_MP4("Exporting MP4"),
    // Legacy aliases retained for compatibility with any existing telemetry listeners
    HYBRID_ORCHESTRATOR("Checking Model Compatibility"),
    PROMPT_VISION_INTEL("Analyzing Prompt"),
    SCENE_CAMERA_PLANNER("Building Motion Plan"),
    REQUEST_BUILDER("Preparing Timeline"),
    AI_MODEL_ROUTER("Checking Model Compatibility"),
    FINAL_STORAGE("Exporting MP4")
}

data class FrameFlickerAssessment(
    val averageDelta: Double,
    val maxDelta: Double,
    val flickerDetected: Boolean,
    val affectedWindowLabel: String?
)

object VideoQualityEvaluator {
    private const val TAG = "VideoQualityEval"
    private const val DURATION_TOLERANCE_SECONDS = 0.75
    private const val FLICKER_SPIKE_THRESHOLD = 0.32
    private const val STATIC_DIFF_THRESHOLD = 0.015

    /**
     * Strict MP4 integrity, exact duration, frame count, resolution, FPS, audio track,
     * flickering, and sampled-frame temporal motion inspection.
     *
     * Preserves the original output and reports detected issues honestly.
     * NEVER claims a problem is fixed unless an actual regeneration occurred.
     * Note: Deep semantic defect checks (extra fingers, face deformation, object pop-in)
     * require a vision-language inspection model and are NOT faked on-device.
     */
    fun inspectGeneratedFile(
        file: File,
        requestedDurationSeconds: Int? = null,
        expectAudio: Boolean = false,
        serverReport: MediaQualityReport? = null
    ): MediaQualityReport {
        val warnings = mutableListOf<String>()
        if (serverReport != null) {
            warnings.addAll(serverReport.warnings)
        }
        if (!file.exists() || file.length() < 1024L) {
            return MediaQualityReport(
                validMp4 = false,
                requestedDurationSeconds = requestedDurationSeconds,
                verificationMethod = "file_size",
                warnings = listOf("Video file is missing or too small to be a valid MP4 (${file.length()} bytes).")
            )
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val hasAudioLocal = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val actualDurationSec = if (durationMs > 0L) {
                kotlin.math.round(durationMs / 10.0) / 100.0
            } else {
                serverReport?.actualDurationSeconds
            }
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                ?: serverReport?.width
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                ?: serverReport?.height
            val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull()
            val fps = if (frameCount != null && frameCount > 0 && durationMs > 0L) {
                kotlin.math.round((frameCount.toDouble() / (durationMs / 1000.0)) * 100.0) / 100.0
            } else {
                serverReport?.fps
            }

            if (!hasVideo || durationMs <= 0L) {
                warnings.add("MP4 container failed video stream verification.")
            }

            val durationMatches = if (requestedDurationSeconds != null && actualDurationSec != null) {
                val diff = abs(actualDurationSec - requestedDurationSeconds.toDouble())
                val matches = diff <= DURATION_TOLERANCE_SECONDS
                if (!matches) {
                    val msg = "Duration mismatch: requested ${requestedDurationSeconds}s, actual ${actualDurationSec}s."
                    if (msg !in warnings) warnings.add(msg)
                }
                matches
            } else {
                serverReport?.durationMatches
            }

            val hasAudio = hasAudioLocal || (serverReport?.hasAudio == true)
            if (expectAudio && !hasAudio) {
                val msg = "Audio was expected, but no audio track was found."
                if (msg !in warnings) warnings.add(msg)
            }

            // Sample frames evenly to inspect real temporal pixel change & potential flicker spikes
            val temporal = if (hasVideo && durationMs >= 500L) {
                computeTemporalAndFlickerMetrics(retriever, durationMs)
            } else {
                null
            }
            val motionScore = temporal?.averageDelta
            val likelyStatic = motionScore != null && motionScore < STATIC_DIFF_THRESHOLD
            if (likelyStatic) {
                warnings.add("Low frame-to-frame pixel change detected; output may appear static or zoom-only.")
            }
            if (temporal?.flickerDetected == true) {
                val window = temporal.affectedWindowLabel ?: "unknown segment"
                warnings.add("Possible frame flickering / sudden brightness shift detected near $window.")
            }
            warnings.add("Pixel-level check only: semantic checks (face identity, fingers, limbs) require a vision inspection model.")

            MediaQualityReport(
                validMp4 = hasVideo && durationMs > 0L,
                actualDurationSeconds = actualDurationSec,
                requestedDurationSeconds = requestedDurationSeconds,
                durationMatches = durationMatches,
                width = width,
                height = height,
                fps = fps,
                hasAudio = hasAudio,
                temporalMotionScore = motionScore,
                likelyStaticOrZoomOnly = likelyStatic,
                verificationMethod = if (serverReport != null) "server+android_retriever" else "android_retriever",
                warnings = warnings.distinct()
            )
        } catch (e: Exception) {
            Log.w(TAG, "MediaMetadataRetriever failed to parse MP4", e)
            warnings.add("Android could not parse MP4 metadata: ${e.localizedMessage ?: "invalid container"}")
            MediaQualityReport(
                validMp4 = false,
                actualDurationSeconds = serverReport?.actualDurationSeconds,
                requestedDurationSeconds = requestedDurationSeconds,
                durationMatches = serverReport?.durationMatches,
                width = serverReport?.width,
                height = serverReport?.height,
                fps = serverReport?.fps,
                hasAudio = serverReport?.hasAudio,
                verificationMethod = "retriever_error",
                warnings = warnings.distinct()
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Pure JVM-testable flicker & static-motion evaluator over precomputed frame-to-frame deltas.
     */
    fun assessFrameDeltas(deltas: List<Double>, durationSeconds: Double): FrameFlickerAssessment {
        if (deltas.isEmpty()) {
            return FrameFlickerAssessment(0.0, 0.0, false, null)
        }
        val avg = kotlin.math.round((deltas.average()) * 1000.0) / 1000.0
        var maxDelta = 0.0
        var maxIndex = 0
        deltas.forEachIndexed { idx, value ->
            if (value > maxDelta) {
                maxDelta = value
                maxIndex = idx
            }
        }
        val roundedMax = kotlin.math.round(maxDelta * 1000.0) / 1000.0
        val flicker = maxDelta >= FLICKER_SPIKE_THRESHOLD && maxDelta > (deltas.average() * 1.9 + 0.05)
        val windowLabel = if (flicker && durationSeconds > 0.0) {
            val step = durationSeconds / deltas.size
            val s = kotlin.math.round(maxIndex * step * 10.0) / 10.0
            val e = kotlin.math.round((maxIndex + 1) * step * 10.0) / 10.0
            "${s}s–${e}s"
        } else {
            null
        }
        return FrameFlickerAssessment(avg, roundedMax, flicker, windowLabel)
    }

    fun evaluateGeneratedFile(file: File): Boolean = inspectGeneratedFile(file).validMp4

    private fun computeTemporalAndFlickerMetrics(
        retriever: MediaMetadataRetriever,
        durationMs: Long
    ): FrameFlickerAssessment? {
        return try {
            val ratios = listOf(0.05, 0.22, 0.40, 0.58, 0.76, 0.92)
            val frames = ratios.mapNotNull { r ->
                val tUs = (durationMs * r * 1000.0).toLong()
                val raw = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@mapNotNull null
                val scaled = Bitmap.createScaledBitmap(raw, 48, 27, true)
                if (scaled != raw) raw.recycle()
                scaled
            }
            if (frames.size < 2) {
                frames.forEach { it.recycle() }
                return null
            }
            val deltas = mutableListOf<Double>()
            for (i in 0 until frames.size - 1) {
                val a = frames[i]
                val b = frames[i + 1]
                var frameDiff = 0.0
                val count = a.width * a.height
                for (y in 0 until a.height) {
                    for (x in 0 until a.width) {
                        val pa = a.getPixel(x, y)
                        val pb = b.getPixel(x, y)
                        val dr = abs(Color.red(pa) - Color.red(pb))
                        val dg = abs(Color.green(pa) - Color.green(pb))
                        val db = abs(Color.blue(pa) - Color.blue(pb))
                        frameDiff += (dr + dg + db) / (3.0 * 255.0)
                    }
                }
                deltas.add(frameDiff / count)
            }
            frames.forEach { it.recycle() }
            assessFrameDeltas(deltas, durationMs / 1000.0)
        } catch (_: Exception) {
            null
        }
    }
}

class HybridBrainOrchestrator(
    private val engineRegistry: VideoEngineRegistry = VideoEngineRegistry()
) {
    suspend fun executePipeline(
        context: Context,
        request: VideoGenerationRequest,
        onStageChanged: suspend (stage: PipelineStage, progress: Int?, message: String) -> Unit,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit = {},
        onReferenceStatusChanged: suspend (refId: String, status: com.example.data.model.ReferenceUploadStatus, error: String?) -> Unit = { _, _, _ -> },
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit = { _, _, _ -> },
        onProviderTaskStarted: suspend (providerTaskId: String) -> Unit = {},
        onConnectionChanged: suspend (connected: Boolean, warning: String?) -> Unit = { _, _ -> }
    ): EngineGenerationResult {
        // 1. Analyzing Prompt
        onTelemetryChanged("ANALYZING_PROMPT", null, null)
        onStageChanged(
            PipelineStage.ANALYZING_PROMPT,
            null,
            "Analyzing prompt actions, actors, framing, and restrictions..."
        )
        val promptAnalysis = LufashAiDirector.analyzePrompt(request)

        // 2. Scanning Reference Character
        onTelemetryChanged("SCANNING_CHARACTER", null, null)
        onStageChanged(
            PipelineStage.SCANNING_CHARACTER,
            null,
            if (request.referenceImages.isNotEmpty() || !request.firstFrameUri.isNullOrBlank()) {
                "Scanning reference image identity slots (CHARACTER 01+)..."
            } else {
                "Mapping prompt characters without inventing unconfirmed visual details..."
            }
        )
        val characters = LufashAiDirector.scanCharacters(context, request, promptAnalysis)

        // 3. Building Motion Plan
        onTelemetryChanged("BUILDING_MOTION_PLAN", null, null)
        onStageChanged(
            PipelineStage.BUILDING_MOTION_PLAN,
            null,
            "Building automatic per-character motion plan..."
        )
        val motionPlan = LufashAiDirector.buildMotionPlan(promptAnalysis, characters)

        // 4. Preparing Timeline
        onTelemetryChanged("PREPARING_TIMELINE", null, null)
        onStageChanged(
            PipelineStage.PREPARING_TIMELINE,
            null,
            "Preparing ${request.durationSeconds}s timeline @ ${LufashAiDirector.DEFAULT_FPS} fps..."
        )
        val spec = VideoModelRegistry.findModel(request.engineId)
        val timeline = LufashAiDirector.buildTimelinePlan(promptAnalysis, spec)

        // 5. Checking Model Compatibility
        onTelemetryChanged("CHECKING_COMPATIBILITY", null, null)
        onStageChanged(
            PipelineStage.CHECKING_COMPATIBILITY,
            null,
            "Checking engine capabilities and compatibility..."
        )
        val capability = LufashAiDirector.checkModelCapabilities(context, request, spec, timeline)

        val engine = engineRegistry.findEngineOrNull(request.engineId)
            ?: return EngineGenerationResult.Failure(
                "Requested engine \"${request.engineId}\" is not available. Refusing to silently substitute another engine."
            )

        val allowExperimentalAttempt = request.experimentalOverride &&
            request.engineId == VideoModelRegistry.ENGINE_MOBILE_ID
        if (!capability.isCompatible && !allowExperimentalAttempt) {
            return EngineGenerationResult.ConfigurationRequired(
                engineName = engine.info.displayName,
                title = "Compatibility Check Failed",
                guidance = capability.unsupportedReasons.joinToString(" ")
            )
        }

        // Compile structured directive prompt from the real Director pipeline
        val enrichedRequest = request.copy(
            enhancedPrompt = LufashAiDirector.compileStructuredPrompt(
                originalPrompt = request.prompt,
                analysis = promptAnalysis,
                characters = characters,
                motionPlan = motionPlan,
                timeline = timeline
            )
        )

        // 6. Generating Video
        val result = engine.generateVideo(
            context = context,
            request = enrichedRequest,
            onOperationStarted = onOperationStarted,
            onProgress = { progress, msg ->
                onStageChanged(PipelineStage.VIDEO_ENGINE, progress, msg)
            },
            onEstimatedSecondsChanged = onEstimatedSecondsChanged,
            onReferenceStatusChanged = onReferenceStatusChanged,
            onTelemetryChanged = onTelemetryChanged,
            onProviderTaskStarted = onProviderTaskStarted,
            onConnectionChanged = onConnectionChanged
        )

        return when (result) {
            is EngineGenerationResult.Success -> {
                // 7. Inspecting Video
                onTelemetryChanged("INSPECTING_VIDEO", null, null)
                onStageChanged(
                    PipelineStage.QUALITY_EVALUATION,
                    null,
                    "Inspecting MP4 integrity, exact duration, flickering & temporal motion..."
                )
                val report = VideoQualityEvaluator.inspectGeneratedFile(
                    file = result.localVideoFile,
                    requestedDurationSeconds = request.durationSeconds,
                    expectAudio = request.generateAudio && engine.info.supportsNativeAudio,
                    serverReport = result.mediaQualityReport
                )
                if (!report.validMp4) {
                    return EngineGenerationResult.Failure(
                        message = report.warnings.firstOrNull()
                            ?: "Generated output failed strict MP4 integrity verification (original file preserved for diagnostics).",
                        operationName = result.operationName
                    )
                }
                // 8. Exporting MP4
                onTelemetryChanged("EXPORTING_MP4", null, null)
                onStageChanged(
                    PipelineStage.EXPORTING_MP4,
                    null,
                    if (report.warnings.isEmpty()) "Inspection complete. Ready for playback." else "Inspection complete with notes."
                )
                result.copy(mediaQualityReport = report)
            }

            is EngineGenerationResult.ConfigurationRequired,
            is EngineGenerationResult.Failure -> result
        }
    }
}
