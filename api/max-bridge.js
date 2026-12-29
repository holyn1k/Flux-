import crypto from 'node:crypto';
import { applySafeCors } from './_store.js';
import { MAX_ORIGIN, MAX_WEB_USER_AGENT, openMaxServerSession } from './_max-raw-ws.js';

async function readJsonBody(req, maxBytes = 10 * 1024 * 1024) {
  if (req.body && typeof req.body === 'object' && !Buffer.isBuffer(req.body)) {
    return req.body;
  }
  if (typeof req.body === 'string') {
    return req.body.trim() ? JSON.parse(req.body) : {};
  }
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > maxBytes) throw new Error('Payload too large');
    chunks.push(buf);
  }
  const raw = Buffer.concat(chunks).toString('utf8').trim();
  return raw ? JSON.parse(raw) : {};
}

const POOL_IDLE_MS = 4 * 60 * 1000;
const MAX_POOL_SIZE = 48;
const sessionPool = new Map();

const ALLOWED_UPLOAD_SUFFIXES = [
  '.oneme.ru',
  '.max.ru',
  '.mycdn.me',
  '.okcdn.ru',
  '.vkuser.net',
  '.userapi.com'
];

function isAllowedUploadUrl(rawUrl) {
  try {
    const u = new URL(String(rawUrl || '').trim());
    if (u.protocol !== 'https:') return false;
    const host = u.hostname.toLowerCase();
    return ALLOWED_UPLOAD_SUFFIXES.some((s) => host.endsWith(s) || host === s.slice(1));
  } catch {
    return false;
  }
}

function poolKeyFor(deviceId, token) {
  const hash = crypto
    .createHash('sha256')
    .update(`${String(deviceId || 'anon')}:${String(token || 'guest')}`)
    .digest('hex')
    .slice(0, 24);
  return hash;
}

function sweepPool() {
  const now = Date.now();
  for (const [k, s] of sessionPool.entries()) {
    if (!s.isOpen || now - s.lastActivityMs > POOL_IDLE_MS) {
      try { s.close(); } catch { /* noop */ }
      sessionPool.delete(k);
    }
  }
  if (sessionPool.size > MAX_POOL_SIZE) {
    const entries = Array.from(sessionPool.entries()).sort((a, b) => a[1].lastActivityMs - b[1].lastActivityMs);
    while (entries.length > MAX_POOL_SIZE) {
      const [k, s] = entries.shift();
      try { s.close(); } catch { /* noop */ }
      sessionPool.delete(k);
    }
  }
}

async function acquireSession({ deviceId, token = '', timezone = 'Europe/Moscow', forceNew = false }) {
  sweepPool();
  const key = poolKeyFor(deviceId, token);
  const existing = sessionPool.get(key);
  if (!forceNew && existing && existing.isOpen && existing.handshakeDone) {
    if (!token || existing.authenticated) {
      existing.lastActivityMs = Date.now();
      return { session: existing, reused: true, key };
    }
  }
  if (existing) {
    try { existing.close(); } catch { /* noop */ }
    sessionPool.delete(key);
  }
  const session = await openMaxServerSession({ deviceId, token, interactive: true, timezone });
  sessionPool.set(key, session);
  return { session, reused: false, key };
}

