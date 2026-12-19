/*
 LUFASH AI backend (Node 18+).  Run:  npm install && npm start

 Environment variables (never put these in the frontend or GitHub):
   FIREBASE_SERVICE_ACCOUNT  full service-account JSON as one line (Firebase Console > Project settings > Service accounts)
   OWNER_PHONE               owner number in E.164 form, e.g. +918000951663 (optional if OWNER_EMAIL is set)
   OWNER_EMAIL               your own Google account email, e.g. you@gmail.com (no phone billing needed)
   ADMIN_PIN                 optional owner quick-login code (use a strong secret, server env ONLY; never in frontend or Git)
   ALLOWED_ORIGINS           comma-separated frontend origins, e.g. https://your-app.example
   GEMINI_API_KEY            optional, used only for prompt improvement
   GEMINI_MODEL              optional, default gemini-2.5-flash
   SMTP_HOST SMTP_PORT SMTP_USER SMTP_PASS SMTP_FROM   real email service, needed for email codes
   LUFASH_PROVIDER           which real engine renders video behind the "Lufash 1.0" brand:
                             "higgsfield" | "wan" | "custom"
   -- if higgsfield --
   HF_API_KEY_ID             from console.higgsfield.ai (Key ID)
   HF_API_KEY_SECRET         from console.higgsfield.ai (Key Secret)
   -- if wan --
   DASHSCOPE_API_KEY         Alibaba Cloud Model Studio (DashScope) API key
   WAN_WORKSPACE_ID          your DashScope workspace id
   WAN_REGION                "cn-beijing" (default) or "ap-southeast-1"
   -- if custom --
   LUFASH_ENDPOINT           base URL of your own privately hosted inference server
   LUFASH_API_KEY            key for that server
   PORT                      default 8080
*/
'use strict';

const express = require('express');
const cors = require('cors');
const multer = require('multer');
const crypto = require('crypto');
const net = require('net');
const admin = require('firebase-admin');
const nodemailer = require('nodemailer');

const E = process.env;
const OWNER_PHONE = (E.OWNER_PHONE || '').trim();
const OWNER_EMAIL = (E.OWNER_EMAIL !== undefined ? E.OWNER_EMAIL : 'vikashrajathan211@gmail.com').trim().toLowerCase();
const ADMIN_PIN_RAW = typeof E.ADMIN_PIN === 'string' ? E.ADMIN_PIN.trim() : '';
const PIN_HMAC_KEY = crypto.randomBytes(32);
const ADMIN_PIN_DIGEST = ADMIN_PIN_RAW
  ? crypto.createHmac('sha256', PIN_HMAC_KEY).update(ADMIN_PIN_RAW, 'utf8').digest()
  : null;
let PIN_CLAIM_VERSION = '';

const E164_REGEX = /^\+[1-9]\d{6,14}$/;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MODEL_NAME_REGEX = /^[a-zA-Z0-9._-]+$/;
const SAFE_WORKSPACE_ID_REGEX = /^[a-zA-Z0-9-]+$/;
const ALLOWED_WAN_REGIONS = new Set(['cn-beijing', 'ap-southeast-1']);
const ALLOWED_IMAGE_MIMES = new Set(['image/jpeg', 'image/png', 'image/webp', 'image/gif']);
const MODES = new Set(['text', 'image', 'omni', 'frames', 'char']);
const DURATIONS = new Set([5, 6, 8, 10]);
const ASPECT_RATIOS = new Set(['16:9', '9:16', '1:1']);
const QUALITIES = new Set(['720p', '1080p']);
const LENSES = new Set(['14', '24', '35', '50', '85', '135']);
const OTP_TTL_MS = 10 * 60e3;
const OTP_RESEND_COOLDOWN_MS = 60e3;
const MAX_OTP_ATTEMPTS = 5;
const PIN_MAX_PER_IP_HOUR = 5;
const PIN_MAX_GLOBAL_HOUR = 15;

function parsePositiveInt(value, fallback) {
  const n = Number.parseInt(String(value || ''), 10);
  return Number.isFinite(n) && n > 0 && n <= 65535 ? n : fallback;
}

