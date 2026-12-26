package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

private enum class PhotoStudioTool(val label: String, val icon: ImageVector) {
    FILTER("Фильтры", Icons.Rounded.AutoFixHigh),
    TUNE("Свет", Icons.Rounded.Tune),
    CROP("Кадр", Icons.Rounded.Crop),
    DRAW("Кисть", Icons.Rounded.Brush),
    TEXT("Текст", Icons.Rounded.TextFields),
    STICKER("Стикеры", Icons.Rounded.EmojiEmotions)
}

private enum class VideoStudioTool(val label: String, val icon: ImageVector) {
    TRIM("Обрезка", Icons.Rounded.ContentCut),
    SPEED("Скорость", Icons.Rounded.Speed),
    FILTER("Фильтры", Icons.Rounded.AutoFixHigh),
    CROP("Кадр", Icons.Rounded.Crop),
    TEXT("Текст", Icons.Rounded.TextFields),
    STICKER("Стикеры", Icons.Rounded.EmojiEmotions),
    QUALITY("Качество", Icons.Rounded.HighQuality)
}

private enum class CropHandle {
    NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE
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
    val palette = fluxStudioColors()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true
        )
    ) {
        FluxStudioBackdrop(palette = palette) {
            when (input) {
                is InAppMediaInput.PhotoGallery -> FluxPhotoStudioScreen(
                    paths = input.paths,
                    initialIndex = input.initialIndex,
                    startInEditor = input.startInEditor || input.isStoryMode,
                    isStoryMode = input.isStoryMode,
                    palette = palette,
                    onDismiss = onDismiss,
                    onSendPhoto = onSendPhoto,
                    onPostStory = onPostPhotoStory
                )

                is InAppMediaInput.VideoSingle -> FluxVideoStudioScreen(
                    path = input.path,
                    isStoryMode = input.isStoryMode,
                    palette = palette,
                    onDismiss = onDismiss,
                    onSendVideo = onSendVideo,
                    onPostStory = onPostVideoStory
                )
            }
        }
    }
}

// ============================================================================
// PHOTO & PHOTO-STORY FLUX STUDIO
// ============================================================================

