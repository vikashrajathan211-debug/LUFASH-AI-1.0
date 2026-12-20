package com.example.data.ai

import com.example.data.model.GenerationMode
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution

/**
 * Capability specification for the EXACT TWO LUFASH AI 1.0.0 engines:
 * 1. LUFASH 1.0.0 — SERVER (`lufash_server`)
 * 2. LUFASH 1.0.0 — MOBILE DEVICE (`lufash_mobile`)
 *
 * Third-party video providers, external API keys, pricing, credits,
 * subscriptions, and billing are intentionally excluded.
 */
data class VerifiedVideoModelSpec(
    val id: String,
    val provider: String,
    val displayName: String,
    val shortName: String,
    val description: String,
    val officialDocsUrl: String = "",
    val requiredEnvKeys: List<String> = emptyList(),
    val supportedModes: Set<GenerationMode>,
    val supportedDurations: List<Int>,
    val defaultDuration: Int,
    val supportedResolutions: List<VideoResolution>,
    val supportedAspectRatios: List<VideoAspectRatio>,
    val fps: Int,
    val maxReferenceImages: Int,
    val supportsFirstLastFrame: Boolean,
    val supportsNativeAudio: Boolean,
    val supportsLipSync: Boolean,
    val supportsCharacterConsistency: Boolean,
    val supportsCameraControl: Boolean,
    val supportsEnvironmentalMotion: Boolean,
    val supportsCancel: Boolean,
    val supportsProgressPercent: Boolean,
    val isOnDevice: Boolean = false,
    val limitations: List<String> = emptyList()
) {
    fun supportsDuration(seconds: Int): Boolean = seconds in supportedDurations
    fun supportsAspectRatio(ratio: VideoAspectRatio): Boolean = ratio in supportedAspectRatios
    fun supportsResolution(resolution: VideoResolution): Boolean = resolution in supportedResolutions
    fun supportsMode(mode: GenerationMode): Boolean = mode in supportedModes

    fun validateRequest(
        mode: GenerationMode,
        durationSeconds: Int,
        aspectRatio: VideoAspectRatio,
        resolution: VideoResolution,
        referenceCount: Int
    ): String? {
        if (!supportsMode(mode)) {
            return "$shortName does not support ${mode.title}."
        }
        if (!supportsDuration(durationSeconds)) {
            return "$shortName strictly supports ${supportedDurations.joinToString(", ") { "${it}s" }} clips (requested ${durationSeconds}s). Never padded, slowed, or truncated silently."
        }
        if (!supportsAspectRatio(aspectRatio)) {
            return "$shortName does not support ${aspectRatio.label}. Supported: ${supportedAspectRatios.joinToString(", ") { it.label }}."
        }
        if (!supportsResolution(resolution)) {
            return "$shortName does not support ${resolution.label}. Supported: ${supportedResolutions.joinToString(", ") { it.label }}."
        }
        if ((mode == GenerationMode.REFERENCE_TO_VIDEO || mode == GenerationMode.CHARACTER_REFERENCE) &&
            referenceCount > maxReferenceImages
        ) {
            return "$shortName supports up to $maxReferenceImages reference image(s)."
        }
        return null
    }
}

object MotionAndOpticsPresets {
    val SUBJECT_MOTIONS: List<String> = listOf(
        "Natural walking with full body mechanics",
        "Running with believable weight and momentum",
        "Turning head and looking around naturally",
        "Natural blinking and subtle eye movement",
        "Smiling, laughing with expressive facial motion",
        "Talking with natural synchronized lip movement",
        "Coordinated action choreography",
        "Expressive hand and finger gestures",
        "Clothing and hair reacting to physics and wind"
    )

    val ENVIRONMENTAL_MOTIONS: List<String> = listOf(
        "Trees and leaves swaying in wind",
        "Rain falling and splashing off surfaces",
        "Smoke, mist, and dust drifting naturally",
        "Water flowing with ripples and waves",
        "Fire, embers, and sparks rising naturally",
        "Clouds moving across the sky",
        "Moving background vehicles and ambient life"
    )

    val CAMERA_MOVEMENTS: List<String> = listOf(
        "Locked-off tripod shot",
        "Slow dolly in",
        "Slow dolly out",
        "Smooth lateral tracking shot",
        "Gentle pan and tilt",
        "Cinematic crane rise",
        "Smooth orbit shot around subject",
        "Natural handheld cinema movement",
        "Aerial drone sweep"
    )

    val APERTURE_LOOKS: List<String> = listOf(
        "T1.4 ultra-shallow depth of field",
        "T2.0 shallow cinematic bokeh",
        "T2.8 balanced subject separation",
        "T4.0 crisp medium depth",
        "T8.0 deep focus sharpness"
    )

