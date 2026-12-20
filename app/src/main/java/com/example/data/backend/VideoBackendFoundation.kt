package com.example.data.backend

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.BuildConfig
import com.example.data.ai.EngineGenerationResult
import com.example.data.model.GenerationMode
import com.example.data.model.JobStatus
import com.example.data.model.VideoGenerationJob
import com.example.data.model.VideoGenerationRequest
import com.example.data.repository.CreationsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

data class ValidatedUploadPayload(
    val category: String,
    val mimeType: String,
    val base64Data: String,
    val originalName: String,
    val byteLength: Int = 0
)

data class BackendProviderStatus(
    val configured: Boolean,
    val label: String = "",
    val missingEnvKeys: List<String> = emptyList()
)

data class BackendHealthSnapshot(
    val ok: Boolean,
    val serverStatus: String = "SERVER OFFLINE",
    val providers: Map<String, BackendProviderStatus>,
    val availableModelIds: List<String>,
    val configuredProviderCount: Int,
    val timestamp: String
)

data class BackendModelAvailability(
    val id: String,
    val provider: String,
    val displayName: String,
    val available: Boolean,
    val missingEnvKeys: List<String>
)

data class StructuredBackendRequest(
    val modelId: String,
    val mode: String,
    val originalPrompt: String,
    val enhancedPrompt: String?,
    val negativePrompt: String = "",
    val durationSeconds: Int,
    val aspectRatio: String,
    val resolution: String,
    val generateAudio: Boolean = true,
    val firstFrameUploadId: String?,
    val lastFrameUploadId: String?,
    val referenceUploads: List<Pair<String, String>>,
    val cinemaMode: Boolean = false,
    val lensMm: String? = null,
    val cameraProfileId: String? = null,
    val lensProfileId: String? = null,
    val apertureLook: String = "",
    val focusBehavior: String = "",
    val framingComposition: String = "",
    val subjectMotion: String = "",
    val environmentalMotion: String = "",
    val cameraMovement: String = "",
    val characterLock: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("model", modelId)
        put("mode", mode)
        put("originalPrompt", originalPrompt)
        if (!enhancedPrompt.isNullOrBlank()) {
            put("enhancedPrompt", enhancedPrompt)
        }
        if (negativePrompt.isNotBlank()) {
            put("negativePrompt", negativePrompt)
        }
        put("durationSeconds", durationSeconds)
        put("aspectRatio", aspectRatio)
        put("resolution", resolution)
        put("generateAudio", generateAudio)
        if (!firstFrameUploadId.isNullOrBlank()) {
            put("firstFrameUploadId", firstFrameUploadId)
        }
        if (!lastFrameUploadId.isNullOrBlank()) {
            put("lastFrameUploadId", lastFrameUploadId)
        }
        if (referenceUploads.isNotEmpty()) {
            val refs = JSONArray()
            referenceUploads.forEach { (uploadId, role) ->
                refs.put(JSONObject().apply {
                    put("uploadId", uploadId)
                    put("role", role)
                })
            }
            put("referenceImages", refs)
        }
        if (subjectMotion.isNotBlank()) put("subjectMotion", subjectMotion)
        if (environmentalMotion.isNotBlank()) put("environmentalMotion", environmentalMotion)
        if (cameraMovement.isNotBlank()) put("cameraMovement", cameraMovement)
        put("cinemaMode", cinemaMode)
        if (cinemaMode) {
            if (!lensMm.isNullOrBlank()) put("lensMm", lensMm)
            if (!cameraProfileId.isNullOrBlank()) put("cameraProfileId", cameraProfileId)
            if (!lensProfileId.isNullOrBlank()) put("lensProfileId", lensProfileId)
            if (apertureLook.isNotBlank()) put("apertureLook", apertureLook)
            if (focusBehavior.isNotBlank()) put("focusBehavior", focusBehavior)
            if (framingComposition.isNotBlank()) put("framingComposition", framingComposition)
        }
        put("characterLock", characterLock)
    }
}

data class BackendJobSnapshot(
    val jobId: String,
    val status: JobStatus,
    val videoPath: String?,
    val errorCode: String?,
    val errorMessage: String?,
    val estimatedRemainingSeconds: Int? = null,
    val progressPercent: Int? = null,
    val stage: String? = null,
    val providerTaskId: String = "",
    val provider: String = "",
    val startedAt: String? = null,
    val completedAt: String? = null,
    val mediaVerification: com.example.data.model.MediaQualityReport? = null
)

