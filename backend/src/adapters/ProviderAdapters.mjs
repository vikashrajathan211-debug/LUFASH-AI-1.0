import crypto from "node:crypto";
import net from "node:net";
import { GpuNotConfiguredError, GpuServerError } from "../errors/ErrorHandlingSystem.mjs";
import { GpuModelServerAdapter } from "./GpuModelServerAdapter.mjs";

const ALLOWED_WAN_REGIONS = new Set(["cn-beijing", "ap-southeast-1"]);
const SAFE_WORKSPACE_ID_REGEX = /^[a-zA-Z0-9-]+$/;
const MAX_VIDEO_DOWNLOAD_BYTES = 200 * 1024 * 1024;

function isDisallowedHost(hostname) {
  const lower = String(hostname || "").toLowerCase();
  if (!lower || lower === "localhost" || lower.endsWith(".local")) return true;
  if (net.isIP(lower)) {
    if (lower === "127.0.0.1" || lower === "::1" || lower.startsWith("169.254.")) return true;
    if (lower.startsWith("10.") || lower.startsWith("192.168.")) return true;
    if (/^172\.(1[6-9]|2\d|3[0-1])\./.test(lower)) return true;
  }
  return false;
}

export function validateSafeHttpUrl(rawUrl, label = "URL") {
  let parsed;
  try {
    parsed = new URL(String(rawUrl || "").trim());
  } catch {
    throw new GpuServerError(`Invalid ${label} returned by provider.`, { statusCode: 502 });
  }
  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    throw new GpuServerError(`${label} must use http or https.`, { statusCode: 502 });
  }
  if (isDisallowedHost(parsed.hostname)) {
    throw new GpuServerError(`${label} points to a restricted address.`, { statusCode: 502 });
  }
  return parsed.toString();
}

export async function downloadRemoteVideoUrl(
  videoUrl,
  { fetchImpl = globalThis.fetch, timeoutMs = 60_000 } = {}
) {
  const safeUrl = validateSafeHttpUrl(videoUrl, "videoUrl");
  let res;
  try {
    res = await fetchImpl(safeUrl, {
      method: "GET",
      signal: AbortSignal.timeout(Math.max(timeoutMs, 30_000)),
    });
  } catch (err) {
    throw new GpuServerError(`Provider video download failed: ${err.message}`);
  }
  if (!res.ok) {
    throw new GpuServerError(`Provider video download HTTP ${res.status}`);
  }
  const arrayBuffer = await res.arrayBuffer();
  if (arrayBuffer.byteLength > MAX_VIDEO_DOWNLOAD_BYTES) {
    throw new GpuServerError("Downloaded video exceeds maximum allowed size.");
  }
  return Buffer.from(arrayBuffer);
}

function collectExactMediaFiles(gpuPayload) {
  const files = [];
  if (gpuPayload.firstFrame?.base64) {
    files.push({
      role: "first",
      mimeType: gpuPayload.firstFrame.mimeType || "image/jpeg",
      base64: gpuPayload.firstFrame.base64,
    });
  }
  if (gpuPayload.lastFrame?.base64) {
    files.push({
      role: "last",
      mimeType: gpuPayload.lastFrame.mimeType || "image/jpeg",
      base64: gpuPayload.lastFrame.base64,
    });
  }
  if (Array.isArray(gpuPayload.referenceImages)) {
    for (const ref of gpuPayload.referenceImages) {
      if (ref?.base64) {
        files.push({
          role: String(ref.role || "ASSET").toLowerCase(),
          mimeType: ref.mimeType || "image/jpeg",
          base64: ref.base64,
        });
      }
    }
  }
  return files;
}

function toDataUri(file) {
  return `data:${file.mimeType};base64,${file.base64}`;
}

