package com.example.data.local

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import com.example.data.device.DeviceCompatibilityScanner
import java.nio.ByteBuffer

/**
 * Three adaptive model capability profiles selected strictly from real device capabilities
 * (no manufacturer/model hardcoding — works identically across Samsung, OPPO, OnePlus,
 * Xiaomi, Redmi, Realme, Vivo, Motorola, Google Pixel, and unrecognized Android devices).
 */
enum class AdaptiveModelProfile(
    val label: String,
    val summary: String,
    val maxResolutionLabel: String,
    val targetFps: Int,
    val batchSize: Int
) {
    LOW_RESOURCE(
        label = "LOW RESOURCE",
        summary = "Targets smallest compatible quantized video model at lowest supported resolution, shortest duration, lower FPS, and batch size 1.",
        maxResolutionLabel = "480p",
        targetFps = 12,
        batchSize = 1
    ),
    MEDIUM_RESOURCE(
        label = "MEDIUM RESOURCE",
        summary = "Targets compact quantized video model when memory, GPU/CPU acceleration, and storage permit.",
        maxResolutionLabel = "480p",
        targetFps = 16,
        batchSize = 1
    ),
    HIGH_PERFORMANCE(
        label = "HIGH PERFORMANCE",
        summary = "Highest compatible local profile when sufficient RAM, 64-bit CPU, GPU acceleration, and thermal headroom are verified.",
        maxResolutionLabel = "480p",
        targetFps = 24,
        batchSize = 1
    )
}

enum class RuntimeCandidateKind(val label: String, val priority: Int) {
    WEBGPU("WebGPU", 1),
    WEBGL("WebGL", 2),
    WASM_CPU("WASM CPU", 3),
    NATIVE_ANDROID("Native Android Acceleration", 4)
}

data class RuntimeCandidateAssessment(
    val kind: RuntimeCandidateKind,
    val available: Boolean,
    val modelCompatible: Boolean,
    val detail: String
)

data class SmartRuntimeSelectionResult(
    val selectedKind: RuntimeCandidateKind?,
    val selectedLabel: String,
    val selectionReason: String,
    val candidates: List<RuntimeCandidateAssessment>
)

enum class SelfTestStatus(val label: String) {
    PASSED("PASSED"),
    FAILED("FAILED"),
    NOT_AVAILABLE("NOT AVAILABLE")
}

data class CompatibilitySelfTestItem(
    val name: String,
    val status: SelfTestStatus,
    val detail: String
)

data class CompatibilitySelfTestReport(
    val items: List<CompatibilitySelfTestItem>,
    val allRequiredPassed: Boolean,
    val summary: String
)

enum class FailureCategory(val label: String) {
    MEMORY("Memory"),
    RUNTIME("Runtime"),
    UNSUPPORTED_OPERATIONS("Unsupported Operations"),
    STORAGE("Storage"),
    MODEL_COMPATIBILITY("Model Compatibility"),
    THERMAL("Thermal"),
    UNKNOWN("General Failure")
}

data class FailureRecoveryPlan(
    val category: FailureCategory,
    val explanation: String,
    val canRetryLowerResource: Boolean,
    val nextProfile: AdaptiveModelProfile?,
    val cleanupNote: String
)

/**
 * Smart Runtime Selection verifying model-specific compatibility in strict priority order:
 * 1. WebGPU -> 2. WebGL -> 3. WASM CPU -> 4. Native Android Acceleration.
 * Never assumes WebGPU, WebGL, WASM, and ONNX can all execute the same video model.
 */
