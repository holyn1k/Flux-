/**
 * Flux Web Canvas Media Editor (Photos, Stories, Circular Avatars, Custom Stickers)
 * + Browser Voice Recorder (MediaRecorder).
 */

export const MEDIA_FILTERS = [
  { id: 'none', label: 'Оригинал', css: 'none' },
  { id: 'vivid', label: 'Яркий', css: 'saturate(1.38) contrast(1.12)' },
  { id: 'mono', label: 'Ч/Б', css: 'grayscale(1) contrast(1.18)' },
  { id: 'warm', label: 'Тёплый', css: 'sepia(0.28) saturate(1.25) brightness(1.04)' },
  { id: 'cool', label: 'Холод', css: 'hue-rotate(14deg) saturate(1.15) contrast(1.08)' },
  { id: 'vintage', label: 'Винтаж', css: 'sepia(0.45) contrast(0.92) brightness(1.06)' },
  { id: 'cinema', label: 'Кино', css: 'contrast(1.25) saturate(0.85) brightness(0.96)' }
];

export class FluxMediaEditor {
  constructor(canvas) {
    this.canvas = canvas;
    this.ctx = canvas.getContext('2d');
    this.image = null;
    this.mode = 'photo'; // 'photo' | 'story' | 'avatar' | 'sticker'
    this.resetState();
    this.isDrawing = false;
    this.currentStroke = null;
    this.bindDrawing();
  }

  resetState() {
    this.filterId = 'none';
    this.brightness = 100;
    this.contrast = 100;
    this.saturation = 100;
    this.rotation = 0;
    this.flipH = false;
    this.overlayText = '';
    this.overlayColor = '#ffffff';
    this.drawMode = false;
    this.brushColor = '#6c7bff';
    this.brushSize = 6;
    this.strokes = [];
    this.stickerBorder = true;
  }

  loadFile(file, mode = 'photo') {
    this.mode = mode;
    this.resetState();
    return new Promise((resolve, reject) => {
      const url = URL.createObjectURL(file);
      const img = new Image();
      img.onload = () => {
        URL.revokeObjectURL(url);
        this.image = img;
        this.render();
        resolve();
      };
      img.onerror = () => {
        URL.revokeObjectURL(url);
        reject(new Error('Не удалось загрузить изображение'));
      };
      img.src = url;
    });
  }

  bindDrawing() {
    const getPos = (e) => {
      const rect = this.canvas.getBoundingClientRect();
      const clientX = e.touches ? e.touches[0].clientX : e.clientX;
      const clientY = e.touches ? e.touches[0].clientY : e.clientY;
      return {
        x: ((clientX - rect.left) / rect.width) * this.canvas.width,
        y: ((clientY - rect.top) / rect.height) * this.canvas.height
      };
    };

    const start = (e) => {
      if (!this.drawMode || !this.image) return;
      e.preventDefault();
      this.isDrawing = true;
      const pt = getPos(e);
      this.currentStroke = { color: this.brushColor, size: this.brushSize, points: [pt] };
      this.strokes.push(this.currentStroke);
      this.render();
    };

    const move = (e) => {
      if (!this.isDrawing || !this.currentStroke) return;
      e.preventDefault();
      this.currentStroke.points.push(getPos(e));
      this.render();
    };

    const end = () => {
      this.isDrawing = false;
      this.currentStroke = null;
    };

    this.canvas.addEventListener('mousedown', start);
    this.canvas.addEventListener('mousemove', move);
    window.addEventListener('mouseup', end);
    this.canvas.addEventListener('touchstart', start, { passive: false });
    this.canvas.addEventListener('touchmove', move, { passive: false });
    window.addEventListener('touchend', end);
  }

  undoStroke() {
    this.strokes.pop();
    this.render();
  }

