import crypto from 'node:crypto';
import fs from 'node:fs/promises';
import path from 'node:path';

export const RETENTION_DAYS = 3;
export const THREE_DAYS_MS = RETENTION_DAYS * 24 * 60 * 60 * 1000;
export const THREE_DAYS_SEC = RETENTION_DAYS * 24 * 60 * 60;

const TMP_DIR = '/tmp/flux-web-store';
const MEMORY_CACHE = new Map();

function getKvConfig() {
  const url = (process.env.KV_REST_API_URL || process.env.UPSTASH_REDIS_REST_URL || '').trim().replace(/\/+$/, '');
  const token = (process.env.KV_REST_API_TOKEN || process.env.UPSTASH_REDIS_REST_TOKEN || '').trim();
  if (!url || !token) return null;
  return { url, token };
}

export function getStorageMode() {
  return getKvConfig() ? 'vercel_kv' : 'vercel_zero_config';
}

async function kvCommand(kv, args) {
  const res = await fetch(kv.url, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${kv.token}`,
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(args)
  });
  if (!res.ok) throw new Error(`KV error (${res.status})`);
  const data = await res.json();
  if (data && typeof data.error === 'string') throw new Error(data.error);
  return data ? data.result : null;
}

function safeFilePath(key) {
  const hash = crypto.createHash('sha256').update(String(key)).digest('hex');
  return path.join(TMP_DIR, `${hash}.json`);
}

async function tmpRead(key) {
  const now = Date.now();
  const mem = MEMORY_CACHE.get(key);
  if (mem) {
    if (mem.expiresAtMs && mem.expiresAtMs <= now) {
      MEMORY_CACHE.delete(key);
    } else {
      return mem.value;
    }
  }
  try {
    const raw = await fs.readFile(safeFilePath(key), 'utf8');
    const parsed = JSON.parse(raw);
    if (parsed.expiresAtMs && parsed.expiresAtMs <= now) {
      await fs.unlink(safeFilePath(key)).catch(() => {});
      return null;
    }
    MEMORY_CACHE.set(key, parsed);
    return parsed.value;
  } catch {
    return null;
  }
}

async function tmpWrite(key, value, ttlSec) {
  const expiresAtMs = ttlSec ? Date.now() + ttlSec * 1000 : null;
  const envelope = { value, expiresAtMs };
  MEMORY_CACHE.set(key, envelope);
  try {
    await fs.mkdir(TMP_DIR, { recursive: true });
    await fs.writeFile(safeFilePath(key), JSON.stringify(envelope), 'utf8');
  } catch {
    // In-memory cache remains active even if /tmp is read-only
  }
}

async function tmpDelete(key) {
  MEMORY_CACHE.delete(key);
  try {
    await fs.unlink(safeFilePath(key));
  } catch {
    // Ignore missing file
  }
}

export async function storeGetJson(key) {
  const kv = getKvConfig();
  if (kv) {
    const raw = await kvCommand(kv, ['GET', key]);
    if (!raw || typeof raw !== 'string') return null;
    try {
      return JSON.parse(raw);
    } catch {
      return null;
    }
  }
  return tmpRead(key);
}

export async function storeSetJson(key, value, ttlSec = THREE_DAYS_SEC) {
  const kv = getKvConfig();
  const boundedTtl = Math.max(60, Math.min(30 * 24 * 60 * 60, Math.ceil(ttlSec || THREE_DAYS_SEC)));
  if (kv) {
    await kvCommand(kv, ['SET', key, JSON.stringify(value), 'EX', String(boundedTtl)]);
    return;
  }
  await tmpWrite(key, value, boundedTtl);
}

export async function storeDel(key) {
  const kv = getKvConfig();
  if (kv) {
    await kvCommand(kv, ['DEL', key]);
    return;
  }
  await tmpDelete(key);
}

export async function storeSetAdd(setKey, member) {
  const kv = getKvConfig();
  if (kv) {
    await kvCommand(kv, ['SADD', setKey, member]);
    return;
  }
  const existing = (await tmpRead(setKey)) || [];
  if (!existing.includes(member)) {
    existing.push(member);
    await tmpWrite(setKey, existing.slice(-1000), 30 * 24 * 60 * 60);
  }
}

export async function storeSetRemove(setKey, member) {
  const kv = getKvConfig();
  if (kv) {
    await kvCommand(kv, ['SREM', setKey, member]);
    return;
  }
  const existing = (await tmpRead(setKey)) || [];
  const next = existing.filter((x) => x !== member);
  await tmpWrite(setKey, next, 30 * 24 * 60 * 60);
}

export async function storeSetMembers(setKey) {
  const kv = getKvConfig();
  if (kv) {
    const res = await kvCommand(kv, ['SMEMBERS', setKey]);
    return Array.isArray(res) ? res : [];
  }
  const existing = await tmpRead(setKey);
  return Array.isArray(existing) ? existing : [];
}

export function applySafeCors(req, res, methods = 'GET, POST, PUT, DELETE, OPTIONS') {
  const origin = req.headers.origin;
  const host = req.headers['x-forwarded-host'] || req.headers.host || '';
  const allowedOrigin = (process.env.ALLOWED_ORIGIN || '').trim();
  if (origin) {
    try {
      const parsed = new URL(origin);
      if ((host && parsed.host === host) || (allowedOrigin && origin === allowedOrigin)) {
        res.setHeader('Access-Control-Allow-Origin', origin);
        res.setHeader('Vary', 'Origin');
      }
    } catch {
      // Ignore malformed origin
    }
  }
  res.setHeader('Access-Control-Allow-Methods', methods);
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-Flux-Sync-Key, X-Requested-With');
  res.setHeader('Cache-Control', 'no-store');
}

export function deriveAccountDigest(rawSyncKey, namespace = 'flux-pwa-v2') {
  if (typeof rawSyncKey !== 'string') return null;
  const cleaned = rawSyncKey.trim().toLowerCase();
  if (!/^[a-f0-9]{64}$/.test(cleaned)) return null;
  const pepper = process.env.FLUX_SYNC_PEPPER || process.env.VERCEL_PROJECT_ID || 'flux-zero-config-pepper-v2';
  return crypto.createHash('sha256').update(`${namespace}:${pepper}:${cleaned}`).digest('hex');
}

function deriveEncryptionKey() {
  const seed = process.env.FLUX_SERVER_KEY
    || process.env.FLUX_SYNC_PEPPER
    || `${process.env.VERCEL_PROJECT_ID || 'flux'}:${process.env.VERCEL_ENV || 'prod'}:flux-token-key-v2`;
  return crypto.createHash('sha256').update(seed).digest();
}

export function encryptSecret(plaintext) {
  const key = deriveEncryptionKey();
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const enc = Buffer.concat([cipher.update(String(plaintext), 'utf8'), cipher.final()]);
  const tag = cipher.getAuthTag();
  return `${iv.toString('base64')}.${tag.toString('base64')}.${enc.toString('base64')}`;
}

export function decryptSecret(blob) {
  if (typeof blob !== 'string') return null;
  const parts = blob.split('.');
  if (parts.length !== 3) return null;
  try {
    const key = deriveEncryptionKey();
    const iv = Buffer.from(parts[0], 'base64');
    const tag = Buffer.from(parts[1], 'base64');
    const enc = Buffer.from(parts[2], 'base64');
    const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
    decipher.setAuthTag(tag);
    return Buffer.concat([decipher.update(enc), decipher.final()]).toString('utf8');
  } catch {
    return null;
  }
}

export function sanitizeString(val, maxLen) {
  if (typeof val !== 'string') return '';
  return val.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, '').slice(0, maxLen);
}

export function sanitizeDeletedRecord(item, nowMs = Date.now()) {
  if (!item || typeof item !== 'object') return null;
  const id = String(item.id ?? '').trim();
  const chatId = String(item.chatId ?? '').trim();
  if (!/^-?\d{1,24}$/.test(id) || !/^-?\d{1,24}$/.test(chatId)) return null;

  const timestampMsRaw = Number(item.timestampMs);
  const deletedAtMsRaw = Number(item.deletedAtMs);
  const timestampMs = Number.isFinite(timestampMsRaw) && timestampMsRaw > 0 ? Math.floor(timestampMsRaw) : nowMs;
  const deletedAtMs = Number.isFinite(deletedAtMsRaw) && deletedAtMsRaw > 0 ? Math.floor(deletedAtMsRaw) : nowMs;

  const referenceMs = Math.min(timestampMs, nowMs);
  const expiresAtMs = referenceMs + THREE_DAYS_MS;
  if (expiresAtMs <= nowMs) return null;

  return {
    id,
    chatId,
    chatTitle: sanitizeString(item.chatTitle || 'Чат', 140),
    senderName: sanitizeString(item.senderName || 'Собеседник', 120),
    text: sanitizeString(item.text || '', 4000),
    mediaLabel: sanitizeString(item.mediaLabel || '', 160),
    timestampMs,
    deletedAtMs,
    expiresAtMs,
    caughtBy: item.caughtBy === 'server' ? 'server' : 'client'
  };
}

export function pruneExpiredRecords(records, nowMs = Date.now(), maxItems = 500) {
  const active = [];
  for (const r of (Array.isArray(records) ? records : [])) {
    if (!r || typeof r !== 'object') continue;
    const exp = Number(r.expiresAtMs) || ((Number(r.timestampMs) || 0) + THREE_DAYS_MS);
    if (exp > nowMs) {
      active.push({ ...r, expiresAtMs: exp });
    }
  }
  active.sort((a, b) => (b.deletedAtMs || b.timestampMs || 0) - (a.deletedAtMs || a.timestampMs || 0));
  return active.slice(0, maxItems);
}
