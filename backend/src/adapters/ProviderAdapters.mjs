import { GpuModelServerAdapter } from "./GpuModelServerAdapter.mjs";

/**
 * LUFASH AI 1.0.0 — Strictly self-hosted server adapter factory.
 * Third-party video generation providers are intentionally removed.
 */
export function createVideoProviderAdapter(env = process.env) {
  return new GpuModelServerAdapter({
    serverUrl: env.GPU_SERVER_URL || env.LUFASH_ENDPOINT || "",
    apiKey: env.GPU_SERVER_API_KEY || env.LUFASH_API_KEY || "",
    timeoutMs: Number(env.GPU_REQUEST_TIMEOUT_MS || 30_000),
  });
}
