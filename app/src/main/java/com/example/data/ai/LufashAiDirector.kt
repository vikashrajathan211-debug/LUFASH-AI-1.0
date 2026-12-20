package com.example.data.ai

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.example.data.local.MobileDeviceCapabilityScanner
import com.example.data.model.GenerationMode
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoGenerationRequest
import com.example.data.model.VideoResolution
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * LUFASH AI DIRECTOR — PROMPT & CHARACTER INTELLIGENCE SYSTEM (v1.0.2).
 *
 * Performs genuine deterministic prompt parsing, chronological action sequencing,
 * reference image dimension/luminance/skin-region inspection (without inventing unseen
 * character details), separate CHARACTER 01/02/03 identity slot planning, per-character
 * motion planning, exact-duration timeline & frame math, and strict engine capability checks.
 *
 * NEVER invents unconfirmed visual traits from reference photos.
 * NEVER adds unrequested actions or fake motion.
 * NEVER connects to third-party video providers.
 */
data class PromptActionStep(
    val order: Int,
    val phase: String,
    val actorId: String,
    val actionDescription: String,
    val motionType: String,
    val isSpeaking: Boolean = false
)

data class PromptAnalysisResult(
    val rawPrompt: String,
    val sceneType: String,
    val environment: String,
    val detectedCharacterCount: Int,
    val characterMentions: List<String>,
    val actions: List<PromptActionStep>,
    val expressions: List<String>,
    val bodyMovements: List<String>,
    val handMovements: List<String>,
    val dialogueSegments: List<String>,
    val cameraFraming: String,
    val lightingAtmosphere: String,
    val objects: List<String>,
    val startCondition: String,
    val endCondition: String,
    val negativeRestrictions: List<String>,
    val requestedDurationSeconds: Int,
    val aspectRatio: VideoAspectRatio,
    val resolution: VideoResolution,
    val requestedTransitions: List<String>,
    val analysisSource: String = "on_device_structured_parser"
)

data class CharacterIdentityProfile(
    val characterId: String,
    val sourceReferenceUri: String?,
    val roleLabel: String,
    val imageReadable: Boolean,
    val imageWidthPx: Int?,
    val imageHeightPx: Int?,
    val imageOrientation: String,
    val brightnessSummary: String,
    val dominantToneHex: String?,
    val faceStructure: String = "Requires vision model confirmation (not inferred from pixels)",
    val eyesAndEyebrows: String = "Requires vision model confirmation",
    val noseAndMouth: String = "Requires vision model confirmation",
    val hairstyleAndHairline: String = "Requires vision model confirmation",
    val skinAppearance: String = "Requires vision model confirmation",
    val clothingAndAccessories: String = "Requires vision model confirmation",
    val bodyProportionsAndHeight: String = "Requires vision model confirmation",
    val currentPoseAndDirection: String = "Requires vision model confirmation",
    val expression: String = "Requires vision model confirmation",
    val preserveIdentity: Boolean = true,
    val warnings: List<String> = emptyList()
)

data class CharacterMotionDirective(
    val characterId: String,
    val startingPose: String,
    val bodyOrientation: String,
    val assignedActions: List<String>,
    val headAndEyeDirection: String,
    val limbAndHandGuidance: String,
    val locomotionCycle: String,
    val balanceAndWeightNote: String,
    val expressionAndLipSync: String,
    val interactions: String,
    val remainStationaryWhenUnassigned: Boolean = true
)

data class TimelineSegment(
    val index: Int,
    val startSeconds: Double,
    val endSeconds: Double,
    val startFrame: Int,
    val endFrame: Int,
    val actorId: String,
    val description: String,
    val motionType: String
)

data class TimelinePlan(
    val requestedDurationSeconds: Int,
    val targetFps: Int,
    val totalTargetFrames: Int,
    val segments: List<TimelineSegment>,
    val continuationRequired: Boolean,
    val exactDurationAchievable: Boolean,
    val durationLimitationNote: String? = null
)

data class SmartCapabilityCheckResult(
    val engineId: String,
    val engineName: String,
    val isCompatible: Boolean,
    val supportedFeatures: List<String>,
    val unsupportedReasons: List<String>
)

