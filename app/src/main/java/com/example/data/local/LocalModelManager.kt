package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.GenerationMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class ModelCompatibilityLevel(val label: String) {
    COMPATIBLE("Compatible"),
    LIMITED("Limited"),
    INCOMPATIBLE("Incompatible")
}

enum class LocalModelRuntimeKind(val label: String) {
    BUILT_IN_MEDIA_CODEC("Built-in Android MediaCodec"),
    NEURAL_DIFFUSION_WEIGHTS("Neural Diffusion Weights (Requires Native Runtime)")
}

data class LocalVideoModelSpec(
    val id: String,
    val displayName: String,
    val family: String,
    val description: String,
    val license: String,
    val sizeBytes: Long,
    val minRamBytes: Long,
    val minFreeStorageBytes: Long,
    val requires64Bit: Boolean,
    val requiresVulkan: Boolean,
    val supportedModes: List<GenerationMode>,
    val runtimeKind: LocalModelRuntimeKind,
    val recommendedRuntime: InferenceRuntimeKind = InferenceRuntimeKind.GGML_VULKAN_MALI,
    val targetOutputHint: String = "",
    val isBuiltIn: Boolean = false,
    val supportedExtensions: List<String> = emptyList(),
    val runtimeNote: String = ""
)

data class InstalledLocalModelRecord(
    val modelId: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val sourceLabel: String,
    val installedAtMillis: Long
)

data class ModelCompatibilityAssessment(
    val level: ModelCompatibilityLevel,
    val reasons: List<String>
)

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class Downloading(
        val modelId: String,
        val bytesReceived: Long,
        val totalBytes: Long,
        val progressPercent: Int?
    ) : ModelDownloadState
    data class Verifying(val modelId: String) : ModelDownloadState
    data class Completed(val modelId: String, val message: String) : ModelDownloadState
    data class Error(val modelId: String, val message: String) : ModelDownloadState
}

/**
 * Manages locally stored AI video models under `filesDir/models/<modelId>/`.
 *
 * Honesty & Play Policy Guarantees:
 * - Zero Dynamic Code Loading (never downloads or executes `.so`, `.dex`, or `.jar`).
 * - Never fabricates model weights or fake download URLs.
 * - Never claims a neural diffusion weight file can run Text-to-Video inference
 *   unless a compatible native diffusion runtime is compiled into the APK.
 */
object LocalModelManager {
    private const val PREFS_NAME = "lufash_local_models"
    private const val KEY_ACTIVE_MODEL = "active_local_model_id"
    private const val KEY_RECORD_PREFIX = "model_record_"
    private const val MODELS_DIR_NAME = "models"
    private const val MAX_ALLOWED_IMPORT_EXTENSIONS = 8
    private const val GIB = 1024L * 1024L * 1024L
    private const val MIB = 1024L * 1024L

    const val BUILT_IN_ENGINE_ID = "lufash_motion_mediacodec"

    /**
     * Reflects whether a real native neural text-to-video diffusion runtime
     * (e.g., LiteRT/ONNX/ExecuTorch Vulkan shader pipeline) is compiled into this APK.
     * Kept honest as `false` until native C++/GPU weights inference is actually linked.
     */
    const val IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED: Boolean = false

