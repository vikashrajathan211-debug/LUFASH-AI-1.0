import {
  GenerationCheckpoint,
  InstalledLocalModelRecord,
  PerformanceProfileId,
  VideoCreation,
  VideoGenerationJob,
} from "../types/studio";

const GUEST_ID_KEY = "lufash_guest_id";
const GUEST_TOKEN_KEY = "lufash_guest_token";
const GUEST_CREATIONS_KEY = "lufash_guest_creations";
const GUEST_JOBS_KEY = "lufash_guest_jobs";
const SERVER_URL_KEY = "lufash_custom_server_url";
const SERVER_ACCESS_KEY = "lufash_server_access_key";
const LOCAL_MODELS_KEY = "lufash_installed_local_models";
const ACTIVE_LOCAL_MODEL_KEY = "lufash_active_local_model_id";
const PERF_PROFILE_KEY = "lufash_perf_profile";
const LONG_GEN_KEY = "lufash_long_gen_mode";
const CHECKPOINT_KEY = "lufash_last_checkpoint";

function generateId(prefix: string): string {
  const random =
    typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
      ? crypto.randomUUID().replace(/-/g, "").slice(0, 16)
      : Math.random().toString(36).slice(2, 14);
  return `${prefix}_${random}`;
}

export function getOrCreateGuestId(): string {
  try {
    const existing = localStorage.getItem(GUEST_ID_KEY);
    if (existing && existing.length >= 6) return existing;
    const created = generateId("guest");
    localStorage.setItem(GUEST_ID_KEY, created);
    return created;
  } catch {
    return generateId("guest");
  }
}

export function resetGuestId(): string {
  const created = generateId("guest");
  try {
    localStorage.setItem(GUEST_ID_KEY, created);
    localStorage.removeItem(GUEST_TOKEN_KEY);
  } catch {
    // ignore
  }
  return created;
}

export function formatShortGuestId(guestId: string): string {
  if (!guestId) return "Local Device";
  return guestId.length > 14 ? `${guestId.slice(0, 12)}…` : guestId;
}

export function getCachedGuestToken(): string {
  try {
    return localStorage.getItem(GUEST_TOKEN_KEY) || "";
  } catch {
    return "";
  }
}

export function setCachedGuestToken(token: string): void {
  try {
    if (token) localStorage.setItem(GUEST_TOKEN_KEY, token);
    else localStorage.removeItem(GUEST_TOKEN_KEY);
  } catch {
    // ignore
  }
}

export function loadGuestCreations(): VideoCreation[] {
  try {
    const raw = localStorage.getItem(GUEST_CREATIONS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveGuestCreations(items: VideoCreation[]): void {
  try {
    localStorage.setItem(GUEST_CREATIONS_KEY, JSON.stringify(items.slice(0, 50)));
  } catch {
    // ignore
  }
}

export function loadGuestJobs(): VideoGenerationJob[] {
  try {
    const raw = localStorage.getItem(GUEST_JOBS_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveGuestJobs(items: VideoGenerationJob[]): void {
  try {
    localStorage.setItem(GUEST_JOBS_KEY, JSON.stringify(items.slice(0, 30)));
  } catch {
    // ignore
  }
}

export function getCustomServerUrl(): string {
  try {
    return localStorage.getItem(SERVER_URL_KEY) || "";
  } catch {
    return "";
  }
}

export function saveCustomServerUrl(raw: string): { ok: true; value: string } | { ok: false; error: string } {
  const trimmed = raw.trim().replace(/\/+$/, "");
  if (!trimmed) {
    try {
      localStorage.removeItem(SERVER_URL_KEY);
    } catch {
      // ignore
    }
    return { ok: true, value: "" };
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
      return { ok: false, error: "Server URL must begin with https:// or http://." };
    }
    localStorage.setItem(SERVER_URL_KEY, trimmed);
    return { ok: true, value: trimmed };
  } catch {
    return { ok: false, error: "Enter a valid URL (for example https://your-lufash-server.com)." };
  }
}

export function getServerAccessKey(): string {
  try {
    return localStorage.getItem(SERVER_ACCESS_KEY) || "";
  } catch {
    return "";
  }
}

export function saveServerAccessKey(key: string): void {
  try {
    if (key.trim()) localStorage.setItem(SERVER_ACCESS_KEY, key.trim());
    else localStorage.removeItem(SERVER_ACCESS_KEY);
  } catch {
    // ignore
  }
}

export function getApiBaseUrl(): string {
  return getCustomServerUrl();
}

export function loadInstalledLocalModels(): Record<string, InstalledLocalModelRecord> {
  try {
    const raw = localStorage.getItem(LOCAL_MODELS_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" ? parsed : {};
  } catch {
    return {};
  }
}

export function saveInstalledLocalModels(records: Record<string, InstalledLocalModelRecord>): void {
  try {
    localStorage.setItem(LOCAL_MODELS_KEY, JSON.stringify(records));
  } catch {
    // ignore
  }
}

export function getActiveLocalModelId(): string {
  try {
    return localStorage.getItem(ACTIVE_LOCAL_MODEL_KEY) || "sd15_animatediff_q4_vulkan";
  } catch {
    return "sd15_animatediff_q4_vulkan";
  }
}

export function setActiveLocalModelId(id: string): void {
  try {
    localStorage.setItem(ACTIVE_LOCAL_MODEL_KEY, id);
  } catch {
    // ignore
  }
}

export function getSavedPerformanceProfile(): PerformanceProfileId {
  try {
    const val = localStorage.getItem(PERF_PROFILE_KEY);
    if (val === "LOW" || val === "BALANCED" || val === "ENHANCED") return val;
    return "BALANCED";
  } catch {
    return "BALANCED";
  }
}

export function savePerformanceProfile(profile: PerformanceProfileId): void {
  try {
    localStorage.setItem(PERF_PROFILE_KEY, profile);
  } catch {
    // ignore
  }
}

export function getLongGenerationMode(): boolean {
  try {
    return localStorage.getItem(LONG_GEN_KEY) === "true";
  } catch {
    return false;
  }
}

export function saveLongGenerationMode(enabled: boolean): void {
  try {
    localStorage.setItem(LONG_GEN_KEY, String(enabled));
  } catch {
    // ignore
  }
}

export function loadLastCheckpoint(): GenerationCheckpoint | null {
  try {
    const raw = localStorage.getItem(CHECKPOINT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as GenerationCheckpoint;
    return parsed && typeof parsed === "object" && parsed.id ? parsed : null;
  } catch {
    return null;
  }
}

export function saveLastCheckpoint(cp: GenerationCheckpoint | null): void {
  try {
    if (cp) localStorage.setItem(CHECKPOINT_KEY, JSON.stringify(cp));
    else localStorage.removeItem(CHECKPOINT_KEY);
  } catch {
    // ignore
  }
}