function isDisallowedHost(hostname) {
  const lower = String(hostname || '').toLowerCase();
  if (!lower || lower === 'localhost' || lower.endsWith('.local')) return true;
  if (net.isIP(lower)) {
    if (lower === '127.0.0.1' || lower === '::1' || lower.startsWith('169.254.')) return true;
    if (lower.startsWith('10.') || lower.startsWith('192.168.')) return true;
    if (/^172\.(1[6-9]|2\d|3[0-1])\./.test(lower)) return true;
  }
  return false;
}

function normalizeEndpoint(raw) {
  const trimmed = String(raw || '').trim().replace(/\/+$/, '');
  if (!trimmed) return '';
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
      throw new Error('LUFASH_ENDPOINT must use http:// or https://');
    }
    return trimmed;
  } catch (err) {
    console.error('Invalid LUFASH_ENDPOINT:', err.message);
    return '';
  }
}

function safeVideoUrl(raw) {
  if (!raw || typeof raw !== 'string') return undefined;
  try {
    const parsed = new URL(raw.trim());
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return undefined;
    if (isDisallowedHost(parsed.hostname)) return undefined;
    return parsed.toString();
  } catch (_err) {
    return undefined;
  }
}

const SAFE_PORT = parsePositiveInt(E.PORT, 8080);

if (!E.FIREBASE_SERVICE_ACCOUNT || !E.FIREBASE_SERVICE_ACCOUNT.trim()) {
  console.error('FIREBASE_SERVICE_ACCOUNT is missing. Set it before starting.');
  process.exit(1);
}
const parsedSa = (() => {
  try {
    const p = JSON.parse(E.FIREBASE_SERVICE_ACCOUNT);
    if (typeof p.private_key === 'string') p.private_key = p.private_key.replace(/\\n/g, '\n');
    if (!p.project_id || !p.client_email || !p.private_key) {
      throw new Error('Service account JSON must include project_id, client_email, and private_key.');
    }
    return p;
  } catch (err) {
    console.error('Invalid FIREBASE_SERVICE_ACCOUNT JSON:', err.message);
    process.exit(1);
  }
})();
if (admin.apps.length === 0) {
  admin.initializeApp({ credential: admin.credential.cert(parsedSa) });
}
if (ADMIN_PIN_RAW) {
  PIN_CLAIM_VERSION = crypto.createHmac('sha256', parsedSa.private_key)
    .update('pin-ver:' + ADMIN_PIN_RAW, 'utf8')
    .digest('hex')
    .slice(0, 16);
}

if (OWNER_PHONE && !E164_REGEX.test(OWNER_PHONE)) {
  console.warn('OWNER_PHONE is not valid E.164 format (e.g. +918000951663). Phone owner check disabled.');
}
if (!OWNER_PHONE && !OWNER_EMAIL) {
  console.warn('Neither OWNER_PHONE nor OWNER_EMAIL is set. Owner generation stays disabled.');
}
if (ADMIN_PIN_RAW && (ADMIN_PIN_RAW.length < 8 || /^\d+$/.test(ADMIN_PIN_RAW))) {
  console.warn('ADMIN_PIN is configured with a short or numeric-only code. Use a longer mixed secret for stronger protection.');
}

const app = express();
app.disable('x-powered-by');
app.set('trust proxy', 1);
app.use((_req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Cache-Control', 'no-store');
  next();
});
const origins = (E.ALLOWED_ORIGINS || '').split(',').map((s) => s.trim()).filter(Boolean);
app.use(cors({
  origin: origins.length ? origins : false,
  methods: ['GET', 'POST', 'OPTIONS'],
  allowedHeaders: ['Content-Type', 'Authorization'],
}));
app.use(express.json({ limit: '1mb' }));
const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 12 * 1024 * 1024, files: 12, fieldSize: 64 * 1024 },
  fileFilter: (_req, file, cb) => {
    if (ALLOWED_IMAGE_MIMES.has(file.mimetype)) {
      cb(null, true);
    } else {
      const err = new Error('Only JPEG, PNG, WebP, or GIF image files are allowed.');
      err.status = 400;
      cb(err, false);
    }
  },
});

/* ---------- rate limiter with automatic pruning ---------- */
const hits = new Map();
function limit(key, max, windowMs) {
  const now = Date.now();
  const entry = hits.get(key);
  const timestamps = entry ? entry.timestamps.filter((t) => now - t < windowMs) : [];
  if (timestamps.length >= max) {
    hits.set(key, { timestamps, expiresAt: now + windowMs });
    return false;
  }
  timestamps.push(now);
  hits.set(key, { timestamps, expiresAt: now + windowMs });
  return true;
}