export class HiggsfieldVideoAdapter {
  constructor({
    apiKeyId = process.env.HF_API_KEY_ID || "",
    apiKeySecret = process.env.HF_API_KEY_SECRET || "",
    timeoutMs = Number(process.env.GPU_REQUEST_TIMEOUT_MS || 30_000),
    fetchImpl = globalThis.fetch,
  } = {}) {
    this.apiKeyId = String(apiKeyId || "").trim();
    this.apiKeySecret = String(apiKeySecret || "").trim();
    this.timeoutMs = timeoutMs;
    this.fetchImpl = fetchImpl;
  }

  get isConfigured() {
    return Boolean(this.apiKeyId && this.apiKeySecret);
  }

  authHeader() {
    return `Key ${this.apiKeyId}:${this.apiKeySecret}`;
  }

  pickEndpoint(payload) {
    const mode = String(payload.mode || "");
    const identityLocked =
      Boolean(payload.characterLock) ||
      mode === "REFERENCE_TO_VIDEO" ||
      mode === "CHARACTER_REFERENCE" ||
      mode === "FIRST_LAST_FRAME" ||
      mode === "omni" ||
      mode === "frames" ||
      mode === "char";
    return identityLocked ? "higgsfield-ai/soul/v2/standard" : "higgsfield/cinema-studio/4.0";
  }

  async submitGeneration(gpuPayload) {
    if (!this.isConfigured) {
      throw new GpuNotConfiguredError("Higgsfield provider credentials are not configured.");
    }
    const endpoint = this.pickEndpoint(gpuPayload);
    const dataUris = collectExactMediaFiles(gpuPayload).map(toDataUri);
    const body = {
      prompt: gpuPayload.prompt || gpuPayload.originalPrompt,
      resolution: gpuPayload.resolution,
      aspect_ratio: gpuPayload.aspectRatio,
      duration_seconds: gpuPayload.durationSeconds,
      input_images: dataUris,
      reference_images: dataUris,
      lens_mm: gpuPayload.cinemaMode && gpuPayload.lensMm ? Number(gpuPayload.lensMm) : undefined,
      cinematic: Boolean(gpuPayload.cinemaMode),
      seed: Number.isInteger(gpuPayload.seed) ? gpuPayload.seed : undefined,
    };

    let res;
    try {
      res = await this.fetchImpl(`https://api.higgsfield.ai/${endpoint}`, {
        method: "POST",
        headers: {
          Authorization: this.authHeader(),
          "Content-Type": "application/json",
          "Idempotency-Key": crypto.randomUUID(),
        },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(this.timeoutMs),
      });
    } catch (err) {
      throw new GpuServerError(`Failed to reach Higgsfield: ${err.message}`);
    }
    if (!res.ok) {
      throw new GpuServerError(`Higgsfield rejected request (HTTP ${res.status}).`);
    }
    const data = await res.json();
    const remoteJobId = String(data?.request_id || data?.id || "").trim();
    if (!remoteJobId) {
      throw new GpuServerError("Higgsfield response missing request_id.");
    }
    return { remoteJobId, status: "PROCESSING" };
  }

  async fetchJobStatus(remoteJobId) {
    if (!this.isConfigured) {
      throw new GpuNotConfiguredError("Higgsfield provider credentials are not configured.");
    }
    let res;
    try {
      res = await this.fetchImpl(
        `https://api.higgsfield.ai/requests/${encodeURIComponent(remoteJobId)}/status`,
        {
          method: "GET",
          headers: { Authorization: this.authHeader() },
          signal: AbortSignal.timeout(this.timeoutMs),
        }
      );
    } catch (err) {
      throw new GpuServerError(`Higgsfield status request failed: ${err.message}`);
    }
    if (!res.ok) {
      throw new GpuServerError(`Higgsfield status error (HTTP ${res.status}).`);
    }
    const data = await res.json();
    const map = {
      queued: "WAITING",
      pending: "WAITING",
      running: "PROCESSING",
      processing: "PROCESSING",
      completed: "COMPLETED",
      succeeded: "COMPLETED",
      failed: "FAILED",
      error: "FAILED",
      rejected: "FAILED",
    };
    const status = map[String(data?.status || "").toLowerCase()] || "PROCESSING";
    const rawUrl = data?.output?.video?.url || data?.video?.url || null;
    const videoUrl = status === "COMPLETED" && rawUrl ? validateSafeHttpUrl(rawUrl, "videoUrl") : null;
    return {
      status,
      videoUrl,
      error: status === "FAILED" ? String(data?.error || data?.failure_reason || "Provider failure") : null,
    };
  }

