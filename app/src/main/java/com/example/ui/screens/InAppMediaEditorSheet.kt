package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.MaxUiHelpers
import com.example.localization.FluxStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.math.roundToInt

sealed interface InAppMediaInput {
    data class PhotoGallery(
        val paths: List<String>,
        val initialIndex: Int = 0,
        val startInEditor: Boolean = false
    ) : InAppMediaInput

    data class VideoSingle(
        val path: String,
        val startInEditor: Boolean = false
    ) : InAppMediaInput
}

private enum class MediaFilterPreset(val label: String) {
    ORIGINAL("Оригинал"),
    VIVID("Ярко"),
    WARM("Тёплый"),
    COOL("Холодный"),
    MONO("Ч/Б")
}

private enum class CropAspectMode(val label: String, val ratio: Float?) {
    FREE("Свободно", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f)
}

private data class NormStroke(
    val points: List<Offset>,
    val color: Color,
    val widthNorm: Float
)

private data class TextOverlayItem(
    val text: String,
    val color: Color,
    val normX: Float,
    val normY: Float
)

@Composable
fun InAppMediaViewerAndEditor(
    input: InAppMediaInput,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSendPhoto: (path: String, caption: String, hasSpoiler: Boolean) -> Unit,
    onSendVideo: (path: String, caption: String, hasSpoiler: Boolean, durationSec: Int, asVideoNote: Boolean) -> Unit,
    onPostPhotoStory: (path: String, caption: String) -> Unit,
    onPostVideoStory: (path: String, durationSec: Double, caption: String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0E0F12),
            contentColor = Color.White
        ) {
            when (input) {
                is InAppMediaInput.PhotoGallery -> InAppPhotoViewerEditor(
                    paths = input.paths,
                    initialIndex = input.initialIndex,
                    startInEditor = input.startInEditor,
                    strings = strings,
                    onDismiss = onDismiss,
                    onSendPhoto = onSendPhoto,
                    onPostStory = onPostPhotoStory
                )
                is InAppMediaInput.VideoSingle -> InAppVideoPlayerEditor(
                    videoPath = input.path,
                    startInEditor = input.startInEditor,
                    strings = strings,
                    onDismiss = onDismiss,
                    onSendVideo = onSendVideo,
                    onPostStory = onPostVideoStory
                )
            }
        }
    }
}

