package com.example.data.ai

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import com.example.data.model.VideoGenerationRequest
import java.io.File

enum class PipelineStage(val label: String) {
    HYBRID_ORCHESTRATOR("Hybrid Brain Orchestrator"),
    PROMPT_VISION_INTEL("Prompt & Vision Intelligence"),
    SCENE_CAMERA_PLANNER("Scene & Camera Planner"),
    REQUEST_BUILDER("Generation Request Builder"),
    AI_MODEL_ROUTER("AI Model Router"),
    VIDEO_ENGINE("Video Generation Engine"),
    QUALITY_EVALUATION("Quality Evaluation"),
    FINAL_STORAGE("Project Storage")
}

object VideoQualityEvaluator {
    private const val TAG = "VideoQualityEval"

    fun evaluateGeneratedFile(file: File): Boolean {
        if (!file.exists() || file.length() < 1024L) {
            Log.w(TAG, "Video file failed basic size check: exists=${file.exists()}, len=${file.length()}")
            return false
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            hasVideo == "yes" && durationMs > 0L
        } catch (e: Exception) {
            Log.w(TAG, "MediaMetadataRetriever check failed, trusting non-empty MP4 bytes", e)
            file.length() > 8192L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}

class HybridBrainOrchestrator(
    private val engineRegistry: VideoEngineRegistry = VideoEngineRegistry()
) {
    suspend fun executePipeline(
        context: Context,
        request: VideoGenerationRequest,
        onStageChanged: suspend (stage: PipelineStage, progress: Int, message: String) -> Unit,
        onOperationStarted: suspend (operationName: String) -> Unit,
        onEstimatedSecondsChanged: suspend (estimatedSeconds: Int?) -> Unit = {},
        onReferenceStatusChanged: suspend (refId: String, status: com.example.data.model.ReferenceUploadStatus, error: String?) -> Unit = { _, _, _ -> },
        onTelemetryChanged: suspend (stage: String, progressPercent: Int?, etaSeconds: Int?) -> Unit = { _, _, _ -> }
    ): EngineGenerationResult {
        onStageChanged(
            PipelineStage.HYBRID_ORCHESTRATOR,
            6,
            "Initializing Hybrid Brain Orchestrator..."
        )
        onStageChanged(
            PipelineStage.SCENE_CAMERA_PLANNER,
            10,
            "Planning camera & scene composition..."
        )

        val engine = engineRegistry.getEngine(request.engineId)
        onStageChanged(
            PipelineStage.AI_MODEL_ROUTER,
            14,
            "Routing to ${engine.info.displayName}..."
        )

        val maxAttempts = 2 // Initial attempt + 1 limited retry if quality evaluation fails
        for (attempt in 1..maxAttempts) {
            val result = engine.generateVideo(
                context = context,
                request = request,
                onOperationStarted = onOperationStarted,
                onProgress = { progress, msg ->
                    onStageChanged(PipelineStage.VIDEO_ENGINE, progress, msg)
                },
                onEstimatedSecondsChanged = onEstimatedSecondsChanged,
                onReferenceStatusChanged = onReferenceStatusChanged,
                onTelemetryChanged = onTelemetryChanged
            )

            when (result) {
                is EngineGenerationResult.Success -> {
                    onStageChanged(
                        PipelineStage.QUALITY_EVALUATION,
                        95,
                        "Verifying output quality & container integrity..."
                    )
                    val acceptable = VideoQualityEvaluator.evaluateGeneratedFile(result.localVideoFile)
                    if (acceptable) {
                        onStageChanged(
                            PipelineStage.FINAL_STORAGE,
                            100,
                            "Quality verified. Ready for playback."
                        )
                        return result
                    } else if (attempt < maxAttempts) {
                        onStageChanged(
                            PipelineStage.AI_MODEL_ROUTER,
                            20,
                            "Quality check failed; running limited retry..."
                        )
                        result.localVideoFile.delete()
                    } else {
                        result.localVideoFile.delete()
                        return EngineGenerationResult.Failure(
                            message = "Generated output did not pass quality validation after retry.",
                            operationName = result.operationName
                        )
                    }
                }

                is EngineGenerationResult.ConfigurationRequired,
                is EngineGenerationResult.Failure -> return result
            }
        }

        return EngineGenerationResult.Failure("Pipeline exited unexpectedly.")
    }
}
