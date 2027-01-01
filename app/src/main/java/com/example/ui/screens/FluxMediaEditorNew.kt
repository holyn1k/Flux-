package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Rotate90DegreesCcw
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.localization.FluxStrings
import com.example.ui.theme.RubikFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class NewPhotoEditorMode {
    PREVIEW, CROP, MARKUP, ADJUST
}

@Composable
fun FluxNewMediaViewerAndEditor(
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            when (input) {
                is InAppMediaInput.PhotoGallery -> FluxNewPhotoEditorScreen(
                    paths = input.paths,
                    initialIndex = input.initialIndex,
                    isStoryMode = input.isStoryMode,
                    onDismiss = onDismiss,
                    onSendPhoto = onSendPhoto,
                    onPostStory = onPostPhotoStory
                )

                is InAppMediaInput.VideoSingle -> FluxNewVideoEditorScreen(
                    path = input.path,
                    isStoryMode = input.isStoryMode,
                    onDismiss = onDismiss,
                    onSendVideo = onSendVideo,
                    onPostStory = onPostVideoStory
                )
            }
        }
    }
}

@Composable
private fun FluxNewPhotoEditorScreen(
    paths: List<String>,
    initialIndex: Int,
    isStoryMode: Boolean,
    onDismiss: () -> Unit,
    onSendPhoto: (path: String, caption: String, hasSpoiler: Boolean) -> Unit,
    onPostStory: (path: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val safePaths = remember(paths) { paths.ifEmpty { listOf("") } }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, safePaths.lastIndex.coerceAtLeast(0)),
        pageCount = { safePaths.size }
    )
    val currentPath = safePaths.getOrElse(pagerState.currentPage) { safePaths.first() }

    var mode by remember { mutableStateOf(NewPhotoEditorMode.PREVIEW) }
    var caption by remember { mutableStateOf("") }
    var hasSpoiler by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var showStoryPublishSheet by remember { mutableStateOf(false) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(currentPath) {
        previewBitmap = withContext(Dispatchers.IO) { decodeEditorBitmap(currentPath, 1600) }
    }

    var selectedFilter by remember(currentPath) { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var adjustments by remember(currentPath) { mutableStateOf(PhotoAdjustments()) }
    var activeAdjustChannel by remember { mutableStateOf(AdjustChannel.BRIGHTNESS) }
    var adjustSubTab by remember { mutableIntStateOf(0) } // 0 = Sliders, 1 = Filters

    var rotationDegrees by remember(currentPath) { mutableIntStateOf(0) }
    var straightenAngle by remember(currentPath) { mutableFloatStateOf(0f) }
    var flipHorizontal by remember(currentPath) { mutableStateOf(false) }
    var cropRect by remember(currentPath) { mutableStateOf(NormalizedCropRect()) }

    val strokes = remember(currentPath) { mutableStateListOf<NormStroke>() }
    var activeStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var brushColor by remember { mutableStateOf(Color.White) }
    var brushStyle by remember { mutableStateOf(BrushStyle.MARKER) }
    var brushWidthNorm by remember { mutableFloatStateOf(0.014f) }
    var showColorPicker by remember { mutableStateOf(false) }
    var markupTab by remember { mutableIntStateOf(0) } // 0 = РИСОВАТЬ, 1 = ТЕКСТ

    val textOverlays = remember(currentPath) { mutableStateListOf<TextOverlayItem>() }
    var selectedTextId by remember { mutableStateOf<Long?>(null) }
    var editingTextDialogItem by remember { mutableStateOf<TextOverlayItem?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }

    val totalRotation = (rotationDegrees + straightenAngle.roundToInt()) % 360
    val hasCropEdits = !cropRect.isFullFrame || rotationDegrees != 0 || abs(straightenAngle) > 0.4f || flipHorizontal
    val hasDrawEdits = strokes.isNotEmpty() || textOverlays.isNotEmpty()
    val hasAdjustEdits = !adjustments.isDefault || selectedFilter != MediaFilterPreset.ORIGINAL
    val hasAnyEdits = hasCropEdits || hasDrawEdits || hasAdjustEdits

    fun executeSubmit(captionToUse: String) {
        if (isProcessing || currentPath.isBlank()) return
        scope.launch {
            isProcessing = true
            val finalPath = if (hasAnyEdits) {
                renderEditedPhoto(
                    context = context,
                    srcPath = currentPath,
                    rotationDegrees = totalRotation,
                    flipHorizontal = flipHorizontal,
                    flipVertical = false,
                    filter = selectedFilter,
                    filterIntensity = 1f,
                    adjustments = adjustments,
                    cropRect = cropRect,
                    strokes = strokes.toList(),
                    texts = textOverlays.toList(),
                    stickers = emptyList()
                ) ?: currentPath
            } else {
                currentPath
            }
            isProcessing = false
            if (isStoryMode) {
                onPostStory(finalPath, captionToUse)
            } else {
                onSendPhoto(finalPath, captionToUse, hasSpoiler)
            }
        }
    }

    val colorMatrix = remember(selectedFilter, adjustments) {
        ColorMatrix(buildComposeColorMatrixValues(selectedFilter, 1f, adjustments))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar depends on mode
        when (mode) {
            NewPhotoEditorMode.PREVIEW -> {
                EditorPreviewTopBar(
                    title = if (isStoryMode) "Новая история" else if (safePaths.size > 1) "Фото ${pagerState.currentPage + 1} из ${safePaths.size}" else "Отправить фото",
                    selectionOrder = if (isStoryMode) null else pagerState.currentPage + 1,
                    onBack = onDismiss
                )
            }

            NewPhotoEditorMode.CROP -> {
                EditorPreviewTopBar(
                    title = "Обрезка",
                    onBack = { mode = NewPhotoEditorMode.PREVIEW }
                )
            }

            NewPhotoEditorMode.MARKUP -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        enabled = strokes.isNotEmpty(),
                        onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                        modifier = Modifier.testTag("editor_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Отменить штрих",
                            tint = if (strokes.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    TextButton(
                        enabled = strokes.isNotEmpty() || textOverlays.isNotEmpty(),
                        onClick = {
                            strokes.clear()
                            textOverlays.clear()
                            selectedTextId = null
                        }
                    ) {
                        Text(
                            text = "Очистить",
                            color = if (strokes.isNotEmpty() || textOverlays.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }
            }

            NewPhotoEditorMode.ADJUST -> {
                EditorPreviewTopBar(
                    title = "Коррекция",
                    onBack = { mode = NewPhotoEditorMode.PREVIEW },
                    trailingExtra = {
                        IconButton(
                            onClick = { adjustments = PhotoAdjustments.autoEnhanced() },
                            modifier = Modifier.testTag("photo_auto_enhance_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Улучшить",
                                tint = cs.primary
                            )
                        }
                    }
                )
            }
        }

        // Main Media Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (mode == NewPhotoEditorMode.PREVIEW && safePaths.size > 1) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    val pagePath = safePaths[page]
                    var pageBmp by remember(pagePath) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(pagePath) {
                        pageBmp = withContext(Dispatchers.IO) { decodeEditorBitmap(pagePath, 1400) }
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        pageBmp?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Просмотр фото",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } ?: CircularProgressIndicator(color = Color.White)
                    }
                }
            } else {
                NewPhotoCanvasStage(
                    bitmap = previewBitmap,
                    colorMatrix = colorMatrix,
                    rotationDegrees = rotationDegrees.toFloat() + straightenAngle,
                    flipHorizontal = flipHorizontal,
                    vignette = adjustments.vignette,
                    showCropFrame = mode == NewPhotoEditorMode.CROP,
                    cropRect = cropRect,
                    onCropRectChange = { cropRect = it },
                    drawEnabled = mode == NewPhotoEditorMode.MARKUP && markupTab == 0,
                    brushColor = brushColor,
                    brushWidthNorm = brushWidthNorm,
                    brushStyle = brushStyle,
                    strokes = strokes,
                    activeStrokePoints = activeStrokePoints,
                    onActiveStrokeChange = { activeStrokePoints = it },
                    onStrokeFinish = { finished ->
                        if (finished.size >= 2) {
                            strokes.add(NormStroke(finished, brushColor, brushWidthNorm, brushStyle))
                        }
                        activeStrokePoints = emptyList()
                    },
                    texts = textOverlays,
                    selectedTextId = selectedTextId,
                    onSelectText = { selectedTextId = it },
                    onMoveText = { id, nx, ny ->
                        val idx = textOverlays.indexOfFirst { it.id == id }
                        if (idx >= 0) textOverlays[idx] = textOverlays[idx].copy(normX = nx, normY = ny)
                    },
                    onDoubleTapText = { item ->
                        editingTextDialogItem = item
                        showTextDialog = true
                    }
                )
            }

            // Left-edge vertical stroke width slider in Markup mode
            if (mode == NewPhotoEditorMode.MARKUP && markupTab == 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .width(36.dp)
                        .height(200.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val frac = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                brushWidthNorm = 0.006f + frac * 0.036f
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 14.dp)) {
                        val cx = size.width / 2f
                        val frac = ((brushWidthNorm - 0.006f) / 0.036f).coerceIn(0f, 1f)
                        val cy = size.height * (1f - frac)
                        drawLine(
                            color = Color.White.copy(alpha = 0.35f),
                            start = Offset(cx, 0f),
                            end = Offset(cx, size.height),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = Color.White,
                            radius = (4f + frac * 7f).dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }

        // Bottom Controls per Mode
        when (mode) {
            NewPhotoEditorMode.PREVIEW -> {
                if (isStoryMode) {
                    // Story Editor staggered bottom bar matching original StoryEditorPage
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EditorPanelColor)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(onClick = { markupTab = 0; mode = NewPhotoEditorMode.MARKUP }) {
                                    Icon(Icons.Rounded.Brush, contentDescription = "Рисовать", tint = Color.White)
                                }
                                IconButton(onClick = { editingTextDialogItem = null; showTextDialog = true }) {
                                    Icon(Icons.Rounded.Create, contentDescription = "Текст", tint = Color.White)
                                }
                                IconButton(onClick = { mode = NewPhotoEditorMode.CROP }) {
                                    Icon(Icons.Rounded.Flip, contentDescription = "Кадр", tint = Color.White)
                                }
                                IconButton(onClick = { mode = NewPhotoEditorMode.ADJUST }) {
                                    Icon(Icons.Rounded.Tune, contentDescription = "Коррекция", tint = Color.White)
                                }
                            }
                            Surface(
                                onClick = { showStoryPublishSheet = true },
                                enabled = !isProcessing,
                                shape = CircleShape,
                                color = cs.primary,
                                contentColor = cs.onPrimary,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("editor_publish_story_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Далее", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Icon(Icons.Rounded.NorthEast, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black)
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EditorPreviewCaptionField(
                            caption = caption,
                            onCaptionChange = { caption = it },
                            itemCount = safePaths.size
                        )
                        EditorPreviewToolbar(
                            hasCropEdits = hasCropEdits,
                            hasDrawEdits = hasDrawEdits,
                            hasAdjustEdits = hasAdjustEdits,
                            hasSpoiler = hasSpoiler,
                            isProcessing = isProcessing,
                            onCropClick = { mode = NewPhotoEditorMode.CROP },
                            onDrawClick = { markupTab = 0; mode = NewPhotoEditorMode.MARKUP },
                            onThirdActionClick = { hasSpoiler = !hasSpoiler },
                            onAdjustClick = { mode = NewPhotoEditorMode.ADJUST },
                            onSendClick = { executeSubmit(caption.trim()) }
                        )
                    }
                }
            }

            NewPhotoEditorMode.CROP -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EditorPanelColor)
                        .padding(top = 8.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = { flipHorizontal = !flipHorizontal }) {
                            Icon(
                                imageVector = Icons.Rounded.Flip,
                                contentDescription = "Отразить",
                                tint = if (flipHorizontal) cs.primary else Color.White
                            )
                        }
                        EditorStraightenRuler(
                            angleDegrees = straightenAngle,
                            onAngleChange = { straightenAngle = it },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { rotationDegrees = (rotationDegrees - 90 + 360) % 360 }) {
                            Icon(
                                imageVector = Icons.Rounded.Rotate90DegreesCcw,
                                contentDescription = "Повернуть 90°",
                                tint = if (rotationDegrees != 0) cs.primary else Color.White
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { mode = NewPhotoEditorMode.PREVIEW }) {
                            Text("Отмена", color = Color.White.copy(alpha = 0.8f))
                        }
                        TextButton(
                            enabled = hasCropEdits,
                            onClick = {
                                rotationDegrees = 0
                                straightenAngle = 0f
                                flipHorizontal = false
                                cropRect = NormalizedCropRect()
                            }
                        ) {
                            Text("Сброс", color = if (hasCropEdits) Color.White else Color.White.copy(alpha = 0.35f))
                        }
                        TextButton(onClick = { mode = NewPhotoEditorMode.PREVIEW }) {
                            Text("Готово", color = cs.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            NewPhotoEditorMode.MARKUP -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EditorDrawPanelColor)
                        .padding(top = 6.dp, bottom = 6.dp)
                ) {
                    AnimatedVisibility(visible = showColorPicker, enter = fadeIn(), exit = fadeOut()) {
                        EditorHsvColorPickerPanel(
                            color = brushColor,
                            onColorChange = { brushColor = it }
                        )
                    }

                    if (markupTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            PenWheelColorButton(
                                selectedColor = brushColor,
                                expanded = showColorPicker,
                                onClick = { showColorPicker = !showColorPicker }
                            )
                            BrushStyle.entries.forEach { style ->
                                val active = brushStyle == style
                                Surface(
                                    onClick = { brushStyle = style },
                                    shape = CircleShape,
                                    color = if (active) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = style.label,
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.62f),
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                onClick = { editingTextDialogItem = null; showTextDialog = true },
                                shape = CircleShape,
                                color = cs.primary,
                                contentColor = cs.onPrimary,
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("photo_add_text_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Добавить текст", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(
                                text = "Перетащите текст на фото",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Bottom 48.dp bar: X | РИСОВАТЬ / ТЕКСТ | ✓
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { showColorPicker = false; mode = NewPhotoEditorMode.PREVIEW }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            listOf("РИСОВАТЬ", "ТЕКСТ").forEachIndexed { idx, label ->
                                val active = markupTab == idx
                                Text(
                                    text = label,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.5f),
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { markupTab = idx }
                                        .padding(horizontal = 6.dp, vertical = 10.dp)
                                )
                            }
                        }
                        IconButton(onClick = { showColorPicker = false; mode = NewPhotoEditorMode.PREVIEW }) {
                            Icon(Icons.Rounded.Check, contentDescription = "Применить", tint = cs.primary)
                        }
                    }
                }
            }

            NewPhotoEditorMode.ADJUST -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EditorPanelColor)
                        .padding(top = 8.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (adjustSubTab == 0) {
                        val curVal = adjustments.valueFor(activeAdjustChannel)
                        val displayVal = when (activeAdjustChannel) {
                            AdjustChannel.CONTRAST, AdjustChannel.SATURATION -> "${(curVal * 100).roundToInt()}%"
                            else -> {
                                val p = (curVal * 100).roundToInt()
                                if (p > 0) "+$p" else "$p"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(activeAdjustChannel.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(displayVal, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
                        }
                        EditorSlimSlider(
                            value = curVal,
                            valueRange = activeAdjustChannel.min..activeAdjustChannel.max,
                            centeredOrigin = activeAdjustChannel.defaultValue,
                            onValueChange = { adjustments = adjustments.withChannel(activeAdjustChannel, it) },
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(AdjustChannel.entries) { ch ->
                                val active = ch == activeAdjustChannel
                                val mod = abs(adjustments.valueFor(ch) - ch.defaultValue) > 0.015f
                                Surface(
                                    onClick = { activeAdjustChannel = ch },
                                    shape = CircleShape,
                                    color = if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = ch.label,
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.62f),
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                        if (mod) {
                                            Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(cs.primary))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(MediaFilterPreset.entries) { preset ->
                                val active = preset == selectedFilter
                                Surface(
                                    onClick = { selectedFilter = preset },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (active) cs.primary.copy(alpha = 0.28f) else EditorBarColor
                                ) {
                                    Text(
                                        text = preset.label,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = {
                            adjustments = PhotoAdjustments()
                            selectedFilter = MediaFilterPreset.ORIGINAL
                            mode = NewPhotoEditorMode.PREVIEW
                        }) {
                            Text("Отмена", color = Color.White.copy(alpha = 0.78f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("Свет", "Фильтры").forEachIndexed { idx, label ->
                                val active = adjustSubTab == idx
                                Text(
                                    text = label,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.5f),
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { adjustSubTab = idx }
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                )
                            }
                        }
                        TextButton(onClick = { mode = NewPhotoEditorMode.PREVIEW }) {
                            Text("Готово", color = cs.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showTextDialog) {
        FluxRichTextOverlayDialog(
            initialItem = editingTextDialogItem,
            palette = fluxStudioColors(),
            onDismiss = { showTextDialog = false },
            onConfirm = { newText, newColor, newStyle, newFont ->
                val existing = editingTextDialogItem
                if (existing != null) {
                    val idx = textOverlays.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) {
                        textOverlays[idx] = existing.copy(text = newText, color = newColor, style = newStyle, font = newFont)
                    }
                    selectedTextId = existing.id
                } else {
                    val created = TextOverlayItem(
                        text = newText,
                        color = newColor,
                        style = newStyle,
                        font = newFont,
                        normX = 0.5f,
                        normY = 0.42f + (textOverlays.size % 3) * 0.08f
                    )
                    textOverlays.add(created)
                    selectedTextId = created.id
                }
                showTextDialog = false
            }
        )
    }

    if (showStoryPublishSheet && isStoryMode) {
        FluxNewStoryPublishSheet(
            initialCaption = caption,
            isPublishing = isProcessing,
            onDismiss = { showStoryPublishSheet = false },
            onPublish = { finalCaption, _, _ ->
                showStoryPublishSheet = false
                executeSubmit(finalCaption)
            }
        )
    }
}

@Composable
private fun NewPhotoCanvasStage(
    bitmap: Bitmap?,
    colorMatrix: ColorMatrix,
    rotationDegrees: Float,
    flipHorizontal: Boolean,
    vignette: Float,
    showCropFrame: Boolean,
    cropRect: NormalizedCropRect,
    onCropRectChange: (NormalizedCropRect) -> Unit,
    drawEnabled: Boolean,
    brushColor: Color,
    brushWidthNorm: Float,
    brushStyle: BrushStyle,
    strokes: List<NormStroke>,
    activeStrokePoints: List<Offset>,
    onActiveStrokeChange: (List<Offset>) -> Unit,
    onStrokeFinish: (List<Offset>) -> Unit,
    texts: List<TextOverlayItem>,
    selectedTextId: Long?,
    onSelectText: (Long) -> Unit,
    onMoveText: (Long, Float, Float) -> Unit,
    onDoubleTapText: (TextOverlayItem) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap == null) {
            CircularProgressIndicator(color = Color.White)
            return@BoxWithConstraints
        }

        val density = LocalDensity.current
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val fitScale = min(containerW / bitmap.width.toFloat().coerceAtLeast(1f), containerH / bitmap.height.toFloat().coerceAtLeast(1f))
        val stageW = bitmap.width * fitScale
        val stageH = bitmap.height * fitScale

        Box(
            modifier = Modifier
                .size(with(density) { stageW.toDp() }, with(density) { stageH.toDp() })
                .clip(RoundedCornerShape(12.dp))
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Редактируемое фото",
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.colorMatrix(colorMatrix),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = rotationDegrees
                        scaleX = if (flipHorizontal) -1f else 1f
                    }
            )

            // Vignette + Freehand Strokes + Crop Overlay
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (drawEnabled) {
                            Modifier.pointerInput(brushColor, brushWidthNorm, brushStyle, stageW, stageH) {
                                var pts = mutableListOf<Offset>()
                                detectDragGestures(
                                    onDragStart = { start ->
                                        pts = mutableListOf(Offset((start.x / stageW).coerceIn(0f, 1f), (start.y / stageH).coerceIn(0f, 1f)))
                                        onActiveStrokeChange(pts.toList())
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        pts.add(Offset((change.position.x / stageW).coerceIn(0f, 1f), (change.position.y / stageH).coerceIn(0f, 1f)))
                                        onActiveStrokeChange(pts.toList())
                                    },
                                    onDragEnd = { onStrokeFinish(pts.toList()) },
                                    onDragCancel = { onActiveStrokeChange(emptyList()) }
                                )
                            }
                        } else Modifier
                    )
            ) {
                if (vignette > 0.01f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = (vignette * 0.8f).coerceIn(0f, 0.85f))),
                            center = center,
                            radius = size.maxDimension * 0.72f
                        )
                    )
                }

                val allStrokes = if (activeStrokePoints.size >= 2) {
                    strokes + NormStroke(activeStrokePoints, brushColor, brushWidthNorm, brushStyle)
                } else strokes

                allStrokes.forEach { st ->
                    if (st.points.size < 2) return@forEach
                    val pxW = (st.widthNorm * size.minDimension).coerceAtLeast(3f)
                    val path = Path().apply {
                        val p0 = st.points.first()
                        moveTo(p0.x * size.width, p0.y * size.height)
                        for (i in 1 until st.points.size) {
                            lineTo(st.points[i].x * size.width, st.points[i].y * size.height)
                        }
                    }
                    when (st.style) {
                        BrushStyle.NEON -> {
                            drawPath(path, color = st.color.copy(alpha = 0.35f), style = Stroke(width = pxW * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(path, color = Color.White, style = Stroke(width = pxW * 0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        BrushStyle.HIGHLIGHTER -> {
                            drawPath(path, color = st.color.copy(alpha = 0.42f), style = Stroke(width = pxW * 1.9f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
                        }
                        BrushStyle.ARROW -> {
                            drawPath(path, color = st.color, style = Stroke(width = pxW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            val last = Offset(st.points.last().x * size.width, st.points.last().y * size.height)
                            val prev = Offset(st.points[st.points.lastIndex - 1].x * size.width, st.points[st.points.lastIndex - 1].y * size.height)
                            val ang = atan2((last.y - prev.y).toDouble(), (last.x - prev.x).toDouble())
                            val headLen = pxW * 3.2f
                            for (delta in listOf(2.55, -2.55)) {
                                drawLine(
                                    color = st.color,
                                    start = last,
                                    end = Offset((last.x + cos(ang + delta) * headLen).toFloat(), (last.y + sin(ang + delta) * headLen).toFloat()),
                                    strokeWidth = pxW,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        BrushStyle.MARKER -> {
                            drawPath(path, color = st.color, style = Stroke(width = pxW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }

                // Rule-of-thirds + 20.dp white 3.dp corner brackets in Crop mode
                if (showCropFrame) {
                    val l = cropRect.left * size.width
                    val t = cropRect.top * size.height
                    val r = cropRect.right * size.width
                    val b = cropRect.bottom * size.height
                    val w = r - l
                    val h = b - t
                    drawRect(color = Color.White.copy(alpha = 0.85f), topLeft = Offset(l, t), size = Size(w, h), style = Stroke(1.dp.toPx()))
                    for (i in 1..2) {
                        drawLine(Color.White.copy(alpha = 0.42f), Offset(l + w * i / 3f, t), Offset(l + w * i / 3f, b), strokeWidth = 1f)
                        drawLine(Color.White.copy(alpha = 0.42f), Offset(l, t + h * i / 3f), Offset(r, t + h * i / 3f), strokeWidth = 1f)
                    }
                    val corner = 20.dp.toPx()
                    val cw = 3.dp.toPx()
                    // Top-left
                    drawLine(Color.White, Offset(l, t), Offset(l + corner, t), strokeWidth = cw)
                    drawLine(Color.White, Offset(l, t), Offset(l, t + corner), strokeWidth = cw)
                    // Top-right
                    drawLine(Color.White, Offset(r - corner, t), Offset(r, t), strokeWidth = cw)
                    drawLine(Color.White, Offset(r, t), Offset(r, t + corner), strokeWidth = cw)
                    // Bottom-left
                    drawLine(Color.White, Offset(l, b), Offset(l + corner, b), strokeWidth = cw)
                    drawLine(Color.White, Offset(l, b - corner), Offset(l, b), strokeWidth = cw)
                    // Bottom-right
                    drawLine(Color.White, Offset(r - corner, b), Offset(r, b), strokeWidth = cw)
                    drawLine(Color.White, Offset(r, b - corner), Offset(r, b), strokeWidth = cw)
                }
            }

            // Draggable Text Overlays
            texts.forEach { item ->
                val isSel = item.id == selectedTextId
                val bg = when (item.style) {
                    TextStyleVariant.PILL -> if (item.color == Color.White) Color(0xCC0D111A) else item.color.copy(alpha = 0.25f)
                    TextStyleVariant.NEON -> item.color.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                ((item.normX - 0.5f) * stageW).roundToInt(),
                                ((item.normY - 0.5f) * stageH).roundToInt()
                            )
                        }
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .then(if (isSel) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier)
                        .pointerInput(item.id, stageW, stageH) {
                            detectTapGestures(
                                onTap = { onSelectText(item.id) },
                                onDoubleTap = { onDoubleTapText(item) }
                            )
                        }
                        .pointerInput(item.id, stageW, stageH) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                onSelectText(item.id)
                                onMoveText(
                                    item.id,
                                    (item.normX + drag.x / stageW).coerceIn(0.08f, 0.92f),
                                    (item.normY + drag.y / stageH).coerceIn(0.08f, 0.92f)
                                )
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = item.text,
                        color = item.color,
                        fontFamily = if (item.font == TextFontStyle.MONO) FontFamily.Monospace else RubikFontFamily,
                        fontWeight = if (item.font == TextFontStyle.BOLD) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = (20f * item.scale).sp
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FluxNewVideoEditorScreen(
    path: String,
    isStoryMode: Boolean,
    onDismiss: () -> Unit,
    onSendVideo: (path: String, caption: String, hasSpoiler: Boolean, durationSec: Int, asVideoNote: Boolean) -> Unit,
    onPostStory: (path: String, durationSec: Double, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var durationMs by remember(path) { mutableLongStateOf(10_000L) }
    var trimStartMs by remember(path) { mutableLongStateOf(0L) }
    var trimEndMs by remember(path) { mutableLongStateOf(10_000L) }
    var videoW by remember(path) { mutableIntStateOf(720) }
    var videoH by remember(path) { mutableIntStateOf(1280) }
    var fileSizeBytes by remember(path) { mutableLongStateOf(File(path).length()) }
    var filmstripFrames by remember(path) { mutableStateOf<List<Bitmap>>(emptyList()) }

    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var qualityIndex by remember { mutableIntStateOf(0) }
    val selectedQuality = VideoQualityPreset.entries[qualityIndex % VideoQualityPreset.entries.size]
    var caption by remember { mutableStateOf("") }
    var showTrimmer by remember { mutableStateOf(true) }
    var isProcessing by remember { mutableStateOf(false) }
    var showStoryPublishSheet by remember { mutableStateOf(false) }

    LaunchedEffect(path) {
        withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever()
                r.setDataSource(path)
                val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
                val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
                val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
                val frames = (0 until 7).mapNotNull { idx ->
                    val tUs = (dur * 1000L * idx) / 7L
                    r.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                        Bitmap.createScaledBitmap(bmp, 96, 128, true).also { if (it != bmp) bmp.recycle() }
                    }
                }
                r.release()
                durationMs = dur.coerceAtLeast(1000L)
                trimStartMs = 0L
                trimEndMs = dur.coerceAtLeast(1000L)
                videoW = w
                videoH = h
                filmstripFrames = frames
            }
        }
    }

    val exoPlayer = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }
    LaunchedEffect(exoPlayer, isMuted, isPlaying) {
        exoPlayer.volume = if (isMuted) 0f else 1f
        exoPlayer.playWhenReady = isPlaying
    }
    LaunchedEffect(exoPlayer, trimStartMs, trimEndMs) {
        while (true) {
            delay(200L)
            if (exoPlayer.isPlaying && exoPlayer.currentPosition >= trimEndMs) {
                exoPlayer.seekTo(trimStartMs)
            }
        }
    }

    fun submitVideo(finalCaption: String) {
        if (isProcessing) return
        scope.launch {
            isProcessing = true
            val needsTransform = trimStartMs > 200L || trimEndMs < durationMs - 200L || isMuted || selectedQuality != VideoQualityPreset.ORIGINAL
            val exported = if (needsTransform) {
                transformVideoWithMedia3(
                    context = context,
                    srcPath = path,
                    startMs = trimStartMs,
                    endMs = trimEndMs,
                    muteAudio = isMuted,
                    rotationDegrees = 0,
                    flipHorizontal = false,
                    cropRect = null,
                    maxHeight = selectedQuality.maxShortSide,
                    filter = MediaFilterPreset.ORIGINAL,
                    speed = 1f,
                    brightness = 0f,
                    contrast = 1f,
                    saturation = 1f,
                    texts = emptyList(),
                    stickers = emptyList()
                ) ?: path
            } else path
            val finalDurSec = ((trimEndMs - trimStartMs) / 1000.0).coerceAtLeast(1.0)
            isProcessing = false
            if (isStoryMode) {
                onPostStory(exported, finalDurSec, finalCaption)
            } else {
                onSendVideo(exported, finalCaption, false, finalDurSec.roundToInt(), false)
            }
        }
    }

    val durSec = ((trimEndMs - trimStartMs) / 1000L).coerceAtLeast(1L)
    val durText = String.format("%d:%02d", durSec / 60, durSec % 60)
    val sizeMb = String.format("~%.1f МБ", fileSizeBytes / (1024.0 * 1024.0))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        EditorPreviewTopBar(
            title = if (isStoryMode) "Видео-история" else "Отправить видео",
            subtitle = "${videoW}×${videoH}, $durText, $sizeMb",
            onBack = onDismiss,
            trailingExtra = {
                IconButton(onClick = { isMuted = !isMuted }) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "Включить звук" else "Выключить звук",
                        tint = Color.White
                    )
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable { isPlaying = !isPlaying },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            androidx.compose.animation.AnimatedVisibility(visible = !isPlaying && !isProcessing, enter = fadeIn(), exit = fadeOut()) {
                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f), modifier = Modifier.size(60.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Воспроизвести", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(EditorPanelColor)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showTrimmer) {
                FluxVideoFilmstripTrimmer(
                    frames = filmstripFrames,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    durationMs = durationMs,
                    palette = fluxStudioColors(),
                    onRangeChange = { s, e ->
                        trimStartMs = s
                        trimEndMs = e
                    }
                )
            }

            if (isStoryMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedQuality.label} · $durText",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
                    )
                    Surface(
                        onClick = { showStoryPublishSheet = true },
                        enabled = !isProcessing,
                        shape = CircleShape,
                        color = cs.primary,
                        contentColor = cs.onPrimary,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Далее", fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Rounded.NorthEast, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
                EditorPreviewCaptionField(
                    caption = caption,
                    onCaptionChange = { caption = it },
                    itemCount = 1
                )
                EditorPreviewToolbar(
                    hasCropEdits = trimStartMs > 200L || trimEndMs < durationMs - 200L,
                    hasDrawEdits = false,
                    hasAdjustEdits = isMuted,
                    hasSpoiler = false,
                    isProcessing = isProcessing,
                    qualityLabel = selectedQuality.maxShortSide?.let { "${it}p" } ?: "HD",
                    onCropClick = { showTrimmer = !showTrimmer },
                    onDrawClick = { showTrimmer = true },
                    onThirdActionClick = { qualityIndex = (qualityIndex + 1) % VideoQualityPreset.entries.size },
                    onAdjustClick = { isMuted = !isMuted },
                    onSendClick = { submitVideo(caption.trim()) }
                )
            }
        }
    }

    if (showStoryPublishSheet && isStoryMode) {
        FluxNewStoryPublishSheet(
            initialCaption = caption,
            isPublishing = isProcessing,
            onDismiss = { showStoryPublishSheet = false },
            onPublish = { finalCap, _, _ ->
                showStoryPublishSheet = false
                submitVideo(finalCap)
            }
        )
    }
}

private fun decodeEditorBitmap(path: String, maxDim: Int): Bitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) sample *= 2
    return runCatching {
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