    val FOCUS_BEHAVIORS: List<String> = listOf(
        "Locked focus on subject",
        "Smooth rack focus foreground to subject",
        "Smooth rack focus subject to background",
        "Continuous tracking autofocus feel",
        "Deep hyperfocal focus"
    )

    val FRAMING_PRESETS: List<String> = listOf(
        "Extreme close-up",
        "Close-up portrait",
        "Medium shot",
        "Wide establishing shot",
        "Low-angle heroic framing",
        "Over-the-shoulder",
        "Symmetrical center framing",
        "Rule of thirds cinematic balance"
    )

    val ALL_DURATION_CHOICES: List<Int> = listOf(5, 6, 8, 10)
}

object VideoModelRegistry {
    const val ENGINE_SERVER_ID = "lufash_server"
    const val ENGINE_MOBILE_ID = "lufash_mobile"

    val MODELS: List<VerifiedVideoModelSpec> = listOf(
        VerifiedVideoModelSpec(
            id = ENGINE_SERVER_ID,
            provider = "lufash_server",
            displayName = "LUFASH 1.0.0 — SERVER",
            shortName = "SERVER",
            description = "Generates real AI videos on your own connected self-hosted Lufash AI server. No third-party providers or external accounts.",
            requiredEnvKeys = listOf("GPU_SERVER_URL"),
            supportedModes = setOf(
                GenerationMode.TEXT_TO_VIDEO,
                GenerationMode.IMAGE_TO_VIDEO,
                GenerationMode.FIRST_LAST_FRAME,
                GenerationMode.REFERENCE_TO_VIDEO,
                GenerationMode.CHARACTER_REFERENCE
            ),
            supportedDurations = listOf(5, 6, 8, 10),
            defaultDuration = 5,
            supportedResolutions = listOf(
                VideoResolution.RES_480P,
                VideoResolution.RES_720P,
                VideoResolution.RES_1080P
            ),
            supportedAspectRatios = listOf(
                VideoAspectRatio.RATIO_16_9,
                VideoAspectRatio.RATIO_9_16,
                VideoAspectRatio.RATIO_1_1
            ),
            fps = 24,
            maxReferenceImages = 5,
            supportsFirstLastFrame = true,
            supportsNativeAudio = false,
            supportsLipSync = false,
            supportsCharacterConsistency = true,
            supportsCameraControl = true,
            supportsEnvironmentalMotion = true,
            supportsCancel = true,
            supportsProgressPercent = true,
            isOnDevice = false,
            limitations = listOf(
                "Requires a deployed self-hosted Lufash AI server URL.",
                "Shows SERVER OFFLINE when unreachable; never generates fake video."
            )
        ),
        VerifiedVideoModelSpec(
            id = ENGINE_MOBILE_ID,
            provider = "lufash_mobile",
            displayName = "LUFASH 1.0.0 — MOBILE DEVICE",
            shortName = "MOBILE DEVICE",
            description = "Runs directly on your smartphone hardware with zero cloud server and zero external providers. Checks real device capability before allowing local inference.",
            requiredEnvKeys = emptyList(),
            supportedModes = setOf(
                GenerationMode.TEXT_TO_VIDEO,
                GenerationMode.IMAGE_TO_VIDEO
            ),
            supportedDurations = listOf(5, 6),
            defaultDuration = 5,
            supportedResolutions = listOf(VideoResolution.RES_480P),
            supportedAspectRatios = listOf(
                VideoAspectRatio.RATIO_16_9,
                VideoAspectRatio.RATIO_9_16,
                VideoAspectRatio.RATIO_1_1
            ),
            fps = 24,
            maxReferenceImages = 0,
            supportsFirstLastFrame = false,
            supportsNativeAudio = false,
            supportsLipSync = false,
            supportsCharacterConsistency = false,
            supportsCameraControl = false,
            supportsEnvironmentalMotion = false,
            supportsCancel = true,
            supportsProgressPercent = false,
            isOnDevice = true,
            limitations = listOf(
                "Requires a compatible native generative video runtime and downloaded quantized model weights.",
                "Never uses zoom animations, slideshows, or a hidden cloud fallback."
            )
        )
    )

    val DEFAULT_MODEL_ID: String = ENGINE_SERVER_ID

    fun findModel(idOrName: String?): VerifiedVideoModelSpec? {
        val raw = idOrName?.trim()?.lowercase().orEmpty()
        if (raw.isEmpty()) return null
        return when (raw) {
            ENGINE_SERVER_ID, "lufash_1_0", "lufash 1.0", "lufash 1.0.0 — server", "lufash 1.0.0 - server" ->
                MODELS[0]
            ENGINE_MOBILE_ID, "lufash_on_device", "lufash 1.0.0 — mobile device", "lufash 1.0.0 - mobile device" ->
                MODELS[1]
            else -> null
        }
    }
}
