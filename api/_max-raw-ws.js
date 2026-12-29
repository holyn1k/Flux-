import tls from 'node:tls';
import crypto from 'node:crypto';
import { EventEmitter } from 'node:events';

export const MAX_ORIGIN = 'https://web.max.ru';
export const MAX_WEB_USER_AGENT =
  'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36';

// Mirrors MaxEndpoints in shared/src/commonMain/kotlin/com/flux/shared/max/MaxProtocol.kt
export const MAX_ENDPOINTS = [
  { host: 'ws-api.oneme.ru', servername: 'ws-api.oneme.ru', hostHeader: 'ws-api.oneme.ru', path: '/websocket' },
  { host: 'api.oneme.ru', servername: 'api.oneme.ru', hostHeader: 'api.oneme.ru', path: '/websocket' },
  { host: '155.212.204.133', servername: 'ws-api.oneme.ru', hostHeader: 'ws-api.oneme.ru', path: '/websocket' },
  { host: '155.212.204.70', servername: 'ws-api.oneme.ru', hostHeader: 'ws-api.oneme.ru', path: '/websocket' }
];

export function buildMaxWebHelloPayload(deviceId, timezone = 'Europe/Moscow') {
  return {
    userAgent: {
      deviceType: 'WEB',
      locale: 'ru',
      deviceLocale: 'ru',
      osVersion: 'Linux',
      deviceName: 'Chrome',
      headerUserAgent: MAX_WEB_USER_AGENT,
      appVersion: '26.28.0',
      screen: '1080x1920 1.0x',
      timezone: String(timezone || 'Europe/Moscow')
    },
    deviceId: String(deviceId || crypto.randomUUID())
  };
}

function encodeWsFrame(opcode, payloadBuf) {
  const payload = Buffer.isBuffer(payloadBuf) ? payloadBuf : Buffer.from(payloadBuf || '');
  const len = payload.length;
  const maskKey = crypto.randomBytes(4);

  let headerLen = 2;
  if (len >= 126 && len <= 65535) headerLen = 4;
  else if (len > 65535) headerLen = 10;

  const frame = Buffer.allocUnsafe(headerLen + 4 + len);
  frame[0] = 0x80 | (opcode & 0x0f);

  if (len < 126) {
    frame[1] = 0x80 | len;
  } else if (len <= 65535) {
    frame[1] = 0x80 | 126;
    frame.writeUInt16BE(len, 2);
  } else {
    frame[1] = 0x80 | 127;
    frame.writeBigUInt64BE(BigInt(len), 2);
  }

  maskKey.copy(frame, headerLen);
  const dataOffset = headerLen + 4;
  for (let i = 0; i < len; i++) {
    frame[dataOffset + i] = payload[i] ^ maskKey[i & 3];
  }
  return frame;
}

/**
 * Pure Node.js RFC 6455 TLS WebSocket client with custom Origin & SNI support.
 * Required because browsers cannot send `Origin: https://web.max.ru` to ws-api.oneme.ru.
 */
export class RawMaxWebSocket extends EventEmitter {
  constructor(endpoint, timeoutMs = 8000) {
    super();
    this.endpoint = endpoint;
    this.timeoutMs = timeoutMs;
    this.socket = null;
    this.readyState = 0; // 0=CONNECTING, 1=OPEN, 2=CLOSING, 3=CLOSED
    this.upgraded = false;
    this.rawBuf = Buffer.alloc(0);
    this.fragOpcode = null;
    this.fragChunks = [];
  }

