package com.example.data.local

import android.content.Context
import android.os.Build
import com.example.data.ai.EngineGenerationResult
import com.example.data.ai.EngineInfo
import com.example.data.ai.VideoGenerationEngine
import com.example.data.ai.VideoModelRegistry
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.ReferenceUploadStatus
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResolution

enum class DeviceCapabilityTier(val label: String, val note: String) {
    LOW(
        "Low Capability Category",
        "Category only (not guaranteed): suitable only for ultra-lightweight quantized models at low resolution if supported."
    ),
    MEDIUM(
        "Medium Capability Category",
        "Category only (not guaranteed): may support compact quantized local models when RAM and thermal headroom permit."
    ),
    HIGH(
        "High Capability Category",
        "Category only (not guaranteed): highest available mobile hardware tier for compatible local inference."
    )
}

enum class CompatibilityVerdict(val label: String) {
    COMPATIBLE("Compatible"),
    PARTIALLY_COMPATIBLE("Partially Compatible"),
    NOT_COMPATIBLE("Not Compatible")
}

data class MobileDeviceCapabilityReport(
    val manufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val browserCompatibility: String,
    val cpuArchitecture: String,
    val cpuCores: Int,
    val totalRamLabel: String,
    val availableRamLabel: String,
    val lowRamDevice: Boolean,
    val gpuLabel: String,
    val vulkanSupported: Boolean,
    val nnapiLabel: String,
    val webGpuStatus: String,
    val webAssemblyStatus: String,
    val onnxRuntimeWebStatus: String,
    val availableStorageLabel: String,
    val thermalStatus: String,
    val codecSummary: String,
    val tier: DeviceCapabilityTier,
    val verdict: CompatibilityVerdict,
    val serverVerdict: CompatibilityVerdict,
    val recommendedProfile: String,
    val generativeRuntimeBundled: Boolean,
    val installedNeuralModelName: String?,
    val supportsLocalGenerativeVideo: Boolean,
    val compatibilityMessage: String,
    val serverCompatibilityMessage: String
)

/**
 * Universal Android device capability scanner.
 * Works across OPPO, Samsung, OnePlus, Xiaomi, Redmi, Vivo, Realme, Motorola,
 * Google Pixel, and any other Android device without hardcoding a phone model.
 * Reports unavailable capabilities truthfully instead of inventing values.
 */
object MobileDeviceCapabilityScanner {
    const val UNSUPPORTED_MESSAGE = "Your device does not currently support this local video-generation model."

