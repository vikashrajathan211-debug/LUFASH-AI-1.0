import { ForbiddenError, NotFoundError, ValidationError, formatErrorResponse } from "../errors/ErrorHandlingSystem.mjs";
import { authenticateRequest, isOwnerUser } from "../middleware/authMiddleware.mjs";
import { sanitizeJobResponse } from "../managers/JobQueueManager.mjs";

export function createVideoGenerationHandler({
  verifyToken,
  rateLimiter,
  authRateLimiter,
  emailOtpManager,
  adminPinManager,
  guestSessionManager = null,
  guestRateLimiter = null,
  allowGuestGeneration = true,
  requestManager,
  fileUploadManager,
  jobQueueManager,
  videoOutputManager,
  modelAdapter,
  ownerPhone = "",
  ownerEmail = "",
}) {
  const hasOwnerConfig = Boolean(
    String(ownerPhone || "").trim() ||
    String(ownerEmail || "").trim() ||
    (adminPinManager && adminPinManager.hasPin())
  );
  const activePinVersion = adminPinManager && adminPinManager.isConfigured()
    ? adminPinManager.getPinClaimVersion()
    : "";

  const verifyAnyToken = async (token) => {
    if (guestSessionManager && guestSessionManager.isGuestToken(token)) {
      return guestSessionManager.verifyGuestToken(token);
    }
    return verifyToken(token);
  };

  return async function handleRequest(req, res) {
    try {
      const url = new URL(req.url || "/", "http://localhost");
      const pathname = url.pathname;
      const method = (req.method || "GET").toUpperCase();

      if (method === "GET" && pathname === "/api/v1/health") {
        const modelInfo = modelAdapter.modelInfo;
        const gpuConnected = Boolean(modelInfo?.gpuConnected);
        const models = typeof modelAdapter.listVerifiedModels === "function"
          ? modelAdapter.listVerifiedModels()
          : [];
        const availableModelIds = gpuConnected ? models.map((m) => m.id) : [];
        return sendJson(res, 200, {
          status: "ok",
          engine: "lufash_server",
          serverStatus: gpuConnected ? "ONLINE" : "SERVER OFFLINE",
          timestamp: new Date().toISOString(),
          model: modelInfo,
          availableModelIds,
          guestModeEnabled: Boolean(guestSessionManager && allowGuestGeneration),
          emailOtpConfigured: emailOtpManager ? emailOtpManager.isConfigured() : false,
          adminPinConfigured: adminPinManager ? adminPinManager.isConfigured() : false,
        });
      }

      if (method === "GET" && pathname === "/api/v1/models") {
        const models = typeof modelAdapter.listVerifiedModels === "function"
          ? modelAdapter.listVerifiedModels()
          : [];
        const gpuConnected = Boolean(modelAdapter.modelInfo?.gpuConnected);
        return sendJson(res, 200, {
          engine: "lufash_server",
          serverStatus: gpuConnected ? "ONLINE" : "SERVER OFFLINE",
          timestamp: new Date().toISOString(),
          models,
        });
      }

      if (method === "POST" && pathname === "/api/v1/auth/guest/session" && guestSessionManager) {
        const clientKey = extractClientKey(req);
        if (authRateLimiter) authRateLimiter.check(`guest_session:${clientKey}`);
        const body = await readJsonBody(req, 16 * 1024);
        const session = guestSessionManager.createOrRefreshSession({
          requestedGuestId: body.guestId || "",
        });
        return sendJson(res, 200, session);
      }

      if (method === "POST" && pathname === "/api/v1/auth/email/send-otp" && emailOtpManager) {
        const clientKey = extractClientKey(req);
        if (authRateLimiter) authRateLimiter.check(`email_send:${clientKey}`);
        const body = await readJsonBody(req, 32 * 1024);
        const result = await emailOtpManager.sendOtp({ rawEmail: body.email });
        return sendJson(res, 200, result);
      }

      if (method === "POST" && pathname === "/api/v1/auth/email/verify-otp" && emailOtpManager) {
        const clientKey = extractClientKey(req);
        if (authRateLimiter) authRateLimiter.check(`email_verify:${clientKey}`);
        const body = await readJsonBody(req, 32 * 1024);
        const result = await emailOtpManager.verifyOtp({
          rawEmail: body.email,
          rawCode: body.code,
        });
        return sendJson(res, 200, result);
      }

      if (method === "POST" && pathname === "/api/v1/auth/admin/login" && adminPinManager) {
        const clientKey = extractClientKey(req);
        const body = await readJsonBody(req, 16 * 1024);
        const result = await adminPinManager.verifyPin({
          rawPin: body.pin ?? body.code,
          rawAdminName: body.adminName,
          rawMobileNumber: body.mobileNumber,
          clientKey,
          requireDetailsIfConfigured: true,
        });
        return sendJson(res, 200, result);
      }

      if (method === "POST" && pathname === "/api/v1/auth/pin/verify" && adminPinManager) {
        const clientKey = extractClientKey(req);
        const body = await readJsonBody(req, 16 * 1024);
        const result = await adminPinManager.verifyPin({
          rawPin: body.pin ?? body.code,
          rawAdminName: body.adminName,
          rawMobileNumber: body.mobileNumber,
          clientKey,
          requireDetailsIfConfigured: Boolean(body.adminName || body.mobileNumber),
        });
        return sendJson(res, 200, result);
      }

      const isSessionRevoked = adminPinManager
        ? (sid) => adminPinManager.isSessionRevoked(sid)
        : null;

      const authUser = await authenticateRequest(req, {
        verifyToken: verifyAnyToken,
        rateLimiter,
        isSessionRevoked,
      });

      if (authUser.isGuest && guestRateLimiter) {
        const clientKey = extractClientKey(req);
        guestRateLimiter.check(`guest:${authUser.uid}:${clientKey}`);
      }

      if (method === "POST" && pathname === "/api/v1/auth/guest/link" && guestSessionManager) {
        if (authUser.isGuest) {
          throw new ForbiddenError("Sign in with Google before linking a guest session.");
        }
        const body = await readJsonBody(req, 16 * 1024);
        const rawGuestToken = String(
          body.guestSessionToken || req.headers?.["x-guest-token"] || ""
        ).trim();
        const guestClaims = guestSessionManager.verifyGuestToken(rawGuestToken);
        const movedUploads = await fileUploadManager.transferUploadsToUser({
          fromUserId: guestClaims.uid,
          toUserId: authUser.uid,
        });
        const movedJobs = await jobQueueManager.transferJobsToUser({
          fromUserId: guestClaims.uid,
          toUserId: authUser.uid,
        });
        guestSessionManager.markGuestLinked(guestClaims.uid, authUser.uid);
        return sendJson(res, 200, {
          ok: true,
          guestId: guestClaims.uid,
          userId: authUser.uid,
          transferredJobs: movedJobs,
          transferredUploads: movedUploads,
        });
      }

      if (method === "POST" && pathname === "/api/v1/auth/admin/logout") {
        if (adminPinManager && authUser.sessionId) {
          adminPinManager.revokeSession(authUser.sessionId);
        }
        return sendJson(res, 200, { ok: true, revoked: Boolean(authUser.sessionId) });
      }

      if (method === "GET" && pathname === "/api/v1/me") {
        const owner = !authUser.isGuest && isOwnerUser(authUser, { ownerPhone, ownerEmail, activePinVersion, isSessionRevoked });
        return sendJson(res, 200, {
          uid: authUser.uid,
          role: authUser.isGuest ? "guest" : owner ? "owner" : "user",
          isGuest: Boolean(authUser.isGuest),
          isAdmin: owner,
          adminName: owner && authUser.adminName ? authUser.adminName : "",
          authMethod: authUser.ownerAuth || (Array.isArray(authUser.signInProviders) ? authUser.signInProviders[0] || "" : ""),
          canGenerate: authUser.isGuest ? Boolean(allowGuestGeneration) : hasOwnerConfig ? owner : true,
        });
      }

      if (method === "POST" && pathname === "/api/v1/uploads") {
        const body = await readJsonBody(req);
        const saved = await fileUploadManager.saveImageUpload({
          userId: authUser.uid,
          category: body.category,
          mimeType: body.mimeType,
          base64Data: body.base64Data,
          originalName: body.originalName,
        });
        return sendJson(res, 201, saved);
      }

      if (method === "POST" && pathname === "/api/v1/videos/generate") {
        if (authUser.isGuest) {
          if (!allowGuestGeneration) {
            throw new ForbiddenError("Guest video generation is currently disabled.");
          }
        } else if (
          hasOwnerConfig &&
          !isOwnerUser(authUser, { ownerPhone, ownerEmail, activePinVersion, isSessionRevoked })
        ) {
          throw new ForbiddenError("Not authorised to generate videos.");
        }
        const body = await readJsonBody(req);
        const normalized = requestManager.validateAndNormalize(body, { userId: authUser.uid });
        const job = await jobQueueManager.enqueueAndDispatch(normalized);
        return sendJson(res, 202, sanitizeJobResponse(job));
      }

      if (method === "GET" && pathname === "/api/v1/videos/history") {
        const history = await jobQueueManager.listHistoryForUser({ userId: authUser.uid });
        return sendJson(res, 200, { items: history });
      }

      const jobRetryMatch = pathname.match(/^\/api\/v1\/videos\/jobs\/([a-zA-Z0-9_-]+)\/retry$/);
      if (method === "POST" && jobRetryMatch) {
        if (authUser.isGuest) {
          if (!allowGuestGeneration) {
            throw new ForbiddenError("Guest video generation is currently disabled.");
          }
        } else if (
          hasOwnerConfig &&
          !isOwnerUser(authUser, { ownerPhone, ownerEmail, activePinVersion, isSessionRevoked })
        ) {
          throw new ForbiddenError("Not authorised to generate videos.");
        }
        const jobId = jobRetryMatch[1];
        const retried = await jobQueueManager.retryJobForUser({ userId: authUser.uid, jobId });
        return sendJson(res, 202, sanitizeJobResponse(retried));
      }

      const jobCancelMatch = pathname.match(/^\/api\/v1\/videos\/jobs\/([a-zA-Z0-9_-]+)\/cancel$/);
      if (method === "POST" && jobCancelMatch) {
        const jobId = jobCancelMatch[1];
        const cancelled = await jobQueueManager.cancelJobForUser({ userId: authUser.uid, jobId });
        return sendJson(res, 200, sanitizeJobResponse(cancelled));
      }

      const jobVideoMatch = pathname.match(/^\/api\/v1\/videos\/jobs\/([a-zA-Z0-9_-]+)\/video$/);
      if (method === "GET" && jobVideoMatch) {
        const jobId = jobVideoMatch[1];
        const job = await jobQueueManager.getJobForUser({ userId: authUser.uid, jobId });
        const file = await videoOutputManager.readOwnedVideoOutput({ userId: authUser.uid, job });
        res.writeHead(200, {
          "Content-Type": file.mimeType,
          "Content-Length": String(file.bytes.byteLength),
          "Content-Disposition": `inline; filename="${file.filename}"`,
          "Cache-Control": "private, no-store",
        });
        res.end(file.bytes);
        return;
      }

      const jobStatusMatch = pathname.match(/^\/api\/v1\/videos\/jobs\/([a-zA-Z0-9_-]+)$/);
      if (method === "GET" && jobStatusMatch) {
        const jobId = jobStatusMatch[1];
        const job = await jobQueueManager.getJobForUser({ userId: authUser.uid, jobId });
        return sendJson(res, 200, sanitizeJobResponse(job));
      }

      throw new NotFoundError(`Endpoint ${method} ${pathname} not found.`);
    } catch (err) {
      const formatted = formatErrorResponse(err);
      return sendJson(res, formatted.statusCode, formatted.body);
    }
  };
}

async function readJsonBody(req, maxBytes = 25 * 1024 * 1024) {
  if (req.body && typeof req.body === "object") {
    return req.body;
  }
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > maxBytes) {
      throw new ValidationError("Request body exceeds maximum allowed size.");
    }
    chunks.push(chunk);
  }
  const raw = Buffer.concat(chunks).toString("utf8").trim();
  if (!raw) return {};
  try {
    return JSON.parse(raw);
  } catch {
    throw new ValidationError("Invalid JSON request body.");
  }
}

function sendJson(res, statusCode, payload) {
  const json = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  });
  res.end(json);
}

function extractClientKey(req) {
  const forwarded = req.headers?.["x-forwarded-for"];
  if (typeof forwarded === "string" && forwarded.trim()) {
    return forwarded.split(",")[0].trim();
  }
  return req.socket?.remoteAddress || "local-client";
}

