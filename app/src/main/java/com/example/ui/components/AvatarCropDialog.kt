package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Full-screen circular/square Avatar Cropper Dialog (pan, pinch-to-zoom, slider zoom, 90° rotation).
 * Outputs a crisp 1024x1024 JPEG Uri ready for MAX profile / group avatar upload.
 */
@Composable
fun AvatarCropDialog(
    sourceUri: Uri,
    title: String = "Обрезка аватара",
    onDismiss: () -> Unit,
    onCropped: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var rawBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(sourceUri) { mutableStateOf(false) }
    var rotationQuarterTurns by remember(sourceUri) { mutableIntStateOf(0) }
    var scale by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUri) {
        loadFailed = false
        rawBitmap = withContext(Dispatchers.IO) {
            decodeAvatarBitmapWithExif(context, sourceUri, maxDim = 2048)
        }
        if (rawBitmap == null) loadFailed = true
    }

    val displayBitmap = remember(rawBitmap, rotationQuarterTurns) {
        val bmp = rawBitmap ?: return@remember null
        val deg = (rotationQuarterTurns % 4) * 90
        if (deg == 0) bmp else rotateBitmap(bmp, deg.toFloat())
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !saving)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0C10))
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("avatar_crop_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top bar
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
                        modifier = Modifier.testTag("avatar_crop_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Отмена",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            enabled = !saving && displayBitmap != null,
                            onClick = {
                                rotationQuarterTurns = (rotationQuarterTurns + 1) % 4
                                offsetX = 0f
                                offsetY = 0f
                            },
                            modifier = Modifier.testTag("avatar_crop_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RotateRight,
                                contentDescription = "Повернуть на 90°",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            enabled = !saving && displayBitmap != null,
                            onClick = {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                                rotationQuarterTurns = 0
                            },
                            modifier = Modifier.testTag("avatar_crop_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Сбросить",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Crop Stage
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                    val cropDiameterPx = (min(stageW, stageH) * 0.84f).coerceAtLeast(120f)
                    val cropRadiusPx = cropDiameterPx / 2f

                    val bmp = displayBitmap
                    if (bmp != null) {
                        // Compute base size so the bitmap's shorter side fills the crop circle at scale = 1f
                        val baseScale = cropDiameterPx / min(bmp.width, bmp.height).toFloat()
                        val drawnBaseW = bmp.width * baseScale
                        val drawnBaseH = bmp.height * baseScale

                        fun clampOffsets(s: Float, ox: Float, oy: Float): Pair<Float, Float> {
                            val maxX = ((drawnBaseW * s - cropDiameterPx) / 2f).coerceAtLeast(0f)
                            val maxY = ((drawnBaseH * s - cropDiameterPx) / 2f).coerceAtLeast(0f)
                            return ox.coerceIn(-maxX, maxX) to oy.coerceIn(-maxY, maxY)
                        }

                        val (clampedX, clampedY) = clampOffsets(scale, offsetX, offsetY)
                        LaunchedEffect(clampedX, clampedY, bmp) {
                            if (clampedX != offsetX) offsetX = clampedX
                            if (clampedY != offsetY) offsetY = clampedY
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(bmp, cropDiameterPx) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                        val (nx, ny) = clampOffsets(nextScale, offsetX + pan.x, offsetY + pan.y)
                                        scale = nextScale
                                        offsetX = nx
                                        offsetY = ny
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.foundation.Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = title,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .size(
                                        width = with(density) { drawnBaseW.toDp() },
                                        height = with(density) { drawnBaseH.toDp() }
                                    )
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = clampedX
                                        translationY = clampedY
                                    }
                            )

                            // Circular dark vignette mask + subtle rule-of-thirds guide
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            ) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                drawRect(color = Color.Black.copy(alpha = 0.62f))
                                drawCircle(
                                    color = Color.Transparent,
                                    radius = cropRadiusPx,
                                    center = Offset(cx, cy),
                                    blendMode = BlendMode.Clear
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.92f),
                                    radius = cropRadiusPx,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                // Subtle center crosshair ticks inside circle
                                val third = cropDiameterPx / 3f
                                val left = cx - cropRadiusPx
                                val top = cy - cropRadiusPx
                                val gridColor = Color.White.copy(alpha = 0.22f)
                                val strokePx = 1.dp.toPx()
                                drawLine(gridColor, Offset(left + third, top + third * 0.25f), Offset(left + third, top + cropDiameterPx - third * 0.25f), strokePx)
                                drawLine(gridColor, Offset(left + third * 2f, top + third * 0.25f), Offset(left + third * 2f, top + cropDiameterPx - third * 0.25f), strokePx)
                                drawLine(gridColor, Offset(left + third * 0.25f, top + third), Offset(left + cropDiameterPx - third * 0.25f, top + third), strokePx)
                                drawLine(gridColor, Offset(left + third * 0.25f, top + third * 2f), Offset(left + cropDiameterPx - third * 0.25f, top + third * 2f), strokePx)
                            }
                        }

                        // Save action anchored at bottom
                        Surface(
                            color = Color(0xFF141821).copy(alpha = 0.94f),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ZoomIn,
                                        contentDescription = "Масштаб",
                                        tint = Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Slider(
                                        value = scale,
                                        onValueChange = { nextScale ->
                                            val (nx, ny) = clampOffsets(nextScale, offsetX, offsetY)
                                            scale = nextScale
                                            offsetX = nx
                                            offsetY = ny
                                        },
                                        valueRange = 1f..5f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${"%.1f".format(scale)}x",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                }

                                Button(
                                    enabled = !saving,
                                    onClick = {
                                        saving = true
                                        val snapScale = scale
                                        val snapOx = clampedX
                                        val snapOy = clampedY
                                        scope.launch {
                                            val outUri = withContext(Dispatchers.IO) {
                                                renderCroppedAvatarToFile(
                                                    context = context,
                                                    source = bmp,
                                                    cropDiameterPx = cropDiameterPx,
                                                    baseScale = baseScale,
                                                    userScale = snapScale,
                                                    offsetX = snapOx,
                                                    offsetY = snapOy,
                                                    outputSizePx = 1024
                                                )
                                            }
                                            saving = false
                                            if (outUri != null) {
                                                onCropped(outUri)
                                            } else {
                                                onCropped(sourceUri)
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("avatar_crop_confirm_button")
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
                                        Text("Применить", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else if (loadFailed) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Не удалось открыть фото", color = Color.White)
                            Button(onClick = { onCropped(sourceUri) }) {
                                Text("Использовать как есть")
                            }
                        }
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
            }
        }
    }
}

private fun decodeAvatarBitmapWithExif(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return decoded
        }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }.getOrNull()
}

private fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
    val m = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
}