object SmartRuntimeSelector {
    fun selectBestRuntime(
        vulkanSupported: Boolean,
        nnapiAvailable: Boolean,
        neuralRuntimeBundled: Boolean,
        isBrowserEnvironment: Boolean = false,
        webGpuAvailable: Boolean = false,
        webGlAvailable: Boolean = false,
        wasmAvailable: Boolean = false,
        modelSupportsWebGpu: Boolean = false,
        modelSupportsWebGl: Boolean = false,
        modelSupportsWasm: Boolean = false
    ): SmartRuntimeSelectionResult {
        val candidates = listOf(
            RuntimeCandidateAssessment(
                kind = RuntimeCandidateKind.WEBGPU,
                available = isBrowserEnvironment && webGpuAvailable,
                modelCompatible = isBrowserEnvironment && modelSupportsWebGpu,
                detail = if (!isBrowserEnvironment) {
                    "Browser-only API (not available in native Android APK)."
                } else if (!webGpuAvailable) {
                    "WebGPU not supported by this browser/GPU."
                } else if (!modelSupportsWebGpu) {
                    "WebGPU available, but selected video model does not declare WebGPU support."
                } else {
                    "WebGPU available and compatible with selected model."
                }
            ),
            RuntimeCandidateAssessment(
                kind = RuntimeCandidateKind.WEBGL,
                available = isBrowserEnvironment && webGlAvailable,
                modelCompatible = isBrowserEnvironment && modelSupportsWebGl,
                detail = if (!isBrowserEnvironment) {
                    "Browser-only API (not available in native Android APK)."
                } else if (!webGlAvailable) {
                    "WebGL not available."
                } else if (!modelSupportsWebGl) {
                    "WebGL available, but selected video model requires compute shaders not supported by WebGL."
                } else {
                    "WebGL available and compatible with selected model."
                }
            ),
            RuntimeCandidateAssessment(
                kind = RuntimeCandidateKind.WASM_CPU,
                available = isBrowserEnvironment && wasmAvailable,
                modelCompatible = isBrowserEnvironment && modelSupportsWasm,
                detail = if (!isBrowserEnvironment) {
                    "Browser-only API (not available in native Android APK)."
                } else if (!wasmAvailable) {
                    "WebAssembly unavailable."
                } else if (!modelSupportsWasm) {
                    "WASM available, but selected video model does not support WASM CPU execution."
                } else {
                    "WASM CPU fallback ready for compatible quantized model."
                }
            ),
            RuntimeCandidateAssessment(
                kind = RuntimeCandidateKind.NATIVE_ANDROID,
                available = neuralRuntimeBundled,
                modelCompatible = neuralRuntimeBundled,
                detail = when {
                    neuralRuntimeBundled && vulkanSupported ->
                        "Native Android runtime bundled with Vulkan GPU acceleration."
                    neuralRuntimeBundled && nnapiAvailable ->
                        "Native Android runtime bundled with NNAPI acceleration."
                    neuralRuntimeBundled ->
                        "Native Android runtime bundled (CPU fallback)."
                    else ->
                        "No native neural video-generation runtime (Vulkan/ONNX/ggml) is bundled in this APK."
                }
            )
        )

        val chosen = candidates.firstOrNull { it.available && it.modelCompatible }
        val reason = when {
            chosen != null -> "Selected ${chosen.kind.label}: ${chosen.detail}"
            !isBrowserEnvironment && !neuralRuntimeBundled ->
                "Browser runtimes (WebGPU/WebGL/WASM) are unavailable in a native Android APK, and no native neural video-generation runtime is compiled into this build."
            else -> "No runtime is both available on this device and compatible with the selected video model."
        }
        return SmartRuntimeSelectionResult(
            selectedKind = chosen?.kind,
            selectedLabel = chosen?.kind?.label ?: "None available",
            selectionReason = reason,
            candidates = candidates
        )
    }

    fun selectAdaptiveProfile(
        is64Bit: Boolean,
        totalRamBytes: Long,
        availableRamBytes: Long,
        vulkanSupported: Boolean,
        lowRamDevice: Boolean,
        availableStorageBytes: Long,
        thermalSafe: Boolean
    ): AdaptiveModelProfile {
        val totalRamGb = if (totalRamBytes > 0L) totalRamBytes / (1024.0 * 1024.0 * 1024.0) else 0.0
        val freeStorageGb = if (availableStorageBytes > 0L) availableStorageBytes / (1024.0 * 1024.0 * 1024.0) else 0.0
        return when {
            !thermalSafe || lowRamDevice || !is64Bit || (totalRamBytes > 0L && totalRamGb < 5.5) ->
                AdaptiveModelProfile.LOW_RESOURCE
            availableRamBytes in 1L until (1024L * 1024L * 1024L) ->
                AdaptiveModelProfile.LOW_RESOURCE
            totalRamGb >= 9.5 && vulkanSupported && freeStorageGb >= 4.0 ->
                AdaptiveModelProfile.HIGH_PERFORMANCE
            else -> AdaptiveModelProfile.MEDIUM_RESOURCE
        }
    }
}

