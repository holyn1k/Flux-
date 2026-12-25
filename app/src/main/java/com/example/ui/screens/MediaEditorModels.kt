package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

sealed interface InAppMediaInput {
    data class PhotoGallery(
        val paths: List<String>,
        val initialIndex: Int = 0,
        val startInEditor: Boolean = false,
        val isStoryMode: Boolean = false
    ) : InAppMediaInput

    data class VideoSingle(
        val path: String,
        val startInEditor: Boolean = false,
        val isStoryMode: Boolean = false
    ) : InAppMediaInput
}

enum class MediaFilterPreset(val label: String, val accentColorHex: Long) {
    ORIGINAL("Оригинал", 0xFF8E95A9),
    VIVID("Ярко", 0xFFFF6B6B),
    WARM("Тёплый", 0xFFFFA94D),
    COOL("Холод", 0xFF4DABF7),
    CINEMA("Кино", 0xFF20C997),
    VINTAGE("Винтаж", 0xFFD0A96A),
    SUNSET("Закат", 0xFFFF7A59),
    NEON("Неон", 0xFFC77DFF),
    PASTEL("Пастель", 0xFFF783AC),
    SEPIA("Сепия", 0xFFB08968),
    MONO("Ч/Б", 0xFFADB5BD),
    NOIR("Нуар", 0xFF495057)
}

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Свободно", null),
    STORY_9_16("9:16", 9f / 16f),
    SQUARE_1_1("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    CLASSIC_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f)
}

enum class BrushStyle(val label: String) {
    MARKER("Маркер"),
    NEON("Неон"),
    HIGHLIGHTER("Выделитель"),
    ARROW("Стрелка")
}

enum class TextStyleVariant(val label: String) {
    PILL("Плашка"),
    OUTLINE("Обводка"),
    NEON("Неон"),
    CLEAN("Чистый")
}

enum class TextFontStyle(val label: String) {
    SANS("Обычный"),
    BOLD("Жирный"),
    MONO("Моно")
}

enum class AdjustChannel(val label: String, val min: Float, val max: Float, val defaultValue: Float) {
    BRIGHTNESS("Яркость", -0.5f, 0.5f, 0f),
    CONTRAST("Контраст", 0.5f, 1.8f, 1f),
    SATURATION("Насыщ.", 0f, 2f, 1f),
    WARMTH("Теплота", -0.5f, 0.5f, 0f),
    TINT("Оттенок", -0.5f, 0.5f, 0f),
    FADE("Выцвет.", 0f, 0.6f, 0f),
    VIGNETTE("Виньетка", 0f, 0.9f, 0f)
}

enum class VideoQualityPreset(val label: String, val maxShortSide: Int?) {
    ORIGINAL("Оригинал", null),
    HD_1080("1080p", 1080),
    HD_720("720p", 720),
    SD_480("480p", 480)
}

enum class VideoSpeedPreset(val label: String, val speed: Float) {
    SLOW_HALF("0.5x", 0.5f),
    SLOW_75("0.75x", 0.75f),
    NORMAL("1x", 1f),
    FAST_125("1.25x", 1.25f),
    FAST_150("1.5x", 1.5f),
    FAST_200("2x", 2f)
}