export default async function handler(req, res) {
  applySafeCors(req, res, 'POST, OPTIONS');
  if (req.method === 'OPTIONS') return res.status(204).end();
  if (req.method !== 'POST') return res.status(405).json({ error: 'Method not allowed' });

  try {
    const body = await readJsonBody(req, 10 * 1024 * 1024);
    const action = String(body.action || 'rpc');
    const deviceId = String(body.deviceId || '').trim() || crypto.randomUUID();
    const token = typeof body.token === 'string' ? body.token.trim() : '';
    const timezone = typeof body.timezone === 'string' ? body.timezone.trim() : 'Europe/Moscow';

    if (action === 'ping') {
      const { session, reused } = await acquireSession({ deviceId, token, timezone });
      return res.status(200).json({
        ok: true,
        connected: true,
        reused,
        endpoint: session.endpoint?.host || 'ws-api.oneme.ru',
        authenticated: session.authenticated,
        loginPayload: !reused && session.authenticated ? session.loginPayload : undefined,
        pushes: session.drainPushes()
      });
    }

    if (action === 'poll') {
      const key = poolKeyFor(deviceId, token);
      const existing = sessionPool.get(key);
      if (existing && existing.isOpen) {
        existing.lastActivityMs = Date.now();
        // Keep warm connection alive on MAX side
        try { await existing.sendReq(1, { interactive: true }, 4500); } catch { /* noop */ }
        return res.status(200).json({
          ok: true,
          connected: true,
          reused: true,
          pushes: existing.drainPushes()
        });
      }
      if (!token) {
        return res.status(200).json({ ok: true, connected: false, reused: false, pushes: [] });
      }
      // Cold-start recovery: reconnect and return fresh chats delta so real-time never stalls
      const { session } = await acquireSession({ deviceId, token, timezone });
      return res.status(200).json({
        ok: true,
        connected: true,
        reused: false,
        loginPayload: session.loginPayload,
        pushes: session.drainPushes()
      });
    }

    if (action === 'upload') {
      const uploadUrl = String(body.uploadUrl || '');
      const fieldName = String(body.fieldName || 'data').replace(/[^a-zA-Z0-9_-]/g, '') || 'data';
      const filename = String(body.filename || 'upload.bin').slice(0, 120);
      const mimeType = String(body.mimeType || 'application/octet-stream').slice(0, 100);
      const base64Data = String(body.base64Data || '');
      if (!isAllowedUploadUrl(uploadUrl) || !base64Data) {
        return res.status(400).json({ error: 'Invalid upload request' });
      }
      const bytes = Buffer.from(base64Data, 'base64');
      const form = new FormData();
      form.append(fieldName, new Blob([bytes], { type: mimeType }), filename);

      const upRes = await fetch(uploadUrl, {
        method: 'POST',
        headers: {
          Origin: MAX_ORIGIN,
          'User-Agent': MAX_WEB_USER_AGENT
        },
        body: form
      });
      const text = await upRes.text();
      let json = null;
      try { json = JSON.parse(text); } catch { /* noop */ }
      if (!upRes.ok) {
        return res.status(502).json({ error: `MAX upload failed (${upRes.status})`, raw: text.slice(0, 300) });
      }
      return res.status(200).json({ ok: true, data: json ?? { raw: text } });
    }

    if (action === 'rpc') {
      const opcode = Number(body.opcode);
      const payload = body.payload && typeof body.payload === 'object' ? body.payload : {};
      const timeoutMs = Math.min(20_000, Math.max(3000, Number(body.timeoutMs) || 12_000));
      if (!Number.isInteger(opcode) || opcode < 1 || opcode > 1000) {
        return res.status(400).json({ error: 'Invalid opcode' });
      }

      // Opcode 19 (LOGIN) runs authentication on a fresh or existing guest session
      if (opcode === 19) {
        const loginToken = String(payload.token || token || '').trim();
        if (!loginToken) return res.status(400).json({ error: 'Missing login token' });
        const { session } = await acquireSession({ deviceId, token: loginToken, timezone, forceNew: true });
        return res.status(200).json({
          ok: true,
          payload: session.loginPayload || {},
          pushes: session.drainPushes()
        });
      }

      const authOpcodes = new Set([17, 18, 23, 115, 288, 289, 291]);
      const effectiveToken = authOpcodes.has(opcode) ? '' : token;

      let attempt = 0;
      let lastErr = null;
      while (attempt < 2) {
        attempt++;
        const { session, key } = await acquireSession({
          deviceId,
          token: effectiveToken,
          timezone,
          forceNew: attempt > 1
        });
        try {
          const responsePayload = await session.sendReq(opcode, payload, timeoutMs);
          return res.status(200).json({
            ok: true,
            payload: responsePayload,
            pushes: session.drainPushes()
          });
        } catch (err) {
          lastErr = err;
          // Retry once on dropped socket, not on MAX logical errors
          const msg = String(err?.message || '');
          const isSocketDrop = !session.isOpen || msg.includes('закрыто') || msg.includes('не открыто');
          if (isSocketDrop && attempt < 2) {
            try { session.close(); } catch { /* noop */ }
            sessionPool.delete(key);
            continue;
          }
          break;
        }
      }
      return res.status(502).json({ error: lastErr?.message || 'Ошибка MAX RPC' });
    }

    return res.status(400).json({ error: 'Unknown action' });
  } catch (err) {
    return res.status(502).json({ error: err?.message || 'Не удалось подключиться к серверу MAX' });
  }
}
