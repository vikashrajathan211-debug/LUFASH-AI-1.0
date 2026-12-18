package com.example.data.ai

import android.util.Log
import com.example.data.model.GenerationMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class EnhancedPromptResult(
    val title: String,
    val enhancedPrompt: String,
    val negativePrompt: String
)

class PromptDirectorRepository {

    private val promptSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 2-5 word cinematic title for the video project"),
            "enhancedPrompt" to Schema.string(
                description = "Detailed, production-grade AI video prompt incorporating camera motion, subject action, environment, lighting, and lens atmosphere"
            ),
            "negativePrompt" to Schema.string(
                description = "Concise comma-separated list of visual artifacts to exclude"
            )
        )
    )

    private fun directorConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = promptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = directorConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = directorConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary director model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary director model hit transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun enhancePrompt(
        rawPrompt: String,
        mode: GenerationMode,
        cameraMovement: String,
        characterMovement: String,
        lightingStyle: String,
        existingNegative: String
    ): Result<EnhancedPromptResult> {
        return try {
            val instruction = buildString {
                appendLine("You are an elite Hollywood AI film director crafting a prompt for ${mode.title}.")
                appendLine("User concept: ${rawPrompt.ifBlank { "A dramatic cinematic scene" }}")
                if (cameraMovement.isNotBlank()) appendLine("Camera movement: $cameraMovement")
                if (characterMovement.isNotBlank()) appendLine("Character action: $characterMovement")
                if (lightingStyle.isNotBlank()) appendLine("Environment & lighting: $lightingStyle")
                if (existingNegative.isNotBlank()) appendLine("Existing negative prompt: $existingNegative")
                appendLine("Keep enhancedPrompt vivid, concrete, under 900 characters, and tailored for ${mode.title}.")
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(instruction).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI Director returned an empty response."))
            }

            val json = JSONObject(jsonString)
            Result.success(
                EnhancedPromptResult(
                    title = json.optString("title", "Untitled Scene").take(120),
                    enhancedPrompt = json.optString("enhancedPrompt", rawPrompt).take(1900),
                    negativePrompt = json.optString("negativePrompt", existingNegative).take(500)
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Prompt enhancement timed out", e)
            Result.failure(Exception("AI Director timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Prompt enhancement failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "PromptDirectorRepo"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
