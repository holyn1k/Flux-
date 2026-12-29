const DB_NAME = 'flux_pwa_deleted_v2';
const DB_VERSION = 2;
const STORE_DELETED = 'deleted_messages';
const STORE_EDITS = 'edit_history';
export const RETENTION_DAYS = 3;
export const THREE_DAYS_MS = RETENTION_DAYS * 24 * 60 * 60 * 1000;

function openDb() {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB unavailable'));
      return;
    }
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_DELETED)) {
        const store = db.createObjectStore(STORE_DELETED, { keyPath: 'compositeKey' });
        store.createIndex('chatId', 'chatId', { unique: false });
        store.createIndex('expiresAtMs', 'expiresAtMs', { unique: false });
      }
      if (!db.objectStoreNames.contains(STORE_EDITS)) {
        const eStore = db.createObjectStore(STORE_EDITS, { keyPath: 'compositeKey' });
        eStore.createIndex('chatId', 'chatId', { unique: false });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error || new Error('IndexedDB error'));
  });
}

export async function deriveSyncKey(userId, sessionToken) {
  const raw = `flux-deleted-sync-v2:${String(userId || '0')}:${String(sessionToken || '').slice(0, 24)}`;
  const bytes = new TextEncoder().encode(raw);
  const hashBuf = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(hashBuf))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function computeExpiryMs(timestampMs, nowMs = Date.now()) {
  const msgMs = Number(timestampMs) > 0 ? Number(timestampMs) : nowMs;
  return Math.min(msgMs, nowMs) + THREE_DAYS_MS;
}

export function formatRemainingTtl(expiresAtMs, nowMs = Date.now()) {
  const diff = Math.max(0, Number(expiresAtMs) - nowMs);
  if (diff <= 0) return 'истекло';
  const totalMinutes = Math.floor(diff / 60_000);
  const days = Math.floor(totalMinutes / (60 * 24));
  const hours = Math.floor((totalMinutes % (60 * 24)) / 60);
  const mins = totalMinutes % 60;
  if (days > 0) return `осталось ${days} дн. ${hours} ч.`;
  if (hours > 0) return `осталось ${hours} ч. ${mins} мин.`;
  return `осталось ${Math.max(1, mins)} мин.`;
}

export class DeletedMessagesManager {
  constructor() {
    this.syncKey = null;
    this.storageMode = 'vercel_zero_config';
    this.serverSyncEnabled = false;
    this.lastSyncAtMs = 0;
    this.records = [];
    this.editsByKey = new Map();
    this.listeners = new Set();
    this.pruneTimer = null;
  }

  subscribe(fn) {
    this.listeners.add(fn);
    return () => this.listeners.delete(fn);
  }

  emit() {
    const snapshot = {
      records: this.records.slice(),
      storageMode: this.storageMode,
      serverSyncEnabled: this.serverSyncEnabled,
      lastSyncAtMs: this.lastSyncAtMs,
      retentionDays: RETENTION_DAYS
    };
    for (const fn of this.listeners) {
      try { fn(snapshot); } catch { /* noop */ }
    }
  }

  async init(userId, sessionToken, { autoServerSync = true, deviceId = '' } = {}) {
    this.syncKey = userId && sessionToken ? await deriveSyncKey(userId, sessionToken) : null;
    await this.loadLocalAndPrune();
    await this.loadEdits();

    if (this.syncKey) {
      if (autoServerSync && sessionToken) {
        await this.registerServerSync(sessionToken, deviceId).catch(() => {});
      }
      await this.syncWithCloud();
    }

    if (this.pruneTimer) clearInterval(this.pruneTimer);
    this.pruneTimer = setInterval(() => {
      this.loadLocalAndPrune().catch(() => {});
    }, 15 * 60 * 1000);
  }