class FileUploadManager(
    private val api: VideoGenerationApi
) {
    suspend fun validateAndUploadImage(
        context: Context,
        baseUrl: String,
        idToken: String,
        uriString: String,
        category: String
    ): String {
        val prepared = prepareValidatedUpload(context, uriString, category)
        return api.uploadImage(baseUrl, idToken, prepared)
    }

    suspend fun prepareValidatedUpload(
        context: Context,
        uriString: String,
        category: String
    ): ValidatedUploadPayload = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        val originalName = queryFileName(context, uri)
        val rawMime = resolveImageMimeType(context, uri, originalName)
        if (rawMime !in ALLOWED_MIME_TYPES) {
            throw IllegalArgumentException("Unsupported image format ($rawMime). Use JPG, JPEG, PNG, or WEBP.")
        }

        val declaredSize = queryFileSizeBytes(context, uri)
        if (declaredSize > MAX_SOURCE_BYTES) {
            throw IllegalArgumentException("Image file is too large (max 25 MB source).")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Selected image could not be decoded.")
        }

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > MAX_DIMENSION || bounds.outHeight / sampleSize > MAX_DIMENSION) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalArgumentException("Unable to read image bytes.")

        val scaled = scaleIfNeeded(bitmap)
        val out = ByteArrayOutputStream()
        val (compressFormat, outputMime, quality) = when (rawMime) {
            "image/png" -> Triple(Bitmap.CompressFormat.PNG, "image/png", 100)
            "image/webp" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                Triple(Bitmap.CompressFormat.WEBP_LOSSY, "image/webp", 88)
            } else {
                @Suppress("DEPRECATION")
                Triple(Bitmap.CompressFormat.WEBP, "image/webp", 88)
            }
            else -> Triple(Bitmap.CompressFormat.JPEG, "image/jpeg", 88)
        }
        scaled.compress(compressFormat, quality, out)
        if (scaled != bitmap) scaled.recycle()
        bitmap.recycle()

        val bytes = out.toByteArray()
        if (bytes.size > MAX_ENCODED_BYTES) {
            throw IllegalArgumentException("Processed image exceeds the 10 MB upload limit.")
        }

        ValidatedUploadPayload(
            category = category,
            mimeType = outputMime,
            base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP),
            originalName = originalName,
            byteLength = bytes.size
        )
    }

    private fun resolveImageMimeType(context: Context, uri: Uri, fileName: String): String {
        val detected = context.contentResolver.getType(uri)?.trim()?.lowercase().orEmpty()
        if (detected.isNotBlank()) return detected
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "image/jpeg"
        }
    }

    private fun queryFileSizeBytes(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun queryFileName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else "image.jpg"
            } ?: "image.jpg"
        } catch (_: Exception) {
            "image.jpg"
        }
    }

    private fun scaleIfNeeded(bitmap: Bitmap): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= MAX_DIMENSION) return bitmap
        val ratio = MAX_DIMENSION.toFloat() / maxSide.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    companion object {
        const val MAX_REFERENCE_IMAGES = 5
        const val MAX_TOTAL_UPLOAD_BYTES = 25 * 1024 * 1024
        private const val MAX_DIMENSION = 1280
        private const val MAX_SOURCE_BYTES = 25L * 1024L * 1024L
        private const val MAX_ENCODED_BYTES = 10 * 1024 * 1024
        val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
    }
}

