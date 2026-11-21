package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import coil.compose.rememberAsyncImagePainter
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.data.GifItemUi
import com.example.data.InlineButtonTypeKind
import com.example.data.InlineButtonUi
import com.example.data.MaxUiHelpers
import com.example.data.MessageMediaUi
import com.example.data.StickerFormatKind
import com.example.data.TextEntityKind
import com.example.data.TextEntityUi
import com.example.localization.FluxStrings
import com.example.ui.PlayingAudioUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream

private val FLUX_URL_REGEX = Regex("""(https?://[^\s]+|max://[^\s]+|flux://[^\s]+)""", RegexOption.IGNORE_CASE)

private fun isFluxInAppMaxLink(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("://max.ru/") ||
        lower.contains("://web.max.ru/") ||
        lower.startsWith("max://") ||
        lower.startsWith("flux://") ||
        lower == "https://max.ru" ||
        lower == "http://max.ru"
}

@Composable
fun RichFormattedMessageText(
    text: String,
    entities: List<TextEntityUi>,
    baseStyle: TextStyle,
    color: Color,
    linkColor: Color,
    strings: FluxStrings,
    onOpenInAppLink: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var spoilerRevealed by remember(text) { mutableStateOf(false) }

    val annotated = remember(text, entities, spoilerRevealed, color, linkColor) {
        buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = color), 0, text.length)
            entities.forEach { e ->
                val start = e.offset.coerceIn(0, text.length)
                val end = (e.offset + e.length).coerceIn(start, text.length)
                if (end <= start) return@forEach
                when (e.kind) {
                    TextEntityKind.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                    TextEntityKind.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                    TextEntityKind.STRIKETHROUGH -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, end)
                    TextEntityKind.UNDERLINE -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
                    TextEntityKind.CODE -> addStyle(
                        SpanStyle(fontFamily = FontFamily.Monospace, background = color.copy(alpha = 0.12f)),
                        start, end,
                    )
                    TextEntityKind.SPOILER -> if (!spoilerRevealed) {
                        addStyle(
                            SpanStyle(color = Color.Transparent, background = color.copy(alpha = 0.35f)),
                            start, end,
                        )
                        addStringAnnotation("SPOILER", "1", start, end)
                    } else {
                        addStyle(SpanStyle(background = color.copy(alpha = 0.10f)), start, end)
                    }
                    TextEntityKind.URL -> {
                        val targetUrl = e.url.ifBlank { text.substring(start, end) }
                        val finalUrl = if (targetUrl.startsWith("http") || targetUrl.startsWith("max://") || targetUrl.startsWith("flux://")) {
                            targetUrl
                        } else {
                            "https://$targetUrl"
                        }
                        addStyle(
                            SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                            start, end,
                        )
                        addStringAnnotation("URL", finalUrl, start, end)
                    }
                }
            }
            // Auto-link raw https://max.ru/... / max://... links even if server sent no URL entities
            FLUX_URL_REGEX.findAll(text).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                val url = match.value.trimEnd('.', ',', ')', ']', ';')
                val clippedEnd = (start + url.length).coerceAtMost(end)
                if (clippedEnd > start) {
                    addStyle(
                        SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                        start, clippedEnd
                    )
                    addStringAnnotation("URL", url, start, clippedEnd)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    ClickableText(
        text = annotated,
        style = baseStyle,
        modifier = modifier,
        onClick = { offset ->
            val sp = annotated.getStringAnnotations("SPOILER", offset, offset).firstOrNull()
            if (sp != null) {
                spoilerRevealed = !spoilerRevealed
                return@ClickableText
            }
            val urlAnn = annotated.getStringAnnotations("URL", offset, offset).firstOrNull()
            if (urlAnn != null) {
                val target = urlAnn.item
                if (onOpenInAppLink != null && isFluxInAppMaxLink(target)) {
                    onOpenInAppLink(target)
                } else {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                    }
                }
            }
        }
    )
}