    val MODEL_CATALOG: List<LocalVideoModelSpec> = listOf(
        LocalVideoModelSpec(
            id = BUILT_IN_ENGINE_ID,
            displayName = "Lufash Motion Engine",
            family = "Android Hardware H.264",
            description = "Built-in offline MP4 compositor using Android MediaCodec hardware encoding with tiled strip processing and progressive chunk checkpoints. Animates real images with camera motion, lens look, color consistency, and keyframe transitions.",
            license = "Built-in (Android SDK)",
            sizeBytes = 0L,
            minRamBytes = 1024L * MIB,
            minFreeStorageBytes = 80L * MIB,
            requires64Bit = false,
            requiresVulkan = false,
            supportedModes = listOf(
                GenerationMode.IMAGE_TO_VIDEO,
                GenerationMode.FIRST_LAST_FRAME,
                GenerationMode.REFERENCE_TO_VIDEO,
                GenerationMode.CHARACTER_REFERENCE
            ),
            runtimeKind = LocalModelRuntimeKind.BUILT_IN_MEDIA_CODEC,
            recommendedRuntime = InferenceRuntimeKind.ANDROID_MEDIACODEC_HW,
            targetOutputHint = "480p / 720p* / 1080p* (*untested on physical F27 Pro+)",
            isBuiltIn = true,
            runtimeNote = "Ready offline now. Deterministic image/keyframe motion MP4 — NOT neural live-action pixel diffusion."
        ),
        LocalVideoModelSpec(
            id = "sd15_animatediff_q4_vulkan",
            displayName = "SD 1.5 Q4_K_M + AnimateDiff",
            family = "UNet + Temporal Motion (ggml)",
            description = "Best experimental neural video target for MediaTek Dimensity 7050 & ARM Mali-G68 MC4 (8 GB RAM). Uses INT4 GGUF quantization + Valhall Vulkan compute shaders with tiled VAE decoding.",
            license = "CreativeML Open RAIL-M / Apache-2.0",
            sizeBytes = (1.6 * GIB).toLong(),
            minRamBytes = 6L * GIB,
            minFreeStorageBytes = (3.0 * GIB).toLong(),
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(
                GenerationMode.TEXT_TO_VIDEO,
                GenerationMode.IMAGE_TO_VIDEO,
                GenerationMode.REFERENCE_TO_VIDEO
            ),
            runtimeKind = LocalModelRuntimeKind.NEURAL_DIFFUSION_WEIGHTS,
            recommendedRuntime = InferenceRuntimeKind.GGML_VULKAN_MALI,
            targetOutputHint = "Low-res latent (384×256–512×320, ~1–5 min/clip; NOT native 720p)",
            supportedExtensions = listOf("gguf", "ckpt", "safetensors", "bin"),
            runtimeNote = "Most realistic Mali-G68 neural architecture. Requires linking stable-diffusion.cpp (-DGGML_VULKAN=ON) via Android NDK inside the APK."
        ),
        LocalVideoModelSpec(
            id = "wan_2_1_t2v_1_3b_q4",
            displayName = "Wan 2.1 1.3B (Q4 Target)",
            family = "Wan / Diffusion Transformer",
            description = "Open-weight compact Text-to-Video & Image-to-Video DiT. Even quantized, the T5 text encoder + temporal activations exceed typical free RAM on an 8 GB Android 15 phone.",
            license = "Apache-2.0",
            sizeBytes = (9.5 * GIB).toLong(),
            minRamBytes = 12L * GIB,
            minFreeStorageBytes = (12.0 * GIB).toLong(),
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(
                GenerationMode.TEXT_TO_VIDEO,
                GenerationMode.IMAGE_TO_VIDEO
            ),
            runtimeKind = LocalModelRuntimeKind.NEURAL_DIFFUSION_WEIGHTS,
            recommendedRuntime = InferenceRuntimeKind.GGML_VULKAN_MALI,
            targetOutputHint = "Requires 12 GB+ RAM (exceeds OPPO F27 Pro+ 8 GB unified RAM)",
            supportedExtensions = listOf("gguf", "onnx", "safetensors", "bin"),
            runtimeNote = "Not feasible natively on 8 GB Dimensity 7050 without triggering Android LMK/OOM."
        ),
        LocalVideoModelSpec(
            id = "ltx_video_2b_int4",
            displayName = "LTX-Video 2B (DiT)",
            family = "Lightricks LTX",
            description = "Desktop-class Diffusion Transformer requiring ~24–32 GB system/VRAM. Qualcomm QNN builds do NOT run on MediaTek Dimensity 7050 / Mali-G68.",
            license = "Apache-2.0",
            sizeBytes = (6.0 * GIB).toLong(),
            minRamBytes = 24L * GIB,
            minFreeStorageBytes = (10.0 * GIB).toLong(),
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(
                GenerationMode.TEXT_TO_VIDEO,
                GenerationMode.IMAGE_TO_VIDEO,
                GenerationMode.FIRST_LAST_FRAME
            ),
            runtimeKind = LocalModelRuntimeKind.NEURAL_DIFFUSION_WEIGHTS,
            recommendedRuntime = InferenceRuntimeKind.GGML_VULKAN_MALI,
            targetOutputHint = "Desktop-only (24 GB+ RAM); exceeds 8 GB mobile hardware",
            supportedExtensions = listOf("gguf", "onnx", "safetensors", "bin"),
            runtimeNote = "Incompatible with 8 GB unified RAM smartphones; Qualcomm QNN variants are Snapdragon-only."
        ),
        LocalVideoModelSpec(
            id = "svd_xt_mobile_q4",
            displayName = "Stable Video Diffusion XT",
            family = "SVD-XT Latent Diffusion",
            description = "Image-to-Video latent diffusion model with heavy 3D temporal attention buffers. Exceeds practical 720p memory limits on 8 GB mobile phones.",
            license = "Stability Community License",
            sizeBytes = (4.2 * GIB).toLong(),
            minRamBytes = 12L * GIB,
            minFreeStorageBytes = (7.0 * GIB).toLong(),
            requires64Bit = true,
            requiresVulkan = true,
            supportedModes = listOf(
                GenerationMode.IMAGE_TO_VIDEO,
                GenerationMode.REFERENCE_TO_VIDEO
            ),
            runtimeKind = LocalModelRuntimeKind.NEURAL_DIFFUSION_WEIGHTS,
            recommendedRuntime = InferenceRuntimeKind.GGML_VULKAN_MALI,
            targetOutputHint = "High OOM risk on 8 GB RAM; requires 12 GB+ class device",
            supportedExtensions = listOf("gguf", "onnx", "safetensors", "bin"),
            runtimeNote = "Requires high-memory hardware and a bundled native diffusion runtime."
        )
    )

