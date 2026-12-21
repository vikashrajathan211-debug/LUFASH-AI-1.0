import { getApiBaseUrl, getServerAccessKey } from "./guestStore";
import { LiveConnectivityState } from "../types/studio";

export interface HealthResponse {
  status: string;
  engine: string;
  serverStatus: string;
  timestamp: string;
  availableModelIds?: string[];
  guestModeEnabled?: boolean;
  emailOtpConfigured?: boolean;
  adminPinConfigured?: boolean;
  model?: {
    id?: string;
    displayName?: string;
    gpuConnected?: boolean;
  };
}

function buildUrl(path: string): string {
  const base = getApiBaseUrl();
  return `${base}${path}`;
}

function buildHeaders(authToken?: string): Record<string, string> {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  const serverKey = getServerAccessKey();
  const token = authToken || serverKey;
  if (token) headers.Authorization = `Bearer ${token}`;
  return headers;
}

async function parseErrorMessage(res: Response, fallback: string): Promise<string> {
  try {
    const data = await res.json();
    return data?.error?.message || data?.message || data?.error || fallback;
  } catch {
    return `${fallback} (HTTP ${res.status})`;
  }
}

export async function fetchConnectivityHealth(): Promise<LiveConnectivityState> {
  const deviceOnline = navigator.onLine;
  const base = getApiBaseUrl();
  if (!deviceOnline) {
    return {
      deviceOnline: false,
      backendConfigured: true,
      backendReachable: false,
      isServerOnline: false,
      serverStatusText: "SERVER OFFLINE",
      statusMessage: "No internet connection detected.",
      availableModelIds: [],
      guestModeEnabled: false,
      emailOtpConfigured: false,
      adminPinConfigured: false,
      lastCheckedAt: new Date().toISOString(),
    };
  }

  try {
    const controller = new AbortController();
    const timer = window.setTimeout(() => controller.abort(), 5000);
    const res = await fetch(buildUrl("/api/v1/health"), { signal: controller.signal });
    window.clearTimeout(timer);

    if (!res.ok) {
      return {
        deviceOnline: true,
        backendConfigured: true,
        backendReachable: false,
        isServerOnline: false,
        serverStatusText: "SERVER OFFLINE",
        statusMessage: `Backend responded with HTTP ${res.status}.`,
        availableModelIds: [],
        guestModeEnabled: false,
        emailOtpConfigured: false,
        adminPinConfigured: false,
        lastCheckedAt: new Date().toISOString(),
      };
    }

    const data = (await res.json()) as HealthResponse;
    const isOnline = data.serverStatus === "ONLINE" && Boolean(data.model?.gpuConnected);
    return {
      deviceOnline: true,
      backendConfigured: true,
      backendReachable: true,
      isServerOnline: isOnline,
      serverStatusText: isOnline ? "ONLINE" : "SERVER OFFLINE",
      statusMessage: isOnline
        ? "Connected to LUFASH 1.0.0 — SERVER."
        : base
        ? `Connected to ${base}, but no GPU inference server is linked (GPU_SERVER_URL unset).`
        : "Backend is running, but no self-hosted GPU inference server is linked (GPU_SERVER_URL unset).",
      availableModelIds: Array.isArray(data.availableModelIds) ? data.availableModelIds : [],
      guestModeEnabled: Boolean(data.guestModeEnabled),
      emailOtpConfigured: Boolean(data.emailOtpConfigured),
      adminPinConfigured: Boolean(data.adminPinConfigured),
      lastCheckedAt: data.timestamp || new Date().toISOString(),
    };
  } catch {
    return {
      deviceOnline: true,
      backendConfigured: true,
      backendReachable: false,
      isServerOnline: false,
      serverStatusText: "SERVER OFFLINE",
      statusMessage: base
        ? `Could not reach ${base}/api/v1/health.`
        : "Unable to reach the Lufash backend API.",
      availableModelIds: [],
      guestModeEnabled: false,
      emailOtpConfigured: false,
      adminPinConfigured: false,
      lastCheckedAt: new Date().toISOString(),
    };
  }
}

export async function createOrRefreshGuestSession(requestedGuestId: string): Promise<{
  guestId: string;
  token: string;
} | null> {
  try {
    const res = await fetch(buildUrl("/api/v1/auth/guest/session"), {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ guestId: requestedGuestId }),
    });
    if (!res.ok) return null;
    const data = await res.json();
    const token = data.guestSessionToken || data.token || "";
    const guestId = data.guestId || requestedGuestId;
    if (!token) return null;
    return { guestId, token };
  } catch {
    return null;
  }
}

