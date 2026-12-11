package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

private val VOLATILE_CDN_QUERY_KEYS = setOf(
    "sig", "sign", "signature", "t", "ts", "time", "expires", "exp",
    "token", "auth", "enc", "nonce", "_", "w", "h", "size"
)

/**
 * Produces a stable Coil cache key for MAX CDN URLs whose signature/expiry query params rotate
 * across sync polls, while preserving identifying query params (e.g. `r=`, `photoId=`, `id=`).
 */
fun fluxCanonicalImageCacheKey(source: Any, sizeTag: String = ""): String {
    val raw = when (source) {
        is File -> "file:${source.absolutePath}"
        else -> source.toString().trim()
    }
    val canonical = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
        val base = raw.substringBefore("#").substringBefore("?")
        val query = raw.substringBefore("#").substringAfter("?", "")
        if (query.isBlank()) {
            base
        } else {
            val kept = query.split("&")
                .filter { it.isNotBlank() }
                .filter { param ->
                    val key = param.substringBefore("=").lowercase()
                    key !in VOLATILE_CDN_QUERY_KEYS
                }
                .sorted()
            if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
        }
    } else {
        raw
    }
    return if (sizeTag.isBlank()) canonical else "$canonical#$sizeTag"
}

/**
 * Fullscreen photo gallery viewer with smooth pinch-to-zoom (1x–5x), double-tap zoom,
 * bounded panning, swipe between photos, drag-down-to-dismiss, and gallery save.
 */
