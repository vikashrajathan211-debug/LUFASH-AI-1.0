/*
 LUFASH AI backend (Node 18+).
 Deploy as server.js + package.json, then run:  npm install && npm start

 Environment variables (never put these in the frontend or GitHub):
   FIREBASE_SERVICE_ACCOUNT  full service-account JSON as one line (Firebase Console > Project settings > Service accounts)
   OWNER_PHONE               owner number in E.164 form, e.g. +15551234567
   ALLOWED_ORIGINS           comma-separated frontend origins, e.g. https://your-app.example
   GEMINI_API_KEY            optional, used only for prompt improvement
   GEMINI_MODEL              optional, default gemini-2.5-flash
   SMTP_HOST SMTP_PORT SMTP_USER SMTP_PASS SMTP_FROM   real email service, needed for email codes
   SMTP_SECURE               optional, "true" for implicit TLS (auto-enabled on port 465)
   LUFASH_ENDPOINT           base URL of your privately hosted Lufash 1.0 inference server
   LUFASH_API_KEY            key for that server
   PORT                      default 8080
*/
'use strict';

const express = require('express');
const cors = require('cors');
const multer = require('multer');
const crypto = require('crypto');
const admin = require('firebase-admin');
const nodemailer = require('nodemailer');

const E = process.env;
const PORT = parsePositiveInt(E.PORT, 8080);
const OWNER_PHONE = (E.OWNER_PHONE || '').trim();
const E164_REGEX = /^\+[1-9]\d{6,14}$/;
const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MODEL_NAME_REGEX = /^[a-zA-Z0-9._-]+$/;
const ALLOWED_IMAGE_MIMES = new Set(['image/jpeg', 'image/png', 'image/webp', 'image/gif']);
const MODES = new Set(['text', 'image', 'omni', 'frames', 'char']);
const DURATIONS = new Set([5, 6, 8, 10]);
const ASPECT_RATIOS = new Set(['16:9', '9:16', '1:1']);
const QUALITIES = new Set(['720p', '1080p']);
const OTP_TTL_MS = 10 * 60e3;
const OTP_RESEND_COOLDOWN_MS = 60e3;
const MAX_OTP_ATTEMPTS = 5;

