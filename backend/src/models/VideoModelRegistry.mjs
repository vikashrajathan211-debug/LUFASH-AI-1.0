/**
 * LUFASH AI 1.0.0 — Self-Hosted Server Engine Registry.
 *
 * Strictly contains ONE server-side engine (`lufash_1_0` / `lufash_server`).
 * Zero third-party video providers, zero external API keys, zero payment/pricing fields.
 */

export const CAMERA_PROFILES = Object.freeze([
  { id: "arri_alexa_mini_lf", label: "ARRI Alexa Mini LF", promptDesc: "ARRI Alexa Mini LF large-format cinema look, natural organic skin tones, soft highlight roll-off, rich shadow detail" },
  { id: "arri_alexa_65", label: "ARRI Alexa 65", promptDesc: "ARRI Alexa 65 65mm ultra-large-format look, sweeping spatial depth, ultra-fine grain, expansive tonal latitude" },
  { id: "arri_alexa_35", label: "ARRI Alexa 35", promptDesc: "ARRI Alexa 35 Super 35 cinema look, crisp micro-contrast, filmic color science, natural dynamic range" },
  { id: "sony_venice_2", label: "Sony Venice 2", promptDesc: "Sony Venice 2 full-frame cinema look, clean low-light shadows, neutral accurate color reproduction" },
  { id: "red_v_raptor", label: "RED V-Raptor", promptDesc: "RED V-Raptor VistaVision look, razor-sharp crisp textures, high micro-detail, modern contrasty cinema grade" },
  { id: "imax_framing", label: "IMAX Cinema Framing", promptDesc: "IMAX-style monumental cinema framing, towering scale, ultra-crisp edge-to-edge clarity, grand theatrical depth" },
]);

export const LENS_PROFILES = Object.freeze([
  { id: "18mm", focalMm: 18, label: "18mm Wide-Angle", promptDesc: "18mm wide-angle cinema lens, expansive perspective, dramatic foreground-to-background depth" },
  { id: "24mm", focalMm: 24, label: "24mm Wide", promptDesc: "24mm wide establishing cinema lens, natural environment framing with strong spatial presence" },
  { id: "35mm", focalMm: 35, label: "35mm Cinematic", promptDesc: "35mm director's prime lens, classic natural cinema field of view" },
  { id: "50mm", focalMm: 50, label: "50mm Standard", promptDesc: "50mm standard prime lens, human-eye perspective, balanced compression" },
  { id: "85mm", focalMm: 85, label: "85mm Portrait", promptDesc: "85mm portrait cinema lens, flattering facial compression, creamy shallow bokeh separation" },
  { id: "100mm", focalMm: 100, label: "100mm Macro", promptDesc: "100mm macro cinema lens, extreme close-up optical detail, ultra-thin focal plane" },
  { id: "anamorphic", focalMm: 40, label: "Anamorphic Cinema", promptDesc: "2x anamorphic cinema lens, oval bokeh, subtle horizontal optical flare, widescreen cinematic falloff" },
]);

export const APERTURE_LOOKS = Object.freeze([
  "T1.4 ultra-shallow depth of field",
  "T2.0 shallow cinematic bokeh",
  "T2.8 balanced subject separation",
  "T4.0 crisp medium depth",
  "T8.0 deep focus sharpness",
]);

export const FOCUS_BEHAVIORS = Object.freeze([
  "Locked focus on subject",
  "Smooth rack focus foreground to subject",
  "Smooth rack focus subject to background",
  "Continuous tracking autofocus feel",
  "Deep hyperfocal focus",
]);

export const SUBJECT_MOTIONS = Object.freeze([
  "Natural walking with full body mechanics",
  "Running with believable weight and momentum",
  "Turning head and looking around naturally",
  "Natural blinking and subtle eye movement",
  "Smiling, laughing with expressive facial motion",
  "Talking with natural synchronized lip movement",
  "Coordinated action choreography",
  "Expressive hand and finger gestures",
  "Clothing and hair reacting to physics and wind",
]);

export const ENVIRONMENTAL_MOTIONS = Object.freeze([
  "Trees and leaves swaying in wind",
  "Rain falling and splashing off surfaces",
  "Smoke, mist, and dust drifting naturally",
  "Water flowing with ripples and waves",
  "Fire, embers, and sparks rising naturally",
  "Clouds moving across the sky",
  "Moving background vehicles and ambient life",
]);

export const CAMERA_MOVEMENTS = Object.freeze([
  "Locked-off tripod shot",
  "Slow dolly in",
  "Slow dolly out",
  "Smooth lateral tracking shot",
  "Gentle pan and tilt",
  "Cinematic crane rise",
  "Smooth orbit shot around subject",
  "Natural handheld cinema movement",
  "Aerial drone sweep",
]);

