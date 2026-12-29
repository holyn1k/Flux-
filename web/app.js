import {
  MaxWebSocketClient,
  OP,
  extractAttachmentSummary,
  extractSafeUrl,
  parseAttachments,
  parseReactions
} from './max-ws.js';
import { DeletedMessagesManager, formatRemainingTtl } from './deleted-db.js';
import { renderQrToCanvas } from './qr-gen.js';
import { FluxMediaEditor, FluxVoiceRecorder } from './media-editor.js';
import {
  QUICK_REACTIONS,
  applyThemePrefs,
  bindMediaEditorModal,
  closeDynamicSheet,
  initPinController,
  openAppearanceSheet,
  openDigitalIdAndQrSheet,
  openDynamicSheet,
  renderRichTextInto,
  showToast
} from './app-features.js';

const STORAGE = {
  ACCOUNTS: 'flux_pwa_accounts_v2',
  ACTIVE_TOKEN: 'flux_pwa_session_token',
  PREFS: 'flux_pwa_prefs_v2',
  DRAFTS: 'flux_pwa_drafts_v2',
  LOCAL_CHAT_META: 'flux_pwa_chatmeta_v2'
};

function isStandalonePwa() {
  const mqStandalone = window.matchMedia && window.matchMedia('(display-mode: standalone)').matches;
  const mqOverlay = window.matchMedia && window.matchMedia('(display-mode: window-controls-overlay)').matches;
  const iosStandalone = window.navigator && window.navigator.standalone === true;
  return Boolean(mqStandalone || mqOverlay || iosStandalone);
}

function detectPlatform() {
  const ua = navigator.userAgent || '';
  if (/iPad|iPhone|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)) return 'ios';
  if (/Android/i.test(ua)) return 'android';
  return 'desktop';
}

function isIosNonSafari() {
  return detectPlatform() === 'ios' && /CriOS|FxiOS|EdgiOS|OPiOS|YaBrowser|Telegram|Instagram/i.test(navigator.userAgent || '');
}

function readJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

function writeJson(key, val) {
  try { localStorage.setItem(key, JSON.stringify(val)); } catch { /* noop */ }
}

function formatShortTime(tsMs) {
  if (!tsMs) return '';
  const d = new Date(Number(tsMs));
  if (Number.isNaN(d.getTime())) return '';
  return d.toDateString() === new Date().toDateString()
    ? d.toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })
    : d.toLocaleDateString('ru-RU', { day: '2-digit', month: '2-digit' });
}

function initialsFromTitle(title) {
  const clean = String(title || 'F').trim();
  const parts = clean.split(/\s+/).filter(Boolean);
  return parts.length >= 2 ? (parts[0][0] + parts[1][0]).toUpperCase() : (clean.slice(0, 2).toUpperCase() || 'F');
}

function parseUserObject(u) {
  if (!u || typeof u !== 'object') return null;
  const id = String(u.id ?? '');
  if (!id) return null;
  let firstName = u.firstName || '';
  let lastName = u.lastName || '';
  if (Array.isArray(u.names) && u.names.length > 0) {
    firstName = u.names[0].firstName || u.names[0].name || firstName;
    lastName = u.names[0].lastName || lastName;
  }
  const name = [firstName, lastName].filter(Boolean).join(' ').trim() || u.name || `Пользователь ${id}`;
  return {
    id,
    firstName,
    lastName,
    name,
    description: String(u.description || ''),
    avatarUrl: extractSafeUrl(u.baseUrl || u.avatarUrl || u.photoUrl || ''),
    phone: u.phone ? String(u.phone) : '',
    isOnline: Boolean(u.online)
  };
}

function urlBase64ToUint8Array(base64String) {
  const padding = '='.repeat((4 - (base64String.length % 4)) % 4);
  const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/');
  const rawData = atob(base64);
  const outputArray = new Uint8Array(rawData.length);
  for (let i = 0; i < rawData.length; ++i) outputArray[i] = rawData.charCodeAt(i);
  return outputArray;
}

/* ==================== 1. INSTALL GATE ==================== */
function initInstallGate() {
  document.getElementById('installGate').classList.remove('hidden');
  const detected = detectPlatform();
  const tabs = Array.from(document.querySelectorAll('.platform-tab[data-platform]'));
  const guides = {
    ios: document.getElementById('guide-ios'),
    android: document.getElementById('guide-android'),
    desktop: document.getElementById('guide-desktop')
  };
  const selectPlatform = (p) => {
    tabs.forEach((b) => b.classList.toggle('active', b.dataset.platform === p));
    Object.entries(guides).forEach(([k, el]) => el?.classList.toggle('hidden', k !== p));
  };
  tabs.forEach((b) => b.addEventListener('click', () => selectPlatform(b.dataset.platform)));
  selectPlatform(detected);

  if (isIosNonSafari()) document.getElementById('iosNotSafariWarn')?.classList.remove('hidden');

  let deferredPrompt = null;
  const btn = document.getElementById('nativeInstallBtn');
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredPrompt = e;
    btn?.classList.remove('hidden');
  });
  btn?.addEventListener('click', async () => {
    if (!deferredPrompt) return;
    deferredPrompt.prompt();
    try { await deferredPrompt.userChoice; } catch { /* noop */ }
    deferredPrompt = null;
    btn.classList.add('hidden');
  });
  window.addEventListener('appinstalled', () => window.location.reload());
}

