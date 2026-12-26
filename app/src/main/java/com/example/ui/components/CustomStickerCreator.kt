package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.media.ExifInterface
import com.example.data.StickerFormatKind
import com.example.data.StickerItemUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

enum class CustomStickerShape(val labelRu: String) {
    ROUNDED("Скруглённый"),
    CIRCLE("Круг"),
    SQUARE("Квадрат")
}

object CustomStickerStore {
    const val CUSTOM_SET_ID: Long = -777_001L
    private const val PREFS_NAME = "flux_custom_stickers_v1"
    private const val KEY_ITEMS = "items_json"

    fun loadStickers(context: Context): List<StickerItemUi> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val path = o.optString("path").orEmpty()
                    if (path.isBlank() || !File(path).exists()) continue
                    val id = o.optLong("id", -(i + 1L))
                    val emoji = o.optString("emoji").orEmpty().ifBlank { "✨" }
                    add(
                        StickerItemUi(
                            fileId = id.toInt(),
                            localPath = path,
                            thumbPath = path,
                            emoji = emoji,
                            width = 512,
                            height = 512,
                            format = StickerFormatKind.WEBP,
                            stickerId = 0L,
                            remoteUrl = null,
                            lottieUrl = null,
                            isAnimated = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSticker(context: Context, bitmap: Bitmap, emoji: String): StickerItemUi? {
        return runCatching {
            val dir = File(context.filesDir, "custom_stickers")
            if (!dir.exists()) dir.mkdirs()
            val ts = System.currentTimeMillis()
            val outFile = File(dir, "sticker_$ts.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            val cleanEmoji = emoji.trim().ifBlank { "✨" }
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val arr = runCatching { JSONArray(prefs.getString(KEY_ITEMS, "[]") ?: "[]") }
                .getOrDefault(JSONArray())
            val next = JSONArray()
            next.put(
                JSONObject()
                    .put("id", ts)
                    .put("path", outFile.absolutePath)
                    .put("emoji", cleanEmoji)
            )
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val p = o.optString("path").orEmpty()
                if (p.isNotBlank() && File(p).exists()) next.put(o)
            }
            prefs.edit().putString(KEY_ITEMS, next.toString()).apply()
            StickerItemUi(
                fileId = ts.toInt(),
                localPath = outFile.absolutePath,
                thumbPath = outFile.absolutePath,
                emoji = cleanEmoji,
                width = 512,
                height = 512,
                format = StickerFormatKind.WEBP,
                stickerId = 0L,
                remoteUrl = null,
                lottieUrl = null,
                isAnimated = false
            )
        }.getOrNull()
    }

    fun deleteSticker(context: Context, localPath: String) {
        runCatching {
            File(localPath).delete()
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val arr = runCatching { JSONArray(prefs.getString(KEY_ITEMS, "[]") ?: "[]") }
                .getOrDefault(JSONArray())
            val next = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("path") != localPath) next.put(o)
            }
            prefs.edit().putString(KEY_ITEMS, next.toString()).apply()
        }
    }
}