function parsePositiveInt(value, fallback) {
  const n = Number.parseInt(String(value || ''), 10);
  return Number.isFinite(n) && n > 0 && n <= 65535 ? n : fallback;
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

function loadServiceAccount(raw) {
  if (!raw || !raw.trim()) {
    console.error('FIREBASE_SERVICE_ACCOUNT is missing. Set it before starting.');
    process.exit(1);
  }
  try {
    const parsed = JSON.parse(raw);
    if (typeof parsed.private_key === 'string') {
      parsed.private_key = parsed.private_key.replace(/\\n/g, '\n');
    }
    if (!parsed.project_id || !parsed.client_email || !parsed.private_key) {
      throw new Error('Service account JSON must include project_id, client_email, and private_key.');
    }
    return parsed;
  } catch (err) {
    console.error('Invalid FIREBASE_SERVICE_ACCOUNT JSON:', err.message);
    process.exit(1);
  }
}

if (OWNER_PHONE && !E164_REGEX.test(OWNER_PHONE)) {
  console.warn('OWNER_PHONE is not valid E.164 format (e.g. +15551234567). Owner generation stays disabled.');
}

const serviceAccount = loadServiceAccount(E.FIREBASE_SERVICE_ACCOUNT);
if (admin.apps.length === 0) {
  admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
}

const app = express();
app.disable('x-powered-by');
app.set('trust proxy', 1);

app.use((req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Cache-Control', 'no-store');
  next();
});

const origins = (E.ALLOWED_ORIGINS || '')
  .split(',')
  .map((s) => s.trim())
  .filter(Boolean);
app.use(
  cors({
    origin: origins.length ? origins : false,
    methods: ['GET', 'POST', 'OPTIONS'],
    allowedHeaders: ['Content-Type', 'Authorization'],
  })
);
app.use(express.json({ limit: '1mb' }));

const upload = multer({
  storage: multer.memoryStorage(),
  limits: {
    fileSize: 12 * 1024 * 1024,
    files: 12,
    fieldSize: 64 * 1024,
  },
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
  const match = /^Bearer (.+)$/.exec(req.headers.authorization || '');
  if (!match || !match[1].trim()) {
    return res.status(401).json({ error: 'Missing token' });
  }
  try {
    req.user = await admin.auth().verifyIdToken(match[1].trim(), true);
    return next();
  } catch (_err) {
    return res.status(401).json({ error: 'Invalid or expired token' });
  }
}

// Owner = Firebase-verified phone number matches OWNER_PHONE. Typing the number is never enough.
const isOwner = (user) =>
  Boolean(OWNER_PHONE && E164_REGEX.test(OWNER_PHONE) && user && user.phone_number === OWNER_PHONE);

app.get('/v1/me', requireAuth, (req, res) => {
  const owner = isOwner(req.user);
  res.json({ role: owner ? 'owner' : 'user', canGenerate: owner });
});

/* ---------- email code login (requires real SMTP credentials) ---------- */
const smtpHost = (E.SMTP_HOST || '').trim();
const smtpUser = (E.SMTP_USER || '').trim();
const smtpPass = E.SMTP_PASS || '';
const smtpPort = parsePositiveInt(E.SMTP_PORT, 587);
const smtpSecure =
  typeof E.SMTP_SECURE === 'string' && E.SMTP_SECURE.trim() !== ''
    ? E.SMTP_SECURE.trim().toLowerCase() === 'true'
    : smtpPort === 465;

const mailer =
  smtpHost && smtpUser && smtpPass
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
const validEmail = (e) =>
  typeof e === 'string' &&
  e.length <= 254 &&
  !/[\r\n\0]/.test(e) &&
  EMAIL_REGEX.test(e);

app.post('/v1/auth/email/start', async (req, res) => {
  const rawEmail = req.body && typeof req.body.email === 'string' ? req.body.email : '';
  const email = rawEmail.trim().toLowerCase();
  if (!validEmail(email)) {
    return res.status(400).json({ error: 'Invalid email' });
  }
  if (!mailer) {
    return res.status(503).json({ error: 'Email service is not configured (SMTP_HOST, SMTP_USER, SMTP_PASS).' });
  }

  const now = Date.now();
  const existing = codes.get(email);
  if (existing && now < existing.cooldownUntil) {
    const retryAfterSeconds = Math.max(1, Math.ceil((existing.cooldownUntil - now) / 1000));
    return res.status(429).json({
      error: `Please wait ${retryAfterSeconds}s before requesting another code.`,
      retryAfterSeconds,
    });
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
    codes.set(email, {
      salt,
      hash,
      exp: now + OTP_TTL_MS,
      cooldownUntil: now + OTP_RESEND_COOLDOWN_MS,
      tries: 0,
    });
    return res.json({
      ok: true,
      expiresInSeconds: Math.round(OTP_TTL_MS / 1000),
      resendAfterSeconds: Math.round(OTP_RESEND_COOLDOWN_MS / 1000),
    });
  } catch (err) {
    codes.delete(email);
    console.error('mail error:', err.message);
    return res.status(502).json({ error: 'Could not send email' });
  }
});

app.post('/v1/auth/email/verify', async (req, res) => {
  const rawEmail = req.body && typeof req.body.email === 'string' ? req.body.email : '';
  const email = rawEmail.trim().toLowerCase();
  const code = req.body && typeof req.body.code === 'string' ? req.body.code.trim() : '';

  if (!validEmail(email)) {
    return res.status(400).json({ error: 'Invalid email' });
  }
  if (!/^\d{6}$/.test(code)) {
    return res.status(400).json({ error: 'Enter a valid 6-digit code' });
  }
  if (!limit('evip:' + (req.ip || 'unknown'), 20, 10 * 60e3)) {
    return res.status(429).json({ error: 'Too many requests' });
  }

  const rec = codes.get(email);
  if (!rec || Date.now() > rec.exp) {
    codes.delete(email);
    return res.status(400).json({ error: 'Code expired' });
  }
  if (rec.tries >= MAX_OTP_ATTEMPTS) {
    codes.delete(email);
    return res.status(429).json({ error: 'Too many attempts' });
  }

  const candidate = hashOtp(code, rec.salt);
  if (candidate.length !== rec.hash.length || !crypto.timingSafeEqual(candidate, rec.hash)) {
    rec.tries += 1;
    if (rec.tries >= MAX_OTP_ATTEMPTS) {
      codes.delete(email);
      return res.status(429).json({ error: 'Too many attempts' });
    }
    return res.status(400).json({
      error: 'Wrong code',
      attemptsRemaining: Math.max(0, MAX_OTP_ATTEMPTS - rec.tries),
    });
  }

  codes.delete(email);

  try {
    let userRecord;
    try {
      userRecord = await admin.auth().getUserByEmail(email);
    } catch (lookupErr) {
      if (lookupErr && lookupErr.code === 'auth/user-not-found') {
        userRecord = await admin.auth().createUser({ email, emailVerified: true });
      } else {
        throw lookupErr;
      }
    }
    const customToken = await admin.auth().createCustomToken(userRecord.uid);
    return res.json({ customToken });
  } catch (err) {
    console.error('email verify auth error:', err.message);
    return res.status(500).json({ error: 'Sign-in failed' });
  }
});

/* ---------- Lufash Brain: prompt intelligence (Gemini is NOT a video model) ---------- */
const rawGeminiModel = (E.GEMINI_MODEL || 'gemini-2.5-flash').trim();
const GEMINI_MODEL = MODEL_NAME_REGEX.test(rawGeminiModel) ? rawGeminiModel : 'gemini-2.5-flash';

app.post('/v1/brain/enhance', requireAuth, async (req, res) => {
  if (!E.GEMINI_API_KEY) {
    return res.status(503).json({ error: 'GEMINI_API_KEY is not configured' });
  }
  if (!limit('en:' + req.user.uid, 20, 60e3)) {
    return res.status(429).json({ error: 'Slow down' });
  }
  const { mode, prompt, imageCount } = req.body || {};
  if (typeof prompt !== 'string' || !prompt.trim() || prompt.length > 2000) {
    return res.status(400).json({ error: 'Invalid prompt' });
  }

  const safeMode = MODES.has(mode) ? mode : 'text';
  const safeImageCount = Math.min(12, Math.max(0, Number.parseInt(String(imageCount || 0), 10) || 0));
  const instr = `Rewrite this video prompt to be clearer and more cinematic. Keep the user's meaning, language and any camera instructions. Mode: ${safeMode}. Reference images supplied: ${safeImageCount}. Return only the rewritten prompt.\n\nPrompt: ${prompt.trim()}`;

  try {
    const r = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(GEMINI_MODEL)}:generateContent`,
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'x-goog-api-key': E.GEMINI_API_KEY,
        },
        body: JSON.stringify({ contents: [{ parts: [{ text: instr }] }] }),
        signal: AbortSignal.timeout(20_000),
      }
    );
    if (!r.ok) {
      throw new Error(`Gemini HTTP ${r.status}`);
    }
    const j = await r.json();
    const parts = j && j.candidates && j.candidates[0] && j.candidates[0].content && j.candidates[0].content.parts;
    const text = Array.isArray(parts) ? parts.map((p) => (p && typeof p.text === 'string' ? p.text : '')).join('').trim() : '';
    if (!text) {
      throw new Error('Empty response from prompt service');
    }
    return res.json({ prompt: text });
  } catch (err) {
    console.error('brain enhance error:', err.message);
    return res.status(502).json({ error: 'Could not enhance prompt right now.' });
  }
});

/* ---------- Model adapter: Lufash 1.0 private model ----------
   Implement this contract on your own inference server (self-hosted or cloud GPU):
     POST {LUFASH_ENDPOINT}/generate   multipart: payload (JSON) + file_0..file_n   -> { id }
     GET  {LUFASH_ENDPOINT}/jobs/:id   -> { status: waiting|processing|completed|failed, videoUrl?, error? }
   Without LUFASH_ENDPOINT this adapter reports "not configured". It never fakes a video. */
const LUFASH_ENDPOINT = normalizeEndpoint(E.LUFASH_ENDPOINT);
const LUFASH_API_KEY = (E.LUFASH_API_KEY || '').trim();

const adapter = {
  configured: () => Boolean(LUFASH_ENDPOINT && LUFASH_API_KEY),
  models: () =>
    adapter.configured()
      ? [{ id: 'lufash-1.0', name: 'Lufash 1.0', qualities: ['720p', '1080p'] }]
      : [],
  async submit(payload, files) {
    const fd = new FormData();
    fd.append('payload', JSON.stringify(payload));
    files.forEach((f, i) => {
      fd.append(`file_${i}`, new Blob([f.buffer], { type: f.mimetype }), f.originalname || `upload_${i}`);
    });
    const r = await fetch(`${LUFASH_ENDPOINT}/generate`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${LUFASH_API_KEY}` },
      body: fd,
      signal: AbortSignal.timeout(30_000),
    });
    if (!r.ok) {
      throw new Error(`Provider rejected the request (${r.status})`);
    }
    const data = await r.json();
    if (!data || typeof data.id !== 'string' || !data.id.trim()) {
      throw new Error('Provider did not return a valid job ID');
    }
    return data.id.trim();
  },
  async status(id) {
    const r = await fetch(`${LUFASH_ENDPOINT}/jobs/${encodeURIComponent(id)}`, {
      headers: { Authorization: `Bearer ${LUFASH_API_KEY}` },
      signal: AbortSignal.timeout(15_000),
    });
    if (!r.ok) {
      throw new Error(`Provider status check failed (${r.status})`);
    }
    return r.json();
  },
};