  async fetchVideoOutput(_remoteJobId, videoUrl) {
    if (!videoUrl) {
      throw new GpuServerError("Higgsfield did not return a downloadable video URL.");
    }
    return downloadRemoteVideoUrl(videoUrl, {
      fetchImpl: this.fetchImpl,
      timeoutMs: this.timeoutMs,
    });
  }
}

export class WanVideoAdapter {
  constructor({
    apiKey = process.env.DASHSCOPE_API_KEY || "",
    workspaceId = process.env.WAN_WORKSPACE_ID || "",
    region = process.env.WAN_REGION || "cn-beijing",
    timeoutMs = Number(process.env.GPU_REQUEST_TIMEOUT_MS || 30_000),
    fetchImpl = globalThis.fetch,
  } = {}) {
    this.apiKey = String(apiKey || "").trim();
    this.workspaceId = String(workspaceId || "").trim();
    const cleanRegion = String(region || "cn-beijing").trim();
    this.region = ALLOWED_WAN_REGIONS.has(cleanRegion) ? cleanRegion : "cn-beijing";
    this.timeoutMs = timeoutMs;
    this.fetchImpl = fetchImpl;
  }

  get isConfigured() {
    return Boolean(this.apiKey && SAFE_WORKSPACE_ID_REGEX.test(this.workspaceId));
  }

  get baseHost() {
    if (!SAFE_WORKSPACE_ID_REGEX.test(this.workspaceId)) {
      throw new GpuServerError("Configured WAN_WORKSPACE_ID is invalid.", { statusCode: 500 });
    }
    return `https://${this.workspaceId}.${this.region}.maas.aliyuncs.com`;
  }

  pickModel(payload) {
    const mode = String(payload.mode || "");
    if (
      Boolean(payload.characterLock) ||
      mode === "REFERENCE_TO_VIDEO" ||
      mode === "CHARACTER_REFERENCE" ||
      mode === "omni" ||
      mode === "char"
    ) {
      return "wan2.7-r2v";
    }
    if (mode === "FIRST_LAST_FRAME" || mode === "frames") {
      return "wan2.7-i2v";
    }
    return "wan2.7-t2v";
  }

