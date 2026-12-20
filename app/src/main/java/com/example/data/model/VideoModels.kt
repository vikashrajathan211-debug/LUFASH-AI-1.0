package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GenerationMode(
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val badge: String,
    val supportsFirstFrame: Boolean,
    val requiresFirstFrame: Boolean,
    val supportsLastFrame: Boolean,
    val requiresLastFrame: Boolean,
    val supportsReferenceImages: Boolean,
    val requiresReferenceImages: Boolean
) {
    TEXT_TO_VIDEO(
        title = "Text to Video",
        shortTitle = "Text",
        subtitle = "Direct cinematic scenes purely from descriptive language",
        badge = "PROMPT",
        supportsFirstFrame = false,
        requiresFirstFrame = false,
        supportsLastFrame = false,
        requiresLastFrame = false,
        supportsReferenceImages = false,
        requiresReferenceImages = false
    ),
    IMAGE_TO_VIDEO(
        title = "Image to Video",
        shortTitle = "Image",
        subtitle = "Animate a starting frame with realistic camera and subject motion",
        badge = "ANIMATE",
        supportsFirstFrame = true,
        requiresFirstFrame = true,
        supportsLastFrame = false,
        requiresLastFrame = false,
        supportsReferenceImages = false,
        requiresReferenceImages = false
    ),
    REFERENCE_TO_VIDEO(
        title = "Omni Reference",
        shortTitle = "Omni Reference",
        subtitle = "Combine multiple reference images to guide subjects, props, and style",
        badge = "OMNI",
        supportsFirstFrame = false,
        requiresFirstFrame = false,
        supportsLastFrame = false,
        requiresLastFrame = false,
        supportsReferenceImages = true,
        requiresReferenceImages = true
    ),
    FIRST_LAST_FRAME(
        title = "First Frame / Last Frame",
        shortTitle = "First / Last Frame",
        subtitle = "Interpolate a seamless shot between starting and ending frames",
        badge = "KEYFRAMES",
        supportsFirstFrame = true,
        requiresFirstFrame = true,
        supportsLastFrame = true,
        requiresLastFrame = true,
        supportsReferenceImages = false,
        requiresReferenceImages = false
    ),
    CHARACTER_REFERENCE(
        title = "Character Reference",
        shortTitle = "Character Reference",
        subtitle = "Preserve subject identity, wardrobe, and likeness across scenes",
        badge = "IDENTITY",
        supportsFirstFrame = false,
        requiresFirstFrame = false,
        supportsLastFrame = false,
        requiresLastFrame = false,
        supportsReferenceImages = true,
        requiresReferenceImages = true
    );

    companion object {
        fun safeValueOf(raw: String?): GenerationMode =
            entries.firstOrNull { it.name == raw } ?: TEXT_TO_VIDEO
    }
}

enum class VideoAspectRatio(val label: String, val ratioFloat: Float) {
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f);

    companion object {
        fun safeFromLabel(raw: String?): VideoAspectRatio =
            entries.firstOrNull { it.label == raw } ?: RATIO_16_9
    }
}

enum class VideoResolution(val label: String, val subtitle: String) {
    RES_480P("480p", "Standard"),
    RES_720P("720p", "Fast HD"),
    RES_1080P("1080p", "Full HD Master"),
    RES_4K("4k", "Cinema 4K");

    companion object {
        fun safeFromLabel(raw: String?): VideoResolution =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) } ?: RES_720P
    }
}

enum class VideoQuality(val label: String, val description: String) {
    STANDARD("Standard", "Balanced render speed"),
    CINEMATIC("Cinematic", "Enhanced motion & lighting"),
    ULTRA("Ultra", "Maximum temporal fidelity");

    companion object {
        fun safeValueOf(raw: String?): VideoQuality =
            entries.firstOrNull { it.name == raw } ?: CINEMATIC
    }
}

enum class JobStatus(val displayLabel: String) {
    WAITING("Waiting"),
    QUEUED("Waiting"),
    PROCESSING("Processing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun safeValueOf(raw: String?): JobStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: WAITING
    }
}

enum class ReferenceRole(val label: String, val apiType: String) {
    CHARACTER("Character", "asset"),
    ASSET("Prop / Asset", "asset"),
    STYLE("Style / Scene", "style")
}

enum class ReferenceUploadStatus {
    IDLE,
    UPLOADING,
    UPLOADED,
    FAILED
}

data class ReferenceImageItem(
    val id: String,
    val uriString: String,
    val role: ReferenceRole = ReferenceRole.ASSET,
    val uploadStatus: ReferenceUploadStatus = ReferenceUploadStatus.IDLE,
    val uploadError: String? = null
)

data class ModeDraftState(
    val prompt: String = "",
    val firstFrameUri: String? = null,
    val lastFrameUri: String? = null,
    val referenceImages: List<ReferenceImageItem> = emptyList()
)

