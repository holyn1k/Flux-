package com.example.ui.screens

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.data.StoryContentUi
import com.example.data.StoryStatsUi
import com.example.data.StoryStatusUi
import com.example.localization.FluxStrings
import com.example.ui.components.AppleEmojiText
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exact 1-to-1 StoryViewerScreen.kt + StoryStatisticsSheet.kt:
 * - 9:16 rounded card (16.dp corners) over dark backdrop with vertical drag-down dismiss
 * - Top gradient scrim (0.84 -> 0.68 -> 0) + 4.dp pill progress bars + 60.dp header with 36.dp avatar
 * - Dark translucent circular menu & close buttons
 * - Bottom bar: pill Reply field + Heart/Send toggle (others) OR 2 secondaryContainer pill Stats cards (own)
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FluxNewStoryViewerDialog(
    story: StoryStatusUi,
    storyIndex: Int,
    totalStories: Int,
    isOwnStory: Boolean,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onPrev: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onOpenChat: () -> Unit,
    onReact: ((String) -> Unit)?,
    onFetchStats: (suspend () -> StoryStatsUi)?,
    onEditCaption: (suspend (String) -> Boolean)?,
    onDelete: (() -> Unit)?,
    onSaveToGallery: (suspend (String, Boolean) -> Boolean)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val isVideo = story.content is StoryContentUi.Video
    val mediaSrc = remember(story.storyId, story.content) {
        when (val content = story.content) {
            is StoryContentUi.Photo -> content.localPath?.takeIf { File(it).exists() } ?: content.remoteUrl
            is StoryContentUi.Video -> content.localPath?.takeIf { File(it).exists() } ?: content.remoteUrl
        }
    }

    var videoDurationMs by remember(story.storyId) { mutableLongStateOf(15_000L) }
    val durationMs = if (isVideo) videoDurationMs.toInt().coerceIn(4_000, 60_000) else 6_500
    val progress = remember(story.storyId) { Animatable(0f) }

    var showStatsSheet by remember(story.storyId) { mutableStateOf(false) }
    var statsInitialTab by remember(story.storyId) { mutableIntStateOf(0) }
    var showEditDialog by remember(story.storyId) { mutableStateOf(false) }
    var showMenu by remember(story.storyId) { mutableStateOf(false) }
    var isHolding by remember(story.storyId) { mutableStateOf(false) }
    var isMediaReady by remember(story.storyId, mediaSrc) { mutableStateOf(false) }
    var mediaError by remember(story.storyId, mediaSrc) { mutableStateOf(false) }
    var reloadNonce by remember(story.storyId) { mutableIntStateOf(0) }
    var isMuted by remember { mutableStateOf(false) }
    var emptySrcTimedOut by remember(story.storyId, mediaSrc) { mutableStateOf(false) }
    var replyText by remember(story.storyId) { mutableStateOf("") }
    var liked by remember(story.storyId, story.myReaction) {
        mutableStateOf(story.myReaction.isNotBlank())
    }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    var liveStats by remember(story.storyId) {
        mutableStateOf<StoryStatsUi?>(
            if (story.viewsCount > 0 || story.reactionsCount > 0) {
                StoryStatsUi(story.storyId, story.viewsCount, story.reactionsCount, emptyList())
            } else null
        )
    }

    LaunchedEffect(story.storyId, isOwnStory) {
        if (isOwnStory && onFetchStats != null) {
            runCatching { onFetchStats() }.getOrNull()?.let { liveStats = it }
        }
    }

    LaunchedEffect(story.storyId, mediaSrc) {
        emptySrcTimedOut = false
        if (mediaSrc.isNullOrBlank()) {
            delay(5_000L)
            emptySrcTimedOut = true
        }
    }

    val paused = showStatsSheet || showEditDialog || showMenu || isHolding || replyText.isNotEmpty() || !isMediaReady || mediaError

    LaunchedEffect(story.storyId, paused, durationMs) {
        if (paused) return@LaunchedEffect
        val remaining = ((1f - progress.value).coerceIn(0f, 1f) * durationMs).toInt().coerceAtLeast(150)
        progress.animateTo(1f, animationSpec = tween(durationMillis = remaining, easing = LinearEasing))
        if (onNext != null) onNext() else onDismiss()
    }

    val dragFraction = (dragOffsetY / 420f).coerceIn(0f, 1f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = (1f - dragFraction * 0.6f).coerceIn(0.3f, 1f)))
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY > 180f) onDismiss() else dragOffsetY = 0f
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 9:16 Rounded Media Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .graphicsLayer {
                        translationY = dragOffsetY
                        val s = 1f - dragFraction * 0.12f
                        scaleX = s
                        scaleY = s
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E1015)),
                contentAlignment = Alignment.Center
            ) {
                // Media Content
                when (story.content) {
                    is StoryContentUi.Photo -> {
                        if (!mediaSrc.isNullOrBlank()) {
                            val req = remember(mediaSrc, reloadNonce) {
                                ImageRequest.Builder(context)
                                    .data(if (mediaSrc.startsWith("http")) mediaSrc else File(mediaSrc))
                                    .crossfade(true)
                                    .setParameter("story_retry", reloadNonce)
                                    .build()
                            }
                            val painter = rememberAsyncImagePainter(model = req)
                            LaunchedEffect(painter.state) {
                                when (painter.state) {
                                    is AsyncImagePainter.State.Success -> { isMediaReady = true; mediaError = false }
                                    is AsyncImagePainter.State.Error -> { isMediaReady = false; mediaError = true }
                                    else -> { isMediaReady = false; mediaError = false }
                                }
                            }
                            Image(
                                painter = painter,
                                contentDescription = story.senderName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    is StoryContentUi.Video -> {
                        if (!mediaSrc.isNullOrBlank()) {
                            val uri = remember(mediaSrc) {
                                if (mediaSrc.startsWith("http") || mediaSrc.startsWith("content://") || mediaSrc.startsWith("file://")) {
                                    Uri.parse(mediaSrc)
                                } else Uri.fromFile(File(mediaSrc))
                            }
                            val exoPlayer = remember(story.storyId, mediaSrc, reloadNonce) {
                                ExoPlayer.Builder(context).build().apply {
                                    repeatMode = Player.REPEAT_MODE_ONE
                                    setMediaItem(MediaItem.fromUri(uri))
                                    prepare()
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlaybackStateChanged(state: Int) {
                                        if (state == Player.STATE_READY) {
                                            val dur = exoPlayer.duration
                                            if (dur in 2_000L..120_000L) videoDurationMs = dur.coerceIn(4_000L, 60_000L)
                                            isMediaReady = true
                                            mediaError = false
                                        } else if (state == Player.STATE_BUFFERING) {
                                            isMediaReady = false
                                        }
                                    }
                                    override fun onPlayerError(error: PlaybackException) {
                                        isMediaReady = false
                                        mediaError = true
                                    }
                                }
                                exoPlayer.addListener(listener)
                                onDispose {
                                    exoPlayer.removeListener(listener)
                                    exoPlayer.release()
                                }
                            }
                            LaunchedEffect(exoPlayer, paused, isMuted) {
                                exoPlayer.volume = if (isMuted) 0f else 1f
                                exoPlayer.playWhenReady = !paused
                            }
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                                        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                        player = exoPlayer
                                    }
                                },
                                update = { if (it.player !== exoPlayer) it.player = exoPlayer },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                if ((mediaSrc.isNullOrBlank() && !emptySrcTimedOut) || (!mediaSrc.isNullOrBlank() && !isMediaReady && !mediaError)) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(38.dp))
                }

                // Tap left/right + hold-to-pause gesture overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(story.storyId, onPrev, onNext) {
                            detectTapGestures(
                                onPress = {
                                    isHolding = true
                                    try { tryAwaitRelease() } finally { isHolding = false }
                                },
                                onTap = { offset ->
                                    if (offset.x < size.width * 0.35f) onPrev?.invoke()
                                    else if (onNext != null) onNext() else onDismiss()
                                }
                            )
                        }
                )

                if (mediaError || (mediaSrc.isNullOrBlank() && emptySrcTimedOut)) {
                    Column(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isVideo) "Не удалось загрузить видео истории" else "Не удалось загрузить фото истории",
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { mediaError = false; isMediaReady = false; reloadNonce++ },
                            modifier = Modifier.testTag("story_media_retry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Повторить")
                        }
                    }
                }

                // Top Gradient Header + 4.dp pill progress bars
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.84f),
                                0.55f to Color.Black.copy(alpha = 0.55f),
                                1f to Color.Transparent
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 4.dp pill progress segments
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val count = totalStories.coerceIn(1, 14)
                        repeat(count) { idx ->
                            val frac = when {
                                idx < storyIndex -> 1f
                                idx == storyIndex -> progress.value
                                else -> 0f
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.35f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(frac.coerceIn(0f, 1f))
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }

                    // 60.dp Header with 36.dp Avatar, Name + Age, dark translucent menu & close buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = story.senderChatId != 0L, onClick = onOpenChat),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FluxAvatar(title = story.senderName, localPath = story.senderAvatarPath, size = 36.dp)
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    AppleEmojiText(
                                        text = story.senderName,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FluxBadge(userId = story.senderChatId.takeIf { it != 0L }, displayName = story.senderName, size = 16.dp)
                                }
                                Text(
                                    text = formatStoryTimestamp(story.date.toLong()),
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (isVideo) {
                            IconButton(
                                onClick = { isMuted = !isMuted },
                                modifier = Modifier.testTag("story_mute_toggle_button")
                            ) {
                                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.42f), modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Звук",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.42f), modifier = Modifier.size(36.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Меню", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                if (!mediaSrc.isNullOrBlank() && onSaveToGallery != null) {
                                    DropdownMenuItem(
                                        text = { Text("Сохранить в галерею") },
                                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            scope.launch {
                                                val ok = onSaveToGallery(mediaSrc, isVideo)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    if (ok) "История сохранена в галерею" else "Не удалось сохранить",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                                if (isOwnStory && onEditCaption != null) {
                                    DropdownMenuItem(
                                        text = { Text("Изменить подпись") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        onClick = { showMenu = false; showEditDialog = true }
                                    )
                                }
                                if (onDelete != null) {
                                    DropdownMenuItem(
                                        text = { Text("Удалить историю", color = cs.error) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = cs.error) },
                                        onClick = { showMenu = false; onDelete() }
                                    )
                                }
                                if (!isOwnStory && story.senderChatId != 0L) {
                                    DropdownMenuItem(
                                        text = { Text("Открыть чат") },
                                        onClick = { showMenu = false; onOpenChat() }
                                    )
                                }
                            }
                        }

                        IconButton(onClick = onDismiss) {
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.42f), modifier = Modifier.size(36.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Bottom Caption over media
                if (story.caption.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AppleEmojiText(
                            text = story.caption,
                            color = Color.White,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Bottom Bar below 9:16 card (StoryStatsBar for own stories OR Reply Pill + Heart for others)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1015))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (isOwnStory) {
                    val viewsCount = maxOf(story.viewsCount, liveStats?.viewsCount ?: 0)
                    val reactsCount = maxOf(story.reactionsCount, liveStats?.reactionsCount ?: 0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { statsInitialTab = 0; showStatsSheet = true },
                            shape = MaterialTheme.shapes.large,
                            color = cs.secondaryContainer.copy(alpha = 0.24f),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("story_views_stats_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Просмотры · $viewsCount", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            }
                        }

                        Surface(
                            onClick = { statsInitialTab = 1; showStatsSheet = true },
                            shape = MaterialTheme.shapes.large,
                            color = cs.secondaryContainer.copy(alpha = 0.24f),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("story_reactions_stats_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFF4D67), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Реакции · $reactsCount", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.1f))
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (replyText.isEmpty()) {
                                Text("Ответить…", color = Color.White.copy(alpha = 0.55f), fontSize = 15.sp)
                            }
                            BasicTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                                cursorBrush = SolidColor(cs.primary),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (replyText.isNotBlank()) {
                            Surface(
                                onClick = {
                                    replyText = ""
                                    onOpenChat()
                                },
                                shape = CircleShape,
                                color = cs.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Ответить", tint = cs.onPrimary, modifier = Modifier.size(20.dp))
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    val nextLiked = !liked
                                    liked = nextLiked
                                    onReact?.invoke(if (nextLiked) "❤️" else "")
                                },
                                shape = CircleShape,
                                color = if (liked) Color(0x38FF4D67) else Color.White.copy(alpha = 0.1f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (liked) "Убрать лайк" else "Нравится",
                                        tint = if (liked) Color(0xFFFF4D67) else Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStatsSheet && onFetchStats != null) {
        FluxNewStoryStatisticsSheet(
            initialTab = statsInitialTab,
            initialStats = liveStats,
            onFetchStats = onFetchStats,
            onDismiss = { showStatsSheet = false }
        )
    }

    if (showEditDialog && onEditCaption != null) {
        EditStoryCaptionDialog(
            initialCaption = story.caption,
            onDismiss = { showEditDialog = false },
            onSave = { newCap ->
                val ok = onEditCaption(newCap)
                if (ok) showEditDialog = false
                ok
            }
        )
    }
}

/**
 * Exact 1-to-1 StoryStatisticsSheet.kt with SingleChoiceSegmentedButtonRow ("Просмотры · N" / "Реакции · M").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FluxNewStoryStatisticsSheet(
    initialTab: Int,
    initialStats: StoryStatsUi?,
    onFetchStats: suspend () -> StoryStatsUi,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var stats by remember(initialStats) { mutableStateOf(initialStats) }
    var loading by remember { mutableStateOf(stats == null) }

    LaunchedEffect(Unit) {
        loading = true
        runCatching { onFetchStats() }.getOrNull()?.let { stats = it }
        loading = false
    }

    val viewers = stats?.viewers.orEmpty()
    val reactedViewers = remember(viewers) { viewers.filter { it.reactionEmoji.isNotBlank() } }
    val viewsCount = stats?.viewsCount ?: viewers.size
    val reactsCount = stats?.reactionsCount ?: reactedViewers.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = cs.surfaceContainerHigh,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp, max = 520.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    label = { Text("Просмотры · $viewsCount", maxLines = 1) }
                )
                SegmentedButton(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    label = { Text("Реакции · $reactsCount", maxLines = 1) }
                )
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else {
                val list = if (tab == 0) viewers else reactedViewers
                if (list.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (tab == 0) "Пока нет просмотров" else "Пока нет реакций",
                            color = cs.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(list, key = { it.userId }) { viewer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FluxAvatar(title = viewer.displayName, localPath = viewer.avatarPath, size = 40.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = viewer.displayName,
                                        fontWeight = FontWeight.Medium,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (viewer.viewedAtSec > 0L) {
                                        Text(
                                            text = formatStoryTimestamp(viewer.viewedAtSec),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.onSurfaceVariant
                                        )
                                    }
                                }
                                if (viewer.reactionEmoji.isNotBlank()) {
                                    Text(text = viewer.reactionEmoji, fontSize = 20.sp)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

private fun formatStoryTimestamp(epochRaw: Long): String {
    if (epochRaw <= 0L) return ""
    val millis = if (epochRaw > 10_000_000_000L) epochRaw else epochRaw * 1000L
    val diffSec = ((System.currentTimeMillis() - millis) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "только что"
        diffSec < 3600L -> "${diffSec / 60L} мин назад"
        diffSec < 86400L -> "${diffSec / 3600L} ч назад"
        else -> SimpleDateFormat("dd.MM, HH:mm", Locale.getDefault()).format(Date(millis))
    }
}