export const LUFASH_SERVER_ENGINE_ID = "lufash_server";
export const LUFASH_MODEL_ID = "lufash_1_0";

export const VIDEO_MODEL_REGISTRY = Object.freeze([
  {
    id: LUFASH_MODEL_ID,
    provider: "lufash_server",
    displayName: "LUFASH 1.0.0 — SERVER",
    shortName: "LUFASH SERVER",
    description: "Self-hosted Lufash AI inference server implementing the /v1/lufash contract. Requires a deployed Lufash server connected via GPU_SERVER_URL.",
    requiredEnvKeys: ["GPU_SERVER_URL"],
    supportedModes: [
      "TEXT_TO_VIDEO",
      "IMAGE_TO_VIDEO",
      "FIRST_LAST_FRAME",
      "REFERENCE_TO_VIDEO",
      "CHARACTER_REFERENCE",
    ],
    supportedDurations: [5, 6, 8, 10],
    defaultDuration: 5,
    supportedResolutions: ["480p", "720p", "1080p"],
    supportedAspectRatios: ["16:9", "9:16", "1:1"],
    fps: 24,
    maxReferenceImages: 5,
    supportsFirstLastFrame: true,
    supportsNativeAudio: false,
    supportsLipSync: false,
    supportsCharacterConsistency: true,
    supportsCameraControl: true,
    supportsEnvironmentalMotion: true,
    supportsCancel: true,
    supportsProgressPercent: true,
    limitations: [
      "Requires a live self-hosted Lufash AI server configured via GPU_SERVER_URL.",
      "No third-party provider fallback is enabled.",
    ],
  },
]);

export function findModelSpec(modelId) {
  const raw = String(modelId || "").trim().toLowerCase();
  if (!raw) return null;
  if (
    raw === LUFASH_MODEL_ID ||
    raw === LUFASH_SERVER_ENGINE_ID ||
    raw === "lufash 1.0" ||
    raw === "lufash 1.0.0 — server" ||
    raw === "lufash 1.0.0 - server"
  ) {
    return VIDEO_MODEL_REGISTRY[0];
  }
  return null;
}

/**
 * Builds structured creative prompt instructions from independent motion,
 * camera emulation, and lens controls. Never invents EXIF metadata.
 */
export function buildCinematicPromptInstructions({
  basePrompt,
  subjectMotion = "",
  environmentalMotion = "",
  cameraMovement = "",
  cinemaMode = false,
  cameraProfileId = "",
  lensMm = "",
  lensProfileId = "",
  apertureLook = "",
  focusBehavior = "",
  framingComposition = "",
  negativePrompt = "",
}) {
  const sections = [String(basePrompt || "").trim()].filter(Boolean);

  if (String(subjectMotion || "").trim()) {
    sections.push(`Subject motion: ${String(subjectMotion).trim()}. Ensure genuine anatomical/temporal body movement, not a static image zoom.`);
  }
  if (String(environmentalMotion || "").trim()) {
    sections.push(`Environmental motion: ${String(environmentalMotion).trim()}.`);
  }
  if (String(cameraMovement || "").trim()) {
    sections.push(`Camera movement (independent of subject action): ${String(cameraMovement).trim()}.`);
  }

  if (cinemaMode) {
    const camParts = [];
    const cam = CAMERA_PROFILES.find((c) => c.id === cameraProfileId);
    if (cam) camParts.push(`Cinematic emulation look: ${cam.promptDesc}`);
    const lens =
      LENS_PROFILES.find((l) => l.id === lensProfileId) ||
      LENS_PROFILES.find((l) => String(l.focalMm) === String(lensMm).replace("mm", "").trim());
    if (lens) {
      camParts.push(lens.promptDesc);
    } else if (String(lensMm || "").trim()) {
      camParts.push(`${String(lensMm).trim()}mm cinema lens perspective`);
    }
    if (String(apertureLook || "").trim()) camParts.push(`Aperture/DOF look: ${String(apertureLook).trim()}`);
    if (String(focusBehavior || "").trim()) camParts.push(`Focus: ${String(focusBehavior).trim()}`);
    if (String(framingComposition || "").trim()) camParts.push(`Framing: ${String(framingComposition).trim()}`);
    if (camParts.length > 0) {
      sections.push(camParts.join(". ") + ".");
    }
  }

  if (String(negativePrompt || "").trim()) {
    sections.push(`Avoid: ${String(negativePrompt).trim()}.`);
  }

  return sections.join("\n").slice(0, 3800);
}
