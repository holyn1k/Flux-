import { openMaxServerSession } from './_max-raw-ws.js';
import {
  THREE_DAYS_MS,
  THREE_DAYS_SEC,
  decryptSecret,
  pruneExpiredRecords,
  sanitizeDeletedRecord,
  storeDel,
  storeGetJson,
  storeSetAdd,
  storeSetJson,
  storeSetRemove
} from './_store.js';

export const DELETED_INDEX_KEY = 'flux:deleted:accounts';
export const SYNC_INDEX_KEY = 'flux:serversync:accounts';

export function deletedKeyFor(digest) {
  return `flux:deleted:acct:${digest}`;
}

export function syncSessionKeyFor(digest) {
  return `flux:serversync:session:${digest}`;
}

export function snapshotKeyFor(digest) {
  return `flux:serversync:snap:${digest}`;
}

function summarizeAttach(mObj) {
  const attaches = Array.isArray(mObj?.attaches) ? mObj.attaches : [];
  if (!attaches.length) return '';
  const first = attaches[0] || {};
  const t = String(first._type || first.type || '').toUpperCase();
  if (t.includes('PHOTO') || t.includes('IMAGE')) return 'Фото';
  if (t.includes('VIDEO')) return 'Видео';
  if (t.includes('AUDIO') || t.includes('VOICE')) return 'Голосовое';
  if (t.includes('STICKER')) return 'Стикер';
  if (t.includes('FILE')) return String(first.name || 'Файл');
  return 'Вложение';
}

function extractUserName(u) {
  if (!u || typeof u !== 'object') return '';
  if (Array.isArray(u.names) && u.names.length > 0) {
    const n = u.names[0];
    const full = [n.firstName || n.name || '', n.lastName || ''].filter(Boolean).join(' ').trim();
    if (full) return full;
  }
  return [u.firstName || '', u.lastName || ''].filter(Boolean).join(' ').trim() || u.name || '';
}

async function openMaxSession(token, deviceId) {
  const session = await openMaxServerSession({
    deviceId,
    token,
    interactive: false
  });
  return {
    sendReq: (op, payload, timeoutMs) => session.sendReq(op, payload, timeoutMs),
    close: () => session.close(),
    loginPayload: session.loginPayload || {}
  };
}

/**
 * Runs a server-side MAX snapshot & diff for one account.
 * Even if the user's iPhone was completely turned off, any message seen in a previous
 * server snapshot (< 3 days old) that disappeared or became REMOVED/DELETED on MAX
 * is caught and persisted to the 3-day deleted messages store.
 */
