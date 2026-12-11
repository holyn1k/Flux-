package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.MaxUiHelpers
import com.example.data.MessageItemUi
import com.example.data.SharedMediaItemUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxWallpaperBackground
import java.io.File

private val urlRegex = Regex("""https?://\S+""")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedMediaScreen(
    chatId: Long,
    chatTitle: String,
    messages: List<MessageItemUi>,
    strings: FluxStrings,
    onBack: () -> Unit,
    onFetchChatMedia: suspend (Long, String) -> List<SharedMediaItemUi>,
    onSetAutoDeleteTime: (Long, Int) -> Unit,
    onClearChatHistory: (Long, Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<SharedMediaItemUi>>(emptyList()) }
    var showAutoDeleteDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var previewPhotoSource by remember { mutableStateOf<String?>(null) }

    val linkItems = remember(messages) {
        messages.flatMap { m ->
            urlRegex.findAll(m.text).mapIndexed { i, match ->
                SharedMediaItemUi(
                    messageId = m.id * 31L + i,
                    type = "LINK",
                    title = match.value,
                    subtitle = m.senderName,
                    timestamp = m.timestamp,
                    fileId = m.id.toInt(),
                    localPath = null,
                    remoteUrl = match.value
                )
            }.toList()
        }.reversed()
    }

    LaunchedEffect(chatId, selectedTabIndex) {
        if (selectedTabIndex == 3) {
            items = linkItems
            return@LaunchedEffect
        }
        loading = true
        val type = when (selectedTabIndex) {
            0 -> "PHOTO"
            1 -> "FILE"
            else -> "AUDIO"
        }
        items = onFetchChatMedia(chatId, type)
        loading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                FluxPastelBanner {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("shared_media_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.close
                                )
                            }
                            Column {
                                Text(
                                    text = strings.sharedMediaTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (chatTitle.isNotBlank()) {
                                    Text(
                                        text = chatTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Row {
                            IconButton(
                                onClick = { showAutoDeleteDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chat_autodelete_button")
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = strings.autoDeleteTimer)
                            }
                            IconButton(
                                onClick = { showClearDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chat_clear_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = strings.clearHistory,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                SecondaryTabRow(selectedTabIndex = selectedTabIndex) {
                    listOf(strings.mediaTab, strings.filesTab, strings.audioTab, strings.linksTab).forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            FluxWallpaperBackground()

            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = strings.noChatsTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                selectedTabIndex == 0 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items, key = { "${it.messageId}_${it.fileId}" }) { item ->
                            val model: Any? = remember(item.localPath, item.remoteUrl) {
                                when {
                                    !item.localPath.isNullOrBlank() && File(item.localPath).exists() -> File(item.localPath)
                                    !item.remoteUrl.isNullOrBlank() -> item.remoteUrl
                                    else -> null
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(116.dp)
                                    .clickable(enabled = model != null) {
                                        val target = (model as? File)?.absolutePath ?: item.remoteUrl
                                        if (!target.isNullOrBlank()) previewPhotoSource = target
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (model != null) {
                                        val tileMemKey = remember(model) {
                                            com.example.ui.components.fluxCanonicalImageCacheKey(model, "shared360")
                                        }
                                        val tileDiskKey = remember(model) {
                                            com.example.ui.components.fluxCanonicalImageCacheKey(model)
                                        }
                                        val tileRequest = remember(tileMemKey) {
                                            coil.request.ImageRequest.Builder(context)
                                                .data(model)
                                                .size(coil.size.Size(360, 360))
                                                .memoryCacheKey(tileMemKey)
                                                .diskCacheKey(tileDiskKey)
                                                .placeholderMemoryCacheKey(coil.memory.MemoryCache.Key(tileMemKey))
                                                .crossfade(false)
                                                .build()
                                        }
                                        Image(
                                            painter = rememberAsyncImagePainter(model = tileRequest),
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.Videocam, contentDescription = null)
                                            Text(item.title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items, key = { "${it.messageId}_${it.title}" }) { item ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val url = item.remoteUrl
                                        if (!url.isNullOrBlank() && url.startsWith("http")) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = when (selectedTabIndex) {
                                            1 -> Icons.Rounded.Description
                                            2 -> Icons.Rounded.AudioFile
                                            else -> Icons.Rounded.Link
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOf(
                                                item.subtitle,
                                                MaxUiHelpers.formatTimestamp(item.timestamp)
                                            ).filter { it.isNotBlank() }.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showAutoDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showAutoDeleteDialog = false },
            title = { Text(strings.autoDeleteTimer) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Выкл." to 0,
                        "24 часа" to 86400,
                        "7 дней" to 604800,
                        "30 дней" to 2592000
                    ).forEach { (label, sec) ->
                        OutlinedButton(
                            onClick = {
                                onSetAutoDeleteTime(chatId, sec)
                                showAutoDeleteDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAutoDeleteDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(strings.clearHistory) },
            text = { Text(strings.clearHistoryConfirm) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearChatHistory(chatId, false)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    previewPhotoSource?.let { selectedSrc ->
        val gallerySources = remember(items, selectedSrc) {
            val all = items.mapNotNull { it.localPath?.takeIf { p -> File(p).exists() } ?: it.remoteUrl?.takeIf { u -> u.isNotBlank() } }
            if (selectedSrc in all) all else listOf(selectedSrc)
        }
        val initialIdx = remember(gallerySources, selectedSrc) {
            gallerySources.indexOf(selectedSrc).coerceAtLeast(0)
        }
        com.example.ui.components.FluxZoomablePhotoViewerDialog(
            photoSources = gallerySources,
            initialIndex = initialIdx,
            title = chatTitle,
            closeContentDescription = strings.close,
            onDismiss = { previewPhotoSource = null }
        )
    }
}
