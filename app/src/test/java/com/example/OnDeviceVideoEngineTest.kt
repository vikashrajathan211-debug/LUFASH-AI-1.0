package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.EngineGenerationResult
import com.example.data.local.ChipsetVendor
import com.example.data.local.CinematicRenderPlanner
import com.example.data.local.DeviceResourceMonitor
import com.example.data.local.DeviceResourceSnapshot
import com.example.data.local.GpuFamily
import com.example.data.local.GpuHardwareInfo
import com.example.data.local.HardwareEncoderInfo
import com.example.data.local.InferenceRuntimeKind
import com.example.data.local.LocalModelManager
import com.example.data.local.LufashOnDeviceVideoEngine
import com.example.data.local.MediaTekHardwareProfiler
import com.example.data.local.ModelCompatibilityLevel
import com.example.data.local.RenderSafetyDecision
import com.example.data.local.RenderSafetyLevel
import com.example.data.local.RuntimeSupportStatus
import com.example.data.local.ThermalState
import com.example.data.model.GenerationMode
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoCreation
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
import com.example.data.repository.GuestProjectStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnDeviceVideoEngineTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("lufash_local_models", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun dimensity7050Snapshot(
        availableRamBytes: Long = 3_800L * MIB,
        availableStorageBytes: Long = 20L * GIB,
        thermalState: ThermalState = ThermalState.NOMINAL,
        batteryPercent: Int = 80,
        isCharging: Boolean = false,
        isPowerSaveMode: Boolean = false
    ): DeviceResourceSnapshot = DeviceResourceSnapshot(
        totalRamBytes = 8L * GIB,
        availableRamBytes = availableRamBytes,
        lowMemoryReported = false,
        isLowRamDevice = false,
        totalStorageBytes = 256L * GIB,
        availableStorageBytes = availableStorageBytes,
        glEsVersionMajor = 3,
        glEsVersionMinor = 2,
        glEsVersionLabel = "3.2",
        hasVulkanSupport = true,
        supportedAbis = listOf("arm64-v8a"),
        is64Bit = true,
        encoderInfo = HardwareEncoderInfo(
            supportsAvcEncoding = true,
            isHardwareAccelerated = true,
            encoderName = "c2.mtk.avc.encoder",
            supports480p = true,
            supports720p = true,
            supports1080p = true
        ),
        nnapiAvailable = true,
        socLabel = "MT6877V / Dimensity 7050",
        thermalState = thermalState,
        batteryPercent = batteryPercent,
        isCharging = isCharging,
        isPowerSaveMode = isPowerSaveMode,
        apiLevel = 35
    )

    @Test
    fun renderSafety_blocksThermalCriticalAndLowBatteryAndLowRamAndLowStorage() {
        val safe = DeviceResourceMonitor.evaluateRenderSafety(dimensity7050Snapshot(), 25L * MIB)
        assertEquals(RenderSafetyLevel.SAFE, safe.level)
        assertFalse(safe.shouldThrottle)

        val overheat = DeviceResourceMonitor.evaluateRenderSafety(
            dimensity7050Snapshot(thermalState = ThermalState.CRITICAL),
            25L * MIB
        )
        assertEquals(RenderSafetyLevel.BLOCKED, overheat.level)

        val severe = DeviceResourceMonitor.evaluateRenderSafety(
            dimensity7050Snapshot(thermalState = ThermalState.SEVERE),
            25L * MIB
        )
        assertEquals(RenderSafetyLevel.WARNING, severe.level)
        assertTrue(severe.shouldThrottle)

        val lowBattery = DeviceResourceMonitor.evaluateRenderSafety(
            dimensity7050Snapshot(batteryPercent = 5, isCharging = false),
            25L * MIB
        )
        assertEquals(RenderSafetyLevel.BLOCKED, lowBattery.level)

        val chargingLowBattery = DeviceResourceMonitor.evaluateRenderSafety(
            dimensity7050Snapshot(batteryPercent = 5, isCharging = true),
            25L * MIB
        )
        assertEquals(RenderSafetyLevel.SAFE, chargingLowBattery.level)

        val lowRam = DeviceResourceMonitor.evaluateRenderSafety(
            dimensity7050Snapshot(availableRamBytes = 100L * MIB),
            25L * MIB
        )
        assertEquals(RenderSafetyLevel.BLOCKED, lowRam.level)

        val lowStorage = DeviceResourceMonitor.evaluateRenderSafety(
            dimensity7050Snapshot(availableStorageBytes = 50L * MIB),
            60L * MIB
        )
        assertEquals(RenderSafetyLevel.BLOCKED, lowStorage.level)
    }

    @Test
    fun mediaTekProfiler_identifiesDimensity7050AndRejectsQualcommQnn() {
        assertEquals(
            ChipsetVendor.MEDIATEK,
            MediaTekHardwareProfiler.classifyChipsetVendor("MediaTek", "MT6877V", "mt6877", "k6877v1_64")
        )
        assertEquals(
            GpuFamily.ARM_MALI,
            MediaTekHardwareProfiler.classifyGpuFamily("ARM", "Mali-G68 MC4")
        )
        assertTrue(MediaTekHardwareProfiler.isDimensity7050Signature("MT6877V", "mt6877", ""))
        assertFalse(MediaTekHardwareProfiler.isDimensity7050Signature("SM8650", "qcom", ""))

        val budget = MediaTekHardwareProfiler.computeSafeAppMemoryBudget(8L * GIB, 4L * GIB)
        assertTrue("Safe budget should reserve OS memory", budget in (2L * GIB)..(3_500L * MIB))

        val gpu = GpuHardwareInfo(
            vendor = "ARM",
            renderer = "Mali-G68 MC4",
            glVersion = "OpenGL ES 3.2",
            family = GpuFamily.ARM_MALI,
            vulkanSupported = true,
            vulkanVersionLabel = "Vulkan 1.3"
        )
        val matrix = MediaTekHardwareProfiler.buildRuntimeMatrix(
            chipsetVendor = ChipsetVendor.MEDIATEK,
            gpu = gpu,
            resources = dimensity7050Snapshot(),
            safeBudgetBytes = budget
        )

        val mediaCodec = matrix.first { it.runtime == InferenceRuntimeKind.ANDROID_MEDIACODEC_HW }
        val ggml = matrix.first { it.runtime == InferenceRuntimeKind.GGML_VULKAN_MALI }
        val neuroPilot = matrix.first { it.runtime == InferenceRuntimeKind.LITERT_NEUROPILOT }
        val qnn = matrix.first { it.runtime == InferenceRuntimeKind.QUALCOMM_QNN_HEXAGON }

        assertEquals(RuntimeSupportStatus.READY_NOW, mediaCodec.status)
        assertEquals(RuntimeSupportStatus.COMPATIBLE_NEEDS_BUNDLE, ggml.status)
        assertEquals(RuntimeSupportStatus.COMPATIBLE_NEEDS_BUNDLE, neuroPilot.status)
        assertEquals(RuntimeSupportStatus.INCOMPATIBLE, qnn.status)
    }

    @Test
    fun cinematicRenderPlanner_createsTiledChunkedPlanAndFlags720p10sPhysicalVerification() {
        val budget = MediaTekHardwareProfiler.computeSafeAppMemoryBudget(8L * GIB, 4L * GIB)
        val plan = CinematicRenderPlanner.createPlan(
            resolution = VideoResolution.RES_720P,
            aspectRatio = VideoAspectRatio.RATIO_16_9,
            quality = VideoQuality.CINEMATIC,
            durationSeconds = 10,
            safeAppMemoryBudgetBytes = budget,
            referenceCount = 3
        )

        assertEquals(1280, plan.width)
        assertEquals(720, plan.height)
        assertTrue(plan.tileCountY >= 2)
        assertTrue(plan.totalChunks >= 10)
        assertTrue(plan.fitsInMemoryBudget)
        assertTrue(plan.requiresPhysicalDeviceVerification)
    }

    @Test
    fun localModelManager_gates8GbDeviceModelsHonestlyAndVerifiesSha256() {
        val snap = dimensity7050Snapshot()
        val builtIn = LocalModelManager.getSpec(LocalModelManager.BUILT_IN_ENGINE_ID)
        val sd15 = LocalModelManager.getSpec("sd15_animatediff_q4_vulkan")
        val wan = LocalModelManager.getSpec("wan_2_1_t2v_1_3b_q4")
        val ltx = LocalModelManager.getSpec("ltx_video_2b_int4")
        val svd = LocalModelManager.getSpec("svd_xt_mobile_q4")

        assertEquals(ModelCompatibilityLevel.COMPATIBLE, LocalModelManager.evaluateCompatibility(builtIn, snap).level)
        assertEquals(ModelCompatibilityLevel.LIMITED, LocalModelManager.evaluateCompatibility(sd15, snap).level)
        assertEquals(ModelCompatibilityLevel.INCOMPATIBLE, LocalModelManager.evaluateCompatibility(wan, snap).level)
        assertEquals(ModelCompatibilityLevel.INCOMPATIBLE, LocalModelManager.evaluateCompatibility(ltx, snap).level)
        assertEquals(ModelCompatibilityLevel.INCOMPATIBLE, LocalModelManager.evaluateCompatibility(svd, snap).level)
        assertFalse(LocalModelManager.canRunNeuralInference(context, sd15.id))

        val temp = File(context.cacheDir, "sample_weights.bin").apply {
            writeBytes("lufash".toByteArray(Charsets.UTF_8))
        }
        val sha = LocalModelManager.computeFileSha256(temp)
        assertEquals(64, sha.length)
        temp.delete()
    }

    @Test
    fun onDeviceEngine_refusesFakeTextToVideoAndMissingImageInputs() = runTest {
        val engine = LufashOnDeviceVideoEngine(
            resourceProvider = { dimensity7050Snapshot() },
            safetyEvaluator = { _, _ -> RenderSafetyDecision(RenderSafetyLevel.SAFE, "OK") },
            neuralRuntimeAvailable = { _, _ -> false }
        )

        val t2vResult = engine.generateVideo(
            context = context,
            request = VideoGenerationRequest(
                mode = GenerationMode.TEXT_TO_VIDEO,
                prompt = "Cinematic neon samurai duel",
                negativePrompt = "",
                cameraMovement = "",
                characterMovement = "",
                lightingStyle = "",
                durationSeconds = 5,
                aspectRatio = VideoAspectRatio.RATIO_16_9,
                resolution = VideoResolution.RES_720P,
                quality = VideoQuality.CINEMATIC,
                firstFrameUri = null,
                lastFrameUri = null,
                referenceImages = emptyList(),
                engineId = LufashOnDeviceVideoEngine.ENGINE_ID,
                ownerId = "guest_abc"
            ),
            onOperationStarted = {},
            onProgress = { _, _ -> },
            onEstimatedSecondsChanged = {},
            onReferenceStatusChanged = { _, _, _ -> },
            onTelemetryChanged = { _, _, _ -> }
        )
        assertTrue(t2vResult is EngineGenerationResult.ConfigurationRequired)

        val emptyI2vResult = engine.generateVideo(
            context = context,
            request = VideoGenerationRequest(
                mode = GenerationMode.IMAGE_TO_VIDEO,
                prompt = "Slow dolly in",
                negativePrompt = "",
                cameraMovement = "",
                characterMovement = "",
                lightingStyle = "",
                durationSeconds = 5,
                aspectRatio = VideoAspectRatio.RATIO_16_9,
                resolution = VideoResolution.RES_720P,
                quality = VideoQuality.CINEMATIC,
                firstFrameUri = null,
                lastFrameUri = null,
                referenceImages = emptyList(),
                engineId = LufashOnDeviceVideoEngine.ENGINE_ID,
                ownerId = "guest_abc"
            ),
            onOperationStarted = {},
            onProgress = { _, _ -> },
            onEstimatedSecondsChanged = {},
            onReferenceStatusChanged = { _, _, _ -> },
            onTelemetryChanged = { _, _, _ -> }
        )
        assertTrue(emptyI2vResult is EngineGenerationResult.Failure)

        val videosRoot = File(context.filesDir, "videos")
        val fakeOutputs = videosRoot.walkTopDown().filter { it.isFile && it.extension == "mp4" }.toList()
        assertTrue("No fake MP4 should ever be created", fakeOutputs.isEmpty())
    }

    @Test
    fun guestProjectStore_deletesScopedVideoOnlyAndBlocksPathTraversal() {
        val videosRoot = File(context.filesDir, "videos").apply { mkdirs() }
        val outsideFile = File(context.filesDir, "outside_secret.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val guestDir = File(videosRoot, "guest_123").apply { mkdirs() }
        val validGuestFile = File(guestDir, "local_clip.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val store = GuestProjectStore(context, "guest_123")
        val traversalCreation = store.saveCreation(
            VideoCreation(
                id = "c_traversal",
                userId = "guest_123",
                title = "Traversal",
                localFileName = "../outside_secret.mp4"
            )
        )
        store.deleteCreation(traversalCreation)
        assertTrue("Path traversal must not delete outside files", outsideFile.exists())

        val validCreation = store.saveCreation(
            VideoCreation(
                id = "c_valid",
                userId = "guest_123",
                title = "Valid",
                localFileName = "guest_123/local_clip.mp4"
            )
        )
        store.deleteCreation(validCreation)
        assertFalse("Valid isolated guest MP4 should be deleted", validGuestFile.exists())

        outsideFile.delete()
    }

    private companion object {
        const val MIB = 1024L * 1024L
        const val GIB = 1024L * 1024L * 1024L
    }
}