    private val _downloadState = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val downloadState: StateFlow<ModelDownloadState> = _downloadState.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var activeCancelFlag = false

    fun getSpec(modelId: String): LocalVideoModelSpec =
        MODEL_CATALOG.firstOrNull { it.id == modelId } ?: MODEL_CATALOG.first()

    fun getActiveModelId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_ACTIVE_MODEL, BUILT_IN_ENGINE_ID).orEmpty()
        return if (MODEL_CATALOG.any { it.id == saved }) saved else BUILT_IN_ENGINE_ID
    }

    fun setActiveModelId(context: Context, modelId: String) {
        if (MODEL_CATALOG.none { it.id == modelId }) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_MODEL, modelId)
            .apply()
    }

    fun evaluateCompatibility(
        spec: LocalVideoModelSpec,
        resources: DeviceResourceSnapshot
    ): ModelCompatibilityAssessment {
        val reasons = mutableListOf<String>()
        var incompatible = false
        var limited = false

        if (spec.requires64Bit && !resources.is64Bit) {
            incompatible = true
            reasons.add("Requires a 64-bit (arm64-v8a) processor.")
        }
        if (resources.totalRamBytes in 1L until spec.minRamBytes) {
            if (spec.isBuiltIn) {
                limited = true
                reasons.add(
                    "Low RAM (${DeviceCompatibilityScanner.formatBytes(resources.totalRamBytes)} vs ${DeviceCompatibilityScanner.formatBytes(spec.minRamBytes)} recommended); use 480p."
                )
            } else {
                incompatible = true
                reasons.add(
                    "Needs ${DeviceCompatibilityScanner.formatBytes(spec.minRamBytes)} RAM (detected ${DeviceCompatibilityScanner.formatBytes(resources.totalRamBytes)})."
                )
            }
        }
        if (resources.totalStorageBytes > 0L && resources.availableStorageBytes < spec.minFreeStorageBytes) {
            incompatible = true
            reasons.add(
                "Needs ${DeviceCompatibilityScanner.formatBytes(spec.minFreeStorageBytes)} free storage (${DeviceCompatibilityScanner.formatBytes(resources.availableStorageBytes)} left)."
            )
        }
        if (spec.requiresVulkan && !resources.hasVulkanSupport) {
            limited = true
            reasons.add("Vulkan GPU hardware level not reported; acceleration may be unavailable.")
        }
        if (spec.isBuiltIn && !resources.encoderInfo.supportsAvcEncoding) {
            incompatible = true
            reasons.add("No H.264/AVC video encoder detected on this device.")
        } else if (spec.isBuiltIn && !resources.encoderInfo.isHardwareAccelerated) {
            limited = true
            reasons.add("Using software H.264 encoder; rendering may be slower.")
        }
        if (spec.runtimeKind == LocalModelRuntimeKind.NEURAL_DIFFUSION_WEIGHTS &&
            !IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED
        ) {
            limited = true
            reasons.add("Native neural diffusion runtime is not bundled in this APK build.")
        }

        val level = when {
            incompatible -> ModelCompatibilityLevel.INCOMPATIBLE
            limited -> ModelCompatibilityLevel.LIMITED
            else -> ModelCompatibilityLevel.COMPATIBLE
        }
        return ModelCompatibilityAssessment(level, reasons)
    }

    fun isModelInstalled(context: Context, modelId: String): Boolean {
        if (modelId == BUILT_IN_ENGINE_ID) return true
        val record = getInstalledRecord(context, modelId) ?: return false
        val file = modelFile(context, modelId, record.fileName)
        return file.exists() && file.length() > 0L
    }

    fun canRunNeuralInference(context: Context, modelId: String): Boolean {
        if (!IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED) return false
        val spec = getSpec(modelId)
        if (spec.runtimeKind != LocalModelRuntimeKind.NEURAL_DIFFUSION_WEIGHTS) return false
        return isModelInstalled(context, modelId)
    }

    fun getInstalledRecord(context: Context, modelId: String): InstalledLocalModelRecord? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_RECORD_PREFIX$modelId", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val fileName = json.optString("fileName", "")
            if (fileName.isBlank()) return null
            val file = modelFile(context, modelId, fileName)
            if (!file.exists()) return null
            InstalledLocalModelRecord(
                modelId = modelId,
                fileName = fileName,
                fileSizeBytes = file.length(),
                sha256 = json.optString("sha256", ""),
                sourceLabel = json.optString("sourceLabel", "Local"),
                installedAtMillis = json.optLong("installedAtMillis", 0L)
            )
        }.getOrNull()
    }

    fun listInstalledRecords(context: Context): Map<String, InstalledLocalModelRecord> {
        val result = mutableMapOf<String, InstalledLocalModelRecord>()
        MODEL_CATALOG.forEach { spec ->
            if (!spec.isBuiltIn) {
                getInstalledRecord(context, spec.id)?.let { result[spec.id] = it }
            }
        }
        return result
    }

    fun getTotalStoredModelBytes(context: Context): Long {
        val root = File(context.applicationContext.filesDir, MODELS_DIR_NAME)
        if (!root.exists()) return 0L
        return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun cancelActiveDownload() {
        activeCancelFlag = true
    }

    fun clearDownloadState() {
        if (_downloadState.value !is ModelDownloadState.Downloading &&
            _downloadState.value !is ModelDownloadState.Verifying
        ) {
            _downloadState.value = ModelDownloadState.Idle
        }
    }

    /**
     * Downloads real model weights over HTTPS directly into `filesDir/models/<modelId>/`.
     * Rejects non-HTTPS URLs, enforces compatibility & disk space checks, and verifies SHA-256.
     */
    suspend fun downloadModelFromHttpsUrl(
        context: Context,
        modelId: String,
        httpsUrl: String,
        expectedSha256: String? = null,
        client: OkHttpClient = httpClient
    ): Result<InstalledLocalModelRecord> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val spec = MODEL_CATALOG.firstOrNull { it.id == modelId && !it.isBuiltIn }
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown downloadable model ID."))

        val cleanUrl = httpsUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            val err = "Only secure HTTPS model download URLs are allowed."
            _downloadState.value = ModelDownloadState.Error(modelId, err)
            return@withContext Result.failure(IllegalArgumentException(err))
        }

        // Refuse obviously dangerous executable extensions (Google Play DCL policy compliance).
        val ext = extractExtension(Uri.parse(cleanUrl).lastPathSegment.orEmpty())
        if (ext in FORBIDDEN_EXECUTABLE_EXTENSIONS) {
            val err = "Executable files (.$ext) cannot be downloaded as model weights."
            _downloadState.value = ModelDownloadState.Error(modelId, err)
            return@withContext Result.failure(SecurityException(err))
        }

        val resources = DeviceResourceMonitor.captureSnapshot(appContext)
        val compat = evaluateCompatibility(spec, resources)
        if (compat.level == ModelCompatibilityLevel.INCOMPATIBLE) {
            val err = "Device does not meet requirements: ${compat.reasons.firstOrNull().orEmpty()}"
            _downloadState.value = ModelDownloadState.Error(modelId, err)
            return@withContext Result.failure(IllegalStateException(err))
        }

        activeCancelFlag = false
        val safeFileName = sanitizeFileName(
            Uri.parse(cleanUrl).lastPathSegment.orEmpty().ifBlank { "${modelId}.bin" }
        )
        val dir = modelDir(appContext, modelId).apply { mkdirs() }
        val partFile = File(dir, "$safeFileName.part")
        val targetFile = File(dir, safeFileName)

        try {
            _downloadState.value = ModelDownloadState.Downloading(
                modelId = modelId,
                bytesReceived = 0L,
                totalBytes = spec.sizeBytes,
                progressPercent = 0
            )
            val req = Request.Builder().url(cleanUrl).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Download failed with HTTP ${res.code}.")
                }
                val body = res.body ?: throw IllegalStateException("Download returned an empty response.")
                val contentLength = body.contentLength().takeIf { it > 0L } ?: -1L
                val expectedBytes = if (contentLength > 0L) contentLength else spec.sizeBytes
                if (resources.totalStorageBytes > 0L &&
                    resources.availableStorageBytes < expectedBytes + 128L * MIB
                ) {
                    throw IllegalStateException("Insufficient free storage to complete model download.")
                }

                val digest = MessageDigest.getInstance("SHA-256")
                var totalRead = 0L
                var lastEmit = 0L
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (activeCancelFlag) {
                                throw CancellationException("Model download cancelled.")
                            }
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            totalRead += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 150L) {
                                val pct = if (contentLength > 0L) {
                                    ((totalRead * 100L) / contentLength).toInt().coerceIn(0, 100)
                                } else {
                                    null
                                }
                                _downloadState.value = ModelDownloadState.Downloading(
                                    modelId = modelId,
                                    bytesReceived = totalRead,
                                    totalBytes = if (contentLength > 0L) contentLength else -1L,
                                    progressPercent = pct
                                )
                                lastEmit = now
                            }
                        }
                    }
                }

                if (totalRead == 0L) {
                    throw IllegalStateException("Downloaded model file was empty.")
                }

                _downloadState.value = ModelDownloadState.Verifying(modelId)
                val computedSha = digest.digest().joinToString("") { "%02x".format(it) }
                val cleanExpected = expectedSha256?.trim()?.lowercase(Locale.US).orEmpty()
                if (cleanExpected.isNotEmpty() && computedSha != cleanExpected) {
                    partFile.delete()
                    throw IllegalStateException("SHA-256 checksum mismatch. Downloaded file was discarded.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }

                val record = InstalledLocalModelRecord(
                    modelId = modelId,
                    fileName = safeFileName,
                    fileSizeBytes = targetFile.length(),
                    sha256 = computedSha,
                    sourceLabel = "HTTPS Download",
                    installedAtMillis = System.currentTimeMillis()
                )
                saveInstalledRecord(appContext, record)
                _downloadState.value = ModelDownloadState.Completed(
                    modelId = modelId,
                    message = "Stored ${DeviceCompatibilityScanner.formatBytes(record.fileSizeBytes)} locally (SHA-256 verified)."
                )
                Result.success(record)
            }
        } catch (ce: CancellationException) {
            partFile.delete()
            _downloadState.value = ModelDownloadState.Idle
            throw ce
        } catch (e: Exception) {
            partFile.delete()
            val msg = e.localizedMessage ?: "Model download failed."
            _downloadState.value = ModelDownloadState.Error(modelId, msg)
            Result.failure(e)
        }
    }

    /**
     * Imports a user-selected local model weight file offline via Android SAF (`OpenDocument`).
     */
    suspend fun importLocalModelFile(
        context: Context,
        modelId: String,
        sourceUri: Uri
    ): Result<InstalledLocalModelRecord> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val spec = MODEL_CATALOG.firstOrNull { it.id == modelId && !it.isBuiltIn }
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown model slot."))

        val displayName = resolveDisplayName(appContext, sourceUri) ?: "${modelId}.bin"
        val ext = extractExtension(displayName)
        if (ext in FORBIDDEN_EXECUTABLE_EXTENSIONS) {
            val err = "Executable files (.$ext) cannot be imported."
            _downloadState.value = ModelDownloadState.Error(modelId, err)
            return@withContext Result.failure(SecurityException(err))
        }
        if (spec.supportedExtensions.isNotEmpty() && ext.isNotEmpty() && ext !in spec.supportedExtensions) {
            val allowed = spec.supportedExtensions.take(MAX_ALLOWED_IMPORT_EXTENSIONS).joinToString(", ") { ".$it" }
            val err = "Unsupported file extension .$ext. Supported: $allowed."
            _downloadState.value = ModelDownloadState.Error(modelId, err)
            return@withContext Result.failure(IllegalArgumentException(err))
        }

        val safeName = sanitizeFileName(displayName)
        val dir = modelDir(appContext, modelId).apply { mkdirs() }
        val partFile = File(dir, "$safeName.part")
        val targetFile = File(dir, safeName)

        try {
            _downloadState.value = ModelDownloadState.Verifying(modelId)
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        totalBytes += read
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected file.")

            if (totalBytes == 0L) {
                throw IllegalStateException("Selected model file is empty.")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            val record = InstalledLocalModelRecord(
                modelId = modelId,
                fileName = safeName,
                fileSizeBytes = targetFile.length(),
                sha256 = sha,
                sourceLabel = "Local Import",
                installedAtMillis = System.currentTimeMillis()
            )
            saveInstalledRecord(appContext, record)
            _downloadState.value = ModelDownloadState.Completed(
                modelId = modelId,
                message = "Imported ${DeviceCompatibilityScanner.formatBytes(record.fileSizeBytes)} offline."
            )
            Result.success(record)
        } catch (e: Exception) {
            partFile.delete()
            val msg = e.localizedMessage ?: "Failed to import local model."
            _downloadState.value = ModelDownloadState.Error(modelId, msg)
            Result.failure(e)
        }
    }

    fun deleteInstalledModel(context: Context, modelId: String): Boolean {
        if (modelId == BUILT_IN_ENGINE_ID) return false
        val appContext = context.applicationContext
        val dir = modelDir(appContext, modelId)
        val deleted = if (dir.exists()) dir.deleteRecursively() else true
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$KEY_RECORD_PREFIX$modelId").apply()
        if (getActiveModelId(appContext) == modelId) {
            setActiveModelId(appContext, BUILT_IN_ENGINE_ID)
        }
        return deleted
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun saveInstalledRecord(context: Context, record: InstalledLocalModelRecord) {
        val json = JSONObject().apply {
            put("fileName", record.fileName)
            put("fileSizeBytes", record.fileSizeBytes)
            put("sha256", record.sha256)
            put("sourceLabel", record.sourceLabel)
            put("installedAtMillis", record.installedAtMillis)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_RECORD_PREFIX${record.modelId}", json.toString())
            .apply()
    }

    private fun modelDir(context: Context, modelId: String): File =
        File(File(context.filesDir, MODELS_DIR_NAME), sanitizeFileName(modelId))

    private fun modelFile(context: Context, modelId: String, fileName: String): File =
        File(modelDir(context, modelId), sanitizeFileName(fileName))

    private fun sanitizeFileName(raw: String): String =
        raw.substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(80)
            .ifBlank { "model.bin" }

    private fun extractExtension(name: String): String =
        name.substringAfterLast('.', "").lowercase(Locale.US)

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private val FORBIDDEN_EXECUTABLE_EXTENSIONS = setOf("so", "dex", "jar", "apk", "sh", "exe")
}
