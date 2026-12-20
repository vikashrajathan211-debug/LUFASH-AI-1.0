package com.example

import com.example.data.ai.LufashAiDirector
import com.example.data.ai.VideoModelRegistry
import com.example.data.ai.VideoQualityEvaluator
import com.example.data.model.GenerationMode
import com.example.data.model.ReferenceImageItem
import com.example.data.model.ReferenceRole
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoQuality
import com.example.data.model.VideoResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LufashAiDirectorTest {

    private fun makeReq(
        mode: GenerationMode = GenerationMode.TEXT_TO_VIDEO,
        prompt: String,
        durationSeconds: Int = 10,
        aspectRatio: VideoAspectRatio = VideoAspectRatio.RATIO_16_9,
        resolution: VideoResolution = VideoResolution.RES_1080P,
        referenceImages: List<ReferenceImageItem> = emptyList(),
        engineId: String = VideoModelRegistry.ENGINE_SERVER_ID
    ) = VideoGenerationRequest(
        mode = mode,
        prompt = prompt,
        negativePrompt = "",
        cameraMovement = "",
        characterMovement = "",
        lightingStyle = "",
        durationSeconds = durationSeconds,
        aspectRatio = aspectRatio,
        resolution = resolution,
        quality = VideoQuality.CINEMATIC,
        firstFrameUri = null,
        lastFrameUri = null,
        referenceImages = referenceImages,
        engineId = engineId
    )

    @Test
    fun `TEST A - prompt scanner extracts chronological multi-action sequence without inventing extra actions`() {
        val req = makeReq(
            prompt = "A man slowly walks towards the door, stops, looks back and speaks.",
            durationSeconds = 10
        )
        val analysis = LufashAiDirector.analyzePrompt(req)

        assertEquals(1, analysis.detectedCharacterCount)
        assertTrue(analysis.actions.any { it.motionType == "walking" })
        assertTrue(analysis.actions.any { it.motionType == "stop_or_stance" })
        assertTrue(analysis.actions.any { it.motionType == "head_or_body_turn" })
        assertTrue(analysis.actions.any { it.isSpeaking })
        assertTrue(analysis.objects.contains("door"))
        assertTrue(analysis.endCondition.contains("No unrequested trailing actions"))
    }

    @Test
    fun `TEST B - character scanner separates identity slots and does not fabricate unseen traits`() {
        val req = makeReq(
            mode = GenerationMode.REFERENCE_TO_VIDEO,
            prompt = "Two characters standing in a corridor.",
            referenceImages = listOf(
                ReferenceImageItem(id = "r1", uriString = "content://ref/1", role = ReferenceRole.CHARACTER),
                ReferenceImageItem(id = "r2", uriString = "content://ref/2", role = ReferenceRole.CHARACTER)
            ),
            durationSeconds = 8,
            resolution = VideoResolution.RES_720P
        )
        val analysis = LufashAiDirector.analyzePrompt(req)
        val chars = LufashAiDirector.scanCharacters(context = null, request = req, promptAnalysis = analysis)

        assertEquals(2, chars.size)
        assertEquals("CHARACTER 01", chars[0].characterId)
        assertEquals("CHARACTER 02", chars[1].characterId)
        assertTrue(chars[0].faceStructure.contains("not inferred"))
        assertTrue(chars[1].preserveIdentity)
    }

    @Test
    fun `TEST C - unassigned character stays stationary when only one character acts`() {
        val req = makeReq(
            mode = GenerationMode.CHARACTER_REFERENCE,
            prompt = "A man walks toward the door while a second character stands still.",
            referenceImages = listOf(
                ReferenceImageItem(id = "r1", uriString = "content://ref/1", role = ReferenceRole.CHARACTER),
                ReferenceImageItem(id = "r2", uriString = "content://ref/2", role = ReferenceRole.CHARACTER)
            ),
            durationSeconds = 8,
            resolution = VideoResolution.RES_720P
        )
        val analysis = LufashAiDirector.analyzePrompt(req)
        val chars = LufashAiDirector.scanCharacters(null, req, analysis)
        val plan = LufashAiDirector.buildMotionPlan(analysis, chars)

        assertEquals(2, plan.size)
        assertFalse(plan[0].remainStationaryWhenUnassigned)
        assertTrue(plan[0].assignedActions.isNotEmpty())
        assertTrue(plan[1].remainStationaryWhenUnassigned || plan[1].assignedActions.any { it.contains("stands") })
    }

    @Test
    fun `TEST D - timeline matches exact duration and frames and rejects unsupported duration honestly`() {
        val req10s = makeReq(
            prompt = "A man walks forward, stops, turns back.",
            durationSeconds = 10
        )
        val spec = VideoModelRegistry.findModel(VideoModelRegistry.ENGINE_SERVER_ID)
        val timeline10 = LufashAiDirector.buildTimelinePlan(LufashAiDirector.analyzePrompt(req10s), spec)

        assertTrue(timeline10.exactDurationAchievable)
        assertEquals(240, timeline10.totalTargetFrames)
        assertEquals(0, timeline10.segments.first().startFrame)
        assertEquals(240, timeline10.segments.last().endFrame)

        val req15s = req10s.copy(durationSeconds = 15)
        val timeline15 = LufashAiDirector.buildTimelinePlan(LufashAiDirector.analyzePrompt(req15s), spec)
        assertFalse(timeline15.exactDurationAchievable)
        assertNotNull(timeline15.durationLimitationNote)
    }

    @Test
    fun `TEST E - quality evaluator detects flicker spikes and reports affected window`() {
        val flickerDeltas = listOf(0.05, 0.06, 0.48, 0.05, 0.04)
        val result = VideoQualityEvaluator.assessFrameDeltas(flickerDeltas, durationSeconds = 10.0)
        assertTrue(result.flickerDetected)
        assertEquals("4.0s–6.0s", result.affectedWindowLabel)

        val smoothDeltas = listOf(0.08, 0.09, 0.08, 0.10, 0.09)
        val smoothResult = VideoQualityEvaluator.assessFrameDeltas(smoothDeltas, durationSeconds = 10.0)
        assertFalse(smoothResult.flickerDetected)
    }

    @Test
    fun `TEST G and I - mobile engine and unknown engine fail honestly without substitution`() {
        val mobileReq = makeReq(
            prompt = "A person walking across a courtyard.",
            durationSeconds = 5,
            resolution = VideoResolution.RES_480P,
            engineId = VideoModelRegistry.ENGINE_MOBILE_ID
        )
        val mobilePlan = LufashAiDirector.runFullPipeline(context = null, request = mobileReq)
        assertFalse(mobilePlan.capabilityCheck.isCompatible)
        assertTrue(
            mobilePlan.capabilityCheck.unsupportedReasons.contains(
                com.example.data.local.MobileDeviceCapabilityScanner.UNSUPPORTED_MESSAGE
            )
        )

        val unknownReq = mobileReq.copy(engineId = "veo_3_1")
        val unknownPlan = LufashAiDirector.runFullPipeline(context = null, request = unknownReq)
        assertFalse(unknownPlan.capabilityCheck.isCompatible)
        assertTrue(unknownPlan.capabilityCheck.unsupportedReasons.any { it.contains("not registered") })
    }

    @Test
    fun `experimental mode states and low-resource crash guards report truthfully`() {
        assertEquals("FULLY COMPATIBLE", com.example.data.local.CompatibilityVerdict.COMPATIBLE.label)
        assertEquals("LIMITED COMPATIBILITY", com.example.data.local.CompatibilityVerdict.PARTIALLY_COMPATIBLE.label)
        assertEquals(
            "EXPERIMENTAL MODE",
            com.example.data.local.CompatibilityVerdict.EXPERIMENTAL_MODE.label
        )
        assertEquals(
            "VIDEO MODEL NOT AVAILABLE",
            com.example.data.local.CompatibilityVerdict.NOT_COMPATIBLE.label
        )

        val safeProfile = com.example.data.local.MobileDeviceCapabilityScanner.buildLowResourceProfile(
            tier = com.example.data.local.DeviceCapabilityTier.LOW,
            vulkanSupported = false,
            availableRamBytes = 400L * 1024L * 1024L,
            lowRamDevice = true,
            thermalStateLabel = "Nominal"
        )
        assertEquals(VideoResolution.RES_480P, safeProfile.targetResolution)
        assertEquals(12, safeProfile.targetFps)
        assertEquals(1, safeProfile.batchSize)
        assertTrue(safeProfile.lowMemoryRisk)
        assertTrue(safeProfile.thermalSafe)
        assertTrue(safeProfile.honestyNote.contains("cannot make an unsupported or unbundled"))

        val criticalThermal = com.example.data.local.MobileDeviceCapabilityScanner.buildLowResourceProfile(
            tier = com.example.data.local.DeviceCapabilityTier.MEDIUM,
            vulkanSupported = true,
            availableRamBytes = 3L * 1024L * 1024L * 1024L,
            lowRamDevice = false,
            thermalStateLabel = "Critical"
        )
        assertFalse(criticalThermal.thermalSafe)
        assertNotNull(criticalThermal.thermalWarning)
    }

    @Test
    fun `universal runtime selection, adaptive profiles, and failure recovery classify honestly`() {
        // Priority order: WebGPU -> WebGL -> WASM CPU -> Native Android Acceleration
        val webGpuChosen = com.example.data.local.SmartRuntimeSelector.selectBestRuntime(
            vulkanSupported = true,
            nnapiAvailable = true,
            neuralRuntimeBundled = true,
            isBrowserEnvironment = true,
            webGpuAvailable = true,
            webGlAvailable = true,
            wasmAvailable = true,
            modelSupportsWebGpu = true,
            modelSupportsWebGl = true,
            modelSupportsWasm = true
        )
        assertEquals(com.example.data.local.RuntimeCandidateKind.WEBGPU, webGpuChosen.selectedKind)

        // Respects model-specific compatibility: skips WebGPU if model doesn't support it
        val webGlChosen = com.example.data.local.SmartRuntimeSelector.selectBestRuntime(
            vulkanSupported = false,
            nnapiAvailable = false,
            neuralRuntimeBundled = false,
            isBrowserEnvironment = true,
            webGpuAvailable = true,
            webGlAvailable = true,
            wasmAvailable = true,
            modelSupportsWebGpu = false,
            modelSupportsWebGl = true,
            modelSupportsWasm = true
        )
        assertEquals(com.example.data.local.RuntimeCandidateKind.WEBGL, webGlChosen.selectedKind)

        // Native Android APK with no bundled neural runtime reports null truthfully
        val noNativeRuntime = com.example.data.local.SmartRuntimeSelector.selectBestRuntime(
            vulkanSupported = true,
            nnapiAvailable = true,
            neuralRuntimeBundled = false
        )
        assertEquals(null, noNativeRuntime.selectedKind)

        // Adaptive profile strictly based on hardware metrics (no manufacturer/model names)
        val gb = 1024L * 1024L * 1024L
        assertEquals(
            com.example.data.local.AdaptiveModelProfile.LOW_RESOURCE,
            com.example.data.local.SmartRuntimeSelector.selectAdaptiveProfile(
                is64Bit = true, totalRamBytes = 4L * gb, availableRamBytes = 2L * gb,
                vulkanSupported = false, lowRamDevice = false, availableStorageBytes = 5L * gb, thermalSafe = true
            )
        )
        assertEquals(
            com.example.data.local.AdaptiveModelProfile.MEDIUM_RESOURCE,
            com.example.data.local.SmartRuntimeSelector.selectAdaptiveProfile(
                is64Bit = true, totalRamBytes = 8L * gb, availableRamBytes = 3L * gb,
                vulkanSupported = true, lowRamDevice = false, availableStorageBytes = 6L * gb, thermalSafe = true
            )
        )
        assertEquals(
            com.example.data.local.AdaptiveModelProfile.HIGH_PERFORMANCE,
            com.example.data.local.SmartRuntimeSelector.selectAdaptiveProfile(
                is64Bit = true, totalRamBytes = 12L * gb, availableRamBytes = 6L * gb,
                vulkanSupported = true, lowRamDevice = false, availableStorageBytes = 10L * gb, thermalSafe = true
            )
        )

        // Failure recovery classification
        val modelMissing = com.example.data.local.LocalFailureRecovery.classify(
            errorMessage = "No native neural video runtime is bundled in this APK.",
            currentProfile = com.example.data.local.AdaptiveModelProfile.HIGH_PERFORMANCE,
            runtimeBundled = false,
            modelInstalled = false
        )
        assertEquals(com.example.data.local.FailureCategory.MODEL_COMPATIBILITY, modelMissing.category)
        assertFalse(modelMissing.canRetryLowerResource)

        val memRetry = com.example.data.local.LocalFailureRecovery.classify(
            errorMessage = "Out of memory during allocation.",
            currentProfile = com.example.data.local.AdaptiveModelProfile.MEDIUM_RESOURCE,
            runtimeBundled = true,
            modelInstalled = true
        )
        assertEquals(com.example.data.local.FailureCategory.MEMORY, memRetry.category)
        assertTrue(memRetry.canRetryLowerResource)
        assertEquals(com.example.data.local.AdaptiveModelProfile.LOW_RESOURCE, memRetry.nextProfile)

        val thermalNoRetry = com.example.data.local.LocalFailureRecovery.classify(
            errorMessage = "Critical thermal limit reached.",
            currentProfile = com.example.data.local.AdaptiveModelProfile.LOW_RESOURCE,
            runtimeBundled = true,
            modelInstalled = true
        )
        assertEquals(com.example.data.local.FailureCategory.THERMAL, thermalNoRetry.category)
        assertFalse(thermalNoRetry.canRetryLowerResource)

        val storageErr = com.example.data.local.LocalFailureRecovery.classify(
            errorMessage = "Not enough storage space for MP4 output.",
            currentProfile = com.example.data.local.AdaptiveModelProfile.HIGH_PERFORMANCE,
            runtimeBundled = true,
            modelInstalled = true
        )
        assertEquals(com.example.data.local.FailureCategory.STORAGE, storageErr.category)
        assertFalse(storageErr.canRetryLowerResource)
    }

    @Test
    fun `ram profiles, enhanced mode hardware gate, dynamic quality, and smart memory manager work safely`() {
        val gb = 1024L * 1024L * 1024L
        val mb = 1024L * 1024L

        // All 5 RAM-based optimization profiles
        assertEquals(
            com.example.data.local.RamPerformanceProfile.MINIMUM_RESOURCE,
            com.example.data.local.RamProfileSelector.selectProfile(3L * gb)
        )
        assertEquals(
            com.example.data.local.RamPerformanceProfile.BASIC_VIDEO,
            com.example.data.local.RamProfileSelector.selectProfile(5L * gb)
        )
        assertEquals(
            com.example.data.local.RamPerformanceProfile.ENHANCED_VIDEO,
            com.example.data.local.RamProfileSelector.selectProfile(7L * gb)
        )
        assertEquals(
            com.example.data.local.RamPerformanceProfile.HIGH_PERFORMANCE,
            com.example.data.local.RamProfileSelector.selectProfile(8L * gb)
        )
        assertEquals(
            com.example.data.local.RamPerformanceProfile.ADVANCED_PERFORMANCE,
            com.example.data.local.RamProfileSelector.selectProfile(16L * gb)
        )

        // 8GB RAM device whose GPU/runtime/model tests failed must NOT enable Enhanced Mode
        val gated8Gb = com.example.data.local.DynamicQualitySelector.buildPlan(
            totalRamBytes = 8L * gb,
            availableRamBytes = 5L * gb,
            lowRamDevice = false,
            thermalSafe = true,
            vulkanSupported = false,
            runtimeBundled = false,
            modelInstalled = false,
            installedModelName = null,
            hardwareTestsPassed = false
        )
        assertEquals(com.example.data.local.RamPerformanceProfile.HIGH_PERFORMANCE, gated8Gb.ramProfile)
        assertFalse(gated8Gb.enhancedModeEnabled)
        assertEquals(1, gated8Gb.safeBatchSize)
        assertTrue(gated8Gb.safeAiBudgetBytes < 5L * gb) // Never allocates all available RAM
        assertTrue(gated8Gb.statusNote.contains("RAM alone does not guarantee"))

        // 12GB RAM device passing all real hardware checks gets best supported quality & safe budget
        val full12Gb = com.example.data.local.DynamicQualitySelector.buildPlan(
            totalRamBytes = 12L * gb,
            availableRamBytes = 8L * gb,
            lowRamDevice = false,
            thermalSafe = true,
            vulkanSupported = true,
            runtimeBundled = true,
            modelInstalled = true,
            installedModelName = "test_model_q4.bin",
            hardwareTestsPassed = true,
            modelSupportedResolutions = listOf(VideoResolution.RES_480P, VideoResolution.RES_720P, VideoResolution.RES_1080P),
            modelSupportsImageToVideo = true,
            modelSupportsCharacterConsistency = true
        )
        assertTrue(full12Gb.enhancedModeEnabled)
        assertEquals(VideoResolution.RES_1080P, full12Gb.targetResolution)
        assertEquals(24, full12Gb.targetFps)
        assertTrue(full12Gb.enableImageToVideo)
        assertTrue(full12Gb.enableReferenceCharacterConsistency)
        assertTrue(full12Gb.safeAiBudgetBytes < 8L * gb)
        assertEquals(
            com.example.data.local.QualityPriority.GENUINE_VIDEO_GENERATION,
            full12Gb.priorities.first()
        )
        assertEquals(
            com.example.data.local.QualityPriority.PROCESSING_SPEED,
            full12Gb.priorities.last()
        )

        // SmartMemoryManager pressure handling and preserved results
        val mm = com.example.data.local.SmartMemoryManager(initialBatchSize = 4)
        mm.recordPartialResult("clip_partial_01.mp4")
        mm.registerTempBuffer(java.nio.ByteBuffer.allocateDirect(1024))

        val healthy = mm.evaluate(availableRamBytes = 3L * gb, lowMemoryFlag = false)
        assertEquals(com.example.data.local.SmartMemoryAction.CONTINUE, healthy.action)
        assertEquals(4, healthy.recommendedBatchSize)

        val reduced = mm.evaluate(availableRamBytes = 1000L * mb, lowMemoryFlag = false)
        assertEquals(com.example.data.local.SmartMemoryAction.REDUCE_BATCH, reduced.action)
        assertEquals(2, reduced.recommendedBatchSize)

        val stopped = mm.evaluate(availableRamBytes = 400L * mb, lowMemoryFlag = true)
        assertEquals(com.example.data.local.SmartMemoryAction.SAFE_STOP, stopped.action)
        assertEquals(1, stopped.recommendedBatchSize)
        assertTrue(stopped.preservedResults.contains("clip_partial_01.mp4"))
    }
}
