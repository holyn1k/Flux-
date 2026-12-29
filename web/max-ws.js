export const MAX_WS_ENDPOINTS = [
  'wss://ws-api.oneme.ru/websocket',
  'wss://api.oneme.ru/websocket'
];

export const OP = {
  PING: 1,
  SESSION_INIT: 6,
  PROFILE_UPDATE: 16,
  AUTH_REQUEST: 17,
  AUTH: 18,
  LOGIN: 19,
  LOGOUT: 20,
  AUTH_CONFIRM: 23,
  ASSETS_GET: 26,
  CONTACT_INFO_BATCH: 32,
  CONTACT_BLOCK: 37,
  CONTACT_UNBLOCK: 38,
  CONTACT_INFO_BY_PHONE: 46,
  CHAT_INFO: 48,
  CHAT_HISTORY: 49,
  CHAT_MARK_READ: 50,
  CHAT_MEDIA: 51,
  CHAT_DELETE: 52,
  GET_CHATS: 53,
  CHAT_CLEAR: 54,
  CHAT_UPDATE: 55,
  CHAT_JOIN: 57,
  CHAT_LEAVE: 58,
  CHAT_MEMBERS: 59,
  PUBLIC_SEARCH: 60,
  CHAT_CREATE: 63,
  MSG_SEND: 64,
  MSG_TYPING: 65,
  MSG_DELETE: 66,
  MSG_EDIT: 67,
  MSG_SEARCH: 73,
  CHAT_SUBSCRIBE: 75,
  PHOTO_UPLOAD: 80,
  VIDEO_UPLOAD: 82,
  VIDEO_PLAY_URL: 83,
  FILE_UPLOAD: 87,
  FILE_DOWNLOAD_URL: 88,
  LINK_INFO: 89,
  SESSIONS_INFO: 96,
  SESSION_CLOSE: 97,
  AUTH_LOGIN_CHECK_PASSWORD: 115,
  BOT_CALLBACK: 118,
  NOTIF_MESSAGE: 128,
  NOTIF_TYPING: 129,
  NOTIF_MARK: 130,
  NOTIF_CONTACT: 131,
  NOTIF_PRESENCE: 132,
  NOTIF_CHAT: 135,
  NOTIF_ATTACH: 136,
  NOTIF_MSG_DELETE: 142,
  NOTIF_MSG_REACTIONS_CHANGED: 155,
  NOTIF_REACTION: 156,
  NOTIF_STORY: 157,
  DRAFT_SAVE: 176,
  MSG_REACTION_SET: 178,
  MSG_REACTION_REMOVE: 179,
  AUDIO_TRANSCRIPTION: 202,
  STORIES_LIST: 208,
  STORIES_GET_STATS: 211,
  STORIES_REACT: 213,
  STORIES_MARK: 214,
  STORIES_SEND: 215,
  NOTIF_STORIES_UPDATE: 216,
  STORIES_DELETE: 218,
  FOLDERS_GET: 272,
  NOTIF_FOLDERS: 277,
  QR_AUTH_REQUEST: 288,
  QR_AUTH_POLL: 289,
  LOGIN_BY_QR: 291,
  NOTIF_TRANSCRIPTION_RESULT: 293,
  AUDIO_PLAY: 301,
  POLL_VOTE: 304
};