@Composable
fun FluxZoomablePhotoViewerDialog(
    photoSources: List<String>,
    initialIndex: Int = 0,
    title: String = "",
    closeContentDescription: String = "Закрыть",
    onDismiss: () -> Unit,
    onSavePhoto: (suspend (String) -> Unit)? = null
) {
    val cleanSources = remember(photoSources) { photoSources.filter { it.isNotBlank() } }
    if (cleanSources.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val safeInitial = initialIndex.coerceIn(0, cleanSources.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { cleanSources.size })
    val scope = rememberCoroutineScope()
    var showChrome by remember { mutableStateOf(true) }
    var currentPageScale by remember { mutableFloatStateOf(1f) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var resetZoomSignal by remember { mutableStateOf(0) }

    LaunchedEffect(pagerState.currentPage) {
        currentPageScale = 1f
        dismissDragY = 0f
    }

    val bgAlpha = (1f - (abs(dismissDragY) / 520f)).coerceIn(0.35f, 0.96f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = bgAlpha))
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentPageScale <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val src = cleanSources[page]
                ZoomablePhotoPage(
                    source = src,
                    contentDescription = title.ifBlank { "Фото" },
                    isActivePage = pagerState.currentPage == page,
                    resetSignal = if (pagerState.currentPage == page) resetZoomSignal else 0,
                    onScaleChanged = { newScale ->
                        if (pagerState.currentPage == page) {
                            currentPageScale = newScale
                        }
                    },
                    onVerticalDragDismissDelta = { dy ->
                        if (pagerState.currentPage == page) {
                            dismissDragY = dy
                        }
                    },
                    onVerticalDragDismissRelease = { finalDy ->
                        if (abs(finalDy) > 180f) {
                            onDismiss()
                        } else {
                            dismissDragY = 0f
                        }
                    },
                    onSingleTap = { showChrome = !showChrome }
                )
            }

            // Sleek translucent top HUD
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.56f))
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                        if (title.isNotBlank()) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (cleanSources.size > 1) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${cleanSources.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                    }

                    if (currentPageScale > 1.05f) {
                        Surface(
                            onClick = { resetZoomSignal++ },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.testTag("photo_viewer_reset_zoom")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomOutMap,
                                    contentDescription = "Сбросить масштаб",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${"%.1f".format(currentPageScale)}×",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (onSavePhoto != null) {
                        IconButton(
                            onClick = {
                                val currentSrc = cleanSources.getOrNull(pagerState.currentPage).orEmpty()
                                if (currentSrc.isNotBlank()) {
                                    scope.launch { onSavePhoto(currentSrc) }
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("photo_preview_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Сохранить фото",
                                tint = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("photo_preview_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = closeContentDescription,
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom page indicator dots when viewing multiple photos
            if (cleanSources.size > 1 && cleanSources.size <= 12) {
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.50f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(cleanSources.size) { i ->
                            val selected = i == pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.42f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhotoPage(
    source: String,
    contentDescription: String,
    isActivePage: Boolean,
    resetSignal: Int,
    onScaleChanged: (Float) -> Unit,
    onVerticalDragDismissDelta: (Float) -> Unit,
    onVerticalDragDismissRelease: (Float) -> Unit,
    onSingleTap: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val model: Any = remember(source) {
        if (source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true)) {
            source
        } else {
            File(source)
        }
    }
    val stableKey = remember(model) { fluxCanonicalImageCacheKey(model, "full") }
    val thumbCacheKey = remember(model) { fluxCanonicalImageCacheKey(model, "chat720") }
    val imageRequest = remember(stableKey) {
        ImageRequest.Builder(context)
            .data(model)
            .size(Size.ORIGINAL)
            .memoryCacheKey(stableKey)
            .diskCacheKey(fluxCanonicalImageCacheKey(model))
            .placeholderMemoryCacheKey(MemoryCache.Key(thumbCacheKey))
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = imageRequest)

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val scaleAnim = remember(source) { Animatable(1f) }
    val offsetXAnim = remember(source) { Animatable(0f) }
    val offsetYAnim = remember(source) { Animatable(0f) }
    var verticalDismissOffset by remember(source) { mutableFloatStateOf(0f) }

    fun clampOffset(rawX: Float, rawY: Float, s: Float): Offset {
        if (s <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = ((containerSize.width * (s - 1f)) / 2f).coerceAtLeast(0f)
        val maxY = ((containerSize.height * (s - 1f)) / 2f).coerceAtLeast(0f)
        return Offset(rawX.coerceIn(-maxX, maxX), rawY.coerceIn(-maxY, maxY))
    }

    LaunchedEffect(isActivePage, resetSignal) {
        if (!isActivePage || resetSignal > 0) {
            verticalDismissOffset = 0f
            launch { scaleAnim.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
            launch { offsetXAnim.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
            launch { offsetYAnim.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
            onScaleChanged(1f)
            onVerticalDragDismissDelta(0f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(source) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tapOffset ->
                        scope.launch {
                            val currentScale = scaleAnim.value
                            if (currentScale > 1.08f) {
                                launch { scaleAnim.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
                                launch { offsetXAnim.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
                                launch { offsetYAnim.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
                                onScaleChanged(1f)
                            } else {
                                val targetScale = 2.6f
                                val centerX = containerSize.width / 2f
                                val centerY = containerSize.height / 2f
                                val rawTargetX = (centerX - tapOffset.x) * (targetScale - 1f)
                                val rawTargetY = (centerY - tapOffset.y) * (targetScale - 1f)
                                val clamped = clampOffset(rawTargetX, rawTargetY, targetScale)
                                launch { scaleAnim.animateTo(targetScale, tween(240, easing = FastOutSlowInEasing)) }
                                launch { offsetXAnim.animateTo(clamped.x, tween(240, easing = FastOutSlowInEasing)) }
                                launch { offsetYAnim.animateTo(clamped.y, tween(240, easing = FastOutSlowInEasing)) }
                                onScaleChanged(targetScale)
                            }
                        }
                    }
                )
            }
            .pointerInput(source) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var verticalDragLocked = false
                    var horizontalPassThrough = false
                    var dragYAccum = 0f

                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2 || scaleAnim.value > 1.02f) {
                            verticalDragLocked = false
                            horizontalPassThrough = false
                            val prevScale = scaleAnim.value
                            val nextScale = (prevScale * zoomChange).coerceIn(1f, 5f)
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val centerX = containerSize.width / 2f
                            val centerY = containerSize.height / 2f
                            val scaleRatio = if (prevScale > 0f) nextScale / prevScale else 1f
                            val nextRawX = if (pressedCount >= 2 && zoomChange != 1f) {
                                (offsetXAnim.value + (centerX - centroid.x) * (scaleRatio - 1f)) + panChange.x
                            } else {
                                offsetXAnim.value + panChange.x
                            }
                            val nextRawY = if (pressedCount >= 2 && zoomChange != 1f) {
                                (offsetYAnim.value + (centerY - centroid.y) * (scaleRatio - 1f)) + panChange.y
                            } else {
                                offsetYAnim.value + panChange.y
                            }
                            val clamped = clampOffset(nextRawX, nextRawY, nextScale)
                            scope.launch {
                                scaleAnim.snapTo(nextScale)
                                offsetXAnim.snapTo(clamped.x)
                                offsetYAnim.snapTo(clamped.y)
                            }
                            onScaleChanged(nextScale)
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        } else if (pressedCount == 1 && panChange != Offset.Zero) {
                            if (!verticalDragLocked && !horizontalPassThrough) {
                                if (abs(panChange.y) > abs(panChange.x) * 1.35f && abs(panChange.y) > 4f) {
                                    verticalDragLocked = true
                                } else if (abs(panChange.x) > abs(panChange.y) && abs(panChange.x) > 4f) {
                                    horizontalPassThrough = true
                                }
                            }
                            if (verticalDragLocked) {
                                dragYAccum += panChange.y
                                verticalDismissOffset = dragYAccum
                                onVerticalDragDismissDelta(dragYAccum)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (verticalDragLocked) {
                        val finalDy = verticalDismissOffset
                        verticalDismissOffset = 0f
                        onVerticalDragDismissRelease(finalDy)
                    } else if (scaleAnim.value < 1.03f) {
                        scope.launch {
                            launch { scaleAnim.animateTo(1f, tween(160)) }
                            launch { offsetXAnim.animateTo(0f, tween(160)) }
                            launch { offsetYAnim.animateTo(0f, tween(160)) }
                        }
                        onScaleChanged(1f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = scaleAnim.value
                    scaleX = s
                    scaleY = s
                    translationX = offsetXAnim.value
                    translationY = offsetYAnim.value + verticalDismissOffset
                }
        )
        if (painter.state is AsyncImagePainter.State.Loading) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}
