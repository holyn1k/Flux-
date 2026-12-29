import {
  THREE_DAYS_MS,
  THREE_DAYS_SEC,
  applySafeCors,
  deriveAccountDigest,
  getStorageMode,
  pruneExpiredRecords,
  sanitizeDeletedRecord,
  storeDel,
  storeGetJson,
  storeSetAdd,
  storeSetJson,
  storeSetRemove
} from './_store.js';
import { DELETED_INDEX_KEY, deletedKeyFor } from './_max-server-sync.js';

const MAX_BATCH_UPSERT = 60;

async function readRecords(storageKey, nowMs) {
  const raw = await storeGetJson(storageKey);
  const parsed = Array.isArray(raw) ? raw : [];
  const active = pruneExpiredRecords(parsed, nowMs);
  return { records: active, expiredCount: Math.max(0, parsed.length - active.length) };
}

async function writeRecords(storageKey, records, nowMs) {
  const active = pruneExpiredRecords(records, nowMs);
  if (active.length === 0) {
    await storeDel(storageKey);
    await storeSetRemove(DELETED_INDEX_KEY, storageKey);
    return [];
  }
  const maxExpiryMs = active.reduce((acc, item) => Math.max(acc, Number(item.expiresAtMs) || 0), nowMs + 60_000);
  const ttlSec = Math.max(60, Math.min(THREE_DAYS_SEC, Math.ceil((maxExpiryMs - nowMs) / 1000)));
  await storeSetJson(storageKey, active, ttlSec);
  await storeSetAdd(DELETED_INDEX_KEY, storageKey);
  return active;
}

export default async function handler(req, res) {
  applySafeCors(req, res, 'GET, POST, DELETE, OPTIONS');

  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  const digest = deriveAccountDigest(req.headers['x-flux-sync-key'], 'flux-pwa-v2');
  if (!digest) {
    return res.status(401).json({ ok: false, error: 'Missing or invalid sync key', retentionDays: 3 });
  }

  const storageKey = deletedKeyFor(digest);
  const storageMode = getStorageMode();
  const nowMs = Date.now();

  try {
    if (req.method === 'GET') {
      const { records, expiredCount } = await readRecords(storageKey, nowMs);
      if (expiredCount > 0) {
        await writeRecords(storageKey, records, nowMs);
      }
      return res.status(200).json({
        ok: true,
        storageMode,
        retentionDays: 3,
        ttlMs: THREE_DAYS_MS,
        prunedExpired: expiredCount,
        messages: records
      });
    }

    if (req.method === 'POST') {
      const body = typeof req.body === 'string' ? JSON.parse(req.body || '{}') : (req.body || {});
      const incoming = Array.isArray(body.messages) ? body.messages : (body.message ? [body.message] : []);
      if (incoming.length === 0) {
        return res.status(400).json({ ok: false, error: 'messages array is required' });
      }
      if (incoming.length > MAX_BATCH_UPSERT) {
        return res.status(413).json({ ok: false, error: `Maximum ${MAX_BATCH_UPSERT} messages per batch` });
      }

      const { records: existing } = await readRecords(storageKey, nowMs);
      const byKey = new Map(existing.map((item) => [`${item.chatId}:${item.id}`, item]));

      let accepted = 0;
      let skippedTooOld = 0;
      for (const rawItem of incoming) {
        const clean = sanitizeDeletedRecord(rawItem, nowMs);
        if (!clean) {
          skippedTooOld++;
          continue;
        }
        const composite = `${clean.chatId}:${clean.id}`;
        const prev = byKey.get(composite);
        byKey.set(composite, prev ? {
          ...prev,
          ...clean,
          text: clean.text || prev.text,
          chatTitle: clean.chatTitle || prev.chatTitle,
          senderName: clean.senderName || prev.senderName,
          expiresAtMs: Math.min(prev.expiresAtMs || clean.expiresAtMs, clean.expiresAtMs)
        } : clean);
        accepted++;
      }

      const saved = await writeRecords(storageKey, Array.from(byKey.values()), nowMs);
      return res.status(200).json({
        ok: true,
        storageMode,
        retentionDays: 3,
        accepted,
        skippedTooOld,
        messages: saved
      });
    }

    if (req.method === 'DELETE') {
      const targetId = typeof req.query?.id === 'string' ? req.query.id.trim() : '';
      const targetChatId = typeof req.query?.chatId === 'string' ? req.query.chatId.trim() : '';
      if (!targetId) {
        await storeDel(storageKey);
        await storeSetRemove(DELETED_INDEX_KEY, storageKey);
        return res.status(200).json({ ok: true, storageMode, cleared: true, messages: [] });
      }
      const { records } = await readRecords(storageKey, nowMs);
      const filtered = records.filter((item) => !(item.id === targetId && (!targetChatId || item.chatId === targetChatId)));
      const saved = await writeRecords(storageKey, filtered, nowMs);
      return res.status(200).json({ ok: true, storageMode, messages: saved });
    }

    return res.status(405).json({ ok: false, error: 'Method not allowed' });
  } catch (err) {
    console.error('[flux/deleted-messages] error:', err?.message || err);
    return res.status(502).json({ ok: false, error: 'Storage sync unavailable', storageMode: 'indexeddb_fallback' });
  }
}