export async function sendEmailOtp(email: string): Promise<{ ok: true; maskedEmail?: string } | { ok: false; message: string }> {
  try {
    const res = await fetch(buildUrl("/api/v1/auth/email/send-otp"), {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email }),
    });
    if (!res.ok) {
      return { ok: false, message: await parseErrorMessage(res, "Failed to send verification code.") };
    }
    const data = await res.json();
    return { ok: true, maskedEmail: data.maskedEmail || email };
  } catch {
    return { ok: false, message: "Network error while sending email verification code." };
  }
}

export async function verifyEmailOtp(
  email: string,
  code: string
): Promise<{ ok: true; uid: string; email: string; token?: string } | { ok: false; message: string }> {
  try {
    const res = await fetch(buildUrl("/api/v1/auth/email/verify-otp"), {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email, code }),
    });
    if (!res.ok) {
      return { ok: false, message: await parseErrorMessage(res, "Invalid verification code.") };
    }
    const data = await res.json();
    return {
      ok: true,
      uid: data.uid || `email_${email}`,
      email: data.email || email,
      token: data.customToken || data.token,
    };
  } catch {
    return { ok: false, message: "Network error while verifying code." };
  }
}

export async function adminLogin(params: {
  adminName: string;
  mobileNumber: string;
  adminCode: string;
}): Promise<
  | { ok: true; uid: string; adminName: string; mobileNumber: string; token?: string }
  | { ok: false; message: string }
> {
  try {
    const res = await fetch(buildUrl("/api/v1/auth/admin/login"), {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        adminName: params.adminName,
        mobileNumber: params.mobileNumber,
        pin: params.adminCode,
        code: params.adminCode,
      }),
    });
    if (!res.ok) {
      return { ok: false, message: await parseErrorMessage(res, "Admin login failed.") };
    }
    const data = await res.json();
    return {
      ok: true,
      uid: data.uid || "admin_session",
      adminName: data.adminName || params.adminName,
      mobileNumber: params.mobileNumber,
      token: data.customToken || data.token,
    };
  } catch {
    return { ok: false, message: "Unable to reach backend for Admin Login." };
  }
}

export async function adminLogout(token?: string): Promise<void> {
  try {
    await fetch(buildUrl("/api/v1/auth/admin/logout"), {
      method: "POST",
      headers: buildHeaders(token),
    });
  } catch {
    // best effort
  }
}

export async function uploadImageAsset(params: {
  category: string;
  mimeType: string;
  base64Data: string;
  originalName: string;
  authToken?: string;
}): Promise<{ ok: true; uploadId: string } | { ok: false; message: string }> {
  try {
    const res = await fetch(buildUrl("/api/v1/uploads"), {
      method: "POST",
      headers: buildHeaders(params.authToken),
      body: JSON.stringify({
        category: params.category,
        mimeType: params.mimeType,
        base64Data: params.base64Data,
        originalName: params.originalName,
      }),
    });
    if (!res.ok) {
      return { ok: false, message: await parseErrorMessage(res, "Image upload failed.") };
    }
    const data = await res.json();
    return { ok: true, uploadId: data.uploadId || data.id };
  } catch {
    return { ok: false, message: "Network error during image upload." };
  }
}

export async function submitVideoGeneration(
  payload: Record<string, unknown>,
  authToken?: string
): Promise<{ ok: true; job: Record<string, unknown> } | { ok: false; message: string; status: number }> {
  try {
    const res = await fetch(buildUrl("/api/v1/videos/generate"), {
      method: "POST",
      headers: buildHeaders(authToken),
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      return {
        ok: false,
        status: res.status,
        message: await parseErrorMessage(res, "Video generation request failed."),
      };
    }
    const job = await res.json();
    return { ok: true, job };
  } catch {
    return {
      ok: false,
      status: 0,
      message: "Could not reach the Lufash video generation server.",
    };
  }
}

export async function pollVideoJob(
  jobId: string,
  authToken?: string
): Promise<{ ok: true; job: Record<string, unknown> } | { ok: false; message: string }> {
  try {
    const res = await fetch(buildUrl(`/api/v1/videos/jobs/${encodeURIComponent(jobId)}`), {
      headers: buildHeaders(authToken),
    });
    if (!res.ok) {
      return { ok: false, message: await parseErrorMessage(res, "Unable to fetch job status.") };
    }
    const job = await res.json();
    return { ok: true, job };
  } catch {
    return { ok: false, message: "Connection interrupted while polling render status." };
  }
}

export async function cancelVideoJob(jobId: string, authToken?: string): Promise<boolean> {
  try {
    const res = await fetch(buildUrl(`/api/v1/videos/jobs/${encodeURIComponent(jobId)}/cancel`), {
      method: "POST",
      headers: buildHeaders(authToken),
    });
    return res.ok;
  } catch {
    return false;
  }
}

export function getVideoStreamUrl(jobId: string): string {
  return buildUrl(`/api/v1/videos/jobs/${encodeURIComponent(jobId)}/video`);
}
