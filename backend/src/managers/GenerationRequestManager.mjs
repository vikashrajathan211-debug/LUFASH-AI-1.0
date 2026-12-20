import { ValidationError } from "../errors/ErrorHandlingSystem.mjs";
import {
  buildCinematicPromptInstructions,
  findModelSpec,
  VIDEO_MODEL_REGISTRY,
} from "../models/VideoModelRegistry.mjs";

export const SUPPORTED_MODES = Object.freeze([
  "TEXT_TO_VIDEO",
  "IMAGE_TO_VIDEO",
  "REFERENCE_TO_VIDEO",
  "FIRST_LAST_FRAME",
  "CHARACTER_REFERENCE",
]);

export const SUPPORTED_DURATIONS = Object.freeze([4, 5, 6, 8, 10, 12, 15]);
export const SUPPORTED_ASPECT_RATIOS = Object.freeze(["16:9", "9:16", "1:1"]);
export const SUPPORTED_QUALITIES = Object.freeze(["480p", "720p", "1080p", "4k"]);
export const SUPPORTED_LENSES = Object.freeze(["14", "18", "24", "35", "50", "85", "100", "135", "anamorphic"]);
export const LUFASH_MODEL_ID = "lufash_1_0";
export const LUFASH_MODEL_NAME = "Lufash 1.0";
export const MAX_REFERENCE_IMAGES = 5;
export const MAX_TOTAL_REFERENCE_BYTES = 25 * 1024 * 1024;

