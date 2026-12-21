import {
  GenerationModeId,
  ReferenceImageItem,
  VideoAspectRatio,
  VideoResolution,
} from "../types/studio";

export interface PromptActionStep {
  order: number;
  phase: string;
  actorId: string;
  actionDescription: string;
  motionType: string;
  isSpeaking: boolean;
}

export interface TimelineSegment {
  index: number;
  startSeconds: number;
  endSeconds: number;
  startFrame: number;
  endFrame: number;
  actorId: string;
  description: string;
  motionType: string;
}

export interface PromptIntelligenceDetails {
  sceneEnvironment: string;
  characterAppearance: string[];
  clothingAndAccessories: string[];
  heightAndProportions: string[];
  positionAndDirection: string[];
  facialExpressions: string[];
  bodyMovements: string[];
  cameraAngleAndMotion: string[];
  backgroundObjects: string[];
  lipSyncRequired: boolean;
  continuityNotes: string[];
}

export interface DirectorPlan {
  sceneType: string;
  detectedCharacterCount: number;
  actions: PromptActionStep[];
  dialogueSegments: string[];
  cameraFraming: string;
  lightingAtmosphere: string;
  targetFps: number;
  totalTargetFrames: number;
  requestedDurationSeconds: number;
  aspectRatio: VideoAspectRatio;
  resolution: VideoResolution;
  segments: TimelineSegment[];
  negativeRestrictions: string[];
  details: PromptIntelligenceDetails;
  warnings: string[];
}

const SPEAKING_KEYWORDS = ["say", "says", "speak", "speaks", "talk", "talks", "whisper", "shout", "ask", "dialogue"];
const BODY_KEYWORDS = ["walk", "walks", "run", "runs", "turn", "turns", "stop", "stops", "sit", "stand", "dance", "jump", "lean", "nod"];
const HAND_KEYWORDS = ["wave", "point", "hold", "grab", "reach", "open", "pick", "type", "gesture", "touch"];