  async submitGeneration(gpuPayload) {
    if (!this.isConfigured) {
      throw new GpuNotConfiguredError("Wan AI credentials or workspace ID are not configured.");
    }
    const model = this.pickModel(gpuPayload);
    const files = collectExactMediaFiles(gpuPayload);
    const media = {};
    if (gpuPayload.mode === "FIRST_LAST_FRAME" || gpuPayload.mode === "frames") {
      const first = files.find((f) => f.role === "first");
      const last = files.find((f) => f.role === "last");
      media.frame_images = [
        first ? { frame: "first", url: toDataUri(first) } : null,
        last ? { frame: "last", url: toDataUri(last) } : null,
      ].filter(Boolean);
    } else if (files.length > 0) {
      media.reference_images = files.map(toDataUri);
    }

    let res;
    try {
      res = await this.fetchImpl(
        `${this.baseHost}/api/v1/services/aigc/video-generation/video-synthesis`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${this.apiKey}`,
            "Content-Type": "application/json",
            "X-DashScope-Async": "enable",
          },
          body: JSON.stringify({
            model,
            input: {
              prompt: gpuPayload.prompt || gpuPayload.originalPrompt,
              ...media,
            },
            parameters: {
              resolution: gpuPayload.resolution,
              ratio: gpuPayload.aspectRatio,
              duration: gpuPayload.durationSeconds,
              prompt_extend: false,
              watermark: false,
            },
          }),
          signal: AbortSignal.timeout(this.timeoutMs),
        }
      );
    } catch (err) {
      throw new GpuServerError(`Failed to reach Wan AI: ${err.message}`);
    }
    if (!res.ok) {
      throw new GpuServerError(`Wan AI rejected request (HTTP ${res.status}).`);
    }
    const data = await res.json();
    const remoteJobId = String(data?.output?.task_id || "").trim();
    if (!remoteJobId) {
      throw new GpuServerError("Wan AI response missing output.task_id.");
    }
    return { remoteJobId, status: "PROCESSING" };
  }

  async fetchJobStatus(remoteJobId) {
    if (!this.isConfigured) {
      throw new GpuNotConfiguredError("Wan AI credentials or workspace ID are not configured.");
    }
    let res;
    try {
      res = await this.fetchImpl(
        `${this.baseHost}/api/v1/tasks/${encodeURIComponent(remoteJobId)}`,
        {
          method: "GET",
          headers: { Authorization: `Bearer ${this.apiKey}` },
          signal: AbortSignal.timeout(this.timeoutMs),
        }
      );
    } catch (err) {
      throw new GpuServerError(`Wan AI status request failed: ${err.message}`);
    }
    if (!res.ok) {
      throw new GpuServerError(`Wan AI status error (HTTP ${res.status}).`);
    }
    const data = await res.json();
    const map = {
      PENDING: "WAITING",
      RUNNING: "PROCESSING",
      SUCCEEDED: "COMPLETED",
      FAILED: "FAILED",
      CANCELED: "FAILED",
    };
    const status = map[String(data?.output?.task_status || "").toUpperCase()] || "PROCESSING";
    const rawUrl = data?.output?.video_url || null;
    const videoUrl = status === "COMPLETED" && rawUrl ? validateSafeHttpUrl(rawUrl, "videoUrl") : null;
    return {
      status,
      videoUrl,
      error: status === "FAILED" ? String(data?.output?.message || "Provider failure") : null,
    };
  }

  async fetchVideoOutput(_remoteJobId, videoUrl) {
    if (!videoUrl) {
      throw new GpuServerError("Wan AI did not return a downloadable video URL.");
    }
    return downloadRemoteVideoUrl(videoUrl, {
      fetchImpl: this.fetchImpl,
      timeoutMs: this.timeoutMs,
    });
  }
}

export function createVideoProviderAdapter(env = process.env) {
  const provider = String(env.LUFASH_PROVIDER || "custom").trim().toLowerCase();
  if (provider === "higgsfield") {
    return new HiggsfieldVideoAdapter({
      apiKeyId: env.HF_API_KEY_ID || "",
      apiKeySecret: env.HF_API_KEY_SECRET || "",
      timeoutMs: Number(env.GPU_REQUEST_TIMEOUT_MS || 30_000),
    });
  }
  if (provider === "wan") {
    return new WanVideoAdapter({
      apiKey: env.DASHSCOPE_API_KEY || "",
      workspaceId: env.WAN_WORKSPACE_ID || "",
      region: env.WAN_REGION || "cn-beijing",
      timeoutMs: Number(env.GPU_REQUEST_TIMEOUT_MS || 30_000),
    });
  }
  return new GpuModelServerAdapter({
    serverUrl: env.GPU_SERVER_URL || env.LUFASH_ENDPOINT || "",
    apiKey: env.GPU_SERVER_API_KEY || env.LUFASH_API_KEY || "",
    timeoutMs: Number(env.GPU_REQUEST_TIMEOUT_MS || 30_000),
  });
}
