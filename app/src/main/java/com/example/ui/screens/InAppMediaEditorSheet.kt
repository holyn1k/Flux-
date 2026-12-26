package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.MaxUiHelpers
import com.example.localization.FluxStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val StudioCanvasBg = Color(0xFF0A0B10)
private val StudioGlassBg = Color(0xD9161822)
private val StudioDockBg = Color(0xF012141D)
private val StudioGlassBorder = Color.White.copy(alpha = 0.12f)

private enum class PhotoStudioTab(val label: String, val icon: ImageVector) {
    FILTER("Фильтры", Icons.Rounded.AutoFixHigh),
    TUNE("Свет", Icons.Rounded.Tune),
    CROP("Кадр", Icons.Rounded.Crop),
    DRAW("Кисть", Icons.Rounded.Brush),
    TEXT("Текст", Icons.Rounded.TextFields),
    STICKER("Стикеры", Icons.Rounded.EmojiEmotions)
}

private enum class VideoStudioTab(val label: String, val icon: ImageVector) {
    TRIM("Обрезка", Icons.Rounded.ContentCut),
    SPEED("Скорость", Icons.Rounded.Speed),
    FILTER("Фильтры", Icons.Rounded.AutoFixHigh),
    CROP("Кадр", Icons.Rounded.Crop),
    TEXT("Текст", Icons.Rounded.TextFields),
    STICKER("Стикеры", Icons.Rounded.EmojiEmotions),
    QUALITY("Качество", Icons.Rounded.HighQuality)
}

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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = StudioCanvasBg,
            contentColor = Color.White
        ) {
            when (input) {
                is InAppMediaInput.PhotoGallery -> InAppPhotoViewerEditor(
                    paths = input.paths,
                    initialIndex = input.initialIndex,
                    startInEditor = input.startInEditor || input.isStoryMode,
                    isStoryMode = input.isStoryMode,
                    strings = strings,
                    onDismiss = onDismiss,
                    onSendPhoto = onSendPhoto,
                    onPostStory = onPostPhotoStory
                )
                is InAppMediaInput.VideoSingle -> InAppVideoPlayerEditor(
                    videoPath = input.path,
                    startInEditor = input.startInEditor || input.isStoryMode,
                    isStoryMode = input.isStoryMode,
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
    isStoryMode: Boolean,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSendPhoto: (path: String, caption: String, hasSpoiler: Boolean) -> Unit,
    onPostStory: (path: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safePaths = remember(paths) { paths.filter { it.isNotBlank() } }
    if (safePaths.isEmpty()) {
        onDismiss()
        return
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, safePaths.lastIndex),
        pageCount = { safePaths.size }
    )
    var isEditing by remember { mutableStateOf(startInEditor) }
    var activeTab by remember { mutableStateOf(PhotoStudioTab.FILTER) }
    var caption by remember { mutableStateOf("") }
    var hasSpoiler by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var comparingOriginal by remember { mutableStateOf(false) }

    // Editing state
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var filterIntensity by remember { mutableFloatStateOf(1f) }
    var adjustments by remember { mutableStateOf(PhotoAdjustments()) }
    var activeAdjustChannel by remember { mutableStateOf(AdjustChannel.BRIGHTNESS) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var selectedAspect by remember { mutableStateOf(CropAspectPreset.FREE) }

    // Drawing state with Undo/Redo
    var brushColor by remember { mutableStateOf(EDITOR_PALETTE_COLORS[2]) }
    var brushStyle by remember { mutableStateOf(BrushStyle.MARKER) }
    var brushSizeNorm by remember { mutableFloatStateOf(0.014f) }
    val strokes = remember { mutableStateListOf<NormStroke>() }
    val redoStrokes = remember { mutableStateListOf<NormStroke>() }
    var activeStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    // Text & Sticker overlays
    val textOverlays = remember { mutableStateListOf<TextOverlayItem>() }
    val stickerOverlays = remember { mutableStateListOf<StickerOverlayItem>() }
    var selectedStickerId by remember { mutableStateOf<Long?>(null) }
    var editingTextTarget by remember { mutableStateOf<TextOverlayItem?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }

    val currentPath = safePaths.getOrElse(pagerState.currentPage) { safePaths.first() }
    var loadedBitmap by remember(currentPath) { mutableStateOf<Bitmap?>(null) }
    var previewThumbBitmap by remember(currentPath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(currentPath) {
        withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(currentPath, opts)
            val maxDim = 1920
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
            val bmp = runCatching {
                BitmapFactory.decodeFile(currentPath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
            val thumb = bmp?.let {
                runCatching {
                    val ratio = 128f / max(it.width, it.height).coerceAtLeast(1)
                    Bitmap.createScaledBitmap(
                        it,
                        (it.width * ratio).roundToInt().coerceAtLeast(32),
                        (it.height * ratio).roundToInt().coerceAtLeast(32),
                        true
                    )
                }.getOrNull()
            }
            withContext(Dispatchers.Main) {
                loadedBitmap = bmp
                previewThumbBitmap = thumb
            }
        }
    }

    val hasAnyEdits = rotationDegrees != 0 || flipH || flipV ||
        selectedFilter != MediaFilterPreset.ORIGINAL ||
        !adjustments.isDefault ||
        !cropRect.isFullFrame ||
        strokes.isNotEmpty() ||
        textOverlays.isNotEmpty() ||
        stickerOverlays.isNotEmpty()

    fun resetAllEdits() {
        rotationDegrees = 0
        flipH = false
        flipV = false
        selectedFilter = MediaFilterPreset.ORIGINAL
        filterIntensity = 1f
        adjustments = PhotoAdjustments()
        cropRect = NormalizedCropRect()
        selectedAspect = CropAspectPreset.FREE
        strokes.clear()
        redoStrokes.clear()
        textOverlays.clear()
        stickerOverlays.clear()
        selectedStickerId = null
    }

    fun exportAndDispatch(toStory: Boolean) {
        if (isExporting) return
        scope.launch {
            isExporting = true
            val outPath = if (hasAnyEdits) {
                renderEditedPhoto(
                    context = context,
                    srcPath = currentPath,
                    rotationDegrees = rotationDegrees,
                    flipHorizontal = flipH,
                    flipVertical = flipV,
                    filter = selectedFilter,
                    filterIntensity = filterIntensity,
                    adjustments = adjustments,
                    cropRect = cropRect,
                    strokes = strokes.toList(),
                    texts = textOverlays.toList(),
                    stickers = stickerOverlays.toList()
                ) ?: currentPath
            } else {
                currentPath
            }
            isExporting = false
            if (toStory) onPostStory(outPath, caption.trim())
            else onSendPhoto(outPath, caption.trim(), hasSpoiler)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioCanvasBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Floating Glass Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = strings.close,
                    onClick = onDismiss,
                    testTag = "media_editor_close"
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioGlassBg,
                    border = BorderStroke(1.dp, StudioGlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isStoryMode) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = when {
                                isStoryMode -> "История"
                                isEditing -> "Фото • Студия"
                                safePaths.size > 1 -> "${pagerState.currentPage + 1} / ${safePaths.size}"
                                else -> "Фото"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isEditing && strokes.isNotEmpty()) {
                    StudioGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Отменить штрих",
                        onClick = {
                            if (strokes.isNotEmpty()) {
                                redoStrokes.add(strokes.removeAt(strokes.lastIndex))
                            }
                        },
                        testTag = "photo_editor_undo"
                    )
                }
                if (isEditing && redoStrokes.isNotEmpty()) {
                    StudioGlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Повторить штрих",
                        onClick = {
                            if (redoStrokes.isNotEmpty()) {
                                strokes.add(redoStrokes.removeAt(redoStrokes.lastIndex))
                            }
                        },
                        testTag = "photo_editor_redo"
                    )
                }
                if (isEditing && hasAnyEdits) {
                    Surface(
                        shape = CircleShape,
                        color = if (comparingOriginal) MaterialTheme.colorScheme.primary else StudioGlassBg,
                        border = BorderStroke(1.dp, StudioGlassBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        comparingOriginal = true
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            comparingOriginal = false
                                        }
                                    }
                                )
                            }
                            .testTag("photo_editor_compare")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Compare,
                                contentDescription = "Удерживайте для сравнения",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    StudioGlassIconButton(
                        icon = Icons.Rounded.RestartAlt,
                        contentDescription = "Сбросить изменения",
                        onClick = { resetAllEdits() },
                        testTag = "photo_editor_reset"
                    )
                }
                if (!isStoryMode) {
                    StudioGlassIconButton(
                        icon = if (isEditing) Icons.Rounded.Visibility else Icons.Rounded.Edit,
                        contentDescription = if (isEditing) "Просмотр" else "Редактировать",
                        highlighted = isEditing,
                        onClick = { isEditing = !isEditing },
                        testTag = "media_editor_toggle_edit"
                    )
                    Box {
                        StudioGlassIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "Ещё",
                            onClick = { showMoreMenu = true },
                            testTag = "photo_editor_more"
                        )
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Опубликовать в историю") },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    exportAndDispatch(toStory = true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (hasSpoiler) "Убрать спойлер" else "Скрыть под спойлером") },
                                leadingIcon = { Icon(Icons.Rounded.HideImage, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    hasSpoiler = !hasSpoiler
                                }
                            )
                        }
                    }
                }
            }
        }

        // Main Interactive Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!isEditing) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    ZoomablePhotoPage(path = safePaths[page])
                }
            } else {
                val bmp = loadedBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    val effectiveW = if (rotationDegrees % 180 == 90) bmp.height else bmp.width
                    val effectiveH = if (rotationDegrees % 180 == 90) bmp.width else bmp.height
                    val imgAspect = (effectiveW.toFloat() / effectiveH.coerceAtLeast(1).toFloat()).coerceIn(0.38f, 2.6f)
                    val colorMatrixVals = remember(selectedFilter, filterIntensity, adjustments, comparingOriginal) {
                        if (comparingOriginal) null
                        else buildComposeColorMatrixValues(selectedFilter, filterIntensity, adjustments)
                    }
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val maxW = maxWidth
                        val maxH = maxHeight
                        val fitModifier = if (maxW / maxH > imgAspect) {
                            Modifier.height(maxH).aspectRatio(imgAspect)
                        } else {
                            Modifier.width(maxW).aspectRatio(imgAspect)
                        }
                        Box(
                            modifier = fitModifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Редактируемое фото",
                                contentScale = ContentScale.Fit,
                                colorFilter = colorMatrixVals?.let {
                                    ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(it))
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (!comparingOriginal) {
                                            rotationZ = rotationDegrees.toFloat()
                                            scaleX = if (flipH) -1f else 1f
                                            scaleY = if (flipV) -1f else 1f
                                        }
                                    }
                            )

                            // Live Vignette preview
                            if (!comparingOriginal && adjustments.vignette > 0.02f) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Transparent,
                                                Color.Black.copy(alpha = (adjustments.vignette * 0.85f).coerceIn(0f, 0.85f))
                                            ),
                                            center = center,
                                            radius = max(size.width, size.height) * 0.72f
                                        )
                                    )
                                }
                            }

                            // Drawing Canvas (Marker, Neon, Highlighter, Arrow)
                            if (!comparingOriginal) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (activeTab == PhotoStudioTab.DRAW) {
                                                Modifier.pointerInput(brushColor, brushSizeNorm, brushStyle) {
                                                    detectDragGestures(
                                                        onDragStart = { pos ->
                                                            selectedStickerId = null
                                                            val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            activeStrokePoints = listOf(Offset(nx, ny))
                                                        },
                                                        onDrag = { change, _ ->
                                                            change.consume()
                                                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            activeStrokePoints = activeStrokePoints + Offset(nx, ny)
                                                        },
                                                        onDragEnd = {
                                                            if (activeStrokePoints.size >= 2) {
                                                                strokes.add(
                                                                    NormStroke(
                                                                        points = activeStrokePoints,
                                                                        color = brushColor,
                                                                        widthNorm = brushSizeNorm,
                                                                        style = brushStyle
                                                                    )
                                                                )
                                                                redoStrokes.clear()
                                                            }
                                                            activeStrokePoints = emptyList()
                                                        },
                                                        onDragCancel = { activeStrokePoints = emptyList() }
                                                    )
                                                }
                                            } else Modifier
                                        )
                                ) {
                                    val allStrokes = strokes + if (activeStrokePoints.size >= 2) {
                                        listOf(NormStroke(activeStrokePoints, brushColor, brushSizeNorm, brushStyle))
                                    } else emptyList()
                                    val minSide = min(size.width, size.height)
                                    allStrokes.forEach { st ->
                                        if (st.points.size < 2) return@forEach
                                        val pxWidth = (st.widthNorm * minSide).coerceAtLeast(4f)
                                        val path = Path().apply {
                                            moveTo(st.points.first().x * size.width, st.points.first().y * size.height)
                                            st.points.drop(1).forEach { pt ->
                                                lineTo(pt.x * size.width, pt.y * size.height)
                                            }
                                        }
                                        when (st.style) {
                                            BrushStyle.MARKER -> drawPath(
                                                path = path,
                                                color = st.color,
                                                style = Stroke(width = pxWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                            )
                                            BrushStyle.HIGHLIGHTER -> drawPath(
                                                path = path,
                                                color = st.color.copy(alpha = 0.42f),
                                                style = Stroke(width = pxWidth * 2.1f, cap = StrokeCap.Square, join = StrokeJoin.Round)
                                            )
                                            BrushStyle.NEON -> {
                                                drawPath(
                                                    path = path,
                                                    color = st.color.copy(alpha = 0.35f),
                                                    style = Stroke(width = pxWidth * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                )
                                                drawPath(
                                                    path = path,
                                                    color = st.color.copy(alpha = 0.72f),
                                                    style = Stroke(width = pxWidth * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                )
                                                drawPath(
                                                    path = path,
                                                    color = Color.White,
                                                    style = Stroke(width = pxWidth * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                )
                                            }
                                            BrushStyle.ARROW -> {
                                                drawPath(
                                                    path = path,
                                                    color = st.color,
                                                    style = Stroke(width = pxWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                )
                                                val end = Offset(st.points.last().x * size.width, st.points.last().y * size.height)
                                                val prev = Offset(st.points.first().x * size.width, st.points.first().y * size.height)
                                                val angle = atan2((end.y - prev.y).toDouble(), (end.x - prev.x).toDouble())
                                                val headLen = (pxWidth * 3.2f).coerceAtLeast(22f)
                                                val spread = Math.toRadians(28.0)
                                                val p1 = Offset(
                                                    (end.x - headLen * cos(angle - spread)).toFloat(),
                                                    (end.y - headLen * sin(angle - spread)).toFloat()
                                                )
                                                val p2 = Offset(
                                                    (end.x - headLen * cos(angle + spread)).toFloat(),
                                                    (end.y - headLen * sin(angle + spread)).toFloat()
                                                )
                                                drawLine(st.color, end, p1, strokeWidth = pxWidth, cap = StrokeCap.Round)
                                                drawLine(st.color, end, p2, strokeWidth = pxWidth, cap = StrokeCap.Round)
                                            }
                                        }
                                    }
                                }

                                // Draggable Stickers & Story Badges
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val boxW = constraints.maxWidth.coerceAtLeast(1)
                                    val boxH = constraints.maxHeight.coerceAtLeast(1)

                                    stickerOverlays.forEachIndexed { idx, st ->
                                        val isSelected = selectedStickerId == st.id
                                        Box(
                                            modifier = Modifier
                                                .offset {
                                                    IntOffset(
                                                        (st.normX * boxW).roundToInt() - 48,
                                                        (st.normY * boxH).roundToInt() - 28
                                                    )
                                                }
                                                .pointerInput(st.id) {
                                                    detectDragGestures { change, dragAmount ->
                                                        change.consume()
                                                        val cur = stickerOverlays.getOrNull(idx) ?: return@detectDragGestures
                                                        stickerOverlays[idx] = cur.copy(
                                                            normX = (cur.normX + dragAmount.x / boxW).coerceIn(0.08f, 0.92f),
                                                            normY = (cur.normY + dragAmount.y / boxH).coerceIn(0.08f, 0.92f)
                                                        )
                                                    }
                                                }
                                                .clickable {
                                                    selectedStickerId = if (isSelected) null else st.id
                                                }
                                        ) {
                                            StickerOverlayPreviewChip(item = st, selected = isSelected)
                                        }
                                    }

                                    // Draggable Rich Text Overlays
                                    textOverlays.forEachIndexed { idx, item ->
                                        Box(
                                            modifier = Modifier
                                                .offset {
                                                    IntOffset(
                                                        (item.normX * boxW).roundToInt() - 68,
                                                        (item.normY * boxH).roundToInt() - 24
                                                    )
                                                }
                                                .pointerInput(item.id) {
                                                    detectDragGestures { change, dragAmount ->
                                                        change.consume()
                                                        val cur = textOverlays.getOrNull(idx) ?: return@detectDragGestures
                                                        textOverlays[idx] = cur.copy(
                                                            normX = (cur.normX + dragAmount.x / boxW).coerceIn(0.08f, 0.92f),
                                                            normY = (cur.normY + dragAmount.y / boxH).coerceIn(0.08f, 0.92f)
                                                        )
                                                    }
                                                }
                                                .clickable {
                                                    editingTextTarget = item
                                                    showTextDialog = true
                                                }
                                        ) {
                                            TextOverlayPreviewView(item = item)
                                        }
                                    }
                                }

                                // Interactive Crop Overlay
                                if (activeTab == PhotoStudioTab.CROP) {
                                    InteractiveCropOverlay(
                                        cropRect = cropRect,
                                        onCropChange = {
                                            cropRect = it
                                            selectedAspect = CropAspectPreset.FREE
                                        }
                                    )
                                }
                            }

                            // "Оригинал" badge while holding compare
                            if (comparingOriginal) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 12.dp)
                                ) {
                                    Text(
                                        "Оригинал",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isExporting) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = StudioGlassBg,
                    border = BorderStroke(1.dp, StudioGlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isStoryMode) "Подготовка истории..." else "Обработка фото...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Studio Dock
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = StudioDockBg,
            border = BorderStroke(1.dp, StudioGlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = isEditing) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Tool-specific controls
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "photo_studio_tool_panel"
                        ) { tab ->
                            when (tab) {
                                PhotoStudioTab.FILTER -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(MediaFilterPreset.entries) { preset ->
                                                FilterThumbCard(
                                                    preset = preset,
                                                    thumbBitmap = previewThumbBitmap,
                                                    selected = selectedFilter == preset,
                                                    onClick = { selectedFilter = preset }
                                                )
                                            }
                                        }
                                        if (selectedFilter != MediaFilterPreset.ORIGINAL) {
                                            StudioPrecisionSlider(
                                                label = "Сила фильтра",
                                                valueText = "${(filterIntensity * 100).roundToInt()}%",
                                                value = filterIntensity,
                                                valueRange = 0f..1f,
                                                onValueChange = { filterIntensity = it }
                                            )
                                        }
                                    }
                                }

                                PhotoStudioTab.TUNE -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            item {
                                                StudioActionPill(
                                                    label = "Авто",
                                                    icon = Icons.Rounded.AutoAwesome,
                                                    highlighted = false,
                                                    onClick = { adjustments = PhotoAdjustments.autoEnhanced() },
                                                    testTag = "photo_tune_auto"
                                                )
                                            }
                                            items(AdjustChannel.entries) { ch ->
                                                val v = adjustments.valueFor(ch)
                                                val isModified = kotlin.math.abs(v - ch.defaultValue) > 0.02f
                                                StudioSelectPill(
                                                    label = ch.label,
                                                    selected = activeAdjustChannel == ch,
                                                    hasDot = isModified,
                                                    onClick = { activeAdjustChannel = ch }
                                                )
                                            }
                                            if (!adjustments.isDefault) {
                                                item {
                                                    StudioActionPill(
                                                        label = "Сброс",
                                                        icon = Icons.Rounded.RestartAlt,
                                                        highlighted = false,
                                                        onClick = { adjustments = PhotoAdjustments() }
                                                    )
                                                }
                                            }
                                        }
                                        val curVal = adjustments.valueFor(activeAdjustChannel)
                                        val displayPct = when (activeAdjustChannel) {
                                            AdjustChannel.CONTRAST, AdjustChannel.SATURATION -> "${((curVal - 1f) * 100).roundToInt()}"
                                            else -> "${(curVal * 100).roundToInt()}"
                                        }
                                        StudioPrecisionSlider(
                                            label = activeAdjustChannel.label,
                                            valueText = displayPct,
                                            value = curVal,
                                            valueRange = activeAdjustChannel.min..activeAdjustChannel.max,
                                            onValueChange = { adjustments = adjustments.withChannel(activeAdjustChannel, it) }
                                        )
                                    }
                                }

                                PhotoStudioTab.CROP -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(CropAspectPreset.entries) { preset ->
                                                StudioSelectPill(
                                                    label = if (preset == CropAspectPreset.STORY_9_16) "9:16 История" else preset.label,
                                                    selected = selectedAspect == preset,
                                                    onClick = {
                                                        selectedAspect = preset
                                                        val bmp = loadedBitmap
                                                        val w = if (rotationDegrees % 180 == 90) bmp?.height ?: 1080 else bmp?.width ?: 1080
                                                        val h = if (rotationDegrees % 180 == 90) bmp?.width ?: 1920 else bmp?.height ?: 1920
                                                        cropRect = computeCenteredAspectCrop(w, h, preset.ratio)
                                                    }
                                                )
                                            }
                                        }
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            item {
                                                StudioActionPill(
                                                    label = "Поворот 90°",
                                                    icon = Icons.Rounded.RotateRight,
                                                    highlighted = rotationDegrees != 0,
                                                    onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                                                    testTag = "photo_crop_rotate"
                                                )
                                            }
                                            item {
                                                StudioActionPill(
                                                    label = "Отзеркалить X",
                                                    icon = Icons.Rounded.Flip,
                                                    highlighted = flipH,
                                                    onClick = { flipH = !flipH },
                                                    testTag = "photo_crop_flip_h"
                                                )
                                            }
                                            item {
                                                StudioActionPill(
                                                    label = "Отразить Y",
                                                    icon = Icons.Rounded.Flip,
                                                    highlighted = flipV,
                                                    onClick = { flipV = !flipV },
                                                    testTag = "photo_crop_flip_v"
                                                )
                                            }
                                            if (!cropRect.isFullFrame || rotationDegrees != 0 || flipH || flipV) {
                                                item {
                                                    StudioActionPill(
                                                        label = "Сброс",
                                                        icon = Icons.Rounded.RestartAlt,
                                                        highlighted = false,
                                                        onClick = {
                                                            cropRect = NormalizedCropRect()
                                                            selectedAspect = CropAspectPreset.FREE
                                                            rotationDegrees = 0
                                                            flipH = false
                                                            flipV = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                PhotoStudioTab.DRAW -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(BrushStyle.entries) { style ->
                                                StudioSelectPill(
                                                    label = style.label,
                                                    selected = brushStyle == style,
                                                    onClick = { brushStyle = style }
                                                )
                                            }
                                            if (strokes.isNotEmpty()) {
                                                item {
                                                    StudioActionPill(
                                                        label = "Очистить",
                                                        icon = Icons.Rounded.Delete,
                                                        highlighted = false,
                                                        onClick = {
                                                            strokes.clear()
                                                            redoStrokes.clear()
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        ColorPaletteStrip(
                                            selectedColor = brushColor,
                                            onSelect = { brushColor = it }
                                        )
                                        StudioPrecisionSlider(
                                            label = "Толщина",
                                            valueText = "${(brushSizeNorm * 1000).roundToInt()}",
                                            value = brushSizeNorm,
                                            valueRange = 0.005f..0.045f,
                                            onValueChange = { brushSizeNorm = it }
                                        )
                                    }
                                }

                                PhotoStudioTab.TEXT -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                editingTextTarget = null
                                                showTextDialog = true
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.testTag("photo_add_text_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Добавить текст")
                                        }
                                        Text(
                                            text = if (textOverlays.isEmpty()) "Перетаскивайте текст пальцем"
                                            else "Нажмите на текст для стиля или удаления",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.65f),
                                            maxLines = 2,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                PhotoStudioTab.STICKER -> {
                                    StickerStudioTray(
                                        selectedSticker = stickerOverlays.firstOrNull { it.id == selectedStickerId },
                                        onAddSticker = { newSticker ->
                                            stickerOverlays.add(newSticker)
                                            selectedStickerId = newSticker.id
                                        },
                                        onScaleSelected = { delta ->
                                            val idx = stickerOverlays.indexOfFirst { it.id == selectedStickerId }
                                            if (idx >= 0) {
                                                val cur = stickerOverlays[idx]
                                                stickerOverlays[idx] = cur.copy(scale = (cur.scale + delta).coerceIn(0.55f, 2.4f))
                                            }
                                        },
                                        onDeleteSelected = {
                                            stickerOverlays.removeAll { it.id == selectedStickerId }
                                            selectedStickerId = null
                                        }
                                    )
                                }
                            }
                        }

                        // Tool Tab Bar
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(PhotoStudioTab.entries) { tab ->
                                StudioTabPill(
                                    label = tab.label,
                                    icon = tab.icon,
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    testTag = "photo_tab_${tab.name.lowercase()}"
                                )
                            }
                        }
                    }
                }

                // Caption & Primary Send / Publish Story Bar
                StudioCaptionSendRow(
                    caption = caption,
                    onCaptionChange = { caption = it },
                    hasSpoiler = hasSpoiler,
                    showSpoilerButton = !isStoryMode,
                    onToggleSpoiler = { hasSpoiler = !hasSpoiler },
                    isStoryMode = isStoryMode,
                    isExporting = isExporting,
                    onSubmit = { exportAndDispatch(toStory = isStoryMode) }
                )
            }
        }
    }

    if (showTextDialog) {
        RichTextOverlayDialog(
            initial = editingTextTarget,
            onDismiss = { showTextDialog = false },
            onDelete = editingTextTarget?.let { target ->
                {
                    textOverlays.removeAll { it.id == target.id }
                    showTextDialog = false
                }
            },
            onConfirm = { result ->
                val existingIdx = editingTextTarget?.let { t -> textOverlays.indexOfFirst { it.id == t.id } } ?: -1
                if (existingIdx >= 0) {
                    textOverlays[existingIdx] = result
                } else {
                    textOverlays.add(result)
                }
                showTextDialog = false
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InAppVideoPlayerEditor(
    videoPath: String,
    startInEditor: Boolean,
    isStoryMode: Boolean,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSendVideo: (path: String, caption: String, hasSpoiler: Boolean, durationSec: Int, asVideoNote: Boolean) -> Unit,
    onPostStory: (path: String, durationSec: Double, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isEditing by remember { mutableStateOf(startInEditor) }
    var activeTab by remember { mutableStateOf(VideoStudioTab.TRIM) }
    var caption by remember { mutableStateOf("") }
    var hasSpoiler by remember { mutableStateOf(false) }
    var asVideoNote by remember { mutableStateOf(false) }
    var muteAudio by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    var durationMs by remember(videoPath) { mutableIntStateOf(15_000) }
    var videoWidth by remember(videoPath) { mutableIntStateOf(720) }
    var videoHeight by remember(videoPath) { mutableIntStateOf(1280) }
    var trimStartMs by remember(videoPath) { mutableFloatStateOf(0f) }
    var trimEndMs by remember(videoPath) { mutableFloatStateOf(15_000f) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }

    var rotationDegrees by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var selectedAspect by remember { mutableStateOf(CropAspectPreset.FREE) }
    var selectedFilter by remember { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var videoSpeed by remember { mutableStateOf(VideoSpeedPreset.NORMAL) }
    var qualityPreset by remember { mutableStateOf(VideoQualityPreset.HD_720) }
    var videoBrightness by remember { mutableFloatStateOf(0f) }
    var videoContrast by remember { mutableFloatStateOf(1f) }
    var videoSaturation by remember { mutableFloatStateOf(1f) }

    val textOverlays = remember { mutableStateListOf<TextOverlayItem>() }
    val stickerOverlays = remember { mutableStateListOf<StickerOverlayItem>() }
    var selectedStickerId by remember { mutableStateOf<Long?>(null) }
    var editingTextTarget by remember { mutableStateOf<TextOverlayItem?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }

    LaunchedEffect(videoPath) {
        withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(videoPath)
                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 15_000
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                retriever.release()
                val effW = if (rot == 90 || rot == 270) h else w
                val effH = if (rot == 90 || rot == 270) w else h
                withContext(Dispatchers.Main) {
                    durationMs = d.coerceAtLeast(1_000)
                    videoWidth = effW.coerceAtLeast(320)
                    videoHeight = effH.coerceAtLeast(320)
                    trimStartMs = 0f
                    trimEndMs = if (isStoryMode) durationMs.coerceAtMost(60_000).toFloat() else durationMs.toFloat()
                }
            }
        }
    }

    val exoPlayer = remember(videoPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { runCatching { exoPlayer.release() } }
    }

    LaunchedEffect(muteAudio) {
        exoPlayer.volume = if (muteAudio) 0f else 1f
    }

    LaunchedEffect(videoSpeed) {
        exoPlayer.setPlaybackSpeed(videoSpeed.speed)
    }

    LaunchedEffect(exoPlayer, trimStartMs, trimEndMs) {
        while (true) {
            val pos = exoPlayer.currentPosition.toInt().coerceAtLeast(0)
            currentPosMs = pos
            isPlaying = exoPlayer.isPlaying
            if (isEditing && pos > trimEndMs.toInt() + 100) {
                exoPlayer.seekTo(trimStartMs.toLong())
            }
            delay(180L)
        }
    }

    val effectiveDurationSec = (((trimEndMs - trimStartMs).coerceAtLeast(500f) / videoSpeed.speed) / 1000f)
        .roundToInt().coerceAtLeast(1)

    val needsTransform = trimStartMs > 250f ||
        trimEndMs < durationMs - 250f ||
        muteAudio ||
        rotationDegrees != 0 ||
        flipH ||
        !cropRect.isFullFrame ||
        selectedFilter != MediaFilterPreset.ORIGINAL ||
        videoSpeed != VideoSpeedPreset.NORMAL ||
        qualityPreset != VideoQualityPreset.ORIGINAL ||
        kotlin.math.abs(videoBrightness) > 0.03f ||
        kotlin.math.abs(videoContrast - 1f) > 0.03f ||
        kotlin.math.abs(videoSaturation - 1f) > 0.03f ||
        textOverlays.isNotEmpty() ||
        stickerOverlays.isNotEmpty()

    fun exportAndDispatch(toStory: Boolean) {
        if (isExporting) return
        scope.launch {
            isExporting = true
            runCatching { exoPlayer.pause() }
            val outPath = if (needsTransform) {
                transformVideoWithMedia3(
                    context = context,
                    srcPath = videoPath,
                    startMs = trimStartMs.toLong(),
                    endMs = trimEndMs.toLong(),
                    muteAudio = muteAudio,
                    rotationDegrees = rotationDegrees,
                    flipHorizontal = flipH,
                    cropRect = cropRect.takeIf { !it.isFullFrame },
                    maxHeight = qualityPreset.maxShortSide,
                    filter = selectedFilter,
                    speed = videoSpeed.speed,
                    brightness = videoBrightness,
                    contrast = videoContrast,
                    saturation = videoSaturation,
                    texts = textOverlays.toList(),
                    stickers = stickerOverlays.toList()
                ) ?: videoPath
            } else {
                videoPath
            }
            isExporting = false
            if (toStory) onPostStory(outPath, effectiveDurationSec.toDouble(), caption.trim())
            else onSendVideo(outPath, caption.trim(), hasSpoiler, effectiveDurationSec, asVideoNote)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioCanvasBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Floating Glass Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = strings.close,
                    onClick = onDismiss,
                    testTag = "video_editor_close"
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioGlassBg,
                    border = BorderStroke(1.dp, StudioGlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isStoryMode) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "${if (isStoryMode) "Видео-история" else "Видео"} • ${MaxUiHelpers.formatDuration(effectiveDurationSec)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StudioGlassIconButton(
                    icon = if (muteAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (muteAudio) "Включить звук" else "Убрать звук",
                    highlighted = muteAudio,
                    onClick = { muteAudio = !muteAudio },
                    testTag = "video_editor_mute"
                )
                if (!isStoryMode) {
                    StudioGlassIconButton(
                        icon = if (isEditing) Icons.Rounded.Visibility else Icons.Rounded.Edit,
                        contentDescription = if (isEditing) "Просмотр" else "Редактировать",
                        highlighted = isEditing,
                        onClick = { isEditing = !isEditing },
                        testTag = "video_editor_toggle_edit"
                    )
                    Box {
                        StudioGlassIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "Ещё",
                            onClick = { showMoreMenu = true },
                            testTag = "video_editor_more"
                        )
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Опубликовать в историю") },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    exportAndDispatch(toStory = true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (asVideoNote) "Обычное видео" else "Отправить кружком") },
                                leadingIcon = { Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    asVideoNote = !asVideoNote
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (hasSpoiler) "Убрать спойлер" else "Скрыть под спойлером") },
                                leadingIcon = { Icon(Icons.Rounded.HideImage, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    hasSpoiler = !hasSpoiler
                                }
                            )
                        }
                    }
                }
            }
        }

        // Video Preview Viewport with Live Overlays & Crop Box
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            val aspect = (videoWidth.toFloat() / videoHeight.coerceAtLeast(1).toFloat()).coerceIn(0.42f, 2.2f)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                val fitMod = if (maxWidth / maxHeight > aspect) {
                    Modifier.height(maxHeight).aspectRatio(aspect)
                } else {
                    Modifier.width(maxWidth).aspectRatio(aspect)
                }
                Box(
                    modifier = fitMod
                        .clip(if (asVideoNote) CircleShape else RoundedCornerShape(18.dp))
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                player = exoPlayer
                                // TextureView enables Compose graphicsLayer rotation & mirror preview smoothly
                                val tv = TextureView(ctx)
                                exoPlayer.setVideoTextureView(tv)
                                removeAllViews()
                                addView(
                                    tv,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = rotationDegrees.toFloat()
                                scaleX = if (flipH) -1f else 1f
                            }
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                    )

                    // Subtle filter tint indicator badge on video preview
                    if (selectedFilter != MediaFilterPreset.ORIGINAL) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "Фильтр: ${selectedFilter.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Live Draggable Text & Sticker Overlays on Video
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val boxW = constraints.maxWidth.coerceAtLeast(1)
                        val boxH = constraints.maxHeight.coerceAtLeast(1)
                        stickerOverlays.forEachIndexed { idx, st ->
                            val isSel = selectedStickerId == st.id
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (st.normX * boxW).roundToInt() - 48,
                                            (st.normY * boxH).roundToInt() - 28
                                        )
                                    }
                                    .pointerInput(st.id) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val cur = stickerOverlays.getOrNull(idx) ?: return@detectDragGestures
                                            stickerOverlays[idx] = cur.copy(
                                                normX = (cur.normX + dragAmount.x / boxW).coerceIn(0.08f, 0.92f),
                                                normY = (cur.normY + dragAmount.y / boxH).coerceIn(0.08f, 0.92f)
                                            )
                                        }
                                    }
                                    .clickable { selectedStickerId = if (isSel) null else st.id }
                            ) {
                                StickerOverlayPreviewChip(item = st, selected = isSel)
                            }
                        }
                        textOverlays.forEachIndexed { idx, item ->
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (item.normX * boxW).roundToInt() - 68,
                                            (item.normY * boxH).roundToInt() - 24
                                        )
                                    }
                                    .pointerInput(item.id) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val cur = textOverlays.getOrNull(idx) ?: return@detectDragGestures
                                            textOverlays[idx] = cur.copy(
                                                normX = (cur.normX + dragAmount.x / boxW).coerceIn(0.08f, 0.92f),
                                                normY = (cur.normY + dragAmount.y / boxH).coerceIn(0.08f, 0.92f)
                                            )
                                        }
                                    }
                                    .clickable {
                                        editingTextTarget = item
                                        showTextDialog = true
                                    }
                            ) {
                                TextOverlayPreviewView(item = item)
                            }
                        }
                    }

                    // Crop overlay when in CROP tab
                    if (isEditing && activeTab == VideoStudioTab.CROP) {
                        InteractiveCropOverlay(
                            cropRect = cropRect,
                            onCropChange = {
                                cropRect = it
                                selectedAspect = CropAspectPreset.FREE
                            }
                        )
                    }

                    // Floating Play/Pause indicator
                    Surface(
                        shape = CircleShape,
                        color = StudioGlassBg,
                        border = BorderStroke(1.dp, StudioGlassBorder),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            if (isExporting) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = StudioGlassBg,
                    border = BorderStroke(1.dp, StudioGlassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Рендеринг видео...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Studio Dock for Video
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = StudioDockBg,
            border = BorderStroke(1.dp, StudioGlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = isEditing) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "video_studio_panel"
                        ) { tab ->
                            when (tab) {
                                VideoStudioTab.TRIM -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${MaxUiHelpers.formatDuration((trimStartMs / 1000).toInt())} — ${MaxUiHelpers.formatDuration((trimEndMs / 1000).toInt())}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf(15_000 to "15с", 30_000 to "30с", 60_000 to "60с").forEach { (ms, lbl) ->
                                                    if (durationMs > ms) {
                                                        StudioSelectPill(
                                                            label = lbl,
                                                            selected = kotlin.math.abs((trimEndMs - trimStartMs) - ms) < 600f,
                                                            onClick = {
                                                                trimEndMs = (trimStartMs + ms).coerceAtMost(durationMs.toFloat())
                                                                exoPlayer.seekTo(trimStartMs.toLong())
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        RangeSlider(
                                            value = trimStartMs..trimEndMs.coerceAtLeast(trimStartMs + 500f),
                                            onValueChange = { range ->
                                                trimStartMs = range.start.coerceIn(0f, (durationMs - 500).coerceAtLeast(0).toFloat())
                                                trimEndMs = range.endInclusive.coerceIn(trimStartMs + 500f, durationMs.toFloat())
                                            },
                                            onValueChangeFinished = {
                                                exoPlayer.seekTo(trimStartMs.toLong())
                                            },
                                            valueRange = 0f..durationMs.toFloat().coerceAtLeast(1000f),
                                            colors = SliderDefaults.colors(
                                                thumbColor = MaterialTheme.colorScheme.primary,
                                                activeTrackColor = MaterialTheme.colorScheme.primary
                                            )
                                        )
                                    }
                                }

                                VideoStudioTab.SPEED -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(VideoSpeedPreset.entries) { sp ->
                                                StudioSelectPill(
                                                    label = sp.label,
                                                    selected = videoSpeed == sp,
                                                    onClick = { videoSpeed = sp }
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Итоговая длительность: ${MaxUiHelpers.formatDuration(effectiveDurationSec)} (скорость ${videoSpeed.label})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.65f),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }

                                VideoStudioTab.FILTER -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(MediaFilterPreset.entries) { preset ->
                                                StudioSelectPill(
                                                    label = preset.label,
                                                    selected = selectedFilter == preset,
                                                    accentDotColor = Color(preset.accentColorHex),
                                                    onClick = { selectedFilter = preset }
                                                )
                                            }
                                        }
                                        StudioPrecisionSlider(
                                            label = "Яркость",
                                            valueText = "${(videoBrightness * 100).roundToInt()}",
                                            value = videoBrightness,
                                            valueRange = -0.5f..0.5f,
                                            onValueChange = { videoBrightness = it }
                                        )
                                        StudioPrecisionSlider(
                                            label = "Контраст",
                                            valueText = "${((videoContrast - 1f) * 100).roundToInt()}",
                                            value = videoContrast,
                                            valueRange = 0.5f..1.7f,
                                            onValueChange = { videoContrast = it }
                                        )
                                        StudioPrecisionSlider(
                                            label = "Насыщенность",
                                            valueText = "${((videoSaturation - 1f) * 100).roundToInt()}",
                                            value = videoSaturation,
                                            valueRange = 0f..1.8f,
                                            onValueChange = { videoSaturation = it }
                                        )
                                    }
                                }

                                VideoStudioTab.CROP -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(CropAspectPreset.entries) { preset ->
                                                StudioSelectPill(
                                                    label = if (preset == CropAspectPreset.STORY_9_16) "9:16 История" else preset.label,
                                                    selected = selectedAspect == preset,
                                                    onClick = {
                                                        selectedAspect = preset
                                                        cropRect = computeCenteredAspectCrop(videoWidth, videoHeight, preset.ratio)
                                                    }
                                                )
                                            }
                                        }
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            item {
                                                StudioActionPill(
                                                    label = "Поворот 90°",
                                                    icon = Icons.Rounded.RotateRight,
                                                    highlighted = rotationDegrees != 0,
                                                    onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }
                                                )
                                            }
                                            item {
                                                StudioActionPill(
                                                    label = "Отзеркалить",
                                                    icon = Icons.Rounded.Flip,
                                                    highlighted = flipH,
                                                    onClick = { flipH = !flipH }
                                                )
                                            }
                                            if (!cropRect.isFullFrame || rotationDegrees != 0 || flipH) {
                                                item {
                                                    StudioActionPill(
                                                        label = "Сброс",
                                                        icon = Icons.Rounded.RestartAlt,
                                                        highlighted = false,
                                                        onClick = {
                                                            cropRect = NormalizedCropRect()
                                                            selectedAspect = CropAspectPreset.FREE
                                                            rotationDegrees = 0
                                                            flipH = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                VideoStudioTab.TEXT -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                editingTextTarget = null
                                                showTextDialog = true
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.testTag("video_add_text_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Добавить текст")
                                        }
                                        Text(
                                            text = "Текст вшивается прямо в итоговое видео",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.65f),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                VideoStudioTab.STICKER -> {
                                    StickerStudioTray(
                                        selectedSticker = stickerOverlays.firstOrNull { it.id == selectedStickerId },
                                        onAddSticker = { newSticker ->
                                            stickerOverlays.add(newSticker)
                                            selectedStickerId = newSticker.id
                                        },
                                        onScaleSelected = { delta ->
                                            val idx = stickerOverlays.indexOfFirst { it.id == selectedStickerId }
                                            if (idx >= 0) {
                                                val cur = stickerOverlays[idx]
                                                stickerOverlays[idx] = cur.copy(scale = (cur.scale + delta).coerceIn(0.55f, 2.4f))
                                            }
                                        },
                                        onDeleteSelected = {
                                            stickerOverlays.removeAll { it.id == selectedStickerId }
                                            selectedStickerId = null
                                        }
                                    )
                                }

                                VideoStudioTab.QUALITY -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(VideoQualityPreset.entries) { q ->
                                                StudioSelectPill(
                                                    label = q.label,
                                                    selected = qualityPreset == q,
                                                    onClick = { qualityPreset = q }
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Без звука", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                            Switch(checked = muteAudio, onCheckedChange = { muteAudio = it })
                                        }
                                        if (!isStoryMode) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Отправить как кружок", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                                Switch(checked = asVideoNote, onCheckedChange = { asVideoNote = it })
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Video Studio Tool Tab Bar
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(VideoStudioTab.entries) { tab ->
                                StudioTabPill(
                                    label = tab.label,
                                    icon = tab.icon,
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    testTag = "video_tab_${tab.name.lowercase()}"
                                )
                            }
                        }
                    }
                }

                // Caption & Submit Row
                StudioCaptionSendRow(
                    caption = caption,
                    onCaptionChange = { caption = it },
                    hasSpoiler = hasSpoiler,
                    showSpoilerButton = !isStoryMode,
                    onToggleSpoiler = { hasSpoiler = !hasSpoiler },
                    isStoryMode = isStoryMode,
                    isExporting = isExporting,
                    onSubmit = { exportAndDispatch(toStory = isStoryMode) }
                )
            }
        }
    }

    if (showTextDialog) {
        RichTextOverlayDialog(
            initial = editingTextTarget,
            onDismiss = { showTextDialog = false },
            onDelete = editingTextTarget?.let { target ->
                {
                    textOverlays.removeAll { it.id == target.id }
                    showTextDialog = false
                }
            },
            onConfirm = { result ->
                val existingIdx = editingTextTarget?.let { t -> textOverlays.indexOfFirst { it.id == t.id } } ?: -1
                if (existingIdx >= 0) textOverlays[existingIdx] = result
                else textOverlays.add(result)
                showTextDialog = false
            }
        )
    }
}

