# Lufash 1.0 Video Generation Backend Foundation

Modular Node.js backend service designed for Lufash AI's private `Lufash 1.0` video generation engine.

## Components
- `src/api/videoGenerationRouter.mjs` — **Video Generation API** endpoints (`/api/v1/health`, `/api/v1/uploads`, `/api/v1/videos/generate`, `/api/v1/videos/jobs/:jobId`, `/api/v1/videos/jobs/:jobId/video`, `/api/v1/videos/history`)
- `src/managers/GenerationRequestManager.mjs` — **Generation Request Manager** validating all 5 modes, prompts, settings, and model ID (`lufash_1_0`)
- `src/adapters/LufashModelAdapter.mjs` — **Lufash 1.0 Model Adapter** resolving user-owned private frames/references and formatting structured GPU jobs
- `src/adapters/GpuModelServerAdapter.mjs` — **GPU Model Connection** interface for your future self-hosted GPU video server
- `src/managers/JobQueueManager.mjs` — **Job Queue Manager** tracking jobs (`WAITING`, `PROCESSING`, `COMPLETED`, `FAILED`)
- `src/managers/FileUploadManager.mjs` — **File Upload Manager** validating JPEG/PNG/WEBP magic bytes, max size, and per-user private filesystem confinement
- `src/managers/VideoOutputManager.mjs` — **Video Output Manager** storing and serving private user-scoped MP4 files
- `src/managers/GenerationStatusManager.mjs` — **Generation Status Manager** enforcing non-fake job transitions
- `src/errors/ErrorHandlingSystem.mjs` — **Error Handling System** with typed HTTP error codes (`503 GPU_SERVER_NOT_CONFIGURED` when unlinked)
- `src/middleware/authMiddleware.mjs` — Firebase ID Token verification & per-user sliding-window rate limiting

## Connecting Your GPU Video Server
1. Copy `backend/.env.example` to `backend/.env`.
2. Set `FIREBASE_WEB_API_KEY`, `GPU_SERVER_URL`, and `GPU_SERVER_API_KEY` on the server (never in Android `BuildConfig`).
3. Implement the GPU server contract documented in `src/adapters/GpuModelServerAdapter.mjs`:
   - `POST {GPU_SERVER_URL}/v1/lufash/generate`
   - `GET {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}`
   - `GET {GPU_SERVER_URL}/v1/lufash/jobs/{remoteJobId}/output`
4. Set `VIDEO_BACKEND_URL` in the Android build config to point the mobile app to this backend.
