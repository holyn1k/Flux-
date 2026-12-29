import { extractSafeUrl } from './max-ws.js';
import { renderQrToCanvas } from './qr-gen.js';
import { MEDIA_FILTERS } from './media-editor.js';

export const QUICK_REACTIONS = ['❤️', '👍', '🔥', '😂', '😮', '😢', '👎'];
export const ACCENT_PRESETS = [
  { id: 'flux_pastel', label: 'flux Пастель', hex: '#83C7E8', lightHex: '#1A73E8' },
  { id: 'm3_expressive', label: 'M3 Expressive', hex: '#C5B8FF', lightHex: '#5B4BDB' },
  { id: 'meadow_mint', label: 'Морской бриз', hex: '#82E2AE', lightHex: '#1E8E68' },
  { id: 'sunset_peach', label: 'Персик', hex: '#F3A683', lightHex: '#D2623D' },
  { id: 'lavender_sky', label: 'Лаванда', hex: '#ABA9FF', lightHex: '#5A58E8' },
  { id: 'rose_quartz', label: 'Кварц', hex: '#F49AB9', lightHex: '#D0467A' }
];

function isLightHex(hex) {
  const clean = String(hex || '').replace('#', '');
  if (clean.length !== 6) return false;
  const r = parseInt(clean.slice(0, 2), 16) / 255;
  const g = parseInt(clean.slice(2, 4), 16) / 255;
  const b = parseInt(clean.slice(4, 6), 16) / 255;
  return (0.299 * r + 0.587 * g + 0.114 * b) > 0.56;
}

export function showToast(msg) {
  const el = document.getElementById('toast');
  if (!el) return;
  el.textContent = String(msg || '');
  el.classList.remove('hidden');
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.add('hidden'), 2600);
}

export function applyThemePrefs(prefs) {
  document.body.classList.remove('theme-oled', 'theme-light');
  const isLight = prefs.theme === 'light';
  if (prefs.theme === 'oled') document.body.classList.add('theme-oled');
  else if (isLight) document.body.classList.add('theme-light');

  const preset = ACCENT_PRESETS.find((p) => p.hex.toLowerCase() === String(prefs.accent || '').toLowerCase() || p.lightHex.toLowerCase() === String(prefs.accent || '').toLowerCase());
  const primary = preset ? (isLight ? preset.lightHex : preset.hex) : (prefs.accent || (isLight ? '#1A73E8' : '#83C7E8'));
  const onPrimary = isLightHex(primary) ? '#082947' : '#FFFFFF';
  document.documentElement.style.setProperty('--primary', primary);
  document.documentElement.style.setProperty('--accent', primary);
  document.documentElement.style.setProperty('--on-primary', onPrimary);
  document.documentElement.style.setProperty('--primary-container', isLight ? `color-mix(in srgb, ${primary} 15%, transparent)` : `color-mix(in srgb, ${primary} 22%, transparent)`);
  document.documentElement.style.setProperty('--msg-font-size', `${Number(prefs.fontSize) || 14.5}px`);

  const metaTheme = document.querySelector('meta[name="theme-color"]');
  if (metaTheme) {
    metaTheme.setAttribute('content', isLight ? '#EBEEF7' : (prefs.theme === 'oled' ? '#000000' : '#0F1218'));
  }
}

export function openDynamicSheet(title, buildBodyFn) {
  const sheet = document.getElementById('dynamicSheet');
  const titleEl = document.getElementById('dynamicSheetTitle');
  const bodyEl = document.getElementById('dynamicSheetBody');
  titleEl.textContent = title;
  bodyEl.textContent = '';
  buildBodyFn(bodyEl, () => sheet.classList.add('hidden'));
  sheet.classList.remove('hidden');
}

export function closeDynamicSheet() {
  document.getElementById('dynamicSheet')?.classList.add('hidden');
}

/**
 * Safely renders text with clickable @username mentions and https:// links using pure DOM nodes.
 */