@Composable
private fun InAppPhotoViewerEditor(
    paths: List<String>,
    initialIndex: Int,
    startInEditor: Boolean,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSendPhoto: (path: String, caption: String, hasSpoiler: Boolean) -> Unit,
    onPostStory: (path: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val safePaths = remember(paths) { paths.filter { File(it).exists() } }
    if (safePaths.isEmpty()) {
        onDismiss()
        return
    }

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, safePaths.lastIndex),
        pageCount = { safePaths.size }
    )
    var isEditing by remember(startInEditor) { mutableStateOf(startInEditor) }
    var activeToolTab by remember { mutableIntStateOf(0) } // 0=Crop/Rotate, 1=Brush, 2=Text, 3=Filters

    // Synchronous editing state for current image
    val currentPath = safePaths[pagerState.currentPage]
    var rotationDegrees by remember(currentPath) { mutableIntStateOf(0) }
    var cropMode by remember(currentPath) { mutableStateOf(CropAspectMode.FREE) }
    var filterPreset by remember(currentPath) { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var brightness by remember(currentPath) { mutableFloatStateOf(0f) } // -0.4..0.4
    var contrast by remember(currentPath) { mutableFloatStateOf(1f) } // 0.6..1.6
    var hasSpoiler by remember(currentPath) { mutableStateOf(false) }
    var caption by remember(currentPath) { mutableStateOf("") }

    val strokes = remember(currentPath) { mutableStateListOf<NormStroke>() }
    var currentStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var brushColor by remember { mutableStateOf(Color(0xFFFF6B6B)) }
    var brushWidthNorm by remember { mutableFloatStateOf(0.012f) }

    val textOverlays = remember(currentPath) { mutableStateListOf<TextOverlayItem>() }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }

    val colorMatrixArray = remember(filterPreset, brightness, contrast) {
        buildFilterColorMatrix(filterPreset, brightness, contrast)
    }

    val previewBitmap = remember(currentPath) {
        decodeSampledBitmap(currentPath, 1600)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar: Mode Switcher (View <-> Edit) + Counter + Close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("media_close_button")) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (safePaths.size > 1 && !isEditing) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${safePaths.size}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isEditing) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { isEditing = !isEditing }
                        .testTag("toggle_photo_editor_mode")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Rounded.Visibility else Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isEditing) strings.viewMedia else strings.editMedia,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }

            IconButton(
                onClick = { hasSpoiler = !hasSpoiler },
                modifier = Modifier.testTag("photo_spoiler_toggle")
            ) {
                Icon(
                    imageVector = Icons.Rounded.HideImage,
                    contentDescription = strings.spoilerLabel,
                    tint = if (hasSpoiler) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.7f)
                )
            }
        }

        // Canvas Area: Swipable & Zoomable in View Mode OR Interactive Editing Canvas in Edit Mode
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (!isEditing) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pagePath = safePaths[page]
                    val bmp = remember(pagePath) { decodeSampledBitmap(pagePath, 1600) }
                    var scale by remember(pagePath) { mutableFloatStateOf(1f) }
                    var pan by remember(pagePath) { mutableStateOf(Offset.Zero) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(pagePath) {
                                detectTransformGestures { _, panChange, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 4.5f)
                                    scale = nextScale
                                    pan = if (nextScale > 1f) pan + panChange else Offset.Zero
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = strings.photoLabel,
                                contentScale = ContentScale.Fit,
                                colorFilter = if (page == pagerState.currentPage) {
                                    ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(colorMatrixArray))
                                } else null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = pan.x
                                        translationY = pan.y
                                        if (page == pagerState.currentPage) {
                                            rotationZ = rotationDegrees.toFloat()
                                        }
                                    }
                            )
                        }
                    }
                }
            } else {
                // Interactive Editing Surface
                if (previewBitmap != null) {
                    val rotatedAspect = remember(previewBitmap, rotationDegrees, cropMode) {
                        cropMode.ratio ?: run {
                            val w = previewBitmap.width.toFloat()
                            val h = previewBitmap.height.toFloat()
                            if (rotationDegrees % 180 != 0) (h / w).coerceIn(0.4f, 2.2f)
                            else (w / h).coerceIn(0.4f, 2.2f)
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .aspectRatio(rotatedAspect, matchHeightConstraintsFirst = true)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = if (cropMode.ratio != null) ContentScale.Crop else ContentScale.Fit,
                            colorFilter = ColorFilter.colorMatrix(
                                androidx.compose.ui.graphics.ColorMatrix(colorMatrixArray)
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = rotationDegrees.toFloat() }
                        )

                        // Drawing Canvas
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (activeToolTab == 1) {
                                        Modifier.pointerInput(brushColor, brushWidthNorm) {
                                            detectDragGestures(
                                                onDragStart = { pos ->
                                                    val norm = Offset(
                                                        (pos.x / boxW).coerceIn(0f, 1f),
                                                        (pos.y / boxH).coerceIn(0f, 1f)
                                                    )
                                                    currentStrokePoints = listOf(norm)
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val norm = Offset(
                                                        (change.position.x / boxW).coerceIn(0f, 1f),
                                                        (change.position.y / boxH).coerceIn(0f, 1f)
                                                    )
                                                    currentStrokePoints = currentStrokePoints + norm
                                                },
                                                onDragEnd = {
                                                    if (currentStrokePoints.size >= 2) {
                                                        strokes.add(NormStroke(currentStrokePoints, brushColor, brushWidthNorm))
                                                    }
                                                    currentStrokePoints = emptyList()
                                                }
                                            )
                                        }
                                    } else Modifier
                                )
                        ) {
                            fun drawNormStroke(pts: List<Offset>, color: Color, wNorm: Float) {
                                if (pts.size < 2) return
                                val path = Path()
                                path.moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                for (i in 1 until pts.size) {
                                    path.lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = color,
                                    style = Stroke(
                                        width = wNorm * size.minDimension,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                            strokes.forEach { s -> drawNormStroke(s.points, s.color, s.widthNorm) }
                            if (currentStrokePoints.size >= 2) {
                                drawNormStroke(currentStrokePoints, brushColor, brushWidthNorm)
                            }
                        }

                        // Draggable Text Overlays
                        textOverlays.forEachIndexed { idx, item ->
                            Text(
                                text = item.text,
                                color = item.color,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset {
                                        IntOffset(
                                            (item.normX * boxW).roundToInt(),
                                            (item.normY * boxH).roundToInt()
                                        )
                                    }
                                    .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .pointerInput(idx) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            val cur = textOverlays[idx]
                                            textOverlays[idx] = cur.copy(
                                                normX = (cur.normX + drag.x / boxW).coerceIn(0.02f, 0.85f),
                                                normY = (cur.normY + drag.y / boxH).coerceIn(0.02f, 0.88f)
                                            )
                                        }
                                    }
                            )
                        }
                    }
                }
            }

            if (exporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        // Synchronous Editor Tool Controls
        AnimatedVisibility(visible = isEditing) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17191E))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    EditorToolTabButton(Icons.Rounded.Crop, strings.cropRotate, activeToolTab == 0) { activeToolTab = 0 }
                    EditorToolTabButton(Icons.Rounded.Brush, strings.drawBrush, activeToolTab == 1) { activeToolTab = 1 }
                    EditorToolTabButton(Icons.Rounded.TextFields, strings.addText, activeToolTab == 2) {
                        activeToolTab = 2
                        showAddTextDialog = true
                    }
                    EditorToolTabButton(Icons.Rounded.AutoFixHigh, strings.filtersLabel, activeToolTab == 3) { activeToolTab = 3 }
                }

                when (activeToolTab) {
                    0 -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                                    label = { Text("90° (${rotationDegrees}°)") },
                                    leadingIcon = { Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            items(CropAspectMode.entries) { mode ->
                                FilterChip(
                                    selected = cropMode == mode,
                                    onClick = { cropMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                    }
                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Color(0xFFFF6B6B),
                                Color(0xFFFFD93D),
                                Color(0xFF6BCB77),
                                Color(0xFF4D96FF),
                                Color.White,
                                Color.Black
                            ).forEach { c ->
                                Surface(
                                    shape = CircleShape,
                                    color = c,
                                    border = if (brushColor == c) BorderStroke(2.5.dp, Color.White) else null,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clickable { brushColor = c }
                                ) {}
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                                enabled = strokes.isNotEmpty()
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = Color.White)
                            }
                        }
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(onClick = { showAddTextDialog = true }) {
                                Text("+ ${strings.addText}")
                            }
                            if (textOverlays.isNotEmpty()) {
                                TextButton(onClick = { textOverlays.removeAt(textOverlays.lastIndex) }) {
                                    Text("Удалить текст", color = Color(0xFFFF8A80))
                                }
                            }
                        }
                    }
                    3 -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MediaFilterPreset.entries) { preset ->
                                FilterChip(
                                    selected = filterPreset == preset,
                                    onClick = { filterPreset = preset },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Яркость", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(68.dp))
                            Slider(
                                value = brightness,
                                onValueChange = { brightness = it },
                                valueRange = -0.35f..0.35f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Контраст", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(68.dp))
                            Slider(
                                value = contrast,
                                onValueChange = { contrast = it },
                                valueRange = 0.6f..1.6f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Caption & Bottom Send/Story Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF14161A))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text("Подпись…", color = Color.White.copy(alpha = 0.55f)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = true,
                    keyboardType = KeyboardType.Text
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.65f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f)
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        exporting = true
                        val outPath = renderEditedPhoto(
                            context = context,
                            srcPath = currentPath,
                            rotationDegrees = rotationDegrees,
                            cropRatio = cropMode.ratio,
                            colorMatrix = colorMatrixArray,
                            strokes = strokes.toList(),
                            textOverlays = textOverlays.toList()
                        ) ?: currentPath
                        exporting = false
                        onPostStory(outPath, caption)
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.testTag("photo_post_story_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = strings.postToStory, modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = {
                    scope.launch {
                        exporting = true
                        val outPath = renderEditedPhoto(
                            context = context,
                            srcPath = currentPath,
                            rotationDegrees = rotationDegrees,
                            cropRatio = cropMode.ratio,
                            colorMatrix = colorMatrixArray,
                            strokes = strokes.toList(),
                            textOverlays = textOverlays.toList()
                        ) ?: currentPath
                        exporting = false
                        onSendPhoto(outPath, caption, hasSpoiler)
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("photo_editor_send_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = strings.sendPhoto, tint = Color.White)
            }
        }
    }

    if (showAddTextDialog) {
        var txt by remember { mutableStateOf("") }
        var txtColor by remember { mutableStateOf(Color.White) }
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text(strings.addText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = txt,
                        onValueChange = { txt = it },
                        label = { Text(strings.addText) },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Color.White, Color(0xFFFFD93D), Color(0xFFFF6B6B), Color(0xFF4D96FF), Color(0xFF6BCB77)).forEach { c ->
                            Surface(
                                shape = CircleShape,
                                color = c,
                                border = if (txtColor == c) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { txtColor = c }
                            ) {}
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (txt.isNotBlank()) {
                            textOverlays.add(TextOverlayItem(txt.trim(), txtColor, 0.2f, 0.45f))
                        }
                        showAddTextDialog = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

private enum class VideoEditTab(val label: String) {
    TRIM("Обрезка"),
    QUALITY("Качество"),
    FILTER("Фильтр")
}

@OptIn(UnstableApi::class)
@Composable
private fun InAppVideoPlayerEditor(
    videoPath: String,
    startInEditor: Boolean,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSendVideo: (path: String, caption: String, hasSpoiler: Boolean, durationSec: Int, asVideoNote: Boolean) -> Unit,
    onPostStory: (path: String, durationSec: Double, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val videoMeta = remember(videoPath) {
        val r = MediaMetadataRetriever()
        var durMs = 5000L
        var width = 0
        var height = 0
        var metaRot = 0
        runCatching {
            r.setDataSource(videoPath)
            durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
            width = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            metaRot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        }
        runCatching { r.release() }
        val effW = if (metaRot % 180 != 0) height else width
        val effH = if (metaRot % 180 != 0) width else height
        val ratio = if (effW > 0 && effH > 0) (effW.toFloat() / effH.toFloat()).coerceIn(0.35f, 3.0f) else (9f / 16f)
        Triple(durMs.coerceAtLeast(1000L), ratio, metaRot)
    }
    val totalDurationMs = videoMeta.first
    var videoAspectRatio by remember(videoPath) { mutableFloatStateOf(videoMeta.second) }

    // Start in clean uncluttered preview mode; expand edit tools ONLY when user taps the edit icon
    var showEditPanel by remember(videoPath) { mutableStateOf(false) }
    var activeEditTab by remember(videoPath) { mutableStateOf(VideoEditTab.TRIM) }
    var showMoreActions by remember { mutableStateOf(false) }
    var isPlaying by remember(videoPath) { mutableStateOf(true) }
    var currentPosMs by remember(videoPath) { mutableFloatStateOf(0f) }

    var trimStartSec by remember(videoPath) { mutableFloatStateOf(0f) }
    var trimEndSec by remember(videoPath) { mutableFloatStateOf((totalDurationMs / 1000f).coerceAtLeast(1f)) }
    var rotationDegrees by remember(videoPath) { mutableIntStateOf(0) }
    var filterPreset by remember(videoPath) { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var qualityPreset by remember(videoPath) { mutableStateOf(VideoQualityPreset.ORIGINAL) }
    var muteAudio by remember(videoPath) { mutableStateOf(false) }
    var hasSpoiler by remember(videoPath) { mutableStateOf(false) }
    var caption by remember(videoPath) { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }

    val exoPlayer = remember(videoPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    val rawRatio = (videoSize.width.toFloat() * par) / videoSize.height.toFloat()
                    if (rawRatio in 0.25f..4.0f) {
                        videoAspectRatio = rawRatio
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(muteAudio) {
        exoPlayer.volume = if (muteAudio) 0f else 1f
    }

    LaunchedEffect(trimStartSec, trimEndSec, exoPlayer) {
        while (true) {
            val startMs = (trimStartSec * 1000f).toLong()
            val endMs = (trimEndSec * 1000f).toLong()
            val pos = exoPlayer.currentPosition
            currentPosMs = pos.toFloat()
            if (pos < startMs || (endMs > startMs + 300L && pos >= endMs)) {
                exoPlayer.seekTo(startMs)
            }
            delay(180)
        }
    }

    val tintOverlay = when (filterPreset) {
        MediaFilterPreset.WARM -> Color(0x28FFB74D)
        MediaFilterPreset.COOL -> Color(0x284FC3F7)
        MediaFilterPreset.VIVID -> Color(0x1AE91E63)
        MediaFilterPreset.MONO -> Color(0x45808080)
        MediaFilterPreset.ORIGINAL -> Color.Transparent
    }

    val effectiveRatio = if (rotationDegrees % 180 != 0) {
        (1f / videoAspectRatio.coerceAtLeast(0.25f)).coerceIn(0.35f, 3.0f)
    } else {
        videoAspectRatio
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D11))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal, clean top bar (Close, Mute, Edit Tools toggle, Spoiler)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { muteAudio = !muteAudio },
                    modifier = Modifier.testTag("editor_video_mute_button")
                ) {
                    Icon(
                        imageVector = if (muteAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = strings.muteAudio,
                        tint = if (muteAudio) Color(0xFFFF8A80) else Color.White.copy(alpha = 0.85f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (showEditPanel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showEditPanel = !showEditPanel }
                        .testTag("toggle_video_editor_mode")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (showEditPanel) "Готово" else "Изменить",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                IconButton(onClick = { hasSpoiler = !hasSpoiler }) {
                    Icon(
                        imageVector = Icons.Rounded.HideImage,
                        contentDescription = strings.spoilerLabel,
                        tint = if (hasSpoiler) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.78f)
                    )
                }
            }
        }

        // Spacious, exact aspect-ratio TextureView video preview (NEVER squashed or stretched!)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val containerW = maxWidth
            val containerH = maxHeight
            val containerRatio = if (containerH.value > 0f) containerW.value / containerH.value else 1f
            val (fitW, fitH) = if (effectiveRatio > containerRatio) {
                containerW to (containerW / effectiveRatio)
            } else {
                (containerH * effectiveRatio) to containerH
            }
            val unrotatedW = if (rotationDegrees % 180 != 0) fitH else fitW
            val unrotatedH = if (rotationDegrees % 180 != 0) fitW else fitH

            Box(
                modifier = Modifier
                    .size(width = fitW, height = fitH)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .clickable {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            exoPlayer.play()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            exoPlayer.setVideoTextureView(this)
                        }
                    },
                    update = { tv ->
                        exoPlayer.setVideoTextureView(tv)
                    },
                    modifier = Modifier
                        .size(width = unrotatedW, height = unrotatedH)
                        .graphicsLayer { rotationZ = rotationDegrees.toFloat() }
                )

                if (tintOverlay != Color.Transparent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(tintOverlay)
                    )
                }

                if (!isPlaying && !exporting) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Воспроизвести",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }

            // Compact unobtrusive duration + quality badge at bottom-start of preview
            val clipDurSec = (trimEndSec - trimStartSec).toInt().coerceAtLeast(1)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = "${MaxUiHelpers.formatDuration(clipDurSec)} • ${qualityPreset.shortLabel}${if (muteAudio) " • Без звука" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            if (exporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Обработка видео…", color = Color.White)
                    }
                }
            }
        }

        // Sleek minimal playback scrubber when edit panel is collapsed
        if (!showEditPanel) {
            val startMs = (trimStartSec * 1000f).coerceAtLeast(0f)
            val endMs = (trimEndSec * 1000f).coerceAtLeast(startMs + 500f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = MaxUiHelpers.formatDuration((currentPosMs / 1000f).toInt().coerceAtLeast(0)),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
                Slider(
                    value = currentPosMs.coerceIn(startMs, endMs),
                    onValueChange = { target ->
                        currentPosMs = target
                        exoPlayer.seekTo(target.toLong())
                    },
                    valueRange = startMs..endMs,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                )
                Text(
                    text = MaxUiHelpers.formatDuration((endMs / 1000f).toInt()),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }

        // Collapsible single-tool edit tray (only ONE compact control row visible at a time)
        AnimatedVisibility(visible = showEditPanel) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF15181F))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoEditTab.entries.forEach { tab ->
                            FilterChip(
                                selected = activeEditTab == tab,
                                onClick = { activeEditTab = tab },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                    IconButton(
                        onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RotateRight,
                            contentDescription = "Повернуть",
                            tint = if (rotationDegrees != 0) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                }

                when (activeEditTab) {
                    VideoEditTab.TRIM -> {
                        val maxSec = (totalDurationMs / 1000f).coerceAtLeast(1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = MaxUiHelpers.formatDuration(trimStartSec.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "${strings.trimVideo}: ${MaxUiHelpers.formatDuration((trimEndSec - trimStartSec).toInt().coerceAtLeast(1))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Text(
                                text = MaxUiHelpers.formatDuration(trimEndSec.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        RangeSlider(
                            value = trimStartSec..trimEndSec,
                            onValueChange = { range ->
                                if (range.endInclusive - range.start >= 0.8f) {
                                    trimStartSec = range.start
                                    trimEndSec = range.endInclusive
                                }
                            },
                            valueRange = 0f..maxSec
                        )
                    }
                    VideoEditTab.QUALITY -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(VideoQualityPreset.entries) { q ->
                                FilterChip(
                                    selected = qualityPreset == q,
                                    onClick = { qualityPreset = q },
                                    label = { Text(q.label) },
                                    modifier = Modifier.testTag("video_quality_${q.name.lowercase()}")
                                )
                            }
                        }
                    }
                    VideoEditTab.FILTER -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MediaFilterPreset.entries) { preset ->
                                FilterChip(
                                    selected = filterPreset == preset,
                                    onClick = { filterPreset = preset },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean, uncluttered bottom send bar (Caption + compact More menu + Send)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF12141A))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text("Подпись…", color = Color.White.copy(alpha = 0.55f)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = true,
                    keyboardType = KeyboardType.Text
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.24f)
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f)
            )

            Box {
                IconButton(
                    onClick = { showMoreActions = true },
                    modifier = Modifier.testTag("video_editor_more_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Дополнительно",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
                DropdownMenu(
                    expanded = showMoreActions,
                    onDismissRequest = { showMoreActions = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Опубликовать в историю") },
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        onClick = {
                            showMoreActions = false
                            scope.launch {
                                exporting = true
                                val isUnmodified = trimStartSec <= 0.1f &&
                                    trimEndSec >= (totalDurationMs / 1000f) - 0.2f &&
                                    rotationDegrees == 0 &&
                                    filterPreset == MediaFilterPreset.ORIGINAL &&
                                    qualityPreset == VideoQualityPreset.ORIGINAL &&
                                    !muteAudio
                                val outPath = if (isUnmodified) {
                                    videoPath
                                } else {
                                    transformVideoWithMedia3(
                                        context = context,
                                        srcPath = videoPath,
                                        startMs = (trimStartSec * 1000f).toLong(),
                                        endMs = (trimEndSec * 1000f).toLong(),
                                        rotationDegrees = rotationDegrees,
                                        filter = filterPreset,
                                        muteAudio = muteAudio,
                                        maxHeight = qualityPreset.maxHeight
                                    ) ?: videoPath
                                }
                                val dur = (trimEndSec - trimStartSec).toDouble().coerceAtLeast(1.0)
                                exporting = false
                                onPostStory(outPath, dur, caption)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Отправить кружком") },
                        leadingIcon = { Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null) },
                        onClick = {
                            showMoreActions = false
                            scope.launch {
                                exporting = true
                                val outPath = transformVideoWithMedia3(
                                    context = context,
                                    srcPath = videoPath,
                                    startMs = (trimStartSec * 1000f).toLong(),
                                    endMs = ((trimStartSec + (trimEndSec - trimStartSec).coerceAtMost(59f)) * 1000f).toLong(),
                                    rotationDegrees = rotationDegrees,
                                    filter = filterPreset,
                                    muteAudio = muteAudio,
                                    maxHeight = 480
                                ) ?: videoPath
                                val dur = (trimEndSec - trimStartSec).toInt().coerceIn(1, 59)
                                exporting = false
                                onSendVideo(outPath, "", false, dur, true)
                            }
                        }
                    )
                }
            }

            IconButton(
                onClick = {
                    scope.launch {
                        exporting = true
                        val isUnmodified = trimStartSec <= 0.1f &&
                            trimEndSec >= (totalDurationMs / 1000f) - 0.2f &&
                            rotationDegrees == 0 &&
                            filterPreset == MediaFilterPreset.ORIGINAL &&
                            qualityPreset == VideoQualityPreset.ORIGINAL &&
                            !muteAudio
                        val outPath = if (isUnmodified) {
                            videoPath
                        } else {
                            transformVideoWithMedia3(
                                context = context,
                                srcPath = videoPath,
                                startMs = (trimStartSec * 1000f).toLong(),
                                endMs = (trimEndSec * 1000f).toLong(),
                                rotationDegrees = rotationDegrees,
                                filter = filterPreset,
                                muteAudio = muteAudio,
                                maxHeight = qualityPreset.maxHeight
                            ) ?: videoPath
                        }
                        val dur = (trimEndSec - trimStartSec).toInt().coerceAtLeast(1)
                        exporting = false
                        onSendVideo(outPath, caption, hasSpoiler, dur, false)
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("video_editor_send_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = strings.sendVideo, tint = Color.White)
            }
        }
    }
}

@Composable
private fun EditorToolTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.78f),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.78f),
            maxLines = 1
        )
    }
}