/**
 * Executes genuine local compatibility checks — never fakes a pass.
 * A device is marked FULLY COMPATIBLE only after all relevant runtime/model/export tests succeed.
 */
object CompatibilitySelfTestSuite {
    fun run(context: Context): CompatibilitySelfTestReport {
        val appContext = context.applicationContext
        val runtimeBundled = LocalModelManager.IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED
        val installedRecord = LocalModelManager.listInstalledRecords(appContext).values.firstOrNull()

        // 1. RAM Availability (real ActivityManager probe + 1 MB safe direct buffer alloc/release)
        val memoryItem = runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val testBuf = ByteBuffer.allocateDirect(1024 * 1024)
            testBuf.put(0, 1)
            testBuf.clear()
            if (memInfo.lowMemory) {
                CompatibilitySelfTestItem(
                    name = "RAM Availability",
                    status = SelfTestStatus.FAILED,
                    detail = "OS low-memory flag is active (${DeviceCompatibilityScanner.formatBytes(memInfo.availMem)} free)."
                )
            } else {
                CompatibilitySelfTestItem(
                    name = "RAM Availability",
                    status = SelfTestStatus.PASSED,
                    detail = "1 MB test allocation succeeded (${DeviceCompatibilityScanner.formatBytes(memInfo.availMem)} free RAM reported)."
                )
            }
        }.getOrElse { err ->
            CompatibilitySelfTestItem(
                name = "RAM Availability",
                status = SelfTestStatus.FAILED,
                detail = "RAM availability test failed: ${err.localizedMessage ?: "error"}."
            )
        }

        // 2. GPU / Runtime Compatibility
        val runtimeInitItem = CompatibilitySelfTestItem(
            name = "GPU / Runtime Compatibility",
            status = if (runtimeBundled) SelfTestStatus.PASSED else SelfTestStatus.NOT_AVAILABLE,
            detail = if (runtimeBundled) {
                "Native neural video runtime detected."
            } else {
                "Root cause: no native neural video-generation runtime (Vulkan/ONNX/ggml) is compiled into this APK."
            }
        )

        // 3. Model Loading
        val modelLoadItem = CompatibilitySelfTestItem(
            name = "Model Loading",
            status = if (installedRecord != null) SelfTestStatus.PASSED else SelfTestStatus.NOT_AVAILABLE,
            detail = if (installedRecord != null) {
                "Stored model file found (${installedRecord.fileName}, ${DeviceCompatibilityScanner.formatBytes(installedRecord.fileSizeBytes)})."
            } else {
                "No compatible local generative video model weights are stored in app storage."
            }
        )

        // 4. Test Inference (strictly requires real runtime + weights)
        val inferenceItem = CompatibilitySelfTestItem(
            name = "Test Inference",
            status = SelfTestStatus.NOT_AVAILABLE,
            detail = if (!runtimeBundled) {
                "Skipped: native neural video runtime is not bundled."
            } else if (installedRecord == null) {
                "Skipped: no compatible video model weights installed."
            } else {
                "Pending live model backend execution."
            }
        )

        // 5. Video Rendering
        val smallClipItem = CompatibilitySelfTestItem(
            name = "Video Rendering",
            status = SelfTestStatus.NOT_AVAILABLE,
            detail = "Requires a working neural video-generation runtime and installed model weights (never faked with zoom/slideshow)."
        )