export function renderRichTextInto(container, text, onMentionClick) {
  const raw = String(text || '');
  const tokenRe = /(https:\/\/[^\s<>]+|@[a-zA-Z0-9_]{3,32})/g;
  let lastIndex = 0;
  let m;
  while ((m = tokenRe.exec(raw)) !== null) {
    if (m.index > lastIndex) {
      container.appendChild(document.createTextNode(raw.slice(lastIndex, m.index)));
    }
    const token = m[0];
    if (token.startsWith('https://')) {
      const safe = extractSafeUrl(token);
      if (safe) {
        const a = document.createElement('a');
        a.className = 'msg-link';
        a.href = safe;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';
        a.textContent = token;
        a.addEventListener('click', (e) => e.stopPropagation());
        container.appendChild(a);
      } else {
        container.appendChild(document.createTextNode(token));
      }
    } else if (token.startsWith('@')) {
      const span = document.createElement('span');
      span.className = 'msg-link';
      span.textContent = token;
      span.addEventListener('click', (e) => {
        e.stopPropagation();
        if (onMentionClick) onMentionClick(token);
      });
      container.appendChild(span);
    }
    lastIndex = m.index + token.length;
  }
  if (lastIndex < raw.length) {
    container.appendChild(document.createTextNode(raw.slice(lastIndex)));
  }
}

export function openDigitalIdAndQrSheet(currentUser) {
  openDynamicSheet('Мой QR-код и Цифровой ID', (body) => {
    const uid = currentUser?.id || '0';
    const name = currentUser?.name || 'Пользователь MAX';
    const profileUrl = `https://max.ru/u/${encodeURIComponent(uid)}`;

    const box = document.createElement('div');
    box.className = 'qr-box';
    const wrap = document.createElement('div');
    wrap.className = 'qr-canvas-wrap';
    const canvas = document.createElement('canvas');
    renderQrToCanvas(canvas, profileUrl, 210);
    wrap.appendChild(canvas);

    const title = document.createElement('strong');
    title.textContent = name;
    const sub = document.createElement('div');
    sub.style.fontSize = '12.5px';
    sub.style.color = 'var(--text-muted)';
    sub.textContent = profileUrl;

    const btnRow = document.createElement('div');
    btnRow.style.display = 'flex';
    btnRow.style.gap = '8px';
    btnRow.style.flexWrap = 'wrap';
    btnRow.style.justifyContent = 'center';

    const copyBtn = document.createElement('button');
    copyBtn.type = 'button';
    copyBtn.className = 'btn btn-primary btn-sm';
    copyBtn.textContent = 'Скопировать ссылку';
    copyBtn.addEventListener('click', async () => {
      try { await navigator.clipboard.writeText(profileUrl); showToast('Ссылка скопирована'); } catch { /* noop */ }
    });

    const gosuslugi = document.createElement('a');
    gosuslugi.className = 'btn btn-sm';
    gosuslugi.href = 'https://www.gosuslugi.ru/';
    gosuslugi.target = '_blank';
    gosuslugi.rel = 'noopener noreferrer';
    gosuslugi.textContent = '🪪 Цифровой ID (Госуслуги)';

    btnRow.append(copyBtn, gosuslugi);
    box.append(wrap, title, sub, btnRow);
    body.appendChild(box);
  });
}