  connect() {
    return new Promise((resolve, reject) => {
      let settled = false;
      const wsKey = crypto.randomBytes(16).toString('base64');
      const expectedAccept = crypto
        .createHash('sha1')
        .update(wsKey + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11')
        .digest('base64');

      const timer = setTimeout(() => {
        if (!settled) {
          settled = true;
          this.close();
          reject(new Error(`MAX WS connect timeout (${this.endpoint.host})`));
        }
      }, this.timeoutMs);

      const sock = tls.connect({
        host: this.endpoint.host,
        port: 443,
        servername: this.endpoint.servername,
        minVersion: 'TLSv1.2',
        rejectUnauthorized: true
      });
      this.socket = sock;
      sock.setNoDelay(true);

      sock.once('secureConnect', () => {
        const req = [
          `GET ${this.endpoint.path} HTTP/1.1`,
          `Host: ${this.endpoint.hostHeader}`,
          'Upgrade: websocket',
          'Connection: Upgrade',
          `Sec-WebSocket-Key: ${wsKey}`,
          'Sec-WebSocket-Version: 13',
          `Origin: ${MAX_ORIGIN}`,
          `User-Agent: ${MAX_WEB_USER_AGENT}`,
          '',
          ''
        ].join('\r\n');
        sock.write(req);
      });

      sock.on('data', (chunk) => {
        this.rawBuf = this.rawBuf.length ? Buffer.concat([this.rawBuf, chunk]) : chunk;

        if (!this.upgraded) {
          const headerEnd = this.rawBuf.indexOf('\r\n\r\n');
          if (headerEnd === -1) {
            if (this.rawBuf.length > 16_384) {
              clearTimeout(timer);
              this.close();
              if (!settled) {
                settled = true;
                reject(new Error('Invalid HTTP upgrade response'));
              }
            }
            return;
          }
          const headText = this.rawBuf.subarray(0, headerEnd).toString('utf8');
          const rest = this.rawBuf.subarray(headerEnd + 4);
          this.rawBuf = rest;

          const lines = headText.split('\r\n');
          const statusLine = lines[0] || '';
          const acceptHeader = lines
            .find((l) => l.toLowerCase().startsWith('sec-websocket-accept:'))
            ?.split(':')
            .slice(1)
            .join(':')
            .trim();

          if (!statusLine.includes(' 101 ') || (acceptHeader && acceptHeader !== expectedAccept)) {
            clearTimeout(timer);
            this.close();
            if (!settled) {
              settled = true;
              reject(new Error(`MAX WS handshake rejected (${statusLine.trim() || 'no status'})`));
            }
            return;
          }

          this.upgraded = true;
          this.readyState = 1;
          clearTimeout(timer);
          if (!settled) {
            settled = true;
            resolve(this);
          }
          if (this.rawBuf.length > 0) this._drainFrames();
          return;
        }

        this._drainFrames();
      });

      sock.on('error', (err) => {
        clearTimeout(timer);
        this.readyState = 3;
        if (!settled) {
          settled = true;
          reject(err);
        } else {
          this.emit('error', err);
        }
      });

      sock.on('close', () => {
        clearTimeout(timer);
        const wasOpen = this.readyState === 1;
        this.readyState = 3;
        if (!settled) {
          settled = true;
          reject(new Error(`MAX WS closed during handshake (${this.endpoint.host})`));
        } else if (wasOpen) {
          this.emit('close');
        }
      });
    });
  }

  _drainFrames() {
    while (this.rawBuf.length >= 2) {
      const b0 = this.rawBuf[0];
      const b1 = this.rawBuf[1];
      const fin = (b0 & 0x80) !== 0;
      const opcode = b0 & 0x0f;
      const masked = (b1 & 0x80) !== 0;
      let payloadLen = b1 & 0x7f;
      let offset = 2;

      if (payloadLen === 126) {
        if (this.rawBuf.length < 4) return;
        payloadLen = this.rawBuf.readUInt16BE(2);
        offset = 4;
      } else if (payloadLen === 127) {
        if (this.rawBuf.length < 10) return;
        const bigLen = this.rawBuf.readBigUInt64BE(2);
        if (bigLen > BigInt(16 * 1024 * 1024)) {
          this.close();
          return;
        }
        payloadLen = Number(bigLen);
        offset = 10;
      }

      const maskLen = masked ? 4 : 0;
      const totalLen = offset + maskLen + payloadLen;
      if (this.rawBuf.length < totalLen) return;

      let payload = this.rawBuf.subarray(offset + maskLen, totalLen);
      if (masked) {
        const maskKey = this.rawBuf.subarray(offset, offset + 4);
        const unmasked = Buffer.allocUnsafe(payloadLen);
        for (let i = 0; i < payloadLen; i++) unmasked[i] = payload[i] ^ maskKey[i & 3];
        payload = unmasked;
      }

      this.rawBuf = this.rawBuf.subarray(totalLen);

      if (opcode === 0x8) {
        this.close();
        return;
      }
      if (opcode === 0x9) {
        // Respond to server Ping with Pong
        if (this.readyState === 1 && this.socket) {
          try { this.socket.write(encodeWsFrame(0xA, payload)); } catch { /* noop */ }
        }
        continue;
      }
      if (opcode === 0xA) {
        continue; // Pong
      }

      if (opcode === 0x1 || opcode === 0x2) {
        if (fin) {
          if (opcode === 0x1) this.emit('message', payload.toString('utf8'));
        } else {
          this.fragOpcode = opcode;
          this.fragChunks = [Buffer.from(payload)];
        }
      } else if (opcode === 0x0 && this.fragOpcode !== null) {
        this.fragChunks.push(Buffer.from(payload));
        if (fin) {
          const full = Buffer.concat(this.fragChunks);
          const origOp = this.fragOpcode;
          this.fragOpcode = null;
          this.fragChunks = [];
          if (origOp === 0x1) this.emit('message', full.toString('utf8'));
        }
      }
    }
  }

  sendText(text) {
    if (this.readyState !== 1 || !this.socket) {
      throw new Error('MAX WebSocket is not open');
    }
    const frame = encodeWsFrame(0x1, Buffer.from(String(text), 'utf8'));
    this.socket.write(frame);
  }

  close() {
    if (this.readyState === 3) return;
    const prev = this.readyState;
    this.readyState = 3;
    if (this.socket) {
      if (prev === 1) {
        try { this.socket.write(encodeWsFrame(0x8, Buffer.alloc(0))); } catch { /* noop */ }
      }
      try { this.socket.destroy(); } catch { /* noop */ }
      this.socket = null;
    }
    if (prev === 1) this.emit('close');
  }
}

/**
 * High-level MAX JSON-RPC session over RawMaxWebSocket with endpoint cascade & push queue.
 */
export class MaxServerRpcSession {
  constructor(ws, endpoint) {
    this.ws = ws;
    this.endpoint = endpoint;
    this.seq = 1;
    this.pending = new Map();
    this.pushQueue = [];
    this.handshakeDone = false;
    this.authenticated = false;
    this.lastActivityMs = Date.now();
    this.loginPayload = null;

    ws.on('message', (raw) => {
      this.lastActivityMs = Date.now();
      let frame;
      try { frame = JSON.parse(raw); } catch { return; }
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
        this.pushQueue.push({ opcode, payload, receivedAtMs: Date.now() });
        if (this.pushQueue.length > 150) {
          this.pushQueue.splice(0, this.pushQueue.length - 150);
        }
      }
    });

