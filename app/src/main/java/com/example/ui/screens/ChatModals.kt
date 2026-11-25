package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.localization.FluxStrings
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickersPickerSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onRefreshStickerSets: (suspend () -> List<StickerSetUi>)? = null,
    onSelectSticker: (StickerItemUi) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var sets by remember { mutableStateOf<List<StickerSetUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedSetIndex by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        sets = onFetchStickerSets()
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.stickerLabel,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            loading = true
                            sets = (onRefreshStickerSets ?: onFetchStickerSets).invoke()
                            selectedSetIndex = 0
                            loading = false
                        }
                    }
                ) {
                    Text("Обновить")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (sets.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Стикеры MAX пока не синхронизированы",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val safeIdx = selectedSetIndex.coerceIn(0, sets.lastIndex)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(sets.indices.toList()) { idx ->
                        val active = idx == safeIdx
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { selectedSetIndex = idx }
                        ) {
                            Text(
                                text = sets[idx].title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val currentSet = sets.getOrNull(safeIdx)
                if (currentSet != null) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(280.dp)
                    ) {
                        items(currentSet.stickers, key = { "${currentSet.id}_${it.stickerId}_${it.fileId}" }) { st ->
                            val imgModel: Any? = when {
                                !st.remoteUrl.isNullOrBlank() -> st.remoteUrl
                                !st.localPath.isNullOrBlank() && File(st.localPath).exists() -> File(st.localPath)
                                !st.thumbPath.isNullOrBlank() && st.thumbPath.startsWith("http") -> st.thumbPath
                                !st.thumbPath.isNullOrBlank() && File(st.thumbPath).exists() -> File(st.thumbPath)
                                else -> null
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(76.dp)
                                    .clickable {
                                        if (st.stickerId > 0L || imgModel != null || st.emoji.isNotBlank()) {
                                            onSelectSticker(st)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (!st.localPath.isNullOrBlank() && File(st.localPath).exists()) {
                                        com.example.ui.components.StickerBubbleView(
                                            sticker = com.example.data.MessageMediaUi.Sticker(
                                                fileId = st.fileId,
                                                localPath = st.localPath,
                                                remoteUrl = st.remoteUrl,
                                                emoji = st.emoji,
                                                format = st.format
                                            ),
                                            size = 62.dp,
                                            onDownloadFile = {}
                                        )
                                    } else if (imgModel != null) {
                                        val req = remember(imgModel) {
                                            coil.request.ImageRequest.Builder(context)
                                                .data(imgModel)
                                                .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                                                .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                                                .crossfade(false)
                                                .build()
                                        }
                                        Image(
                                            painter = rememberAsyncImagePainter(model = req),
                                            contentDescription = st.emoji.ifBlank { "Sticker" },
                                            modifier = Modifier.size(62.dp)
                                        )
                                    } else {
                                        Text(st.emoji.ifBlank { "🙂" }, fontSize = 30.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerSetPreviewSheet(
    sticker: com.example.data.MessageMediaUi.Sticker,
    onDismiss: () -> Unit,
    onFetchStickerSet: suspend (setId: Long, stickerId: Long) -> StickerSetUi?,
    onIsSetSaved: (Long) -> Boolean,
    onSaveSet: suspend (StickerSetUi) -> Boolean,
    onRemoveSet: suspend (Long) -> Boolean,
    onSendSticker: (StickerItemUi) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var stickerSet by remember(sticker.setId, sticker.stickerId) { mutableStateOf<StickerSetUi?>(null) }
    var loading by remember(sticker.setId, sticker.stickerId) { mutableStateOf(true) }
    var isSaved by remember(sticker.setId, sticker.stickerId) { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf(false) }

    LaunchedEffect(sticker.setId, sticker.stickerId) {
        loading = true
        val fetched = runCatching { onFetchStickerSet(sticker.setId, sticker.stickerId) }.getOrNull()
        stickerSet = fetched
        isSaved = fetched != null && fetched.id > 0L && onIsSetSaved(fetched.id)
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val pack = stickerSet
                if (pack == null || pack.stickers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Не удалось загрузить набор стикеров",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pack.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${pack.stickers.size} стикеров",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(270.dp)
                    ) {
                        items(pack.stickers, key = { "${pack.id}_${it.stickerId}_${it.fileId}" }) { st ->
                            val imgModel: Any? = st.remoteUrl?.takeIf { it.isNotBlank() }
                                ?: st.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let { File(it) }
                                ?: st.thumbPath?.takeIf { it.isNotBlank() }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(76.dp)
                                    .clickable {
                                        onSendSticker(st)
                                        onDismiss()
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (imgModel != null) {
                                        val req = remember(imgModel) {
                                            coil.request.ImageRequest.Builder(context)
                                                .data(imgModel)
                                                .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                                                .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                                                .crossfade(false)
                                                .build()
                                        }
                                        Image(
                                            painter = rememberAsyncImagePainter(model = req),
                                            contentDescription = st.emoji.ifBlank { "Стикер" },
                                            modifier = Modifier.size(62.dp)
                                        )
                                    } else {
                                        Text(st.emoji.ifBlank { "🙂" }, fontSize = 30.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (pack.id > 0L) {
                        if (isSaved) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    if (!busyAction) {
                                        busyAction = true
                                        scope.launch {
                                            if (onRemoveSet(pack.id)) isSaved = false
                                            busyAction = false
                                        }
                                    }
                                },
                                enabled = !busyAction,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (busyAction) "Удаление…" else "Удалить набор",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            androidx.compose.material3.Button(
                                onClick = {
                                    if (!busyAction) {
                                        busyAction = true
                                        scope.launch {
                                            if (onSaveSet(pack)) isSaved = true
                                            busyAction = false
                                        }
                                    }
                                },
                                enabled = !busyAction,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (busyAction) "Сохранение…" else "Сохранить набор")
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
fun CreatePollDialog(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onCreatePoll: (question: String, options: List<String>, isAnonymous: Boolean, allowMultiple: Boolean) -> Unit
) {
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var isAnonymous by remember { mutableStateOf(true) }
    var allowMultiple by remember { mutableStateOf(false) }

    val validOptions = options.filter { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createPoll) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text(strings.pollQuestionHint) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                options.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { options[idx] = it },
                        label = { Text("${strings.pollOptionHint} ${idx + 1}") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (options.size < 6) {
                    TextButton(onClick = { options.add("") }) {
                        Text("+ ${strings.pollOptionHint}")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.anonymousPoll, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isAnonymous, onCheckedChange = { isAnonymous = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.multipleAnswers, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreatePoll(question.trim(), validOptions, isAnonymous, allowMultiple) },
                enabled = question.isNotBlank() && validOptions.size >= 2
            ) {
                Text(strings.continueAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
