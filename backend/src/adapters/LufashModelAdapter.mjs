import { GpuNotConfiguredError, UploadValidationError } from "../errors/ErrorHandlingSystem.mjs";
import {
  LUFASH_MODEL_ID,
  LUFASH_MODEL_NAME,
  MAX_REFERENCE_IMAGES,
  MAX_TOTAL_REFERENCE_BYTES,
} from "../managers/GenerationRequestManager.mjs";
import { buildDirectorPlan } from "../managers/DirectorPlanner.mjs";
import { VIDEO_MODEL_REGISTRY } from "../models/VideoModelRegistry.mjs";

export class LufashModelAdapter {
  constructor({ gpuAdapter, fileUploadManager }) {
    this.gpuAdapter = gpuAdapter;
    this.fileUploadManager = fileUploadManager;
  }

  get modelInfo() {
    return {
      id: LUFASH_MODEL_ID,
      displayName: LUFASH_MODEL_NAME,
      gpuConnected: Boolean(this.gpuAdapter.isConfigured),
      maxReferenceImages: MAX_REFERENCE_IMAGES,
    };
  }

  getProviderStatus() {
    const configured = Boolean(this.gpuAdapter.isConfigured);
    return {
      lufash_server: {
        configured,
        status: configured ? "CONFIGURED" : "SERVER OFFLINE",
        missingEnvKeys: configured ? [] : ["GPU_SERVER_URL"],
      },
    };
  }

  listVerifiedModels() {
    const configured = Boolean(this.gpuAdapter.isConfigured);
    return VIDEO_MODEL_REGISTRY.map((spec) => ({
      ...spec,
      available: configured,
      missingEnvKeys: configured ? [] : spec.requiredEnvKeys,
    }));
  }

  async dispatchGeneration({ jobId, normalizedRequest }) {
    if (!this.gpuAdapter.isConfigured) {
      throw new GpuNotConfiguredError(
        "SERVER OFFLINE — The self-hosted LUFASH 1.0.0 AI server is not configured (GPU_SERVER_URL missing)."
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

    const directorPlan = buildDirectorPlan({
      prompt: normalizedRequest.originalPrompt || normalizedRequest.effectivePrompt,
      durationSeconds: normalizedRequest.durationSeconds,
      aspectRatio: normalizedRequest.aspectRatio,
      resolution: normalizedRequest.resolution,
      referenceImages,
      firstFrame,
      negativePrompt: normalizedRequest.negativePrompt || "",
    });

    return this.gpuAdapter.submitGeneration({
      jobId,
      model: normalizedRequest.model || LUFASH_MODEL_ID,
      provider: "lufash_server",
      mode: normalizedRequest.mode,
      prompt: normalizedRequest.effectivePrompt,
      originalPrompt: normalizedRequest.originalPrompt,
      enhancedPrompt: normalizedRequest.enhancedPrompt,
      negativePrompt: normalizedRequest.negativePrompt || "",
      durationSeconds: normalizedRequest.durationSeconds,
      aspectRatio: normalizedRequest.aspectRatio,
      resolution: normalizedRequest.resolution,
      generateAudio: false,
      cinemaMode: normalizedRequest.cinemaMode,
      lensMm: normalizedRequest.lensMm,
      lensProfileId: normalizedRequest.lensProfileId || "",
      cameraProfileId: normalizedRequest.cameraProfileId || "",
      apertureLook: normalizedRequest.apertureLook || "",
      focusBehavior: normalizedRequest.focusBehavior || "",
      framingComposition: normalizedRequest.framingComposition || "",
      subjectMotion: normalizedRequest.subjectMotion || "",
      environmentalMotion: normalizedRequest.environmentalMotion || "",
      cameraMovement: normalizedRequest.cameraMovement || "",
      characterLock: normalizedRequest.characterLock,
      directorPlan,
      firstFrame,
      lastFrame,
      referenceImages,
    });
  }

  async syncRemoteStatus(remoteJobId, _providerId = "lufash_server") {
    return this.gpuAdapter.fetchJobStatus(remoteJobId);
  }

  async cancelRemoteJob(remoteJobId, _providerId = "lufash_server") {
    if (typeof this.gpuAdapter.cancelJob === "function") {
      return this.gpuAdapter.cancelJob(remoteJobId);
    }
    return false;
  }

  async downloadRemoteVideo(remoteJobId, videoUrl = null, _providerId = "lufash_server") {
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