data class PhotoAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f
) {
    val isDefault: Boolean
        get() = kotlin.math.abs(brightness) < 0.01f &&
            kotlin.math.abs(contrast - 1f) < 0.01f &&
            kotlin.math.abs(saturation - 1f) < 0.01f &&
            kotlin.math.abs(warmth) < 0.01f &&
            kotlin.math.abs(tint) < 0.01f &&
            fade < 0.01f &&
            vignette < 0.01f

    fun valueFor(channel: AdjustChannel): Float = when (channel) {
        AdjustChannel.BRIGHTNESS -> brightness
        AdjustChannel.CONTRAST -> contrast
        AdjustChannel.SATURATION -> saturation
        AdjustChannel.WARMTH -> warmth
        AdjustChannel.TINT -> tint
        AdjustChannel.FADE -> fade
        AdjustChannel.VIGNETTE -> vignette
    }

    fun withChannel(channel: AdjustChannel, value: Float): PhotoAdjustments = when (channel) {
        AdjustChannel.BRIGHTNESS -> copy(brightness = value)
        AdjustChannel.CONTRAST -> copy(contrast = value)
        AdjustChannel.SATURATION -> copy(saturation = value)
        AdjustChannel.WARMTH -> copy(warmth = value)
        AdjustChannel.TINT -> copy(tint = value)
        AdjustChannel.FADE -> copy(fade = value)
        AdjustChannel.VIGNETTE -> copy(vignette = value)
    }

    companion object {
        fun autoEnhanced(): PhotoAdjustments = PhotoAdjustments(
            brightness = 0.04f,
            contrast = 1.14f,
            saturation = 1.18f,
            warmth = 0.04f,
            tint = 0f,
            fade = 0f,
            vignette = 0.14f
        )
    }
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFullFrame: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f
    val widthFraction: Float get() = (right - left).coerceAtLeast(0.15f)
    val heightFraction: Float get() = (bottom - top).coerceAtLeast(0.15f)
}

data class NormStroke(
    val points: List<Offset>,
    val color: Color,
    val widthNorm: Float,
    val style: BrushStyle = BrushStyle.MARKER
)

data class TextOverlayItem(
    val id: Long = System.nanoTime(),
    val text: String,
    val color: Color,
    val normX: Float = 0.5f,
    val normY: Float = 0.45f,
    val style: TextStyleVariant = TextStyleVariant.PILL,
    val font: TextFontStyle = TextFontStyle.BOLD,
    val scale: Float = 1f
)

data class StickerOverlayItem(
    val id: Long = System.nanoTime(),
    val emoji: String,
    val label: String = "",
    val isBadge: Boolean = false,
    val badgeColor: Color = Color(0xCC1B1E28),
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val scale: Float = 1f
)

val EDITOR_PALETTE_COLORS: List<Color> = listOf(
    Color.White,
    Color(0xFF14161D),
    Color(0xFFFF453A),
    Color(0xFFFF9F0A),
    Color(0xFFFFD60A),
    Color(0xFF30D158),
    Color(0xFF64D2FF),
    Color(0xFF0A84FF),
    Color(0xFFBF5AF2),
    Color(0xFFFF375F),
    Color(0xFF00F5D4),
    Color(0xFFFDE2E4)
)

val EDITOR_QUICK_EMOJIS: List<String> = listOf(
    "🔥", "❤️", "😂", "✨", "🎉", "👑", "😎", "💯",
    "🫶", "⚡", "🚀", "🌟", "🦋", "🎵", "📸", "💥"
)

fun buildStoryBadgePresets(): List<Pair<String, String>> {
    val timeText = runCatching {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }.getOrDefault("12:00")
    val dateText = runCatching {
        SimpleDateFormat("dd MMM", Locale("ru")).format(Date()).uppercase()
    }.getOrDefault("СЕГОДНЯ")
    return listOf(
        "🕒" to timeText,
        "📅" to dateText,
        "📍" to "Локация",
        "✨" to "В моменте",
        "🔥" to "Хайп",
        "🎵" to "Вайб",
        "💬" to "Напиши мне",
        "⚡" to "LIVE"
    )
}

fun computeCenteredAspectCrop(
    sourceWidth: Int,
    sourceHeight: Int,
    targetRatio: Float?
): NormalizedCropRect {
    if (targetRatio == null || sourceWidth <= 0 || sourceHeight <= 0) {
        return NormalizedCropRect()
    }
    val currentRatio = sourceWidth.toFloat() / sourceHeight.toFloat()
    return if (currentRatio > targetRatio) {
        val newW = (targetRatio / currentRatio).coerceIn(0.15f, 1f)
        val margin = (1f - newW) / 2f
        NormalizedCropRect(left = margin, top = 0f, right = 1f - margin, bottom = 1f)
    } else {
        val newH = (currentRatio / targetRatio).coerceIn(0.15f, 1f)
        val margin = (1f - newH) / 2f
        NormalizedCropRect(left = 0f, top = margin, right = 1f, bottom = 1f - margin)
    }
}

