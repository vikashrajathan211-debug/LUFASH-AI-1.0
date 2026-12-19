import { BackendError, RateLimitError, UnauthorizedError } from "../errors/ErrorHandlingSystem.mjs";

export class SlidingWindowRateLimiter {
  constructor({ maxRequests = 20, windowMs = 60_000 } = {}) {
    this.maxRequests = maxRequests;
    this.windowMs = windowMs;
    this.buckets = new Map();
  }

  check(key) {
    const now = Date.now();
    const cutoff = now - this.windowMs;
    const timestamps = (this.buckets.get(key) || []).filter((ts) => ts > cutoff);
    if (timestamps.length >= this.maxRequests) {
      throw new RateLimitError("Request limit exceeded. Please try again in a minute.");
    }
    timestamps.push(now);
    this.buckets.set(key, timestamps);
  }
}

export function createFirebaseTokenVerifier({
  firebaseWebApiKey = process.env.FIREBASE_WEB_API_KEY || "",
  fetchImpl = globalThis.fetch,
} = {}) {
  return async function verifyBearerToken(idToken) {
    if (!idToken || typeof idToken !== "string") {
      throw new UnauthorizedError("Missing Firebase authentication token.");
    }
    if (!firebaseWebApiKey) {
      throw new UnauthorizedError(
        "Server token verification is not configured. Set FIREBASE_WEB_API_KEY in backend/.env."
      );
    }

    const endpoint = `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(
      firebaseWebApiKey
    )}`;
    const response = await fetchImpl(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ idToken }),
      signal: AbortSignal.timeout(10_000),
    });

    if (!response.ok) {
      throw new UnauthorizedError("Invalid or expired Firebase ID token.");
    }

    const data = await response.json();
    const user = Array.isArray(data?.users) ? data.users[0] : null;
    if (!user?.localId) {
      throw new UnauthorizedError("Unable to resolve authenticated Firebase user.");
    }

    let customClaims = {};
    if (typeof user.customAttributes === "string" && user.customAttributes.trim()) {
      try {
        const parsed = JSON.parse(user.customAttributes);
        if (parsed && typeof parsed === "object") customClaims = parsed;
      } catch {
        customClaims = {};
      }
    }

    return {
      uid: user.localId,
      email: user.email || "",
      emailVerified: Boolean(user.emailVerified),
      phoneNumber: user.phoneNumber || "",
      role: typeof customClaims.role === "string" ? customClaims.role : "",
      ownerAuth: typeof customClaims.owner_auth === "string" ? customClaims.owner_auth : "",
      pinVer: typeof customClaims.pin_ver === "string" ? customClaims.pin_ver : "",
      sessionId: typeof customClaims.sid === "string" ? customClaims.sid : "",
      adminName: typeof customClaims.admin_name === "string" ? customClaims.admin_name : "",
      signInProviders: Array.isArray(user.providerUserInfo)
        ? user.providerUserInfo.map((p) => p?.providerId).filter(Boolean)
        : [],
    };
  };
}

const E164_REGEX = /^\+[1-9]\d{6,14}$/;

export function isOwnerUser(user, { ownerPhone = "", ownerEmail = "", activePinVersion = "", isSessionRevoked = null } = {}) {
  if (!user) return false;
  if (user.sessionId && typeof isSessionRevoked === "function" && isSessionRevoked(user.sessionId)) {
    return false;
  }
  const cleanPhone = String(ownerPhone || "").trim();
  if (cleanPhone && E164_REGEX.test(cleanPhone) && user.phoneNumber === cleanPhone) {
    return true;
  }
  if (
    activePinVersion &&
    user.role === "owner" &&
    user.ownerAuth === "pin" &&
    user.pinVer === activePinVersion
  ) {
    return true;
  }
  const cleanEmail = String(ownerEmail || "").trim().toLowerCase();
  if (
    cleanEmail &&
    typeof user.email === "string" &&
    user.email.toLowerCase() === cleanEmail &&
    user.emailVerified === true
  ) {
    const providers = Array.isArray(user.signInProviders) ? user.signInProviders : [];
    if (providers.includes("google.com")) {
      return true;
    }
  }
  return false;
}

export async function authenticateRequest(req, { verifyToken, rateLimiter, isSessionRevoked = null } = {}) {
  const authHeader = req.headers?.authorization || req.headers?.Authorization || "";
  if (typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
    throw new UnauthorizedError("Authorization Bearer token is required.");
  }

  const token = authHeader.slice("Bearer ".length).trim();
  const user = await verifyToken(token);
  if (!user?.uid) {
    throw new UnauthorizedError("Authenticated user ID missing.");
  }
  if (user.sessionId && typeof isSessionRevoked === "function" && isSessionRevoked(user.sessionId)) {
    throw new BackendError("Administrator session has been revoked. Please sign in again.", {
      statusCode: 401,
      code: "SESSION_REVOKED",
    });
  }

  if (rateLimiter) {
    rateLimiter.check(user.uid);
  }
  return user;
}