/* ---------- auth ---------- */
async function requireAuth(req, res, next) {
  const m = /^Bearer (.+)$/.exec(req.headers.authorization || '');
  if (!m || !m[1].trim()) return res.status(401).json({ error: 'Missing token' });
  try {
    req.user = await admin.auth().verifyIdToken(m[1].trim(), true);
    return next();
  } catch (_e) {
    return res.status(401).json({ error: 'Invalid or expired token' });
  }
}

// Owner = a Firebase-verified identity matching OWNER_PHONE (real OTP),
// OWNER_EMAIL (verified email signed in through Google), or a server-minted
// ADMIN_PIN custom token claim (which automatically invalidates when ADMIN_PIN rotates).
const isOwner = (u) => {
  if (!u) return false;
  if (OWNER_PHONE && E164_REGEX.test(OWNER_PHONE) && u.phone_number === OWNER_PHONE) return true;
  if (
    ADMIN_PIN_DIGEST &&
    u.firebase?.sign_in_provider === 'custom' &&
    u.role === 'owner' &&
    u.owner_auth === 'pin' &&
    u.pin_ver === PIN_CLAIM_VERSION
  ) {
    return true;
  }
  if (OWNER_EMAIL && typeof u.email === 'string' && u.email.toLowerCase() === OWNER_EMAIL && u.email_verified === true) {
    const viaGoogle =
      u.firebase?.sign_in_provider === 'google.com' ||
      (Array.isArray(u.firebase?.identities?.['google.com']) && u.firebase.identities['google.com'].length > 0);
    if (viaGoogle) return true;
  }
  return false;
};

/* ---------- Admin quick-login code (server env ADMIN_PIN ONLY) ---------- */
const validEmail = (e) => typeof e === 'string' && e.length <= 254 && !/[\r\n\0]/.test(e) && EMAIL_REGEX.test(e);

app.post('/v1/auth/pin/verify', async (req, res) => {
  if (!ADMIN_PIN_DIGEST) return res.status(503).json({ error: 'Admin code is not configured (ADMIN_PIN).' });
  if (!validEmail(OWNER_EMAIL)) return res.status(503).json({ error: 'OWNER_EMAIL must be configured for admin code sign-in.' });
  const ipKey = 'pin:' + (req.ip || 'unknown');
  if (!limit(ipKey, PIN_MAX_PER_IP_HOUR, 60 * 60e3) || !limit('pin:global', PIN_MAX_GLOBAL_HOUR, 60 * 60e3)) {
    return res.status(429).json({ error: 'Too many attempts. Try again in an hour.' });
  }
  const rawPin = req.body && typeof req.body.pin === 'string' ? req.body.pin.trim() : '';
  if (!rawPin || rawPin.length > 64) return res.status(400).json({ error: 'Wrong code' });
  const candidate = crypto.createHmac('sha256', PIN_HMAC_KEY).update(rawPin, 'utf8').digest();
  if (candidate.length !== ADMIN_PIN_DIGEST.length || !crypto.timingSafeEqual(candidate, ADMIN_PIN_DIGEST)) {
    return res.status(400).json({ error: 'Wrong code' });
  }
  try {
    let u;
    try { u = await admin.auth().getUserByEmail(OWNER_EMAIL); }
    catch (lookupErr) {
      if (lookupErr && lookupErr.code === 'auth/user-not-found') {
        u = await admin.auth().createUser({ email: OWNER_EMAIL, emailVerified: true });
      } else {
        throw lookupErr;
      }
    }
    const customToken = await admin.auth().createCustomToken(u.uid, {
      role: 'owner',
      owner_auth: 'pin',
      pin_ver: PIN_CLAIM_VERSION,
    });
    return res.json({ customToken });
  } catch (e) {
    console.error('pin verify auth error:', e.message);
    return res.status(500).json({ error: 'Sign-in failed' });
  }
});

app.get('/v1/me', requireAuth, (req, res) => {
  const owner = isOwner(req.user);
  res.json({ role: owner ? 'owner' : 'user', canGenerate: owner });
});

