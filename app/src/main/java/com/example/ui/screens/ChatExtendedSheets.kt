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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Topic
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ForumTopicUi
import com.example.data.GroupCallUi
import com.example.data.MessageItemUi
import com.example.data.TdLibMappers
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
    onApplyFormat: (TextEntityKind) -> Unit,
    onClearFormats: () -> Unit,
    onOpenScheduleDialog: () -> Unit,
    strings: FluxStrings
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(onClick = { onApplyFormat(TextEntityKind.BOLD) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.FormatBold, contentDescription = "Bold", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { onApplyFormat(TextEntityKind.ITALIC) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { onApplyFormat(TextEntityKind.UNDERLINE) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.FormatUnderlined, contentDescription = "Underline", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { onApplyFormat(TextEntityKind.STRIKETHROUGH) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.FormatStrikethrough, contentDescription = "Strike", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { onApplyFormat(TextEntityKind.CODE) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Code, contentDescription = "Code", modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = { onApplyFormat(TextEntityKind.SPOILER) }, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.HideSource, contentDescription = strings.spoilerLabel, modifier = Modifier.size(18.dp))
        }
        if (entitiesCount > 0) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.clickable(onClick = onClearFormats)
            ) {
                Text(
                    text = "Aa ×$entitiesCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier
                .clickable(onClick = onOpenScheduleDialog)
                .testTag("chat_schedule_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = strings.scheduleMessage, modifier = Modifier.size(15.dp))
                Text(strings.scheduleMessage, style = MaterialTheme.typography.labelSmall)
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
    onSendComment: (threadChatId: Long, threadId: Long, text: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var threadChatId by remember { mutableStateOf<Long?>(null) }
    var comments by remember { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var commentText by remember { mutableStateOf("") }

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

    ModalBottomSheet(onDismissRequest = onDismiss, contentWindowInsets = { WindowInsets(0) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "${strings.commentsLabel} (${comments.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (postMessage.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = postMessage.text,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (comments.isEmpty()) {
                        item {
                            Text(
                                text = "Комментариев пока нет",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        items(comments, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.senderName.ifBlank { "Пользователь" },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = TdLibMappers.formatTimestamp(item.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (item.text.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        RichFormattedMessageText(
                                            text = item.text,
                                            entities = item.entities,
                                            baseStyle = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            linkColor = MaterialTheme.colorScheme.primary,
                                            strings = strings
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    placeholder = { Text(strings.messagePlaceholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val txt = commentText.trim()
                        val targetCid = threadChatId ?: chatId
                        if (txt.isNotBlank()) {
                            onSendComment(targetCid, postMessage.id, txt)
                            commentText = ""
                            scope.launch { reload() }
                        }
                    },
                    enabled = commentText.isNotBlank(),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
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
    onLeave: () -> Unit,
    onEndCall: () -> Unit
) {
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
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${groupCall.participantCount} ${strings.members}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(groupCall.participants) { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FluxAvatar(
                                title = p.name,
                                localPath = p.avatarPath,
                                size = 40.dp,
                                isOnline = p.isSpeaking
                            )
                            Column {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (p.isSpeaking) {
                                    Text("говорит…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        Icon(
                            imageVector = if (p.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (p.isMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onToggleMyMute(!groupCall.isMyMuted) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(if (groupCall.isMyMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (groupCall.isMyMuted) strings.unmute else strings.mute)
                }
                OutlinedButton(
                    onClick = onLeave,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.leaveVoiceChat)
                }
            }
            OutlinedButton(
                onClick = onEndCall,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.endCall)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun SecretChatTimerDialog(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSelectSeconds: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.autoDeleteTimer) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    0 to "Выкл.",
                    5 to "5 секунд",
                    60 to "1 минута",
                    3600 to "1 час",
                    86400 to "1 день",
                    604800 to "1 неделя"
                ).forEach { (sec, label) ->
                    OutlinedButton(
                        onClick = { onSelectSeconds(sec) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(label) }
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
