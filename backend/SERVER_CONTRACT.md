# LUFASH AI 1.0.0 — Self-Hosted Server Contract

This backend connects **only** to your own self-hosted Lufash AI inference server.
Third-party video providers, external API keys, billing, and subscription systems are excluded.

## Environment Variables (Backend Only)

- `GPU_SERVER_URL` — HTTPS base URL of your deployed Lufash AI GPU inference server (no trailing slash).
- `GPU_SERVER_API_KEY` — Optional Bearer token sent to your GPU server (`Authorization: Bearer ...`).
- `GPU_REQUEST_TIMEOUT_MS` — Optional HTTP request timeout (default `30000`).
- `PORT` — HTTP server port (default `8080`).

## Required GPU Inference Server Endpoints

1. **Submit generation task**
   - `POST {GPU_SERVER_URL}/v1/lufash/generate`
   - Headers: `Content-Type: application/json`, optional `Authorization: Bearer {GPU_SERVER_API_KEY}`
   - Request JSON: `{ jobId, model: "lufash_1_0", mode, prompt, originalPrompt, enhancedPrompt, negativePrompt, durationSeconds, aspectRatio, resolution, cinemaMode, lensMm, lensProfileId, cameraProfileId, apertureLook, focusBehavior, framingComposition, subjectMotion, environmentalMotion, cameraMovement, characterLock, firstFrame, lastFrame, referenceImages }`
   - Response (`200`/`202`): `{ remoteJobId: string, status: "WAITING" | "PROCESSING", stage?: string, progressPercent?: number, estimatedRemainingSeconds?: number }`

2. **Check task status**
   - `GET {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}`
   - Response (`200`): `{ status: "WAITING" | "PROCESSING" | "COMPLETED" | "FAILED" | "CANCELLED", stage?: string, progressPercent?: number, estimatedRemainingSeconds?: number, error?: string, outputPath?: string }`

3. **Download generated MP4**
   - `GET {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}/output`
   - Response (`200`): `video/mp4` binary stream matching the requested duration and resolution.

4. **Optional task cancel**
   - `POST {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}/cancel`
   - Response (`200`): `{ ok: true }`

## Public App-Facing Endpoints

- `GET /api/v1/health` — Returns `{ status, engine: "lufash_server", serverStatus: "ONLINE" | "SERVER OFFLINE", model }`
- `GET /api/v1/models` — Returns the single `lufash_1_0` (`LUFASH 1.0.0 — SERVER`) spec.
- `POST /api/v1/uploads` — Authenticated image upload (JPG/PNG/WEBP).
- `POST /api/v1/videos/generate` — Submits a validated task to `GPU_SERVER_URL` (returns `503 GPU_SERVER_NOT_CONFIGURED` if offline).
- `GET /api/v1/videos/jobs/{jobId}` — Polls real server task status.
- `POST /api/v1/videos/jobs/{jobId}/cancel` — Cancels a running task when supported.
- `GET /api/v1/videos/jobs/{jobId}/video` — Streams the verified private MP4.