/* ---------- email code login (needs a real SMTP service) ---------- */
const smtpHost = (E.SMTP_HOST || '').trim();
const smtpUser = (E.SMTP_USER || '').trim();
const smtpPass = E.SMTP_PASS || '';
const smtpPort = parsePositiveInt(E.SMTP_PORT, 587);
const smtpSecure = typeof E.SMTP_SECURE === 'string' && E.SMTP_SECURE.trim() !== ''
  ? E.SMTP_SECURE.trim().toLowerCase() === 'true'
  : smtpPort === 465;
const mailer = (smtpHost && smtpUser && smtpPass)
  ? nodemailer.createTransport({
      host: smtpHost,
      port: smtpPort,
      secure: smtpSecure,
      auth: { user: smtpUser, pass: smtpPass },
      connectionTimeout: 15_000,
      greetingTimeout: 15_000,
      socketTimeout: 20_000,
    })
  : null;
const codes = new Map();
const hashOtp = (code, saltHex) => crypto.scryptSync(code, saltHex, 32);

app.post('/v1/auth/email/start', async (req, res) => {
  const rawEmail = req.body && typeof req.body.email === 'string' ? req.body.email : '';
  const email = rawEmail.trim().toLowerCase();
  if (!validEmail(email)) return res.status(400).json({ error: 'Invalid email' });
  if (!mailer) return res.status(503).json({ error: 'Email service is not configured (SMTP_HOST, SMTP_USER, SMTP_PASS).' });
  const now = Date.now();
  const existing = codes.get(email);
  if (existing && now < existing.cooldownUntil) {
    const retryAfterSeconds = Math.max(1, Math.ceil((existing.cooldownUntil - now) / 1000));
    return res.status(429).json({ error: `Please wait ${retryAfterSeconds}s before requesting another code.`, retryAfterSeconds });
  }
  if (!limit('es:' + email, 3, 10 * 60e3) || !limit('esip:' + (req.ip || 'unknown'), 10, 10 * 60e3)) {
    return res.status(429).json({ error: 'Too many requests' });
  }
  const code = String(crypto.randomInt(0, 1_000_000)).padStart(6, '0');
  const salt = crypto.randomBytes(16).toString('hex');
  const hash = hashOtp(code, salt);
  try {
    await mailer.sendMail({
      from: (E.SMTP_FROM || smtpUser).trim(),
      to: email,
      subject: 'Your LUFASH AI verification code',
      text: `Your code is ${code}. It expires in 10 minutes. Do not share this code with anyone.`,
    });
    codes.set(email, { salt, hash, exp: now + OTP_TTL_MS, cooldownUntil: now + OTP_RESEND_COOLDOWN_MS, tries: 0 });
    return res.json({ ok: true, expiresInSeconds: Math.round(OTP_TTL_MS / 1000), resendAfterSeconds: Math.round(OTP_RESEND_COOLDOWN_MS / 1000) });
  } catch (e) {
    codes.delete(email);
    console.error('mail error:', e.message);
    return res.status(502).json({ error: 'Could not send email' });
  }
});

app.post('/v1/auth/email/verify', async (req, res) => {
  const rawEmail = req.body && typeof req.body.email === 'string' ? req.body.email : '';
  const email = rawEmail.trim().toLowerCase();
  const code = req.body && typeof req.body.code === 'string' ? req.body.code.trim() : '';
  if (!validEmail(email)) return res.status(400).json({ error: 'Invalid email' });
  if (!/^\d{6}$/.test(code)) return res.status(400).json({ error: 'Enter a valid 6-digit code' });
  if (!limit('evip:' + (req.ip || 'unknown'), 20, 10 * 60e3)) return res.status(429).json({ error: 'Too many requests' });
  const rec = codes.get(email);
  if (!rec || Date.now() > rec.exp) { codes.delete(email); return res.status(400).json({ error: 'Code expired' }); }
  if (rec.tries >= MAX_OTP_ATTEMPTS) { codes.delete(email); return res.status(429).json({ error: 'Too many attempts' }); }
  const candidate = hashOtp(code, rec.salt);
  if (candidate.length !== rec.hash.length || !crypto.timingSafeEqual(candidate, rec.hash)) {
    rec.tries += 1;
    if (rec.tries >= MAX_OTP_ATTEMPTS) { codes.delete(email); return res.status(429).json({ error: 'Too many attempts' }); }
    return res.status(400).json({ error: 'Wrong code', attemptsRemaining: Math.max(0, MAX_OTP_ATTEMPTS - rec.tries) });
  }
  codes.delete(email);
  try {
    let u;
    try { u = await admin.auth().getUserByEmail(email); }
    catch (lookupErr) {
      if (lookupErr && lookupErr.code === 'auth/user-not-found') {
        u = await admin.auth().createUser({ email, emailVerified: true });
      } else {
        throw lookupErr;
      }
    }
    return res.json({ customToken: await admin.auth().createCustomToken(u.uid) });
  } catch (e) {
    console.error('email verify auth error:', e.message);
    return res.status(500).json({ error: 'Sign-in failed' });
  }
});