// =========================================================================
// Studio UI Components (New Flux Dark Glass Aesthetic)
// =========================================================================

@Composable
private fun StudioGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.primary else StudioGlassBg,
        border = BorderStroke(1.dp, if (highlighted) MaterialTheme.colorScheme.primary else StudioGlassBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StudioTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.75f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StudioSelectPill(
    label: String,
    selected: Boolean,
    hasDot: Boolean = false,
    accentDotColor: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.10f)),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (accentDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentDotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1
            )
            if (hasDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White else MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
private fun StudioActionPill(
    label: String,
    icon: ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, if (highlighted) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun FilterThumbCard(
    preset: MediaFilterPreset,
    thumbBitmap: Bitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cmValues = remember(preset) {
        if (preset == MediaFilterPreset.ORIGINAL) null
        else buildComposeColorMatrixValues(preset, 1f, PhotoAdjustments())
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .width(66.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(14.dp)
                )
                .background(Color(preset.accentColorHex).copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap.asImageBitmap(),
                    contentDescription = preset.label,
                    contentScale = ContentScale.Crop,
                    colorFilter = cmValues?.let {
                        ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(it))
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(preset.accentColorHex))
                )
            }
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudioPrecisionSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.width(86.dp),
            maxLines = 1
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp)
        )
    }
}