class GenerationRequestManager {
    fun buildValidatedRequest(
        request: VideoGenerationRequest,
        firstFrameUploadId: String?,
        lastFrameUploadId: String?,
        referenceUploads: List<Pair<String, String>>
    ): StructuredBackendRequest {
        val original = request.originalPrompt.trim().ifBlank { request.prompt.trim() }
        require(original.isNotBlank()) { "Prompt is required." }

        when (request.mode) {
            GenerationMode.TEXT_TO_VIDEO -> Unit
            GenerationMode.IMAGE_TO_VIDEO -> require(!firstFrameUploadId.isNullOrBlank()) {
                "Image to Video requires an uploaded starting image."
            }
            GenerationMode.FIRST_LAST_FRAME -> require(
                !firstFrameUploadId.isNullOrBlank() && !lastFrameUploadId.isNullOrBlank()
            ) {
                "First Frame / Last Frame requires both uploaded frames."
            }
            GenerationMode.REFERENCE_TO_VIDEO,
            GenerationMode.CHARACTER_REFERENCE -> {
                require(referenceUploads.isNotEmpty()) {
                    "${request.mode.title} requires at least one uploaded reference image."
                }
                require(referenceUploads.size <= FileUploadManager.MAX_REFERENCE_IMAGES) {
                    "Maximum ${FileUploadManager.MAX_REFERENCE_IMAGES} images allowed."
                }
            }
        }

        return StructuredBackendRequest(
            modelId = request.engineId,
            mode = request.mode.name,
            originalPrompt = original,
            enhancedPrompt = request.enhancedPrompt?.trim()?.takeIf { it.isNotBlank() && it != original },
            negativePrompt = request.negativePrompt.trim(),
            durationSeconds = request.durationSeconds,
            aspectRatio = request.aspectRatio.label,
            resolution = request.resolution.label,
            generateAudio = request.generateAudio,
            firstFrameUploadId = firstFrameUploadId,
            lastFrameUploadId = lastFrameUploadId,
            referenceUploads = referenceUploads,
            cinemaMode = request.cinemaMode,
            lensMm = if (request.cinemaMode) request.lensMm else null,
            cameraProfileId = if (request.cinemaMode) request.cameraProfileId else null,
            lensProfileId = if (request.cinemaMode) request.lensProfileId else null,
            apertureLook = if (request.cinemaMode) request.apertureLook else "",
            focusBehavior = if (request.cinemaMode) request.focusBehavior else "",
            framingComposition = if (request.cinemaMode) request.framingComposition else "",
            subjectMotion = request.characterMovement.trim(),
            environmentalMotion = request.environmentalMotion.trim(),
            cameraMovement = request.cameraMovement.trim(),
            characterLock = request.characterLock
        )
    }
}