/* ---------- Lufash Brain: prompt intelligence (Gemini is NOT a video model) ---------- */
const rawGeminiModel = (E.GEMINI_MODEL || 'gemini-2.5-flash').trim();
const GEMINI_MODEL = MODEL_NAME_REGEX.test(rawGeminiModel) ? rawGeminiModel : 'gemini-2.5-flash';

app.post('/v1/brain/enhance', requireAuth, async (req, res) => {
  if (!E.GEMINI_API_KEY) return res.status(503).json({ error: 'GEMINI_API_KEY is not configured' });
  if (!limit('en:' + req.user.uid, 20, 60e3)) return res.status(429).json({ error: 'Slow down' });
  const { mode, prompt, imageCount } = req.body || {};
  if (typeof prompt !== 'string' || !prompt.trim() || prompt.length > 2000) return res.status(400).json({ error: 'Invalid prompt' });
  const safeMode = MODES.has(mode) ? mode : 'text';
  const safeImageCount = Math.min(12, Math.max(0, Number.parseInt(String(imageCount || 0), 10) || 0));
  const instr = `Rewrite this video prompt to be clearer and more cinematic. Keep the user's meaning, language and any camera instructions. Mode: ${safeMode}. Reference images supplied: ${safeImageCount}. Return only the rewritten prompt.\n\nPrompt: ${prompt.trim()}`;
  try {
    const r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(GEMINI_MODEL)}:generateContent`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': E.GEMINI_API_KEY },
      body: JSON.stringify({ contents: [{ parts: [{ text: instr }] }] }),
      signal: AbortSignal.timeout(20_000),
    });
    if (!r.ok) throw new Error('Gemini ' + r.status);
    const j = await r.json();
    const parts = j && j.candidates && j.candidates[0] && j.candidates[0].content && j.candidates[0].content.parts;
    const text = Array.isArray(parts) ? parts.map((p) => (p && typeof p.text === 'string' ? p.text : '')).join('').trim() : '';
    if (!text) throw new Error('Empty response');
    return res.json({ prompt: text });
  } catch (e) {
    console.error('brain enhance error:', e.message);
    return res.status(502).json({ error: 'Could not enhance prompt right now.' });
  }
});

/* ---------- Model adapter: "Lufash 1.0" is a branded front for a real provider ----------
   LUFASH_PROVIDER selects which real engine renders video: "higgsfield", "wan", or "custom".
   Reference photos are uploaded AS-IS (no filters, style transfer, or beautification). */

function toDataUri(f) {
  return `data:${f.mimetype};base64,${f.buffer.toString('base64')}`;
}

// ---- Higgsfield: "Soul" (character identity) + "Cinema Studio 4.0" (cinematic motion) ----
const HF_API_KEY_ID = (E.HF_API_KEY_ID || '').trim();
const HF_API_KEY_SECRET = (E.HF_API_KEY_SECRET || '').trim();

const Higgsfield = {
  configured: () => Boolean(HF_API_KEY_ID && HF_API_KEY_SECRET),
  models: () => Higgsfield.configured() ? [{ id: 'lufash-1.0', name: 'Lufash 1.0', qualities: ['720p', '1080p'] }] : [],
  auth: () => `Key ${HF_API_KEY_ID}:${HF_API_KEY_SECRET}`,
  pickEndpoint(p) {
    return (p.characterLock || p.mode === 'omni' || p.mode === 'frames' || p.mode === 'char')
      ? 'higgsfield-ai/soul/v2/standard'
      : 'higgsfield/cinema-studio/4.0';
  },
  async submit(payload, files) {
    const endpoint = Higgsfield.pickEndpoint(payload);
    const dataUris = files.map(toDataUri);
    const body = {
      prompt: payload.approvedPrompt || payload.originalPrompt,
      resolution: payload.quality,
      aspect_ratio: payload.aspectRatio,
      duration_seconds: payload.duration,
      input_images: dataUris,
      reference_images: dataUris,
      lens_mm: payload.cinemaMode && payload.lensMm ? Number(payload.lensMm) : undefined,
      cinematic: Boolean(payload.cinemaMode),
      seed: Number.isInteger(payload.seed) ? payload.seed : undefined,
    };
    const r = await fetch(`https://api.higgsfield.ai/${endpoint}`, {
      method: 'POST',
      headers: {
        Authorization: Higgsfield.auth(),
        'Content-Type': 'application/json',
        'Idempotency-Key': crypto.randomUUID(),
      },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(30_000),
    });
    if (!r.ok) throw new Error('Higgsfield rejected the request (' + r.status + ')');
    const j = await r.json();
    const id = String(j && (j.request_id || j.id) || '').trim();
    if (!id) throw new Error('Higgsfield did not return a request ID');
    return id;
  },
  async status(id) {
    const r = await fetch(`https://api.higgsfield.ai/requests/${encodeURIComponent(id)}/status`, {
      headers: { Authorization: Higgsfield.auth() },
      signal: AbortSignal.timeout(15_000),
    });
    if (!r.ok) throw new Error('Higgsfield status check failed (' + r.status + ')');
    const j = await r.json();
    const map = {
      queued: 'waiting', pending: 'waiting', running: 'processing', processing: 'processing',
      completed: 'completed', succeeded: 'completed', failed: 'failed', error: 'failed', rejected: 'failed',
    };
    const status = map[String(j && j.status || '').toLowerCase()] || 'processing';
    return {
      status,
      videoUrl: status === 'completed' ? safeVideoUrl(j?.output?.video?.url || j?.video?.url) : undefined,
      error: status === 'failed' ? String(j?.error || j?.failure_reason || 'Provider failure') : undefined,
    };
  },
};

