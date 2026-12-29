import crypto from 'node:crypto';
import {
  THREE_DAYS_MS,
  THREE_DAYS_SEC,
  getStorageMode,
  pruneExpiredRecords,
  storeDel,
  storeGetJson,
  storeSetJson,
  storeSetMembers,
  storeSetRemove
} from '../_store.js';
import {
  DELETED_INDEX_KEY,
  SYNC_INDEX_KEY,
  runServerSyncForAccount
} from '../_max-server-sync.js';

function isAuthorizedCron(req) {
  const secret = (process.env.CRON_SECRET || '').trim();
  if (!secret) {
    const ua = String(req.headers['user-agent'] || '').toLowerCase();
    return ua.includes('vercel-cron') || Boolean(req.headers['x-vercel-id']);
  }
  const expected = Buffer.from(`Bearer ${secret}`, 'utf8');
  const provided = Buffer.from(String(req.headers.authorization || ''), 'utf8');
  if (expected.length !== provided.length) return false;
  return crypto.timingSafeEqual(expected, provided);
}

export default async function handler(req, res) {
  if (req.method !== 'GET' && req.method !== 'POST') {
    return res.status(405).json({ ok: false, error: 'Method not allowed' });
  }
  if (!isAuthorizedCron(req)) {
    return res.status(401).json({ ok: false, error: 'Unauthorized' });
  }

  const nowMs = Date.now();
  let syncedAccounts = 0;
  let caughtTotal = 0;
  let scannedDeletedBuckets = 0;
  let prunedMessages = 0;

  try {
    // 1. Run server-side MAX snapshot & diff for registered offline accounts
    const syncDigests = await storeSetMembers(SYNC_INDEX_KEY);
    for (const digest of syncDigests.slice(0, 25)) {
      if (typeof digest !== 'string' || !/^[a-f0-9]{64}$/.test(digest)) continue;
      try {
        const result = await runServerSyncForAccount(digest);
        if (result.ok) {
          syncedAccounts++;
          caughtTotal += Number(result.caughtCount || 0);
        }
      } catch {
        // Continue syncing other accounts
      }
    }

    // 2. Purge all deleted messages older than 3 days (72h)
    const keys = await storeSetMembers(DELETED_INDEX_KEY);
    for (const key of keys) {
      if (typeof key !== 'string' || !key.startsWith('flux:deleted:acct:')) continue;
      scannedDeletedBuckets++;
      const parsed = await storeGetJson(key);
      if (!Array.isArray(parsed)) {
        await storeSetRemove(DELETED_INDEX_KEY, key);
        continue;
      }
      const active = pruneExpiredRecords(parsed, nowMs);
      const diff = parsed.length - active.length;
      if (diff > 0) prunedMessages += diff;

      if (active.length === 0) {
        await storeDel(key);
        await storeSetRemove(DELETED_INDEX_KEY, key);
      } else if (diff > 0) {
        const maxExp = active.reduce((acc, item) => Math.max(acc, Number(item.expiresAtMs) || 0), nowMs + 60_000);
        const ttlSec = Math.max(60, Math.min(THREE_DAYS_SEC, Math.ceil((maxExp - nowMs) / 1000)));
        await storeSetJson(key, active, ttlSec);
      }
    }

    return res.status(200).json({
      ok: true,
      storageMode: getStorageMode(),
      retentionDays: 3,
      ttlMs: THREE_DAYS_MS,
      syncedAccounts,
      caughtTotal,
      scannedDeletedBuckets,
      prunedMessages
    });
  } catch (err) {
    console.error('[flux/cleanup-deleted] cron error:', err?.message || err);
    return res.status(500).json({ ok: false, error: 'Cron failed' });
  }
}
