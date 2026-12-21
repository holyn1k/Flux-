package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.util.Rational
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalPersistentRecording
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.example.data.GifItemUi
import com.example.data.MaxUiHelpers
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxIcons
import com.example.ui.theme.LocalFluxVisualConfig
import com.flux.shared.gif.FluxGifService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class AttachTile(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

/**
 * Clean categorized attachment sheet (unbundled from Stickers/Emoji/GIFs/QuickReplies).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAttachmentModalSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onPickMedia: () -> Unit,
    onRecordVideoNote: () -> Unit,
    onPickDocument: () -> Unit,
    onPickAudio: () -> Unit,
    onPickLocation: () -> Unit,
    onPickContact: () -> Unit,
    onCreatePoll: () -> Unit
) {
    val tiles = listOf(
        AttachTile("photo", strings.sendPhoto, FluxIcons.Gallery, MaterialTheme.colorScheme.primary, onPickMedia),
        AttachTile("videonote", strings.sendVideoNote, FluxIcons.Camera, MaterialTheme.colorScheme.tertiary, onRecordVideoNote),
        AttachTile("file", strings.sendFile, FluxIcons.FileDoc, MaterialTheme.colorScheme.secondary, onPickDocument),
        AttachTile("audio", strings.sendAudio, Icons.Rounded.MusicNote, MaterialTheme.colorScheme.primary, onPickAudio),
        AttachTile("location", strings.sendLocation, FluxIcons.Location, MaterialTheme.colorScheme.secondary, onPickLocation),
        AttachTile("contact", strings.sendContact, FluxIcons.Contact, MaterialTheme.colorScheme.tertiary, onPickContact),
        AttachTile("poll", strings.createPoll, FluxIcons.Poll, MaterialTheme.colorScheme.primary, onCreatePoll)
    )
    var highlightedId by remember { mutableStateOf("photo") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 310.dp)
            ) {
                items(tiles, key = { it.id }) { tile ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                highlightedId = tile.id
                                onDismiss()
                                tile.onClick()
                            }
                            .testTag("attach_tile_${tile.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(tile.tint.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = tile.icon,
                                    contentDescription = tile.label,
                                    tint = tile.tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = tile.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Floating glass quick-category capsule bar (Screenshot 4 aesthetic)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val quickBar = listOf(
                        Triple("photo", "Галерея", FluxIcons.Gallery to onPickMedia),
                        Triple("file", "Файл", FluxIcons.FileDoc to onPickDocument),
                        Triple("location", "Место", FluxIcons.Location to onPickLocation),
                        Triple("poll", "Опрос", FluxIcons.Poll to onCreatePoll),
                        Triple("contact", "Контакт", FluxIcons.Contact to onPickContact)
                    )
                    quickBar.forEach { (id, label, iconAction) ->
                        val active = highlightedId == id
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable {
                                    highlightedId = id
                                    onDismiss()
                                    iconAction.second()
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = iconAction.first,
                                    contentDescription = label,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

private val popularEmojis = listOf(
    "😀", "😂", "🥹", "😍", "🥳", "😎", "🤩", "🤔",
    "👍", "👎", "❤️", "🔥", "🎉", "✨", "👏", "🙏",
    "💯", "🤝", "🫶", "😢", "😮", "🤯", "😴", "🚀",
    "🌟", "💬", "📌", "🎵", "📸", "☀️", "🌈", "🫶"
)

/**
 * Dedicated Emoji / Stickers / GIFs bottom sheet separated from Paperclip menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiStickersGifSheet(
    strings: FluxStrings,
    animojiSets: List<StickerSetUi> = emptyList(),
    onDismiss: () -> Unit,
    onInsertEmoji: (String) -> Unit,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onRefreshStickerSets: (suspend () -> List<StickerSetUi>)? = null,
    onSelectSticker: (StickerItemUi) -> Unit,
    onFetchSavedGifs: suspend () -> List<GifItemUi>,
    onSearchGifs: suspend (String) -> List<GifItemUi>,
    onSelectGif: (GifItemUi) -> Unit,
    onOpenStickerCatalog: (() -> Unit)? = null
) {
    var tab by remember { mutableIntStateOf(0) }
    var stickerSets by remember { mutableStateOf<List<StickerSetUi>>(emptyList()) }
    var stickersLoaded by remember { mutableStateOf(false) }
    var gifQuery by remember { mutableStateOf("") }
    var gifs by remember { mutableStateOf<List<GifItemUi>>(emptyList()) }
    var gifsLoaded by remember { mutableStateOf(false) }

    var gifsLoading by remember { mutableStateOf(false) }
    var selectedGifCategory by remember { mutableStateOf("trending") }

    LaunchedEffect(tab) {
        if ((tab == 0 || tab == 1) && !stickersLoaded) {
            stickerSets = onFetchStickerSets()
            stickersLoaded = true
        } else if (tab == 2 && !gifsLoaded) {
            gifsLoading = true
            gifs = onFetchSavedGifs()
            gifsLoaded = true
            gifsLoading = false
        }
    }

    LaunchedEffect(gifQuery, selectedGifCategory, tab) {
        if (tab == 2) {
            gifsLoading = true
            if (gifQuery.isNotBlank()) {
                delay(320)
                gifs = onSearchGifs(gifQuery)
            } else if (selectedGifCategory == "trending") {
                gifs = onFetchSavedGifs()
            } else {
                gifs = onSearchGifs("cat:$selectedGifCategory")
            }
            gifsLoaded = true
            gifsLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            SecondaryTabRow(selectedTabIndex = tab) {
                listOf(strings.emojiTab, strings.stickersTab, strings.gifTab).forEachIndexed { idx, label ->
                    Tab(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        text = { Text(label) }
                    )
                }
            }

            when (tab) {
                0 -> {
                    val liveAnimoji = remember(animojiSets, stickerSets) {
                        val direct = animojiSets.flatMap { set ->
                            set.stickers.map { set.id to it }
                        }
                        if (direct.isNotEmpty()) direct
                        else stickerSets.filter { it.isAnimated }.take(2).flatMap { set ->
                            set.stickers.take(16).map { set.id to it }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        if (liveAnimoji.isNotEmpty()) {
                            Text(
                                text = "Живые эмодзи",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(liveAnimoji, key = { (setId, st) -> "animoji_${setId}_${st.stickerId}_${st.fileId}" }) { (setId, st) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clickable { onSelectSticker(st) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                            com.example.ui.components.StickerBubbleView(
                                                sticker = com.example.data.MessageMediaUi.Sticker(
                                                    fileId = st.fileId,
                                                    localPath = st.localPath,
                                                    remoteUrl = st.remoteUrl ?: st.thumbPath,
                                                    emoji = st.emoji,
                                                    format = st.format,
                                                    stickerId = st.stickerId,
                                                    setId = setId,
                                                    lottieUrl = st.lottieUrl,
                                                    isAnimated = true
                                                ),
                                                size = 40.dp,
                                                onDownloadFile = {},
                                                onClick = { onSelectSticker(st) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(8),
                            contentPadding = PaddingValues(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            items(popularEmojis) { emoji ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onInsertEmoji(emoji) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 24.sp)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val sheetScope = rememberCoroutineScope()
                    var selectedPackIdx by remember { mutableIntStateOf(0) }
                    if (!stickersLoaded) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(240.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    } else if (stickerSets.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Стикеры MAX пока не синхронизированы",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        sheetScope.launch {
                                            stickersLoaded = false
                                            stickerSets = (onRefreshStickerSets ?: onFetchStickerSets).invoke()
                                            stickersLoaded = true
                                        }
                                    },
                                    modifier = Modifier.testTag("sync_stickers_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Синхронизировать")
                                }
                                if (onOpenStickerCatalog != null) {
                                    TextButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenStickerCatalog()
                                        },
                                        modifier = Modifier.testTag("open_sticker_catalog_empty_button")
                                    ) {
                                        Text("Каталог стикеров")
                                    }
                                }
                            }
                        }
                    } else {
                        val safeIdx = selectedPackIdx.coerceIn(0, stickerSets.lastIndex)
                        val activePack = stickerSets[safeIdx]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LazyRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(stickerSets.indices.toList()) { idx ->
                                        val isSel = idx == safeIdx
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.clickable { selectedPackIdx = idx }
                                        ) {
                                            Text(
                                                text = stickerSets[idx].title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                                if (onOpenStickerCatalog != null) {
                                    TextButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenStickerCatalog()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("open_sticker_catalog_button")
                                    ) {
                                        Text("Каталог", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        sheetScope.launch {
                                            stickersLoaded = false
                                            stickerSets = (onRefreshStickerSets ?: onFetchStickerSets).invoke()
                                            stickersLoaded = true
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Синхронизировать",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(activePack.stickers, key = { "${activePack.id}_${it.stickerId}_${it.fileId}" }) { st ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clickable { onSelectSticker(st) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                            com.example.ui.components.StickerBubbleView(
                                                sticker = com.example.data.MessageMediaUi.Sticker(
                                                    fileId = st.fileId,
                                                    localPath = st.localPath,
                                                    remoteUrl = st.remoteUrl ?: st.thumbPath,
                                                    emoji = st.emoji,
                                                    format = st.format,
                                                    stickerId = st.stickerId,
                                                    setId = activePack.id,
                                                    lottieUrl = st.lottieUrl,
                                                    isAnimated = st.isAnimated
                                                ),
                                                size = 62.dp,
                                                onDownloadFile = {},
                                                onClick = { onSelectSticker(st) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = gifQuery,
                            onValueChange = { gifQuery = it },
                            placeholder = { Text("Поиск GIF или вставьте ссылку .gif") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gif_search_input")
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(FluxGifService.categories, key = { it.id }) { cat ->
                                val selected = gifQuery.isBlank() && selectedGifCategory == cat.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier.clickable {
                                        gifQuery = ""
                                        selectedGifCategory = cat.id
                                    }
                                ) {
                                    Text(
                                        text = cat.labelRu,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        if (gifsLoading) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (gifs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "GIF не найдены — попробуйте другой запрос или вставьте ссылку .gif",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(gifs, key = { "${it.resultId}_${it.remoteUrl.orEmpty()}" }) { gif ->
                                    val previewModel = gif.thumbPath ?: gif.remoteUrl ?: gif.localPath
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(92.dp)
                                            .clickable { onSelectGif(gif) }
                                            .testTag("gif_grid_item_${gif.resultId}")
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            if (!previewModel.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = previewModel,
                                                    contentDescription = gif.title.ifBlank { "GIF" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text("GIF", fontWeight = FontWeight.Bold)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.Black.copy(alpha = 0.55f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(4.dp)
                                            ) {
                                                Text(
                                                    text = "GIF",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Telegram-style morphing Voice ↔ Кружок (Video-Note) action button:
 * - Fast tap (<220ms): smoothly morphs between Mic & Videocam mode with haptic click
 * - Press-and-hold (>=220ms): starts recording immediately
 * - Slide left: cancels recording
 * - Slide up: locks recording in place for Voice or Кружок
 */
@Composable
fun MorphingRecordActionButton(
    isVideoNoteMode: Boolean,
    isRecording: Boolean,
    isRecordingLocked: Boolean,
    voiceContentDescription: String,
    videoNoteContentDescription: String,
    onToggleMode: () -> Unit,
    onStartHoldRecord: () -> Unit,
    onLockRecording: () -> Unit,
    onCancelHoldRecord: () -> Unit,
    onStopAndSendHoldRecord: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cancelThresholdPx = with(density) { 88.dp.toPx() }
    val lockThresholdPx = with(density) { 60.dp.toPx() }

    val curOnToggle by rememberUpdatedState(onToggleMode)
    val curOnStartHold by rememberUpdatedState(onStartHoldRecord)
    val curOnLock by rememberUpdatedState(onLockRecording)
    val curOnCancel by rememberUpdatedState(onCancelHoldRecord)
    val curOnStopAndSend by rememberUpdatedState(onStopAndSendHoldRecord)
    val curIsLocked by rememberUpdatedState(isRecordingLocked)

    val visual = LocalFluxVisualConfig.current
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    val recScale by animateFloatAsState(
        targetValue = if (isRecording && !isRecordingLocked) 1.24f else 1f,
        animationSpec = spring(
            dampingRatio = visual.springDamping,
            stiffness = visual.springStiffness
        ),
        label = "rec_scale"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(recScale)
            .clip(CircleShape)
            .background(
                if (isRecording) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.secondaryContainer
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var startedHold = false
                    var cancelled = false
                    var lockedNow = false
                    var dragX = 0f
                    var dragY = 0f

                    val holdJob = scope.launch {
                        delay(220L)
                        startedHold = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curOnStartHold()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            break
                        }
                        val delta = change.position - change.previousPosition
                        dragX += delta.x
                        dragY += delta.y

                        if (startedHold && !cancelled && !lockedNow) {
                            if (dragX < -cancelThresholdPx) {
                                cancelled = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curOnCancel()
                                break
                            } else if (dragY < -lockThresholdPx) {
                                lockedNow = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curOnLock()
                            }
                        }
                    }

                    holdJob.cancel()
                    if (!startedHold) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        curOnToggle()
                    } else if (!cancelled && !lockedNow && !curIsLocked) {
                        curOnStopAndSend()
                    }
                }
            }
            .testTag(if (isVideoNoteMode) "videonote_hold_button" else "voice_record_button"),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isVideoNoteMode,
            transitionSpec = {
                (scaleIn(
                    spring(
                        dampingRatio = visual.springDamping,
                        stiffness = visual.springStiffness
                    )
                ) + fadeIn(tween((animMs * 0.75f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)))
                    .togetherWith(
                        scaleOut(tween((animMs * 0.55f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)) +
                            fadeOut(tween((animMs * 0.55f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
                    )
            },
            label = "morph_voice_videonote"
        ) { videoMode ->
            Icon(
                imageVector = if (videoMode) FluxIcons.Camera else FluxIcons.Mic,
                contentDescription = if (videoMode) videoNoteContentDescription else voiceContentDescription,
                tint = if (isRecording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun RecordingBottomStrip(
    seconds: Int,
    isLocked: Boolean,
    isVideoMode: Boolean,
    strings: FluxStrings,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val recPulse = rememberInfiniteTransition(label = "rec_pulse")
    val dotScale by recPulse.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(tween(780, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rec_dot"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Text(
                text = MaxUiHelpers.formatDuration(seconds),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            if (isLocked) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text(strings.recordingLockedLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
                Text(
                    text = "${strings.slideToCancelHint}  •  ${strings.slideUpToLockHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isLocked) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("recording_cancel_button")
                ) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.error)
                }
                IconButton(
                    onClick = onSend,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("recording_send_button")
                ) {
                    Icon(
                        imageVector = if (isVideoMode) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.continueAction,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

/**
 * Inline circular CameraX Кружок overlay displayed in-place while holding or locking Video-Note mode.
 */
@SuppressLint("MissingPermission")
@OptIn(ExperimentalPersistentRecording::class)
@Composable
fun InlineVideoNoteRecorderOverlay(
    strings: FluxStrings,
    isLocked: Boolean,
    stopSignal: Int,
    cancelSignal: Int,
    onCancel: () -> Unit,
    onFinished: (path: String, durationSec: Int) -> Unit,
    onRequestPermissionDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hasPermissions = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { map ->
        val ok = map[Manifest.permission.CAMERA] == true && map[Manifest.permission.RECORD_AUDIO] == true
        if (!ok) onRequestPermissionDismiss()
    }

    LaunchedEffect(hasPermissions) {
        if (!hasPermissions) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_FRONT) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var recordingStarted by remember { mutableStateOf(false) }
    var dropResult by remember { mutableStateOf(false) }
    var pendingEarlyStop by remember { mutableStateOf(false) }
    var isSwitchingCamera by remember { mutableStateOf(false) }

    com.example.ui.components.KeepScreenOnEffect(enabled = true)

    val previewView = remember { PreviewView(context) }
    // Keep a SINGLE Preview + Recorder + VideoCapture across front/back lens flips so
    // CameraX PersistentRecording seamlessly continues writing into the same .mp4 file.
    val previewUseCase = remember {
        Preview.Builder().build().apply {
            surfaceProvider = previewView.surfaceProvider
        }
    }
    val recorder = remember {
        Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.SD))
            .build()
    }
    val videoCaptureUseCase = remember {
        VideoCapture.Builder(recorder)
            .setMirrorMode(androidx.camera.core.MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
            .build()
    }

    LaunchedEffect(hasPermissions, lensFacing) {
        if (!hasPermissions) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            val requestedSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            val selector = if (runCatching { provider.hasCamera(requestedSelector) }.getOrDefault(false)) {
                requestedSelector
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            isSwitchingCamera = true
            runCatching {
                provider.unbindAll()
                previewUseCase.surfaceProvider = previewView.surfaceProvider
                val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val squareBound = runCatching {
                    val viewPort = ViewPort.Builder(Rational(1, 1), rotation)
                        .setScaleType(ViewPort.FILL_CENTER)
                        .build()
                    val useCaseGroup = UseCaseGroup.Builder()
                        .addUseCase(previewUseCase)
                        .addUseCase(videoCaptureUseCase)
                        .setViewPort(viewPort)
                        .build()
                    provider.bindToLifecycle(lifecycleOwner, selector, useCaseGroup)
                }.isSuccess
                if (!squareBound) {
                    provider.bindToLifecycle(lifecycleOwner, selector, previewUseCase, videoCaptureUseCase)
                }
                if (!recordingStarted && activeRecording == null && !pendingEarlyStop && !dropResult) {
                    recordingStarted = true
                    val outDir = File(context.cacheDir, "flux_vnotes").apply { mkdirs() }
                    val outFile = File(outDir, "vnote_inline_${System.currentTimeMillis()}.mp4")
                    val outputOptions = FileOutputOptions.Builder(outFile).build()
                    val rec = videoCaptureUseCase.output
                        .prepareRecording(context, outputOptions)
                        .asPersistentRecording()
                        .withAudioEnabled()
                        .start(ContextCompat.getMainExecutor(context)) { event ->
                            if (event is VideoRecordEvent.Finalize) {
                                activeRecording = null
                                val usableFile = outFile.exists() && outFile.length() > 1024L
                                if (!dropResult && usableFile && (!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED || event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED)) {
                                    onFinished(outFile.absolutePath, elapsedSec.coerceAtLeast(1))
                                } else {
                                    runCatching { outFile.delete() }
                                    if (!dropResult) onCancel()
                                }
                            }
                        }
                    activeRecording = rec
                } else if (pendingEarlyStop) {
                    onCancel()
                }
            }.onFailure {
                if (activeRecording == null) onCancel()
            }
            isSwitchingCamera = false
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(Unit) {
        while (elapsedSec < 60) {
            delay(1000)
            elapsedSec++
        }
        activeRecording?.stop()
    }

    LaunchedEffect(stopSignal) {
        if (stopSignal > 0) {
            val rec = activeRecording
            if (rec != null) {
                dropResult = false
                runCatching { rec.stop() }
            } else {
                pendingEarlyStop = true
                dropResult = true
                onCancel()
            }
        }
    }

    LaunchedEffect(cancelSignal) {
        if (cancelSignal > 0) {
            dropResult = true
            pendingEarlyStop = true
            runCatching { activeRecording?.stop() }
            onCancel()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dropResult = true
            runCatching { activeRecording?.stop() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!hasPermissions) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(strings.cameraPermissionNeeded, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onCancel) { Text(strings.cancel) }
                        Button(onClick = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }) { Text(strings.continueAction) }
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(248.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier
                            .size(230.dp)
                            .clip(CircleShape)
                    )
                    val ringColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.25f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (elapsedSec / 60f).coerceIn(0f, 1f) * 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                if (isLocked) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    dropResult = true
                                    activeRecording?.stop()
                                    onCancel()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = MaterialTheme.colorScheme.error)
                            }
                            Text(
                                text = MaxUiHelpers.formatDuration(elapsedSec),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    if (!isSwitchingCamera) {
                                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                            CameraSelector.LENS_FACING_BACK
                                        } else {
                                            CameraSelector.LENS_FACING_FRONT
                                        }
                                    }
                                },
                                enabled = !isSwitchingCamera,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                            }
                            IconButton(
                                onClick = {
                                    dropResult = false
                                    activeRecording?.stop()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = strings.sendVideoNote,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