export class GenerationRequestManager {
  validateAndNormalize(rawPayload, { userId } = {}) {
    if (!rawPayload || typeof rawPayload !== "object") {
      throw new ValidationError("Request payload must be a JSON object.");
    }

    const mode = String(rawPayload.mode || "").trim();
    if (!SUPPORTED_MODES.includes(mode)) {
      throw new ValidationError(`Unsupported generation mode: ${mode || "empty"}.`);
    }

    const modelRaw = String(rawPayload.model || LUFASH_MODEL_ID).trim();
    const spec =
      modelRaw === LUFASH_MODEL_NAME
        ? findModelSpec(LUFASH_MODEL_ID)
        : findModelSpec(modelRaw);

    if (!spec) {
      const supportedIds = VIDEO_MODEL_REGISTRY.map((m) => m.id).join(", ");
      throw new ValidationError(
        `Unsupported model "${modelRaw}". Choose one of: ${supportedIds}.`
      );
    }

    if (!spec.supportedModes.includes(mode)) {
      throw new ValidationError(
        `${spec.displayName} does not support ${mode}. Supported modes: ${spec.supportedModes.join(", ")}.`
      );
    }

    const originalPrompt = String(rawPayload.originalPrompt ?? rawPayload.prompt ?? "").trim();
    if (!originalPrompt) {
      throw new ValidationError("Prompt is required for video generation.");
    }
    if (originalPrompt.length > 2000) {
      throw new ValidationError("Prompt must be 2000 characters or fewer.");
    }

    const enhancedPromptRaw = rawPayload.enhancedPrompt;
    const enhancedPrompt =
      typeof enhancedPromptRaw === "string" && enhancedPromptRaw.trim().length > 0
        ? enhancedPromptRaw.trim().slice(0, 2000)
        : null;

    const negativePrompt =
      typeof rawPayload.negativePrompt === "string"
        ? rawPayload.negativePrompt.trim().slice(0, 600)
        : "";

    const durationSeconds = Number(rawPayload.durationSeconds ?? spec.defaultDuration ?? 8);
    if (!Number.isInteger(durationSeconds) || !spec.supportedDurations.includes(durationSeconds)) {
      throw new ValidationError(
        `${spec.displayName} strictly supports durations: ${spec.supportedDurations.join(", ")}s (requested ${durationSeconds}s). Never padded or shortened silently.`
      );
    }

    const aspectRatio = String(rawPayload.aspectRatio || spec.supportedAspectRatios[0] || "16:9").trim();
    if (!spec.supportedAspectRatios.includes(aspectRatio)) {
      throw new ValidationError(
        `${spec.displayName} does not support aspect ratio ${aspectRatio}. Supported: ${spec.supportedAspectRatios.join(", ")}.`
      );
    }

    const resolution = String(rawPayload.resolution || rawPayload.quality || "720p").trim().toLowerCase();
    const normalizedResolution = resolution === "4k" ? "4k" : resolution;
    if (!spec.supportedResolutions.includes(normalizedResolution)) {
      throw new ValidationError(
        `${spec.displayName} does not support resolution ${normalizedResolution}. Supported: ${spec.supportedResolutions.join(", ")}.`
      );
    }

    const firstFrameRef = normalizeUploadOrBase64(
      rawPayload.firstFrameUploadId,
      rawPayload.firstFrameBase64
    );
    const lastFrameRef = normalizeUploadOrBase64(
      rawPayload.lastFrameUploadId,
      rawPayload.lastFrameBase64
    );
    const rawReferences = Array.isArray(rawPayload.referenceImages)
      ? rawPayload.referenceImages
      : [];
    const maxRefs = Math.min(MAX_REFERENCE_IMAGES, spec.maxReferenceImages);
    if (rawReferences.length > MAX_REFERENCE_IMAGES) {
      throw new ValidationError(
        `Maximum ${MAX_REFERENCE_IMAGES} images allowed. Received ${rawReferences.length} reference images.`
      );
    }
    if (rawReferences.length > maxRefs) {
      throw new ValidationError(
        `${spec.displayName} supports up to ${maxRefs} reference image(s). Received ${rawReferences.length}.`
      );
    }
    const referenceImages = rawReferences
      .map((item, idx) => ({
        uploadId: typeof item?.uploadId === "string" ? item.uploadId.trim() : null,
        base64: typeof item?.base64 === "string" ? item.base64.trim() : null,
        role: typeof item?.role === "string" ? item.role.trim() : "ASSET",
        order: idx,
      }))
      .filter((item) => item.uploadId || item.base64);

    if (mode === "IMAGE_TO_VIDEO" && !firstFrameRef) {
      throw new ValidationError("Image to Video requires a starting image.");
    }
    if (mode === "FIRST_LAST_FRAME" && (!firstFrameRef || !lastFrameRef)) {
      throw new ValidationError("First Frame / Last Frame requires both firstFrame and lastFrame.");
    }
    if (
      (mode === "REFERENCE_TO_VIDEO" || mode === "CHARACTER_REFERENCE") &&
      referenceImages.length === 0
    ) {
      throw new ValidationError(`${mode} requires at least one reference image.`);
    }

    const cinemaMode = Boolean(rawPayload.cinemaMode);
    let lensMm = null;
    let lensProfileId = "";
    let cameraProfileId = "";
    let apertureLook = "";
    let focusBehavior = "";
    let framingComposition = "";
    if (cinemaMode) {
      const candidateLens = rawPayload.lensMm != null ? String(rawPayload.lensMm).trim().toLowerCase() : "";
      if (candidateLens && !SUPPORTED_LENSES.includes(candidateLens)) {
        throw new ValidationError(
          `Unsupported cinema lens "${candidateLens}". Choose one of: ${SUPPORTED_LENSES.join(", ")}.`
        );
      }
      lensMm = candidateLens || null;
      lensProfileId = String(rawPayload.lensProfileId || "").trim().slice(0, 64);
      cameraProfileId = String(rawPayload.cameraProfileId || "").trim().slice(0, 64);
      apertureLook = String(rawPayload.apertureLook || "").trim().slice(0, 120);
      focusBehavior = String(rawPayload.focusBehavior || "").trim().slice(0, 120);
      framingComposition = String(rawPayload.framingComposition || "").trim().slice(0, 160);
    }

    const subjectMotion = String(rawPayload.subjectMotion || "").trim().slice(0, 300);
    const environmentalMotion = String(rawPayload.environmentalMotion || "").trim().slice(0, 300);
    const cameraMovement = String(rawPayload.cameraMovement || "").trim().slice(0, 200);
    const generateAudio =
      rawPayload.generateAudio === undefined
        ? Boolean(spec.supportsNativeAudio)
        : Boolean(rawPayload.generateAudio) && Boolean(spec.supportsNativeAudio);

    const characterLock = Boolean(rawPayload.characterLock) || mode === "CHARACTER_REFERENCE";

    const hasMotionOrCinemaDirectives = Boolean(
      subjectMotion || environmentalMotion || cameraMovement || cinemaMode || negativePrompt
    );
    const baseEffectivePrompt = enhancedPrompt || originalPrompt;
    const effectivePrompt = hasMotionOrCinemaDirectives
      ? buildCinematicPromptInstructions({
          basePrompt: baseEffectivePrompt,
          subjectMotion,
          environmentalMotion,
          cameraMovement,
          cinemaMode,
          cameraProfileId,
          lensMm: lensMm || "",
          lensProfileId,
          apertureLook,
          focusBehavior,
          framingComposition,
          negativePrompt,
        })
      : baseEffectivePrompt;

    return {
      userId: userId || "",
      mode,
      model: spec.id,
      provider: spec.provider,
      modelDisplayName: spec.id === LUFASH_MODEL_ID ? LUFASH_MODEL_NAME : spec.displayName,
      originalPrompt,
      enhancedPrompt,
      negativePrompt,
      effectivePrompt,
      durationSeconds,
      aspectRatio,
      resolution: normalizedResolution,
      generateAudio,
      firstFrame: firstFrameRef,
      lastFrame: lastFrameRef,
      referenceImages,
      cinemaMode,
      lensMm,
      lensProfileId,
      cameraProfileId,
      apertureLook,
      focusBehavior,
      framingComposition,
      subjectMotion,
      environmentalMotion,
      cameraMovement,
      characterLock,
    };
  }
}

function normalizeUploadOrBase64(uploadId, base64) {
  const cleanId = typeof uploadId === "string" ? uploadId.trim() : "";
  const cleanB64 = typeof base64 === "string" ? base64.trim() : "";
  if (!cleanId && !cleanB64) return null;
  return {
    uploadId: cleanId || null,
    base64: cleanB64 || null,
  };
}
