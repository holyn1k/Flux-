const CACHE_NAME = 'flux-pwa-shell-v2';
const SHELL_ASSETS = [
  '/',
  '/index.html',
  '/styles.css',
  '/app.js',
  '/app-features.js',
  '/max-ws.js',
  '/deleted-db.js',
  '/qr-gen.js',
  '/media-editor.js',
  '/manifest.webmanifest',
  '/icons/icon-192.png',
  '/icons/icon-512.png',
  '/icons/apple-touch-icon.png'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(SHELL_ASSETS))
      .then(() => self.skipWaiting())
      .catch(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith('/api/')) return;

  event.respondWith(
    fetch(req)
      .then((res) => {
        if (res && res.ok) {
          const clone = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, clone)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(req).then((cached) => cached || caches.match('/index.html')))
  );
});

self.addEventListener('push', (event) => {
  let payload = { title: 'flux', body: 'Новое сообщение', chatId: null, unreadTotal: 1 };
  if (event.data) {
    try { payload = { ...payload, ...event.data.json() }; } catch { payload.body = event.data.text() || payload.body; }
  }
  event.waitUntil((async () => {
    if ('setAppBadge' in self.navigator && typeof payload.unreadTotal === 'number') {
      try { await self.navigator.setAppBadge(payload.unreadTotal); } catch { /* noop */ }
    }
    await self.registration.showNotification(payload.title || 'flux', {
      body: payload.body || 'Новое сообщение',
      icon: '/icons/icon-192.png',
      badge: '/icons/icon-192.png',
      tag: payload.chatId ? `flux-chat-${payload.chatId}` : 'flux-msg',
      renotify: true,
      data: { chatId: payload.chatId || null, url: payload.chatId ? `/?chat=${encodeURIComponent(payload.chatId)}` : '/' }
    });
  })());
});

self.addEventListener('message', (event) => {
  const data = event.data;
  if (!data || typeof data !== 'object') return;
  if (data.type === 'FLUX_SHOW_NOTIFICATION') {
    const title = String(data.title || 'flux');
    const body = String(data.body || 'Новое сообщение');
    const chatId = data.chatId != null ? String(data.chatId) : null;
    event.waitUntil(
      self.registration.showNotification(title, {
        body,
        icon: '/icons/icon-192.png',
        badge: '/icons/icon-192.png',
        tag: chatId ? `flux-chat-${chatId}` : `flux-msg-${Date.now()}`,
        renotify: true,
        silent: Boolean(data.silent),
        data: { chatId, url: chatId ? `/?chat=${encodeURIComponent(chatId)}` : '/' }
      }).catch(() => {})
    );
  } else if (data.type === 'FLUX_SET_BADGE') {
    const count = Number(data.count) || 0;
    if ('setAppBadge' in self.navigator) {
      event.waitUntil(
        (count > 0 ? self.navigator.setAppBadge(count) : self.navigator.clearAppBadge()).catch(() => {})
      );
    }
  }
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const targetChatId = event.notification?.data?.chatId || null;
  const targetUrl = event.notification?.data?.url || '/';
  event.waitUntil((async () => {
    const clients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const client of clients) {
      if ('focus' in client) {
        await client.focus();
        if (targetChatId) client.postMessage({ type: 'FLUX_OPEN_CHAT', chatId: targetChatId });
        return;
      }
    }
    if (self.clients.openWindow) await self.clients.openWindow(targetUrl);
  })());
});

self.addEventListener('periodicsync', (event) => {
  if (event.tag === 'flux-bg-sync') {
    event.waitUntil((async () => {
      const clients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
      for (const client of clients) client.postMessage({ type: 'FLUX_BG_SYNC_TICK' });
    })());
  }
});