private fun renderCroppedAvatarToFile(
    context: Context,
    source: Bitmap,
    cropDiameterPx: Float,
    baseScale: Float,
    userScale: Float,
    offsetX: Float,
    offsetY: Float,
    outputSizePx: Int
): Uri? {
    return runCatching {
        val totalScale = (baseScale * userScale).coerceAtLeast(0.0001f)
        val srcCropSize = (cropDiameterPx / totalScale).coerceIn(1f, min(source.width, source.height).toFloat())
        val srcCenterX = (source.width / 2f) - (offsetX / totalScale)
        val srcCenterY = (source.height / 2f) - (offsetY / totalScale)
        val srcLeft = (srcCenterX - srcCropSize / 2f).coerceIn(0f, (source.width - srcCropSize).coerceAtLeast(0f))
        val srcTop = (srcCenterY - srcCropSize / 2f).coerceIn(0f, (source.height - srcCropSize).coerceAtLeast(0f))

        val outBmp = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcRect = android.graphics.Rect(
            srcLeft.toInt(),
            srcTop.toInt(),
            (srcLeft + srcCropSize).toInt().coerceAtMost(source.width),
            (srcTop + srcCropSize).toInt().coerceAtMost(source.height)
        )
        val dstRect = android.graphics.Rect(0, 0, outputSizePx, outputSizePx)
        canvas.drawBitmap(source, srcRect, dstRect, paint)

        val outFile = File(context.cacheDir, "avatar_crop_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            outBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        outBmp.recycle()
        Uri.fromFile(outFile)
    }.getOrNull()
}