app.get('/v1/models', requireAuth, (_req, res) => res.json(adapter.models()));

/* ---------- Job manager ---------- */
const jobs = new Map(); // jobId -> { uid, providerId, createdAt }

app.post('/v1/jobs', requireAuth, upload.any(), async (req, res) => {
  if (!isOwner(req.user)) {
    return res.status(403).json({ error: 'Not authorised to generate' });
  }
  if (!adapter.configured()) {
    return res.status(503).json({ error: 'Generation requires a configured provider' });
  }
  if (!limit('job:' + req.user.uid, 5, 60e3)) {
    return res.status(429).json({ error: 'Too many requests' });
  }

  if (!req.body || typeof req.body.payload !== 'string') {
    return res.status(400).json({ error: 'Bad payload' });
  }

  let p;
  try {
    p = JSON.parse(req.body.payload);
  } catch (_err) {
    return res.status(400).json({ error: 'Bad payload' });
  }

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
    p.originalPrompt.length <= 2000;

  if (!ok) {
    return res.status(400).json({ error: 'Invalid settings' });
  }

  const files = Array.isArray(req.files)
    ? req.files.filter((f) => ALLOWED_IMAGE_MIMES.has(f.mimetype))
    : [];

  if (p.mode === 'frames' && files.length < 2) {
    return res.status(400).json({ error: 'First/Last Frame mode requires 2 image files.' });
  }
  if ((p.mode === 'image' || p.mode === 'omni' || p.mode === 'char') && files.length < 1) {
    return res.status(400).json({ error: 'This generation mode requires at least 1 reference image.' });
  }

  try {
    const providerId = await adapter.submit(p, files);
    const jobId = crypto.randomUUID();
    jobs.set(jobId, { uid: req.user.uid, providerId, createdAt: Date.now() });
    return res.status(202).json({ jobId });
  } catch (err) {
    console.error('job submit error:', err.message);
    return res.status(502).json({ error: err.message });
  }
});

