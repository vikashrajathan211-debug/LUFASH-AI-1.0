import http from "node:http";
import path from "node:path";
import { createVideoProviderAdapter } from "./adapters/ProviderAdapters.mjs";
import { LufashModelAdapter } from "./adapters/LufashModelAdapter.mjs";
import { createVideoGenerationHandler } from "./api/videoGenerationRouter.mjs";
import { AdminPinAuthManager } from "./managers/AdminPinAuthManager.mjs";
import { EmailOtpAuthManager } from "./managers/EmailOtpAuthManager.mjs";
import { FileUploadManager } from "./managers/FileUploadManager.mjs";
import { GenerationRequestManager } from "./managers/GenerationRequestManager.mjs";
import { GenerationStatusManager } from "./managers/GenerationStatusManager.mjs";
import { GuestSessionManager } from "./managers/GuestSessionManager.mjs";
import { InMemoryJobStore, JobQueueManager } from "./managers/JobQueueManager.mjs";
import { VideoOutputManager } from "./managers/VideoOutputManager.mjs";
import {
  SlidingWindowRateLimiter,
  createFirebaseTokenVerifier,
} from "./middleware/authMiddleware.mjs";

export function createLufashBackendApp({
  storageRoot = process.env.PRIVATE_STORAGE_DIR || path.resolve(process.cwd(), "storage", "private"),
  verifyToken = createFirebaseTokenVerifier(),
  gpuAdapter = createVideoProviderAdapter(),
  jobStore = new InMemoryJobStore(),
  emailOtpManager = new EmailOtpAuthManager(),
  adminPin = process.env.ADMIN_PIN || "",
  adminName = process.env.ADMIN_NAME || "",
  ownerPhone = process.env.OWNER_PHONE || "",
  ownerEmail = process.env.OWNER_EMAIL || "",
  adminPinManager = new AdminPinAuthManager({ adminPin, adminName, ownerPhone, ownerEmail }),
  guestSessionManager = new GuestSessionManager(),
  allowGuestGeneration = String(process.env.ALLOW_GUEST_GENERATION || "true").toLowerCase() !== "false",
} = {}) {
  const rateLimiter = new SlidingWindowRateLimiter({
    maxRequests: Number(process.env.RATE_LIMIT_MAX_PER_MIN || 20),
  });
  const guestRateLimiter = new SlidingWindowRateLimiter({
    maxRequests: Number(process.env.GUEST_RATE_LIMIT_MAX_PER_MIN || 12),
  });
  const authRateLimiter = new SlidingWindowRateLimiter({
    maxRequests: Number(process.env.AUTH_RATE_LIMIT_MAX_PER_MIN || 15),
  });
  const requestManager = new GenerationRequestManager();
  const fileUploadManager = new FileUploadManager({ storageRoot });
  const videoOutputManager = new VideoOutputManager({ storageRoot });
  const statusManager = new GenerationStatusManager();
  const modelAdapter = new LufashModelAdapter({ gpuAdapter, fileUploadManager });
  const jobQueueManager = new JobQueueManager({
    jobStore,
    statusManager,
    modelAdapter,
    videoOutputManager,
  });

  const handler = createVideoGenerationHandler({
    verifyToken,
    rateLimiter,
    guestRateLimiter,
    authRateLimiter,
    emailOtpManager,
    adminPinManager,
    guestSessionManager,
    allowGuestGeneration,
    requestManager,
    fileUploadManager,
    jobQueueManager,
    videoOutputManager,
    modelAdapter,
    ownerPhone,
    ownerEmail,
  });

  return {
    handler,
    modelAdapter,
    jobQueueManager,
    fileUploadManager,
    videoOutputManager,
    emailOtpManager,
    adminPinManager,
    guestSessionManager,
  };
}

const isEntrypoint =
  typeof process !== "undefined" &&
  process.argv[1] &&
  import.meta.url === `file://${path.resolve(process.argv[1])}`;

if (isEntrypoint) {
  const gpuAdapter = createVideoProviderAdapter();
  const port = Number(process.env.PORT || 8080);
  const { handler } = createLufashBackendApp({ gpuAdapter });
  const server = http.createServer(handler);
  server.listen(port, () => {
    console.log(`LUFASH AI 1.0.0 Server listening on port ${port}`);
  });
}