    fun scan(context: Context): MobileDeviceCapabilityReport {
        val appContext = context.applicationContext
        val compat = DeviceCompatibilityScanner.scanDevice(appContext)
        val resources = DeviceResourceMonitor.captureSnapshot(appContext)
        val snap = compat.snapshot

        val manufacturer = snap.manufacturer.trim().ifBlank { "Unavailable" }
        val model = snap.model.trim().ifBlank { "Unavailable" }
        val deviceModel = listOf(manufacturer, model)
            .filter { it != "Unavailable" }
            .joinToString(" ")
            .ifBlank { "Unavailable" }

        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val totalRamGb = if (snap.totalRamBytes > 0L) {
            snap.totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        } else {
            0.0
        }
        val is64Bit = snap.supportedAbis.any { it.contains("64") }
        val tier = when {
            !is64Bit || snap.isLowRamDevice || totalRamGb < 5.5 -> DeviceCapabilityTier.LOW
            totalRamGb < 9.5 || !snap.hasVulkanSupport -> DeviceCapabilityTier.MEDIUM
            else -> DeviceCapabilityTier.HIGH
        }

        val recommendedProfile = when (tier) {
            DeviceCapabilityTier.LOW -> "Lightweight profile · 480p max (requires compatible local runtime)"
            DeviceCapabilityTier.MEDIUM -> "Balanced compact profile · 480p target (requires compatible local runtime)"
            DeviceCapabilityTier.HIGH -> "Expanded profile · highest supported local setting (requires compatible local runtime)"
        }

        val activeId = LocalModelManager.getActiveModelId(appContext)
        val installedNeural = LocalModelManager.listInstalledRecords(appContext)
            .values
            .firstOrNull { it.modelId == activeId }
            ?: LocalModelManager.listInstalledRecords(appContext).values.firstOrNull()

        val runtimeBundled = LocalModelManager.IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED
        val supportsGenerative = runtimeBundled && installedNeural != null && tier != DeviceCapabilityTier.LOW

        val mobileVerdict = when {
            supportsGenerative && tier == DeviceCapabilityTier.HIGH -> CompatibilityVerdict.COMPATIBLE
            supportsGenerative -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            runtimeBundled && tier != DeviceCapabilityTier.LOW -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            else -> CompatibilityVerdict.NOT_COMPATIBLE
        }

        val hasMediaCodecVideo = snap.codecs.any { it.isSupported }
        val hasNetworkHardware = snap.androidApiLevel >= 24 && is64Bit
        val serverVerdict = when {
            hasNetworkHardware && hasMediaCodecVideo -> CompatibilityVerdict.COMPATIBLE
            hasNetworkHardware || hasMediaCodecVideo -> CompatibilityVerdict.PARTIALLY_COMPATIBLE
            else -> CompatibilityVerdict.NOT_COMPATIBLE
        }

        val compatibilityMessage = when {
            !runtimeBundled -> "$UNSUPPORTED_MESSAGE No native neural video-generation runtime (Vulkan/ONNX/ggml diffusion engine) is bundled in this Android build."
            installedNeural == null -> "$UNSUPPORTED_MESSAGE No compatible local generative video model weights are downloaded on this device."
            tier == DeviceCapabilityTier.LOW -> "$UNSUPPORTED_MESSAGE Detected RAM or CPU architecture does not meet minimum safe local inference requirements."
            else -> "Compatible local runtime and weights detected. Final frame generation still depends on live thermal and memory headroom."
        }

        val serverCompatibilityMessage = when (serverVerdict) {
            CompatibilityVerdict.COMPATIBLE -> "This Android device can connect to your Lufash 1.0.0 Server, send prompts/media, track real task status, and play exported MP4 videos."
            CompatibilityVerdict.PARTIALLY_COMPATIBLE -> "This device can connect to your Lufash 1.0.0 Server, though hardware video codec playback may be limited."
            CompatibilityVerdict.NOT_COMPATIBLE -> "Hardware video decoding or Android version requirements for Lufash 1.0.0 Server were not confirmed."
        }

        val supportedCodecs = snap.codecs.filter { it.isSupported }.joinToString(", ") {
            val tag = if (it.isHardwareAccelerated) "HW" else "SW"
            "${it.label.substringBefore(" ")} ($tag)"
        }.ifBlank { "Unavailable" }

        val androidVer = if (snap.androidRelease.isNotBlank() && snap.androidApiLevel > 0) {
            "Android ${snap.androidRelease} (API ${snap.androidApiLevel})"
        } else {
            "Unavailable"
        }

        return MobileDeviceCapabilityReport(
            manufacturer = manufacturer,
            deviceModel = deviceModel,
            androidVersion = androidVer,
            browserCompatibility = "Native Android App (browser engine APIs unavailable)",
            cpuArchitecture = snap.supportedAbis.joinToString(", ").ifBlank { "Unavailable" },
            cpuCores = cpuCores,
            totalRamLabel = if (snap.totalRamBytes > 0L) DeviceCompatibilityScanner.formatBytes(snap.totalRamBytes) else "Unavailable",
            availableRamLabel = if (snap.availableRamBytes > 0L) DeviceCompatibilityScanner.formatBytes(snap.availableRamBytes) else "Unavailable",
            lowRamDevice = snap.isLowRamDevice,
            gpuLabel = if (snap.glEsVersionLabel.isNotBlank()) "OpenGL ES ${snap.glEsVersionLabel}" else "Unavailable",
            vulkanSupported = snap.hasVulkanSupport,
            nnapiLabel = resources.npuAccelerationLabel.ifBlank { "Unavailable" },
            webGpuStatus = "Unavailable (native Android app; WebGPU applies to browsers only)",
            webAssemblyStatus = "Unavailable (native Android app; WebAssembly applies to browsers only)",
            onnxRuntimeWebStatus = "Unavailable (native Android app; ONNX Runtime Web applies to browsers only)",
            availableStorageLabel = if (snap.totalStorageBytes > 0L) {
                "${DeviceCompatibilityScanner.formatBytes(snap.availableStorageBytes)} free / ${DeviceCompatibilityScanner.formatBytes(snap.totalStorageBytes)}"
            } else {
                "Unavailable"
            },
            thermalStatus = resources.thermalState.label.ifBlank { "Unavailable" },
            codecSummary = supportedCodecs,
            tier = tier,
            verdict = mobileVerdict,
            serverVerdict = serverVerdict,
            recommendedProfile = recommendedProfile,
            generativeRuntimeBundled = runtimeBundled,
            installedNeuralModelName = installedNeural?.fileName,
            supportsLocalGenerativeVideo = supportsGenerative,
            compatibilityMessage = compatibilityMessage,
            serverCompatibilityMessage = serverCompatibilityMessage
        )
    }
}