// ---- Wan AI (Alibaba): wan2.7-r2v (reference-to-video, strongest identity lock) ----
const DASHSCOPE_API_KEY = (E.DASHSCOPE_API_KEY || '').trim();
const WAN_WORKSPACE_ID = (E.WAN_WORKSPACE_ID || '').trim();
const rawWanRegion = (E.WAN_REGION || 'cn-beijing').trim();
const WAN_REGION = ALLOWED_WAN_REGIONS.has(rawWanRegion) ? rawWanRegion : 'cn-beijing';

const Wan = {
  configured: () => Boolean(DASHSCOPE_API_KEY && SAFE_WORKSPACE_ID_REGEX.test(WAN_WORKSPACE_ID)),
  models: () => Wan.configured() ? [{ id: 'lufash-1.0', name: 'Lufash 1.0', qualities: ['720p', '1080p'] }] : [],
  baseHost: () => `https://${WAN_WORKSPACE_ID}.${WAN_REGION}.maas.aliyuncs.com`,
  pickModel(p) {
    return (p.characterLock || p.mode === 'omni' || p.mode === 'char')
      ? 'wan2.7-r2v'
      : (p.mode === 'frames' ? 'wan2.7-i2v' : 'wan2.7-t2v');
  },
  async submit(payload, files) {
    const model = Wan.pickModel(payload);
    const refsMeta = Array.isArray(payload.refs) ? payload.refs : [];
    const media = {};
    if (payload.mode === 'frames') {
      const first = files.find((_, i) => refsMeta[i]?.role === 'first');
      const last = files.find((_, i) => refsMeta[i]?.role === 'last');
      media.frame_images = [
        first ? { frame: 'first', url: toDataUri(first) } : null,
        last ? { frame: 'last', url: toDataUri(last) } : null,
      ].filter(Boolean);
    } else if (files.length) {
      media.reference_images = files.map(toDataUri);
    }
    const r = await fetch(`${Wan.baseHost()}/api/v1/services/aigc/video-generation/video-synthesis`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${DASHSCOPE_API_KEY}`,
        'Content-Type': 'application/json',
        'X-DashScope-Async': 'enable',
      },
      body: JSON.stringify({
        model,
        input: { prompt: payload.approvedPrompt || payload.originalPrompt, ...media },
        parameters: {
          resolution: payload.quality,
          ratio: payload.aspectRatio,
          duration: payload.duration,
          prompt_extend: false,
          watermark: false,
        },
      }),
      signal: AbortSignal.timeout(30_000),
    });
    if (!r.ok) throw new Error('Wan AI rejected the request (' + r.status + ')');
    const j = await r.json();
    const taskId = String(j?.output?.task_id || '').trim();
    if (!taskId) throw new Error('Wan AI did not return a task ID');
    return taskId;
  },
  async status(id) {
    const r = await fetch(`${Wan.baseHost()}/api/v1/tasks/${encodeURIComponent(id)}`, {
      headers: { Authorization: `Bearer ${DASHSCOPE_API_KEY}` },
      signal: AbortSignal.timeout(15_000),
    });
    if (!r.ok) throw new Error('Wan AI status check failed (' + r.status + ')');
    const j = await r.json();
    const map = { PENDING: 'waiting', RUNNING: 'processing', SUCCEEDED: 'completed', FAILED: 'failed', CANCELED: 'failed' };
    const status = map[String(j?.output?.task_status || '').toUpperCase()] || 'processing';
    return {
      status,
      videoUrl: status === 'completed' ? safeVideoUrl(j?.output?.video_url) : undefined,
      error: status === 'failed' ? String(j?.output?.message || 'Provider failure') : undefined,
    };
  },
};

// ---- Custom: your own self-hosted/cloud-GPU Lufash model ----
const LUFASH_ENDPOINT = normalizeEndpoint(E.LUFASH_ENDPOINT);
const LUFASH_API_KEY = (E.LUFASH_API_KEY || '').trim();

const Custom = {
  configured: () => Boolean(LUFASH_ENDPOINT && LUFASH_API_KEY),
  models: () => Custom.configured() ? [{ id: 'lufash-1.0', name: 'Lufash 1.0', qualities: ['720p', '1080p'] }] : [],
  async submit(payload, files) {
    const fd = new FormData();
    fd.append('payload', JSON.stringify(payload));
    files.forEach((f, i) => fd.append(`file_${i}`, new Blob([f.buffer], { type: f.mimetype }), f.originalname || `upload_${i}`));
    const r = await fetch(`${LUFASH_ENDPOINT}/generate`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${LUFASH_API_KEY}` },
      body: fd,
      signal: AbortSignal.timeout(30_000),
    });
    if (!r.ok) throw new Error('Provider rejected the request (' + r.status + ')');
    const data = await r.json();
    if (!data || typeof data.id !== 'string' || !data.id.trim()) throw new Error('Provider did not return a valid job ID');
    return data.id.trim();
  },
  async status(id) {
    const r = await fetch(`${LUFASH_ENDPOINT}/jobs/${encodeURIComponent(id)}`, {
      headers: { Authorization: `Bearer ${LUFASH_API_KEY}` },
      signal: AbortSignal.timeout(15_000),
    });
    if (!r.ok) throw new Error('Provider status check failed (' + r.status + ')');
    return r.json();
  },
};