export function openAppearanceSheet(prefs, onSave) {
  openDynamicSheet('Оформление и темы flux', (body) => {
    const themeRow = document.createElement('div');
    themeRow.className = 'setting-row';
    const tl = document.createElement('div');
    const ts = document.createElement('strong');
    ts.textContent = 'Тема интерфейса';
    tl.appendChild(ts);
    const tabs = document.createElement('div');
    tabs.className = 'platform-tabs';
    for (const [id, label] of [['dark', 'Тёмная'], ['oled', 'OLED'], ['light', 'Светлая']]) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = `platform-tab${(prefs.theme || 'dark') === id ? ' active' : ''}`;
      b.textContent = label;
      b.addEventListener('click', () => {
        prefs.theme = id;
        onSave();
        openAppearanceSheet(prefs, onSave);
      });
      tabs.appendChild(b);
    }
    themeRow.append(tl, tabs);
    body.appendChild(themeRow);

    const accRow = document.createElement('div');
    accRow.className = 'setting-row';
    accRow.style.flexDirection = 'column';
    accRow.style.alignItems = 'flex-start';
    const al = document.createElement('strong');
    al.textContent = 'Акцентный цвет';
    const swatches = document.createElement('div');
    swatches.className = 'swatch-row';
    for (const preset of ACCENT_PRESETS) {
      const s = document.createElement('button');
      s.type = 'button';
      const curAccent = String(prefs.accent || '#83C7E8').toLowerCase();
      s.className = `swatch${curAccent === preset.hex.toLowerCase() || curAccent === preset.lightHex.toLowerCase() ? ' active' : ''}`;
      s.style.background = prefs.theme === 'light' ? preset.lightHex : preset.hex;
      s.title = preset.label;
      s.addEventListener('click', () => {
        prefs.accent = preset.hex;
        onSave();
        openAppearanceSheet(prefs, onSave);
      });
      swatches.appendChild(s);
    }
    accRow.append(al, swatches);
    body.appendChild(accRow);

    const fontRow = document.createElement('div');
    fontRow.className = 'setting-row';
    const fl = document.createElement('div');
    const fsStrong = document.createElement('strong');
    fsStrong.textContent = `Размер шрифта сообщений (${prefs.fontSize || 14.5}px)`;
    fl.appendChild(fsStrong);
    const range = document.createElement('input');
    range.type = 'range';
    range.min = '12.5';
    range.max = '18.5';
    range.step = '0.5';
    range.value = String(prefs.fontSize || 14.5);
    range.addEventListener('input', () => {
      prefs.fontSize = Number(range.value);
      fsStrong.textContent = `Размер шрифта сообщений (${prefs.fontSize}px)`;
      onSave();
    });
    fontRow.append(fl, range);
    body.appendChild(fontRow);
  });
}

export function bindMediaEditorModal(editor, onSubmitBlob) {
  const sheet = document.getElementById('mediaEditorSheet');
  const titleEl = document.getElementById('mediaEditorTitle');
  const filtersRow = document.getElementById('editorFiltersRow');
  const br = document.getElementById('edBrightness');
  const ct = document.getElementById('edContrast');
  const st = document.getElementById('edSaturation');
  const txt = document.getElementById('edTextOverlay');
  const cap = document.getElementById('edCaptionInput');
  const drawBtn = document.getElementById('edDrawToggleBtn');
  const submitBtn = document.getElementById('edSubmitBtn');

  let activeSubmitCb = null;

  function renderFilterChips() {
    filtersRow.textContent = '';
    for (const f of MEDIA_FILTERS) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = `filter-chip${editor.filterId === f.id ? ' active' : ''}`;
      btn.textContent = f.label;
      btn.addEventListener('click', () => {
        editor.filterId = f.id;
        renderFilterChips();
        editor.render();
      });
      filtersRow.appendChild(btn);
    }
  }

  br.addEventListener('input', () => { editor.brightness = Number(br.value); editor.render(); });
  ct.addEventListener('input', () => { editor.contrast = Number(ct.value); editor.render(); });
  st.addEventListener('input', () => { editor.saturation = Number(st.value); editor.render(); });
  txt.addEventListener('input', () => { editor.overlayText = txt.value; editor.render(); });

  document.getElementById('edRotateBtn').addEventListener('click', () => {
    editor.rotation = (editor.rotation + 90) % 360;
    editor.render();
  });
  document.getElementById('edFlipBtn').addEventListener('click', () => {
    editor.flipH = !editor.flipH;
    editor.render();
  });
  drawBtn.addEventListener('click', () => {
    editor.drawMode = !editor.drawMode;
    drawBtn.classList.toggle('btn-primary', editor.drawMode);
  });
  document.getElementById('edUndoBtn').addEventListener('click', () => editor.undoStroke());
  document.getElementById('closeMediaEditorBtn').addEventListener('click', () => sheet.classList.add('hidden'));

  submitBtn.addEventListener('click', async () => {
    submitBtn.disabled = true;
    try {
      const blob = await editor.exportBlob();
      const caption = cap.value.trim();
      sheet.classList.add('hidden');
      if (activeSubmitCb) await activeSubmitCb(blob, caption);
      else if (onSubmitBlob) await onSubmitBlob(blob, caption);
    } catch (err) {
      showToast(err?.message || 'Ошибка обработки фото');
    } finally {
      submitBtn.disabled = false;
    }
  });

  return {
    async open(file, mode, title, submitLabel, cb) {
      activeSubmitCb = cb;
      await editor.loadFile(file, mode);
      titleEl.textContent = title;
      submitBtn.textContent = submitLabel;
      br.value = '100';
      ct.value = '100';
      st.value = '100';
      txt.value = '';
      cap.value = '';
      cap.classList.toggle('hidden', mode === 'avatar' || mode === 'sticker');
      drawBtn.classList.remove('btn-primary');
      renderFilterChips();
      sheet.classList.remove('hidden');
    }
  };
}