/**
 * ENGINE 2: LUFASH 1.0.0 — MOBILE DEVICE.
 *
 * Strictly on-device, zero external server, zero third-party providers, zero cloud fallback.
 * Never substitutes zoom animations, pan effects, slideshows, repeated frames, or artificial
 * transitions in place of genuine generative AI video inference.
 */
class LufashMobileDeviceEngine : VideoGenerationEngine {

    override val info: EngineInfo
        get() = EngineInfo(
            id = VideoModelRegistry.ENGINE_MOBILE_ID,
            displayName = "LUFASH 1.0.0 — MOBILE DEVICE",
            description = "On-device smartphone inference only · Zero server · Zero cloud fallback",
            isConfigured = LocalModelManager.IS_NEURAL_DIFFUSION_RUNTIME_BUNDLED,
            supportedResolutions = listOf(VideoResolution.RES_480P),
            maxReferenceImages = 0,
            isOnDevice = true,
            supportsOffline = true,
            provider = "lufash_mobile",
            supportsCancel = true,
            supportsNativeAudio = false,
            supportsProgressPercent = false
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
    ): EngineGenerationResult {
        onTelemetryChanged("SCANNING_DEVICE", null, null)
        onProgress(null, "Scanning device hardware capabilities...")
        val report = MobileDeviceCapabilityScanner.scan(context)

        onTelemetryChanged("CHECKING_COMPATIBILITY", null, null)
        onProgress(null, "Checking local model compatibility...")
        onEstimatedSecondsChanged(null)

        if (!report.supportsLocalGenerativeVideo) {
            return EngineGenerationResult.ConfigurationRequired(
                engineName = info.displayName,
                title = "Not Compatible",
                guidance = report.compatibilityMessage +
                    " Zoom animations, slideshows, and cloud fallback are disabled."
            )
        }

        // Honest stop if no real frame synthesis backend is linked at runtime.
        return EngineGenerationResult.Failure(
            message = MobileDeviceCapabilityScanner.UNSUPPORTED_MESSAGE
        )
    }

    companion object {
        val LOCAL_STAGES: List<Pair<String, String>> = listOf(
            "SCANNING_DEVICE" to "Scanning Device",
            "CHECKING_COMPATIBILITY" to "Checking Compatibility",
            "LOADING_MODEL" to "Loading Model",
            "PREPARING_MEMORY" to "Preparing Memory",
            "PROCESSING" to "Processing",
            "GENERATING_FRAMES" to "Generating Frames",
            "RENDERING" to "Rendering",
            "EXPORTING_MP4" to "Exporting MP4"
        )
    }
}