const PROVIDERS = { higgsfield: Higgsfield, wan: Wan, custom: Custom };
const providerName = (E.LUFASH_PROVIDER || '').trim().toLowerCase();
const adapter = PROVIDERS[providerName] || { configured: () => false, models: () => [] };
if (providerName && !PROVIDERS[providerName]) console.warn('Unknown LUFASH_PROVIDER:', providerName);

app.get('/v1/models', requireAuth, (_req, res) => res.json(adapter.models()));

/* ---------- Job manager ---------- */
const jobs = new Map(); // jobId -> { uid, providerId, createdAt }

app.post('/v1/jobs', requireAuth, upload.any(), async (req, res) => {
  if (!isOwner(req.user)) return res.status(403).json({ error: 'Not authorised to generate' });
  if (!adapter.configured()) return res.status(503).json({ error: 'Generation requires a configured provider' });
  if (!limit('job:' + req.user.uid, 5, 60e3)) return res.status(429).json({ error: 'Too many requests' });
  if (!req.body || typeof req.body.payload !== 'string') return res.status(400).json({ error: 'Bad payload' });
  let p;
  try { p = JSON.parse(req.body.payload); } catch (_err) { return res.status(400).json({ error: 'Bad payload' }); }

  const cinemaMode = Boolean(p && p.cinemaMode);
  const lensMm = cinemaMode ? String(p.lensMm || '').trim() : null;
  const ok =
    p &&
    typeof p === 'object' &&
    MODES.has(p.mode) &&
    DURATIONS.has(p.duration) &&
    ASPECT_RATIOS.has(p.aspectRatio) &&
    QUALITIES.has(p.quality) &&
    p.model === 'lufash-1.0' &&
    typeof p.originalPrompt === 'string' &&
    p.originalPrompt.trim().length > 0 &&
    p.originalPrompt.length <= 2000 &&
    (!cinemaMode || LENSES.has(lensMm));
  if (!ok) return res.status(400).json({ error: 'Invalid settings' });

  const files = Array.isArray(req.files) ? req.files.filter((f) => ALLOWED_IMAGE_MIMES.has(f.mimetype)) : [];
  if (p.mode === 'frames' && files.length < 2) {
    return res.status(400).json({ error: 'First/Last Frame mode requires 2 image files.' });
  }
  if ((p.mode === 'image' || p.mode === 'omni' || p.mode === 'char') && files.length < 1) {
    return res.status(400).json({ error: 'This generation mode requires at least 1 reference image.' });
  }

  const normalizedPayload = {
    ...p,
    originalPrompt: p.originalPrompt.trim(),
    cinemaMode,
    lensMm,
    characterLock: Boolean(p.characterLock) || p.mode === 'char',
  };

  try {
    const providerId = await adapter.submit(normalizedPayload, files);
    const jobId = crypto.randomUUID();
    jobs.set(jobId, { uid: req.user.uid, providerId, createdAt: Date.now() });
    return res.status(202).json({ jobId });
  } catch (e) {
    console.error('job submit error:', e.message);
    return res.status(502).json({ error: e.message });
  }
});

