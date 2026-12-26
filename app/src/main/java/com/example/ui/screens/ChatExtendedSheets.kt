package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Intent
import com.example.ui.components.LocalFluxInAppNotifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Topic
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ForumTopicUi
import com.example.data.GroupCallUi
import com.example.data.MaxUiHelpers
import com.example.data.MessageItemUi
import com.example.data.TextEntityKind
import com.example.data.TextEntityUi
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.RichFormattedMessageText
import kotlinx.coroutines.launch

@Composable
fun ChatFormattingToolbar(
    entitiesCount: Int,
    activeKinds: Set<TextEntityKind> = emptySet(),
    hasSelection: Boolean = false,
    showSchedule: Boolean = true,
    onApplyFormat: (TextEntityKind) -> Unit,
    onInsertLink: () -> Unit = {},
    onClearFormats: () -> Unit,
    onOpenScheduleDialog: () -> Unit,
    strings: FluxStrings
) {
    val formatItems = listOf(
        Triple(TextEntityKind.BOLD, Icons.Rounded.FormatBold, "Жирный"),
        Triple(TextEntityKind.ITALIC, Icons.Rounded.FormatItalic, "Курсив"),
        Triple(TextEntityKind.UNDERLINE, Icons.Rounded.FormatUnderlined, "Подчёркнутый"),
        Triple(TextEntityKind.STRIKETHROUGH, Icons.Rounded.FormatStrikethrough, "Зачёркнутый"),
        Triple(TextEntityKind.CODE, Icons.Rounded.Code, "Код"),
        Triple(TextEntityKind.SPOILER, Icons.Rounded.HideSource, strings.spoilerLabel)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusProperties { canFocus = false }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (hasSelection) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Выделено",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
        formatItems.forEach { (kind, icon, label) ->
            val isActive = kind in activeKinds
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else if (hasSelection) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
                modifier = Modifier
                    .size(40.dp)
                    .focusProperties { canFocus = false }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onApplyFormat(kind) }
                    .testTag("format_btn_${kind.name.lowercase()}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isActive) {
                            MaterialTheme.colorScheme.onPrimary
                        } else if (hasSelection) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        // Insert clickable blue hyperlink button
        val isLinkActive = TextEntityKind.URL in activeKinds
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .focusProperties { canFocus = false }
                .clickable(onClick = onInsertLink)
                .testTag("format_btn_link"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isLinkActive) {
                    MaterialTheme.colorScheme.primary
                } else if (hasSelection) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = "Вставить ссылку",
                        tint = if (isLinkActive) {
                            MaterialTheme.colorScheme.onPrimary
                        } else if (hasSelection) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (entitiesCount > 0) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .focusProperties { canFocus = false }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onClearFormats)
                    .testTag("format_clear_btn")
            ) {
                Text(
                    text = "Aa ×$entitiesCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
        if (showSchedule) {
            Spacer(modifier = Modifier.width(4.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .focusProperties { canFocus = false }
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenScheduleDialog)
                    .testTag("chat_schedule_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = strings.scheduleMessage, modifier = Modifier.size(16.dp))
                    Text(strings.scheduleMessage, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun ScheduleMessageDialog(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSendWithOptions: (disableNotification: Boolean, scheduleDateSec: Int?, sendWhenOnline: Boolean) -> Unit
) {
    var silent by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.scheduleMessage) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { silent = !silent }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(strings.sendSilently, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = silent, onCheckedChange = { silent = it })
                }

                HorizontalDivider()

                val nowSec = (System.currentTimeMillis() / 1000L).toInt()
                listOf(
                    "Через 15 минут" to (nowSec + 15 * 60),
                    "Через 1 час" to (nowSec + 3600),
                    "Через 3 часа" to (nowSec + 3 * 3600),
                    "Завтра в это время" to (nowSec + 86400)
                ).forEach { (label, epochSec) ->
                    OutlinedButton(
                        onClick = { onSendWithOptions(silent, epochSec, false) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(label)
                    }
                }

                OutlinedButton(
                    onClick = { onSendWithOptions(silent, null, true) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.sendWhenOnline)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSendWithOptions(silent, null, false) }) {
                Text(if (silent) strings.sendSilently else strings.continueAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun ForumTopicsBar(
    topics: List<ForumTopicUi>,
    selectedTopicId: Int?,
    strings: FluxStrings,
    onSelectTopic: (Int?) -> Unit,
    onCreateTopicClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = selectedTopicId == null,
                    onClick = { onSelectTopic(null) },
                    label = { Text(strings.tabAll) },
                    leadingIcon = { Icon(Icons.Rounded.Topic, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
            }
            items(topics, key = { it.topicId }) { topic ->
                FilterChip(
                    selected = selectedTopicId == topic.topicId,
                    onClick = { onSelectTopic(topic.topicId) },
                    label = {
                        val badge = if (topic.unreadCount > 0) " (${topic.unreadCount})" else ""
                        Text("${topic.name}$badge", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = onCreateTopicClick,
                    label = { Text(strings.createTopic) },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
            }
        }
    }
}

@Composable
fun CreateForumTopicDialog(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createTopic) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(strings.topicsLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text(strings.createTopic) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadCommentsSheet(
    chatId: Long,
    postMessage: MessageItemUi,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchComments: suspend (Long, Long) -> Pair<Long, List<MessageItemUi>>?,
    onSendComment: suspend (threadChatId: Long, threadId: Long, text: String) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var threadChatId by remember { mutableStateOf<Long?>(null) }
    var comments by remember { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var commentText by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    suspend fun reload() {
        loading = true
        val res = onFetchComments(chatId, postMessage.id)
        if (res != null) {
            threadChatId = res.first
            comments = res.second
        }
        loading = false
    }

    LaunchedEffect(postMessage.id) { reload() }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val cs = MaterialTheme.colorScheme
        val isDark = (cs.background.red + cs.background.green + cs.background.blue) < 1.5f
        val glassSurface = if (isDark) cs.surfaceContainerHigh.copy(alpha = 0.88f) else cs.surface.copy(alpha = 0.94f)
        val glassBorder = cs.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.24f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cs.background)
        ) {
            com.example.ui.components.FluxWallpaperBackground()

            Column(modifier = Modifier.fillMaxSize()) {
                // Full-screen frosted top bar (Back + Title/Count + Refresh)
                Surface(
                    color = glassSurface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("comments_back_button")
                        ) {
                            Icon(
                                imageVector = com.example.ui.components.FluxIcons.Back,
                                contentDescription = "Назад",
                                tint = cs.onSurface
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = strings.commentsLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (loading) "Загрузка..." else "${comments.size} коммент.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { scope.launch { reload() } },
                            enabled = !loading,
                            modifier = Modifier.testTag("comments_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Обновить комментарии",
                                tint = cs.onSurface
                            )
                        }
                    }
                }
                HorizontalDivider(color = glassBorder, thickness = 0.6.dp)

                // Comments list + original post header card
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 12.dp,
                            vertical = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Original post card
                        item(key = "post_header_${postMessage.id}") {
                            val postThumb = when (val m = postMessage.media) {
                                is com.example.data.MessageMediaUi.Photo -> m.localPath ?: m.remoteUrl
                                is com.example.data.MessageMediaUi.Video -> m.thumbnailPath ?: m.localPath
                                else -> null
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = glassSurface,
                                border = BorderStroke(0.8.dp, glassBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (!postThumb.isNullOrBlank()) {
                                        coil.compose.AsyncImage(
                                            model = postThumb,
                                            contentDescription = "Медиа поста",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = postMessage.senderName.ifBlank { "Пост канала" },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = MaxUiHelpers.formatMessageTime(postMessage.timestamp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        com.example.ui.components.AppleEmojiText(
                                            text = postMessage.text.ifBlank { "Медиапост" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = cs.onSurface,
                                            maxLines = 6,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (loading) {
                            item(key = "comments_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else if (comments.isEmpty()) {
                            item(key = "comments_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 56.dp, horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Comment,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Text(
                                        text = "Комментариев пока нет",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = "Напишите первый комментарий ниже",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(comments, key = { it.id }) { item ->
                                val isMine = item.isOutgoing
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    if (!isMine) {
                                        com.example.ui.components.FluxAvatar(
                                            title = item.senderName.ifBlank { "Участник" },
                                            localPath = item.senderAvatarPath,
                                            size = 34.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 18.dp,
                                            topEnd = 18.dp,
                                            bottomStart = if (isMine) 18.dp else 5.dp,
                                            bottomEnd = if (isMine) 5.dp else 18.dp
                                        ),
                                        color = if (isMine) cs.primaryContainer else glassSurface,
                                        border = if (isMine) null else BorderStroke(0.6.dp, glassBorder),
                                        modifier = Modifier.widthIn(min = 96.dp, max = 304.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            if (!isMine) {
                                                Text(
                                                    text = item.senderName.ifBlank { "Пользователь" },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = cs.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                            }
                                            val itemPhoto = when (val cm = item.media) {
                                                is com.example.data.MessageMediaUi.Photo -> cm.localPath ?: cm.remoteUrl
                                                is com.example.data.MessageMediaUi.Video -> cm.thumbnailPath ?: cm.localPath
                                                is com.example.data.MessageMediaUi.Sticker -> cm.localPath ?: cm.remoteUrl
                                                else -> null
                                            }
                                            if (!itemPhoto.isNullOrBlank()) {
                                                coil.compose.AsyncImage(
                                                    model = itemPhoto,
                                                    contentDescription = "Вложение",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 100.dp, max = 200.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                                if (item.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                                            }
                                            if (item.text.isNotBlank()) {
                                                RichFormattedMessageText(
                                                    text = item.text,
                                                    entities = item.entities,
                                                    baseStyle = MaterialTheme.typography.bodyMedium,
                                                    color = if (isMine) cs.onPrimaryContainer else cs.onSurface,
                                                    linkColor = cs.primary,
                                                    strings = strings
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = MaxUiHelpers.formatMessageTime(item.timestamp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = (if (isMine) cs.onPrimaryContainer else cs.onSurfaceVariant).copy(alpha = 0.72f),
                                                modifier = Modifier.align(Alignment.End)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (sendError != null) {
                    Surface(
                        color = cs.errorContainer.copy(alpha = 0.92f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = sendError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                // Bottom dark-glass capsule composer
                Surface(
                    color = glassSurface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commentText,
                            onValueChange = {
                                commentText = it
                                if (sendError != null) sendError = null
                            },
                            placeholder = { Text("Написать комментарий...") },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("comments_input")
                        )
                        IconButton(
                            onClick = {
                                val txt = commentText.trim()
                                val targetCid = threadChatId ?: chatId
                                if (txt.isNotBlank() && !sending) {
                                    sending = true
                                    sendError = null
                                    commentText = ""
                                    scope.launch {
                                        val ok = runCatching { onSendComment(targetCid, postMessage.id, txt) }.getOrDefault(false)
                                        sending = false
                                        if (!ok) {
                                            commentText = txt
                                            sendError = "Не удалось отправить комментарий. Проверьте, открыто ли обсуждение в канале."
                                        } else {
                                            reload()
                                            if (comments.isNotEmpty()) {
                                                runCatching { listState.animateScrollToItem(comments.size) }
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = commentText.isNotBlank() && !sending,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (commentText.isNotBlank() && !sending) cs.primary
                                    else cs.surfaceVariant
                                )
                                .testTag("comments_send_button")
                        ) {
                            if (sending) {
                                CircularProgressIndicator(
                                    color = cs.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Отправить",
                                    tint = if (commentText.isNotBlank()) cs.onPrimary else cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GroupCallFloatingBanner(
    groupCall: GroupCallUi,
    strings: FluxStrings,
    onOpenSheet: () -> Unit,
    onToggleMute: () -> Unit,
    onLeave: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSheet)
            .testTag("group_call_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = groupCall.title.ifBlank { strings.voiceChatLabel },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${groupCall.participantCount} ${strings.members}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (groupCall.isMyMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = strings.muteMic,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onLeave, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = strings.leaveVoiceChat,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCallBottomSheet(
    groupCall: GroupCallUi,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onToggleMyMute: (Boolean) -> Unit,
    onToggleCamera: (Boolean) -> Unit = {},
    onToggleScreenShare: (Boolean) -> Unit = {},
    onToggleNoiseSuppression: (Boolean) -> Unit = {},
    onRefreshMembers: () -> Unit = {},
    onLeave: () -> Unit,
    onEndCall: () -> Unit
) {
    val context = LocalContext.current
    val inAppNotifier = LocalFluxInAppNotifier.current
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(onDismissRequest = onDismiss, contentWindowInsets = { WindowInsets(0) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = groupCall.title.ifBlank { strings.voiceChatLabel },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${groupCall.participantCount} ${strings.members}")
                            if (groupCall.statusText.isNotBlank()) {
                                append(" • ${groupCall.statusText}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefreshMembers) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Обновить участников",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (groupCall.joinLink.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ссылка на звонок",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = groupCall.joinLink,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(groupCall.joinLink))
                                inAppNotifier.show("Ссылка скопирована")
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Скопировать ссылку",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                runCatching {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Присоединяйтесь к звонку в MAX: ${groupCall.joinLink}")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Поделиться ссылкой"))
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Поделиться ссылкой",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 240.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(groupCall.participants, key = { it.userId }) { p ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                FluxAvatar(
                                    title = p.displayName,
                                    localPath = p.avatarUrl,
                                    size = 40.dp,
                                    isOnline = p.isSpeaking
                                )
                                Column {
                                    Text(
                                        text = if (p.isHost) "${p.displayName} • Организатор" else p.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitle = when {
                                        p.isScreenSharing -> "Показывает экран"
                                        p.isSpeaking -> "говорит…"
                                        p.isVideoEnabled -> "камера включена"
                                        else -> if (p.isMuted) "микрофон выключен" else "в звонке"
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (p.isSpeaking || p.isScreenSharing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (p.isScreenSharing) {
                                    Icon(
                                        imageVector = Icons.Rounded.ScreenShare,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (p.isVideoEnabled) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Icon(
                                    imageVector = if (p.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (p.isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !groupCall.isMyMuted,
                    onClick = { onToggleMyMute(!groupCall.isMyMuted) },
                    label = { Text(if (groupCall.isMyMuted) "Микр. выкл" else "Микрофон", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            if (groupCall.isMyMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = groupCall.isCameraEnabled,
                    onClick = { onToggleCamera(!groupCall.isCameraEnabled) },
                    label = { Text(if (groupCall.isCameraEnabled) "Камера вкл" else "Камера", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            if (groupCall.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = groupCall.isScreenSharing,
                    onClick = { onToggleScreenShare(!groupCall.isScreenSharing) },
                    label = { Text(if (groupCall.isScreenSharing) "Стоп экран" else "Экран", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            if (groupCall.isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = groupCall.isNoiseSuppressionEnabled,
                    onClick = { onToggleNoiseSuppression(!groupCall.isNoiseSuppressionEnabled) },
                    label = { Text(if (groupCall.isNoiseSuppressionEnabled) "Шумодав вкл" else "Шумодав", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onLeave,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.leaveVoiceChat)
                }
                if (groupCall.canEndCall) {
                    Button(
                        onClick = onEndCall,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.endCall)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}


@Composable
fun ContactPickerDialog(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onSelectContact: (UserProfileUi) -> Unit
) {
    var contacts by remember { mutableStateOf<List<UserProfileUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        contacts = onFetchContacts()
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.sendContact) },
        text = {
            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (contacts.isEmpty()) {
                Text(strings.noChatsTitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(contacts, key = { it.id }) { contact ->
                        val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectContact(contact) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(title = fullName, localPath = contact.avatarLocalPath, size = 38.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(fullName, style = MaterialTheme.typography.bodyLarge)
                                if (contact.phoneNumber.isNotBlank()) {
                                    Text(
                                        contact.phoneNumber,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun CreateFolderDialog(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onCreate: (title: String, groups: Boolean, channels: Boolean, contacts: Boolean, bots: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var incGroups by remember { mutableStateOf(true) }
    var incChannels by remember { mutableStateOf(true) }
    var incContacts by remember { mutableStateOf(true) }
    var incBots by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createFolder) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.foldersLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = incGroups, onCheckedChange = { incGroups = it })
                    Text(strings.groups)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = incChannels, onCheckedChange = { incChannels = it })
                    Text(strings.channels)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = incContacts, onCheckedChange = { incContacts = it })
                    Text(strings.contacts)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = incBots, onCheckedChange = { incBots = it })
                    Text("Боты")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title.trim(), incGroups, incChannels, incContacts, incBots) },
                enabled = title.isNotBlank()
            ) { Text(strings.createFolder) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