export async function runServerSyncForAccount(digest) {
  const nowMs = Date.now();
  const sessionDoc = await storeGetJson(syncSessionKeyFor(digest));
  if (!sessionDoc || !sessionDoc.encToken) {
    return { ok: false, reason: 'not_registered', caughtCount: 0 };
  }

  const token = decryptSecret(sessionDoc.encToken);
  if (!token) {
    return { ok: false, reason: 'token_decrypt_failed', caughtCount: 0 };
  }

  const conn = await openMaxSession(token, sessionDoc.deviceId);
  try {
    const login = conn.loginPayload || {};
    const myId = String(login?.profile?.contact?.id || login?.profile?.id || '');
    const usersById = new Map();
    if (Array.isArray(login.contacts)) {
      for (const u of login.contacts) {
        const uid = String(u?.id ?? '');
        if (uid) usersById.set(uid, extractUserName(u) || `Пользователь ${uid}`);
      }
    }

    const prevSnap = (await storeGetJson(snapshotKeyFor(digest))) || { chats: {} };
    const nextSnap = { updatedAtMs: nowMs, chats: {} };
    const newlyCaught = [];
    const cutoffMs = nowMs - THREE_DAYS_MS;

    const chats = Array.isArray(login.chats) ? login.chats.slice(0, 14) : [];
    for (const cObj of chats) {
      const chatId = String(cObj?.id ?? '');
      if (!chatId) continue;

      let chatTitle = String(cObj.title || '').trim();
      if (!chatTitle && cObj.participants && typeof cObj.participants === 'object') {
        const peerId = Object.keys(cObj.participants).find((pid) => pid !== myId);
        if (peerId && usersById.has(peerId)) chatTitle = usersById.get(peerId);
      }
      if (!chatTitle) chatTitle = chatId === '0' ? 'Избранное' : `Чат #${chatId}`;

      let histMessages = [];
      try {
        const hist = await conn.sendReq(49, {
          chatId: Number(chatId),
          from: nowMs,
          forward: 0,
          backward: 30,
          getMessages: true
        }, 5500);
        if (Array.isArray(hist?.messages)) histMessages = hist.messages;
      } catch {
        if (cObj.lastMessage) histMessages = [cObj.lastMessage];
      }

      const currentLiveById = new Map();
      let oldestReturnedMs = nowMs;

      for (const mObj of histMessages) {
        const mid = String(mObj?.id ?? '');
        if (!mid) continue;
        const tsMs = Number(mObj.time || nowMs);
        if (tsMs < oldestReturnedMs) oldestReturnedMs = tsMs;
        const status = String(mObj.status || '').toUpperCase();
        const senderId = String(mObj.sender ?? '');
        const senderName = senderId === myId ? 'Вы' : (usersById.get(senderId) || 'Собеседник');

        if (status === 'REMOVED' || status === 'DELETED') {
          const prevKnown = prevSnap.chats?.[chatId]?.[mid];
          if (prevKnown && prevKnown.timestampMs > cutoffMs) {
            newlyCaught.push({
              ...prevKnown,
              deletedAtMs: nowMs,
              caughtBy: 'server'
            });
          }
          continue;
        }

        if (tsMs > cutoffMs) {
          currentLiveById.set(mid, {
            id: mid,
            chatId,
            chatTitle,
            senderName,
            text: String(mObj.text || '').slice(0, 4000),
            mediaLabel: summarizeAttach(mObj),
            timestampMs: tsMs
          });
        }
      }

      // Compare previous server snapshot against fresh history window
      const prevChatMap = prevSnap.chats?.[chatId] || {};
      for (const [oldMid, oldMsg] of Object.entries(prevChatMap)) {
        if (!oldMsg || Number(oldMsg.timestampMs) <= cutoffMs) continue;
        const wasWithinFetchedWindow = Number(oldMsg.timestampMs) >= oldestReturnedMs;
        if (wasWithinFetchedWindow && !currentLiveById.has(oldMid)) {
          newlyCaught.push({
            ...oldMsg,
            deletedAtMs: nowMs,
            caughtBy: 'server'
          });
        }
      }

      const compactMap = {};
      for (const [k, v] of currentLiveById.entries()) {
        compactMap[k] = v;
      }
      nextSnap.chats[chatId] = compactMap;
    }

    await storeSetJson(snapshotKeyFor(digest), nextSnap, THREE_DAYS_SEC);

    // Merge caught deleted messages into 3-day deleted store
    const delKey = deletedKeyFor(digest);
    const existingDel = pruneExpiredRecords(await storeGetJson(delKey), nowMs);
    if (newlyCaught.length > 0) {
      const byKey = new Map(existingDel.map((m) => [`${m.chatId}:${m.id}`, m]));
      for (const item of newlyCaught) {
        const clean = sanitizeDeletedRecord(item, nowMs);
        if (clean) byKey.set(`${clean.chatId}:${clean.id}`, clean);
      }
      const merged = pruneExpiredRecords(Array.from(byKey.values()), nowMs);
      if (merged.length > 0) {
        const maxExp = merged.reduce((acc, x) => Math.max(acc, Number(x.expiresAtMs) || 0), nowMs + 60_000);
        const ttlSec = Math.max(60, Math.min(THREE_DAYS_SEC, Math.ceil((maxExp - nowMs) / 1000)));
        await storeSetJson(delKey, merged, ttlSec);
        await storeSetAdd(DELETED_INDEX_KEY, delKey);
      } else {
        await storeDel(delKey);
        await storeSetRemove(DELETED_INDEX_KEY, delKey);
      }
    }

    // Update last sync time
    await storeSetJson(syncSessionKeyFor(digest), {
      ...sessionDoc,
      lastSyncedAtMs: nowMs,
      lastCaughtCount: newlyCaught.length
    }, 14 * 24 * 60 * 60);

    return {
      ok: true,
      chatsScanned: chats.length,
      caughtCount: newlyCaught.length,
      syncedAtMs: nowMs
    };
  } finally {
    conn.close();
  }
}