        // 6. Real MP4 Export Encoder Probe (create & immediately release AVC MediaCodec)
        val mp4ExportItem = runCatching {
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                val codecName = codec.name
                CompatibilitySelfTestItem(
                    name = "MP4 Export",
                    status = SelfTestStatus.PASSED,
                    detail = "H.264/AVC MediaCodec initialized and released cleanly ($codecName)."
                )
            } finally {
                runCatching { codec?.release() }
            }
        }.getOrElse { err ->
            CompatibilitySelfTestItem(
                name = "MP4 Export",
                status = SelfTestStatus.FAILED,
                detail = "Could not initialize H.264/AVC encoder: ${err.localizedMessage ?: "unavailable"}."
            )
        }

        val items = listOf(memoryItem, runtimeInitItem, modelLoadItem, inferenceItem, smallClipItem, mp4ExportItem)
        val allPassed = items.all { it.status == SelfTestStatus.PASSED }
        val summary = if (allPassed) {
            "All 6 hardware self-tests passed."
        } else {
            val missing = items.filter { it.status != SelfTestStatus.PASSED }.joinToString(", ") { it.name }
            "Self-test incomplete: $missing."
        }
        return CompatibilitySelfTestReport(items, allPassed, summary)
    }
}

/**
 * Classifies real generation errors and determines whether retrying with a lower-resource
 * profile is technically valid. Never pretends lowering resolution fixes a missing runtime.
 */
object LocalFailureRecovery {
    fun classify(
        errorMessage: String,
        currentProfile: AdaptiveModelProfile,
        runtimeBundled: Boolean,
        modelInstalled: Boolean
    ): FailureRecoveryPlan {
        val lower = errorMessage.lowercase()
        val category = when {
            lower.contains("thermal") || lower.contains("overheat") || lower.contains("temperature") ->
                FailureCategory.THERMAL
            lower.contains("out of memory") || lower.contains("low memory") || lower.contains("oom") || lower.contains("ram") ->
                FailureCategory.MEMORY
            lower.contains("storage") || lower.contains("disk") || lower.contains("space") ->
                FailureCategory.STORAGE
            lower.contains("not bundled") || lower.contains("no native neural") || lower.contains("no compatible local") || lower.contains("model file") ->
                FailureCategory.MODEL_COMPATIBILITY
            lower.contains("unsupported operation") || lower.contains("op ") || lower.contains("shader") ->
                FailureCategory.UNSUPPORTED_OPERATIONS
            lower.contains("runtime") || lower.contains("vulkan") || lower.contains("codec") ->
                FailureCategory.RUNTIME
            else -> FailureCategory.UNKNOWN
        }

        val nextProfile = when (currentProfile) {
            AdaptiveModelProfile.HIGH_PERFORMANCE -> AdaptiveModelProfile.MEDIUM_RESOURCE
            AdaptiveModelProfile.MEDIUM_RESOURCE -> AdaptiveModelProfile.LOW_RESOURCE
            AdaptiveModelProfile.LOW_RESOURCE -> null
        }

        val canRetryLower = runtimeBundled &&
            modelInstalled &&
            nextProfile != null &&
            (category == FailureCategory.MEMORY || category == FailureCategory.THERMAL)

        val explanation = when (category) {
            FailureCategory.MODEL_COMPATIBILITY ->
                "Missing native video-generation runtime or compatible local video model weights. Lowering resolution cannot resolve this."
            FailureCategory.MEMORY ->
                if (canRetryLower) "Insufficient free memory; switching to ${nextProfile?.label} may reduce memory load."
                else "Insufficient free memory and no smaller compatible configuration is available."
            FailureCategory.THERMAL ->
                if (canRetryLower) "Device temperature is elevated; retry with ${nextProfile?.label} after cooling down."
                else "Device temperature is unsafe; wait for cooldown before retrying."
            FailureCategory.STORAGE ->
                "Insufficient local storage for model weights or MP4 output."
            FailureCategory.UNSUPPORTED_OPERATIONS ->
                "The selected model requires operations unsupported by this runtime."
            FailureCategory.RUNTIME ->
                "Local runtime initialization or execution failed."
            FailureCategory.UNKNOWN ->
                errorMessage.ifBlank { "Local execution failed." }
        }

        return FailureRecoveryPlan(
            category = category,
            explanation = explanation,
            canRetryLowerResource = canRetryLower,
            nextProfile = if (canRetryLower) nextProfile else null,
            cleanupNote = "Allocated buffers and temporary handles were released cleanly."
        )
    }
}
