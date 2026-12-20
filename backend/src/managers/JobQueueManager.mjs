import crypto from "node:crypto";
import { ForbiddenError, NotFoundError } from "../errors/ErrorHandlingSystem.mjs";
import { JOB_STATUS } from "./GenerationStatusManager.mjs";
import { verifyGeneratedVideoBuffer } from "./MediaVerifier.mjs";

export class InMemoryJobStore {
  constructor() {
    this.jobs = new Map();
  }

  async create(job) {
    this.jobs.set(job.jobId, { ...job });
    return this.jobs.get(job.jobId);
  }

  async get(jobId) {
    const job = this.jobs.get(jobId);
    return job ? { ...job } : null;
  }

  async update(jobId, patch) {
    const existing = this.jobs.get(jobId);
    if (!existing) return null;
    const next = { ...existing, ...patch, updatedAt: new Date().toISOString() };
    this.jobs.set(jobId, next);
    return { ...next };
  }

  async listByUser(userId, limit = 25) {
    return [...this.jobs.values()]
      .filter((j) => j.userId === userId)
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      .slice(0, limit)
      .map((j) => ({ ...j }));
  }
}

export class JobQueueManager {
  constructor({
    jobStore = new InMemoryJobStore(),
    statusManager,
    modelAdapter,
    videoOutputManager,
  }) {
    this.jobStore = jobStore;
    this.statusManager = statusManager;
    this.modelAdapter = modelAdapter;
    this.videoOutputManager = videoOutputManager;
  }

  async enqueueAndDispatch(normalizedRequest) {
    const now = new Date().toISOString();
    const jobId = `job_${crypto.randomUUID().replace(/-/g, "")}`;
    const initialJob = {
      jobId,
      userId: normalizedRequest.userId,
      mode: normalizedRequest.mode,
      model: normalizedRequest.model,
      provider: normalizedRequest.provider || "custom",
      modelDisplayName: normalizedRequest.modelDisplayName,
      originalPrompt: normalizedRequest.originalPrompt,
      enhancedPrompt: normalizedRequest.enhancedPrompt,
      effectivePrompt: normalizedRequest.effectivePrompt,
      durationSeconds: normalizedRequest.durationSeconds,
      aspectRatio: normalizedRequest.aspectRatio,
      resolution: normalizedRequest.resolution,
      generateAudio: Boolean(normalizedRequest.generateAudio),
      status: JOB_STATUS.WAITING,
      stage: "QUEUED",
      progressPercent: null,
      remoteJobId: "",
      estimatedRemainingSeconds: null,
      mediaVerification: null,
      retryCount: 0,
      normalizedRequest: cloneRequestForRetry(normalizedRequest),
      error: null,
      videoOutputRef: null,
      videoOutputPath: null,
      startedAt: now,
      completedAt: null,
      createdAt: now,
      updatedAt: now,
    };

    await this.jobStore.create(initialJob);

    try {
      const dispatchResult = await this.modelAdapter.dispatchGeneration({
        jobId,
        normalizedRequest,
      });
      const nextStatus =
        dispatchResult.status === JOB_STATUS.WAITING
          ? JOB_STATUS.WAITING
          : JOB_STATUS.PROCESSING;

      this.statusManager.assertValidTransition(JOB_STATUS.WAITING, nextStatus);
      return await this.jobStore.update(jobId, {
        status: nextStatus,
        stage: parseOptionalStage(dispatchResult, nextStatus),
        progressPercent: parseOptionalProgressPercent(dispatchResult),
        remoteJobId: dispatchResult.remoteJobId,
        estimatedRemainingSeconds: parseOptionalEtaSeconds(dispatchResult),
      });
    } catch (err) {
      this.statusManager.assertValidTransition(JOB_STATUS.WAITING, JOB_STATUS.FAILED, {
        errorMessage: err.message,
      });
      await this.jobStore.update(jobId, {
        status: JOB_STATUS.FAILED,
        stage: "FAILED",
        progressPercent: null,
        error: {
          code: err.code || "DISPATCH_FAILED",
          message: err.message,
        },
        completedAt: new Date().toISOString(),
      });
      throw err;
    }
  }

  async cancelJobForUser({ userId, jobId }) {
    const job = await this.jobStore.get(jobId);
    if (!job) {
      throw new NotFoundError(`Generation job "${jobId}" not found.`);
    }
    if (job.userId !== userId) {
      throw new ForbiddenError("You do not have permission to cancel this generation job.");
    }
    if (
      job.status === JOB_STATUS.COMPLETED ||
      job.status === JOB_STATUS.FAILED ||
      job.status === JOB_STATUS.CANCELLED
    ) {
      return job;
    }
    let providerCancelled = false;
    if (job.remoteJobId && typeof this.modelAdapter.cancelRemoteJob === "function") {
      providerCancelled = await this.modelAdapter.cancelRemoteJob(job.remoteJobId, job.provider || "custom");
    }
    this.statusManager.assertValidTransition(job.status, JOB_STATUS.CANCELLED);
    return this.jobStore.update(jobId, {
      status: JOB_STATUS.CANCELLED,
      stage: "CANCELLED",
      progressPercent: null,
      estimatedRemainingSeconds: null,
      error: {
        code: "CANCELLED",
        message: providerCancelled
          ? "Cancelled on provider."
          : "Job marked cancelled locally (provider does not support remote cancellation).",
      },
      completedAt: new Date().toISOString(),
    });
  }