    ws.on('close', () => {
      this._failPending('Соединение с сервером MAX закрыто');
    });

    ws.on('error', (err) => {
      this._failPending(err?.message || 'Ошибка соединения с сервером MAX');
    });
  }

  get isOpen() {
    return this.ws && this.ws.readyState === 1;
  }

  drainPushes() {
    if (!this.pushQueue.length) return [];
    const copy = this.pushQueue.slice();
    this.pushQueue.length = 0;
    return copy;
  }

  sendReq(opcode, payload = {}, timeoutMs = 12_000) {
    return new Promise((resolve, reject) => {
      if (!this.isOpen) {
        reject(new Error('Соединение с сервером MAX не открыто'));
        return;
      }
      this.lastActivityMs = Date.now();
      const id = this.seq++;
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`Таймаут ответа MAX (op=${opcode})`));
      }, timeoutMs);
      this.pending.set(id, { resolve, reject, timer });
      try {
        this.ws.sendText(JSON.stringify({ ver: 11, cmd: 0, seq: id, opcode, payload }));
      } catch (err) {
        clearTimeout(timer);
        this.pending.delete(id);
        reject(err);
      }
    });
  }

  _failPending(reason) {
    for (const [, p] of this.pending) {
      clearTimeout(p.timer);
      p.reject(new Error(reason));
    }
    this.pending.clear();
  }

  close() {
    this._failPending('Соединение закрыто');
    this.ws?.close();
  }
}

export async function openMaxServerSession({ deviceId, token = '', interactive = true, timezone = 'Europe/Moscow' } = {}) {
  let lastErr = null;
  for (const ep of MAX_ENDPOINTS) {
    let ws = null;
    try {
      ws = new RawMaxWebSocket(ep, 7500);
      await ws.connect();
      const session = new MaxServerRpcSession(ws, ep);
      await session.sendReq(6, buildMaxWebHelloPayload(deviceId, timezone), 9000);
      session.handshakeDone = true;
      if (token) {
        const loginPayload = await session.sendReq(19, {
          interactive: Boolean(interactive),
          token: String(token),
          chatsSync: 0,
          contactsSync: 0,
          presenceSync: 0,
          draftsSync: 0,
          chatsCount: 40
        }, 12_000);
        session.authenticated = true;
        session.loginPayload = loginPayload;
      }
      return session;
    } catch (err) {
      lastErr = err;
      try { ws?.close(); } catch { /* noop */ }
    }
  }
  throw lastErr || new Error('Не удалось подключиться к серверу MAX');
}
