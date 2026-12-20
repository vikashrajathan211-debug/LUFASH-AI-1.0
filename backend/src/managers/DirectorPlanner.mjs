/**
 * LUFASH AI DIRECTOR — Server-side Prompt, Character & Timeline Planner (v1.0.2).
 *
 * Mirrors the Android LufashAiDirector deterministic analysis so the self-hosted
 * Lufash 1.0.0 GPU server receives a clean, structured scene/character/motion/timeline
 * plan without inventing unseen character traits or connecting third-party providers.
 */
const DEFAULT_FPS = 24;

export function buildDirectorPlan({
  prompt = "",
  durationSeconds = 8,
  aspectRatio = "16:9",
  resolution = "1080p",
  referenceImages = [],
  firstFrame = null,
  supportedDurations = [5, 6, 8, 10],
  negativePrompt = "",
} = {}) {
  const raw = String(prompt || "").trim();
  const lower = raw.toLowerCase();

  const clauses = raw
    .replace(/\b(and then|then|after that|next|finally)\b/gi, "|")
    .replace(/[,;.]\s+/g, "|")
    .split("|")
    .map((s) => s.trim())
    .filter((s) => s.length >= 3)
    .slice(0, 8);

  const refCount = (Array.isArray(referenceImages) ? referenceImages.length : 0) + (firstFrame ? 1 : 0);
  const characterIds = [];
  const totalSlots = Math.min(5, Math.max(refCount, detectCharacterCount(lower)));
  for (let i = 1; i <= totalSlots; i++) {
    characterIds.push(`CHARACTER ${String(i).padStart(2, "0")}`);
  }

  const actions = clauses.map((desc, idx) => {
    const dl = desc.toLowerCase();
    const actorId =
      characterIds.length >= 2 && /\b(second|woman|other|character 2)\b/.test(dl)
        ? "CHARACTER 02"
        : characterIds.length >= 3 && /\b(third|character 3)\b/.test(dl)
          ? "CHARACTER 03"
          : characterIds[0] || "SCENE_PRIMARY";
    const isSpeaking = /\b(speak|speaks|speaking|talk|talks|talking|say|says|whisper|whispers|reply|replies)\b/.test(dl);
    const motionType = /\b(run|runs|running|sprint|sprints|jog|jogs)\b/.test(dl)
      ? "running"
      : /\b(walk|walks|walking|approach|approaches|approaching|step|steps|stepping)\b/.test(dl)
        ? "walking"
        : /\b(stop|stops|stopping|pause|pauses|stand|stands|standing)\b/.test(dl)
          ? "stop_or_stance"
          : /\b(turn|turns|turning|look back|looks back|look around|looks around)\b/.test(dl)
            ? "head_or_body_turn"
            : isSpeaking
              ? "dialogue_speaking"
              : "contextual_motion";
    return { order: idx + 1, actorId, actionDescription: desc, motionType, isSpeaking };
  });

  const safeDuration = Math.max(1, Number(durationSeconds) || 8);
  const exactDurationAchievable = supportedDurations.includes(safeDuration);
  const totalTargetFrames = safeDuration * DEFAULT_FPS;
  const activeSteps = actions.length > 0 ? actions : [{ order: 1, actorId: characterIds[0] || "SCENE_PRIMARY", actionDescription: raw || "Requested scene", motionType: "natural_motion", isSpeaking: false }];
  const slice = safeDuration / activeSteps.length;

  let runningFrame = 0;
  const timelineSegments = activeSteps.map((step, idx) => {
    const startSeconds = Math.round(idx * slice * 100) / 100;
    const endSeconds = idx === activeSteps.length - 1 ? safeDuration : Math.round((idx + 1) * slice * 100) / 100;
    const startFrame = runningFrame;
    const endFrame = idx === activeSteps.length - 1 ? totalTargetFrames : Math.min(totalTargetFrames, Math.max(startFrame + 1, Math.round(endSeconds * DEFAULT_FPS)));
    runningFrame = endFrame;
    return {
      index: idx + 1,
      startSeconds,
      endSeconds,
      startFrame,
      endFrame,
      actorId: step.actorId,
      description: step.actionDescription,
      motionType: step.motionType,
    };
  });

  return {
    version: "1.0.2",
    targetFps: DEFAULT_FPS,
    requestedDurationSeconds: safeDuration,
    exactDurationAchievable,
    totalTargetFrames,
    aspectRatio,
    resolution,
    characters: characterIds.map((id) => ({
      characterId: id,
      preserveIdentity: true,
      traitsConfirmedByVisionModel: false,
    })),
    actions,
    timelineSegments,
    negativeRestrictions: String(negativePrompt || "")
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean),
  };
}

function detectCharacterCount(lower) {
  if (/\bthree (men|women|people|characters|friends|children)\b/.test(lower)) return 3;
  if (/\btwo (men|women|people|characters|friends|children)\b/.test(lower)) return 2;
  if (/\b(man|woman|boy|girl|person|character|warrior|dancer|singer)\b/.test(lower)) return 1;
  return 0;
}