  async retryJobForUser({ userId, jobId }) {
    const job = await this.jobStore.get(jobId);
    if (!job) {
      throw new NotFoundError(`Generation job "${jobId}" not found.`);
    }
    if (job.userId !== userId) {
      throw new ForbiddenError("You do not have permission to retry this generation job.");
    }
    if (job.status !== JOB_STATUS.FAILED && job.status !== JOB_STATUS.CANCELLED) {
      throw new ForbiddenError("Only failed or cancelled generation jobs can be retried.");
    }
    if (!job.normalizedRequest) {
      throw new NotFoundError("Original job parameters are unavailable for retry.");
    }
    return this.enqueueAndDispatch({
      ...job.normalizedRequest,
      userId,
    });
  }

  async transferJobsToUser({ fromUserId, toUserId }) {
    const guestJobs = await this.jobStore.listByUser(fromUserId, 200);
    let transferred = 0;
    for (const job of guestJobs) {
      const movedOutput = await this.videoOutputManager.transferVideoOutputToUser({
        fromUserId,
        toUserId,
        job,
      });
      const updatedRequest = job.normalizedRequest
        ? { ...job.normalizedRequest, userId: toUserId }
        : null;
      await this.jobStore.update(job.jobId, {
        userId: toUserId,
        videoOutputPath: movedOutput.videoOutputPath,
        videoOutputRef: movedOutput.videoOutputRef,
        normalizedRequest: updatedRequest,
      });
      transferred += 1;
    }
    return transferred;
  }

  async getJobForUser({ userId, jobId }) {
    const job = await this.jobStore.get(jobId);
    if (!job) {
      throw new NotFoundError(`Generation job "${jobId}" not found.`);
    }
    if (job.userId !== userId) {
      throw new ForbiddenError("You do not have permission to view this generation job.");
    }

    if (
      (job.status === JOB_STATUS.WAITING || job.status === JOB_STATUS.PROCESSING) &&
      job.remoteJobId
    ) {
      const remote = await this.modelAdapter.syncRemoteStatus(job.remoteJobId, job.provider || "custom");
      const remoteStatus = String(remote.status || "").toUpperCase();

      const remoteEta = parseOptionalEtaSeconds(remote);
      const remoteProgress = parseOptionalProgressPercent(remote);
      const remoteStage = parseOptionalStage(remote, remoteStatus);

      if (remoteStatus === JOB_STATUS.PROCESSING && job.status === JOB_STATUS.WAITING) {
        this.statusManager.assertValidTransition(job.status, JOB_STATUS.PROCESSING);
        return await this.jobStore.update(jobId, {
          status: JOB_STATUS.PROCESSING,
          stage: remoteStage || "RENDERING",
          progressPercent: remoteProgress,
          estimatedRemainingSeconds: remoteEta,
        });
      }

      if (
        remoteStatus === JOB_STATUS.PROCESSING &&
        (remoteEta !== job.estimatedRemainingSeconds ||
          remoteProgress !== job.progressPercent ||
          remoteStage !== job.stage)
      ) {
        return await this.jobStore.update(jobId, {
          stage: remoteStage || job.stage || "RENDERING",
          progressPercent: remoteProgress,
          estimatedRemainingSeconds: remoteEta,
        });
      }

      if (remoteStatus === JOB_STATUS.FAILED) {
        const errorMsg = String(remote.error || "Video generation failed on provider server.");
        this.statusManager.assertValidTransition(job.status, JOB_STATUS.FAILED, {
          errorMessage: errorMsg,
        });
        return await this.jobStore.update(jobId, {
          status: JOB_STATUS.FAILED,
          stage: "FAILED",
          progressPercent: null,
          estimatedRemainingSeconds: null,
          error: { code: "GPU_GENERATION_FAILED", message: errorMsg },
          completedAt: new Date().toISOString(),
        });
      }

      if (remoteStatus === JOB_STATUS.COMPLETED) {
        await this.jobStore.update(jobId, { stage: "DOWNLOADING" });
        const videoBytes = await this.modelAdapter.downloadRemoteVideo(
          job.remoteJobId,
          remote.videoUrl,
          job.provider || "custom"
        );
        const mediaVerification = await verifyGeneratedVideoBuffer(videoBytes, {
          requestedDurationSeconds: job.durationSeconds,
          expectAudio: Boolean(job.generateAudio),
        });
        const saved = await this.videoOutputManager.savePrivateVideoOutput({
          userId,
          jobId,
          videoBuffer: videoBytes,
        });
        this.statusManager.assertValidTransition(job.status, JOB_STATUS.COMPLETED, {
          videoOutputRef: saved.videoOutputRef,
        });
        return await this.jobStore.update(jobId, {
          status: JOB_STATUS.COMPLETED,
          stage: "COMPLETED",
          progressPercent: 100,
          estimatedRemainingSeconds: 0,
          mediaVerification,
          videoOutputRef: saved.videoOutputRef,
          videoOutputPath: saved.privatePath,
          completedAt: new Date().toISOString(),
        });
      }
    }

    return job;
  }

