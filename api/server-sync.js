import {
  applySafeCors,
  deriveAccountDigest,
  encryptSecret,
  getStorageMode,
  storeDel,
  storeGetJson,
  storeSetAdd,
  storeSetJson,
  storeSetRemove
} from './_store.js';
import {
  SYNC_INDEX_KEY,
  runServerSyncForAccount,
  snapshotKeyFor,
  syncSessionKeyFor
} from './_max-server-sync.js';

export default async function handler(req, res) {
  applySafeCors(req, res, 'GET, POST, PUT, DELETE, OPTIONS');

  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  const digest = deriveAccountDigest(req.headers['x-flux-sync-key'], 'flux-pwa-v2');
  if (!digest) {
    return res.status(401).json({ ok: false, error: 'Missing or invalid sync key' });
  }

  try {
    if (req.method === 'GET') {
      const sessionDoc = await storeGetJson(syncSessionKeyFor(digest));
      return res.status(200).json({
        ok: true,
        enabled: Boolean(sessionDoc?.encToken),
        storageMode: getStorageMode(),
        lastSyncedAtMs: sessionDoc?.lastSyncedAtMs || 0,
        lastCaughtCount: sessionDoc?.lastCaughtCount || 0,
        retentionDays: 3
      });
    }

    if (req.method === 'POST') {
      const body = typeof req.body === 'string' ? JSON.parse(req.body || '{}') : (req.body || {});
      const token = typeof body.sessionToken === 'string' ? body.sessionToken.trim() : '';
      const deviceId = typeof body.deviceId === 'string' ? body.deviceId.trim().slice(0, 64) : '';
      if (token.length < 16 || token.length > 4096) {
        return res.status(400).json({ ok: false, error: 'Invalid MAX session token' });
      }

      await storeSetJson(syncSessionKeyFor(digest), {
        encToken: encryptSecret(token),
        deviceId,
        registeredAtMs: Date.now(),
        lastSyncedAtMs: 0,
        lastCaughtCount: 0
      }, 14 * 24 * 60 * 60);
      await storeSetAdd(SYNC_INDEX_KEY, digest);

      // Run initial server-side snapshot immediately so deleted messages are protected right away
      let syncResult = null;
      try {
        syncResult = await runServerSyncForAccount(digest);
      } catch (syncErr) {
        syncResult = { ok: false, reason: syncErr?.message || 'initial_sync_deferred' };
      }

      return res.status(200).json({
        ok: true,
        enabled: true,
        storageMode: getStorageMode(),
        retentionDays: 3,
        sync: syncResult
      });
    }

    if (req.method === 'PUT') {
      const result = await runServerSyncForAccount(digest);
      return res.status(200).json({
        ok: result.ok,
        storageMode: getStorageMode(),
        retentionDays: 3,
        ...result
      });
    }

    if (req.method === 'DELETE') {
      await storeDel(syncSessionKeyFor(digest));
      await storeDel(snapshotKeyFor(digest));
      await storeSetRemove(SYNC_INDEX_KEY, digest);
      return res.status(200).json({ ok: true, enabled: false });
    }

    return res.status(405).json({ ok: false, error: 'Method not allowed' });
  } catch (err) {
    console.error('[flux/server-sync] error:', err?.message || err);
    return res.status(502).json({ ok: false, error: 'Server sync temporarily unavailable' });
  }
}