app.get('/v1/jobs/:id', requireAuth, async (req, res) => {
  if (!UUID_REGEX.test(req.params.id)) {
    return res.status(404).json({ error: 'Job not found' });
  }
  const job = jobs.get(req.params.id);
  if (!job || job.uid !== req.user.uid) {
    return res.status(404).json({ error: 'Job not found' });
  }
  try {
    const s = await adapter.status(job.providerId);
    const status = ['waiting', 'processing', 'completed', 'failed'].includes(s && s.status)
      ? s.status
      : 'processing';
    return res.json({
      status,
      videoUrl: status === 'completed' ? s.videoUrl : undefined,
      error: status === 'failed' ? (s.error || 'Provider failure') : undefined,
    });
  } catch (err) {
    console.error('job status error:', err.message);
    return res.status(502).json({ error: err.message });
  }
});

app.get('/healthz', (_req, res) =>
  res.json({
    ok: true,
    providerConfigured: adapter.configured(),
    emailConfigured: Boolean(mailer),
    geminiConfigured: Boolean(E.GEMINI_API_KEY),
  })
);

/* ---------- error handler (JSON responses, no stack leaks) ---------- */
app.use((err, _req, res, _next) => {
  if (err && err.name === 'MulterError') {
    const status = err.code === 'LIMIT_FILE_SIZE' ? 413 : 400;
    return res.status(status).json({ error: err.message });
  }
  if (err instanceof SyntaxError && err.status === 400 && 'body' in err) {
    return res.status(400).json({ error: 'Malformed JSON body' });
  }
  const status = Number.isInteger(err && err.status) ? err.status : 500;
  if (status >= 500) {
    console.error('unhandled error:', err && err.message);
  }
  return res.status(status).json({ error: status >= 500 ? 'Internal server error' : err.message });
});

/* ---------- periodic cleanup ---------- */
const cleanupTimer = setInterval(() => {
  const now = Date.now();
  const jobCutoff = now - 24 * 3600e3;
  for (const [k, v] of jobs) {
    if (v.createdAt < jobCutoff) jobs.delete(k);
  }
  for (const [k, v] of codes) {
    if (now > v.exp && now > v.cooldownUntil) codes.delete(k);
  }
  for (const [k, v] of hits) {
    if (now > v.expiresAt) hits.delete(k);
  }
}, 10 * 60e3);
if (typeof cleanupTimer.unref === 'function') {
  cleanupTimer.unref();
}

const server = app.listen(PORT, () => console.log(`LUFASH AI backend on :${PORT}`));
const shutdown = () => server.close(() => process.exit(0));
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
