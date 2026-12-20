import net from "node:net";
import { GpuNotConfiguredError, GpuServerError } from "../errors/ErrorHandlingSystem.mjs";

/**
 * Interface / HTTP client adapter for connecting a self-hosted GPU video generation server
 * running the Lufash 1.0 model.
 *
 * Expected GPU Server Contract:
 * 1. POST {GPU_SERVER_URL}/v1/lufash/generate
 *    Headers: Authorization: Bearer {GPU_SERVER_API_KEY}, Content-Type: application/json
 *    Body: { jobId, mode, prompt, originalPrompt, enhancedPrompt, durationSeconds,
 *            aspectRatio, resolution, model: "lufash_1_0", firstFrame, lastFrame, referenceImages }
 *    Response: 202/200 { remoteJobId: string, status: "WAITING" | "PROCESSING" }
 *
 * 2. GET {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}
 *    Headers: Authorization: Bearer {GPU_SERVER_API_KEY}
 *    Response: 200 { status: "WAITING" | "PROCESSING" | "COMPLETED" | "FAILED", error?: string, outputPath?: string }
 *
 * 3. GET {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}/output
 *    Headers: Authorization: Bearer {GPU_SERVER_API_KEY}
 *    Response: 200 (video/mp4 binary stream)
 */
export class GpuModelServerAdapter {
  constructor({
    serverUrl = process.env.GPU_SERVER_URL || "",
    apiKey = process.env.GPU_SERVER_API_KEY || "",
    timeoutMs = Number(process.env.GPU_REQUEST_TIMEOUT_MS || 30_000),
    fetchImpl = globalThis.fetch,
  } = {}) {
    this.serverUrl = String(serverUrl || "").trim().replace(/\/+$/, "");
    this.apiKey = String(apiKey || "").trim();
    this.timeoutMs = timeoutMs;
    this.fetchImpl = fetchImpl;
  }

  get isConfigured() {
    return this.serverUrl.length > 0;
  }

  validateConfiguredEndpoint() {
    if (!this.isConfigured) {
      throw new GpuNotConfiguredError();
    }
    let parsed;
    try {
      parsed = new URL(this.serverUrl);
    } catch {
      throw new GpuServerError("Configured GPU_SERVER_URL is not a valid URL.", { statusCode: 500 });
    }
    if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
      throw new GpuServerError("GPU_SERVER_URL must use http or https.", { statusCode: 500 });
    }
    const allowPrivate = process.env.ALLOW_PRIVATE_GPU_URL === "true";
    if (!allowPrivate && isDisallowedHost(parsed.hostname)) {
      throw new GpuServerError(
        "GPU_SERVER_URL points to a restricted local/private address.",
        { statusCode: 500 }
      );
    }
    return parsed.toString().replace(/\/+$/, "");
  }

  buildHeaders(extra = {}) {
    const headers = { ...extra };
    if (this.apiKey) {
      headers.Authorization = `Bearer ${this.apiKey}`;
    }
    return headers;
  }

  async submitGeneration(gpuPayload) {
    const baseUrl = this.validateConfiguredEndpoint();
    let res;
    try {
      res = await this.fetchImpl(`${baseUrl}/v1/lufash/generate`, {
        method: "POST",
        headers: this.buildHeaders({ "Content-Type": "application/json" }),
        body: JSON.stringify(gpuPayload),
        signal: AbortSignal.timeout(this.timeoutMs),
      });
    } catch (err) {
      throw new GpuServerError(`Failed to reach Lufash 1.0 GPU server: ${err.message}`);
    }

    if (!res.ok) {
      const detail = await safeReadText(res);
      throw new GpuServerError(`GPU server rejected request (HTTP ${res.status}): ${detail}`);
    }

    const data = await res.json();
    if (!data?.remoteJobId) {
      throw new GpuServerError("GPU server response missing remoteJobId.");
    }
    const rawEta =
      data.estimatedRemainingSeconds ??
      data.etaSeconds ??
      data.estimated_seconds ??
      null;
    const etaNum = rawEta !== null && rawEta !== undefined && rawEta !== "" ? Number(rawEta) : NaN;
    const rawProgress = data.progressPercent ?? data.progress ?? null;
    const progressNum =
      rawProgress !== null && rawProgress !== undefined && rawProgress !== "" ? Number(rawProgress) : NaN;
    return {
      remoteJobId: String(data.remoteJobId),
      status: String(data.status || "PROCESSING"),
      stage: typeof data.stage === "string" && data.stage.trim() ? data.stage.trim().toUpperCase() : null,
      progressPercent:
        Number.isFinite(progressNum) && progressNum >= 0 && progressNum <= 100
          ? Math.round(progressNum)
          : null,
      estimatedRemainingSeconds:
        Number.isFinite(etaNum) && etaNum >= 0 ? Math.round(etaNum) : null,
    };
  }

  async fetchJobStatus(remoteJobId) {
    const baseUrl = this.validateConfiguredEndpoint();
    let res;
    try {
      res = await this.fetchImpl(
        `${baseUrl}/v1/lufash/jobs/${encodeURIComponent(remoteJobId)}`,
        {
          method: "GET",
          headers: this.buildHeaders(),
          signal: AbortSignal.timeout(this.timeoutMs),
        }
      );
    } catch (err) {
      throw new GpuServerError(`GPU status request failed: ${err.message}`);
    }

    if (!res.ok) {
      const detail = await safeReadText(res);
      throw new GpuServerError(`GPU status error (HTTP ${res.status}): ${detail}`);
    }
    return await res.json();
  }

  async fetchVideoOutput(remoteJobId) {
    const baseUrl = this.validateConfiguredEndpoint();
    let res;
    try {
      res = await this.fetchImpl(
        `${baseUrl}/v1/lufash/jobs/${encodeURIComponent(remoteJobId)}/output`,
        {
          method: "GET",
          headers: this.buildHeaders(),
          signal: AbortSignal.timeout(Math.max(this.timeoutMs, 60_000)),
        }
      );
    } catch (err) {
      throw new GpuServerError(`GPU output download failed: ${err.message}`);
    }

    if (!res.ok) {
      const detail = await safeReadText(res);
      throw new GpuServerError(`GPU output HTTP ${res.status}: ${detail}`);
    }
    const arrayBuffer = await res.arrayBuffer();
    return Buffer.from(arrayBuffer);
  }

  async cancelJob(remoteJobId) {
    if (!this.isConfigured || !remoteJobId) return false;
    const baseUrl = this.validateConfiguredEndpoint();
    try {
      const res = await this.fetchImpl(
        `${baseUrl}/v1/lufash/jobs/${encodeURIComponent(remoteJobId)}/cancel`,
        {
          method: "POST",
          headers: this.buildHeaders(),
          signal: AbortSignal.timeout(Math.min(this.timeoutMs, 10_000)),
        }
      );
      return res.ok;
    } catch {
      return false;
    }
  }
}

function isDisallowedHost(hostname) {
  const lower = String(hostname || "").toLowerCase();
  if (lower === "localhost" || lower.endsWith(".local")) return true;
  if (net.isIP(lower)) {
    if (lower === "127.0.0.1" || lower === "::1" || lower.startsWith("169.254.")) return true;
    if (lower.startsWith("10.") || lower.startsWith("192.168.")) return true;
    if (/^172\.(1[6-9]|2\d|3[0-1])\./.test(lower)) return true;
  }
  return false;
}

async function safeReadText(res) {
  try {
    return (await res.text()).slice(0, 300);
  } catch {
    return "";
  }
}