export function initPinController(getSavedPin, onUnlock) {
  const overlay = document.getElementById('pinLockOverlay');
  const titleEl = document.getElementById('pinTitle');
  const subEl = document.getElementById('pinSubtitle');
  const dots = Array.from(document.querySelectorAll('#pinDots .pin-dot'));
  const keypad = document.getElementById('pinKeypad');

  let entered = '';
  let mode = 'unlock'; // 'unlock' | 'set'
  let onSetComplete = null;

  function syncDots() {
    dots.forEach((d, idx) => d.classList.toggle('filled', idx < entered.length));
  }

  function handleDigit(d) {
    if (d === '⌫') {
      entered = entered.slice(0, -1);
      syncDots();
      return;
    }
    if (d === '✕') {
      if (mode === 'set') overlay.classList.add('hidden');
      return;
    }
    if (entered.length >= 4) return;
    entered += d;
    syncDots();
    if (entered.length === 4) {
      if (mode === 'set') {
        const chosen = entered;
        entered = '';
        syncDots();
        overlay.classList.add('hidden');
        if (onSetComplete) onSetComplete(chosen);
      } else {
        if (entered === getSavedPin()) {
          entered = '';
          syncDots();
          overlay.classList.add('hidden');
          if (onUnlock) onUnlock();
        } else {
          subEl.textContent = 'Неверный PIN-код, попробуйте снова';
          entered = '';
          syncDots();
        }
      }
    }
  }

  keypad.textContent = '';
  for (const key of ['1', '2', '3', '4', '5', '6', '7', '8', '9', '✕', '0', '⌫']) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = 'pin-key';
    btn.textContent = key;
    btn.addEventListener('click', () => handleDigit(key));
    keypad.appendChild(btn);
  }

  return {
    lock() {
      if (!getSavedPin()) return;
      mode = 'unlock';
      entered = '';
      titleEl.textContent = 'Введите PIN-код';
      subEl.textContent = 'Доступ к мессенджеру flux';
      syncDots();
      overlay.classList.remove('hidden');
    },
    promptSet(cb) {
      mode = 'set';
      entered = '';
      onSetComplete = cb;
      titleEl.textContent = 'Задайте новый PIN (4 цифры)';
      subEl.textContent = 'Нажмите ✕ чтобы отменить';
      syncDots();
      overlay.classList.remove('hidden');
    }
  };
}