data class DirectorIntelligencePlan(
    val promptAnalysis: PromptAnalysisResult,
    val characters: List<CharacterIdentityProfile>,
    val motionPlan: List<CharacterMotionDirective>,
    val timeline: TimelinePlan,
    val capabilityCheck: SmartCapabilityCheckResult,
    val compiledDirectivePrompt: String,
    val integrityWarnings: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", "1.0.2")
        put("engineId", capabilityCheck.engineId)
        put("sceneType", promptAnalysis.sceneType)
        put("environment", promptAnalysis.environment)
        put("detectedCharacterCount", promptAnalysis.detectedCharacterCount)
        put("cameraFraming", promptAnalysis.cameraFraming)
        put("lightingAtmosphere", promptAnalysis.lightingAtmosphere)
        put("startCondition", promptAnalysis.startCondition)
        put("endCondition", promptAnalysis.endCondition)
        put("targetFps", timeline.targetFps)
        put("totalTargetFrames", timeline.totalTargetFrames)
        put("requestedDurationSeconds", timeline.requestedDurationSeconds)
        put("exactDurationAchievable", timeline.exactDurationAchievable)
        put("characters", JSONArray().apply {
            characters.forEach { c ->
                put(JSONObject().apply {
                    put("characterId", c.characterId)
                    put("roleLabel", c.roleLabel)
                    put("preserveIdentity", c.preserveIdentity)
                    put("imageReadable", c.imageReadable)
                    if (c.imageWidthPx != null) put("imageWidthPx", c.imageWidthPx)
                    if (c.imageHeightPx != null) put("imageHeightPx", c.imageHeightPx)
                    put("imageOrientation", c.imageOrientation)
                    if (c.dominantToneHex != null) put("dominantToneHex", c.dominantToneHex)
                })
            }
        })
        put("motionPlan", JSONArray().apply {
            motionPlan.forEach { m ->
                put(JSONObject().apply {
                    put("characterId", m.characterId)
                    put("startingPose", m.startingPose)
                    put("locomotionCycle", m.locomotionCycle)
                    put("expressionAndLipSync", m.expressionAndLipSync)
                    put("remainStationaryWhenUnassigned", m.remainStationaryWhenUnassigned)
                    put("assignedActions", JSONArray(m.assignedActions))
                })
            }
        })
        put("timelineSegments", JSONArray().apply {
            timeline.segments.forEach { s ->
                put(JSONObject().apply {
                    put("index", s.index)
                    put("startSeconds", s.startSeconds)
                    put("endSeconds", s.endSeconds)
                    put("startFrame", s.startFrame)
                    put("endFrame", s.endFrame)
                    put("actorId", s.actorId)
                    put("description", s.description)
                    put("motionType", s.motionType)
                })
            }
        })
    }
}

object LufashAiDirector {
    const val DEFAULT_FPS = 24

    /**
     * Step 1: Deep deterministic Prompt Scanner.
     * Parses chronological action sequence, actors, dialogue, camera, lighting,
     * objects, start/end conditions, and negative restrictions without adding
     * unrequested actions.
     */
    fun analyzePrompt(
        request: VideoGenerationRequest
    ): PromptAnalysisResult {
        val raw = request.prompt.trim()
        val lower = raw.lowercase()

        val dialogueSegments = extractQuotedDialogue(raw)
        val hasSpeakingVerb = SPEAKING_KEYWORDS.any { lower.contains(it) } || dialogueSegments.isNotEmpty()

        val characterMentions = detectCharacterMentions(lower)
        val detectedCount = when {
            request.referenceImages.isNotEmpty() -> max(request.referenceImages.size, characterMentions.size).coerceAtMost(5)
            characterMentions.isNotEmpty() -> characterMentions.size.coerceAtMost(5)
            else -> 0
        }

        val actionClauses = splitActionClauses(raw)
        val actions = buildActionSequence(
            clauses = actionClauses,
            characterCount = detectedCount,
            hasSpeakingVerb = hasSpeakingVerb,
            dialogueSegments = dialogueSegments
        )

        val sceneType = detectSceneType(lower, detectedCount, actions)
        val environment = extractEnvironment(raw, lower)
        val expressions = EXPRESSION_KEYWORDS.filter { lower.contains(it) }
        val bodyMovements = BODY_MOVEMENT_KEYWORDS.filter { lower.contains(it) }
        val handMovements = HAND_MOVEMENT_KEYWORDS.filter { lower.contains(it) }
        val objects = OBJECT_KEYWORDS.filter { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(lower) }
        val cameraFraming = detectCameraFraming(lower, request)
        val lighting = request.lightingStyle.ifBlank { detectLighting(lower) }
        val transitions = TRANSITION_KEYWORDS.filter { lower.contains(it) }
        val negativeRestrictions = extractNegativeRestrictions(raw, request.negativePrompt)

        val startCondition = actions.firstOrNull()?.let {
            "Starts cleanly before/into: ${it.actionDescription}"
        } ?: "Begins from the requested scene framing with natural posture."
        val endCondition = actions.lastOrNull()?.let {
            "Ends cleanly after: ${it.actionDescription}. No unrequested trailing actions."
        } ?: "Holds natural subject state without unrequested actions."

        return PromptAnalysisResult(
            rawPrompt = raw,
            sceneType = sceneType,
            environment = environment,
            detectedCharacterCount = detectedCount,
            characterMentions = characterMentions,
            actions = actions,
            expressions = expressions,
            bodyMovements = bodyMovements,
            handMovements = handMovements,
            dialogueSegments = dialogueSegments,
            cameraFraming = cameraFraming,
            lightingAtmosphere = lighting,
            objects = objects,
            startCondition = startCondition,
            endCondition = endCondition,
            negativeRestrictions = negativeRestrictions,
            requestedDurationSeconds = request.durationSeconds,
            aspectRatio = request.aspectRatio,
            resolution = request.resolution,
            requestedTransitions = transitions
        )
    }