  async listHistoryForUser({ userId }) {
    const jobs = await this.jobStore.listByUser(userId);
    return jobs.map((job) => sanitizeJobResponse(job));
  }
}

export function sanitizeJobResponse(job) {
  return {
    jobId: job.jobId,
    providerTaskId: job.remoteJobId || "",
    provider: job.provider || "custom",
    mode: job.mode,
    modelId: job.model,
    model: job.modelDisplayName || job.model,
    originalPrompt: job.originalPrompt,
    enhancedPrompt: job.enhancedPrompt,
    durationSeconds: job.durationSeconds,
    aspectRatio: job.aspectRatio,
    resolution: job.resolution,
    generateAudio: Boolean(job.generateAudio),
    status: job.status,
    stage: job.stage || defaultStageForStatus(job.status),
    progressPercent:
      typeof job.progressPercent === "number" && Number.isFinite(job.progressPercent)
        ? Math.max(0, Math.min(100, Math.round(job.progressPercent)))
        : job.status === JOB_STATUS.COMPLETED
          ? 100
          : null,
    estimatedRemainingSeconds:
      typeof job.estimatedRemainingSeconds === "number" && Number.isFinite(job.estimatedRemainingSeconds)
        ? Math.max(0, Math.round(job.estimatedRemainingSeconds))
        : null,
    mediaVerification: job.mediaVerification || null,
    error: job.error,
    videoUrl: job.status === JOB_STATUS.COMPLETED ? `/api/v1/videos/jobs/${job.jobId}/video` : null,
    startedAt: job.startedAt || job.createdAt,
    completedAt: job.completedAt || null,
    createdAt: job.createdAt,
    updatedAt: job.updatedAt,
  };
}

function defaultStageForStatus(status) {
  if (status === JOB_STATUS.COMPLETED) return "COMPLETED";
  if (status === JOB_STATUS.FAILED) return "FAILED";
  if (status === JOB_STATUS.CANCELLED) return "CANCELLED";
  if (status === JOB_STATUS.PROCESSING) return "RENDERING";
  return "QUEUED";
}

const ALLOWED_STAGES = new Set([
  "CONNECTING",
  "UPLOADING_REFERENCES",
  "QUEUED",
  "ACCEPTED",
  "PROCESSING",
  "GENERATING_FRAMES",
  "GENERATING_AUDIO",
  "RENDERING",
  "FINALIZING",
  "DOWNLOADING",
  "VERIFYING_MP4",
  "COMPLETED",
  "FAILED",
  "CANCELLED",
]);

function parseOptionalStage(source, fallbackStatus) {
  const raw = typeof source?.stage === "string" ? source.stage.trim().toUpperCase() : "";
  if (ALLOWED_STAGES.has(raw)) {
    return raw;
  }
  return defaultStageForStatus(fallbackStatus);
}

function parseOptionalProgressPercent(source) {
  if (!source || typeof source !== "object") return null;
  const candidate = source.progressPercent ?? source.progress ?? null;
  if (candidate === null || candidate === undefined || candidate === "") return null;
  const num = Number(candidate);
  if (!Number.isFinite(num) || num < 0 || num > 100) return null;
  return Math.round(num);
}

function parseOptionalEtaSeconds(source) {
  if (!source || typeof source !== "object") return null;
  const candidate =
    source.estimatedRemainingSeconds ??
    source.etaSeconds ??
    source.estimated_seconds ??
    null;
  if (candidate === null || candidate === undefined || candidate === "") return null;
  const num = Number(candidate);
  if (!Number.isFinite(num) || num < 0) return null;
  return Math.round(num);
}

function cloneRequestForRetry(normalizedRequest) {
  if (!normalizedRequest || typeof normalizedRequest !== "object") return null;
  return {
    ...normalizedRequest,
    referenceImages: Array.isArray(normalizedRequest.referenceImages)
      ? normalizedRequest.referenceImages.map((ref) => ({ ...ref }))
      : [],
  };
}