private fun decodeSampledBitmap(path: String, maxDim: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

private fun buildFilterColorMatrix(
    preset: MediaFilterPreset,
    brightness: Float,
    contrast: Float
): FloatArray {
    val cm = ColorMatrix()
    when (preset) {
        MediaFilterPreset.MONO -> cm.setSaturation(0f)
        MediaFilterPreset.VIVID -> cm.setSaturation(1.45f)
        MediaFilterPreset.WARM -> cm.set(
            floatArrayOf(
                1.12f, 0f, 0f, 0f, 8f,
                0f, 1.03f, 0f, 0f, 4f,
                0f, 0f, 0.88f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        MediaFilterPreset.COOL -> cm.set(
            floatArrayOf(
                0.90f, 0f, 0f, 0f, -5f,
                0f, 1.02f, 0f, 0f, 2f,
                0f, 0f, 1.16f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        MediaFilterPreset.ORIGINAL -> Unit
    }
    val translate = brightness * 255f + (1f - contrast) * 128f
    val adj = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    cm.postConcat(adj)
    return cm.array
}

private suspend fun renderEditedPhoto(
    context: Context,
    srcPath: String,
    rotationDegrees: Int,
    cropRatio: Float?,
    colorMatrix: FloatArray,
    strokes: List<NormStroke>,
    textOverlays: List<TextOverlayItem>
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val raw = decodeSampledBitmap(srcPath, 2048) ?: return@withContext null
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)

        val cropped = if (cropRatio != null) {
            val curRatio = rotated.width.toFloat() / rotated.height.toFloat()
            val (cw, ch) = if (curRatio > cropRatio) {
                (rotated.height * cropRatio).toInt() to rotated.height
            } else {
                rotated.width to (rotated.width / cropRatio).toInt()
            }
            val left = ((rotated.width - cw) / 2).coerceAtLeast(0)
            val top = ((rotated.height - ch) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(rotated, left, top, cw.coerceAtLeast(1), ch.coerceAtLeast(1))
        } else {
            rotated
        }

        val outBmp = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(colorMatrix))
        }
        canvas.drawBitmap(cropped, 0f, 0f, imgPaint)

        val minDim = minOf(outBmp.width, outBmp.height).toFloat()
        strokes.forEach { s ->
            if (s.points.size >= 2) {
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = s.widthNorm * minDim
                    color = s.color.toArgb()
                }
                val p = android.graphics.Path()
                p.moveTo(s.points.first().x * outBmp.width, s.points.first().y * outBmp.height)
                for (i in 1 until s.points.size) {
                    p.lineTo(s.points[i].x * outBmp.width, s.points[i].y * outBmp.height)
                }
                canvas.drawPath(p, strokePaint)
            }
        }

        textOverlays.forEach { t ->
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(110, 0, 0, 0)
            }
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = t.color.toArgb()
                textSize = minDim * 0.06f
                isFakeBoldText = true
            }
            val x = t.normX * outBmp.width
            val y = t.normY * outBmp.height + txtPaint.textSize
            val w = txtPaint.measureText(t.text)
            canvas.drawRoundRect(
                RectF(x - 14f, y - txtPaint.textSize - 6f, x + w + 14f, y + 14f),
                16f, 16f, bgPaint
            )
            canvas.drawText(t.text, x, y, txtPaint)
        }

        val outFile = File(context.cacheDir, "edited_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            outBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        outFile.absolutePath
    }.getOrNull()
}