@Composable
private fun ColorPaletteStrip(
    selectedColor: Color,
    onSelect: (Color) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(EDITOR_PALETTE_COLORS) { color ->
            val isSel = selectedColor == color
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (isSel) 3.dp else 1.5.dp,
                        color = if (isSel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(color) }
            )
        }
    }
}

@Composable
private fun StickerStudioTray(
    selectedSticker: StickerOverlayItem?,
    onAddSticker: (StickerOverlayItem) -> Unit,
    onScaleSelected: (Float) -> Unit,
    onDeleteSelected: () -> Unit
) {
    val badges = remember { buildStoryBadgePresets() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (selectedSticker != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Стикер: ${selectedSticker.emoji} ${selectedSticker.label}".trim(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StudioGlassIconButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "Уменьшить стикер",
                    onClick = { onScaleSelected(-0.18f) }
                )
                StudioGlassIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Увеличить стикер",
                    onClick = { onScaleSelected(0.18f) }
                )
                StudioGlassIconButton(
                    icon = Icons.Rounded.Delete,
                    contentDescription = "Удалить стикер",
                    onClick = onDeleteSelected
                )
            }
        }
        // Story badges row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(badges) { (emoji, label) ->
                Surface(
                    onClick = {
                        onAddSticker(
                            StickerOverlayItem(
                                emoji = emoji,
                                label = label,
                                isBadge = true,
                                normX = 0.5f,
                                normY = 0.35f
                            )
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "$emoji $label",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
        // Emoji stickers row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(EDITOR_QUICK_EMOJIS) { emoji ->
                Surface(
                    onClick = {
                        onAddSticker(
                            StickerOverlayItem(
                                emoji = emoji,
                                isBadge = false,
                                normX = 0.5f,
                                normY = 0.5f
                            )
                        )
                    },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = emoji, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerOverlayPreviewChip(
    item: StickerOverlayItem,
    selected: Boolean
) {
    if (item.isBadge) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = item.badgeColor,
            border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f)
            )
        ) {
            Text(
                text = "${item.emoji} ${item.label}".trim(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (15f * item.scale).coerceIn(11f, 34f).sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    } else {
        Box(
            modifier = Modifier
                .then(
                    if (selected) Modifier
                        .clip(CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(6.dp)
                    else Modifier.padding(4.dp)
                )
        ) {
            Text(
                text = item.emoji,
                fontSize = (42f * item.scale).coerceIn(22f, 88f).sp
            )
        }
    }
}

@Composable
private fun TextOverlayPreviewView(item: TextOverlayItem) {
    val fontFamily = when (item.font) {
        TextFontStyle.SANS -> FontFamily.SansSerif
        TextFontStyle.BOLD -> FontFamily.SansSerif
        TextFontStyle.MONO -> FontFamily.Monospace
    }
    val fontWeight = if (item.font == TextFontStyle.SANS) FontWeight.Medium else FontWeight.Bold
    val fontSize = (20f * item.scale).coerceIn(12f, 44f).sp
    val bgColor = when (item.style) {
        TextStyleVariant.PILL -> if (item.color == Color(0xFF14161D)) Color.White.copy(alpha = 0.88f) else Color(0xCC12141D)
        TextStyleVariant.NEON -> item.color.copy(alpha = 0.22f)
        TextStyleVariant.OUTLINE -> Color.Black.copy(alpha = 0.35f)
        TextStyleVariant.CLEAN -> Color.Transparent
    }
    val borderStroke = when (item.style) {
        TextStyleVariant.OUTLINE -> BorderStroke(1.5.dp, if (item.color == Color(0xFF14161D)) Color.White else Color.Black)
        TextStyleVariant.NEON -> BorderStroke(1.5.dp, item.color.copy(alpha = 0.8f))
        else -> null
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = borderStroke
    ) {
        Text(
            text = item.text,
            color = item.color,
            fontSize = fontSize,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun StudioCaptionSendRow(
    caption: String,
    onCaptionChange: (String) -> Unit,
    hasSpoiler: Boolean,
    showSpoilerButton: Boolean,
    onToggleSpoiler: () -> Unit,
    isStoryMode: Boolean,
    isExporting: Boolean,
    onSubmit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = caption,
            onValueChange = onCaptionChange,
            placeholder = {
                Text(
                    if (isStoryMode) "Подпись к истории..." else "Добавить подпись...",
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                keyboardType = KeyboardType.Text
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedContainerColor = Color.White.copy(alpha = 0.07f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.06f)
            ),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .weight(1f)
                .testTag("media_editor_caption_input")
        )
        if (showSpoilerButton) {
            StudioGlassIconButton(
                icon = Icons.Rounded.HideImage,
                contentDescription = "Спойлер",
                highlighted = hasSpoiler,
                onClick = onToggleSpoiler,
                testTag = "media_editor_spoiler_toggle"
            )
        }
        if (isStoryMode) {
            Button(
                onClick = onSubmit,
                enabled = !isExporting,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("media_editor_publish_story_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Опубликовать", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        } else {
            Surface(
                onClick = { if (!isExporting) onSubmit() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("media_editor_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Отправить",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RichTextOverlayDialog(
    initial: TextOverlayItem?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onConfirm: (TextOverlayItem) -> Unit
) {
    var text by remember(initial) { mutableStateOf(initial?.text.orEmpty()) }
    var color by remember(initial) { mutableStateOf(initial?.color ?: Color.White) }
    var style by remember(initial) { mutableStateOf(initial?.style ?: TextStyleVariant.PILL) }
    var font by remember(initial) { mutableStateOf(initial?.font ?: TextFontStyle.BOLD) }
    var scale by remember(initial) { mutableFloatStateOf(initial?.scale ?: 1f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новый текст" else "Редактировать текст") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Введите текст...") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_text_overlay_input")
                )
                Text("Стиль", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TextStyleVariant.entries) { st ->
                        StudioSelectPill(
                            label = st.label,
                            selected = style == st,
                            onClick = { style = st }
                        )
                    }
                }
                Text("Шрифт", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextFontStyle.entries.forEach { fn ->
                        StudioSelectPill(
                            label = fn.label,
                            selected = font == fn,
                            onClick = { font = fn }
                        )
                    }
                }
                Text("Размер: ${(scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = scale,
                    onValueChange = { scale = it },
                    valueRange = 0.65f..2.1f
                )
                ColorPaletteStrip(selectedColor = color, onSelect = { color = it })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isNotBlank()) {
                        onConfirm(
                            (initial ?: TextOverlayItem(text = trimmed, color = color)).copy(
                                text = trimmed,
                                color = color,
                                style = style,
                                font = font,
                                scale = scale
                            )
                        )
                    }
                },
                enabled = text.isNotBlank()
            ) {
                Text("Готово")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Отмена")
                }
            }
        }
    )
}

@Composable
private fun ZoomablePhotoPage(path: String) {
    var bmp by remember(path) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(path) {
        withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var sample = 1
            while (opts.outWidth / sample > 2048 || opts.outHeight / sample > 2048) sample *= 2
            val decoded = runCatching {
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
            withContext(Dispatchers.Main) { bmp = decoded }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(path) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = newScale
                    offset = if (newScale > 1.02f) offset + pan else Offset.Zero
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b == null) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        } else {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = "Фото",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
    }
}

@Composable
private fun InteractiveCropOverlay(
    cropRect: NormalizedCropRect,
    onCropChange: (NormalizedCropRect) -> Unit
) {
    var currentRect by remember(cropRect) { mutableStateOf(cropRect) }
    val primaryColor = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var activeHandle = 0 // 1=TL, 2=TR, 3=BL, 4=BR, 5=MOVE
                detectDragGestures(
                    onDragStart = { start ->
                        val nx = start.x / size.width.coerceAtLeast(1)
                        val ny = start.y / size.height.coerceAtLeast(1)
                        val thr = 0.14f
                        activeHandle = when {
                            kotlin.math.abs(nx - currentRect.left) < thr && kotlin.math.abs(ny - currentRect.top) < thr -> 1
                            kotlin.math.abs(nx - currentRect.right) < thr && kotlin.math.abs(ny - currentRect.top) < thr -> 2
                            kotlin.math.abs(nx - currentRect.left) < thr && kotlin.math.abs(ny - currentRect.bottom) < thr -> 3
                            kotlin.math.abs(nx - currentRect.right) < thr && kotlin.math.abs(ny - currentRect.bottom) < thr -> 4
                            nx in currentRect.left..currentRect.right && ny in currentRect.top..currentRect.bottom -> 5
                            else -> 0
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val dx = dragAmount.x / size.width.coerceAtLeast(1)
                        val dy = dragAmount.y / size.height.coerceAtLeast(1)
                        val minSpan = 0.18f
                        val next = when (activeHandle) {
                            1 -> currentRect.copy(
                                left = (currentRect.left + dx).coerceIn(0f, currentRect.right - minSpan),
                                top = (currentRect.top + dy).coerceIn(0f, currentRect.bottom - minSpan)
                            )
                            2 -> currentRect.copy(
                                right = (currentRect.right + dx).coerceIn(currentRect.left + minSpan, 1f),
                                top = (currentRect.top + dy).coerceIn(0f, currentRect.bottom - minSpan)
                            )
                            3 -> currentRect.copy(
                                left = (currentRect.left + dx).coerceIn(0f, currentRect.right - minSpan),
                                bottom = (currentRect.bottom + dy).coerceIn(currentRect.top + minSpan, 1f)
                            )
                            4 -> currentRect.copy(
                                right = (currentRect.right + dx).coerceIn(currentRect.left + minSpan, 1f),
                                bottom = (currentRect.bottom + dy).coerceIn(currentRect.top + minSpan, 1f)
                            )
                            5 -> {
                                val w = currentRect.right - currentRect.left
                                val h = currentRect.bottom - currentRect.top
                                val nl = (currentRect.left + dx).coerceIn(0f, 1f - w)
                                val nt = (currentRect.top + dy).coerceIn(0f, 1f - h)
                                currentRect.copy(left = nl, top = nt, right = nl + w, bottom = nt + h)
                            }
                            else -> currentRect
                        }
                        currentRect = next
                        onCropChange(next)
                    }
                )
            }
    ) {
        val l = currentRect.left * size.width
        val t = currentRect.top * size.height
        val r = currentRect.right * size.width
        val b = currentRect.bottom * size.height
        val scrim = Color.Black.copy(alpha = 0.58f)
        // Outer dim regions
        drawRect(scrim, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(size.width, t))
        drawRect(scrim, topLeft = Offset(0f, b), size = androidx.compose.ui.geometry.Size(size.width, size.height - b))
        drawRect(scrim, topLeft = Offset(0f, t), size = androidx.compose.ui.geometry.Size(l, b - t))
        drawRect(scrim, topLeft = Offset(r, t), size = androidx.compose.ui.geometry.Size(size.width - r, b - t))
        // Rule-of-thirds grid
        val gridColor = Color.White.copy(alpha = 0.32f)
        val thirdW = (r - l) / 3f
        val thirdH = (b - t) / 3f
        drawLine(gridColor, Offset(l + thirdW, t), Offset(l + thirdW, b), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(l + thirdW * 2, t), Offset(l + thirdW * 2, b), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(l, t + thirdH), Offset(r, t + thirdH), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(l, t + thirdH * 2), Offset(r, t + thirdH * 2), strokeWidth = 1.5f)
        // Border frame
        drawRect(
            color = Color.White,
            topLeft = Offset(l, t),
            size = androidx.compose.ui.geometry.Size(r - l, b - t),
            style = Stroke(width = 3f)
        )
        // Corner handles
        val handleR = 11f
        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { corner ->
            drawCircle(color = primaryColor, radius = handleR, center = corner)
            drawCircle(color = Color.White, radius = handleR - 3f, center = corner)
        }
    }
}