app.get('/v1/jobs/:id', requireAuth, async (req, res) => {
  if (!UUID_REGEX.test(req.params.id)) return res.status(404).json({ error: 'Job not found' });
  const job = jobs.get(req.params.id);
  if (!job || job.uid !== req.user.uid) return res.status(404).json({ error: 'Job not found' });
  try {
    const s = await adapter.status(job.providerId);
    const status = ['waiting', 'processing', 'completed', 'failed'].includes(s && s.status) ? s.status : 'processing';
    return res.json({
      status,
      videoUrl: status === 'completed' ? safeVideoUrl(s.videoUrl) : undefined,
      error: status === 'failed' ? String(s.error || 'Provider failure') : undefined,
    });
  } catch (e) {
    console.error('job status error:', e.message);
    return res.status(502).json({ error: e.message });
  }
});

app.get('/healthz', (_req, res) => res.json({
  ok: true,
  providerConfigured: adapter.configured(),
  emailConfigured: Boolean(mailer),
  geminiConfigured: Boolean(E.GEMINI_API_KEY),
  adminPinConfigured: Boolean(ADMIN_PIN_DIGEST),
}));

app.use((err, _req, res, _next) => {
  if (err && err.name === 'MulterError') {
    const status = err.code === 'LIMIT_FILE_SIZE' ? 413 : 400;
    return res.status(status).json({ error: err.message });
  }
  if (err instanceof SyntaxError && err.status === 400 && 'body' in err) {
    return res.status(400).json({ error: 'Malformed JSON body' });
  }
  const status = Number.isInteger(err && err.status) ? err.status : 500;
  if (status >= 500) console.error('unhandled error:', err && err.message);
  return res.status(status).json({ error: status >= 500 ? 'Internal server error' : err.message });
});

const cleanupTimer = setInterval(() => {
  const now = Date.now();
  const cut = now - 24 * 3600e3;
  for (const [k, v] of jobs) if (v.createdAt < cut) jobs.delete(k);
  for (const [k, v] of codes) if (now > v.exp && now > v.cooldownUntil) codes.delete(k);
  for (const [k, v] of hits) if (now > v.expiresAt) hits.delete(k);
}, 10 * 60e3);
if (typeof cleanupTimer.unref === 'function') cleanupTimer.unref();

const server = app.listen(SAFE_PORT, () => console.log('LUFASH AI backend on :' + SAFE_PORT));
const shutdown = () => server.close(() => process.exit(0));
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