function generateDeviceId() {
  try {
    const saved = localStorage.getItem('flux_pwa_device_id');
    if (saved && saved.length >= 16) return saved;
  } catch { /* noop */ }
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes).map((b) => b.toString(16).padStart(2, '0')).join('');
  const uuid = `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  try { localStorage.setItem('flux_pwa_device_id', uuid); } catch { /* noop */ }
  return uuid;
}

function buildWebHelloPayload(deviceId) {
  const tz = Intl.DateTimeFormat().resolvedOptions().timeZone || 'Europe/Moscow';
  return {
    userAgent: {
      deviceType: 'WEB',
      locale: 'ru',
      deviceLocale: 'ru',
      osVersion: 'Linux',
      deviceName: 'Chrome',
      headerUserAgent: 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36',
      appVersion: '26.28.0',
      screen: '1080x1920 1.0x',
      timezone: tz
    },
    deviceId
  };
}

function blobToBase64(blob) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const str = String(reader.result || '');
      const idx = str.indexOf(',');
      resolve(idx >= 0 ? str.slice(idx + 1) : str);
    };
    reader.onerror = () => reject(new Error('Не удалось прочитать файл'));
    reader.readAsDataURL(blob);
  });
}

export function extractSafeUrl(url) {
  if (typeof url !== 'string' || !url.trim()) return '';
  try {
    const parsed = new URL(url.trim());
    return parsed.protocol === 'https:' ? parsed.toString() : '';
  } catch {
    return '';
  }
}

export function parseAttachments(msgObj) {
  const list = Array.isArray(msgObj?.attaches) ? msgObj.attaches : [];
  const parsed = [];
  for (const a of list) {
    if (!a || typeof a !== 'object') continue;
    const t = String(a._type || a.type || '').toUpperCase();
    if (t === 'PHOTO' || t === 'IMAGE') {
      const url = extractSafeUrl(a.baseUrl || a.url || a.previewData || '');
      parsed.push({ kind: 'PHOTO', url, photoId: a.photoId || a.id || null, width: a.width || 0, height: a.height || 0 });
    } else if (t === 'VIDEO') {
      parsed.push({
        kind: 'VIDEO',
        videoId: a.videoId || a.id || null,
        token: a.token || null,
        thumbUrl: extractSafeUrl(a.thumbnail || a.previewUrl || a.baseUrl || ''),
        durationMs: Number(a.duration || 0)
      });
    } else if (t === 'AUDIO' || t === 'VOICE') {
      parsed.push({
        kind: 'AUDIO',
        audioId: a.audioId || a.id || null,
        token: a.token || null,
        url: extractSafeUrl(a.url || ''),
        durationMs: Number(a.duration || 0),
        transcription: String(a.transcription || '')
      });
    } else if (t === 'STICKER') {
      parsed.push({
        kind: 'STICKER',
        stickerId: a.stickerId || a.id || null,
        url: extractSafeUrl(a.url || a.baseUrl || a.previewUrl || '')
      });
    } else if (t === 'FILE') {
      parsed.push({
        kind: 'FILE',
        fileId: a.fileId || a.id || null,
        token: a.token || null,
        name: String(a.name || 'Файл'),
        size: Number(a.size || 0)
      });
    } else if (t === 'POLL') {
      const options = Array.isArray(a.options)
        ? a.options.map((o, idx) => ({
            id: String(o.id ?? o.optionId ?? idx),
            text: String(o.text || o.title || `Вариант ${idx + 1}`),
            votes: Number(o.votesCount ?? o.count ?? 0)
          }))
        : [];
      parsed.push({
        kind: 'POLL',
        pollId: a.pollId || a.id || null,
        question: String(a.question || a.title || 'Опрос'),
        options
      });
    } else if (t === 'INLINE_KEYBOARD' && Array.isArray(a.buttons)) {
      parsed.push({
        kind: 'KEYBOARD',
        rows: a.buttons.map((row) =>
          (Array.isArray(row) ? row : []).map((btn) => ({
            text: String(btn?.text || 'Кнопка'),
            payload: String(btn?.payload || ''),
            url: extractSafeUrl(btn?.url || '')
          }))
        )
      });
    } else if (t === 'CONTROL') {
      parsed.push({ kind: 'CONTROL', event: String(a.event || 'Системное событие') });
    } else if (t === 'CALL') {
      parsed.push({ kind: 'CALL', callType: String(a.callType || 'AUDIO') });
    }
  }
  return parsed;
}

export function extractAttachmentSummary(msgObj) {
  const parsed = parseAttachments(msgObj);
  if (!parsed.length) return '';
  const first = parsed[0];
  switch (first.kind) {
    case 'PHOTO': return 'Фото';
    case 'VIDEO': return 'Видео';
    case 'AUDIO': return 'Голосовое сообщение';
    case 'STICKER': return 'Стикер';
    case 'FILE': return first.name;
    case 'POLL': return `Опрос: ${first.question}`;
    case 'CALL': return 'Звонок';
    case 'CONTROL': return 'Системное событие';
    default: return 'Вложение';
  }
}

export function parseReactions(msgObj) {
  const info = msgObj?.reactionInfo;
  if (!info || !Array.isArray(info.counters)) return [];
  const your = info.yourReaction || null;
  return info.counters
    .map((c) => {
      const emoji = typeof c.reaction === 'string' ? c.reaction : (c.reaction?.id || c.reaction?.emoji || '');
      const count = Number(c.count || 0);
      if (!emoji || count <= 0) return null;
      return { emoji, count, mine: your === emoji || your?.id === emoji };
    })
    .filter(Boolean);
}

export class MaxWebSocketClient {
  constructor() {
    this.deviceId = generateDeviceId();
    this.timezone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'Europe/Moscow';
    this.transport = 'bridge'; // 'bridge' (Vercel /api/max-bridge with Origin: https://web.max.ru) | 'ws'
    this.ws = null;
    this.endpointIndex = 0;
    this.seq = 1;
    this.pending = new Map();
    this.listeners = new Map();
    this.handshakeDone = false;
    this.authenticated = false;
    this.sessionToken = null;
    this.currentUser = null;
    this.pingTimer = null;
    this.pollTimer = null;
    this.pollInFlight = false;
    this.reconnectTimer = null;
    this.reconnectAttempt = 0;
    this.manualClose = false;

    if (typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', () => {
        if (!document.hidden && this.transport === 'bridge' && this.authenticated && !this.manualClose) {
          this._pollBridgeOnce().catch(() => {});
        }
      });
    }
  }

  on(event, handler) {
    if (!this.listeners.has(event)) this.listeners.set(event, new Set());
    this.listeners.get(event).add(handler);
    return () => this.listeners.get(event)?.delete(handler);
  }

  emit(event, payload) {
    const set = this.listeners.get(event);
    if (!set) return;
    for (const fn of set) {
      try { fn(payload); } catch (err) { console.error(`[flux-ws] ${event}:`, err); }
    }
  }

  setSavedToken(token) {
    this.sessionToken = token || null;
  }

  async _bridgeFetch(body, timeoutMs = 18_000) {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const res = await fetch('/api/max-bridge', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          deviceId: this.deviceId,
          token: this.sessionToken || '',
          timezone: this.timezone,
          ...body
        }),
        signal: ctrl.signal
      });
      if (res.status === 404) {
        const err = new Error('BRIDGE_UNAVAILABLE');
        err.code = 'BRIDGE_UNAVAILABLE';
        throw err;
      }
      const data = await res.json().catch(() => ({}));
      if (!res.ok || !data.ok) {
        throw new Error(data.error || `Ошибка сервера MAX (${res.status})`);
      }
      if (Array.isArray(data.pushes)) {
        for (const p of data.pushes) {
          if (p && typeof p === 'object') {
            this.emit('push', { opcode: Number(p.opcode), payload: p.payload || {} });
          }
        }
      }
      return data;
    } catch (err) {
      if (err?.name === 'AbortError') {
        throw new Error('Таймаут подключения к серверу MAX');
      }
      throw err;
    } finally {
      clearTimeout(timer);
    }
  }

  async connect() {
    this.manualClose = false;
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    this.emit('status', { state: 'connecting', url: '/api/max-bridge' });

    // Primary path: Vercel Serverless MAX Bridge (sends Origin: https://web.max.ru + IP fallback)
    if (this.transport === 'bridge') {
      try {
        const res = await this._bridgeFetch({ action: 'ping' }, 18_000);
        this.handshakeDone = true;
        this.reconnectAttempt = 0;
        this.emit('status', { state: 'connected', url: res.endpoint || 'ws-api.oneme.ru' });

        if (this.sessionToken) {
          if (res.loginPayload) {
            this.authenticated = true;
            const profileContact = res.loginPayload?.profile?.contact || res.loginPayload?.profile || null;
            if (profileContact) this.currentUser = profileContact;
            this.emit('login', res.loginPayload);
            this._startBridgePoll();
            return res.loginPayload;
          }
          const loginData = await this.loginWithToken(this.sessionToken);
          this._startBridgePoll();
          return loginData;
        }
        return { connected: true };
      } catch (err) {
        if (err?.code === 'BRIDGE_UNAVAILABLE') {
          this.transport = 'ws';
          return this._connectDirectWs();
        }
        this.handshakeDone = false;
        this.authenticated = false;
        this.emit('status', { state: 'disconnected' });
        if (!this.manualClose) this.scheduleReconnect();
        throw err;
      }
    }

    return this._connectDirectWs();
  }

  _startBridgePoll() {
    this._stopBridgePoll();
    this.pollTimer = setInterval(() => {
      if (this.manualClose || this.transport !== 'bridge' || !this.authenticated) return;
      if (typeof document !== 'undefined' && document.hidden) return;
      this._pollBridgeOnce().catch(() => {});
    }, 3000);
  }

  _stopBridgePoll() {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  async _pollBridgeOnce() {
    if (this.pollInFlight || !this.sessionToken) return;
    this.pollInFlight = true;
    try {
      const data = await this._bridgeFetch({ action: 'poll' }, 14_000);
      if (data.loginPayload) {
        this.emit('login', data.loginPayload);
      }
      this.emit('status', { state: this.authenticated ? 'connected' : 'disconnected' });
    } catch {
      // Transient poll error — keep UI steady, next poll retries automatically
    } finally {
      this.pollInFlight = false;
    }
  }

  _connectDirectWs() {
    if (this.ws && (this.ws.readyState === WebSocket.OPEN || this.ws.readyState === WebSocket.CONNECTING)) {
      return Promise.resolve({ connected: true });
    }
    const url = MAX_WS_ENDPOINTS[this.endpointIndex % MAX_WS_ENDPOINTS.length];
    this.emit('status', { state: 'connecting', url });

    return new Promise((resolve, reject) => {
      let settled = false;
      const ws = new WebSocket(url);
      this.ws = ws;
      const openTimeout = setTimeout(() => {
        if (!settled) {
          settled = true;
          try { ws.close(); } catch { /* noop */ }
          reject(new Error('Таймаут подключения к MAX'));
        }
      }, 12_000);

      ws.onopen = async () => {
        clearTimeout(openTimeout);
        this.handshakeDone = false;
        this.reconnectAttempt = 0;
        try {
          await this.sendRequest(OP.SESSION_INIT, buildWebHelloPayload(this.deviceId));
          this.handshakeDone = true;
          this.startPing();
          this.emit('status', { state: 'connected', url });
          if (this.sessionToken) {
            const loginData = await this.loginWithToken(this.sessionToken);
            if (!settled) { settled = true; resolve(loginData); }
          } else if (!settled) {
            settled = true;
            resolve({ connected: true });
          }
        } catch (err) {
          if (!settled) { settled = true; reject(err); }
          this.emit('error', err?.message || 'Ошибка подключения MAX');
        }
      };

      ws.onmessage = (ev) => {
        let frame = null;
        try { frame = JSON.parse(String(ev.data || '')); } catch { return; }
        if (!frame || typeof frame !== 'object') return;
        const cmd = Number(frame.cmd);
        const seq = Number(frame.seq);
        const opcode = Number(frame.opcode);
        const payload = frame.payload || {};

        if ((cmd === 1 || cmd === 3) && this.pending.has(seq)) {
          const entry = this.pending.get(seq);
          this.pending.delete(seq);
          clearTimeout(entry.timer);
          if (cmd === 3 || payload.error) {
            const msg = payload.localizedMessage || payload.message || payload.error || `Ошибка MAX (${opcode})`;
            entry.reject(new Error(String(msg)));
          } else {
            entry.resolve(payload);
          }
          return;
        }
        if (cmd === 0) {
          this.emit('push', { opcode, payload });
        }
      };

      ws.onerror = () => {};

      ws.onclose = () => {
        clearTimeout(openTimeout);
        this.stopPing();
        this.handshakeDone = false;
        this.authenticated = false;
        this.failAllPending('Соединение с MAX закрыто');
        if (!settled) {
          settled = true;
          reject(new Error('Соединение с MAX закрыто'));
        }
        this.emit('status', { state: 'disconnected' });
        if (!this.manualClose) this.scheduleReconnect();
      };
    });
  }

  disconnect() {
    this.manualClose = true;
    this.stopPing();
    this._stopBridgePoll();
    if (this.reconnectTimer) { clearTimeout(this.reconnectTimer); this.reconnectTimer = null; }
    if (this.ws) { try { this.ws.close(); } catch { /* noop */ } this.ws = null; }
    this.handshakeDone = false;
    this.authenticated = false;
  }

  scheduleReconnect() {
    if (this.reconnectTimer) return;
    this.endpointIndex = (this.endpointIndex + 1) % MAX_WS_ENDPOINTS.length;
    const delayMs = Math.min(25_000, 1800 * Math.pow(1.6, Math.min(this.reconnectAttempt, 5)));
    this.reconnectAttempt++;
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null;
      this.connect().catch(() => {});
    }, delayMs);
  }

  startPing() {
    this.stopPing();
    this.pingTimer = setInterval(() => {
      if (this.ws?.readyState === WebSocket.OPEN && this.handshakeDone) {
        this.sendRequest(OP.PING, { interactive: true }).catch(() => {});
      }
    }, 25_000);
  }

  stopPing() {
    if (this.pingTimer) { clearInterval(this.pingTimer); this.pingTimer = null; }
  }

  failAllPending(reason) {
    for (const [, entry] of this.pending) {
      clearTimeout(entry.timer);
      entry.reject(new Error(reason));
    }
    this.pending.clear();
  }

  async sendRequest(opcode, payload = {}, timeoutMs = 15_000) {
    if (this.transport === 'bridge') {
      const res = await this._bridgeFetch({ action: 'rpc', opcode, payload, timeoutMs }, timeoutMs + 5000);
      return res.payload || {};
    }
    return new Promise((resolve, reject) => {
      if (!this.ws || this.ws.readyState !== WebSocket.OPEN) {
        reject(new Error('Нет активного соединения с MAX'));
        return;
      }
      const seq = this.seq++;
      const timer = setTimeout(() => {
        this.pending.delete(seq);
        reject(new Error(`Таймаут запроса MAX (op=${opcode})`));
      }, timeoutMs);
      this.pending.set(seq, { resolve, reject, timer });
      try {
        this.ws.send(JSON.stringify({ ver: 11, cmd: 0, seq, opcode, payload }));
      } catch (err) {
        clearTimeout(timer);
        this.pending.delete(seq);
        reject(err);
      }
    });
  }

  async ensureConnected() {
    if (this.transport === 'bridge') {
      if (!this.handshakeDone) await this.connect();
      return;
    }
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN || !this.handshakeDone) {
      await this.connect();
    }
  }

  // ---- Auth ----
  async requestSmsCode(phone) {
    await this.ensureConnected();
    const cleaned = String(phone || '').replace(/[^\d+]/g, '');
    const normalized = cleaned.startsWith('+') ? cleaned : `+${cleaned}`;
    return this.sendRequest(OP.AUTH_REQUEST, { phone: normalized, type: 'START_AUTH', language: 'ru' });
  }

  async verifySmsCode(token, verifyCode) {
    await this.ensureConnected();
    return this.sendRequest(OP.AUTH, { token, verifyCode: String(verifyCode || '').trim(), authTokenType: 'CHECK_CODE' });
  }

  async verifyTwoFactorPassword(trackId, password) {
    await this.ensureConnected();
    return this.sendRequest(OP.AUTH_LOGIN_CHECK_PASSWORD, { trackId, password: String(password || '') });
  }

  async registerProfile(token, firstName, lastName = '') {
    await this.ensureConnected();
    return this.sendRequest(OP.AUTH_CONFIRM, {
      token,
      firstName: String(firstName || '').trim(),
      lastName: String(lastName || '').trim(),
      tokenType: 'REGISTER'
    });
  }

  async requestQrAuth() {
    await this.ensureConnected();
    return this.sendRequest(OP.QR_AUTH_REQUEST, {});
  }

  async pollQrAuth(trackId) {
    await this.ensureConnected();
    return this.sendRequest(OP.QR_AUTH_POLL, { trackId });
  }

  async confirmQrLogin(trackId) {
    await this.ensureConnected();
    return this.sendRequest(OP.LOGIN_BY_QR, { trackId });
  }

  async loginWithToken(token) {
    await this.ensureConnected();
    const payload = await this.sendRequest(OP.LOGIN, {
      interactive: true,
      token,
      chatsSync: 0,
      contactsSync: 0,
      presenceSync: 0,
      draftsSync: 0,
      chatsCount: 40
    }, 20_000);
    this.sessionToken = token;
    this.authenticated = true;
    const profileContact = payload?.profile?.contact || payload?.profile || null;
    if (profileContact) this.currentUser = profileContact;
    this.emit('login', payload);
    if (this.transport === 'bridge') this._startBridgePoll();
    return payload;
  }

  // ---- Chats, Folders, Search, Contacts ----
  async fetchMoreChats(marker, count = 40) {
    return this.sendRequest(OP.GET_CHATS, { marker: Number(marker || 0), count });
  }

  async fetchFolders() {
    return this.sendRequest(OP.FOLDERS_GET, { folderSync: 0 });
  }

  async fetchContacts(contactIds) {
    if (!contactIds.length) return { contacts: [] };
    return this.sendRequest(OP.CONTACT_INFO_BATCH, { contactIds });
  }

  async searchByPhone(phone) {
    return this.sendRequest(OP.CONTACT_INFO_BY_PHONE, { phone: String(phone || '').trim() });
  }

  async publicSearch(query, count = 20) {
    return this.sendRequest(OP.PUBLIC_SEARCH, { query: String(query || '').trim(), count });
  }

  async resolveLink(link) {
    return this.sendRequest(OP.LINK_INFO, { link: String(link || '').trim() });
  }

  async createChat(title, userIds = [], isChannel = false) {
    return this.sendRequest(OP.CHAT_CREATE, {
      title: String(title || '').trim(),
      userIds: userIds.map(Number).filter((n) => Number.isFinite(n) && n > 0),
      type: isChannel ? 'CHANNEL' : 'CHAT'
    });
  }

  async joinChat(linkOrId) {
    const val = String(linkOrId || '').trim();
    return this.sendRequest(OP.CHAT_JOIN, val.startsWith('http') || val.startsWith('@') ? { link: val } : { chatId: Number(val) });
  }

  async leaveChat(chatId) {
    return this.sendRequest(OP.CHAT_LEAVE, { chatId: Number(chatId) });
  }

  async deleteChat(chatId, forAll = false) {
    return this.sendRequest(OP.CHAT_DELETE, { chatId: Number(chatId), forAll: Boolean(forAll) });
  }

  async clearChatHistory(chatId) {
    return this.sendRequest(OP.CHAT_CLEAR, { chatId: Number(chatId), lastEventTime: Date.now() });
  }

  async fetchChatMembers(chatId, count = 40) {
    return this.sendRequest(OP.CHAT_MEMBERS, { chatId: Number(chatId), marker: 0, count });
  }

  async fetchChatMedia(chatId, count = 30) {
    return this.sendRequest(OP.CHAT_MEDIA, { chatId: Number(chatId), attachTypes: ['PHOTO', 'VIDEO', 'FILE'], forward: 0, backward: count });
  }

  async blockContact(contactId) {
    return this.sendRequest(OP.CONTACT_BLOCK, { contactId: Number(contactId) });
  }

  async unblockContact(contactId) {
    return this.sendRequest(OP.CONTACT_UNBLOCK, { contactId: Number(contactId) });
  }

  async updateProfile(firstName, lastName, description, photoToken = null) {
    const body = { firstName: String(firstName || '').trim(), lastName: String(lastName || '').trim(), description: String(description || '').trim() };
    if (photoToken) body.photoToken = photoToken;
    return this.sendRequest(OP.PROFILE_UPDATE, body);
  }

  // ---- Messages, Reply, Forward, Edit, Delete, Reactions, Pin, Polls ----
  async fetchChatHistory(chatId, fromMs = Date.now(), backward = 40) {
    return this.sendRequest(OP.CHAT_HISTORY, {
      chatId: Number(chatId),
      from: Number(fromMs),
      forward: 0,
      backward,
      getMessages: true
    });
  }

  async searchInChat(chatId, query, count = 30) {
    return this.sendRequest(OP.MSG_SEARCH, { chatId: Number(chatId), query: String(query || '').trim(), count });
  }

  async sendMessage(chatId, text, { replyToId = null, forwardChatId = null, forwardMessageId = null, attaches = [] } = {}) {
    const cid = -Math.floor(Date.now() + Math.random() * 10_000);
    const message = {
      text: String(text || ''),
      cid,
      elements: [],
      attaches
    };
    if (replyToId) {
      message.link = { type: 'REPLY', messageId: String(replyToId) };
    } else if (forwardChatId && forwardMessageId) {
      message.link = { type: 'FORWARD', chatId: Number(forwardChatId), messageId: String(forwardMessageId) };
    }
    return this.sendRequest(OP.MSG_SEND, {
      chatId: Number(chatId),
      message,
      notify: true
    });
  }

  async editMessage(chatId, messageId, text) {
    return this.sendRequest(OP.MSG_EDIT, {
      chatId: Number(chatId),
      messageId: String(messageId),
      text: String(text || ''),
      elements: [],
      attaches: []
    });
  }

  async deleteMessages(chatId, messageIds, forMe = false) {
    return this.sendRequest(OP.MSG_DELETE, {
      chatId: Number(chatId),
      messageIds: messageIds.map(String),
      forMe: Boolean(forMe)
    });
  }

  async setReaction(chatId, messageId, emoji) {
    return this.sendRequest(OP.MSG_REACTION_SET, {
      chatId: Number(chatId),
      messageId: String(messageId),
      reaction: { reactionType: 'EMOJI', id: String(emoji) }
    });
  }

  async removeReaction(chatId, messageId) {
    return this.sendRequest(OP.MSG_REACTION_REMOVE, {
      chatId: Number(chatId),
      messageId: String(messageId)
    });
  }

  async pinMessage(chatId, messageId) {
    return this.sendRequest(OP.CHAT_UPDATE, {
      chatId: Number(chatId),
      pinMessageId: messageId ? Number(messageId) : 0,
      notifyPin: false
    });
  }

  async markChatRead(chatId, messageId) {
    const body = { type: 'READ_MESSAGE', chatId: Number(chatId), mark: Date.now() };
    if (messageId) body.messageId = String(messageId);
    return this.sendRequest(OP.CHAT_MARK_READ, body);
  }

  async sendTyping(chatId, type = 'TEXT') {
    return this.sendRequest(OP.MSG_TYPING, { chatId: Number(chatId), type });
  }

  async votePoll(chatId, messageId, pollId, optionId) {
    return this.sendRequest(OP.POLL_VOTE, {
      chatId: Number(chatId),
      messageId: String(messageId),
      pollId: Number(pollId),
      answerIds: [Number(optionId)]
    });
  }

  async sendBotCallback(chatId, messageId, payload) {
    return this.sendRequest(OP.BOT_CALLBACK, {
      chatId: Number(chatId),
      messageId: String(messageId),
      payload: String(payload || ''),
      callbackId: `${Date.now()}-${Math.floor(Math.random() * 10000)}`
    });
  }

  async _uploadViaBridgeOrDirect(uploadUrl, fieldName, blob, filename) {
    if (this.transport === 'bridge') {
      const base64Data = await blobToBase64(blob);
      const res = await this._bridgeFetch({
        action: 'upload',
        uploadUrl,
        fieldName,
        filename,
        mimeType: blob.type || 'application/octet-stream',
        base64Data
      }, 30_000);
      return res.data || {};
    }
    const fd = new FormData();
    fd.append(fieldName, blob, filename);
    const upRes = await fetch(uploadUrl, { method: 'POST', body: fd });
    if (!upRes.ok) throw new Error(`Ошибка загрузки (${upRes.status})`);
    return upRes.json().catch(() => ({}));
  }

  // ---- Media Upload & Playback & Transcription ----
  async uploadPhotoBlob(blob, filename = 'photo.jpg') {
    const init = await this.sendRequest(OP.PHOTO_UPLOAD, { count: 1 });
    const uploadUrl = extractSafeUrl(init?.url || '');
    if (!uploadUrl) throw new Error('MAX не вернул URL загрузки фото');
    const json = await this._uploadViaBridgeOrDirect(uploadUrl, 'data', blob, filename);
    const photos = json?.photos || {};
    const firstKey = Object.keys(photos)[0];
    const token = photos[firstKey]?.token || json?.token || '';
    if (!token) throw new Error('Не удалось получить photoToken');
    return { token, raw: json };
  }

  async uploadFileBlob(blob, filename = 'file.bin') {
    const init = await this.sendRequest(OP.FILE_UPLOAD, { count: 1 });
    const info = Array.isArray(init?.info) ? init.info[0] : init;
    const uploadUrl = extractSafeUrl(info?.url || '');
    if (!uploadUrl) throw new Error('MAX не вернул URL загрузки файла');
    await this._uploadViaBridgeOrDirect(uploadUrl, 'file', blob, filename);
    return { fileId: info?.fileId || null, token: info?.token || null };
  }

  async getVideoPlayUrl(chatId, messageId, videoId, token) {
    return this.sendRequest(OP.VIDEO_PLAY_URL, {
      chatId: Number(chatId),
      messageId: String(messageId),
      videoId: Number(videoId),
      token: token || undefined
    });
  }

  async getFileDownloadUrl(chatId, messageId, fileId) {
    return this.sendRequest(OP.FILE_DOWNLOAD_URL, {
      chatId: Number(chatId),
      messageId: String(messageId),
      fileId: Number(fileId)
    });
  }

  async requestVoiceTranscription(chatId, messageId, audioId) {
    return this.sendRequest(OP.AUDIO_TRANSCRIPTION, {
      chatId: Number(chatId),
      messageId: String(messageId),
      audioId: Number(audioId)
    });
  }

  // ---- Stories ----
  async fetchStoriesList() {
    return this.sendRequest(OP.STORIES_LIST, {});
  }

  async markStoryViewed(storyId, ownerId) {
    return this.sendRequest(OP.STORIES_MARK, { storyId: Number(storyId), ownerId: Number(ownerId) });
  }

  async reactToStory(storyId, ownerId, emoji) {
    return this.sendRequest(OP.STORIES_REACT, {
      storyId: Number(storyId),
      ownerId: Number(ownerId),
      reaction: { reactionType: 'EMOJI', id: String(emoji) }
    });
  }

  async getStoryStats(storyId) {
    return this.sendRequest(OP.STORIES_GET_STATS, { storyId: Number(storyId) });
  }

  async publishPhotoStory(photoToken, caption = '') {
    return this.sendRequest(OP.STORIES_SEND, {
      attaches: [{ _type: 'PHOTO', photoToken }],
      text: String(caption || '').trim()
    });
  }

  async deleteStory(storyId) {
    return this.sendRequest(OP.STORIES_DELETE, { storyId: Number(storyId) });
  }

  // ---- Stickers & Active Sessions ----
  async fetchStickers() {
    return this.sendRequest(OP.ASSETS_GET, { type: 'STICKER', sync: 0 });
  }

  async fetchActiveSessions() {
    return this.sendRequest(OP.SESSIONS_INFO, {});
  }

  async closeOtherSessions() {
    return this.sendRequest(OP.SESSION_CLOSE, {});
  }
}