/* ==================== 2. FULL STANDALONE PWA MESSENGER ==================== */
async function initStandaloneMessenger() {
  document.getElementById('pwaApp').classList.remove('hidden');

  const prefs = {
    serverSync: true,
    ghostRead: false,
    ghostTyping: false,
    editHistory: true,
    appBadge: true,
    theme: 'dark',
    accent: '#83C7E8',
    fontSize: 14.5,
    pin: '',
    ...readJson(STORAGE.PREFS, {})
  };
  const savePrefs = () => {
    writeJson(STORAGE.PREFS, prefs);
    applyThemePrefs(prefs);
  };
  applyThemePrefs(prefs);

  const localChatMeta = readJson(STORAGE.LOCAL_CHAT_META, {});
  const saveLocalChatMeta = () => writeJson(STORAGE.LOCAL_CHAT_META, localChatMeta);
  const drafts = readJson(STORAGE.DRAFTS, {});
  const saveDrafts = () => writeJson(STORAGE.DRAFTS, drafts);

  const client = new MaxWebSocketClient();
  const deletedDb = new DeletedMessagesManager();
  const voiceRecorder = new FluxVoiceRecorder();
  const mediaEditor = new FluxMediaEditor(document.getElementById('mediaEditorCanvas'));
  const mediaEditorModal = bindMediaEditorModal(mediaEditor);
  const pinCtrl = initPinController(() => prefs.pin, () => showToast('Разблокировано'));

  const state = {
    myUserId: null,
    usersById: new Map(),
    chats: new Map(),
    messagesByChat: new Map(),
    storiesByOwner: [],
    folders: [],
    stickers: [],
    typingByChat: new Map(),
    selectedChatId: null,
    filter: 'ALL',
    search: '',
    globalResults: [],
    replyTo: null,
    editingMsg: null,
    isRecordingVoice: false,
    authTokenTemp: null,
    authTrackId: null,
    qrPollTimer: null,
    swRegistration: null,
    activeStoryGroupIdx: 0,
    activeStoryItemIdx: 0
  };

  if (prefs.pin) pinCtrl.lock();

  // Register Service Worker
  if ('serviceWorker' in navigator) {
    try {
      state.swRegistration = await navigator.serviceWorker.register('/sw.js', { scope: '/' });
      navigator.serviceWorker.addEventListener('message', (event) => {
        const msg = event.data;
        if (msg?.type === 'FLUX_OPEN_CHAT' && msg.chatId) openChat(String(msg.chatId));
        else if (msg?.type === 'FLUX_BG_SYNC_TICK') {
          if (client.sessionToken && !client.authenticated) client.connect().catch(() => {});
          deletedDb.triggerServerSyncNow().catch(() => {});
        }
      });
    } catch { /* noop */ }
  }

  // DOM helpers
  const connectionChip = document.getElementById('connectionChip');
  const connectionLabel = document.getElementById('connectionLabel');
  const authSection = document.getElementById('authSection');
  const authError = document.getElementById('authError');
  const messengerWorkspace = document.getElementById('messengerWorkspace');
  const storiesStrip = document.getElementById('storiesStrip');
  const chatListEl = document.getElementById('chatList');
  const contactsListEl = document.getElementById('contactsList');
  const vaultListEl = document.getElementById('vaultList');
  const vaultSyncStatus = document.getElementById('vaultSyncStatus');
  const deletedNavBadge = document.getElementById('deletedNavBadge');
  const emptyChatState = document.getElementById('emptyChatState');
  const activeChatView = document.getElementById('activeChatView');
  const activeChatAvatar = document.getElementById('activeChatAvatar');
  const activeChatTitle = document.getElementById('activeChatTitle');
  const activeChatSub = document.getElementById('activeChatSub');
  const pinnedBanner = document.getElementById('pinnedBanner');
  const pinnedBannerText = document.getElementById('pinnedBannerText');
  const messagesListEl = document.getElementById('messagesList');
  const messageInput = document.getElementById('messageInput');
  const replyEditBar = document.getElementById('replyEditBar');
  const replyEditTitle = document.getElementById('replyEditTitle');
  const replyEditPreview = document.getElementById('replyEditPreview');
  const serverSyncBadge = document.getElementById('serverSyncBadge');
  const pinStatusLabel = document.getElementById('pinStatusLabel');
  const notifPermStatus = document.getElementById('notifPermStatus');
  const settingsProfileName = document.getElementById('settingsProfileName');
  const accountSummary = document.getElementById('accountSummary');

  const showAuthError = (msg) => {
    authError.textContent = msg ? String(msg) : '';
    authError.classList.toggle('hidden', !msg);
  };

  const updateConnectionUi = (st) => {
    connectionChip.classList.toggle('online', st === 'online');
    connectionLabel.textContent = st === 'online' ? 'В сети • MAX' : st === 'connecting' ? 'Подключение…' : st === 'connected' ? 'Соединено' : 'Переподключение…';
  };

  function updateAppBadge() {
    let total = 0;
    if (prefs.appBadge) {
      for (const c of state.chats.values()) {
        if (!c.isMuted && !c.isArchived) total += Math.max(0, Number(c.unreadCount) || 0);
      }
    }
    if ('setAppBadge' in navigator) {
      (total > 0 ? navigator.setAppBadge(total) : navigator.clearAppBadge()).catch(() => {});
    }
    state.swRegistration?.active?.postMessage({ type: 'FLUX_SET_BADGE', count: total });
  }

  function dispatchPwaNotification({ title, body, chatId, silent = false }) {
    if (typeof Notification === 'undefined' || Notification.permission !== 'granted') return;
    if (state.swRegistration?.active) {
      state.swRegistration.active.postMessage({ type: 'FLUX_SHOW_NOTIFICATION', title, body, chatId, silent });
      return;
    }
    try { new Notification(title, { body, icon: '/icons/icon-192.png', silent }); } catch { /* noop */ }
  }

  // ---- Parsing helpers ----
  function parseChatObject(cObj) {
    if (!cObj || typeof cObj !== 'object') return null;
    const id = String(cObj.id ?? '');
    if (!id) return null;
    const rawType = String(cObj.type || '').toUpperCase();
    let kind = 'DIALOG';
    if (rawType === 'CHANNEL') kind = 'CHANNEL';
    else if (rawType === 'CHAT' || rawType === 'GROUP') kind = 'GROUP';
    else if (id === '0') kind = 'SAVED';

    let peerUserId = null;
    if (kind === 'DIALOG' && cObj.participants && typeof cObj.participants === 'object') {
      peerUserId = Object.keys(cObj.participants).find((pid) => pid !== String(state.myUserId)) || null;
    }
    const peerUser = peerUserId ? state.usersById.get(peerUserId) : null;
    const meta = localChatMeta[id] || {};
    const title = kind === 'SAVED' ? 'Избранное' : (cObj.title || peerUser?.name || `Чат #${id}`);
    const lastMsg = cObj.lastMessage || null;
    const lastText = lastMsg ? (String(lastMsg.text || '').trim() || extractAttachmentSummary(lastMsg) || 'Сообщение') : '';
    const lastTimeMs = Number(lastMsg?.time || cObj.lastEventTime || cObj.modified || 0);
    const pinnedMsgObj = cObj.pinnedMessage || null;

    return {
      id,
      kind,
      title,
      description: String(cObj.description || ''),
      peerUserId,
      avatarUrl: extractSafeUrl(cObj.baseIconUrl || cObj.iconUrl || peerUser?.avatarUrl || ''),
      unreadCount: Math.max(0, Number(cObj.newMessages ?? cObj.unread ?? 0)),
      lastPreview: lastText,
      lastTimeMs,
      lastMessageId: lastMsg?.id != null ? String(lastMsg.id) : null,
      isPinned: meta.pinned !== undefined ? Boolean(meta.pinned) : Boolean(cObj.pinned || cObj.pinTime),
      isMuted: meta.muted !== undefined ? Boolean(meta.muted) : Boolean(cObj.muted),
      isArchived: Boolean(meta.archived),
      pinnedMessageId: pinnedMsgObj?.id ? String(pinnedMsgObj.id) : (cObj.pinnedMessageId ? String(cObj.pinnedMessageId) : null),
      pinnedMessageText: pinnedMsgObj?.text || (pinnedMsgObj ? extractAttachmentSummary(pinnedMsgObj) : '')
    };
  }

  function parseMessageObject(mObj, chatId) {
    if (!mObj || typeof mObj !== 'object') return null;
    const id = String(mObj.id ?? mObj.cid ?? '');
    if (!id) return null;
    const senderId = String(mObj.sender ?? '');
    const isOutgoing = Boolean(state.myUserId && senderId === String(state.myUserId));
    const user = state.usersById.get(senderId);
    const status = String(mObj.status || '').toUpperCase();
    const link = mObj.link || null;
    const replyPreview = link?.message ? {
      sender: state.usersById.get(String(link.message.sender ?? ''))?.name || 'Сообщение',
      text: String(link.message.text || extractAttachmentSummary(link.message) || 'Вложение')
    } : null;

    return {
      id,
      chatId: String(chatId),
      senderId,
      senderName: isOutgoing ? 'Вы' : (user?.name || 'Собеседник'),
      isOutgoing,
      text: String(mObj.text || ''),
      attaches: parseAttachments(mObj),
      mediaLabel: extractAttachmentSummary(mObj),
      reactions: parseReactions(mObj),
      replyPreview,
      isForwarded: link?.type === 'FORWARD',
      isEdited: Boolean(mObj.updateTime && Number(mObj.updateTime) > Number(mObj.time || 0)),
      timestampMs: Number(mObj.time || Date.now()),
      isDeletedByPeer: status === 'REMOVED' || status === 'DELETED'
    };
  }

  function upsertMessage(chatId, msg) {
    const cid = String(chatId);
    if (!state.messagesByChat.has(cid)) state.messagesByChat.set(cid, new Map());
    const bucket = state.messagesByChat.get(cid);
    const prev = bucket.get(String(msg.id));
    if (prev && prefs.editHistory && prev.text && msg.text && prev.text !== msg.text && !msg.isDeletedByPeer) {
      deletedDb.recordEditVersion(cid, msg.id, prev.text).catch(() => {});
    }
    bucket.set(String(msg.id), prev ? { ...prev, ...msg, attaches: msg.attaches.length ? msg.attaches : prev.attaches } : msg);
  }

  function mergeDeletedIntoMessages(chatId, list) {
    const byId = new Map(list.map((m) => [String(m.id), m]));
    for (const del of deletedDb.getForChat(chatId)) {
      const existing = byId.get(String(del.id));
      if (existing) {
        byId.set(String(del.id), {
          ...existing,
          text: existing.text || del.text,
          mediaLabel: existing.mediaLabel || del.mediaLabel,
          isDeletedByPeer: true,
          expiresAtMs: del.expiresAtMs,
          caughtBy: del.caughtBy
        });
      } else {
        byId.set(String(del.id), {
          id: String(del.id),
          chatId: String(del.chatId),
          senderId: '',
          senderName: del.senderName || 'Собеседник',
          isOutgoing: false,
          text: del.text || '',
          attaches: [],
          mediaLabel: del.mediaLabel || '',
          reactions: [],
          timestampMs: Number(del.timestampMs || del.deletedAtMs || Date.now()),
          isDeletedByPeer: true,
          expiresAtMs: del.expiresAtMs,
          caughtBy: del.caughtBy
        });
      }
    }
    return Array.from(byId.values()).sort((a, b) => (a.timestampMs || 0) - (b.timestampMs || 0));
  }

  // ---- Stories Bar & Fullscreen Story Viewer ----
  function renderStoriesStrip() {
    storiesStrip.textContent = '';

    // "+ Моя история"
    const addBtn = document.createElement('button');
    addBtn.type = 'button';
    addBtn.className = 'story-pill';
    const addRing = document.createElement('div');
    addRing.className = 'story-ring add-story';
    const addInner = document.createElement('div');
    addInner.className = 'story-ring-inner';
    addInner.textContent = '+';
    addRing.appendChild(addInner);
    const addLabel = document.createElement('span');
    addLabel.className = 'story-name';
    addLabel.textContent = 'История';
    addBtn.append(addRing, addLabel);
    addBtn.addEventListener('click', () => document.getElementById('storyFilePicker').click());
    storiesStrip.appendChild(addBtn);

    state.storiesByOwner.forEach((group, gIdx) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'story-pill';
      const ring = document.createElement('div');
      ring.className = `story-ring${group.allSeen ? ' seen' : ''}`;
      const inner = document.createElement('div');
      inner.className = 'story-ring-inner';
      if (group.avatarUrl) {
        const img = document.createElement('img');
        img.src = group.avatarUrl;
        img.alt = group.authorName;
        inner.appendChild(img);
      } else {
        inner.textContent = initialsFromTitle(group.authorName);
      }
      ring.appendChild(inner);
      const lbl = document.createElement('span');
      lbl.className = 'story-name';
      lbl.textContent = group.isMine ? 'Вы' : group.authorName;
      btn.append(ring, lbl);
      btn.addEventListener('click', () => openStoryViewer(gIdx, 0));
      storiesStrip.appendChild(btn);
    });
  }

  async function refreshStories() {
    try {
      const res = await client.fetchStoriesList();
      const rawList = Array.isArray(res?.stories) ? res.stories : (Array.isArray(res?.items) ? res.items : []);
      const grouped = new Map();
      for (const s of rawList) {
        if (!s || typeof s !== 'object') continue;
        const ownerId = String(s.ownerId ?? s.authorId ?? s.userId ?? '');
        if (!ownerId) continue;
        const u = state.usersById.get(ownerId);
        const attaches = parseAttachments(s);
        const photoUrl = extractSafeUrl(s.mediaUrl || s.url || s.photoUrl || attaches.find((a) => a.kind === 'PHOTO')?.url || '');
        const videoUrl = extractSafeUrl(s.videoUrl || '');
        const item = {
          id: String(s.id ?? s.storyId ?? ''),
          ownerId,
          mediaUrl: photoUrl || videoUrl,
          isVideo: Boolean(videoUrl && !photoUrl),
          caption: String(s.text || s.caption || ''),
          timeMs: Number(s.time || s.createdAt || Date.now()),
          seen: Boolean(s.seen || s.isViewed)
        };
        if (!grouped.has(ownerId)) {
          grouped.set(ownerId, {
            ownerId,
            isMine: ownerId === String(state.myUserId),
            authorName: ownerId === String(state.myUserId) ? 'Ваша история' : (u?.name || `ID ${ownerId}`),
            avatarUrl: u?.avatarUrl || '',
            items: []
          });
        }
        grouped.get(ownerId).items.push(item);
      }
      state.storiesByOwner = Array.from(grouped.values()).map((g) => ({
        ...g,
        allSeen: g.items.every((i) => i.seen)
      }));
      renderStoriesStrip();
    } catch {
      renderStoriesStrip();
    }
  }

  function openStoryViewer(groupIdx, itemIdx) {
    const group = state.storiesByOwner[groupIdx];
    if (!group || !group.items[itemIdx]) return;
    state.activeStoryGroupIdx = groupIdx;
    state.activeStoryItemIdx = itemIdx;
    const item = group.items[itemIdx];

    const overlay = document.getElementById('storyViewerOverlay');
    const bars = document.getElementById('storyProgressBars');
    bars.textContent = '';
    group.items.forEach((_, idx) => {
      const b = document.createElement('div');
      b.className = `story-progress-bar${idx < itemIdx ? ' done' : idx === itemIdx ? ' active' : ''}`;
      bars.appendChild(b);
    });

    document.getElementById('storyAuthorName').textContent = group.authorName;
    document.getElementById('storyMetaLine').textContent = formatShortTime(item.timeMs);
    const av = document.getElementById('storyAuthorAvatar');
    av.textContent = '';
    if (group.avatarUrl) {
      const img = document.createElement('img');
      img.src = group.avatarUrl;
      img.alt = group.authorName;
      av.appendChild(img);
    } else {
      av.textContent = initialsFromTitle(group.authorName);
    }

    const stage = document.getElementById('storyStage');
    stage.textContent = '';
    if (item.mediaUrl) {
      if (item.isVideo) {
        const v = document.createElement('video');
        v.src = item.mediaUrl;
        v.controls = true;
        v.autoplay = true;
        v.playsInline = true;
        stage.appendChild(v);
      } else {
        const img = document.createElement('img');
        img.src = item.mediaUrl;
        img.alt = 'История';
        stage.appendChild(img);
      }
    } else {
      const ph = document.createElement('div');
      ph.style.color = '#cbd5e1';
      ph.textContent = item.caption || 'История MAX';
      stage.appendChild(ph);
    }

    document.getElementById('storyCaption').textContent = item.caption || '';
    document.getElementById('storyStatsBtn').classList.toggle('hidden', !group.isMine);
    document.getElementById('storyDeleteBtn').classList.toggle('hidden', !group.isMine);
    overlay.classList.remove('hidden');

    if (!group.isMine && item.id) {
      item.seen = true;
      client.markStoryViewed(item.id, group.ownerId).catch(() => {});
    }
  }

  document.getElementById('closeStoryViewerBtn').addEventListener('click', () => {
    document.getElementById('storyViewerOverlay').classList.add('hidden');
    renderStoriesStrip();
  });
  document.getElementById('storyPrevBtn').addEventListener('click', () => {
    if (state.activeStoryItemIdx > 0) openStoryViewer(state.activeStoryGroupIdx, state.activeStoryItemIdx - 1);
    else if (state.activeStoryGroupIdx > 0) openStoryViewer(state.activeStoryGroupIdx - 1, 0);
  });
  document.getElementById('storyNextBtn').addEventListener('click', () => {
    const g = state.storiesByOwner[state.activeStoryGroupIdx];
    if (g && state.activeStoryItemIdx + 1 < g.items.length) openStoryViewer(state.activeStoryGroupIdx, state.activeStoryItemIdx + 1);
    else if (state.activeStoryGroupIdx + 1 < state.storiesByOwner.length) openStoryViewer(state.activeStoryGroupIdx + 1, 0);
    else document.getElementById('storyViewerOverlay').classList.add('hidden');
  });
  document.getElementById('storyDownloadBtn').addEventListener('click', () => {
    const item = state.storiesByOwner[state.activeStoryGroupIdx]?.items[state.activeStoryItemIdx];
    if (!item?.mediaUrl) return showToast('Нет медиафайла для скачивания');
    const a = document.createElement('a');
    a.href = item.mediaUrl;
    a.download = `flux-story-${item.id || Date.now()}.jpg`;
    a.target = '_blank';
    a.rel = 'noopener noreferrer';
    a.click();
  });
  document.getElementById('storyStatsBtn').addEventListener('click', async () => {
    const item = state.storiesByOwner[state.activeStoryGroupIdx]?.items[state.activeStoryItemIdx];
    if (!item?.id) return;
    try {
      const stats = await client.getStoryStats(item.id);
      const views = Number(stats?.viewsCount ?? stats?.views ?? 0);
      const reacts = Number(stats?.reactionsCount ?? stats?.likesCount ?? 0);
      showToast(`👁 Просмотры: ${views} • ❤️ Реакции: ${reacts}`);
    } catch {
      showToast('Статистика пока недоступна');
    }
  });
  document.getElementById('storyDeleteBtn').addEventListener('click', async () => {
    const g = state.storiesByOwner[state.activeStoryGroupIdx];
    const item = g?.items[state.activeStoryItemIdx];
    if (!item?.id) return;
    try {
      await client.deleteStory(item.id);
      g.items.splice(state.activeStoryItemIdx, 1);
      if (!g.items.length) state.storiesByOwner.splice(state.activeStoryGroupIdx, 1);
      document.getElementById('storyViewerOverlay').classList.add('hidden');
      renderStoriesStrip();
      showToast('История удалена');
    } catch (err) {
      showToast(err?.message || 'Не удалось удалить историю');
    }
  });
  document.getElementById('storyReactBar').addEventListener('click', async (e) => {
    const btn = e.target.closest('[data-emoji]');
    if (!btn) return;
    const g = state.storiesByOwner[state.activeStoryGroupIdx];
    const item = g?.items[state.activeStoryItemIdx];
    if (!item?.id) return;
    try {
      await client.reactToStory(item.id, g.ownerId, btn.dataset.emoji);
      showToast(`Реакция ${btn.dataset.emoji} отправлена`);
    } catch {
      showToast('Не удалось отправить реакцию');
    }
  });

  // ---- Chat List, Folders, Global Search & Contacts ----
  function renderChatList() {
    chatListEl.textContent = '';
    const q = state.search.trim().toLowerCase();
    const items = Array.from(state.chats.values())
      .filter((c) => {
        if (state.filter === 'ARCHIVED') return c.isArchived;
        if (c.isArchived && !q) return false;
        if (state.filter === 'UNREAD') return c.unreadCount > 0;
        if (['DIALOG', 'GROUP', 'CHANNEL'].includes(state.filter) && c.kind !== state.filter) return false;
        if (state.filter.startsWith('FOLDER:')) {
          const f = state.folders.find((x) => `FOLDER:${x.id}` === state.filter);
          if (f && Array.isArray(f.include) && f.include.length) {
            return f.include.map(String).includes(c.id);
          }
        }
        if (!q) return true;
        return c.title.toLowerCase().includes(q) || c.lastPreview.toLowerCase().includes(q);
      })
      .sort((a, b) => (a.isPinned !== b.isPinned ? (a.isPinned ? -1 : 1) : (b.lastTimeMs || 0) - (a.lastTimeMs || 0)));

    for (const chat of items) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = `chat-item${state.selectedChatId === chat.id ? ' selected' : ''}`;
      btn.addEventListener('click', () => openChat(chat.id));

      const avatar = document.createElement('div');
      avatar.className = 'avatar';
      if (chat.avatarUrl) {
        const img = document.createElement('img');
        img.src = chat.avatarUrl;
        img.alt = chat.title;
        img.loading = 'lazy';
        avatar.appendChild(img);
      } else {
        avatar.textContent = initialsFromTitle(chat.title);
      }
      if (chat.peerUserId && state.usersById.get(chat.peerUserId)?.isOnline) {
        const dot = document.createElement('span');
        dot.className = 'online-dot';
        avatar.appendChild(dot);
      }

      const meta = document.createElement('div');
      meta.className = 'chat-meta';
      const top = document.createElement('div');
      top.className = 'chat-top';
      const titleEl = document.createElement('div');
      titleEl.className = 'chat-title';
      titleEl.textContent = `${chat.isPinned ? '📌 ' : ''}${chat.isMuted ? '🔇 ' : ''}${chat.title}`;
      const timeEl = document.createElement('div');
      timeEl.className = 'chat-time';
      timeEl.textContent = formatShortTime(chat.lastTimeMs);
      top.append(titleEl, timeEl);

      const bottom = document.createElement('div');
      bottom.className = 'chat-bottom';
      const previewEl = document.createElement('div');
      previewEl.className = 'chat-preview';
      const typingText = state.typingByChat.get(chat.id);
      const draft = drafts[chat.id];
      previewEl.textContent = typingText
        ? `✍️ ${typingText}`
        : draft
          ? `Черновик: ${draft}`
          : (chat.lastPreview || 'Нет сообщений');
      bottom.appendChild(previewEl);

      if (chat.unreadCount > 0) {
        const pill = document.createElement('span');
        pill.className = `unread-pill${chat.isMuted ? ' muted' : ''}`;
        pill.textContent = chat.unreadCount > 99 ? '99+' : String(chat.unreadCount);
        bottom.appendChild(pill);
      }
      meta.append(top, bottom);
      btn.append(avatar, meta);
      chatListEl.appendChild(btn);
    }

    if (state.globalResults.length > 0) {
      const hdr = document.createElement('div');
      hdr.className = 'field-label';
      hdr.style.padding = '10px 10px 4px';
      hdr.textContent = 'Глобальный поиск MAX';
      chatListEl.appendChild(hdr);

      for (const r of state.globalResults) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'chat-item';
        const av = document.createElement('div');
        av.className = 'avatar';
        av.textContent = initialsFromTitle(r.title);
        const meta = document.createElement('div');
        meta.className = 'chat-meta';
        const t = document.createElement('div');
        t.className = 'chat-title';
        t.textContent = r.title;
        const p = document.createElement('div');
        p.className = 'chat-preview';
        p.textContent = r.sub || 'Нажмите чтобы открыть / присоединиться';
        meta.append(t, p);
        btn.append(av, meta);
        btn.addEventListener('click', async () => {
          try {
            if (r.chatId && state.chats.has(r.chatId)) return openChat(r.chatId);
            const joined = await client.joinChat(r.link || r.chatId);
            if (joined?.chat) {
              const parsed = parseChatObject(joined.chat);
              if (parsed) {
                state.chats.set(parsed.id, parsed);
                renderChatList();
                openChat(parsed.id);
              }
            }
          } catch (err) {
            showToast(err?.message || 'Не удалось открыть чат');
          }
        });
        chatListEl.appendChild(btn);
      }
    } else if (!items.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.textContent = q ? 'Ничего не найдено — нажмите 🌐 для глобального поиска MAX' : 'Чаты появятся после синхронизации';
      chatListEl.appendChild(empty);
    }
  }

  function renderContactsList() {
    contactsListEl.textContent = '';
    const contacts = Array.from(state.usersById.values())
      .filter((u) => u.id !== String(state.myUserId))
      .sort((a, b) => a.name.localeCompare(b.name, 'ru'));

    if (!contacts.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.textContent = 'Контакты появятся после синхронизации или поиска по номеру';
      contactsListEl.appendChild(empty);
      return;
    }

    for (const u of contacts) {
      const row = document.createElement('div');
      row.className = 'chat-item';
      const av = document.createElement('div');
      av.className = 'avatar';
      if (u.avatarUrl) {
        const img = document.createElement('img');
        img.src = u.avatarUrl;
        img.alt = u.name;
        av.appendChild(img);
      } else {
        av.textContent = initialsFromTitle(u.name);
      }
      const meta = document.createElement('div');
      meta.className = 'chat-meta';
      const t = document.createElement('div');
      t.className = 'chat-title';
      t.textContent = u.name;
      const p = document.createElement('div');
      p.className = 'chat-preview';
      p.textContent = u.phone || (u.isOnline ? 'в сети' : `ID ${u.id}`);
      meta.append(t, p);

      const chatBtn = document.createElement('button');
      chatBtn.type = 'button';
      chatBtn.className = 'btn btn-sm';
      chatBtn.textContent = 'Чат';
      chatBtn.addEventListener('click', () => {
        const existing = Array.from(state.chats.values()).find((c) => c.peerUserId === u.id);
        if (existing) {
          switchNavTab('chats');
          openChat(existing.id);
        } else {
          showToast('Начните диалог через поиск MAX или группу');
        }
      });

      row.append(av, meta, chatBtn);
      contactsListEl.appendChild(row);
    }
  }

  function renderDeletedVault(snapshot) {
    const records = snapshot?.records || deletedDb.records;
    const count = records.length;
    deletedNavBadge.textContent = count > 99 ? '99+' : String(count);
    deletedNavBadge.classList.toggle('hidden', count === 0);

    const modeTxt = deletedDb.storageMode === 'vercel_kv'
      ? 'Облачная БД (Vercel KV)'
      : 'Серверная синхронизация Vercel + IndexedDB';
    vaultSyncStatus.textContent = `${modeTxt} • Автоудаление через 3 дня`;
    serverSyncBadge.textContent = deletedDb.serverSyncEnabled
      ? 'Активен ✓ — ловит удалённые даже при выключенном iPhone (3 дня)'
      : 'Выключен — перехват работает только пока открыто приложение';

    vaultListEl.textContent = '';
    if (!records.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.textContent = 'Удалённых сообщений за последние 3 дня пока нет. Нажмите «🔄 Сервер», чтобы проверить новые удаления.';
      vaultListEl.appendChild(empty);
      return;
    }

    for (const item of records) {
      const card = document.createElement('article');
      card.className = 'vault-card';
      const meta = document.createElement('div');
      meta.className = 'vault-meta';
      const who = document.createElement('strong');
      who.style.color = 'var(--text)';
      who.textContent = `${item.chatTitle || 'Чат'} • ${item.senderName || 'Собеседник'}`;
      const when = document.createElement('span');
      when.textContent = formatShortTime(item.timestampMs);
      meta.append(who, when);

      const body = document.createElement('div');
      body.className = 'vault-text';
      body.textContent = [item.mediaLabel, item.text].filter(Boolean).join('\n') || '(без текста)';

      const foot = document.createElement('div');
      foot.style.display = 'flex';
      foot.style.justifyContent = 'space-between';
      foot.style.alignItems = 'center';
      foot.style.gap = '6px';

      const ttl = document.createElement('span');
      ttl.className = 'deleted-tag';
      ttl.textContent = `${item.caughtBy === 'server' ? '☁️ Сервер' : '📱 Клиент'} • ${formatRemainingTtl(item.expiresAtMs)}`;

      const rmBtn = document.createElement('button');
      rmBtn.type = 'button';
      rmBtn.className = 'btn btn-sm';
      rmBtn.textContent = 'Убрать';
      rmBtn.addEventListener('click', () => deletedDb.removeOne(item.chatId, item.id));

      foot.append(ttl, rmBtn);
      card.append(meta, body, foot);
      vaultListEl.appendChild(card);
    }
  }

  // ---- Resolve @username mention clicks ----
  async function handleMentionClick(handle) {
    const clean = String(handle || '').replace(/^@/, '').trim();
    if (!clean) return;
    showToast(`Открытие @${clean}…`);
    try {
      const res = await client.resolveLink(`https://max.ru/${clean}`);
      const cObj = res?.chat || res?.contact;
      if (res?.chat) {
        const parsed = parseChatObject(res.chat);
        if (parsed) {
          state.chats.set(parsed.id, parsed);
          renderChatList();
          openChat(parsed.id);
          return;
        }
      }
      if (cObj?.id) {
        const u = parseUserObject(cObj);
        if (u) state.usersById.set(u.id, u);
        const existing = Array.from(state.chats.values()).find((c) => c.peerUserId === String(cObj.id));
        if (existing) return openChat(existing.id);
      }
      const search = await client.publicSearch(clean, 5);
      const firstChat = Array.isArray(search?.chats) ? search.chats[0] : null;
      if (firstChat?.id) {
        const joined = await client.joinChat(firstChat.id);
        const parsed = parseChatObject(joined?.chat || firstChat);
        if (parsed) {
          state.chats.set(parsed.id, parsed);
          renderChatList();
          openChat(parsed.id);
          return;
        }
      }
      showToast(`@${clean} не найден в MAX`);
    } catch {
      showToast(`Не удалось перейти к @${clean}`);
    }
  }

  // ---- Active Chat Rendering ----
  function renderActiveChatMessages() {
    if (!state.selectedChatId) return;
    const cid = state.selectedChatId;
    const chat = state.chats.get(cid);
    if (!chat) return;

    activeChatTitle.textContent = chat.title;
    const typingText = state.typingByChat.get(cid);
    const peerOnline = chat.peerUserId && state.usersById.get(chat.peerUserId)?.isOnline;
    activeChatSub.textContent = typingText || (chat.kind === 'CHANNEL' ? 'Канал MAX' : chat.kind === 'GROUP' ? 'Группа MAX' : peerOnline ? 'в сети' : 'Личный чат MAX');

    activeChatAvatar.textContent = '';
    if (chat.avatarUrl) {
      const img = document.createElement('img');
      img.src = chat.avatarUrl;
      img.alt = chat.title;
      activeChatAvatar.appendChild(img);
    } else {
      activeChatAvatar.textContent = initialsFromTitle(chat.title);
    }

    if (chat.pinnedMessageId) {
      pinnedBannerText.textContent = `📌 ${chat.pinnedMessageText || 'Закреплённое сообщение'}`;
      pinnedBanner.classList.remove('hidden');
    } else {
      pinnedBanner.classList.add('hidden');
    }

    const baseList = Array.from(state.messagesByChat.get(cid)?.values() || []);
    const merged = mergeDeletedIntoMessages(cid, baseList);
    messagesListEl.textContent = '';

    if (!merged.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.textContent = 'История сообщений пуста';
      messagesListEl.appendChild(empty);
      return;
    }

    for (const msg of merged) {
      const row = document.createElement('div');
      row.className = `msg-row ${msg.isOutgoing ? 'out' : 'in'}`;

      const bubble = document.createElement('div');
      bubble.className = `msg-bubble${msg.isDeletedByPeer ? ' deleted-preserved' : ''}`;
      bubble.addEventListener('click', () => openMessageActionsSheet(cid, msg));

      if (!msg.isOutgoing && (chat.kind === 'GROUP' || chat.kind === 'CHANNEL')) {
        const sender = document.createElement('div');
        sender.className = 'msg-sender';
        sender.textContent = msg.senderName || 'Участник';
        bubble.appendChild(sender);
      }

      if (msg.isForwarded) {
        const fwd = document.createElement('div');
        fwd.style.fontSize = '11px';
        fwd.style.opacity = '0.8';
        fwd.style.marginBottom = '4px';
        fwd.textContent = '↪ Пересланное сообщение';
        bubble.appendChild(fwd);
      }

      if (msg.replyPreview) {
        const rp = document.createElement('div');
        rp.className = 'msg-reply-box';
        const rs = document.createElement('strong');
        rs.textContent = `${msg.replyPreview.sender}: `;
        rp.append(rs, document.createTextNode(msg.replyPreview.text.slice(0, 80)));
        bubble.appendChild(rp);
      }

      // Render attachments
      for (const att of (msg.attaches || [])) {
        if (att.kind === 'PHOTO' && att.url) {
          const img = document.createElement('img');
          img.className = 'msg-photo';
          img.src = att.url;
          img.alt = 'Фото';
          img.loading = 'lazy';
          img.addEventListener('click', (e) => {
            e.stopPropagation();
            openLightbox(att.url);
          });
          bubble.appendChild(img);
        } else if (att.kind === 'STICKER' && att.url) {
          const img = document.createElement('img');
          img.className = 'msg-sticker';
          img.src = att.url;
          img.alt = 'Стикер';
          bubble.appendChild(img);
        } else if (att.kind === 'VIDEO') {
          const vBtn = document.createElement('button');
          vBtn.type = 'button';
          vBtn.className = 'btn btn-sm';
          vBtn.style.marginBottom = '6px';
          vBtn.textContent = '▶️ Смотреть видео';
          vBtn.addEventListener('click', async (e) => {
            e.stopPropagation();
            try {
              const r = await client.getVideoPlayUrl(cid, msg.id, att.videoId, att.token);
              const playUrl = extractSafeUrl(r?.MP4_720 || r?.MP4_480 || r?.MP4_360 || r?.HLS || r?.url || '');
              if (playUrl) window.open(playUrl, '_blank', 'noopener,noreferrer');
              else showToast('Ссылка на видео недоступна');
            } catch {
              showToast('Не удалось загрузить видео');
            }
          });
          bubble.appendChild(vBtn);
        } else if (att.kind === 'AUDIO') {
          const wrap = document.createElement('div');
          wrap.style.marginBottom = '6px';
          if (att.url) {
            const audio = document.createElement('audio');
            audio.controls = true;
            audio.src = att.url;
            audio.style.maxWidth = '230px';
            audio.addEventListener('click', (e) => e.stopPropagation());
            wrap.appendChild(audio);
          } else {
            const lbl = document.createElement('div');
            lbl.textContent = '🎙 Голосовое сообщение';
            wrap.appendChild(lbl);
          }
          if (att.transcription) {
            const tr = document.createElement('div');
            tr.style.fontSize = '12px';
            tr.style.opacity = '0.88';
            tr.style.marginTop = '4px';
            tr.textContent = `📝 ${att.transcription}`;
            wrap.appendChild(tr);
          } else if (att.audioId) {
            const trBtn = document.createElement('button');
            trBtn.type = 'button';
            trBtn.className = 'btn btn-sm';
            trBtn.style.marginTop = '4px';
            trBtn.textContent = '📝 Расшифровать';
            trBtn.addEventListener('click', async (e) => {
              e.stopPropagation();
              try {
                await client.requestVoiceTranscription(cid, msg.id, att.audioId);
                showToast('Запрошена расшифровка речи…');
              } catch {
                showToast('Расшифровка недоступна');
              }
            });
            wrap.appendChild(trBtn);
          }
          bubble.appendChild(wrap);
        } else if (att.kind === 'FILE') {
          const fBtn = document.createElement('button');
          fBtn.type = 'button';
          fBtn.className = 'btn btn-sm';
          fBtn.style.marginBottom = '6px';
          fBtn.textContent = `📎 ${att.name}`;
          fBtn.addEventListener('click', async (e) => {
            e.stopPropagation();
            try {
              const r = await client.getFileDownloadUrl(cid, msg.id, att.fileId);
              const url = extractSafeUrl(r?.url || '');
              if (url) window.open(url, '_blank', 'noopener,noreferrer');
              else showToast('Файл недоступен');
            } catch {
              showToast('Не удалось скачать файл');
            }
          });
          bubble.appendChild(fBtn);
        } else if (att.kind === 'POLL') {
          const pBox = document.createElement('div');
          pBox.className = 'poll-box';
          const qEl = document.createElement('strong');
          qEl.textContent = `📊 ${att.question}`;
          pBox.appendChild(qEl);
          for (const opt of att.options) {
            const ob = document.createElement('button');
            ob.type = 'button';
            ob.className = 'poll-opt-btn';
            const ot = document.createElement('span');
            ot.textContent = opt.text;
            const oc = document.createElement('span');
            oc.textContent = String(opt.votes || 0);
            ob.append(ot, oc);
            ob.addEventListener('click', async (e) => {
              e.stopPropagation();
              try {
                await client.votePoll(cid, msg.id, att.pollId, opt.id);
                showToast('Голос учтён');
              } catch {
                showToast('Не удалось проголосовать');
              }
            });
            pBox.appendChild(ob);
          }
          bubble.appendChild(pBox);
        } else if (att.kind === 'KEYBOARD') {
          for (const kRow of att.rows) {
            const div = document.createElement('div');
            div.className = 'kb-row';
            for (const b of kRow) {
              const kb = document.createElement('button');
              kb.type = 'button';
              kb.className = 'kb-btn';
              kb.textContent = b.text;
              kb.addEventListener('click', async (e) => {
                e.stopPropagation();
                if (b.url) window.open(b.url, '_blank', 'noopener,noreferrer');
                else if (b.payload) {
                  await client.sendBotCallback(cid, msg.id, b.payload).catch(() => {});
                  showToast('Команда отправлена боту');
                }
              });
              div.appendChild(kb);
            }
            bubble.appendChild(div);
          }
        }
      }

      if (msg.text || (!msg.attaches?.length && msg.mediaLabel)) {
        const textDiv = document.createElement('div');
        renderRichTextInto(textDiv, msg.text || msg.mediaLabel, handleMentionClick);
        bubble.appendChild(textDiv);
      }

      if (msg.reactions?.length) {
        const rRow = document.createElement('div');
        rRow.className = 'reactions-row';
        for (const r of msg.reactions) {
          const rc = document.createElement('button');
          rc.type = 'button';
          rc.className = `reaction-chip${r.mine ? ' mine' : ''}`;
          rc.textContent = `${r.emoji} ${r.count}`;
          rc.addEventListener('click', async (e) => {
            e.stopPropagation();
            try {
              if (r.mine) await client.removeReaction(cid, msg.id);
              else await client.setReaction(cid, msg.id, r.emoji);
            } catch { /* noop */ }
          });
          rRow.appendChild(rc);
        }
        bubble.appendChild(rRow);
      }

      const foot = document.createElement('div');
      foot.className = 'msg-foot';
      if (msg.isDeletedByPeer) {
        const tag = document.createElement('span');
        tag.className = 'deleted-tag';
        tag.textContent = `Удалено • ${msg.expiresAtMs ? formatRemainingTtl(msg.expiresAtMs) : '3 дн.'}`;
        foot.appendChild(tag);
      }
      const editHist = deletedDb.getEditHistory(cid, msg.id);
      if (msg.isEdited || editHist.length > 0) {
        const ed = document.createElement('span');
        ed.className = 'edited-tag';
        ed.textContent = editHist.length ? `изм. (${editHist.length})` : 'изм.';
        ed.addEventListener('click', (e) => {
          e.stopPropagation();
          openEditHistorySheet(editHist, msg.text);
        });
        foot.appendChild(ed);
      }
      const ts = document.createElement('span');
      ts.textContent = formatShortTime(msg.timestampMs);
      foot.appendChild(ts);

      bubble.appendChild(foot);
      row.appendChild(bubble);
      messagesListEl.appendChild(row);
    }
    messagesListEl.scrollTop = messagesListEl.scrollHeight;
  }

  function openLightbox(url) {
    document.getElementById('lightboxImg').src = url;
    document.getElementById('lightboxDownloadLink').href = url;
    document.getElementById('lightboxOverlay').classList.remove('hidden');
  }
  document.getElementById('closeLightboxBtn').addEventListener('click', () => {
    document.getElementById('lightboxOverlay').classList.add('hidden');
  });

  function openEditHistorySheet(versions, currentText) {
    openDynamicSheet('История редактирования', (body) => {
      for (const v of versions) {
        const card = document.createElement('div');
        card.className = 'setting-row';
        card.style.flexDirection = 'column';
        card.style.alignItems = 'flex-start';
        const t = document.createElement('small');
        t.textContent = `До ${formatShortTime(v.editedAtMs)}`;
        const txt = document.createElement('div');
        txt.textContent = v.text;
        card.append(t, txt);
        body.appendChild(card);
      }
      const cur = document.createElement('div');
      cur.className = 'setting-row';
      cur.style.flexDirection = 'column';
      cur.style.alignItems = 'flex-start';
      const ct = document.createElement('small');
      ct.textContent = 'Текущая версия';
      const ctx = document.createElement('strong');
      ctx.textContent = currentText || '(пусто)';
      cur.append(ct, ctx);
      body.appendChild(cur);
    });
  }

  function openMessageActionsSheet(chatId, msg) {
    openDynamicSheet('Действия с сообщением', (body, close) => {
      const reactBar = document.createElement('div');
      reactBar.className = 'emoji-bar';
      for (const em of QUICK_REACTIONS) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'emoji-btn';
        b.textContent = em;
        b.addEventListener('click', async () => {
          close();
          await client.setReaction(chatId, msg.id, em).catch(() => {});
          showToast(`Реакция ${em}`);
        });
        reactBar.appendChild(b);
      }
      body.appendChild(reactBar);

      const addAction = (label, fn, danger = false) => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = `btn${danger ? ' btn-danger' : ''}`;
        btn.style.justifyContent = 'flex-start';
        btn.textContent = label;
        btn.addEventListener('click', () => { close(); fn(); });
        body.appendChild(btn);
      };

      addAction('↩️ Ответить', () => {
        state.editingMsg = null;
        state.replyTo = msg;
        replyEditTitle.textContent = `Ответ (${msg.senderName}):`;
        replyEditPreview.textContent = msg.text || msg.mediaLabel || 'Сообщение';
        replyEditBar.classList.remove('hidden');
        messageInput.focus();
      });

      addAction('↪️ Переслать в другой чат', () => openForwardPicker(chatId, msg));

      if (msg.text) {
        addAction('📋 Скопировать текст', async () => {
          try { await navigator.clipboard.writeText(msg.text); showToast('Скопировано'); } catch { /* noop */ }
        });
      }

      addAction('📌 Закрепить в чате', async () => {
        try {
          await client.pinMessage(chatId, msg.id);
          const c = state.chats.get(chatId);
          if (c) { c.pinnedMessageId = msg.id; c.pinnedMessageText = msg.text || msg.mediaLabel; }
          renderActiveChatMessages();
          showToast('Сообщение закреплено');
        } catch { showToast('Нет прав для закрепления'); }
      });

      if (msg.isOutgoing && msg.text) {
        addAction('✏️ Редактировать', () => {
          state.replyTo = null;
          state.editingMsg = msg;
          replyEditTitle.textContent = 'Редактирование:';
          replyEditPreview.textContent = msg.text;
          replyEditBar.classList.remove('hidden');
          messageInput.value = msg.text;
          messageInput.focus();
        });
      }

      const hist = deletedDb.getEditHistory(chatId, msg.id);
      if (hist.length > 0) {
        addAction(`🕘 История изменений (${hist.length})`, () => openEditHistorySheet(hist, msg.text));
      }

      addAction('🗑️ Удалить у себя', async () => {
        await client.deleteMessages(chatId, [msg.id], true).catch(() => {});
        state.messagesByChat.get(chatId)?.delete(msg.id);
        renderActiveChatMessages();
      }, true);

      if (msg.isOutgoing) {
        addAction('🗑️ Удалить для всех', async () => {
          await client.deleteMessages(chatId, [msg.id], false).catch(() => {});
          state.messagesByChat.get(chatId)?.delete(msg.id);
          renderActiveChatMessages();
        }, true);
      }
    });
  }

  function openForwardPicker(fromChatId, msg) {
    openDynamicSheet('Переслать в чат…', (body, close) => {
      for (const chat of state.chats.values()) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'chat-item';
        b.textContent = chat.title;
        b.addEventListener('click', async () => {
          close();
          try {
            await client.sendMessage(chat.id, '', { forwardChatId: fromChatId, forwardMessageId: msg.id });
            showToast(`Переслано в «${chat.title}»`);
          } catch (err) {
            showToast(err?.message || 'Ошибка пересылки');
          }
        });
        body.appendChild(b);
      }
    });
  }

  async function openChat(chatId) {
    const cid = String(chatId);
    if (!state.chats.has(cid)) return;
    state.selectedChatId = cid;
    state.replyTo = null;
    state.editingMsg = null;
    replyEditBar.classList.add('hidden');
    messengerWorkspace.classList.add('chat-open');
    emptyChatState.classList.add('hidden');
    activeChatView.classList.remove('hidden');
    messageInput.value = drafts[cid] || '';
    renderChatList();
    renderActiveChatMessages();

    const chat = state.chats.get(cid);
    if (!prefs.ghostRead && chat && chat.unreadCount > 0) {
      chat.unreadCount = 0;
      renderChatList();
      updateAppBadge();
      client.markChatRead(cid, chat.lastMessageId).catch(() => {});
    }

    try {
      const hist = await client.fetchChatHistory(cid, Date.now(), 40);
      for (const mObj of (hist?.messages || [])) {
        const parsed = parseMessageObject(mObj, cid);
        if (parsed) upsertMessage(cid, parsed);
      }
      if (state.selectedChatId === cid) renderActiveChatMessages();
    } catch { /* noop */ }
  }

  // ---- Chat Info / Group / Channel Management ----
  async function openChatInfoSheet() {
    const cid = state.selectedChatId;
    const chat = state.chats.get(cid);
    if (!chat) return;

    openDynamicSheet(chat.title, (body, close) => {
      const meta = localChatMeta[cid] || {};
      const toggleRow = (label, active, onClick) => {
        const r = document.createElement('div');
        r.className = 'setting-row';
        const s = document.createElement('strong');
        s.textContent = label;
        const t = document.createElement('button');
        t.type = 'button';
        t.className = `toggle${active ? ' on' : ''}`;
        t.addEventListener('click', () => { onClick(); close(); openChatInfoSheet(); });
        r.append(s, t);
        body.appendChild(r);
      };

      toggleRow('📌 Закрепить чат вверху', chat.isPinned, () => {
        chat.isPinned = !chat.isPinned;
        localChatMeta[cid] = { ...meta, pinned: chat.isPinned };
        saveLocalChatMeta();
        renderChatList();
      });

      toggleRow('🔇 Без звука', chat.isMuted, () => {
        chat.isMuted = !chat.isMuted;
        localChatMeta[cid] = { ...meta, muted: chat.isMuted };
        saveLocalChatMeta();
        renderChatList();
        updateAppBadge();
      });

      toggleRow('📦 В архиве', chat.isArchived, () => {
        chat.isArchived = !chat.isArchived;
        localChatMeta[cid] = { ...meta, archived: chat.isArchived };
        saveLocalChatMeta();
        renderChatList();
      });

      if (chat.description) {
        const d = document.createElement('div');
        d.className = 'setting-row';
        d.textContent = chat.description;
        body.appendChild(d);
      }

      const membersBox = document.createElement('div');
      membersBox.style.display = 'flex';
      membersBox.style.flexDirection = 'column';
      membersBox.style.gap = '6px';
      body.appendChild(membersBox);

      if (chat.kind === 'GROUP' || chat.kind === 'CHANNEL') {
        client.fetchChatMembers(cid, 25).then((res) => {
          const list = Array.isArray(res?.members) ? res.members : [];
          if (!list.length) return;
          const lbl = document.createElement('div');
          lbl.className = 'field-label';
          lbl.textContent = `Участники (${list.length})`;
          membersBox.appendChild(lbl);
          for (const m of list.slice(0, 15)) {
            const u = parseUserObject(m.contact || m);
            if (!u) continue;
            const item = document.createElement('div');
            item.className = 'setting-row';
            item.textContent = u.name;
            membersBox.appendChild(item);
          }
        }).catch(() => {});
      }

      const clearBtn = document.createElement('button');
      clearBtn.type = 'button';
      clearBtn.className = 'btn btn-danger';
      clearBtn.textContent = '🧹 Очистить историю';
      clearBtn.addEventListener('click', async () => {
        close();
        await client.clearChatHistory(cid).catch(() => {});
        state.messagesByChat.delete(cid);
        renderActiveChatMessages();
        showToast('История очищена');
      });
      body.appendChild(clearBtn);

      if (chat.kind === 'GROUP' || chat.kind === 'CHANNEL') {
        const leaveBtn = document.createElement('button');
        leaveBtn.type = 'button';
        leaveBtn.className = 'btn btn-danger';
        leaveBtn.textContent = '🚪 Покинуть чат / канал';
        leaveBtn.addEventListener('click', async () => {
          close();
          await client.leaveChat(cid).catch(() => {});
          state.chats.delete(cid);
          state.selectedChatId = null;
          messengerWorkspace.classList.remove('chat-open');
          renderChatList();
          showToast('Вы вышли из чата');
        });
        body.appendChild(leaveBtn);
      } else if (chat.peerUserId) {
        const blkBtn = document.createElement('button');
        blkBtn.type = 'button';
        blkBtn.className = 'btn btn-danger';
        blkBtn.textContent = '🚫 Заблокировать собеседника';
        blkBtn.addEventListener('click', async () => {
          close();
          await client.blockContact(chat.peerUserId).catch(() => {});
          showToast('Пользователь заблокирован');
        });
        body.appendChild(blkBtn);
      }
    });
  }

  // ---- Navigation Tabs ----
  function switchNavTab(name) {
    document.querySelectorAll('.nav-tab').forEach((b) => b.classList.toggle('active', b.dataset.nav === name));
    document.getElementById('tabPaneChats').classList.toggle('hidden', name !== 'chats');
    document.getElementById('tabPaneContacts').classList.toggle('hidden', name !== 'contacts');
    document.getElementById('tabPaneDeleted').classList.toggle('hidden', name !== 'deleted');
    document.getElementById('tabPaneSettings').classList.toggle('hidden', name !== 'settings');
    if (name === 'contacts') renderContactsList();
    if (name === 'deleted') renderDeletedVault();
    if (name === 'settings') refreshSettingsUi();
  }
  document.querySelectorAll('.nav-tab').forEach((b) => b.addEventListener('click', () => switchNavTab(b.dataset.nav)));

  // ---- Multi-Account Storage ----
  function getSavedAccounts() {
    return readJson(STORAGE.ACCOUNTS, []);
  }
  function saveCurrentAccountSlot(user, token) {
    if (!token || !user?.id) return;
    const list = getSavedAccounts().filter((a) => a.id !== user.id);
    list.unshift({ id: user.id, name: user.name, phone: user.phone || '', token });
    writeJson(STORAGE.ACCOUNTS, list.slice(0, 6));
  }
  function renderSavedAccountsQuick() {
    const list = getSavedAccounts();
    const wrap = document.getElementById('savedAccountsQuick');
    const container = document.getElementById('savedAccountsQuickList');
    wrap.classList.toggle('hidden', list.length === 0);
    container.textContent = '';
    for (const acc of list) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'btn btn-sm';
      btn.style.justifyContent = 'space-between';
      btn.textContent = `${acc.name}${acc.phone ? ` (${acc.phone})` : ''}`;
      btn.addEventListener('click', () => completeAuthToken(acc.token));
      container.appendChild(btn);
    }
  }

  // ---- Hydrate Contacts, Folders, Stickers ----
  async function hydrateAfterLogin() {
    const missing = [];
    for (const c of state.chats.values()) {
      if (c.peerUserId && !state.usersById.has(c.peerUserId)) {
        const n = Number(c.peerUserId);
        if (Number.isFinite(n) && n > 0) missing.push(n);
      }
    }
    if (missing.length) {
      try {
        const res = await client.fetchContacts(missing.slice(0, 80));
        for (const cObj of (res?.contacts || [])) {
          const u = parseUserObject(cObj);
          if (u) state.usersById.set(u.id, u);
        }
        for (const c of state.chats.values()) {
          if (c.peerUserId && state.usersById.has(c.peerUserId)) {
            const u = state.usersById.get(c.peerUserId);
            if (c.title.startsWith('Чат #')) c.title = u.name;
            if (!c.avatarUrl && u.avatarUrl) c.avatarUrl = u.avatarUrl;
          }
        }
        renderChatList();
        renderActiveChatMessages();
      } catch { /* noop */ }
    }

    client.fetchFolders().then((res) => {
      const list = Array.isArray(res?.folders) ? res.folders : [];
      state.folders = list;
      const row = document.getElementById('chatFilterRow');
      row.querySelectorAll('[data-folder-chip="1"]').forEach((n) => n.remove());
      for (const f of list) {
        if (!f?.id || !f?.title) continue;
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'filter-chip';
        btn.dataset.filter = `FOLDER:${f.id}`;
        btn.dataset.folderChip = '1';
        btn.textContent = f.title;
        row.appendChild(btn);
      }
    }).catch(() => {});

    client.fetchStickers().then((res) => {
      state.stickers = Array.isArray(res?.stickers) ? res.stickers.slice(0, 48) : [];
    }).catch(() => {});

    refreshStories();
  }

  // ---- Wire DeletedMessagesManager ----
  deletedDb.subscribe((snap) => {
    renderDeletedVault(snap);
    if (state.selectedChatId) renderActiveChatMessages();
  });

  // ---- Wire MAX WebSocket Events ----
  client.on('status', ({ state: st }) => updateConnectionUi(st));

  client.on('login', async (payload) => {
    updateConnectionUi('online');
    showAuthError('');
    authSection.classList.add('hidden');
    messengerWorkspace.classList.remove('hidden');
    document.getElementById('newChatBtn').classList.remove('hidden');
    document.getElementById('openQrIdBtn').classList.remove('hidden');
    document.getElementById('lockNowBtn').classList.toggle('hidden', !prefs.pin);

    const me = parseUserObject(payload?.profile?.contact || payload?.profile);
    if (me) {
      state.myUserId = me.id;
      state.usersById.set(me.id, me);
      settingsProfileName.textContent = me.name;
      accountSummary.textContent = me.phone || `ID ${me.id}`;
      saveCurrentAccountSlot(me, client.sessionToken);
    }

    for (const cObj of (payload?.contacts || [])) {
      const u = parseUserObject(cObj);
      if (u) state.usersById.set(u.id, u);
    }

    state.chats.clear();
    for (const cObj of (payload?.chats || [])) {
      const chat = parseChatObject(cObj);
      if (chat) {
        state.chats.set(chat.id, chat);
        if (cObj.lastMessage) {
          const last = parseMessageObject(cObj.lastMessage, chat.id);
          if (last) upsertMessage(chat.id, last);
        }
      }
    }

    renderChatList();
    updateAppBadge();
    hydrateAfterLogin();

    // Auto-register server-side offline deleted message sync (works even when iPhone is turned off!)
    await deletedDb.init(state.myUserId, client.sessionToken, {
      autoServerSync: prefs.serverSync,
      deviceId: client.deviceId
    });

    const urlChat = new URLSearchParams(window.location.search).get('chat');
    if (urlChat && state.chats.has(urlChat)) openChat(urlChat);
  });

  client.on('push', async ({ opcode, payload }) => {
    if (opcode === OP.NOTIF_MESSAGE) {
      const chatId = String(payload?.chatId ?? '');
      const mObj = payload?.message;
      if (!chatId || !mObj) return;
      const msg = parseMessageObject(mObj, chatId);
      if (!msg) return;

      if (msg.isDeletedByPeer) {
        const existing = state.messagesByChat.get(chatId)?.get(msg.id);
        const chat = state.chats.get(chatId);
        if (existing) {
          await deletedDb.saveDeletedMessages([{
            id: existing.id,
            chatId,
            chatTitle: chat?.title || 'Чат',
            senderName: existing.senderName,
            text: existing.text,
            mediaLabel: existing.mediaLabel,
            timestampMs: existing.timestampMs,
            deletedAtMs: Date.now()
          }]);
        }
        renderActiveChatMessages();
        return;
      }

      state.typingByChat.delete(chatId);
      upsertMessage(chatId, msg);
      const chat = state.chats.get(chatId) || {
        id: chatId,
        kind: 'DIALOG',
        title: msg.senderName || `Чат #${chatId}`,
        avatarUrl: '',
        unreadCount: 0,
        lastPreview: '',
        lastTimeMs: 0,
        isPinned: false,
        isMuted: false,
        isArchived: false
      };
      chat.lastPreview = msg.text || msg.mediaLabel || 'Сообщение';
      chat.lastTimeMs = msg.timestampMs;
      chat.lastMessageId = msg.id;

      const viewing = document.visibilityState === 'visible' && state.selectedChatId === chatId;
      if (!msg.isOutgoing) {
        if (viewing && !prefs.ghostRead) {
          chat.unreadCount = 0;
          client.markChatRead(chatId, msg.id).catch(() => {});
        } else {
          chat.unreadCount = (chat.unreadCount || 0) + 1;
          if (!chat.isMuted) {
            dispatchPwaNotification({
              title: chat.title,
              body: chat.kind === 'DIALOG' ? chat.lastPreview : `${msg.senderName}: ${chat.lastPreview}`,
              chatId,
              silent: chat.kind === 'CHANNEL'
            });
          }
        }
      }
      state.chats.set(chatId, chat);
      renderChatList();
      if (state.selectedChatId === chatId) renderActiveChatMessages();
      updateAppBadge();
      return;
    }

    if (opcode === OP.NOTIF_TYPING) {
      const chatId = String(payload?.chatId ?? '');
      if (!chatId || String(payload?.userId) === String(state.myUserId)) return;
      state.typingByChat.set(chatId, 'печатает…');
      renderChatList();
      if (state.selectedChatId === chatId) renderActiveChatMessages();
      setTimeout(() => {
        state.typingByChat.delete(chatId);
        renderChatList();
        if (state.selectedChatId === chatId) renderActiveChatMessages();
      }, 4500);
      return;
    }

    if (opcode === OP.NOTIF_PRESENCE && payload?.presence) {
      for (const [uid, p] of Object.entries(payload.presence)) {
        const u = state.usersById.get(uid);
        if (u) u.isOnline = Boolean(p?.seen === 0 || p?.online);
      }
      renderChatList();
      return;
    }

    if (opcode === OP.NOTIF_CHAT && payload?.chat) {
      const updated = parseChatObject(payload.chat);
      if (!updated) return;
      const prev = state.chats.get(updated.id);
      state.chats.set(updated.id, prev ? { ...prev, ...updated } : updated);
      if (payload.chat.lastMessage) {
        const parsed = parseMessageObject(payload.chat.lastMessage, updated.id);
        if (parsed) upsertMessage(updated.id, parsed);
      }
      renderChatList();
      updateAppBadge();
      return;
    }

    if (opcode === OP.NOTIF_MSG_DELETE) {
      const chatId = String(payload?.chatId ?? '');
      if (!chatId) return;
      const ids = [...(payload.messageIds || []), ...(payload.ids || [])].map(String);
      const chat = state.chats.get(chatId);
      const chatMsgs = state.messagesByChat.get(chatId);
      const archive = [];
      for (const mid of ids) {
        const ex = chatMsgs?.get(mid);
        if (ex) {
          ex.isDeletedByPeer = true;
          archive.push({
            id: ex.id,
            chatId,
            chatTitle: chat?.title || 'Чат',
            senderName: ex.senderName,
            text: ex.text,
            mediaLabel: ex.mediaLabel,
            timestampMs: ex.timestampMs,
            deletedAtMs: Date.now()
          });
        }
      }
      if (archive.length) {
        await deletedDb.saveDeletedMessages(archive);
        if (state.selectedChatId === chatId) renderActiveChatMessages();
      }
      return;
    }

    if ((opcode === OP.NOTIF_MSG_REACTIONS_CHANGED || opcode === OP.NOTIF_REACTION) && payload?.chatId) {
      const cid = String(payload.chatId);
      const mid = String(payload.messageId || '');
      const m = state.messagesByChat.get(cid)?.get(mid);
      if (m && payload.reactionInfo) {
        m.reactions = parseReactions({ reactionInfo: payload.reactionInfo });
        if (state.selectedChatId === cid) renderActiveChatMessages();
      }
      return;
    }

    if (opcode === OP.NOTIF_TRANSCRIPTION_RESULT && payload?.text) {
      showToast(`📝 ${String(payload.text).slice(0, 120)}`);
      return;
    }

    if (opcode === OP.NOTIF_STORY || opcode === OP.NOTIF_STORIES_UPDATE) {
      refreshStories();
    }
  });

  // ---- Auth UI Wiring ----
  const tabAuthPhone = document.getElementById('tabAuthPhone');
  const tabAuthQr = document.getElementById('tabAuthQr');
  const phoneAuthPane = document.getElementById('phoneAuthPane');
  const qrAuthPane = document.getElementById('qrAuthPane');
  const stepPhone = document.getElementById('stepPhone');
  const stepCode = document.getElementById('stepCode');
  const stepPassword = document.getElementById('stepPassword');
  const stepRegister = document.getElementById('stepRegister');

  const stopQrPolling = () => {
    if (state.qrPollTimer) { clearInterval(state.qrPollTimer); state.qrPollTimer = null; }
  };

  function completeAuthToken(token) {
    stopQrPolling();
    try { localStorage.setItem(STORAGE.ACTIVE_TOKEN, token); } catch { /* noop */ }
    client.setSavedToken(token);
    return client.loginWithToken(token);
  }

  tabAuthPhone.addEventListener('click', () => {
    stopQrPolling();
    tabAuthPhone.classList.add('active');
    tabAuthQr.classList.remove('active');
    phoneAuthPane.classList.remove('hidden');
    qrAuthPane.classList.add('hidden');
    showAuthError('');
  });

  tabAuthQr.addEventListener('click', () => {
    tabAuthQr.classList.add('active');
    tabAuthPhone.classList.remove('active');
    qrAuthPane.classList.remove('hidden');
    phoneAuthPane.classList.add('hidden');
    showAuthError('');
  });

  document.getElementById('sendCodeBtn').addEventListener('click', async () => {
    const phone = document.getElementById('phoneInput').value.trim();
    if (phone.length < 8) return showAuthError('Введите корректный номер телефона');
    showAuthError('');
    try {
      const res = await client.requestSmsCode(phone);
      state.authTokenTemp = res?.token || null;
      if (!state.authTokenTemp) throw new Error('MAX не вернул токен подтверждения');
      stepPhone.classList.add('hidden');
      stepCode.classList.remove('hidden');
      document.getElementById('codeInput').focus();
    } catch (err) {
      showAuthError(err?.message || 'Ошибка отправки SMS. Попробуйте вход по QR.');
    }
  });

  document.getElementById('backToPhoneBtn').addEventListener('click', () => {
    stepCode.classList.add('hidden');
    stepPassword.classList.add('hidden');
    stepRegister.classList.add('hidden');
    stepPhone.classList.remove('hidden');
    showAuthError('');
  });

  document.getElementById('verifyCodeBtn').addEventListener('click', async () => {
    const code = document.getElementById('codeInput').value.trim();
    if (!code || !state.authTokenTemp) return showAuthError('Введите код из SMS');
    showAuthError('');
    try {
      const res = await client.verifySmsCode(state.authTokenTemp, code);
      const loginToken = res?.tokenAttrs?.LOGIN?.token || res?.token;
      const regToken = res?.tokenAttrs?.REGISTER?.token;
      if (loginToken) {
        await completeAuthToken(loginToken);
      } else if (res?.passwordChallenge || res?.trackId) {
        state.authTrackId = res.trackId || res?.passwordChallenge?.trackId;
        stepCode.classList.add('hidden');
        stepPassword.classList.remove('hidden');
      } else if (regToken) {
        state.authTokenTemp = regToken;
        stepCode.classList.add('hidden');
        stepRegister.classList.remove('hidden');
      } else {
        throw new Error('Требуется дополнительное подтверждение в MAX');
      }
    } catch (err) {
      showAuthError(err?.message || 'Неверный SMS-код');
    }
  });

  document.getElementById('verifyPasswordBtn').addEventListener('click', async () => {
    const pwd = document.getElementById('passwordInput').value;
    if (!pwd || !state.authTrackId) return showAuthError('Введите пароль 2FA');
    try {
      const res = await client.verifyTwoFactorPassword(state.authTrackId, pwd);
      const loginToken = res?.tokenAttrs?.LOGIN?.token || res?.token;
      if (!loginToken) throw new Error('Неверный пароль 2FA');
      await completeAuthToken(loginToken);
    } catch (err) { showAuthError(err?.message || 'Ошибка 2FA'); }
  });

  document.getElementById('finishRegisterBtn').addEventListener('click', async () => {
    const fn = document.getElementById('regFirstName').value.trim();
    const ln = document.getElementById('regLastName').value.trim();
    if (!fn || !state.authTokenTemp) return showAuthError('Введите имя');
    try {
      const res = await client.registerProfile(state.authTokenTemp, fn, ln);
      const token = res?.token || res?.tokenAttrs?.LOGIN?.token;
      if (!token) throw new Error('Не удалось завершить регистрацию');
      await completeAuthToken(token);
    } catch (err) { showAuthError(err?.message || 'Ошибка регистрации'); }
  });

  document.getElementById('requestQrBtn').addEventListener('click', async () => {
    stopQrPolling();
    showAuthError('');
    const qrStatus = document.getElementById('qrStatusText');
    const qrWrap = document.getElementById('qrCanvasContainer');
    const qrLinkBox = document.getElementById('qrLinkBox');
    qrStatus.textContent = 'Генерация QR-кода MAX…';
    try {
      const res = await client.requestQrAuth();
      const qrLink = extractSafeUrl(res?.qrLink || res?.url || '');
      const trackId = String(res?.trackId || '');
      if (!qrLink || !trackId) throw new Error('MAX не вернул QR-ссылку');

      renderQrToCanvas(document.getElementById('qrAuthCanvas'), qrLink, 210);
      qrWrap.classList.remove('hidden');
      document.getElementById('qrLinkInput').value = qrLink;
      document.getElementById('qrOpenExternalLink').href = qrLink;
      qrLinkBox.classList.remove('hidden');
      qrStatus.textContent = 'Отсканируйте QR в MAX (Настройки → Устройства) или откройте ссылку';

      state.qrPollTimer = setInterval(async () => {
        try {
          const poll = await client.pollQrAuth(trackId);
          const directToken = poll?.tokenAttrs?.LOGIN?.token || poll?.token;
          if (directToken) return completeAuthToken(directToken);
          if (poll?.status?.loginAvailable) {
            const conf = await client.confirmQrLogin(trackId);
            const finalToken = conf?.tokenAttrs?.LOGIN?.token || conf?.token;
            if (finalToken) return completeAuthToken(finalToken);
          }
        } catch (e) {
          if (String(e?.message || '').toLowerCase().includes('expired')) {
            stopQrPolling();
            qrStatus.textContent = 'Срок QR-кода истёк — обновите код.';
          }
        }
      }, Math.max(2000, Number(res?.pollingInterval || 3000)));
    } catch (err) {
      qrStatus.textContent = 'Ошибка получения QR-кода';
      showAuthError(err?.message || 'Ошибка QR-входа');
    }
  });

  document.getElementById('qrCopyBtn').addEventListener('click', async () => {
    const val = document.getElementById('qrLinkInput').value;
    if (!val) return;
    try { await navigator.clipboard.writeText(val); showToast('Ссылка скопирована'); } catch { /* noop */ }
  });

  // ---- Chat Actions, Composer, Media, Stickers, Voice ----
  document.getElementById('chatSearchInput').addEventListener('input', (e) => {
    state.search = e.target.value || '';
    if (!state.search.trim()) state.globalResults = [];
    renderChatList();
  });

  document.getElementById('globalSearchBtn').addEventListener('click', async () => {
    const q = state.search.trim();
    if (q.length < 2) return showToast('Введите минимум 2 символа для поиска');
    try {
      const res = await client.publicSearch(q, 15);
      const found = [];
      for (const c of (res?.chats || [])) {
        found.push({ chatId: String(c.id), title: c.title || `Чат #${c.id}`, sub: c.type || 'MAX', link: c.link || '' });
      }
      state.globalResults = found;
      renderChatList();
      if (!found.length) showToast('В глобальном поиске MAX ничего не найдено');
    } catch { showToast('Ошибка глобального поиска'); }
  });

  document.getElementById('chatFilterRow').addEventListener('click', (e) => {
    const btn = e.target.closest('.filter-chip');
    if (!btn) return;
    state.filter = btn.dataset.filter || 'ALL';
    document.querySelectorAll('#chatFilterRow .filter-chip').forEach((c) => c.classList.toggle('active', c === btn));
    renderChatList();
  });

  document.getElementById('findByPhoneBtn').addEventListener('click', async () => {
    const q = document.getElementById('contactPhoneInput').value.trim();
    if (!q) return;
    try {
      const res = await client.searchByPhone(q);
      const u = parseUserObject(res?.contact);
      if (u) {
        state.usersById.set(u.id, u);
        renderContactsList();
        showToast(`Найден: ${u.name}`);
      } else {
        showToast('Пользователь с таким номером не найден');
      }
    } catch { showToast('Не удалось найти по номеру'); }
  });

  document.getElementById('backToListBtn').addEventListener('click', () => {
    messengerWorkspace.classList.remove('chat-open');
    state.selectedChatId = null;
    renderChatList();
  });

  document.getElementById('openChatInfoBtn').addEventListener('click', openChatInfoSheet);
  document.getElementById('activeChatAvatar').addEventListener('click', openChatInfoSheet);
  document.getElementById('activeChatHeaderInfo').addEventListener('click', openChatInfoSheet);

  document.getElementById('unpinBannerBtn').addEventListener('click', async (e) => {
    e.stopPropagation();
    if (!state.selectedChatId) return;
    await client.pinMessage(state.selectedChatId, 0).catch(() => {});
    const c = state.chats.get(state.selectedChatId);
    if (c) { c.pinnedMessageId = null; c.pinnedMessageText = ''; }
    renderActiveChatMessages();
  });

  // In-chat search
  const inChatSearchBar = document.getElementById('inChatSearchBar');
  document.getElementById('toggleChatSearchBtn').addEventListener('click', () => {
    inChatSearchBar.classList.toggle('hidden');
    if (!inChatSearchBar.classList.contains('hidden')) document.getElementById('inChatSearchInput').focus();
  });
  document.getElementById('closeChatSearchBtn').addEventListener('click', () => inChatSearchBar.classList.add('hidden'));
  document.getElementById('runChatSearchBtn').addEventListener('click', async () => {
    const q = document.getElementById('inChatSearchInput').value.trim();
    if (!q || !state.selectedChatId) return;
    try {
      const res = await client.searchInChat(state.selectedChatId, q, 25);
      const list = Array.isArray(res?.messages) ? res.messages : [];
      openDynamicSheet(`Найдено в чате (${list.length})`, (body) => {
        if (!list.length) {
          body.textContent = 'Совпадений не найдено';
          return;
        }
        for (const mObj of list) {
          const parsed = parseMessageObject(mObj, state.selectedChatId);
          if (!parsed) continue;
          const row = document.createElement('div');
          row.className = 'setting-row';
          row.style.flexDirection = 'column';
          row.style.alignItems = 'flex-start';
          const hdr = document.createElement('small');
          hdr.textContent = `${parsed.senderName} • ${formatShortTime(parsed.timestampMs)}`;
          const txt = document.createElement('div');
          txt.textContent = parsed.text || parsed.mediaLabel;
          row.append(hdr, txt);
          body.appendChild(row);
        }
      });
    } catch { showToast('Ошибка поиска в чате'); }
  });

  document.getElementById('cancelReplyEditBtn').addEventListener('click', () => {
    state.replyTo = null;
    state.editingMsg = null;
    replyEditBar.classList.add('hidden');
    messageInput.value = '';
  });

  let lastTypingSent = 0;
  messageInput.addEventListener('input', () => {
    if (!state.selectedChatId) return;
    const val = messageInput.value;
    if (val) drafts[state.selectedChatId] = val;
    else delete drafts[state.selectedChatId];
    saveDrafts();
    if (!prefs.ghostTyping && Date.now() - lastTypingSent > 3500) {
      lastTypingSent = Date.now();
      client.sendTyping(state.selectedChatId, 'TEXT').catch(() => {});
    }
  });

  document.getElementById('composerForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const text = messageInput.value.trim();
    if (!text || !state.selectedChatId) return;
    const cid = state.selectedChatId;
    messageInput.value = '';
    delete drafts[cid];
    saveDrafts();

    try {
      if (state.editingMsg) {
        const target = state.editingMsg;
        state.editingMsg = null;
        replyEditBar.classList.add('hidden');
        await client.editMessage(cid, target.id, text);
        if (prefs.editHistory) await deletedDb.recordEditVersion(cid, target.id, target.text);
        target.text = text;
        target.isEdited = true;
        renderActiveChatMessages();
        return;
      }

      const replyToId = state.replyTo?.id || null;
      state.replyTo = null;
      replyEditBar.classList.add('hidden');
      const res = await client.sendMessage(cid, text, { replyToId });
      if (res?.message) {
        const parsed = parseMessageObject(res.message, cid);
        if (parsed) upsertMessage(cid, parsed);
      } else {
        upsertMessage(cid, {
          id: `tmp-${Date.now()}`,
          chatId: cid,
          senderId: String(state.myUserId || ''),
          senderName: 'Вы',
          isOutgoing: true,
          text,
          attaches: [],
          mediaLabel: '',
          reactions: [],
          timestampMs: Date.now(),
          isDeletedByPeer: false
        });
      }
      renderActiveChatMessages();
    } catch (err) {
      messageInput.value = text;
      showToast(err?.message || 'Не удалось отправить');
    }
  });

  // Attach Menu (Photo Editor, Sticker Creator, File)
  document.getElementById('attachMenuBtn').addEventListener('click', () => {
    if (!state.selectedChatId) return;
    openDynamicSheet('Прикрепить медиа', (body, close) => {
      const add = (label, pickerId) => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'btn';
        b.style.justifyContent = 'flex-start';
        b.textContent = label;
        b.addEventListener('click', () => { close(); document.getElementById(pickerId).click(); });
        body.appendChild(b);
      };
      add('📷 Фото + встроенный редактор flux', 'photoFilePicker');
      add('✨ Создать свой стикер из фото', 'stickerFilePicker');
      add('📎 Отправить файл / документ', 'anyFilePicker');
    });
  });

  document.getElementById('photoFilePicker').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !state.selectedChatId) return;
    const cid = state.selectedChatId;
    await mediaEditorModal.open(file, 'photo', 'Редактор фото flux', 'Отправить фото', async (blob, caption) => {
      showToast('Загрузка фото в MAX…');
      const { token } = await client.uploadPhotoBlob(blob, 'flux-photo.jpg');
      const res = await client.sendMessage(cid, caption, { attaches: [{ _type: 'PHOTO', photoToken: token }] });
      if (res?.message) upsertMessage(cid, parseMessageObject(res.message, cid));
      renderActiveChatMessages();
      showToast('Фото отправлено');
    });
  });

  document.getElementById('stickerFilePicker').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !state.selectedChatId) return;
    const cid = state.selectedChatId;
    await mediaEditorModal.open(file, 'sticker', 'Конструктор стикеров flux', 'Отправить стикер', async (blob) => {
      showToast('Отправка стикера…');
      const { token } = await client.uploadPhotoBlob(blob, 'flux-sticker.png');
      const res = await client.sendMessage(cid, '', { attaches: [{ _type: 'PHOTO', photoToken: token }] });
      if (res?.message) upsertMessage(cid, parseMessageObject(res.message, cid));
      renderActiveChatMessages();
      showToast('Стикер отправлен');
    });
  });

  document.getElementById('storyFilePicker').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    await mediaEditorModal.open(file, 'story', 'Редактор истории flux', 'Опубликовать историю', async (blob, caption) => {
      showToast('Публикация истории…');
      const { token } = await client.uploadPhotoBlob(blob, 'flux-story.jpg');
      await client.publishPhotoStory(token, caption);
      await refreshStories();
      showToast('История опубликована!');
    });
  });

  document.getElementById('anyFilePicker').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file || !state.selectedChatId) return;
    const cid = state.selectedChatId;
    try {
      showToast(`Загрузка «${file.name}»…`);
      const { fileId, token } = await client.uploadFileBlob(file, file.name);
      await client.sendMessage(cid, '', { attaches: [{ _type: 'FILE', fileId, token }] });
      showToast('Файл отправлен');
    } catch (err) {
      showToast(err?.message || 'Ошибка отправки файла');
    }
  });

  // Sticker & Emoji Picker
  document.getElementById('stickerPickerBtn').addEventListener('click', () => {
    openDynamicSheet('Эмодзи и стикеры', (body, close) => {
      const emojis = ['😀', '😂', '❤️', '🔥', '👍', '😍', '🙏', '🎉', '😎', '🤔', '😭', '✨', '💯', '🚀'];
      const eBar = document.createElement('div');
      eBar.className = 'emoji-bar';
      for (const em of emojis) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'emoji-btn';
        b.textContent = em;
        b.addEventListener('click', () => { messageInput.value += em; messageInput.focus(); close(); });
        eBar.appendChild(b);
      }
      body.appendChild(eBar);

      if (state.stickers.length) {
        const grid = document.createElement('div');
        grid.style.display = 'grid';
        grid.style.gridTemplateColumns = 'repeat(4, 1fr)';
        grid.style.gap = '8px';
        for (const s of state.stickers) {
          const url = extractSafeUrl(s.url || s.previewUrl || s.baseUrl || '');
          if (!url || !s.id) continue;
          const sb = document.createElement('button');
          sb.type = 'button';
          sb.className = 'btn';
          sb.style.padding = '6px';
          const img = document.createElement('img');
          img.src = url;
          img.alt = 'Стикер';
          img.style.width = '56px';
          img.style.height = '56px';
          img.style.objectFit = 'contain';
          sb.appendChild(img);
          sb.addEventListener('click', async () => {
            close();
            if (!state.selectedChatId) return;
            await client.sendMessage(state.selectedChatId, '', { attaches: [{ _type: 'STICKER', stickerId: Number(s.id) }] }).catch(() => {});
          });
          grid.appendChild(sb);
        }
        body.appendChild(grid);
      }
    });
  });

  // Voice Message Recording
  const voiceRecBtn = document.getElementById('voiceRecBtn');
  voiceRecBtn.addEventListener('click', async () => {
    if (!state.selectedChatId) return;
    if (!state.isRecordingVoice) {
      try {
        await voiceRecorder.start();
        state.isRecordingVoice = true;
        voiceRecBtn.classList.add('recording');
        voiceRecBtn.textContent = '⏹';
        showToast('Запись голосового… нажмите ⏹ чтобы отправить');
      } catch (err) {
        showToast(err?.message || 'Нет доступа к микрофону');
      }
    } else {
      state.isRecordingVoice = false;
      voiceRecBtn.classList.remove('recording');
      voiceRecBtn.textContent = '🎙';
      try {
        const { blob } = await voiceRecorder.stop();
        const cid = state.selectedChatId;
        showToast('Отправка голосового…');
        const { fileId, token } = await client.uploadFileBlob(blob, 'voice.ogg');
        await client.sendMessage(cid, '🎙 Голосовое сообщение', { attaches: [{ _type: 'FILE', fileId, token }] });
        showToast('Голосовое отправлено');
      } catch (err) {
        showToast(err?.message || 'Ошибка отправки голосового');
      }
    }
  });

  // ---- Header & Settings Actions ----
  document.getElementById('closeDynamicSheetBtn').addEventListener('click', closeDynamicSheet);
  document.getElementById('dynamicSheet').addEventListener('click', (e) => {
    if (e.target.id === 'dynamicSheet') closeDynamicSheet();
  });

  document.getElementById('openQrIdBtn').addEventListener('click', () => {
    openDigitalIdAndQrSheet(state.usersById.get(String(state.myUserId)));
  });

  document.getElementById('lockNowBtn').addEventListener('click', () => pinCtrl.lock());

  document.getElementById('newChatBtn').addEventListener('click', () => {
    openDynamicSheet('Создать группу или канал', (body, close) => {
      const titleInput = document.createElement('input');
      titleInput.className = 'text-input';
      titleInput.placeholder = 'Название группы или канала';

      const typeTabs = document.createElement('div');
      typeTabs.className = 'auth-tabs';
      let isChannel = false;
      const gBtn = document.createElement('button');
      gBtn.type = 'button';
      gBtn.className = 'platform-tab active';
      gBtn.textContent = 'Группа';
      const cBtn = document.createElement('button');
      cBtn.type = 'button';
      cBtn.className = 'platform-tab';
      cBtn.textContent = 'Канал';
      gBtn.addEventListener('click', () => { isChannel = false; gBtn.classList.add('active'); cBtn.classList.remove('active'); });
      cBtn.addEventListener('click', () => { isChannel = true; cBtn.classList.add('active'); gBtn.classList.remove('active'); });
      typeTabs.append(gBtn, cBtn);

      const createBtn = document.createElement('button');
      createBtn.type = 'button';
      createBtn.className = 'btn btn-primary';
      createBtn.textContent = 'Создать';
      createBtn.addEventListener('click', async () => {
        const title = titleInput.value.trim();
        if (!title) return showToast('Введите название');
        try {
          const res = await client.createChat(title, [], isChannel);
          close();
          if (res?.chat) {
            const parsed = parseChatObject(res.chat);
            if (parsed) {
              state.chats.set(parsed.id, parsed);
              renderChatList();
              openChat(parsed.id);
            }
          }
          showToast('Создано!');
        } catch (err) { showToast(err?.message || 'Не удалось создать'); }
      });

      body.append(typeTabs, titleInput, createBtn);
    });
  });

  document.getElementById('syncVaultBtn').addEventListener('click', async () => {
    const btn = document.getElementById('syncVaultBtn');
    btn.disabled = true;
    btn.textContent = '⏳…';
    const res = await deletedDb.triggerServerSyncNow();
    btn.disabled = false;
    btn.textContent = '🔄 Сервер';
    showToast(res?.caughtCount ? `Найдено удалённых: ${res.caughtCount}` : 'Синхронизация с сервером завершена');
  });

  function refreshSettingsUi() {
    pinStatusLabel.textContent = prefs.pin ? 'Установлен (4 цифры) ✓' : 'Не установлен';
    document.getElementById('lockNowBtn').classList.toggle('hidden', !prefs.pin);
    if (typeof Notification === 'undefined') notifPermStatus.textContent = 'Не поддерживается браузером';
    else if (Notification.permission === 'granted') notifPermStatus.textContent = 'Разрешены ✓ (активны для PWA)';
    else if (Notification.permission === 'denied') notifPermStatus.textContent = 'Запрещены в настройках устройства';
    else notifPermStatus.textContent = 'Нажмите «Вкл» для уведомлений MAX';
  }

  function bindToggle(id, key, onAfter) {
    const el = document.getElementById(id);
    const sync = () => el.classList.toggle('on', Boolean(prefs[key]));
    sync();
    el.addEventListener('click', async () => {
      prefs[key] = !prefs[key];
      savePrefs();
      sync();
      if (onAfter) await onAfter(prefs[key]);
    });
  }

  bindToggle('toggleServerSync', 'serverSync', async (on) => {
    if (on && client.sessionToken) {
      await deletedDb.registerServerSync(client.sessionToken, client.deviceId);
      showToast('Серверный перехват удалённых (3 дня) включён');
    } else {
      await deletedDb.disableServerSync();
      showToast('Серверный перехват отключён');
    }
  });
  bindToggle('toggleGhostRead', 'ghostRead');
  bindToggle('toggleGhostTyping', 'ghostTyping');
  bindToggle('toggleEditHistory', 'editHistory');
  bindToggle('toggleAppBadge', 'appBadge', updateAppBadge);

  document.getElementById('enableNotifBtn').addEventListener('click', async () => {
    if (typeof Notification === 'undefined') return;
    const perm = await Notification.requestPermission();
    refreshSettingsUi();
    if (perm !== 'granted') return;
    if (state.swRegistration) {
      if ('periodicSync' in state.swRegistration) {
        state.swRegistration.periodicSync.register('flux-bg-sync', { minInterval: 15 * 60 * 1000 }).catch(() => {});
      }
      if ('pushManager' in state.swRegistration && deletedDb.syncKey) {
        try {
          const cfg = await (await fetch('/api/web-push')).json();
          if (cfg?.vapidPublicKey) {
            const sub = await state.swRegistration.pushManager.subscribe({
              userVisibleOnly: true,
              applicationServerKey: urlBase64ToUint8Array(cfg.vapidPublicKey)
            });
            await fetch('/api/web-push', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json', 'X-Flux-Sync-Key': deletedDb.syncKey, 'X-Requested-With': 'flux-pwa' },
              body: JSON.stringify({ subscription: sub.toJSON(), platform: detectPlatform() })
            });
          }
        } catch { /* noop */ }
      }
    }
    showToast('Уведомления PWA включены!');
  });

  document.getElementById('testNotifBtn').addEventListener('click', () => {
    dispatchPwaNotification({
      title: 'flux • MAX',
      body: 'Уведомления PWA работают! Удалённые сообщения защищены сервером (3 дня).',
      chatId: state.selectedChatId || null
    });
  });

  document.getElementById('openAppearanceBtn').addEventListener('click', () => openAppearanceSheet(prefs, savePrefs));

  document.getElementById('setupPinBtn').addEventListener('click', () => {
    openDynamicSheet('Код-пароль (PIN)', (body, close) => {
      const setBtn = document.createElement('button');
      setBtn.type = 'button';
      setBtn.className = 'btn btn-primary';
      setBtn.textContent = prefs.pin ? 'Изменить PIN-код' : 'Установить PIN-код';
      setBtn.addEventListener('click', () => {
        close();
        pinCtrl.promptSet((pin) => {
          prefs.pin = pin;
          savePrefs();
          refreshSettingsUi();
          showToast('PIN-код установлен');
        });
      });
      body.appendChild(setBtn);
      if (prefs.pin) {
        const rm = document.createElement('button');
        rm.type = 'button';
        rm.className = 'btn btn-danger';
        rm.textContent = 'Отключить PIN-код';
        rm.addEventListener('click', () => {
          prefs.pin = '';
          savePrefs();
          refreshSettingsUi();
          close();
          showToast('PIN-код отключён');
        });
        body.appendChild(rm);
      }
    });
  });

  document.getElementById('editProfileBtn').addEventListener('click', () => {
    const me = state.usersById.get(String(state.myUserId)) || {};
    openDynamicSheet('Редактировать профиль', (body, close) => {
      const fn = document.createElement('input');
      fn.className = 'text-input';
      fn.placeholder = 'Имя';
      fn.value = me.firstName || me.name || '';
      const ln = document.createElement('input');
      ln.className = 'text-input';
      ln.placeholder = 'Фамилия';
      ln.value = me.lastName || '';
      const bio = document.createElement('input');
      bio.className = 'text-input';
      bio.placeholder = 'О себе';
      bio.value = me.description || '';

      const avBtn = document.createElement('button');
      avBtn.type = 'button';
      avBtn.className = 'btn';
      avBtn.textContent = '🖼️ Изменить и обрезать аватарку';
      avBtn.addEventListener('click', () => { close(); document.getElementById('avatarFilePicker').click(); });

      const saveBtn = document.createElement('button');
      saveBtn.type = 'button';
      saveBtn.className = 'btn btn-primary';
      saveBtn.textContent = 'Сохранить профиль';
      saveBtn.addEventListener('click', async () => {
        try {
          await client.updateProfile(fn.value, ln.value, bio.value);
          me.firstName = fn.value.trim();
          me.lastName = ln.value.trim();
          me.name = [me.firstName, me.lastName].filter(Boolean).join(' ') || me.name;
          me.description = bio.value.trim();
          settingsProfileName.textContent = me.name;
          close();
          showToast('Профиль обновлён');
        } catch (err) { showToast(err?.message || 'Ошибка сохранения профиля'); }
      });

      body.append(fn, ln, bio, avBtn, saveBtn);
    });
  });

  document.getElementById('avatarFilePicker').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const me = state.usersById.get(String(state.myUserId)) || {};
    await mediaEditorModal.open(file, 'avatar', 'Обрезка аватарки flux', 'Установить аватарку', async (blob) => {
      showToast('Загрузка аватарки…');
      const { token } = await client.uploadPhotoBlob(blob, 'avatar.jpg');
      await client.updateProfile(me.firstName || me.name || 'User', me.lastName || '', me.description || '', token);
      showToast('Аватарка обновлена!');
    });
  });

  document.getElementById('openSessionsBtn').addEventListener('click', async () => {
    openDynamicSheet('Активные сессии MAX', async (body) => {
      body.textContent = 'Загрузка списка устройств…';
      try {
        const res = await client.fetchActiveSessions();
        const sessions = Array.isArray(res?.sessions) ? res.sessions : [];
        body.textContent = '';
        if (!sessions.length) {
          body.textContent = 'Список сессий пуст';
        } else {
          for (const s of sessions) {
            const row = document.createElement('div');
            row.className = 'setting-row';
            const left = document.createElement('div');
            const st = document.createElement('strong');
            st.textContent = s.client || s.deviceName || 'Устройство MAX';
            const sm = document.createElement('small');
            sm.textContent = `${s.location || ''} ${s.current ? '• текущая' : ''}`.trim();
            left.append(st, sm);
            row.appendChild(left);
            body.appendChild(row);
          }
        }
        const closeAll = document.createElement('button');
        closeAll.type = 'button';
        closeAll.className = 'btn btn-danger';
        closeAll.textContent = 'Завершить все другие сессии';
        closeAll.addEventListener('click', async () => {
          await client.closeOtherSessions().catch(() => {});
          showToast('Другие сессии завершены');
        });
        body.appendChild(closeAll);
      } catch {
        body.textContent = 'Не удалось загрузить сессии';
      }
    });
  });

  document.getElementById('openAccountsBtn').addEventListener('click', () => {
    openDynamicSheet('Аккаунты MAX', (body, close) => {
      const list = getSavedAccounts();
      for (const acc of list) {
        const row = document.createElement('div');
        row.className = 'setting-row';
        const left = document.createElement('div');
        const st = document.createElement('strong');
        st.textContent = acc.name;
        const sm = document.createElement('small');
        sm.textContent = acc.id === String(state.myUserId) ? 'Активный аккаунт' : (acc.phone || `ID ${acc.id}`);
        left.append(st, sm);
        const sw = document.createElement('button');
        sw.type = 'button';
        sw.className = 'btn btn-sm';
        sw.textContent = acc.id === String(state.myUserId) ? 'Активен' : 'Выбрать';
        sw.disabled = acc.id === String(state.myUserId);
        sw.addEventListener('click', () => {
          close();
          client.disconnect();
          completeAuthToken(acc.token).catch(() => showToast('Не удалось переключить аккаунт'));
        });
        row.append(left, sw);
        body.appendChild(row);
      }
      const addBtn = document.createElement('button');
      addBtn.type = 'button';
      addBtn.className = 'btn btn-primary';
      addBtn.textContent = '➕ Добавить ещё аккаунт';
      addBtn.addEventListener('click', () => {
        close();
        messengerWorkspace.classList.add('hidden');
        authSection.classList.remove('hidden');
        renderSavedAccountsQuick();
      });
      body.appendChild(addBtn);
    });
  });

  document.getElementById('logoutBtn').addEventListener('click', () => {
    stopQrPolling();
    deletedDb.disableServerSync().catch(() => {});
    try { localStorage.removeItem(STORAGE.ACTIVE_TOKEN); } catch { /* noop */ }
    client.setSavedToken(null);
    client.disconnect();
    state.chats.clear();
    state.messagesByChat.clear();
    state.selectedChatId = null;
    messengerWorkspace.classList.add('hidden');
    authSection.classList.remove('hidden');
    document.getElementById('newChatBtn').classList.add('hidden');
    document.getElementById('openQrIdBtn').classList.add('hidden');
    renderSavedAccountsQuick();
    updateAppBadge();
  });

  // Wakeup auto-reconnect + server deleted-messages pull (critical for iOS standalone PWA!)
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') {
      if (client.sessionToken && !client.authenticated) client.connect().catch(() => {});
      if (prefs.serverSync && deletedDb.syncKey) deletedDb.triggerServerSyncNow().catch(() => {});
    }
  });

  // Bootstrap saved session
  renderSavedAccountsQuick();
  await deletedDb.loadLocalAndPrune();
  const savedToken = (() => {
    try { return localStorage.getItem(STORAGE.ACTIVE_TOKEN); } catch { return null; }
  })();
  if (savedToken) {
    client.setSavedToken(savedToken);
    client.connect().catch(() => showAuthError('Не удалось восстановить сессию MAX. Войдите снова.'));
  } else {
    client.connect().catch(() => {});
  }
}

if (isStandalonePwa()) initStandaloneMessenger();
else initInstallGate();