@Composable
fun CustomStickerCreatorDialog(
    onDismiss: () -> Unit,
    onStickerCreated: (StickerItemUi) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var shape by remember { mutableStateOf(CustomStickerShape.ROUNDED) }
    var whiteOutline by remember { mutableStateOf(true) }
    var stickerCaption by remember { mutableStateOf("") }
    var selectedEmoji by remember { mutableStateOf("✨") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }

    val quickEmojis = remember { listOf("✨", "😂", "❤️", "🔥", "😎", "👍", "😭", "🎉", "🤯", "🙏") }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            sourceUri = uri
            zoom = 1f
            panX = 0f
            panY = 0f
        }
    }

    LaunchedEffect(sourceUri) {
        val u = sourceUri ?: return@LaunchedEffect
        sourceBitmap = withContext(Dispatchers.IO) {
            decodeStickerSourceBitmap(context, u, maxDim = 1024)
        }
    }

    val previewBitmap = remember(sourceBitmap, shape, whiteOutline, stickerCaption, zoom, panX, panY) {
        val src = sourceBitmap ?: return@remember null
        renderCustomStickerBitmap(
            source = src,
            shape = shape,
            whiteOutline = whiteOutline,
            caption = stickerCaption,
            zoom = zoom,
            panX = panX,
            panY = panY,
            outSize = 512
        )
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !saving)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("custom_sticker_creator_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        enabled = !saving,
                        onClick = onDismiss,
                        modifier = Modifier.testTag("sticker_creator_close_btn")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                    Text(
                        text = "Создать стикер",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(48.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Live sticker preview box
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .size(250.dp)
                            .pointerInput(sourceBitmap) {
                                detectTransformGestures { _, pan, z, _ ->
                                    if (sourceBitmap != null) {
                                        zoom = (zoom * z).coerceIn(1f, 4f)
                                        panX = (panX + pan.x).coerceIn(-220f, 220f)
                                        panY = (panY + pan.y).coerceIn(-220f, 220f)
                                    }
                                }
                            }
                            .clickable(enabled = sourceBitmap == null) {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("sticker_creator_preview_box")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap.asImageBitmap(),
                                    contentDescription = "Предпросмотр стикера",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp)
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(20.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Выберите фото для стикера",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Нажмите, чтобы открыть галерею",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier.testTag("sticker_creator_pick_photo_btn")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (sourceBitmap == null) "Выбрать фото" else "Другое фото")
                    }

                    // Shape selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CustomStickerShape.entries.forEach { s ->
                            FilterChip(
                                selected = shape == s,
                                onClick = { shape = s },
                                label = { Text(s.labelRu, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // White sticker outline switch
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Белая обводка стикера",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Классический контур как в стикерпаках",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = whiteOutline,
                                onCheckedChange = { whiteOutline = it },
                                modifier = Modifier.testTag("sticker_creator_outline_switch")
                            )
                        }
                    }

                    // Optional caption text on sticker
                    OutlinedTextField(
                        value = stickerCaption,
                        onValueChange = { if (it.length <= 36) stickerCaption = it },
                        singleLine = true,
                        label = { Text("Надпись на стикере (необязательно)") },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sticker_creator_caption_input")
                    )

                    // Emoji tag picker
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Эмодзи стикера",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(quickEmojis) { em ->
                                val active = selectedEmoji == em
                                Surface(
                                    shape = CircleShape,
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = if (active) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { selectedEmoji = em }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = em, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Save CTA
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        enabled = previewBitmap != null && !saving,
                        onClick = {
                            val bmpToSave = previewBitmap ?: return@Button
                            saving = true
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    CustomStickerStore.saveSticker(context, bmpToSave, selectedEmoji)
                                }
                                saving = false
                                if (saved != null) {
                                    onStickerCreated(saved)
                                }
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .height(52.dp)
                            .testTag("sticker_creator_save_btn")
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Сохранить в «Мои стикеры»", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

private fun decodeStickerSourceBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { s ->
                ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            else -> return decoded
        }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
    }.getOrNull()
}

private fun renderCustomStickerBitmap(
    source: Bitmap,
    shape: CustomStickerShape,
    whiteOutline: Boolean,
    caption: String,
    zoom: Float,
    panX: Float,
    panY: Float,
    outSize: Int
): Bitmap {
    val out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val pad = if (whiteOutline) outSize * 0.045f else outSize * 0.015f
    val rect = RectF(pad, pad, outSize - pad, outSize - pad)
    val cornerRadius = when (shape) {
        CustomStickerShape.ROUNDED -> rect.width() * 0.20f
        CustomStickerShape.CIRCLE -> rect.width() / 2f
        CustomStickerShape.SQUARE -> rect.width() * 0.04f
    }

    val clipPath = Path().apply {
        when (shape) {
            CustomStickerShape.CIRCLE -> addOval(rect, Path.Direction.CW)
            CustomStickerShape.ROUNDED, CustomStickerShape.SQUARE -> addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        }
    }

    // Draw white sticker outline behind image
    if (whiteOutline) {
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = outSize * 0.042f
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(clipPath, borderPaint)
    }

    // Draw center-cropped + zoomed/panned source image clipped to sticker shape
    val layerId = canvas.saveLayer(0f, 0f, outSize.toFloat(), outSize.toFloat(), null)
    val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
    canvas.drawPath(clipPath, maskPaint)

    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    }
    val baseScale = (rect.width() / min(source.width, source.height).toFloat()) * zoom.coerceIn(1f, 4f)
    val drawW = source.width * baseScale
    val drawH = source.height * baseScale
    val left = rect.centerX() - drawW / 2f + panX * (outSize / 250f)
    val top = rect.centerY() - drawH / 2f + panY * (outSize / 250f)
    canvas.drawBitmap(
        source,
        Rect(0, 0, source.width, source.height),
        RectF(left, top, left + drawW, top + drawH),
        imgPaint
    )
    canvas.restoreToCount(layerId)

    // Crisp inner white edge for polished finish
    if (whiteOutline) {
        val innerEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = outSize * 0.022f
        }
        canvas.drawPath(clipPath, innerEdge)
    }

    // Optional bold meme/sticker caption with dark outline at bottom
    val cleanCaption = caption.trim()
    if (cleanCaption.isNotEmpty()) {
        val textSizePx = (outSize * 0.095f).coerceIn(28f, 52f)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = textSizePx * 0.22f
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            style = Paint.Style.FILL
        }
        val y = rect.bottom - outSize * 0.08f
        canvas.drawText(cleanCaption, outSize / 2f, y, strokePaint)
        canvas.drawText(cleanCaption, outSize / 2f, y, fillPaint)
    }

    return out
}
