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
        assertTrue(mobilePlan.capabilityCheck.unsupportedReasons.any { it.contains("does not currently support") })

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
            "EXPERIMENTAL — NOT OFFICIALLY COMPATIBLE",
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
}