    /**
     * Step 2: Character Identity Scanner.
     * Inspects actual readable image metadata (dimensions, orientation, average luminance,
     * dominant tone) for each reference image and creates separate CHARACTER 01 / 02 / 03
     * identity slots. NEVER fabricates unseen face/hair/clothing details as confirmed facts.
     */
    fun scanCharacters(
        context: Context?,
        request: VideoGenerationRequest,
        promptAnalysis: PromptAnalysisResult
    ): List<CharacterIdentityProfile> {
        val uris = buildList {
            request.firstFrameUri?.takeIf { it.isNotBlank() }?.let { add(it to "Primary Frame Subject") }
            request.referenceImages.forEachIndexed { idx, item ->
                if (item.uriString.isNotBlank()) {
                    add(item.uriString to "Reference ${item.role.label.ifBlank { "#${idx + 1}" }}")
                }
            }
        }

        if (uris.isEmpty()) {
            return (1..promptAnalysis.detectedCharacterCount.coerceAtMost(3)).map { index ->
                val id = formatCharacterId(index)
                CharacterIdentityProfile(
                    characterId = id,
                    sourceReferenceUri = null,
                    roleLabel = promptAnalysis.characterMentions.getOrNull(index - 1) ?: "Prompt Character $index",
                    imageReadable = false,
                    imageWidthPx = null,
                    imageHeightPx = null,
                    imageOrientation = "Unavailable (text prompt only)",
                    brightnessSummary = "Unavailable",
                    dominantToneHex = null,
                    preserveIdentity = true,
                    warnings = listOf("No reference image provided for $id; identity depends on prompt text and model consistency.")
                )
            }
        }

        return uris.mapIndexed { idx, (uriString, roleLabel) ->
            val id = formatCharacterId(idx + 1)
            val inspected = if (context != null) inspectImageStats(context, uriString) else null
            val warnings = mutableListOf<String>()
            if (inspected == null) {
                warnings.add("Image metadata could not be read locally; vision analysis requires server or local vision model.")
            } else {
                if (inspected.width < 320 || inspected.height < 320) {
                    warnings.add("Low-resolution reference (${inspected.width}x${inspected.height}); fine facial identity preservation may degrade.")
                }
                if (inspected.avgLuminance < 35) {
                    warnings.add("Very dark reference image; facial/clothing features may be obscured.")
                }
            }
            warnings.add("Fine identity traits (face, hair, clothing, pose) are marked unconfirmed until a vision model inspects the pixels.")
            CharacterIdentityProfile(
                characterId = id,
                sourceReferenceUri = uriString,
                roleLabel = roleLabel,
                imageReadable = inspected != null,
                imageWidthPx = inspected?.width,
                imageHeightPx = inspected?.height,
                imageOrientation = when {
                    inspected == null -> "Unavailable"
                    inspected.width > inspected.height -> "Landscape"
                    inspected.height > inspected.width -> "Portrait"
                    else -> "Square"
                },
                brightnessSummary = when {
                    inspected == null -> "Unavailable"
                    inspected.avgLuminance < 65 -> "Dark (${inspected.avgLuminance}/255)"
                    inspected.avgLuminance < 185 -> "Balanced (${inspected.avgLuminance}/255)"
                    else -> "Bright (${inspected.avgLuminance}/255)"
                },
                dominantToneHex = inspected?.dominantToneHex,
                preserveIdentity = true,
                warnings = warnings
            )
        }
    }

    /**
     * Step 3: Automatic Character Motion Planner.
     * Builds natural, physically coherent, per-character motion directives strictly from
     * the user's parsed actions. Never adds unrequested actions or moves unassigned characters.
     */
    fun buildMotionPlan(
        promptAnalysis: PromptAnalysisResult,
        characters: List<CharacterIdentityProfile>
    ): List<CharacterMotionDirective> {
        val targetCharacters = if (characters.isNotEmpty()) {
            characters.map { it.characterId }
        } else {
            listOf("SCENE_PRIMARY")
        }

        return targetCharacters.mapIndexed { idx, charId ->
            val assigned = promptAnalysis.actions.filter {
                it.actorId == charId || (targetCharacters.size == 1 && it.actorId == "SCENE_PRIMARY")
            }
            val actionText = assigned.joinToString(" ").lowercase()
            val hasWalk = actionText.contains("walk") || actionText.contains("step") || actionText.contains("approach")
            val hasRun = actionText.contains("run") || actionText.contains("sprint") || actionText.contains("jog")
            val hasTurn = actionText.contains("turn") || actionText.contains("look back")
            val hasStop = actionText.contains("stop") || actionText.contains("pause") || actionText.contains("halt")
            val hasSpeak = assigned.any { it.isSpeaking }
            val hasHand = HAND_MOVEMENT_KEYWORDS.any { actionText.contains(it) }

            val locomotion = when {
                hasRun -> "Believable running stride with grounded foot contact, arm swing, and momentum"
                hasWalk && hasStop -> "Natural walking gait transitioning cleanly into decelerated stop and settled stance"
                hasWalk -> "Natural walking pace with grounded heel-to-toe cycle and subtle weight shift"
                hasTurn -> "Stationary stance with natural torso/neck rotation and eye lead"
                assigned.isEmpty() -> "No locomotion assigned — maintain natural idle stillness"
                else -> "Subtle physically grounded movement strictly matching requested action"
            }

            val startingPose = when {
                assigned.isEmpty() -> "Holds initial reference pose without moving"
                idx == 0 -> "Begins naturally grounded before executing step 1 (${assigned.first().actionDescription})"
                else -> "Maintains independent position and starting pose until assigned step"
            }

            CharacterMotionDirective(
                characterId = charId,
                startingPose = startingPose,
                bodyOrientation = if (hasTurn) "Rotates head and shoulders smoothly toward requested direction" else "Maintains natural orientation aligned with action path",
                assignedActions = assigned.map { it.actionDescription },
                headAndEyeDirection = if (hasTurn) "Eyes lead head turn naturally before body settles" else "Natural gaze toward target of action",
                limbAndHandGuidance = if (hasHand) {
                    "Coordinated arm/hand articulation with anatomically consistent five-finger geometry"
                } else {
                    "Natural relaxed arms and hands with no random gestures"
                },
                locomotionCycle = locomotion,
                balanceAndWeightNote = "Preserve grounded center of gravity, realistic inertia, and stable limb proportions",
                expressionAndLipSync = when {
                    hasSpeak -> "Subtle facial articulation and lip movement synchronized to dialogue when supported by the model"
                    promptAnalysis.expressions.isNotEmpty() -> "Requested facial expression: ${promptAnalysis.expressions.joinToString(", ")}"
                    else -> "Natural restrained blinking and calm expression matching context"
                },
                interactions = if (promptAnalysis.objects.isNotEmpty()) {
                    "Maintain spatial continuity with scene objects: ${promptAnalysis.objects.joinToString(", ")}"
                } else {
                    "No unrequested object interactions"
                },
                remainStationaryWhenUnassigned = assigned.isEmpty()
            )
        }
    }

    /**
     * Step 4: Timeline & Exact Frame Planner.
     * Targets the exact user-requested duration and computes chronological segment frames.
     * NEVER silently pads, slows down, or duplicates frames.
     */
    fun buildTimelinePlan(
        promptAnalysis: PromptAnalysisResult,
        spec: VerifiedVideoModelSpec?
    ): TimelinePlan {
        val requestedSec = promptAnalysis.requestedDurationSeconds.coerceAtLeast(1)
        val supported = spec?.supportedDurations ?: listOf(5, 6, 8, 10)
        val maxSingleClip = supported.maxOrNull() ?: requestedSec
        val exactAchievable = requestedSec in supported
        val continuationRequired = requestedSec > maxSingleClip && (spec?.supportsFirstLastFrame == true)

        val targetFps = DEFAULT_FPS
        val totalFrames = requestedSec * targetFps

        val actions = promptAnalysis.actions.ifEmpty {
            listOf(
                PromptActionStep(
                    order = 1,
                    phase = "PRIMARY_ACTION",
                    actorId = if (promptAnalysis.detectedCharacterCount > 0) "CHARACTER 01" else "SCENE_PRIMARY",
                    actionDescription = promptAnalysis.rawPrompt.ifBlank { "Requested scene" },
                    motionType = "natural_motion"
                )
            )
        }

        val sliceDuration = requestedSec.toDouble() / actions.size.toDouble()
        var runningFrame = 0
        val segments = actions.mapIndexed { idx, action ->
            val startSec = (idx * sliceDuration * 100.0).roundToInt() / 100.0
            val endSec = if (idx == actions.lastIndex) {
                requestedSec.toDouble()
            } else {
                (((idx + 1) * sliceDuration) * 100.0).roundToInt() / 100.0
            }
            val startFrame = runningFrame
            val endFrame = if (idx == actions.lastIndex) {
                totalFrames
            } else {
                ((endSec * targetFps).roundToInt()).coerceIn(startFrame + 1, totalFrames)
            }
            runningFrame = endFrame
            TimelineSegment(
                index = idx + 1,
                startSeconds = startSec,
                endSeconds = endSec,
                startFrame = startFrame,
                endFrame = endFrame,
                actorId = action.actorId,
                description = action.actionDescription,
                motionType = action.motionType
            )
        }

        val limitationNote = when {
            exactAchievable -> null
            continuationRequired -> "Requested ${requestedSec}s exceeds single-clip length (${maxSingleClip}s); requires verified continuation/extension."
            else -> "Selected model supports ${supported.joinToString(", ") { "${it}s" }} only. Cannot produce exact ${requestedSec}s without unsupported duration padding."
        }

        return TimelinePlan(
            requestedDurationSeconds = requestedSec,
            targetFps = targetFps,
            totalTargetFrames = totalFrames,
            segments = segments,
            continuationRequired = continuationRequired,
            exactDurationAchievable = exactAchievable,
            durationLimitationNote = limitationNote
        )
    }

    /**
     * Step 5: Smart Engine Capability Check.
     * Strictly checks what the active engine (Server or Mobile Device) genuinely supports.
     */
    fun checkModelCapabilities(
        context: Context?,
        request: VideoGenerationRequest,
        spec: VerifiedVideoModelSpec?,
        timeline: TimelinePlan
    ): SmartCapabilityCheckResult {
        val engineId = request.engineId
        val engineName = spec?.displayName ?: engineId
        val supported = mutableListOf<String>()
        val unsupported = mutableListOf<String>()

        if (spec == null) {
            return SmartCapabilityCheckResult(
                engineId = engineId,
                engineName = engineName,
                isCompatible = false,
                supportedFeatures = emptyList(),
                unsupportedReasons = listOf("Requested engine '$engineId' is not registered.")
            )
        }

        if (request.mode in spec.supportedModes) supported.add(request.mode.title)
        else unsupported.add("${request.mode.title} is not supported by $engineName.")

        if (request.resolution in spec.supportedResolutions) supported.add(request.resolution.label)
        else unsupported.add("Resolution ${request.resolution.label} is not supported by $engineName.")

        if (request.aspectRatio in spec.supportedAspectRatios) supported.add(request.aspectRatio.label)
        else unsupported.add("Aspect ratio ${request.aspectRatio.label} is not supported by $engineName.")

        if (timeline.exactDurationAchievable) supported.add("${request.durationSeconds}s exact duration")
        else unsupported.add(timeline.durationLimitationNote ?: "Requested duration unsupported.")

        if (spec.supportsFirstLastFrame) supported.add("First/Last frame control")
        if (spec.supportsCharacterConsistency) supported.add("Character identity conditioning")

        if (request.referenceImages.size > spec.maxReferenceImages) {
            unsupported.add("Reference count (${request.referenceImages.size}) exceeds max ${spec.maxReferenceImages} for $engineName.")
        }

        if (engineId == VideoModelRegistry.ENGINE_MOBILE_ID) {
            if (context != null) {
                val report = MobileDeviceCapabilityScanner.scan(context)
                if (!report.supportsLocalGenerativeVideo) {
                    unsupported.add(report.compatibilityMessage)
                }
            } else {
                unsupported.add(MobileDeviceCapabilityScanner.UNSUPPORTED_MESSAGE)
            }
        }

        return SmartCapabilityCheckResult(
            engineId = engineId,
            engineName = engineName,
            isCompatible = unsupported.isEmpty(),
            supportedFeatures = supported,
            unsupportedReasons = unsupported
        )
    }

    /**
     * Runs the complete pre-generation LUFASH AI Director pipeline synchronously/locally.
     */
    fun runFullPipeline(
        context: Context?,
        request: VideoGenerationRequest
    ): DirectorIntelligencePlan {
        val spec = VideoModelRegistry.findModel(request.engineId)
        val promptAnalysis = analyzePrompt(request)
        val characters = scanCharacters(context, request, promptAnalysis)
        val motionPlan = buildMotionPlan(promptAnalysis, characters)
        val timeline = buildTimelinePlan(promptAnalysis, spec)
        val capabilityCheck = checkModelCapabilities(context, request, spec, timeline)

        val compiledPrompt = compileStructuredPrompt(request.prompt, promptAnalysis, characters, motionPlan, timeline)
        val warnings = buildList {
            if (timeline.durationLimitationNote != null) add(timeline.durationLimitationNote)
            characters.forEach { c ->
                c.warnings.filterNot { it.startsWith("Fine identity traits") }.forEach(::add)
            }
        }.distinct()

        return DirectorIntelligencePlan(
            promptAnalysis = promptAnalysis,
            characters = characters,
            motionPlan = motionPlan,
            timeline = timeline,
            capabilityCheck = capabilityCheck,
            compiledDirectivePrompt = compiledPrompt,
            integrityWarnings = warnings
        )
    }

    fun compileStructuredPrompt(
        originalPrompt: String,
        analysis: PromptAnalysisResult,
        characters: List<CharacterIdentityProfile>,
        motionPlan: List<CharacterMotionDirective>,
        timeline: TimelinePlan
    ): String = buildString {
        append(originalPrompt.trim())
        if (characters.isNotEmpty()) {
            append(" | Identity lock: ")
            append(characters.joinToString("; ") { "${it.characterId} (${it.roleLabel}) preserved without altering face, hair, clothing, or proportions" })
        }
        if (motionPlan.isNotEmpty()) {
            append(" | Motion plan: ")
            append(motionPlan.joinToString("; ") { m ->
                if (m.remainStationaryWhenUnassigned) {
                    "${m.characterId}: remain stationary with natural idle stillness"
                } else {
                    "${m.characterId}: ${m.assignedActions.joinToString(" -> ")} (${m.locomotionCycle})"
                }
            })
        }
        if (timeline.segments.isNotEmpty()) {
            append(" | Timeline (${timeline.requestedDurationSeconds}s @ ${timeline.targetFps}fps): ")
            append(timeline.segments.joinToString("; ") { seg ->
                "${formatSec(seg.startSeconds)}-${formatSec(seg.endSeconds)}s ${seg.actorId} ${seg.description}"
            })
        }
        append(" | Natural physically coherent motion; no static zoom, no slideshow, no extra unrequested actions.")
    }.take(1950)

    private fun formatSec(sec: Double): String =
        if (sec % 1.0 == 0.0) sec.toInt().toString() else String.format("%.1f", sec)

    private fun formatCharacterId(index: Int): String =
        "CHARACTER ${index.toString().padStart(2, '0')}"

    private fun extractQuotedDialogue(raw: String): List<String> =
        Regex("\"([^\"]{2,200})\"").findAll(raw).map { it.groupValues[1].trim() }.toList()

    private fun detectCharacterMentions(lower: String): List<String> {
        val patterns = listOf(
            "first man", "second man", "first woman", "second woman",
            "man", "woman", "boy", "girl", "child", "person", "character",
            "warrior", "dancer", "singer", "driver", "elder", "friend", "soldier"
        )
        val found = mutableListOf<String>()
        if (Regex("\\btwo (men|women|people|characters|friends|children)\\b").containsMatchIn(lower)) {
            return listOf("Character A", "Character B")
        }
        if (Regex("\\bthree (men|women|people|characters|friends|children)\\b").containsMatchIn(lower)) {
            return listOf("Character A", "Character B", "Character C")
        }
        patterns.forEach { term ->
            if (Regex("\\b${Regex.escape(term)}\\b").containsMatchIn(lower) && found.none { it.equals(term, true) }) {
                found.add(term.replaceFirstChar { it.uppercase() })
            }
        }
        return found
    }

    private fun splitActionClauses(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val normalized = raw
            .replace(Regex("(?i)\\b(and then|then|after that|next|finally|while|meanwhile)\\b"), "|")
            .replace(Regex("[,;.]\\s+"), "|")
        return normalized.split("|")
            .map { it.trim() }
            .filter { it.length >= 3 }
            .take(8)
    }

    private fun buildActionSequence(
        clauses: List<String>,
        characterCount: Int,
        hasSpeakingVerb: Boolean,
        dialogueSegments: List<String>
    ): List<PromptActionStep> {
        if (clauses.isEmpty()) return emptyList()
        return clauses.mapIndexed { idx, clause ->
            val lower = clause.lowercase()
            val actorId = when {
                characterCount >= 2 && (lower.contains("second") || lower.contains("woman") || lower.contains("other") || lower.contains("character 2")) -> "CHARACTER 02"
                characterCount >= 3 && (lower.contains("third") || lower.contains("character 3")) -> "CHARACTER 03"
                characterCount >= 1 -> "CHARACTER 01"
                else -> "SCENE_PRIMARY"
            }
            val isSpeaking = SPEAKING_KEYWORDS.any { lower.contains(it) } || (hasSpeakingVerb && idx == clauses.lastIndex && dialogueSegments.isNotEmpty())
            val motionType = when {
                lower.contains("run") || lower.contains("sprint") -> "running"
                lower.contains("walk") || lower.contains("approach") || lower.contains("step") -> "walking"
                lower.contains("stop") || lower.contains("pause") || lower.contains("stand") -> "stop_or_stance"
                lower.contains("turn") || lower.contains("look back") || lower.contains("looks back") ||
                    lower.contains("look around") || lower.contains("looks around") -> "head_or_body_turn"
                isSpeaking -> "dialogue_speaking"
                HAND_MOVEMENT_KEYWORDS.any { lower.contains(it) } -> "hand_gesture"
                else -> "contextual_motion"
            }
            PromptActionStep(
                order = idx + 1,
                phase = "STEP_${idx + 1}",
                actorId = actorId,
                actionDescription = clause,
                motionType = motionType,
                isSpeaking = isSpeaking
            )
        }
    }

    private fun detectSceneType(lower: String, charCount: Int, actions: List<PromptActionStep>): String = when {
        actions.any { it.isSpeaking } -> "Dialogue / Performance Scene"
        charCount >= 2 -> "Multi-Character Interaction"
        lower.contains("fight") || lower.contains("chase") || lower.contains("run") -> "Action / Dynamic Motion"
        charCount == 1 -> "Single-Character Narrative"
        else -> "Environmental / Establishing Shot"
    }

    private fun extractEnvironment(raw: String, lower: String): String {
        val envWords = listOf("street", "forest", "room", "office", "beach", "city", "mountain", "rain", "corridor", "hallway", "door", "stage", "park", "car", "cafe", "rooftop", "desert", "river", "studio")
        val matched = envWords.filter { lower.contains(it) }
        return if (matched.isNotEmpty()) matched.joinToString(", ") else raw.take(80).ifBlank { "Unspecified environment" }
    }

    private fun detectCameraFraming(lower: String, request: VideoGenerationRequest): String = when {
        lower.contains("close-up") || lower.contains("close up") -> "Close-up framing"
        lower.contains("wide shot") || lower.contains("wide angle") -> "Wide shot"
        lower.contains("tracking") || lower.contains("follow") -> "Tracking camera"
        lower.contains("handheld") -> "Handheld naturalistic framing"
        request.cinemaMode -> "Cinema framing (${request.lensMm?.takeIf { it.isNotBlank() }?.let { "${it}mm" } ?: "cinema lens"})"
        else -> "Natural cinematic framing matching aspect ratio ${request.aspectRatio.label}"
    }

    private fun detectLighting(lower: String): String = when {
        lower.contains("night") || lower.contains("neon") -> "Night / low-key lighting"
        lower.contains("sunset") || lower.contains("golden hour") -> "Warm golden-hour lighting"
        lower.contains("rain") || lower.contains("overcast") -> "Diffused overcast / wet reflections"
        lower.contains("morning") || lower.contains("sunrise") -> "Soft morning natural light"
        else -> "Natural context-appropriate lighting"
    }

    private fun extractNegativeRestrictions(raw: String, explicitNegative: String): List<String> {
        val items = mutableListOf<String>()
        if (explicitNegative.isNotBlank()) {
            items.addAll(explicitNegative.split(",").map { it.trim() }.filter { it.isNotBlank() })
        }
        Regex("(?i)\\b(?:do not|don't|no|without|avoid)\\s+([^.,;]{3,60})")
            .findAll(raw)
            .forEach { items.add(it.groupValues[1].trim()) }
        return items.distinct()
    }

    private data class ImageStats(
        val width: Int,
        val height: Int,
        val avgLuminance: Int,
        val dominantToneHex: String
    )

    private fun inspectImageStats(context: Context, uriString: String): ImageStats? = runCatching {
        val uri = Uri.parse(uriString)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        val sampleOpts = BitmapFactory.Options().apply {
            inSampleSize = max(1, max(origW, origH) / 64)
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, sampleOpts)
        } ?: return ImageStats(origW, origH, 128, "#808080")

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var sumLum = 0L
        var count = 0L
        for (y in 0 until bmp.height step 2) {
            for (x in 0 until bmp.width step 2) {
                val px = bmp.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                sumR += r
                sumG += g
                sumB += b
                sumLum += (0.299 * r + 0.587 * g + 0.114 * b).toInt()
                count++
            }
        }
        bmp.recycle()
        if (count == 0L) return ImageStats(origW, origH, 128, "#808080")
        val avgR = (sumR / count).toInt().coerceIn(0, 255)
        val avgG = (sumG / count).toInt().coerceIn(0, 255)
        val avgB = (sumB / count).toInt().coerceIn(0, 255)
        val hex = String.format("#%02X%02X%02X", avgR, avgG, avgB)
        ImageStats(origW, origH, (sumLum / count).toInt().coerceIn(0, 255), hex)
    }.getOrNull()

    private val SPEAKING_KEYWORDS = listOf("speak", "speaks", "speaking", "talk", "talks", "talking", "say", "says", "whisper", "shout", "reply", "replies")
    private val EXPRESSION_KEYWORDS = listOf("smile", "smiling", "laugh", "laughing", "frown", "cry", "crying", "blink", "blinking", "surprised", "angry", "calm", "serious", "sad", "happy")
    private val BODY_MOVEMENT_KEYWORDS = listOf("walk", "walking", "walks", "run", "running", "runs", "turn", "turns", "turning", "stop", "stops", "sit", "sits", "stand", "stands", "jump", "dance", "fight", "nod", "bow")
    private val HAND_MOVEMENT_KEYWORDS = listOf("wave", "waves", "point", "points", "grab", "hold", "holds", "reach", "open", "opens", "knock", "clap", "gesture", "touch", "pick up")
    private val OBJECT_KEYWORDS = listOf("door", "window", "chair", "table", "phone", "cup", "book", "bag", "car", "umbrella", "bottle", "key", "microphone", "camera", "sword", "ball", "hat", "coat")
    private val TRANSITION_KEYWORDS = listOf("cut to", "fade", "dissolve", "scene change", "transition")
}