@Composable
fun StickerBubbleView(
    sticker: MessageMediaUi.Sticker,
    size: Dp = 136.dp,
    onDownloadFile: (Int) -> Unit
) {
    val localPath = sticker.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val remoteUrl = sticker.remoteUrl?.takeIf { it.isNotBlank() }

    if (localPath == null && remoteUrl != null) {
        Image(
            painter = rememberAsyncImagePainter(model = remoteUrl),
            contentDescription = sticker.emoji.ifBlank { "Sticker" },
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
        )
        return
    }

    if (localPath == null) {
        Box(
            modifier = Modifier
                .size(size)
                .clickable { onDownloadFile(sticker.fileId) },
            contentAlignment = Alignment.Center
        ) {
            Text(text = sticker.emoji.ifBlank { "🙂" }, fontSize = 52.sp)
        }
        return
    }

    when (sticker.format) {
        StickerFormatKind.TGS -> {
            val lottieJson = remember(localPath) {
                runCatching {
                    GZIPInputStream(FileInputStream(localPath)).bufferedReader().use { it.readText() }
                }.getOrNull()
            }
            if (!lottieJson.isNullOrBlank()) {
                val composition by rememberLottieComposition(LottieCompositionSpec.JsonString(lottieJson))
                LottieAnimation(
                    composition = composition,
                    iterations = LottieConstants.IterateForever,
                    modifier = Modifier.size(size)
                )
            } else {
                Text(text = sticker.emoji.ifBlank { "✨" }, fontSize = 52.sp)
            }
        }
        StickerFormatKind.WEBM -> {
            InlineLoopingVideoBox(
                path = localPath,
                muted = true,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
        StickerFormatKind.WEBP -> {
            Image(
                painter = rememberAsyncImagePainter(File(localPath)),
                contentDescription = sticker.emoji,
                modifier = Modifier.size(size)
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoNoteBubble(
    videoNote: MessageMediaUi.VideoNote,
    strings: FluxStrings,
    onDownloadFile: (Int) -> Unit,
    onResolveUrl: (suspend () -> String?)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resolvedUrl by remember(videoNote.fileId, videoNote.remoteId) { mutableStateOf<String?>(null) }
    var resolving by remember(videoNote.fileId, videoNote.remoteId) { mutableStateOf(false) }
    val playableLocal = videoNote.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val playableRemote = videoNote.remoteUrl?.takeIf { it.isNotBlank() } ?: resolvedUrl
    val playableSource = playableLocal ?: playableRemote
    var playing by remember(videoNote.fileId, playableSource) { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(196.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable {
                    if (playableSource != null) {
                        playing = !playing
                    } else if (onResolveUrl != null && !resolving) {
                        resolving = true
                        scope.launch {
                            val fetched = runCatching { onResolveUrl() }.getOrNull()
                            resolving = false
                            if (!fetched.isNullOrBlank()) {
                                resolvedUrl = fetched
                                playing = true
                            } else {
                                onDownloadFile(videoNote.fileId)
                            }
                        }
                    } else {
                        onDownloadFile(videoNote.fileId)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (playing && playableSource != null) {
                val player = remember(playableSource) {
                    val uri = if (playableSource.startsWith("http", ignoreCase = true)) {
                        Uri.parse(playableSource)
                    } else {
                        Uri.fromFile(File(playableSource))
                    }
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(uri))
                        repeatMode = Player.REPEAT_MODE_ONE
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(player) {
                    onDispose { player.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val thumb = videoNote.thumbnailPath?.takeIf { it.isNotBlank() }
                val thumbModel: Any? = when {
                    thumb == null -> null
                    thumb.startsWith("http", ignoreCase = true) -> thumb
                    File(thumb).exists() -> File(thumb)
                    else -> null
                }
                if (thumbModel != null) {
                    Image(
                        painter = rememberAsyncImagePainter(model = thumbModel),
                        contentDescription = strings.videoNoteLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (resolving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (playableSource != null) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                                contentDescription = strings.videoNoteLabel,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "📹 ${MaxUiHelpers.formatDuration(videoNote.durationSec)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun InlineLoopingVideoBox(
    path: String,
    muted: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(path) {
        val uri = if (path.startsWith("http", ignoreCase = true)) {
            Uri.parse(path)
        } else {
            Uri.fromFile(File(path))
        }
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = if (muted) 0f else 1f
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = false
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        modifier = modifier
    )
}

@Composable
fun AudioTrackBubble(
    audio: MessageMediaUi.Audio,
    isPlaying: Boolean,
    strings: FluxStrings,
    onPlayClick: (String) -> Unit,
    onDownloadFile: (Int) -> Unit,
    onResolveUrl: (suspend () -> String?)? = null
) {
    val scope = rememberCoroutineScope()
    var resolvedUrl by remember(audio.fileId, audio.remoteId) { mutableStateOf<String?>(null) }
    var resolving by remember(audio.fileId, audio.remoteId) { mutableStateOf(false) }
    val playableSource = audio.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ?: audio.remoteUrl?.takeIf { it.isNotBlank() }
        ?: resolvedUrl

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (playableSource != null) {
                    onPlayClick(playableSource)
                } else if (onResolveUrl != null && !resolving) {
                    resolving = true
                    scope.launch {
                        val fetched = runCatching { onResolveUrl() }.getOrNull()
                        resolving = false
                        if (!fetched.isNullOrBlank()) {
                            resolvedUrl = fetched
                            onPlayClick(fetched)
                        } else {
                            onDownloadFile(audio.fileId)
                        }
                    }
                } else {
                    onDownloadFile(audio.fileId)
                }
            }
            .padding(vertical = 4.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (resolving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = when {
                            playableSource == null -> Icons.Rounded.Download
                            isPlaying -> Icons.Rounded.Pause
                            else -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = strings.audioLabel,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = audio.title.ifBlank { strings.audioLabel },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    if (audio.performer.isNotBlank()) append("${audio.performer} • ")
                    append(MaxUiHelpers.formatDuration(audio.durationSec))
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlobalAudioMiniPlayerBar(
    playingAudio: PlayingAudioUi,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playingAudio.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (playingAudio.performer.isNotBlank()) {
                    Text(
                        text = playingAudio.performer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (playingAudio.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause"
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Stop")
            }
        }
    }
}

@Composable
fun LocationBubble(
    location: MessageMediaUi.Location,
    strings: FluxStrings
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                runCatching {
                    val uri = Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}")
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = strings.locationLabel, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.locationLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = String.format(java.util.Locale.US, "%.5f, %.5f", location.latitude, location.longitude),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ContactBubble(
    contact: MessageMediaUi.Contact,
    strings: FluxStrings,
    onOpenUserChat: (Long) -> Unit
) {
    val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = contact.userId > 0L) { onOpenUserChat(contact.userId) }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FluxAvatar(title = fullName.ifBlank { strings.contactLabel }, localPath = null, size = 38.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(fullName.ifBlank { strings.contactLabel }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (contact.phoneNumber.isNotBlank()) {
                    Text(contact.phoneNumber, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun InlineKeyboardMarkupView(
    rows: List<List<InlineButtonUi>>,
    onCallbackClick: (ByteArray) -> Unit,
    onUrlClick: (String) -> Unit,
    onWebAppClick: (InlineButtonUi) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEach { btn ->
                    OutlinedButton(
                        onClick = {
                            when (btn.kind) {
                                InlineButtonTypeKind.CALLBACK -> onCallbackClick(btn.callbackData)
                                InlineButtonTypeKind.URL -> {
                                    if (isFluxInAppMaxLink(btn.url)) {
                                        onUrlClick(btn.url)
                                    } else {
                                        onUrlClick(btn.url)
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(btn.url)))
                                        }
                                    }
                                }
                                InlineButtonTypeKind.WEB_APP -> onWebAppClick(btn)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (btn.kind == InlineButtonTypeKind.WEB_APP) {
                                Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = btn.text,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (btn.kind == InlineButtonTypeKind.URL) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniAppWebViewDialog(
    title: String,
    url: String,
    strings: FluxStrings,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title.ifBlank { strings.openMiniApp },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = WebViewClient()
                            loadUrl(url)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifPickerBottomSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchSavedGifs: suspend () -> List<GifItemUi>,
    onSearchGifs: suspend (String) -> List<GifItemUi>,
    onSelectGif: (GifItemUi) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("trending") }
    var gifs by remember { mutableStateOf<List<GifItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(query, selectedCategory) {
        loading = true
        gifs = when {
            query.isNotBlank() -> {
                delay(320)
                onSearchGifs(query)
            }
            selectedCategory == "trending" -> onFetchSavedGifs()
            else -> onSearchGifs("cat:$selectedCategory")
        }
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, contentWindowInsets = { WindowInsets(0) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(strings.gifLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Поиск GIF или вставьте ссылку .gif…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(com.flux.shared.gif.FluxGifService.categories, key = { it.id }) { cat ->
                    val active = query.isBlank() && selectedCategory == cat.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.clickable {
                            query = ""
                            selectedCategory = cat.id
                        }
                    ) {
                        Text(
                            text = cat.labelRu,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (gifs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text("GIF не найдены — введите запрос или ссылку .gif", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(280.dp)
                ) {
                    items(gifs, key = { "${it.queryId}_${it.resultId}_${it.remoteUrl.orEmpty()}" }) { gif ->
                        val preview = gif.thumbPath ?: gif.remoteUrl ?: gif.localPath
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .height(96.dp)
                                .clickable { onSelectGif(gif) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    !preview.isNullOrBlank() && preview.startsWith("http") -> {
                                        coil.compose.AsyncImage(
                                            model = preview,
                                            contentDescription = gif.title.ifBlank { "GIF" },
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    !preview.isNullOrBlank() && File(preview).exists() -> {
                                        Image(
                                            painter = rememberAsyncImagePainter(File(preview)),
                                            contentDescription = "GIF",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    else -> {
                                        Icon(Icons.Rounded.GifBox, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