function extractQuotedDialogue(raw: string): string[] {
  const matches = raw.match(/["“]([^"”]{2,180})["”]/g) || [];
  return matches.map((m) => m.replace(/^["“]|["”]$/g, "").trim());
}

function splitActionClauses(raw: string): string[] {
  return raw
    .split(/(?:,\s*then\s+|\s+then\s+|;\s*|\.\s+|\s+and\s+then\s+)/i)
    .map((s) => s.trim())
    .filter((s) => s.length >= 3)
    .slice(0, 6);
}

function collectMatches(raw: string, pattern: RegExp): string[] {
  const hits = raw.match(pattern) || [];
  const unique: string[] = [];
  for (const h of hits) {
    const cleaned = h.trim().toLowerCase();
    if (cleaned && !unique.includes(cleaned)) unique.push(cleaned);
  }
  return unique;
}

export function buildDirectorPlan(params: {
  prompt: string;
  mode: GenerationModeId;
  durationSeconds: number;
  aspectRatio: VideoAspectRatio;
  resolution: VideoResolution;
  cinemaMode: boolean;
  lensMm: string;
  cameraLabel?: string;
  referenceImages: ReferenceImageItem[];
  negativePrompt?: string;
}): DirectorPlan {
  const raw = params.prompt.trim();
  const lower = raw.toLowerCase();
  const targetFps = 24;
  const totalTargetFrames = params.durationSeconds * targetFps;
  const dialogueSegments = extractQuotedDialogue(raw);
  const lipSyncRequired = SPEAKING_KEYWORDS.some((k) => lower.includes(k)) || dialogueSegments.length > 0;

  // Extract character mentions strictly from user text — never invent extra characters.
  const characterMentions = collectMatches(
    raw,
    /\b(man|woman|boy|girl|person|character|hero|detective|runner|dancer|child|elder|artist|driver)\b/gi
  );
  const detectedCharacterCount = Math.max(params.referenceImages.length, characterMentions.length);

  const clauses = splitActionClauses(raw);
  const actions: PromptActionStep[] = clauses.map((clause, idx) => {
    const cl = clause.toLowerCase();
    const isSpeaking = lipSyncRequired && SPEAKING_KEYWORDS.some((k) => cl.includes(k));
    const motionType = BODY_KEYWORDS.some((k) => cl.includes(k))
      ? "locomotion"
      : HAND_KEYWORDS.some((k) => cl.includes(k))
      ? "hand_gesture"
      : isSpeaking
      ? "dialogue"
      : "scene_motion";
    const actorId =
      detectedCharacterCount > 0 ? `CHARACTER 0${(idx % Math.min(detectedCharacterCount, 3)) + 1}` : "SCENE_PRIMARY";
    const phase = idx === 0 ? "opening" : idx === clauses.length - 1 ? "closing" : "progression";
    return {
      order: idx + 1,
      phase,
      actorId,
      actionDescription: clause,
      motionType,
      isSpeaking,
    };
  });

  const segmentCount = Math.max(1, actions.length);
  const segDur = params.durationSeconds / segmentCount;
  const segments: TimelineSegment[] = (actions.length > 0
    ? actions
    : [
        {
          order: 1,
          phase: "full",
          actorId: "SCENE_PRIMARY",
          actionDescription: "Maintain prompt-specified scene state",
          motionType: "ambient",
          isSpeaking: false,
        },
      ]
  ).map((act, idx) => {
    const startSeconds = Number((idx * segDur).toFixed(2));
    const endSeconds = Number(((idx + 1) * segDur).toFixed(2));
    return {
      index: idx + 1,
      startSeconds,
      endSeconds,
      startFrame: Math.round(startSeconds * targetFps),
      endFrame: Math.round(endSeconds * targetFps),
      actorId: act.actorId,
      description: act.actionDescription,
      motionType: act.motionType,
    };
  });

  const environmentHits = collectMatches(
    raw,
    /\b(street|room|forest|beach|city|office|kitchen|mountain|desert|park|alley|hallway|corridor|studio|cafe|train|station|rooftop|bridge|ocean|sky|nightclub|market)\b/gi
  );
  const sceneEnvironment =
    environmentHits.length > 0 ? environmentHits.join(", ") : "As specified in prompt (none inferred)";

  const characterAppearance = collectMatches(
    raw,
    /\b(hair|long hair|short hair|curly|beard|mustache|eyes|blue eyes|brown eyes|green eyes|skin|face|glasses|freckles|scar|young|old|middle-aged)\b/gi
  );
  const clothingAndAccessories = collectMatches(
    raw,
    /\b(jacket|coat|shirt|t-shirt|dress|suit|hoodie|jeans|pants|skirt|shoes|boots|hat|cap|watch|ring|necklace|scarf|bag|backpack|uniform|saree|kurta)\b/gi
  );
  const heightAndProportions = collectMatches(
    raw,
    /\b(tall|short|slim|athletic|broad|slender|muscular|petite|average height)\b/gi
  );
  const positionAndDirection = collectMatches(
    raw,
    /\b(left|right|center|foreground|background|facing forward|looking left|looking right|looking away|towards camera|away from camera|side profile|behind|in front)\b/gi
  );
  const facialExpressions = collectMatches(
    raw,
    /\b(smil\w*|frown\w*|laugh\w*|cry\w*|serious|calm|surpris\w*|angry|sad|happy|focused|thoughtful|worried|excited|neutral)\b/gi
  );
  const bodyMovements = collectMatches(
    raw,
    /\b(walk\w*|run\w*|turn\w*|nod\w*|wav\w*|point\w*|hold\w*|reach\w*|sit\w*|stand\w*|danc\w*|jump\w*|breath\w*|blink\w*|lean\w*)\b/gi
  );
  const cameraAngleAndMotion = collectMatches(
    raw,
    /\b(close-up|wide shot|medium shot|low angle|high angle|overhead|pov|tracking|dolly|pan|tilt|handheld|static|orbit|push-in|pull-back|over-the-shoulder)\b/gi
  );
  const backgroundObjects = collectMatches(
    raw,
    /\b(car|cars|tree|trees|building|buildings|window|door|table|chair|lamp|sign|crowd|clouds|rain|snow|smoke|water|river|flower|flowers|book|books|phone)\b/gi
  );

  const continuityNotes: string[] = [];
  if (params.referenceImages.length > 0 || params.mode === "IMAGE_TO_VIDEO") {
    continuityNotes.push(
      "Preserve supplied reference subject identity, clothing, hairstyle, and proportions as closely as the local model supports."
    );
  }
  if (params.mode === "FIRST_LAST_FRAME") {
    continuityNotes.push("Condition transitions strictly between supplied first and last keyframes.");
  }
  if (detectedCharacterCount > 0) {
    continuityNotes.push(`Track exactly ${detectedCharacterCount} subject(s) — do not invent extra characters.`);
  }

  const lightingAtmosphere = lower.includes("night")
    ? "Low-key night lighting & shadows"
    : lower.includes("sunset") || lower.includes("golden")
    ? "Golden hour directional light"
    : lower.includes("neon")
    ? "Practical neon night glow"
    : lower.includes("rain") || lower.includes("overcast")
    ? "Overcast diffused wet reflections"
    : lower.includes("shadow")
    ? "Prompt-specified shadow contrast"
    : "As specified in prompt (neutral)";

  const cameraFraming = params.cinemaMode
    ? `${params.cameraLabel ? `${params.cameraLabel} · ` : ""}${params.lensMm}mm cinema perspective`
    : cameraAngleAndMotion.length > 0
    ? cameraAngleAndMotion.join(", ")
    : "Prompt-default framing";

  const sceneType = lipSyncRequired
    ? "Dialogue / Speech Scene"
    : detectedCharacterCount > 1
    ? "Multi-Character Sequence"
    : params.mode === "FIRST_LAST_FRAME"
    ? "Keyframe-Conditioned Shot"
    : params.mode === "IMAGE_TO_VIDEO"
    ? "Image-to-Video Motion Shot"
    : "Text-to-Video Scene";

  const warnings: string[] = [];
  if (params.mode === "IMAGE_TO_VIDEO" && !raw) {
    warnings.push("Add motion instructions describing how the subject and scene should move.");
  }
  if (params.mode === "CHARACTER_REFERENCE" && params.referenceImages.length === 0) {
    warnings.push("Add at least one character reference image to anchor identity.");
  }
  if (lipSyncRequired) {
    warnings.push("Dialogue detected — lip-sync requires a local model with native audio/lip-sync support.");
  }
  if (raw.length > 0 && raw.length < 18) {
    warnings.push("Short prompt — specify subject action, environment, lighting, and camera direction.");
  }

  const negativeRestrictions = (params.negativePrompt || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  return {
    sceneType,
    detectedCharacterCount,
    actions,
    dialogueSegments,
    cameraFraming,
    lightingAtmosphere,
    targetFps,
    totalTargetFrames,
    requestedDurationSeconds: params.durationSeconds,
    aspectRatio: params.aspectRatio,
    resolution: params.resolution,
    segments,
    negativeRestrictions,
    details: {
      sceneEnvironment,
      characterAppearance,
      clothingAndAccessories,
      heightAndProportions,
      positionAndDirection,
      facialExpressions,
      bodyMovements,
      cameraAngleAndMotion,
      backgroundObjects,
      lipSyncRequired,
      continuityNotes,
    },
    warnings,
  };
}