fun buildAndroidColorMatrix(
    filter: MediaFilterPreset,
    filterIntensity: Float,
    adjustments: PhotoAdjustments
): ColorMatrix {
    val result = ColorMatrix()

    // 1. Filter matrix blended by intensity
    if (filter != MediaFilterPreset.ORIGINAL && filterIntensity > 0.01f) {
        val filterCm = ColorMatrix()
        when (filter) {
            MediaFilterPreset.ORIGINAL -> Unit
            MediaFilterPreset.VIVID -> {
                filterCm.setSaturation(1.42f)
                filterCm.postConcat(ColorMatrix(floatArrayOf(
                    1.12f, 0f, 0f, 0f, -8f,
                    0f, 1.12f, 0f, 0f, -8f,
                    0f, 0f, 1.12f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            MediaFilterPreset.WARM -> filterCm.set(floatArrayOf(
                1.14f, 0f, 0f, 0f, 12f,
                0f, 1.03f, 0f, 0f, 4f,
                0f, 0f, 0.86f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            ))
            MediaFilterPreset.COOL -> filterCm.set(floatArrayOf(
                0.88f, 0f, 0f, 0f, -4f,
                0f, 1.02f, 0f, 0f, 4f,
                0f, 0f, 1.16f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f
            ))
            MediaFilterPreset.CINEMA -> {
                filterCm.setSaturation(0.92f)
                filterCm.postConcat(ColorMatrix(floatArrayOf(
                    1.12f, 0.03f, -0.02f, 0f, -6f,
                    -0.01f, 1.06f, 0.04f, 0f, -2f,
                    -0.02f, 0.06f, 1.14f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            MediaFilterPreset.VINTAGE -> {
                filterCm.setSaturation(0.75f)
                filterCm.postConcat(ColorMatrix(floatArrayOf(
                    1.08f, 0.08f, 0f, 0f, 18f,
                    0f, 1.00f, 0.04f, 0f, 12f,
                    0f, 0f, 0.84f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            MediaFilterPreset.SUNSET -> filterCm.set(floatArrayOf(
                1.22f, 0.05f, 0f, 0f, 14f,
                0f, 0.96f, 0.02f, 0f, 4f,
                0.04f, 0f, 0.92f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            ))
            MediaFilterPreset.NEON -> {
                filterCm.setSaturation(1.55f)
                filterCm.postConcat(ColorMatrix(floatArrayOf(
                    1.16f, 0f, 0.08f, 0f, -10f,
                    0f, 1.04f, 0.06f, 0f, -6f,
                    0.08f, 0f, 1.24f, 0f, 8f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            MediaFilterPreset.PASTEL -> {
                filterCm.setSaturation(0.82f)
                filterCm.postConcat(ColorMatrix(floatArrayOf(
                    0.96f, 0.04f, 0.02f, 0f, 24f,
                    0.02f, 0.96f, 0.03f, 0f, 20f,
                    0.04f, 0.02f, 0.98f, 0f, 26f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            MediaFilterPreset.SEPIA -> filterCm.set(floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
            MediaFilterPreset.MONO -> filterCm.setSaturation(0f)
            MediaFilterPreset.NOIR -> {
                filterCm.setSaturation(0f)
                filterCm.postConcat(ColorMatrix(floatArrayOf(
                    1.38f, 0f, 0f, 0f, -44f,
                    0f, 1.38f, 0f, 0f, -44f,
                    0f, 0f, 1.38f, 0f, -44f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
        }
        val t = filterIntensity.coerceIn(0f, 1f)
        val id = ColorMatrix().array
        val fm = filterCm.array
        val blended = FloatArray(20) { i -> id[i] + (fm[i] - id[i]) * t }
        result.postConcat(ColorMatrix(blended))
    }

    // 2. Saturation
    if (kotlin.math.abs(adjustments.saturation - 1f) > 0.01f) {
        val satCm = ColorMatrix()
        satCm.setSaturation(adjustments.saturation.coerceIn(0f, 2.2f))
        result.postConcat(satCm)
    }

    // 3. Warmth & Tint
    if (kotlin.math.abs(adjustments.warmth) > 0.01f || kotlin.math.abs(adjustments.tint) > 0.01f) {
        val w = adjustments.warmth * 36f
        val ti = adjustments.tint * 32f
        result.postConcat(ColorMatrix(floatArrayOf(
            1f + adjustments.warmth * 0.18f, 0f, 0f, 0f, w,
            0f, 1f - adjustments.tint * 0.14f, 0f, 0f, -ti * 0.5f,
            0f, 0f, 1f - adjustments.warmth * 0.18f + adjustments.tint * 0.12f, 0f, -w * 0.8f + ti * 0.6f,
            0f, 0f, 0f, 1f, 0f
        )))
    }

    // 4. Contrast & Brightness & Fade
    val c = adjustments.contrast.coerceIn(0.4f, 2f)
    val bOffset = adjustments.brightness * 190f
    val fadeLift = adjustments.fade * 64f
    val fadeScale = 1f - adjustments.fade * 0.25f
    val effectiveScale = c * fadeScale
    val translate = (-0.5f * effectiveScale + 0.5f) * 255f + bOffset + fadeLift
    result.postConcat(ColorMatrix(floatArrayOf(
        effectiveScale, 0f, 0f, 0f, translate,
        0f, effectiveScale, 0f, 0f, translate,
        0f, 0f, effectiveScale, 0f, translate,
        0f, 0f, 0f, 1f, 0f
    )))

    return result
}

fun buildComposeColorMatrixValues(
    filter: MediaFilterPreset,
    filterIntensity: Float,
    adjustments: PhotoAdjustments
): FloatArray = buildAndroidColorMatrix(filter, filterIntensity, adjustments).array

fun drawOverlaysOnAndroidCanvas(
    canvas: Canvas,
    width: Float,
    height: Float,
    strokes: List<NormStroke>,
    texts: List<TextOverlayItem>,
    stickers: List<StickerOverlayItem>,
    vignetteStrength: Float = 0f
) {
    // 1. Vignette overlay
    if (vignetteStrength > 0.02f) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = max(width, height) * 0.72f
        val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius.coerceAtLeast(1f),
                intArrayOf(0x00000000, 0x00000000, android.graphics.Color.argb((vignetteStrength * 220f).roundToInt().coerceIn(0, 230), 0, 0, 0)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, vigPaint)
    }

    // 2. Brush strokes
    val minSide = min(width, height)
    strokes.forEach { st ->
        if (st.points.size < 2) return@forEach
        val strokePx = (st.widthNorm * minSide).coerceAtLeast(3f)
        val path = android.graphics.Path().apply {
            moveTo(st.points.first().x * width, st.points.first().y * height)
            st.points.drop(1).forEach { pt ->
                lineTo(pt.x * width, pt.y * height)
            }
        }
        when (st.style) {
            BrushStyle.MARKER -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = st.color.toArgb()
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
            }
            BrushStyle.HIGHLIGHTER -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = st.color.copy(alpha = 0.42f).toArgb()
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx * 2.1f
                    strokeCap = Paint.Cap.SQUARE
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
            }
            BrushStyle.NEON -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = st.color.toArgb()
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx * 2.2f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    maskFilter = BlurMaskFilter((strokePx * 1.4f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                }
                val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = (strokePx * 0.65f).coerceAtLeast(2f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, glow)
                canvas.drawPath(path, core)
            }
            BrushStyle.ARROW -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = st.color.toArgb()
                    style = Paint.Style.STROKE
                    strokeWidth = strokePx
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, p)
                val end = Offset(st.points.last().x * width, st.points.last().y * height)
                val prev = st.points.dropLast(1).lastOrNull {
                    val px = it.x * width
                    val py = it.y * height
                    kotlin.math.hypot((end.x - px).toDouble(), (end.y - py).toDouble()) > strokePx * 0.8
                }?.let { Offset(it.x * width, it.y * height) }
                    ?: Offset(st.points.first().x * width, st.points.first().y * height)
                val angle = atan2((end.y - prev.y).toDouble(), (end.x - prev.x).toDouble())
                val headLen = (strokePx * 3.4f).coerceAtLeast(24f)
                val spread = Math.toRadians(28.0)
                val p1x = (end.x - headLen * cos(angle - spread)).toFloat()
                val p1y = (end.y - headLen * sin(angle - spread)).toFloat()
                val p2x = (end.x - headLen * cos(angle + spread)).toFloat()
                val p2y = (end.y - headLen * sin(angle + spread)).toFloat()
                canvas.drawLine(end.x, end.y, p1x, p1y, p)
                canvas.drawLine(end.x, end.y, p2x, p2y, p)
            }
        }
    }

    // 3. Stickers & Story Badges
    stickers.forEach { st ->
        val cx = st.normX * width
        val cy = st.normY * height
        if (st.isBadge) {
            val textSizePx = (minSide * 0.044f * st.scale).coerceIn(22f, 120f)
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = textSizePx
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val displayText = "${st.emoji} ${st.label}".trim()
            val textW = txtPaint.measureText(displayText)
            val padX = textSizePx * 0.65f
            val padY = textSizePx * 0.42f
            val fm = txtPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val rect = RectF(
                cx - textW / 2f - padX,
                cy - textH / 2f - padY,
                cx + textW / 2f + padX,
                cy + textH / 2f + padY
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = st.badgeColor.toArgb()
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(65, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, bgPaint)
            canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, borderPaint)
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(displayText, cx, baseline, txtPaint)
        } else {
            val emojiSize = (minSide * 0.135f * st.scale).coerceIn(48f, 260f)
            val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = emojiSize
                textAlign = Paint.Align.CENTER
            }
            val fm = emojiPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(st.emoji, cx, baseline, emojiPaint)
        }
    }

    // 4. Text Overlays
    texts.forEach { item ->
        val textSizePx = (minSide * 0.062f * item.scale).coerceIn(28f, 160f)
        val tf = when (item.font) {
            TextFontStyle.SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            TextFontStyle.BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            TextFontStyle.MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color.toArgb()
            textSize = textSizePx
            typeface = tf
            textAlign = Paint.Align.CENTER
        }
        val lines = item.text.split("\n")
        val fm = paint.fontMetrics
        val lineH = (fm.descent - fm.ascent) * 1.18f
        val totalH = lineH * lines.size
        val cx = item.normX * width
        val cy = item.normY * height
        val maxLineW = lines.maxOfOrNull { paint.measureText(it) } ?: 0f

        when (item.style) {
            TextStyleVariant.PILL -> {
                val padX = textSizePx * 0.55f
                val padY = textSizePx * 0.34f
                val rect = RectF(
                    cx - maxLineW / 2f - padX,
                    cy - totalH / 2f - padY,
                    cx + maxLineW / 2f + padX,
                    cy + totalH / 2f + padY
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (item.color == Color(0xFF14161D)) {
                        android.graphics.Color.argb(225, 255, 255, 255)
                    } else {
                        android.graphics.Color.argb(185, 16, 18, 26)
                    }
                }
                canvas.drawRoundRect(rect, textSizePx * 0.42f, textSizePx * 0.42f, bgPaint)
            }
            TextStyleVariant.NEON -> {
                paint.setShadowLayer(textSizePx * 0.45f, 0f, 0f, item.color.toArgb())
            }
            TextStyleVariant.OUTLINE -> Unit
            TextStyleVariant.CLEAN -> {
                paint.setShadowLayer(8f, 0f, 3f, android.graphics.Color.argb(170, 0, 0, 0))
            }
        }

        lines.forEachIndexed { idx, line ->
            val lineCenterY = cy - totalH / 2f + lineH * (idx + 0.5f)
            val baseline = lineCenterY - (fm.ascent + fm.descent) / 2f
            if (item.style == TextStyleVariant.OUTLINE) {
                val strokePaint = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (textSizePx * 0.14f).coerceAtLeast(4f)
                    strokeJoin = Paint.Join.ROUND
                    color = if (item.color == Color(0xFF14161D)) android.graphics.Color.WHITE else android.graphics.Color.BLACK
                }
                canvas.drawText(line, cx, baseline, strokePaint)
            }
            canvas.drawText(line, cx, baseline, paint)
        }
    }
}

suspend fun renderEditedPhoto(
    context: Context,
    srcPath: String,
    rotationDegrees: Int,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    filter: MediaFilterPreset,
    filterIntensity: Float,
    adjustments: PhotoAdjustments,
    cropRect: NormalizedCropRect,
    strokes: List<NormStroke>,
    texts: List<TextOverlayItem>,
    stickers: List<StickerOverlayItem>
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(srcPath, opts)
        val maxDim = 2048
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
        val raw = BitmapFactory.decodeFile(srcPath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null

        val transformed = if (rotationDegrees != 0 || flipHorizontal || flipVertical) {
            val m = Matrix().apply {
                if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
                if (flipHorizontal || flipVertical) {
                    postScale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f)
                }
            }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                if (it != raw) raw.recycle()
            }
        } else raw

        val cLeft = (cropRect.left * transformed.width).roundToInt().coerceIn(0, (transformed.width - 16).coerceAtLeast(0))
        val cTop = (cropRect.top * transformed.height).roundToInt().coerceIn(0, (transformed.height - 16).coerceAtLeast(0))
        val cRight = (cropRect.right * transformed.width).roundToInt().coerceIn(cLeft + 16, transformed.width)
        val cBottom = (cropRect.bottom * transformed.height).roundToInt().coerceIn(cTop + 16, transformed.height)
        val cropped = if (!cropRect.isFullFrame && cRight > cLeft && cBottom > cTop) {
            Bitmap.createBitmap(transformed, cLeft, cTop, cRight - cLeft, cBottom - cTop).also {
                if (it != transformed) transformed.recycle()
            }
        } else transformed

        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = buildAndroidColorMatrix(filter, filterIntensity, adjustments)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        if (cropped != out) cropped.recycle()

        drawOverlaysOnAndroidCanvas(
            canvas = canvas,
            width = out.width.toFloat(),
            height = out.height.toFloat(),
            strokes = strokes,
            texts = texts,
            stickers = stickers,
            vignetteStrength = adjustments.vignette
        )

        val outFile = File(context.cacheDir, "edited_img_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos -> out.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
        out.recycle()
        outFile.absolutePath
    }.getOrNull()
}

@OptIn(UnstableApi::class)
suspend fun transformVideoWithMedia3(
    context: Context,
    srcPath: String,
    startMs: Long,
    endMs: Long,
    muteAudio: Boolean,
    rotationDegrees: Int,
    flipHorizontal: Boolean,
    cropRect: NormalizedCropRect?,
    maxHeight: Int?,
    filter: MediaFilterPreset,
    speed: Float,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    texts: List<TextOverlayItem>,
    stickers: List<StickerOverlayItem>
): String? {
    val outFile = File(context.cacheDir, "edited_vid_${System.currentTimeMillis()}.mp4")
    val hasOverlays = texts.isNotEmpty() || stickers.isNotEmpty()
    val overlayBitmap = if (hasOverlays) {
        withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(srcPath)
                val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
                val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                retriever.release()
                val totalRot = (rot + rotationDegrees) % 360
                val baseW = if (totalRot == 90 || totalRot == 270) rawH else rawW
                val baseH = if (totalRot == 90 || totalRot == 270) rawW else rawH
                val scale = (1080f / max(baseW, baseH).coerceAtLeast(1)).coerceAtMost(1f)
                val w = (baseW * scale).roundToInt().coerceAtLeast(360)
                val h = (baseH * scale).roundToInt().coerceAtLeast(360)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                    val c = Canvas(bmp)
                    drawOverlaysOnAndroidCanvas(
                        canvas = c,
                        width = w.toFloat(),
                        height = h.toFloat(),
                        strokes = emptyList(),
                        texts = texts,
                        stickers = stickers,
                        vignetteStrength = 0f
                    )
                }
            }.getOrNull()
        }
    } else null

    val transformed = suspendCancellableCoroutine<String?> { cont ->
        val clipConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs.coerceAtLeast(0L))
            .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(File(srcPath)))
            .setClippingConfiguration(clipConfig)
            .build()

        val audioProcessors = buildList<androidx.media3.common.audio.AudioProcessor> {
            if (!muteAudio && kotlin.math.abs(speed - 1f) > 0.02f) {
                add(SonicAudioProcessor().apply { setSpeed(speed) })
            }
        }

        val videoEffects = buildList<Effect> {
            if (kotlin.math.abs(speed - 1f) > 0.02f) {
                add(SpeedChangeEffect(speed))
            }
            if (rotationDegrees != 0 || flipHorizontal) {
                val builder = ScaleAndRotateTransformation.Builder()
                if (rotationDegrees != 0) builder.setRotationDegrees(rotationDegrees.toFloat())
                if (flipHorizontal) builder.setScale(-1f, 1f)
                add(builder.build())
            }
            if (cropRect != null && !cropRect.isFullFrame) {
                val leftNdc = (cropRect.left * 2f - 1f).coerceIn(-1f, 0.85f)
                val rightNdc = (cropRect.right * 2f - 1f).coerceIn(leftNdc + 0.1f, 1f)
                val bottomNdc = (1f - cropRect.bottom * 2f).coerceIn(-1f, 0.85f)
                val topNdc = (1f - cropRect.top * 2f).coerceIn(bottomNdc + 0.1f, 1f)
                add(Crop(leftNdc, rightNdc, bottomNdc, topNdc))
            }
            if (maxHeight != null) {
                add(Presentation.createForShortSide(maxHeight))
            }
            when (filter) {
                MediaFilterPreset.MONO -> add(RgbFilter.createGrayscaleFilter())
                MediaFilterPreset.NOIR -> {
                    add(RgbFilter.createGrayscaleFilter())
                    add(Contrast(0.35f))
                }
                MediaFilterPreset.VIVID -> {
                    add(Contrast(0.20f))
                    add(HslAdjustment.Builder().adjustSaturation(30f).build())
                }
                MediaFilterPreset.WARM -> add(RgbAdjustment.Builder().setRedScale(1.16f).setBlueScale(0.84f).build())
                MediaFilterPreset.COOL -> add(RgbAdjustment.Builder().setRedScale(0.86f).setBlueScale(1.16f).build())
                MediaFilterPreset.CINEMA -> {
                    add(RgbAdjustment.Builder().setRedScale(1.06f).setBlueScale(1.10f).build())
                    add(Contrast(0.14f))
                }
                MediaFilterPreset.VINTAGE -> {
                    add(RgbAdjustment.Builder().setRedScale(1.12f).setGreenScale(1.02f).setBlueScale(0.84f).build())
                    add(HslAdjustment.Builder().adjustSaturation(-22f).build())
                }
                MediaFilterPreset.SUNSET -> add(RgbAdjustment.Builder().setRedScale(1.22f).setGreenScale(0.95f).setBlueScale(0.88f).build())
                MediaFilterPreset.NEON -> {
                    add(HslAdjustment.Builder().adjustSaturation(45f).build())
                    add(Contrast(0.22f))
                }
                MediaFilterPreset.PASTEL -> {
                    add(HslAdjustment.Builder().adjustSaturation(-18f).adjustLightness(12f).build())
                }
                MediaFilterPreset.SEPIA -> {
                    add(RgbFilter.createGrayscaleFilter())
                    add(RgbAdjustment.Builder().setRedScale(1.18f).setGreenScale(1.02f).setBlueScale(0.78f).build())
                }
                MediaFilterPreset.ORIGINAL -> Unit
            }
            if (kotlin.math.abs(contrast - 1f) > 0.03f) {
                add(Contrast((contrast - 1f).coerceIn(-0.8f, 0.8f)))
            }
            if (kotlin.math.abs(brightness) > 0.03f || kotlin.math.abs(saturation - 1f) > 0.03f) {
                add(
                    HslAdjustment.Builder()
                        .adjustLightness((brightness * 60f).coerceIn(-60f, 60f))
                        .adjustSaturation(((saturation - 1f) * 80f).coerceIn(-90f, 90f))
                        .build()
                )
            }
            if (overlayBitmap != null) {
                add(OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap))))
            }
        }

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(muteAudio)
            .setEffects(Effects(audioProcessors, videoEffects))
            .build()

        Handler(Looper.getMainLooper()).post {
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        overlayBitmap?.recycle()
                        if (cont.isActive) cont.resume(outFile.absolutePath)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        overlayBitmap?.recycle()
                        runCatching { outFile.delete() }
                        if (cont.isActive) cont.resume(null)
                    }
                })
                .build()
            transformer.start(editedItem, outFile.absolutePath)
        }
    }
    if (transformed != null) return transformed
    return trimVideoWithMuxerFallback(context, srcPath, startMs, endMs, muteAudio)
}

private suspend fun trimVideoWithMuxerFallback(
    context: Context,
    srcPath: String,
    startMs: Long,
    endMs: Long,
    muteAudio: Boolean
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val outFile = File(context.cacheDir, "trimmed_vid_${System.currentTimeMillis()}.mp4")
        val extractor = android.media.MediaExtractor()
        extractor.setDataSource(srcPath)
        val muxer = android.media.MediaMuxer(outFile.absolutePath, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackIndexMap = HashMap<Int, Int>()
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("video/") || (!muteAudio && mime.startsWith("audio/"))) {
                extractor.selectTrack(i)
                trackIndexMap[i] = muxer.addTrack(format)
            }
        }
        if (trackIndexMap.isEmpty()) {
            extractor.release()
            muxer.release()
            return@withContext null
        }
        muxer.start()
        val startUs = startMs.coerceAtLeast(0L) * 1000L
        val endUs = endMs.coerceAtLeast(startMs + 500L) * 1000L
        extractor.seekTo(startUs, android.media.MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val buffer = java.nio.ByteBuffer.allocate(512 * 1024)
        val bufferInfo = android.media.MediaCodec.BufferInfo()
        while (true) {
            bufferInfo.offset = 0
            bufferInfo.size = extractor.readSampleData(buffer, 0)
            if (bufferInfo.size < 0) break
            val sampleTime = extractor.sampleTime
            if (sampleTime > endUs) break
            if (sampleTime >= startUs) {
                bufferInfo.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                val sampleFlags = extractor.sampleFlags
                var codecFlags = 0
                if ((sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    codecFlags = codecFlags or android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                }
                if ((sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                    codecFlags = codecFlags or android.media.MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                }
                bufferInfo.flags = codecFlags
                val dstTrack = trackIndexMap[extractor.sampleTrackIndex]
                if (dstTrack != null) {
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                }
            }
            extractor.advance()
        }
        muxer.stop()
        muxer.release()
        extractor.release()
        if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
    }.getOrNull()
}