  render() {
    if (!this.image) return;
    const isSquare = this.mode === 'avatar' || this.mode === 'sticker';
    const isStory = this.mode === 'story';
    let targetW = 720;
    let targetH = 720;
    if (isSquare) {
      targetW = 512;
      targetH = 512;
    } else if (isStory) {
      targetW = 540;
      targetH = 960;
    } else {
      const rotated = this.rotation % 180 !== 0;
      const srcW = rotated ? this.image.height : this.image.width;
      const srcH = rotated ? this.image.width : this.image.height;
      const scale = Math.min(1080 / Math.max(srcW, srcH), 1);
      targetW = Math.max(240, Math.round(srcW * scale));
      targetH = Math.max(240, Math.round(srcH * scale));
    }

    if (this.canvas.width !== targetW || this.canvas.height !== targetH) {
      this.canvas.width = targetW;
      this.canvas.height = targetH;
    }

    const ctx = this.ctx;
    ctx.clearRect(0, 0, targetW, targetH);

    ctx.save();
    if (this.mode === 'avatar') {
      ctx.beginPath();
      ctx.arc(targetW / 2, targetH / 2, targetW / 2 - 4, 0, Math.PI * 2);
      ctx.clip();
    } else if (this.mode === 'sticker') {
      const pad = 18;
      const r = 84;
      ctx.beginPath();
      ctx.roundRect(pad, pad, targetW - pad * 2, targetH - pad * 2, r);
      ctx.clip();
    }

    const preset = MEDIA_FILTERS.find((f) => f.id === this.filterId)?.css || 'none';
    const manual = `brightness(${this.brightness}%) contrast(${this.contrast}%) saturate(${this.saturation}%)`;
    ctx.filter = preset === 'none' ? manual : `${preset} ${manual}`;

    ctx.translate(targetW / 2, targetH / 2);
    ctx.rotate((this.rotation * Math.PI) / 180);
    if (this.flipH) ctx.scale(-1, 1);

    const coverScale = Math.max(targetW / this.image.width, targetH / this.image.height);
    const drawW = isSquare || isStory ? this.image.width * coverScale : (this.rotation % 180 !== 0 ? targetH : targetW);
    const drawH = isSquare || isStory ? this.image.height * coverScale : (this.rotation % 180 !== 0 ? targetW : targetH);
    ctx.drawImage(this.image, -drawW / 2, -drawH / 2, drawW, drawH);
    ctx.restore();

    // Sticker outline
    if (this.mode === 'sticker' && this.stickerBorder) {
      ctx.save();
      ctx.strokeStyle = '#ffffff';
      ctx.lineWidth = 14;
      ctx.beginPath();
      ctx.roundRect(18, 18, targetW - 36, targetH - 36, 84);
      ctx.stroke();
      ctx.restore();
    }

    // Freehand strokes
    for (const s of this.strokes) {
      if (!s.points.length) continue;
      ctx.save();
      ctx.strokeStyle = s.color;
      ctx.lineWidth = s.size;
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.beginPath();
      ctx.moveTo(s.points[0].x, s.points[0].y);
      for (let i = 1; i < s.points.length; i++) {
        ctx.lineTo(s.points[i].x, s.points[i].y);
      }
      ctx.stroke();
      ctx.restore();
    }

    // Text overlay
    if (this.overlayText.trim()) {
      ctx.save();
      const fontSize = Math.round(targetW * 0.072);
      ctx.font = `800 ${fontSize}px -apple-system, BlinkMacSystemFont, Inter, sans-serif`;
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      const y = this.mode === 'sticker' ? targetH - 68 : targetH * 0.82;
      ctx.lineWidth = Math.max(4, Math.round(fontSize * 0.16));
      ctx.strokeStyle = 'rgba(0,0,0,0.75)';
      ctx.strokeText(this.overlayText.trim(), targetW / 2, y, targetW - 48);
      ctx.fillStyle = this.overlayColor;
      ctx.fillText(this.overlayText.trim(), targetW / 2, y, targetW - 48);
      ctx.restore();
    }
  }

  exportBlob() {
    const mime = this.mode === 'sticker' ? 'image/png' : 'image/jpeg';
    return new Promise((resolve, reject) => {
      this.canvas.toBlob((blob) => {
        if (blob) resolve(blob);
        else reject(new Error('Не удалось экспортировать изображение'));
      }, mime, 0.9);
    });
  }
}

export class FluxVoiceRecorder {
  constructor() {
    this.recorder = null;
    this.stream = null;
    this.chunks = [];
    this.startedAt = 0;
  }

  async start() {
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      throw new Error('Запись голоса не поддерживается этим браузером');
    }
    this.stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    this.chunks = [];
    const mime = MediaRecorder.isTypeSupported('audio/mp4')
      ? 'audio/mp4'
      : (MediaRecorder.isTypeSupported('audio/webm;codecs=opus') ? 'audio/webm;codecs=opus' : '');
    this.recorder = mime ? new MediaRecorder(this.stream, { mimeType: mime }) : new MediaRecorder(this.stream);
    this.recorder.ondataavailable = (e) => {
      if (e.data && e.data.size > 0) this.chunks.push(e.data);
    };
    this.startedAt = Date.now();
    this.recorder.start();
  }

  stop() {
    return new Promise((resolve, reject) => {
      if (!this.recorder) {
        reject(new Error('Запись не активна'));
        return;
      }
      const durationMs = Date.now() - this.startedAt;
      const mimeType = this.recorder.mimeType || 'audio/webm';
      this.recorder.onstop = () => {
        const blob = new Blob(this.chunks, { type: mimeType });
        this.cleanup();
        resolve({ blob, durationMs, mimeType });
      };
      this.recorder.onerror = () => {
        this.cleanup();
        reject(new Error('Ошибка записи голоса'));
      };
      this.recorder.stop();
    });
  }

  cancel() {
    try {
      if (this.recorder && this.recorder.state !== 'inactive') this.recorder.stop();
    } catch { /* noop */ }
    this.cleanup();
  }

  cleanup() {
    if (this.stream) {
      this.stream.getTracks().forEach((t) => t.stop());
      this.stream = null;
    }
    this.recorder = null;
    this.chunks = [];
  }
}