private enum class VideoQualityPreset(val label: String, val shortLabel: String, val maxHeight: Int?) {
    ORIGINAL("Оригинал", "Оригинал", null),
    HD_720("720p (Сжатие)", "720p", 720),
    SD_480("480p (Эконом)", "480p", 480)
}

@OptIn(UnstableApi::class)
private suspend fun transformVideoWithMedia3(
    context: Context,
    srcPath: String,
    startMs: Long,
    endMs: Long,
    rotationDegrees: Int,
    filter: MediaFilterPreset,
    muteAudio: Boolean,
    maxHeight: Int? = null
): String? {
    val transformed = suspendCancellableCoroutine<String?> { cont ->
        val outFile = File(context.cacheDir, "edited_vid_${System.currentTimeMillis()}.mp4")
        val clipConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs.coerceAtLeast(0L))
            .setEndPositionMs(endMs.coerceAtLeast(startMs + 500L))
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.fromFile(File(srcPath)))
            .setClippingConfiguration(clipConfig)
            .build()

        val videoEffects = buildList<Effect> {
            if (maxHeight != null) {
                add(Presentation.createForShortSide(maxHeight))
            }
            if (rotationDegrees != 0) {
                add(ScaleAndRotateTransformation.Builder().setRotationDegrees(rotationDegrees.toFloat()).build())
            }
            when (filter) {
                MediaFilterPreset.MONO -> add(RgbFilter.createGrayscaleFilter())
                MediaFilterPreset.VIVID -> add(Contrast(0.25f))
                MediaFilterPreset.WARM -> add(
                    RgbAdjustment.Builder().setRedScale(1.15f).setBlueScale(0.85f).build()
                )
                MediaFilterPreset.COOL -> add(
                    RgbAdjustment.Builder().setRedScale(0.85f).setBlueScale(1.15f).build()
                )
                MediaFilterPreset.ORIGINAL -> Unit
            }
        }

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(muteAudio)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        Handler(Looper.getMainLooper()).post {
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(outFile.absolutePath)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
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