enum class CinemaLens(
    val mm: String,
    val label: String,
    val description: String,
    val fovDegrees: Float
) {
    MM_14("14", "14mm", "Ultra-wide — vast landscapes, tight interiors", 114f),
    MM_24("24", "24mm", "Wide — establishing shots with subject", 84f),
    MM_35("35", "35mm", "Director's lens — natural, most scenes", 63f),
    MM_50("50", "50mm", "Standard — sees like the human eye", 46f),
    MM_85("85", "85mm", "Portrait — close-ups, soft bokeh", 28f),
    MM_135("135", "135mm", "Telephoto — distant, compressed look", 18f);

    companion object {
        val SUPPORTED_MM: Set<String> = entries.map { it.mm }.toSet()

        fun safeFromMm(raw: String?): CinemaLens =
            entries.firstOrNull { it.mm == raw?.trim() } ?: MM_35
    }
}

data class MediaQualityReport(
    val validMp4: Boolean = false,
    val actualDurationSeconds: Double? = null,
    val requestedDurationSeconds: Int? = null,
    val durationMatches: Boolean? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Double? = null,
    val hasAudio: Boolean? = null,
    val temporalMotionScore: Double? = null,
    val likelyStaticOrZoomOnly: Boolean? = null,
    val verificationMethod: String = "mediametadataretriever",
    val warnings: List<String> = emptyList()
)

data class VideoGenerationRequest(
    val mode: GenerationMode,
    val prompt: String,
    val originalPrompt: String = prompt,
    val enhancedPrompt: String? = null,
    val negativePrompt: String,
    val cameraMovement: String,
    val characterMovement: String,
    val environmentalMotion: String = "",
    val lightingStyle: String,
    val durationSeconds: Int,
    val aspectRatio: VideoAspectRatio,
    val resolution: VideoResolution,
    val quality: VideoQuality,
    val firstFrameUri: String?,
    val lastFrameUri: String?,
    val referenceImages: List<ReferenceImageItem>,
    val engineId: String,
    val cinemaMode: Boolean = false,
    val lensMm: String? = null,
    val cameraProfileId: String? = null,
    val lensProfileId: String? = null,
    val apertureLook: String = "",
    val focusBehavior: String = "",
    val framingComposition: String = "",
    val generateAudio: Boolean = true,
    val characterLock: Boolean = mode == GenerationMode.CHARACTER_REFERENCE,
    val ownerId: String = "",
    val experimentalOverride: Boolean = false
)

sealed interface SessionMode {
    data object Loading : SessionMode
    data object Unauthenticated : SessionMode
    data class Guest(val guestId: String = "") : SessionMode
    data class Authenticated(
        val uid: String,
        val displayName: String,
        val email: String,
        val photoUrl: String?,
        val phoneNumber: String = "",
        val isAdmin: Boolean = false,
        val adminName: String = "",
        val authMethod: String = ""
    ) : SessionMode
}

@Keep
@IgnoreExtraProperties
data class VideoCreation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val negativePrompt: String = "",
    val mode: String = GenerationMode.TEXT_TO_VIDEO.name,
    val durationSeconds: Long = 8L,
    val aspectRatio: String = VideoAspectRatio.RATIO_16_9.label,
    val resolution: String = VideoResolution.RES_720P.label,
    val quality: String = VideoQuality.CINEMATIC.name,
    val engineName: String = "Lufash 1.0",
    val videoUrl: String = "",
    val localFileName: String = "",
    val thumbnailUrl: String = "",
    val cameraMovement: String = "",
    val lightingStyle: String = "",
    val providerTaskId: String = "",
    val verifiedDurationSeconds: Double? = null,
    val verifiedDurationMatches: Boolean? = null,
    val verifiedWidth: Int? = null,
    val verifiedHeight: Int? = null,
    val verifiedFps: Double? = null,
    val verifiedHasAudio: Boolean? = null,
    val temporalMotionScore: Double? = null,
    val likelyStaticOrZoomOnly: Boolean? = null,
    val qualityWarnings: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "title" to title.take(120),
        "prompt" to prompt.take(2000),
        "negativePrompt" to negativePrompt.take(600),
        "mode" to mode,
        "durationSeconds" to durationSeconds.toInt(),
        "aspectRatio" to aspectRatio,
        "resolution" to resolution,
        "quality" to quality,
        "engineName" to engineName.take(60),
        "videoUrl" to videoUrl.take(1500),
        "localFileName" to localFileName.take(200),
        "thumbnailUrl" to thumbnailUrl.take(1500),
        "cameraMovement" to cameraMovement.take(120),
        "lightingStyle" to lightingStyle.take(120),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class VideoGenerationJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = GenerationMode.TEXT_TO_VIDEO.name,
    val prompt: String = "",
    val durationSeconds: Long = 8L,
    val aspectRatio: String = VideoAspectRatio.RATIO_16_9.label,
    val resolution: String = VideoResolution.RES_720P.label,
    val quality: String = VideoQuality.CINEMATIC.name,
    val engineName: String = "Lufash 1.0",
    val status: String = JobStatus.QUEUED.name,
    val progress: Long = 0L,
    val operationName: String = "",
    val videoUrl: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "mode" to mode,
        "prompt" to prompt.take(2000),
        "durationSeconds" to durationSeconds.toInt(),
        "aspectRatio" to aspectRatio,
        "resolution" to resolution,
        "quality" to quality,
        "engineName" to engineName.take(60),
        "status" to status,
        "progress" to progress.toInt().coerceIn(0, 100),
        "operationName" to operationName.take(300),
        "videoUrl" to videoUrl.take(1500),
        "errorMessage" to errorMessage.take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