class VideoGenerationApi(
    private val client: OkHttpClient = defaultHttpClient()
) {
    val backendBaseUrl: String
        get() = ServerConfigStore.effectiveServerUrl()

    val isBackendConfigured: Boolean
        get() = backendBaseUrl.isNotEmpty()

    private fun Request.Builder.applyOptionalServerKey(): Request.Builder {
        val key = ServerConfigStore.effectiveServerAccessKey()
        if (key.isNotEmpty()) {
            addHeader("X-Lufash-Server-Key", key)
        }
        return this
    }

    suspend fun fetchHealth(baseUrl: String): BackendHealthSnapshot = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/health")
            .applyOptionalServerKey()
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            val json = JSONObject(str)
            val providersObj = json.optJSONObject("providers") ?: JSONObject()
            val providerMap = mutableMapOf<String, BackendProviderStatus>()
            val keys = providersObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val pObj = providersObj.optJSONObject(key)
                if (pObj != null) {
                    val missingArr = pObj.optJSONArray("missingEnvKeys") ?: JSONArray()
                    val missingList = buildList {
                        for (i in 0 until missingArr.length()) {
                            missingArr.optString(i)?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    providerMap[key] = BackendProviderStatus(
                        configured = pObj.optBoolean("configured", false),
                        label = pObj.optString("label", key),
                        missingEnvKeys = missingList
                    )
                }
            }
            val availableArr = json.optJSONArray("availableModelIds") ?: JSONArray()
            val availableIds = buildList {
                for (i in 0 until availableArr.length()) {
                    availableArr.optString(i)?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val serverStatus = json.optString(
                "serverStatus",
                if (availableIds.isNotEmpty()) "ONLINE" else "SERVER OFFLINE"
            )
            BackendHealthSnapshot(
                ok = json.optBoolean("ok", true),
                serverStatus = serverStatus,
                providers = providerMap,
                availableModelIds = availableIds,
                configuredProviderCount = json.optInt("configuredProviderCount", availableIds.size),
                timestamp = json.optString("timestamp", "")
            )
        }
    }

    suspend fun fetchModels(baseUrl: String): List<BackendModelAvailability> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/models")
            .applyOptionalServerKey()
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            val arr = JSONObject(str).optJSONArray("models") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val missingArr = m.optJSONArray("missingEnvKeys") ?: JSONArray()
                    val missing = buildList {
                        for (j in 0 until missingArr.length()) {
                            missingArr.optString(j)?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    add(
                        BackendModelAvailability(
                            id = m.optString("id", ""),
                            provider = m.optString("provider", ""),
                            displayName = m.optString("displayName", ""),
                            available = m.optBoolean("available", false),
                            missingEnvKeys = missing
                        )
                    )
                }
            }
        }
    }

    suspend fun cancelJob(
        baseUrl: String,
        idToken: String,
        jobId: String
    ): BackendJobSnapshot = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/videos/jobs/$jobId/cancel")
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            parseJobSnapshot(JSONObject(str))
        }
    }

    suspend fun uploadImage(
        baseUrl: String,
        idToken: String,
        payload: ValidatedUploadPayload
    ): String = withContext(Dispatchers.IO) {
        val json = JSONObject().apply {
            put("category", payload.category)
            put("mimeType", payload.mimeType)
            put("base64Data", payload.base64Data)
            put("originalName", payload.originalName)
        }
        val req = Request.Builder()
            .url("$baseUrl/api/v1/uploads")
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            JSONObject(str).optString("uploadId", "").ifBlank {
                throw IllegalStateException("Upload response missing uploadId.")
            }
        }
    }

    suspend fun submitGeneration(
        baseUrl: String,
        idToken: String,
        payload: StructuredBackendRequest
    ): BackendJobSnapshot = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/videos/generate")
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .post(payload.toJson().toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            parseJobSnapshot(JSONObject(str))
        }
    }

    suspend fun getJobStatus(
        baseUrl: String,
        idToken: String,
        jobId: String
    ): BackendJobSnapshot = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/videos/jobs/$jobId")
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            parseJobSnapshot(JSONObject(str))
        }
    }

    suspend fun retryJob(
        baseUrl: String,
        idToken: String,
        jobId: String
    ): BackendJobSnapshot = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/videos/jobs/$jobId/retry")
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            parseJobSnapshot(JSONObject(str))
        }
    }

    suspend fun listHistory(
        baseUrl: String,
        idToken: String
    ): List<BackendJobSnapshot> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/videos/history")
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, str)
            }
            val arr = JSONObject(str).optJSONArray("items") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(parseJobSnapshot(it)) }
                }
            }
        }
    }

    suspend fun downloadCompletedVideo(
        context: Context,
        baseUrl: String,
        idToken: String,
        videoPath: String
    ): File = withContext(Dispatchers.IO) {
        val resolvedUrl = if (videoPath.startsWith("http")) videoPath else "$baseUrl$videoPath"
        val dir = File(context.filesDir, "videos").apply { mkdirs() }
        val outFile = File(dir, "lufash_${System.currentTimeMillis()}.mp4")
        val req = Request.Builder()
            .url(resolvedUrl)
            .addHeader("Authorization", "Bearer $idToken")
            .applyOptionalServerKey()
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw BackendApiException.fromResponse(res.code, res.body?.string().orEmpty())
            }
            res.body?.byteStream()?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Empty video response stream.")
        }
        outFile
    }

    private fun parseJobSnapshot(json: JSONObject): BackendJobSnapshot {
        val errObj = json.optJSONObject("error")
        val rawEta = when {
            json.has("estimatedRemainingSeconds") && !json.isNull("estimatedRemainingSeconds") ->
                json.optInt("estimatedRemainingSeconds", -1)
            json.has("etaSeconds") && !json.isNull("etaSeconds") ->
                json.optInt("etaSeconds", -1)
            json.has("estimated_seconds") && !json.isNull("estimated_seconds") ->
                json.optInt("estimated_seconds", -1)
            else -> -1
        }
        val rawProgress = when {
            json.has("progressPercent") && !json.isNull("progressPercent") ->
                json.optInt("progressPercent", -1)
            json.has("progress") && !json.isNull("progress") ->
                json.optInt("progress", -1)
            else -> -1
        }
        val rawStage = json.optString("stage", "").trim().uppercase()
            .takeIf { it in ALLOWED_STAGES }
        val mvObj = json.optJSONObject("mediaVerification")
        val mediaVerification = mvObj?.let { mv ->
            val warnArr = mv.optJSONArray("warnings") ?: JSONArray()
            val warns = buildList {
                for (i in 0 until warnArr.length()) {
                    warnArr.optString(i)?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            com.example.data.model.MediaQualityReport(
                validMp4 = mv.optBoolean("validMp4", false),
                actualDurationSeconds = if (mv.has("actualDurationSeconds") && !mv.isNull("actualDurationSeconds")) {
                    mv.optDouble("actualDurationSeconds")
                } else null,
                requestedDurationSeconds = if (mv.has("requestedDurationSeconds") && !mv.isNull("requestedDurationSeconds")) {
                    mv.optInt("requestedDurationSeconds")
                } else null,
                durationMatches = if (mv.has("durationMatches") && !mv.isNull("durationMatches")) {
                    mv.optBoolean("durationMatches")
                } else null,
                width = if (mv.has("width") && !mv.isNull("width")) mv.optInt("width") else null,
                height = if (mv.has("height") && !mv.isNull("height")) mv.optInt("height") else null,
                fps = if (mv.has("fps") && !mv.isNull("fps")) mv.optDouble("fps") else null,
                hasAudio = if (mv.has("hasAudio") && !mv.isNull("hasAudio")) mv.optBoolean("hasAudio") else null,
                verificationMethod = mv.optString("verificationMethod", "server"),
                warnings = warns
            )
        }
        return BackendJobSnapshot(
            jobId = json.optString("jobId", ""),
            status = JobStatus.safeValueOf(json.optString("status", JobStatus.WAITING.name)),
            videoPath = json.optString("videoUrl", "").takeIf { it.isNotBlank() && it != "null" },
            errorCode = errObj?.optString("code"),
            errorMessage = errObj?.optString("message"),
            estimatedRemainingSeconds = rawEta.takeIf { it >= 0 },
            progressPercent = rawProgress.takeIf { it in 0..100 },
            stage = rawStage,
            providerTaskId = json.optString("providerTaskId", ""),
            provider = json.optString("provider", ""),
            startedAt = json.optString("startedAt", "").takeIf { it.isNotBlank() && it != "null" },
            completedAt = json.optString("completedAt", "").takeIf { it.isNotBlank() && it != "null" },
            mediaVerification = mediaVerification
        )
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ALLOWED_STAGES = setOf(
            "CONNECTING",
            "UPLOADING_REFERENCES",
            "QUEUED",
            "ACCEPTED",
            "PROCESSING",
            "GENERATING_FRAMES",
            "GENERATING_AUDIO",
            "RENDERING",
            "FINALIZING",
            "DOWNLOADING",
            "VERIFYING_MP4",
            "COMPLETED",
            "FAILED",
            "CANCELLED"
        )

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()
    }
}

class GenerationStatusManager {
    /**
     * Never invents fake progress percentages.
     * Returns 100 only on verified COMPLETED, and null whenever the provider
     * omits an explicit numeric percentage.
     */
    fun progressForStatus(status: JobStatus): Int? = when (status) {
        JobStatus.COMPLETED -> 100
        JobStatus.FAILED, JobStatus.CANCELLED -> 0
        JobStatus.WAITING, JobStatus.QUEUED, JobStatus.PROCESSING -> null
    }
}

class VideoOutputManager(
    private val api: VideoGenerationApi
) {
    suspend fun fetchPrivateOutput(
        context: Context,
        baseUrl: String,
        idToken: String,
        videoPath: String
    ): File = api.downloadCompletedVideo(context, baseUrl, idToken, videoPath)
}

class JobQueueManager(
    private val repository: CreationsRepository
) {
    suspend fun createInitialJob(job: VideoGenerationJob): Result<String> =
        repository.createJob(job.copy(status = JobStatus.WAITING.name))

    suspend fun syncStatus(
        jobId: String,
        status: JobStatus,
        progress: Int,
        operationName: String? = null,
        videoUrl: String? = null,
        errorMessage: String? = null
    ): Result<Unit> = repository.updateJobStatus(
        jobId = jobId,
        status = status,
        progress = progress,
        operationName = operationName,
        videoUrl = videoUrl,
        errorMessage = errorMessage
    )
}

class BackendApiException(
    val statusCode: Int,
    val errorCode: String,
    override val message: String
) : IllegalStateException(message) {
    companion object {
        fun fromResponse(httpCode: Int, rawBody: String): BackendApiException {
            return try {
                val json = JSONObject(rawBody)
                val err = json.optJSONObject("error")
                val code = err?.optString("code", "HTTP_$httpCode") ?: "HTTP_$httpCode"
                val msg = err?.optString("message", rawBody.take(200))
                    ?.takeIf { it.isNotBlank() }
                    ?: "Backend error (HTTP $httpCode)"
                BackendApiException(httpCode, code, msg)
            } catch (_: Exception) {
                BackendApiException(httpCode, "HTTP_$httpCode", "Backend error (HTTP $httpCode)")
            }
        }
    }
}

object GenerationErrorHandler {
    fun toEngineResult(e: Exception, engineDisplayName: String): EngineGenerationResult {
        if (e is CancellationException) throw e
        if (e is BackendApiException && e.errorCode == "GPU_SERVER_NOT_CONFIGURED") {
            return EngineGenerationResult.ConfigurationRequired(
                engineName = engineDisplayName,
                title = "Video Generation Not Yet Available",
                guidance = e.message
            )
        }
        return EngineGenerationResult.Failure(
            message = e.localizedMessage ?: "Video generation failed."
        )
    }
}