@Composable
private fun FluxPhotoStudioScreen(
    paths: List<String>,
    initialIndex: Int,
    startInEditor: Boolean,
    isStoryMode: Boolean,
    palette: FluxStudioPalette,
    onDismiss: () -> Unit,
    onSendPhoto: (path: String, caption: String, hasSpoiler: Boolean) -> Unit,
    onPostStory: (path: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safePaths = remember(paths) { paths.ifEmpty { listOf("") } }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, safePaths.lastIndex.coerceAtLeast(0)),
        pageCount = { safePaths.size }
    )
    val currentPath = safePaths.getOrElse(pagerState.currentPage) { safePaths.first() }

    var inEditor by remember { mutableStateOf(startInEditor || isStoryMode) }
    var activeTool by remember { mutableStateOf(PhotoStudioTool.FILTER) }
    var caption by remember { mutableStateOf("") }
    var hasSpoiler by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var comparingOriginal by remember { mutableStateOf(false) }

    // Loaded bitmaps (full preview + small fast thumbnail for live filter cards)
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var filterThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(currentPath) {
        val loaded = withContext(Dispatchers.IO) {
            decodeSampledBitmap(currentPath, 1600)
        }
        previewBitmap = loaded
        filterThumbBitmap = withContext(Dispatchers.IO) {
            loaded?.let { createCenterThumb(it, 180) }
        }
    }

    // Core edit state
    var selectedFilter by remember(currentPath) { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var filterIntensity by remember(currentPath) { mutableFloatStateOf(1f) }
    var adjustments by remember(currentPath) { mutableStateOf(PhotoAdjustments()) }
    var activeAdjustChannel by remember { mutableStateOf(AdjustChannel.BRIGHTNESS) }
    var rotationDegrees by remember(currentPath) { mutableIntStateOf(0) }
    var flipHorizontal by remember(currentPath) { mutableStateOf(false) }
    var flipVertical by remember(currentPath) { mutableStateOf(false) }
    var selectedAspect by remember(currentPath) { mutableStateOf(CropAspectPreset.FREE) }
    var cropRect by remember(currentPath) { mutableStateOf(NormalizedCropRect()) }

    // Drawing state
    val strokes = remember(currentPath) { mutableStateListOf<NormStroke>() }
    val redoStrokes = remember(currentPath) { mutableStateListOf<NormStroke>() }
    var activeStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var brushColor by remember { mutableStateOf(Color.White) }
    var brushStyle by remember { mutableStateOf(BrushStyle.MARKER) }
    var brushWidthNorm by remember { mutableFloatStateOf(0.014f) }

    // Text & Sticker overlays
    val textOverlays = remember(currentPath) { mutableStateListOf<TextOverlayItem>() }
    val stickerOverlays = remember(currentPath) { mutableStateListOf<StickerOverlayItem>() }
    var selectedTextId by remember { mutableStateOf<Long?>(null) }
    var selectedStickerId by remember { mutableStateOf<Long?>(null) }
    var editingTextDialogItem by remember { mutableStateOf<TextOverlayItem?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }

    val storyBadges = remember { buildStoryBadgePresets() }

    val hasAnyEdits = selectedFilter != MediaFilterPreset.ORIGINAL ||
        !adjustments.isDefault ||
        rotationDegrees != 0 ||
        flipHorizontal ||
        flipVertical ||
        !cropRect.isFullFrame ||
        strokes.isNotEmpty() ||
        textOverlays.isNotEmpty() ||
        stickerOverlays.isNotEmpty()

    fun resetAllEdits() {
        selectedFilter = MediaFilterPreset.ORIGINAL
        filterIntensity = 1f
        adjustments = PhotoAdjustments()
        rotationDegrees = 0
        flipHorizontal = false
        flipVertical = false
        selectedAspect = CropAspectPreset.FREE
        cropRect = NormalizedCropRect()
        strokes.clear()
        redoStrokes.clear()
        textOverlays.clear()
        stickerOverlays.clear()
        selectedTextId = null
        selectedStickerId = null
    }

    fun submitPhoto() {
        if (isProcessing || currentPath.isBlank()) return
        scope.launch {
            isProcessing = true
            val finalPath = if (hasAnyEdits) {
                renderEditedPhoto(
                    context = context,
                    srcPath = currentPath,
                    rotationDegrees = rotationDegrees,
                    flipHorizontal = flipHorizontal,
                    flipVertical = flipVertical,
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
            isProcessing = false
            if (isStoryMode) {
                onPostStory(finalPath, caption.trim())
            } else {
                onSendPhoto(finalPath, caption.trim(), hasSpoiler)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Floating Flux Studio Top Bar
        FluxStudioTopBar(
            palette = palette,
            modeLabel = when {
                isStoryMode -> "История"
                inEditor -> "Студия фото"
                else -> "Фото"
            },
            isStoryMode = isStoryMode,
            subtitleBadge = if (safePaths.size > 1) "${pagerState.currentPage + 1}/${safePaths.size}" else null,
            canUndo = inEditor && strokes.isNotEmpty(),
            canRedo = inEditor && redoStrokes.isNotEmpty(),
            showCompare = inEditor && hasAnyEdits,
            hasEdits = inEditor && hasAnyEdits,
            onClose = onDismiss,
            onUndo = {
                if (strokes.isNotEmpty()) {
                    redoStrokes.add(strokes.removeAt(strokes.lastIndex))
                }
            },
            onRedo = {
                if (redoStrokes.isNotEmpty()) {
                    strokes.add(redoStrokes.removeAt(redoStrokes.lastIndex))
                }
            },
            onComparePressChange = { comparingOriginal = it },
            onResetAll = { resetAllEdits() },
            trailingExtra = if (!inEditor) {
                {
                    FluxGlassCapsule(palette = palette, highlighted = true) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { inEditor = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("viewer_enter_editor_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Редактировать",
                                tint = palette.fluxMint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Изменить",
                                fontFamily = RubikFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            } else null
        )

        // Full-bleed Expressive Media Stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!inEditor && safePaths.size > 1) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pagePath = safePaths[page]
                    var pageBmp by remember(pagePath) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(pagePath) {
                        pageBmp = withContext(Dispatchers.IO) { decodeSampledBitmap(pagePath, 1400) }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(26.dp))
                            .background(Color(0xFF070910))
                            .border(1.dp, palette.hairline, RoundedCornerShape(26.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        pageBmp?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Просмотр фото",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } ?: CircularProgressIndicator(color = palette.fluxMint)
                    }
                }
            } else {
                PhotoInteractiveStage(
                    bitmap = previewBitmap,
                    palette = palette,
                    filter = if (comparingOriginal) MediaFilterPreset.ORIGINAL else selectedFilter,
                    filterIntensity = if (comparingOriginal) 0f else filterIntensity,
                    adjustments = if (comparingOriginal) PhotoAdjustments() else adjustments,
                    rotationDegrees = if (comparingOriginal) 0 else rotationDegrees,
                    flipHorizontal = if (comparingOriginal) false else flipHorizontal,
                    flipVertical = if (comparingOriginal) false else flipVertical,
                    cropRect = cropRect,
                    showCropOverlay = inEditor && activeTool == PhotoStudioTool.CROP && !comparingOriginal,
                    onCropRectChange = { cropRect = it },
                    drawEnabled = inEditor && activeTool == PhotoStudioTool.DRAW && !comparingOriginal,
                    brushColor = brushColor,
                    brushWidthNorm = brushWidthNorm,
                    brushStyle = brushStyle,
                    strokes = if (comparingOriginal) emptyList() else strokes,
                    activeStrokePoints = activeStrokePoints,
                    onActiveStrokeChange = { activeStrokePoints = it },
                    onStrokeFinish = { finished ->
                        if (finished.size >= 2) {
                            strokes.add(
                                NormStroke(
                                    points = finished,
                                    color = brushColor,
                                    widthNorm = brushWidthNorm,
                                    style = brushStyle
                                )
                            )
                            redoStrokes.clear()
                        }
                        activeStrokePoints = emptyList()
                    },
                    texts = if (comparingOriginal) emptyList() else textOverlays,
                    stickers = if (comparingOriginal) emptyList() else stickerOverlays,
                    selectedTextId = selectedTextId,
                    selectedStickerId = selectedStickerId,
                    onSelectText = {
                        selectedTextId = it
                        selectedStickerId = null
                    },
                    onSelectSticker = {
                        selectedStickerId = it
                        selectedTextId = null
                    },
                    onMoveText = { id, nx, ny ->
                        val idx = textOverlays.indexOfFirst { it.id == id }
                        if (idx >= 0) {
                            textOverlays[idx] = textOverlays[idx].copy(normX = nx, normY = ny)
                        }
                    },
                    onMoveSticker = { id, nx, ny ->
                        val idx = stickerOverlays.indexOfFirst { it.id == id }
                        if (idx >= 0) {
                            stickerOverlays[idx] = stickerOverlays[idx].copy(normX = nx, normY = ny)
                        }
                    },
                    onDoubleTapText = { item ->
                        editingTextDialogItem = item
                        showTextDialog = true
                    },
                    onClearSelection = {
                        selectedTextId = null
                        selectedStickerId = null
                    }
                )
            }

            // Floating "Оригинал" compare badge
            androidx.compose.animation.AnimatedVisibility(
                visible = comparingOriginal,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                FluxGlassCapsule(palette = palette, highlighted = true) {
                    Text(
                        text = "Оригинал",
                        fontFamily = RubikFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = palette.fluxMint,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Floating selection bar for selected Text or Sticker
            val activeTextItem = textOverlays.firstOrNull { it.id == selectedTextId }
            val activeStickerItem = stickerOverlays.firstOrNull { it.id == selectedStickerId }
            if (inEditor && activeTextItem != null) {
                FluxOverlaySelectionBar(
                    title = "Текст",
                    scale = activeTextItem.scale,
                    palette = palette,
                    onScaleDown = {
                        val idx = textOverlays.indexOfFirst { it.id == activeTextItem.id }
                        if (idx >= 0) textOverlays[idx] = textOverlays[idx].copy(scale = (activeTextItem.scale - 0.15f).coerceAtLeast(0.55f))
                    },
                    onScaleUp = {
                        val idx = textOverlays.indexOfFirst { it.id == activeTextItem.id }
                        if (idx >= 0) textOverlays[idx] = textOverlays[idx].copy(scale = (activeTextItem.scale + 0.15f).coerceAtMost(2.4f))
                    },
                    onEdit = {
                        editingTextDialogItem = activeTextItem
                        showTextDialog = true
                    },
                    onDelete = {
                        textOverlays.removeAll { it.id == activeTextItem.id }
                        selectedTextId = null
                    },
                    onDone = { selectedTextId = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            } else if (inEditor && activeStickerItem != null) {
                FluxOverlaySelectionBar(
                    title = if (activeStickerItem.isBadge) "Бейдж" else "Стикер",
                    scale = activeStickerItem.scale,
                    palette = palette,
                    onScaleDown = {
                        val idx = stickerOverlays.indexOfFirst { it.id == activeStickerItem.id }
                        if (idx >= 0) stickerOverlays[idx] = stickerOverlays[idx].copy(scale = (activeStickerItem.scale - 0.15f).coerceAtLeast(0.55f))
                    },
                    onScaleUp = {
                        val idx = stickerOverlays.indexOfFirst { it.id == activeStickerItem.id }
                        if (idx >= 0) stickerOverlays[idx] = stickerOverlays[idx].copy(scale = (activeStickerItem.scale + 0.15f).coerceAtMost(2.6f))
                    },
                    onDelete = {
                        stickerOverlays.removeAll { it.id == activeStickerItem.id }
                        selectedStickerId = null
                    },
                    onDone = { selectedStickerId = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            }
        }

        // Brand-New Flux Expressive Bottom Studio Dock
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            color = palette.dockSurface,
            border = BorderStroke(1.dp, palette.hairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Subtle Flux pastel signature handle accent
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.fluxMint.copy(alpha = 0.7f), palette.fluxLavender.copy(alpha = 0.8f))
                            )
                        )
                )

                if (inEditor) {
                    AnimatedContent(
                        targetState = activeTool,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "photo_tool_tray"
                    ) { tool ->
                        when (tool) {
                            PhotoStudioTool.FILTER -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FluxFilterCarousel(
                                        selectedFilter = selectedFilter,
                                        previewThumbnail = filterThumbBitmap,
                                        palette = palette,
                                        onSelect = { selectedFilter = it }
                                    )
                                    if (selectedFilter != MediaFilterPreset.ORIGINAL) {
                                        FluxStudioSliderRow(
                                            label = "Интенсивность · ${selectedFilter.label}",
                                            value = filterIntensity,
                                            valueRange = 0f..1f,
                                            formattedValue = "${(filterIntensity * 100).roundToInt()}%",
                                            isModified = filterIntensity < 0.99f,
                                            palette = palette,
                                            onValueChange = { filterIntensity = it },
                                            onReset = { filterIntensity = 1f }
                                        )
                                    }
                                }
                            }

                            PhotoStudioTool.TUNE -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        item {
                                            FluxStudioPillChip(
                                                label = "Авто",
                                                selected = false,
                                                palette = palette,
                                                icon = Icons.Rounded.AutoAwesome,
                                                onClick = { adjustments = PhotoAdjustments.autoEnhanced() },
                                                modifier = Modifier.testTag("photo_auto_enhance_btn")
                                            )
                                        }
                                        items(AdjustChannel.entries) { channel ->
                                            val curVal = adjustments.valueFor(channel)
                                            val modified = abs(curVal - channel.defaultValue) > 0.015f
                                            FluxStudioPillChip(
                                                label = channel.label,
                                                selected = activeAdjustChannel == channel,
                                                showDot = modified,
                                                palette = palette,
                                                onClick = { activeAdjustChannel = channel }
                                            )
                                        }
                                    }

                                    val curVal = adjustments.valueFor(activeAdjustChannel)
                                    val isMod = abs(curVal - activeAdjustChannel.defaultValue) > 0.015f
                                    val displayVal = when (activeAdjustChannel) {
                                        AdjustChannel.CONTRAST, AdjustChannel.SATURATION -> "${(curVal * 100).roundToInt()}%"
                                        else -> {
                                            val p = (curVal * 100).roundToInt()
                                            if (p > 0) "+$p" else "$p"
                                        }
                                    }
                                    FluxStudioSliderRow(
                                        label = activeAdjustChannel.label,
                                        value = curVal,
                                        valueRange = activeAdjustChannel.min..activeAdjustChannel.max,
                                        formattedValue = displayVal,
                                        isModified = isMod,
                                        palette = palette,
                                        onValueChange = { adjustments = adjustments.withChannel(activeAdjustChannel, it) },
                                        onReset = { adjustments = adjustments.withChannel(activeAdjustChannel, activeAdjustChannel.defaultValue) }
                                    )
                                }
                            }

                            PhotoStudioTool.CROP -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(CropAspectPreset.entries) { aspect ->
                                            FluxStudioPillChip(
                                                label = aspect.label,
                                                selected = selectedAspect == aspect,
                                                palette = palette,
                                                onClick = {
                                                    selectedAspect = aspect
                                                    val w = previewBitmap?.width ?: 1080
                                                    val h = previewBitmap?.height ?: 1920
                                                    cropRect = computeCenteredAspectCrop(w, h, aspect.ratio)
                                                }
                                            )
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        item {
                                            FluxStudioPillChip(
                                                label = "Поворот 90°",
                                                selected = rotationDegrees != 0,
                                                icon = Icons.Rounded.RotateRight,
                                                palette = palette,
                                                onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }
                                            )
                                        }
                                        item {
                                            FluxStudioPillChip(
                                                label = "Зеркало ↔",
                                                selected = flipHorizontal,
                                                icon = Icons.Rounded.Flip,
                                                palette = palette,
                                                onClick = { flipHorizontal = !flipHorizontal }
                                            )
                                        }
                                        item {
                                            FluxStudioPillChip(
                                                label = "Отразить ↕",
                                                selected = flipVertical,
                                                palette = palette,
                                                onClick = { flipVertical = !flipVertical }
                                            )
                                        }
                                        if (!cropRect.isFullFrame || rotationDegrees != 0 || flipHorizontal || flipVertical) {
                                            item {
                                                FluxStudioPillChip(
                                                    label = "Сбросить",
                                                    selected = false,
                                                    palette = palette,
                                                    onClick = {
                                                        selectedAspect = CropAspectPreset.FREE
                                                        cropRect = NormalizedCropRect()
                                                        rotationDegrees = 0
                                                        flipHorizontal = false
                                                        flipVertical = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            PhotoStudioTool.DRAW -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(BrushStyle.entries) { style ->
                                            FluxStudioPillChip(
                                                label = style.label,
                                                selected = brushStyle == style,
                                                palette = palette,
                                                onClick = { brushStyle = style }
                                            )
                                        }
                                        if (strokes.isNotEmpty()) {
                                            item {
                                                FluxStudioPillChip(
                                                    label = "Очистить",
                                                    selected = false,
                                                    icon = Icons.Rounded.Delete,
                                                    palette = palette,
                                                    onClick = {
                                                        strokes.clear()
                                                        redoStrokes.clear()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    FluxColorSwatchRow(
                                        selectedColor = brushColor,
                                        palette = palette,
                                        onSelect = { brushColor = it }
                                    )
                                    FluxStudioSliderRow(
                                        label = "Толщина кисти",
                                        value = brushWidthNorm,
                                        valueRange = 0.005f..0.045f,
                                        formattedValue = "${(brushWidthNorm * 1000).roundToInt()}px",
                                        isModified = false,
                                        palette = palette,
                                        onValueChange = { brushWidthNorm = it }
                                    )
                                }
                            }

                            PhotoStudioTool.TEXT -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FluxStudioPillChip(
                                        label = "Добавить текст",
                                        selected = true,
                                        icon = Icons.Rounded.Add,
                                        palette = palette,
                                        onClick = {
                                            editingTextDialogItem = null
                                            showTextDialog = true
                                        },
                                        modifier = Modifier.testTag("photo_add_text_btn")
                                    )
                                    if (textOverlays.isNotEmpty()) {
                                        Text(
                                            text = "Нажмите на текст на фото, чтобы изменить или перетащить",
                                            fontSize = 12.sp,
                                            color = palette.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        Text(
                                            text = "4 стиля · 3 шрифта · перетаскивание",
                                            fontSize = 12.sp,
                                            color = palette.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            PhotoStudioTool.STICKER -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // Story Badges
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(storyBadges) { (emoji, label) ->
                                            FluxStudioPillChip(
                                                label = "$emoji $label",
                                                selected = false,
                                                palette = palette,
                                                onClick = {
                                                    val added = StickerOverlayItem(
                                                        emoji = emoji,
                                                        label = label,
                                                        isBadge = true,
                                                        badgeColor = palette.cardSurfaceElevated.copy(alpha = 0.92f),
                                                        normX = 0.5f,
                                                        normY = 0.42f + (stickerOverlays.size % 3) * 0.08f
                                                    )
                                                    stickerOverlays.add(added)
                                                    selectedStickerId = added.id
                                                }
                                            )
                                        }
                                    }
                                    // Quick Emoji Stickers
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        items(EDITOR_QUICK_EMOJIS) { emoji ->
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(palette.cardSurface)
                                                    .border(1.dp, palette.hairline, RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        val added = StickerOverlayItem(
                                                            emoji = emoji,
                                                            normX = 0.5f,
                                                            normY = 0.46f + (stickerOverlays.size % 3) * 0.06f
                                                        )
                                                        stickerOverlays.add(added)
                                                        selectedStickerId = added.id
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(text = emoji, fontSize = 23.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Mode Navigation Dock
                    FluxStudioModeDock(
                        tabs = PhotoStudioTool.entries,
                        activeTab = activeTool,
                        labelOf = { it.label },
                        iconOf = { it.icon },
                        hasEditsOf = { tool ->
                            when (tool) {
                                PhotoStudioTool.FILTER -> selectedFilter != MediaFilterPreset.ORIGINAL
                                PhotoStudioTool.TUNE -> !adjustments.isDefault
                                PhotoStudioTool.CROP -> !cropRect.isFullFrame || rotationDegrees != 0 || flipHorizontal || flipVertical
                                PhotoStudioTool.DRAW -> strokes.isNotEmpty()
                                PhotoStudioTool.TEXT -> textOverlays.isNotEmpty()
                                PhotoStudioTool.STICKER -> stickerOverlays.isNotEmpty()
                            }
                        },
                        palette = palette,
                        onSelect = { activeTool = it }
                    )
                }

                // Signature Flux Composer Footer
                FluxStudioComposerFooter(
                    caption = caption,
                    onCaptionChange = { caption = it },
                    placeholder = if (isStoryMode) "Подпись к истории..." else "Добавить подпись...",
                    isStoryMode = isStoryMode,
                    hasSpoiler = hasSpoiler,
                    onToggleSpoiler = { hasSpoiler = !hasSpoiler },
                    isProcessing = isProcessing,
                    primaryButtonLabel = if (isStoryMode) "Опубликовать" else "Отправить",
                    palette = palette,
                    onSubmit = { submitPhoto() }
                )
            }
        }
    }

    if (showTextDialog) {
        FluxRichTextOverlayDialog(
            initialItem = editingTextDialogItem,
            palette = palette,
            onDismiss = { showTextDialog = false },
            onConfirm = { newText, newColor, newStyle, newFont ->
                val existing = editingTextDialogItem
                if (existing != null) {
                    val idx = textOverlays.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) {
                        textOverlays[idx] = existing.copy(
                            text = newText,
                            color = newColor,
                            style = newStyle,
                            font = newFont
                        )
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
}

// ============================================================================
// INTERACTIVE PHOTO CANVAS (FILTERS + VIGNETTE + CROP + DRAW + OVERLAYS)
// ============================================================================

@Composable
private fun PhotoInteractiveStage(
    bitmap: Bitmap?,
    palette: FluxStudioPalette,
    filter: MediaFilterPreset,
    filterIntensity: Float,
    adjustments: PhotoAdjustments,
    rotationDegrees: Int,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    cropRect: NormalizedCropRect,
    showCropOverlay: Boolean,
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
    stickers: List<StickerOverlayItem>,
    selectedTextId: Long?,
    selectedStickerId: Long?,
    onSelectText: (Long) -> Unit,
    onSelectSticker: (Long) -> Unit,
    onMoveText: (Long, Float, Float) -> Unit,
    onMoveSticker: (Long, Float, Float) -> Unit,
    onDoubleTapText: (TextOverlayItem) -> Unit,
    onClearSelection: () -> Unit
) {
    val colorMatrix = remember(filter, filterIntensity, adjustments) {
        ColorMatrix(buildComposeColorMatrixValues(filter, filterIntensity, adjustments))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF070911))
            .border(1.dp, palette.hairline, RoundedCornerShape(26.dp))
            .pointerInput(drawEnabled) {
                if (!drawEnabled) {
                    detectTapGestures(onTap = { onClearSelection() })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap == null) {
            CircularProgressIndicator(color = palette.fluxMint)
            return@BoxWithConstraints
        }

        val density = LocalDensity.current
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val rotated = rotationDegrees % 180 != 0
        val bmpW = (if (rotated) bitmap.height else bitmap.width).toFloat().coerceAtLeast(1f)
        val bmpH = (if (rotated) bitmap.width else bitmap.height).toFloat().coerceAtLeast(1f)
        val fitScale = min(containerW / bmpW, containerH / bmpH)
        val stageW = bmpW * fitScale
        val stageH = bmpH * fitScale
        val stageWDp = with(density) { stageW.toDp() }
        val stageHDp = with(density) { stageH.toDp() }

        Box(
            modifier = Modifier
                .size(stageWDp, stageHDp)
                .clip(RoundedCornerShape(18.dp))
        ) {
            // Base Photo with Live Filter + Pro Adjustments + Rotation/Flip
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Редактируемое фото",
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.colorMatrix(colorMatrix),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = rotationDegrees.toFloat()
                        scaleX = if (flipHorizontal) -1f else 1f
                        scaleY = if (flipVertical) -1f else 1f
                    }
            )

            // Live Vignette + Drawing Layer
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (drawEnabled) {
                            Modifier.pointerInput(brushColor, brushWidthNorm, brushStyle, stageW, stageH) {
                                var currentPts = mutableListOf<Offset>()
                                detectDragGestures(
                                    onDragStart = { start ->
                                        currentPts = mutableListOf(
                                            Offset((start.x / stageW).coerceIn(0f, 1f), (start.y / stageH).coerceIn(0f, 1f))
                                        )
                                        onActiveStrokeChange(currentPts.toList())
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pt = Offset(
                                            (change.position.x / stageW).coerceIn(0f, 1f),
                                            (change.position.y / stageH).coerceIn(0f, 1f)
                                        )
                                        currentPts.add(pt)
                                        onActiveStrokeChange(currentPts.toList())
                                    },
                                    onDragEnd = {
                                        onStrokeFinish(currentPts.toList())
                                    },
                                    onDragCancel = {
                                        onActiveStrokeChange(emptyList())
                                    }
                                )
                            }
                        } else Modifier
                    )
            ) {
                // Live Vignette
                if (adjustments.vignette > 0.01f) {
                    val radius = size.maxDimension * 0.72f
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.35f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = (adjustments.vignette * 0.85f).coerceIn(0f, 0.85f))
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = radius
                        )
                    )
                }

                // Committed strokes
                strokes.forEach { stroke ->
                    drawNormStrokeOnCompose(stroke.points, stroke.color, stroke.widthNorm, stroke.style, size)
                }
                // Live active stroke
                if (activeStrokePoints.size >= 2) {
                    drawNormStrokeOnCompose(activeStrokePoints, brushColor, brushWidthNorm, brushStyle, size)
                }
            }

            // Draggable Text & Sticker Overlays
            StudioOverlayItemsLayer(
                stageW = stageW,
                stageH = stageH,
                texts = texts,
                stickers = stickers,
                selectedTextId = selectedTextId,
                selectedStickerId = selectedStickerId,
                interactive = !drawEnabled && !showCropOverlay,
                palette = palette,
                onSelectText = onSelectText,
                onSelectSticker = onSelectSticker,
                onMoveText = onMoveText,
                onMoveSticker = onMoveSticker,
                onDoubleTapText = onDoubleTapText
            )

            // Interactive Crop Grid Overlay
            if (showCropOverlay) {
                InteractiveCropFrameOverlay(
                    cropRect = cropRect,
                    stageW = stageW,
                    stageH = stageH,
                    palette = palette,
                    onCropRectChange = onCropRectChange
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormStrokeOnCompose(
    points: List<Offset>,
    color: Color,
    widthNorm: Float,
    style: BrushStyle,
    canvasSize: Size
) {
    if (points.size < 2) return
    val baseW = (widthNorm * min(canvasSize.width, canvasSize.height)).coerceAtLeast(3f)
    val path = Path().apply {
        moveTo(points.first().x * canvasSize.width, points.first().y * canvasSize.height)
        for (i in 1 until points.size) {
            lineTo(points[i].x * canvasSize.width, points[i].y * canvasSize.height)
        }
    }
    when (style) {
        BrushStyle.MARKER -> {
            drawPath(path, color = color, style = Stroke(width = baseW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        BrushStyle.NEON -> {
            drawPath(path, color = color.copy(alpha = 0.28f), style = Stroke(width = baseW * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, color = color.copy(alpha = 0.65f), style = Stroke(width = baseW * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, color = Color.White, style = Stroke(width = baseW * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        BrushStyle.HIGHLIGHTER -> {
            drawPath(path, color = color.copy(alpha = 0.42f), style = Stroke(width = baseW * 2.1f, cap = StrokeCap.Square, join = StrokeJoin.Bevel))
        }
        BrushStyle.ARROW -> {
            val start = Offset(points.first().x * canvasSize.width, points.first().y * canvasSize.height)
            val end = Offset(points.last().x * canvasSize.width, points.last().y * canvasSize.height)
            drawLine(color = color, start = start, end = end, strokeWidth = baseW, cap = StrokeCap.Round)
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val headLen = (baseW * 3.4f).coerceAtLeast(20f)
            val a1 = angle - Math.toRadians(150.0)
            val a2 = angle + Math.toRadians(150.0)
            drawLine(
                color = color,
                start = end,
                end = Offset(end.x + (headLen * cos(a1)).toFloat(), end.y + (headLen * sin(a1)).toFloat()),
                strokeWidth = baseW,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = end,
                end = Offset(end.x + (headLen * cos(a2)).toFloat(), end.y + (headLen * sin(a2)).toFloat()),
                strokeWidth = baseW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun StudioOverlayItemsLayer(
    stageW: Float,
    stageH: Float,
    texts: List<TextOverlayItem>,
    stickers: List<StickerOverlayItem>,
    selectedTextId: Long?,
    selectedStickerId: Long?,
    interactive: Boolean,
    palette: FluxStudioPalette,
    onSelectText: (Long) -> Unit,
    onSelectSticker: (Long) -> Unit,
    onMoveText: (Long, Float, Float) -> Unit,
    onMoveSticker: (Long, Float, Float) -> Unit,
    onDoubleTapText: (TextOverlayItem) -> Unit
) {
    // Text Overlays
    texts.forEach { item ->
        val selected = item.id == selectedTextId
        val fontFamily = when (item.font) {
            TextFontStyle.SANS -> RubikFontFamily
            TextFontStyle.BOLD -> RubikFontFamily
            TextFontStyle.MONO -> FontFamily.Monospace
        }
        val fontWeight = when (item.font) {
            TextFontStyle.SANS -> FontWeight.Medium
            TextFontStyle.BOLD -> FontWeight.ExtraBold
            TextFontStyle.MONO -> FontWeight.SemiBold
        }
        val bg = when (item.style) {
            TextStyleVariant.PILL -> if (item.color == Color.White) Color(0xCC111626) else item.color.copy(alpha = 0.24f)
            TextStyleVariant.NEON -> item.color.copy(alpha = 0.16f)
            else -> Color.Transparent
        }
        val borderStroke = when {
            selected -> BorderStroke(1.8.dp, palette.fluxMint)
            item.style == TextStyleVariant.OUTLINE -> BorderStroke(1.5.dp, item.color)
            item.style == TextStyleVariant.NEON -> BorderStroke(1.5.dp, item.color.copy(alpha = 0.85f))
            else -> null
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = borderStroke,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((item.normX * stageW) - 90f).roundToInt(),
                            y = ((item.normY * stageH) - 34f).roundToInt()
                        )
                    }
                    .graphicsLayer {
                        scaleX = item.scale
                        scaleY = item.scale
                    }
                    .then(
                        if (interactive) {
                            Modifier
                                .pointerInput(item.id, stageW, stageH) {
                                    detectTapGestures(
                                        onTap = { onSelectText(item.id) },
                                        onDoubleTap = { onDoubleTapText(item) }
                                    )
                                }
                                .pointerInput(item.id, stageW, stageH) {
                                    var curX = item.normX
                                    var curY = item.normY
                                    detectDragGestures(
                                        onDragStart = {
                                            curX = item.normX
                                            curY = item.normY
                                            onSelectText(item.id)
                                        },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            curX = (curX + drag.x / stageW).coerceIn(0.08f, 0.92f)
                                            curY = (curY + drag.y / stageH).coerceIn(0.08f, 0.92f)
                                            onMoveText(item.id, curX, curY)
                                        }
                                    )
                                }
                        } else Modifier
                    )
            ) {
                Text(
                    text = item.text,
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontSize = 20.sp,
                    color = item.color,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    // Sticker & Story Badge Overlays
    stickers.forEach { item ->
        val selected = item.id == selectedStickerId
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((item.normX * stageW) - 48f).roundToInt(),
                            y = ((item.normY * stageH) - 32f).roundToInt()
                        )
                    }
                    .graphicsLayer {
                        scaleX = item.scale
                        scaleY = item.scale
                    }
                    .then(
                        if (selected) {
                            Modifier.border(1.8.dp, palette.fluxMint, RoundedCornerShape(16.dp))
                        } else Modifier
                    )
                    .then(
                        if (interactive) {
                            Modifier
                                .pointerInput(item.id) {
                                    detectTapGestures(onTap = { onSelectSticker(item.id) })
                                }
                                .pointerInput(item.id, stageW, stageH) {
                                    var curX = item.normX
                                    var curY = item.normY
                                    detectDragGestures(
                                        onDragStart = {
                                            curX = item.normX
                                            curY = item.normY
                                            onSelectSticker(item.id)
                                        },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            curX = (curX + drag.x / stageW).coerceIn(0.08f, 0.92f)
                                            curY = (curY + drag.y / stageH).coerceIn(0.08f, 0.92f)
                                            onMoveSticker(item.id, curX, curY)
                                        }
                                    )
                                }
                        } else Modifier
                    )
            ) {
                if (item.isBadge) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = item.badgeColor,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(text = item.emoji, fontSize = 18.sp)
                            Text(
                                text = item.label,
                                fontFamily = RubikFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    Text(
                        text = item.emoji,
                        fontSize = 40.sp,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveCropFrameOverlay(
    cropRect: NormalizedCropRect,
    stageW: Float,
    stageH: Float,
    palette: FluxStudioPalette,
    onCropRectChange: (NormalizedCropRect) -> Unit
) {
    var latestCrop by remember { mutableStateOf(cropRect) }
    latestCrop = cropRect

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(stageW, stageH) {
                var activeHandle = CropHandle.NONE
                detectDragGestures(
                    onDragStart = { pos ->
                        val l = latestCrop.left * stageW
                        val t = latestCrop.top * stageH
                        val r = latestCrop.right * stageW
                        val b = latestCrop.bottom * stageH
                        val hit = 56f
                        activeHandle = when {
                            abs(pos.x - l) < hit && abs(pos.y - t) < hit -> CropHandle.TOP_LEFT
                            abs(pos.x - r) < hit && abs(pos.y - t) < hit -> CropHandle.TOP_RIGHT
                            abs(pos.x - l) < hit && abs(pos.y - b) < hit -> CropHandle.BOTTOM_LEFT
                            abs(pos.x - r) < hit && abs(pos.y - b) < hit -> CropHandle.BOTTOM_RIGHT
                            pos.x in l..r && pos.y in t..b -> CropHandle.MOVE
                            else -> CropHandle.NONE
                        }
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        val dx = drag.x / stageW
                        val dy = drag.y / stageH
                        val c = latestCrop
                        val minSpan = 0.18f
                        val next = when (activeHandle) {
                            CropHandle.TOP_LEFT -> c.copy(
                                left = (c.left + dx).coerceIn(0f, c.right - minSpan),
                                top = (c.top + dy).coerceIn(0f, c.bottom - minSpan)
                            )
                            CropHandle.TOP_RIGHT -> c.copy(
                                right = (c.right + dx).coerceIn(c.left + minSpan, 1f),
                                top = (c.top + dy).coerceIn(0f, c.bottom - minSpan)
                            )
                            CropHandle.BOTTOM_LEFT -> c.copy(
                                left = (c.left + dx).coerceIn(0f, c.right - minSpan),
                                bottom = (c.bottom + dy).coerceIn(c.top + minSpan, 1f)
                            )
                            CropHandle.BOTTOM_RIGHT -> c.copy(
                                right = (c.right + dx).coerceIn(c.left + minSpan, 1f),
                                bottom = (c.bottom + dy).coerceIn(c.top + minSpan, 1f)
                            )
                            CropHandle.MOVE -> {
                                val w = c.right - c.left
                                val h = c.bottom - c.top
                                val nl = (c.left + dx).coerceIn(0f, 1f - w)
                                val nt = (c.top + dy).coerceIn(0f, 1f - h)
                                NormalizedCropRect(nl, nt, nl + w, nt + h)
                            }
                            CropHandle.NONE -> c
                        }
                        latestCrop = next
                        onCropRectChange(next)
                    }
                )
            }
    ) {
        val l = cropRect.left * size.width
        val t = cropRect.top * size.height
        val r = cropRect.right * size.width
        val b = cropRect.bottom * size.height
        val mask = Color(0x99060810)

        // Outer matte mask
        drawRect(mask, Offset.Zero, Size(size.width, t))
        drawRect(mask, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(mask, Offset(0f, t), Size(l, b - t))
        drawRect(mask, Offset(r, t), Size(size.width - r, b - t))

        // Rule of thirds lines
        val thirdW = (r - l) / 3f
        val thirdH = (b - t) / 3f
        val gridColor = Color.White.copy(alpha = 0.28f)
        for (i in 1..2) {
            drawLine(gridColor, Offset(l + thirdW * i, t), Offset(l + thirdW * i, b), strokeWidth = 1.2f)
            drawLine(gridColor, Offset(l, t + thirdH * i), Offset(r, t + thirdH * i), strokeWidth = 1.2f)
        }

        // Frame border
        drawRect(
            color = palette.fluxMint.copy(alpha = 0.85f),
            topLeft = Offset(l, t),
            size = Size(r - l, b - t),
            style = Stroke(width = 2.5f)
        )

        // Expressive corner L-handles
        val handleLen = 28f
        val handleStroke = 6f
        val handleColor = palette.fluxMint
        // Top-Left
        drawLine(handleColor, Offset(l, t), Offset(l + handleLen, t), handleStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(l, t), Offset(l, t + handleLen), handleStroke, StrokeCap.Round)
        // Top-Right
        drawLine(handleColor, Offset(r, t), Offset(r - handleLen, t), handleStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(r, t), Offset(r, t + handleLen), handleStroke, StrokeCap.Round)
        // Bottom-Left
        drawLine(handleColor, Offset(l, b), Offset(l + handleLen, b), handleStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(l, b), Offset(l, b - handleLen), handleStroke, StrokeCap.Round)
        // Bottom-Right
        drawLine(handleColor, Offset(r, b), Offset(r - handleLen, b), handleStroke, StrokeCap.Round)
        drawLine(handleColor, Offset(r, b), Offset(r, b - handleLen), handleStroke, StrokeCap.Round)
    }
}

// ============================================================================
// VIDEO & VIDEO-STORY FLUX STUDIO
// ============================================================================

@OptIn(UnstableApi::class)
@Composable
private fun FluxVideoStudioScreen(
    path: String,
    isStoryMode: Boolean,
    palette: FluxStudioPalette,
    onDismiss: () -> Unit,
    onSendVideo: (path: String, caption: String, hasSpoiler: Boolean, durationSec: Int, asVideoNote: Boolean) -> Unit,
    onPostStory: (path: String, durationSec: Double, caption: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTool by remember { mutableStateOf(VideoStudioTool.TRIM) }
    var caption by remember { mutableStateOf("") }
    var hasSpoiler by remember { mutableStateOf(false) }
    var asVideoNote by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }

    // Video metadata & thumbnails
    var durationMs by remember(path) { mutableStateOf(10_000L) }
    var videoWidth by remember(path) { mutableIntStateOf(1080) }
    var videoHeight by remember(path) { mutableIntStateOf(1920) }
    var trimStartMs by remember(path) { mutableStateOf(0L) }
    var trimEndMs by remember(path) { mutableStateOf(10_000L) }
    var filmstripFrames by remember(path) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var coverThumb by remember(path) { mutableStateOf<Bitmap?>(null) }

    // Edit parameters
    var muteAudio by remember(path) { mutableStateOf(false) }
    var selectedSpeed by remember(path) { mutableStateOf(VideoSpeedPreset.NORMAL) }
    var selectedFilter by remember(path) { mutableStateOf(MediaFilterPreset.ORIGINAL) }
    var brightness by remember(path) { mutableFloatStateOf(0f) }
    var contrast by remember(path) { mutableFloatStateOf(1f) }
    var saturation by remember(path) { mutableFloatStateOf(1f) }
    var rotationDegrees by remember(path) { mutableIntStateOf(0) }
    var flipHorizontal by remember(path) { mutableStateOf(false) }
    var selectedAspect by remember(path) { mutableStateOf(CropAspectPreset.FREE) }
    var cropRect by remember(path) { mutableStateOf(NormalizedCropRect()) }
    var selectedQuality by remember(path) { mutableStateOf(VideoQualityPreset.ORIGINAL) }

    // Overlays
    val textOverlays = remember(path) { mutableStateListOf<TextOverlayItem>() }
    val stickerOverlays = remember(path) { mutableStateListOf<StickerOverlayItem>() }
    var selectedTextId by remember { mutableStateOf<Long?>(null) }
    var selectedStickerId by remember { mutableStateOf<Long?>(null) }
    var editingTextDialogItem by remember { mutableStateOf<TextOverlayItem?>(null) }
    var showTextDialog by remember { mutableStateOf(false) }
    val storyBadges = remember { buildStoryBadgePresets() }

    // Load video duration, dimensions & 8 filmstrip frames off-main-thread
    LaunchedEffect(path) {
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(path)
                val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
                val safeDur = dur.coerceAtLeast(1000L)
                val frames = mutableListOf<Bitmap>()
                val count = 8
                for (i in 0 until count) {
                    val timeUs = ((safeDur * i) / count.coerceAtLeast(1)) * 1000L
                    val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (raw != null) {
                        frames.add(createCenterThumb(raw, 140))
                    }
                }
                withContext(Dispatchers.Main) {
                    durationMs = safeDur
                    videoWidth = w
                    videoHeight = h
                    trimStartMs = 0L
                    trimEndMs = if (isStoryMode) min(safeDur, 60_000L) else safeDur
                    filmstripFrames = frames
                    coverThumb = frames.firstOrNull()
                }
            }
            runCatching { retriever.release() }
        }
    }

    // ExoPlayer preview
    var isPlaying by remember { mutableStateOf(true) }
    val exoPlayer = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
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

    LaunchedEffect(selectedSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(selectedSpeed.speed)
    }

    // Keep playback looped cleanly inside [trimStartMs, trimEndMs]
    LaunchedEffect(trimStartMs, trimEndMs, exoPlayer) {
        while (true) {
            delay(180L)
            val pos = exoPlayer.currentPosition
            if (pos < trimStartMs || pos >= trimEndMs) {
                exoPlayer.seekTo(trimStartMs)
            }
        }
    }

    val trimmedMs = (trimEndMs - trimStartMs).coerceAtLeast(500L)
    val effectiveDurationSec = ((trimmedMs / 1000.0) / selectedSpeed.speed).coerceAtLeast(1.0)

    val hasAnyEdits = trimStartMs > 200L ||
        trimEndMs < durationMs - 200L ||
        muteAudio ||
        selectedSpeed != VideoSpeedPreset.NORMAL ||
        selectedFilter != MediaFilterPreset.ORIGINAL ||
        abs(brightness) > 0.02f ||
        abs(contrast - 1f) > 0.02f ||
        abs(saturation - 1f) > 0.02f ||
        rotationDegrees != 0 ||
        flipHorizontal ||
        !cropRect.isFullFrame ||
        selectedQuality != VideoQualityPreset.ORIGINAL ||
        textOverlays.isNotEmpty() ||
        stickerOverlays.isNotEmpty()

    fun resetVideoEdits() {
        trimStartMs = 0L
        trimEndMs = if (isStoryMode) min(durationMs, 60_000L) else durationMs
        muteAudio = false
        selectedSpeed = VideoSpeedPreset.NORMAL
        selectedFilter = MediaFilterPreset.ORIGINAL
        brightness = 0f
        contrast = 1f
        saturation = 1f
        rotationDegrees = 0
        flipHorizontal = false
        selectedAspect = CropAspectPreset.FREE
        cropRect = NormalizedCropRect()
        selectedQuality = VideoQualityPreset.ORIGINAL
        textOverlays.clear()
        stickerOverlays.clear()
        selectedTextId = null
        selectedStickerId = null
    }

    fun submitVideo() {
        if (isProcessing) return
        scope.launch {
            isProcessing = true
            exoPlayer.pause()
            val outputPath = if (hasAnyEdits) {
                transformVideoWithMedia3(
                    context = context,
                    srcPath = path,
                    startMs = trimStartMs,
                    endMs = trimEndMs,
                    muteAudio = muteAudio,
                    rotationDegrees = rotationDegrees,
                    flipHorizontal = flipHorizontal,
                    cropRect = cropRect.takeUnless { it.isFullFrame },
                    maxHeight = selectedQuality.maxShortSide,
                    filter = selectedFilter,
                    speed = selectedSpeed.speed,
                    brightness = brightness,
                    contrast = contrast,
                    saturation = saturation,
                    texts = textOverlays.toList(),
                    stickers = stickerOverlays.toList()
                ) ?: path
            } else {
                path
            }
            isProcessing = false
            if (isStoryMode) {
                onPostStory(outputPath, effectiveDurationSec, caption.trim())
            } else {
                onSendVideo(outputPath, caption.trim(), hasSpoiler, effectiveDurationSec.roundToInt(), asVideoNote)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Floating Flux Studio Top Bar
        FluxStudioTopBar(
            palette = palette,
            modeLabel = if (isStoryMode) "Видео-история" else "Студия видео",
            isStoryMode = isStoryMode,
            subtitleBadge = formatStudioTime((effectiveDurationSec * 1000).toLong()),
            hasEdits = hasAnyEdits,
            onClose = onDismiss,
            onResetAll = { resetVideoEdits() },
            trailingExtra = {
                FluxStudioCircleButton(
                    icon = if (muteAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (muteAudio) "Включить звук" else "Выключить звук",
                    palette = palette,
                    active = muteAudio,
                    onClick = { muteAudio = !muteAudio },
                    modifier = Modifier.testTag("video_mute_btn")
                )
            }
        )

        // Full-bleed Video Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFF070911))
                    .border(1.dp, palette.hairline, RoundedCornerShape(26.dp))
                    .pointerInput(activeTool) {
                        detectTapGestures(onTap = {
                            if (selectedTextId != null || selectedStickerId != null) {
                                selectedTextId = null
                                selectedStickerId = null
                            } else {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                        })
                    },
                contentAlignment = Alignment.Center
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
                        }
                    },
                    update = { it.player = exoPlayer },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = rotationDegrees.toFloat()
                            scaleX = if (flipHorizontal) -1f else 1f
                        }
                )

                // Subtle visual filter tint preview on video player
                if (selectedFilter != MediaFilterPreset.ORIGINAL) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(selectedFilter.accentColorHex).copy(alpha = 0.14f))
                    )
                }

                // Play/Pause indicator overlay when paused
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isPlaying && !isProcessing,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(palette.pillGlass)
                            .border(1.5.dp, palette.fluxMint.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Воспроизвести",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Draggable Text & Sticker Overlays on Video
                StudioOverlayItemsLayer(
                    stageW = stageW,
                    stageH = stageH,
                    texts = textOverlays,
                    stickers = stickerOverlays,
                    selectedTextId = selectedTextId,
                    selectedStickerId = selectedStickerId,
                    interactive = activeTool != VideoStudioTool.CROP,
                    palette = palette,
                    onSelectText = {
                        selectedTextId = it
                        selectedStickerId = null
                    },
                    onSelectSticker = {
                        selectedStickerId = it
                        selectedTextId = null
                    },
                    onMoveText = { id, nx, ny ->
                        val idx = textOverlays.indexOfFirst { it.id == id }
                        if (idx >= 0) textOverlays[idx] = textOverlays[idx].copy(normX = nx, normY = ny)
                    },
                    onMoveSticker = { id, nx, ny ->
                        val idx = stickerOverlays.indexOfFirst { it.id == id }
                        if (idx >= 0) stickerOverlays[idx] = stickerOverlays[idx].copy(normX = nx, normY = ny)
                    },
                    onDoubleTapText = { item ->
                        editingTextDialogItem = item
                        showTextDialog = true
                    }
                )

                // Interactive Crop Frame on Video
                if (activeTool == VideoStudioTool.CROP) {
                    InteractiveCropFrameOverlay(
                        cropRect = cropRect,
                        stageW = stageW,
                        stageH = stageH,
                        palette = palette,
                        onCropRectChange = { cropRect = it }
                    )
                }

                // Export processing HUD
                if (isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xB8080B14)),
                        contentAlignment = Alignment.Center
                    ) {
                        FluxGlassCapsule(palette = palette, highlighted = true) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = palette.fluxMint,
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Обработка видео...",
                                    fontFamily = RubikFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Floating selection bar for selected Text or Sticker
            val activeTextItem = textOverlays.firstOrNull { it.id == selectedTextId }
            val activeStickerItem = stickerOverlays.firstOrNull { it.id == selectedStickerId }
            if (activeTextItem != null) {
                FluxOverlaySelectionBar(
                    title = "Текст",
                    scale = activeTextItem.scale,
                    palette = palette,
                    onScaleDown = {
                        val idx = textOverlays.indexOfFirst { it.id == activeTextItem.id }
                        if (idx >= 0) textOverlays[idx] = textOverlays[idx].copy(scale = (activeTextItem.scale - 0.15f).coerceAtLeast(0.55f))
                    },
                    onScaleUp = {
                        val idx = textOverlays.indexOfFirst { it.id == activeTextItem.id }
                        if (idx >= 0) textOverlays[idx] = textOverlays[idx].copy(scale = (activeTextItem.scale + 0.15f).coerceAtMost(2.4f))
                    },
                    onEdit = {
                        editingTextDialogItem = activeTextItem
                        showTextDialog = true
                    },
                    onDelete = {
                        textOverlays.removeAll { it.id == activeTextItem.id }
                        selectedTextId = null
                    },
                    onDone = { selectedTextId = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            } else if (activeStickerItem != null) {
                FluxOverlaySelectionBar(
                    title = if (activeStickerItem.isBadge) "Бейдж" else "Стикер",
                    scale = activeStickerItem.scale,
                    palette = palette,
                    onScaleDown = {
                        val idx = stickerOverlays.indexOfFirst { it.id == activeStickerItem.id }
                        if (idx >= 0) stickerOverlays[idx] = stickerOverlays[idx].copy(scale = (activeStickerItem.scale - 0.15f).coerceAtLeast(0.55f))
                    },
                    onScaleUp = {
                        val idx = stickerOverlays.indexOfFirst { it.id == activeStickerItem.id }
                        if (idx >= 0) stickerOverlays[idx] = stickerOverlays[idx].copy(scale = (activeStickerItem.scale + 0.15f).coerceAtMost(2.6f))
                    },
                    onDelete = {
                        stickerOverlays.removeAll { it.id == activeStickerItem.id }
                        selectedStickerId = null
                    },
                    onDone = { selectedStickerId = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            }
        }

        // Brand-New Flux Expressive Video Studio Bottom Dock
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            color = palette.dockSurface,
            border = BorderStroke(1.dp, palette.hairline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.fluxMint.copy(alpha = 0.7f), palette.fluxLavender.copy(alpha = 0.8f))
                            )
                        )
                )

                AnimatedContent(
                    targetState = activeTool,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "video_tool_tray"
                ) { tool ->
                    when (tool) {
                        VideoStudioTool.TRIM -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${formatStudioTime(trimStartMs)} — ${formatStudioTime(trimEndMs)}",
                                        fontFamily = RubikFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = palette.fluxMint
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val presets = listOf(15_000L to "15с", 30_000L to "30с", 60_000L to "60с", durationMs to "Всё")
                                        items(presets) { (lenMs, label) ->
                                            if (lenMs <= durationMs || label == "Всё") {
                                                FluxStudioPillChip(
                                                    label = label,
                                                    selected = abs((trimEndMs - trimStartMs) - min(lenMs, durationMs)) < 500L,
                                                    palette = palette,
                                                    onClick = {
                                                        trimStartMs = 0L
                                                        trimEndMs = min(lenMs, durationMs)
                                                        exoPlayer.seekTo(0L)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                FluxVideoFilmstripTrimmer(
                                    frames = filmstripFrames,
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    durationMs = durationMs,
                                    palette = palette,
                                    onRangeChange = { s, e ->
                                        trimStartMs = s
                                        trimEndMs = e
                                    }
                                )
                            }
                        }

                        VideoStudioTool.SPEED -> {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(VideoSpeedPreset.entries) { preset ->
                                    FluxStudioPillChip(
                                        label = preset.label,
                                        selected = selectedSpeed == preset,
                                        palette = palette,
                                        onClick = { selectedSpeed = preset }
                                    )
                                }
                            }
                        }

                        VideoStudioTool.FILTER -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                FluxFilterCarousel(
                                    selectedFilter = selectedFilter,
                                    previewThumbnail = coverThumb,
                                    palette = palette,
                                    onSelect = { selectedFilter = it }
                                )
                                FluxStudioSliderRow(
                                    label = "Яркость",
                                    value = brightness,
                                    valueRange = -0.4f..0.4f,
                                    formattedValue = "${(brightness * 100).roundToInt()}",
                                    isModified = abs(brightness) > 0.02f,
                                    palette = palette,
                                    onValueChange = { brightness = it },
                                    onReset = { brightness = 0f }
                                )
                            }
                        }

                        VideoStudioTool.CROP -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(CropAspectPreset.entries) { aspect ->
                                        FluxStudioPillChip(
                                            label = aspect.label,
                                            selected = selectedAspect == aspect,
                                            palette = palette,
                                            onClick = {
                                                selectedAspect = aspect
                                                cropRect = computeCenteredAspectCrop(videoWidth, videoHeight, aspect.ratio)
                                            }
                                        )
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        FluxStudioPillChip(
                                            label = "Поворот 90°",
                                            selected = rotationDegrees != 0,
                                            icon = Icons.Rounded.RotateRight,
                                            palette = palette,
                                            onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }
                                        )
                                    }
                                    item {
                                        FluxStudioPillChip(
                                            label = "Зеркало ↔",
                                            selected = flipHorizontal,
                                            icon = Icons.Rounded.Flip,
                                            palette = palette,
                                            onClick = { flipHorizontal = !flipHorizontal }
                                        )
                                    }
                                }
                            }
                        }

                        VideoStudioTool.TEXT -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FluxStudioPillChip(
                                    label = "Добавить текст",
                                    selected = true,
                                    icon = Icons.Rounded.Add,
                                    palette = palette,
                                    onClick = {
                                        editingTextDialogItem = null
                                        showTextDialog = true
                                    }
                                )
                                Text(
                                    text = "Текст вшивается прямо в видео при экспорте",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        VideoStudioTool.STICKER -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(storyBadges) { (emoji, label) ->
                                        FluxStudioPillChip(
                                            label = "$emoji $label",
                                            selected = false,
                                            palette = palette,
                                            onClick = {
                                                val added = StickerOverlayItem(
                                                    emoji = emoji,
                                                    label = label,
                                                    isBadge = true,
                                                    badgeColor = palette.cardSurfaceElevated.copy(alpha = 0.92f),
                                                    normX = 0.5f,
                                                    normY = 0.42f + (stickerOverlays.size % 3) * 0.08f
                                                )
                                                stickerOverlays.add(added)
                                                selectedStickerId = added.id
                                            }
                                        )
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(EDITOR_QUICK_EMOJIS) { emoji ->
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(palette.cardSurface)
                                                .border(1.dp, palette.hairline, RoundedCornerShape(14.dp))
                                                .clickable {
                                                    val added = StickerOverlayItem(
                                                        emoji = emoji,
                                                        normX = 0.5f,
                                                        normY = 0.46f
                                                    )
                                                    stickerOverlays.add(added)
                                                    selectedStickerId = added.id
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = emoji, fontSize = 23.sp)
                                        }
                                    }
                                }
                            }
                        }

                        VideoStudioTool.QUALITY -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(VideoQualityPreset.entries) { quality ->
                                        FluxStudioPillChip(
                                            label = quality.label,
                                            selected = selectedQuality == quality,
                                            palette = palette,
                                            onClick = { selectedQuality = quality }
                                        )
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        FluxStudioPillChip(
                                            label = if (muteAudio) "Без звука" else "Со звуком",
                                            selected = muteAudio,
                                            icon = if (muteAudio) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                            palette = palette,
                                            onClick = { muteAudio = !muteAudio }
                                        )
                                    }
                                    if (!isStoryMode) {
                                        item {
                                            FluxStudioPillChip(
                                                label = "Видеокружок",
                                                selected = asVideoNote,
                                                icon = Icons.Rounded.RadioButtonChecked,
                                                palette = palette,
                                                onClick = { asVideoNote = !asVideoNote }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Video Studio Mode Dock
                FluxStudioModeDock(
                    tabs = VideoStudioTool.entries,
                    activeTab = activeTool,
                    labelOf = { it.label },
                    iconOf = { it.icon },
                    hasEditsOf = { tool ->
                        when (tool) {
                            VideoStudioTool.TRIM -> trimStartMs > 200L || trimEndMs < durationMs - 200L
                            VideoStudioTool.SPEED -> selectedSpeed != VideoSpeedPreset.NORMAL
                            VideoStudioTool.FILTER -> selectedFilter != MediaFilterPreset.ORIGINAL || abs(brightness) > 0.02f
                            VideoStudioTool.CROP -> !cropRect.isFullFrame || rotationDegrees != 0 || flipHorizontal
                            VideoStudioTool.TEXT -> textOverlays.isNotEmpty()
                            VideoStudioTool.STICKER -> stickerOverlays.isNotEmpty()
                            VideoStudioTool.QUALITY -> selectedQuality != VideoQualityPreset.ORIGINAL || muteAudio || asVideoNote
                        }
                    },
                    palette = palette,
                    onSelect = { activeTool = it }
                )

                // Signature Flux Composer Footer
                FluxStudioComposerFooter(
                    caption = caption,
                    onCaptionChange = { caption = it },
                    placeholder = if (isStoryMode) "Подпись к истории..." else "Добавить подпись...",
                    isStoryMode = isStoryMode,
                    hasSpoiler = hasSpoiler,
                    onToggleSpoiler = { hasSpoiler = !hasSpoiler },
                    isProcessing = isProcessing,
                    primaryButtonLabel = if (isStoryMode) "Опубликовать" else "Отправить",
                    palette = palette,
                    onSubmit = { submitVideo() }
                )
            }
        }
    }

    if (showTextDialog) {
        FluxRichTextOverlayDialog(
            initialItem = editingTextDialogItem,
            palette = palette,
            onDismiss = { showTextDialog = false },
            onConfirm = { newText, newColor, newStyle, newFont ->
                val existing = editingTextDialogItem
                if (existing != null) {
                    val idx = textOverlays.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) {
                        textOverlays[idx] = existing.copy(
                            text = newText,
                            color = newColor,
                            style = newStyle,
                            font = newFont
                        )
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
}

// ============================================================================
// BITMAP DECODING HELPERS
// ============================================================================

private fun decodeSampledBitmap(path: String, maxDim: Int): Bitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
        sample *= 2
    }
    return runCatching {
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

private fun createCenterThumb(src: Bitmap, targetSize: Int): Bitmap {
    val minSide = min(src.width, src.height).coerceAtLeast(1)
    val startX = ((src.width - minSide) / 2).coerceAtLeast(0)
    val startY = ((src.height - minSide) / 2).coerceAtLeast(0)
    val square = Bitmap.createBitmap(src, startX, startY, minSide, minSide)
    return if (minSide > targetSize) {
        val scaled = Bitmap.createScaledBitmap(square, targetSize, targetSize, true)
        if (scaled != square && square != src) square.recycle()
        scaled
    } else {
        square
    }
}
