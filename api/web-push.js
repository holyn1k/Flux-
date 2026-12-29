import {
  applySafeCors,
  deriveAccountDigest,
  getStorageMode,
  storeDel,
  storeSetJson
} from './_store.js';

const SUB_TTL_SEC = 30 * 24 * 60 * 60;

function isValidPushEndpoint(endpoint) {
  if (typeof endpoint !== 'string' || endpoint.length < 16 || endpoint.length > 2048) return false;
  try {
    const parsed = new URL(endpoint);
    if (parsed.protocol !== 'https:') return false;
    const h = parsed.hostname.toLowerCase();
    if (h === 'localhost' || h === '127.0.0.1' || h === '::1' || h.startsWith('10.') || h.startsWith('192.168.') || h.startsWith('169.254.')) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}

export default async function handler(req, res) {
  applySafeCors(req, res, 'GET, POST, DELETE, OPTIONS');

  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  const vapidPublicKey = (process.env.VAPID_PUBLIC_KEY || '').trim();
  if (req.method === 'GET') {
    return res.status(200).json({
      ok: true,
      storageMode: getStorageMode(),
      webPushReady: Boolean(vapidPublicKey),
      vapidPublicKey: vapidPublicKey || null
    });
  }

  const digest = deriveAccountDigest(req.headers['x-flux-sync-key'], 'flux-pwa-push-v2');
  if (!digest) {
    return res.status(401).json({ ok: false, error: 'Missing or invalid sync key' });
  }
  const pushKey = `flux:webpush:acct:${digest}`;

  try {
    if (req.method === 'POST') {
      const body = typeof req.body === 'string' ? JSON.parse(req.body || '{}') : (req.body || {});
      const sub = body.subscription;
      if (!sub || !isValidPushEndpoint(sub.endpoint) || typeof sub.keys?.p256dh !== 'string' || typeof sub.keys?.auth !== 'string') {
        return res.status(400).json({ ok: false, error: 'Invalid push subscription' });
      }
      await storeSetJson(pushKey, {
        endpoint: sub.endpoint,
        keys: {
          p256dh: sub.keys.p256dh.slice(0, 256),
          auth: sub.keys.auth.slice(0, 128)
        },
        platform: String(body.platform || 'web').slice(0, 40),
        updatedAtMs: Date.now()
      }, SUB_TTL_SEC);
      return res.status(200).json({ ok: true, stored: true });
    }

    if (req.method === 'DELETE') {
      await storeDel(pushKey);
      return res.status(200).json({ ok: true, removed: true });
    }

    return res.status(405).json({ ok: false, error: 'Method not allowed' });
  } catch (err) {
    console.error('[flux/web-push] error:', err?.message || err);
    return res.status(502).json({ ok: false, error: 'Push storage unavailable' });
  }
}