  async registerServerSync(sessionToken, deviceId = '') {
    if (!this.syncKey || !sessionToken) return { ok: false };
    const res = await fetch('/api/server-sync', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Flux-Sync-Key': this.syncKey,
        'X-Requested-With': 'flux-pwa'
      },
      body: JSON.stringify({ sessionToken, deviceId })
    });
    if (!res.ok) return { ok: false };
    const data = await res.json();
    this.serverSyncEnabled = Boolean(data.enabled);
    if (data.storageMode) this.storageMode = data.storageMode;
    this.lastSyncAtMs = Date.now();
    this.emit();
    return data;
  }

  async triggerServerSyncNow() {
    if (!this.syncKey) return { ok: false };
    try {
      const res = await fetch('/api/server-sync', {
        method: 'PUT',
        headers: {
          'X-Flux-Sync-Key': this.syncKey,
          'X-Requested-With': 'flux-pwa'
        }
      });
      const data = await res.json();
      if (data.storageMode) this.storageMode = data.storageMode;
      await this.syncWithCloud();
      return data;
    } catch {
      return { ok: false };
    }
  }

  async disableServerSync() {
    if (!this.syncKey) return;
    await fetch('/api/server-sync', {
      method: 'DELETE',
      headers: { 'X-Flux-Sync-Key': this.syncKey, 'X-Requested-With': 'flux-pwa' }
    }).catch(() => {});
    this.serverSyncEnabled = false;
    this.emit();
  }

  async loadLocalAndPrune() {
    const now = Date.now();
    try {
      const db = await openDb();
      const tx = db.transaction(STORE_DELETED, 'readwrite');
      const store = tx.objectStore(STORE_DELETED);
      const all = await new Promise((resolve, reject) => {
        const r = store.getAll();
        r.onsuccess = () => resolve(Array.isArray(r.result) ? r.result : []);
        r.onerror = () => reject(r.error);
      });

      const active = [];
      for (const item of all) {
        const exp = Number(item.expiresAtMs) || computeExpiryMs(item.timestampMs, now);
        if (exp <= now) {
          store.delete(item.compositeKey);
        } else {
          active.push({ ...item, expiresAtMs: exp });
        }
      }
      await new Promise((resolve) => { tx.oncomplete = resolve; tx.onerror = resolve; });
      active.sort((a, b) => (b.deletedAtMs || b.timestampMs || 0) - (a.deletedAtMs || a.timestampMs || 0));
      this.records = active;
      this.emit();
      return active;
    } catch {
      this.records = this.records.filter((r) => Number(r.expiresAtMs) > now);
      this.emit();
      return this.records;
    }
  }

  async saveDeletedMessages(items) {
    const now = Date.now();
    const eligible = [];
    for (const raw of items) {
      if (!raw || raw.id == null || raw.chatId == null) continue;
      const timestampMs = Number(raw.timestampMs) > 0 ? Math.floor(Number(raw.timestampMs)) : now;
      const deletedAtMs = Number(raw.deletedAtMs) > 0 ? Math.floor(Number(raw.deletedAtMs)) : now;
      const expiresAtMs = computeExpiryMs(timestampMs, now);
      if (expiresAtMs <= now) continue;
      eligible.push({
        compositeKey: `${String(raw.chatId)}:${String(raw.id)}`,
        id: String(raw.id),
        chatId: String(raw.chatId),
        chatTitle: String(raw.chatTitle || 'Чат').slice(0, 140),
        senderName: String(raw.senderName || 'Собеседник').slice(0, 120),
        text: String(raw.text || '').slice(0, 4000),
        mediaLabel: String(raw.mediaLabel || '').slice(0, 160),
        timestampMs,
        deletedAtMs,
        expiresAtMs,
        caughtBy: raw.caughtBy === 'server' ? 'server' : 'client'
      });
    }
    if (!eligible.length) return [];

    await this.upsertLocal(eligible);
    await this.loadLocalAndPrune();
    if (this.syncKey) {
      this.pushToCloud(eligible).catch(() => {});
    }
    return eligible;
  }

  async upsertLocal(records) {
    try {
      const db = await openDb();
      const tx = db.transaction(STORE_DELETED, 'readwrite');
      const store = tx.objectStore(STORE_DELETED);
      for (const rec of records) {
        store.put({ ...rec, compositeKey: rec.compositeKey || `${String(rec.chatId)}:${String(rec.id)}` });
      }
      await new Promise((resolve) => { tx.oncomplete = resolve; tx.onerror = resolve; });
    } catch { /* noop */ }
  }

  async pushToCloud(records) {
    if (!this.syncKey || !records.length) return;
    const res = await fetch('/api/deleted-messages', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Flux-Sync-Key': this.syncKey,
        'X-Requested-With': 'flux-pwa'
      },
      body: JSON.stringify({ messages: records })
    });
    if (!res.ok) return;
    const data = await res.json();
    if (data?.storageMode) this.storageMode = data.storageMode;
    if (Array.isArray(data?.messages) && data.messages.length > 0) {
      await this.upsertLocal(data.messages);
      await this.loadLocalAndPrune();
    }
    this.lastSyncAtMs = Date.now();
    this.emit();
  }

  async syncWithCloud() {
    if (!this.syncKey) {
      await this.loadLocalAndPrune();
      return { ok: false };
    }
    try {
      const res = await fetch('/api/deleted-messages', {
        method: 'GET',
        headers: { 'X-Flux-Sync-Key': this.syncKey, 'X-Requested-With': 'flux-pwa' }
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data = await res.json();
      if (data?.storageMode) this.storageMode = data.storageMode;
      const cloudList = Array.isArray(data.messages) ? data.messages : [];
      if (cloudList.length > 0) await this.upsertLocal(cloudList);
      const localActive = await this.loadLocalAndPrune();
      if (localActive.length > 0) {
        const cloudKeys = new Set(cloudList.map((m) => `${m.chatId}:${m.id}`));
        const missing = localActive.filter((m) => !cloudKeys.has(`${m.chatId}:${m.id}`)).slice(0, 60);
        if (missing.length > 0) await this.pushToCloud(missing);
      }
      this.lastSyncAtMs = Date.now();
      this.emit();
      return { ok: true, storageMode: this.storageMode };
    } catch {
      await this.loadLocalAndPrune();
      return { ok: false };
    }
  }

  async removeOne(chatId, msgId) {
    const key = `${String(chatId)}:${String(msgId)}`;
    try {
      const db = await openDb();
      const tx = db.transaction(STORE_DELETED, 'readwrite');
      tx.objectStore(STORE_DELETED).delete(key);
      await new Promise((resolve) => { tx.oncomplete = resolve; tx.onerror = resolve; });
    } catch { /* noop */ }
    await this.loadLocalAndPrune();
    if (this.syncKey) {
      fetch(`/api/deleted-messages?chatId=${encodeURIComponent(String(chatId))}&id=${encodeURIComponent(String(msgId))}`, {
        method: 'DELETE',
        headers: { 'X-Flux-Sync-Key': this.syncKey, 'X-Requested-With': 'flux-pwa' }
      }).catch(() => {});
    }
  }

  getForChat(chatId) {
    const target = String(chatId);
    const now = Date.now();
    return this.records.filter((r) => String(r.chatId) === target && Number(r.expiresAtMs) > now);
  }

  // ---- Edit History (3-day local retention) ----
  async loadEdits() {
    try {
      const db = await openDb();
      const tx = db.transaction(STORE_EDITS, 'readonly');
      const all = await new Promise((resolve) => {
        const r = tx.objectStore(STORE_EDITS).getAll();
        r.onsuccess = () => resolve(Array.isArray(r.result) ? r.result : []);
        r.onerror = () => resolve([]);
      });
      this.editsByKey.clear();
      for (const rec of all) {
        this.editsByKey.set(rec.compositeKey, rec.versions || []);
      }
    } catch { /* noop */ }
  }

  async recordEditVersion(chatId, msgId, oldText) {
    if (!oldText) return;
    const compositeKey = `${String(chatId)}:${String(msgId)}`;
    const list = this.editsByKey.get(compositeKey) || [];
    if (list.length > 0 && list[list.length - 1].text === oldText) return;
    const next = [...list, { text: String(oldText).slice(0, 4000), editedAtMs: Date.now() }].slice(-12);
    this.editsByKey.set(compositeKey, next);
    try {
      const db = await openDb();
      const tx = db.transaction(STORE_EDITS, 'readwrite');
      tx.objectStore(STORE_EDITS).put({ compositeKey, chatId: String(chatId), versions: next });
    } catch { /* noop */ }
  }

  getEditHistory(chatId, msgId) {
    return this.editsByKey.get(`${String(chatId)}:${String(msgId)}`) || [];
  }
}
