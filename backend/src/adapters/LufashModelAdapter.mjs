import { GpuNotConfiguredError } from "../errors/ErrorHandlingSystem.mjs";
import { LUFASH_MODEL_ID, LUFASH_MODEL_NAME } from "../managers/GenerationRequestManager.mjs";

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
    };
  }

  async dispatchGeneration({ jobId, normalizedRequest }) {
    if (!this.gpuAdapter.isConfigured) {
      throw new GpuNotConfiguredError(
        "Video generation is not yet available because the Lufash 1.0 GPU model server is not connected."
      );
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
    for (const ref of normalizedRequest.referenceImages) {
      const resolved = await this.resolveFramePayload(normalizedRequest.userId, ref);
      if (resolved) {
        referenceImages.push({ ...resolved, role: ref.role });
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
      return {
        mimeType: "image/jpeg",
        base64: frameRef.base64,
      };
    }
    return null;
  }
}
