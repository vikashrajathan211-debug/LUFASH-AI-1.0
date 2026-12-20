import { GpuNotConfiguredError, UploadValidationError } from "../errors/ErrorHandlingSystem.mjs";
import {
  LUFASH_MODEL_ID,
  LUFASH_MODEL_NAME,
  MAX_REFERENCE_IMAGES,
  MAX_TOTAL_REFERENCE_BYTES,
} from "../managers/GenerationRequestManager.mjs";

export class LufashModelAdapter {
  constructor({ gpuAdapter, fileUploadManager }) {
    this.gpuAdapter = gpuAdapter;
    this.fileUploadManager = fileUploadManager;
  }

  get modelInfo() {
    return {
      id: LUFASH_MODEL_ID,
      displayName: LUFASH_MODEL_NAME,
      gpuConnected: this.gpuAdapter.isConfigured,
      maxReferenceImages: MAX_REFERENCE_IMAGES,
    };
  }

  async dispatchGeneration({ jobId, normalizedRequest }) {
    if (!this.gpuAdapter.isConfigured) {
      throw new GpuNotConfiguredError(
        "Video generation is not yet available because the Lufash 1.0 GPU model server is not connected."
      );
    }

    if (normalizedRequest.referenceImages.length > MAX_REFERENCE_IMAGES) {
      throw new UploadValidationError(`Maximum ${MAX_REFERENCE_IMAGES} images allowed.`);
    }

    const firstFrame = await this.resolveFramePayload(
      normalizedRequest.userId,
      normalizedRequest.firstFrame
    );
    const lastFrame = await this.resolveFramePayload(
      normalizedRequest.userId,
      normalizedRequest.lastFrame
    );

    const referenceImages = [];
    let totalReferenceBytes = 0;
    for (let idx = 0; idx < normalizedRequest.referenceImages.length; idx++) {
      const ref = normalizedRequest.referenceImages[idx];
      const resolved = await this.resolveFramePayload(normalizedRequest.userId, ref);
      if (resolved) {
        totalReferenceBytes += Number(resolved.byteLength || 0);
        if (totalReferenceBytes > MAX_TOTAL_REFERENCE_BYTES) {
          throw new UploadValidationError(
            `Total reference image upload size exceeds ${Math.round(MAX_TOTAL_REFERENCE_BYTES / (1024 * 1024))} MB.`
          );
        }
        referenceImages.push({
          ...resolved,
          role: ref.role,
          order: typeof ref.order === "number" ? ref.order : idx,
        });
      }
    }

    return this.gpuAdapter.submitGeneration({
      jobId,
      model: LUFASH_MODEL_ID,
      mode: normalizedRequest.mode,
      prompt: normalizedRequest.effectivePrompt,
      originalPrompt: normalizedRequest.originalPrompt,
      enhancedPrompt: normalizedRequest.enhancedPrompt,
      durationSeconds: normalizedRequest.durationSeconds,
      aspectRatio: normalizedRequest.aspectRatio,
      resolution: normalizedRequest.resolution,
      cinemaMode: normalizedRequest.cinemaMode,
      lensMm: normalizedRequest.lensMm,
      characterLock: normalizedRequest.characterLock,
      firstFrame,
      lastFrame,
      referenceImages,
    });
  }

  async syncRemoteStatus(remoteJobId) {
    return this.gpuAdapter.fetchJobStatus(remoteJobId);
  }

  async downloadRemoteVideo(remoteJobId, videoUrl = null) {
    return this.gpuAdapter.fetchVideoOutput(remoteJobId, videoUrl);
  }

  async resolveFramePayload(userId, frameRef) {
    if (!frameRef) return null;
    if (frameRef.uploadId) {
      return this.fileUploadManager.resolveOwnedUploadBase64({
        userId,
        uploadId: frameRef.uploadId,
      });
    }
    if (frameRef.base64) {
      const byteLength = Buffer.from(frameRef.base64, "base64").byteLength;
      return {
        mimeType: "image/jpeg",
        byteLength,
        base64: frameRef.base64,
      };
    }
    return null;
  }
}
