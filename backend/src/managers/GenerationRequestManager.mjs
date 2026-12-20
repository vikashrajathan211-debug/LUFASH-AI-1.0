import { ValidationError } from "../errors/ErrorHandlingSystem.mjs";

export const SUPPORTED_MODES = Object.freeze([
  "TEXT_TO_VIDEO",
  "IMAGE_TO_VIDEO",
  "REFERENCE_TO_VIDEO",
  "FIRST_LAST_FRAME",
  "CHARACTER_REFERENCE",
]);

export const SUPPORTED_DURATIONS = Object.freeze([5, 6, 8, 10]);
export const SUPPORTED_ASPECT_RATIOS = Object.freeze(["16:9", "9:16", "1:1"]);
export const SUPPORTED_QUALITIES = Object.freeze(["720p", "1080p"]);
export const SUPPORTED_LENSES = Object.freeze(["14", "24", "35", "50", "85", "135"]);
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
    if (modelRaw !== LUFASH_MODEL_ID && modelRaw !== LUFASH_MODEL_NAME) {
      throw new ValidationError(
        `Unsupported model "${modelRaw}". Only ${LUFASH_MODEL_NAME} is supported.`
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

    const durationSeconds = Number(rawPayload.durationSeconds ?? 8);
    if (!Number.isInteger(durationSeconds) || !SUPPORTED_DURATIONS.includes(durationSeconds)) {
      throw new ValidationError("Duration must be 5, 6, 8, or 10 seconds.");
    }

    const aspectRatio = String(rawPayload.aspectRatio || "16:9").trim();
    if (!SUPPORTED_ASPECT_RATIOS.includes(aspectRatio)) {
      throw new ValidationError("Aspect ratio must be 16:9, 9:16, or 1:1.");
    }

    const resolution = String(rawPayload.resolution || rawPayload.quality || "720p").trim();
    if (!SUPPORTED_QUALITIES.includes(resolution)) {
      throw new ValidationError("Video quality must be 720p or 1080p.");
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
    if (rawReferences.length > MAX_REFERENCE_IMAGES) {
      throw new ValidationError(
        `Maximum ${MAX_REFERENCE_IMAGES} images allowed. Received ${rawReferences.length} reference images.`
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
    if (cinemaMode) {
      const candidateLens = rawPayload.lensMm != null ? String(rawPayload.lensMm).trim() : "";
      if (!SUPPORTED_LENSES.includes(candidateLens)) {
        throw new ValidationError(
          `Unsupported cinema lens "${candidateLens || "empty"}". Choose one of: ${SUPPORTED_LENSES.join(", ")}mm.`
        );
      }
      lensMm = candidateLens;
    }
    const characterLock = Boolean(rawPayload.characterLock) || mode === "CHARACTER_REFERENCE";

    return {
      userId: userId || "",
      mode,
      model: LUFASH_MODEL_ID,
      modelDisplayName: LUFASH_MODEL_NAME,
      originalPrompt,
      enhancedPrompt,
      effectivePrompt: enhancedPrompt || originalPrompt,
      durationSeconds,
      aspectRatio,
      resolution,
      firstFrame: firstFrameRef,
      lastFrame: lastFrameRef,
      referenceImages,
      cinemaMode,
      lensMm,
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
