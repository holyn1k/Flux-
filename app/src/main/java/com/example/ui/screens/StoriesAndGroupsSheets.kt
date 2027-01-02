package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveModerator
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.AdminPermissionsUi
import com.example.data.ChatMemberUi
import com.example.data.JoinRequestUi
import com.example.data.MaxUiHelpers
import com.example.data.StoryStatsUi
import com.example.data.UserProfileUi
import com.example.ui.components.FluxAvatar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryStatsBottomSheet(
    storyId: Long,
    initialStats: StoryStatsUi? = null,
    onDismiss: () -> Unit,
    onLoadStats: suspend () -> StoryStatsUi
) {
    val scope = rememberCoroutineScope()
    var loading by remember(storyId) { mutableStateOf(initialStats == null) }
    var stats by remember(storyId) { mutableStateOf(initialStats) }

    LaunchedEffect(storyId) {
        if (stats == null) loading = true
        val fresh = runCatching { onLoadStats() }.getOrNull()
        if (fresh != null) {
            stats = fresh
        }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("story_stats_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Статистика истории",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (!loading) {
                                scope.launch {
                                    loading = true
                                    runCatching { onLoadStats() }.onSuccess { stats = it }
                                    loading = false
                                }
                            }
                        },
                        modifier = Modifier.testTag("story_stats_refresh_button")
                    ) {
                        Icon(
                            androidx.compose.material.icons.Icons.Rounded.Refresh,
                            contentDescription = "Обновить"
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                    }
                }
            }

            if (loading && stats == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val st = stats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Column {
                                Text(
                                    text = "${st?.viewsCount ?: 0}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Просмотры",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Column {
                                Text(
                                    text = "${st?.reactionsCount ?: 0}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "Реакции",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }

                val viewers = st?.viewers.orEmpty()
                val groupedReactions = remember(viewers) {
                    viewers.mapNotNull { it.reactionEmoji.takeIf(String::isNotBlank) }
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                }
                if (groupedReactions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupedReactions.forEach { (emoji, count) ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    com.example.ui.components.AppleEmojiIcon(emoji = emoji, size = 18.dp)
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                if (viewers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Пока нет просмотров",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(viewers, key = { it.userId }) { viewer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FluxAvatar(
                                    title = viewer.displayName,
                                    localPath = viewer.avatarPath,
                                    size = 42.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    com.example.ui.components.AppleEmojiText(
                                        text = viewer.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (viewer.viewedAtSec > 0L) {
                                        Text(
                                            text = MaxUiHelpers.formatTimestamp(viewer.viewedAtSec.toInt()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (viewer.reactionEmoji.isNotBlank()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            com.example.ui.components.AppleEmojiIcon(
                                                emoji = viewer.reactionEmoji,
                                                size = 20.dp
                                            )
                                        }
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

@Composable
fun EditStoryCaptionDialog(
    initialCaption: String,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var caption by remember(initialCaption) { mutableStateOf(initialCaption) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Редактировать историю") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Подпись к истории") },
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_story_caption_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        onSave(caption.trim())
                        saving = false
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_story_caption_button")
            ) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Сохранить")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPermissionsEditorSheet(
    member: ChatMemberUi,
    isChannel: Boolean,
    onDismiss: () -> Unit,
    onSave: suspend (isAdmin: Boolean, permissions: AdminPermissionsUi) -> Unit
) {
    val scope = rememberCoroutineScope()
    val initial = remember(member) {
        val isExistingAdmin = member.isAdmin || member.permissionsBitmask != 0
        if (member.permissionsBitmask != 0) {
            AdminPermissionsUi.fromBitmask(member.permissionsBitmask, member.customTitle)
        } else if (isExistingAdmin) {
            AdminPermissionsUi(customTitle = member.customTitle)
        } else {
            AdminPermissionsUi()
        }
    }
    var canPost by remember(member) { mutableStateOf(initial.canPostMessages) }
    var canDelete by remember(member) { mutableStateOf(initial.canDeleteMessages) }
    var canBan by remember(member) { mutableStateOf(initial.canBanUsers) }
    var canPin by remember(member) { mutableStateOf(initial.canPinMessages) }
    var canInvite by remember(member) { mutableStateOf(initial.canInviteUsers) }
    var canAddAdmins by remember(member) { mutableStateOf(initial.canAddAdmins) }
    var canChangeInfo by remember(member) { mutableStateOf(initial.canChangeInfo) }
    var customTitle by remember(member) { mutableStateOf(initial.customTitle) }
    var saving by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("admin_permissions_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FluxAvatar(title = member.displayName, localPath = member.avatarPath, size = 46.dp, isOnline = member.isOnline)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Права администратора",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = customTitle,
                onValueChange = { customTitle = it.take(24) },
                label = { Text("Должность (необязательно)") },
                placeholder = { Text("Например: Модератор") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_custom_title_input")
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    PermissionToggleRow(
                        title = if (isChannel) "Публикация постов" else "Публикация сообщений",
                        subtitle = "Разрешить отправлять сообщения от имени чата",
                        checked = canPost,
                        onCheckedChange = { canPost = it },
                        testTag = "perm_post_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PermissionToggleRow(
                        title = "Удаление сообщений",
                        subtitle = "Удалять сообщения других участников",
                        checked = canDelete,
                        onCheckedChange = { canDelete = it },
                        testTag = "perm_delete_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PermissionToggleRow(
                        title = "Блокировка участников",
                        subtitle = "Банить и ограничивать пользователей в чате",
                        checked = canBan,
                        onCheckedChange = { canBan = it },
                        testTag = "perm_ban_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PermissionToggleRow(
                        title = "Закрепление сообщений",
                        subtitle = "Закреплять и откреплять важные сообщения",
                        checked = canPin,
                        onCheckedChange = { canPin = it },
                        testTag = "perm_pin_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PermissionToggleRow(
                        title = "Приглашение участников",
                        subtitle = "Добавлять людей и управлять ссылками",
                        checked = canInvite,
                        onCheckedChange = { canInvite = it },
                        testTag = "perm_invite_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PermissionToggleRow(
                        title = "Изменение профиля чата",
                        subtitle = "Менять название, описание и аватар",
                        checked = canChangeInfo,
                        onCheckedChange = { canChangeInfo = it },
                        testTag = "perm_change_info_toggle"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    PermissionToggleRow(
                        title = "Добавление администраторов",
                        subtitle = "Назначать новых администраторов с этими правами",
                        checked = canAddAdmins,
                        onCheckedChange = { canAddAdmins = it },
                        testTag = "perm_add_admins_toggle"
                    )
                }
            }

            Button(
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        onSave(
                            true,
                            AdminPermissionsUi(
                                canPostMessages = canPost,
                                canDeleteMessages = canDelete,
                                canBanUsers = canBan,
                                canPinMessages = canPin,
                                canInviteUsers = canInvite,
                                canAddAdmins = canAddAdmins,
                                canChangeInfo = canChangeInfo,
                                customTitle = customTitle.trim()
                            )
                        )
                        saving = false
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_admin_permissions_button")
            ) {
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Сохранить права")
                }
            }

            if (member.roleLabel.isNotBlank()) {
                OutlinedButton(
                    enabled = !saving,
                    onClick = {
                        scope.launch {
                            saving = true
                            onSave(false, AdminPermissionsUi())
                            saving = false
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("revoke_admin_button")
                ) {
                    Icon(Icons.Rounded.RemoveModerator, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Снять с должности администратора")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PermissionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatJoinRequestsSheet(
    chatId: Long,
    onDismiss: () -> Unit,
    onLoadRequests: suspend (Long) -> List<JoinRequestUi>,
    onHandleRequest: suspend (Long, Long, Boolean) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var loading by remember(chatId) { mutableStateOf(true) }
    var requests by remember(chatId) { mutableStateOf<List<JoinRequestUi>>(emptyList()) }
    var busyUserId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(chatId) {
        loading = true
        requests = onLoadRequests(chatId)
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("chat_join_requests_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Заявки на вступление (${requests.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (requests.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Активных заявок на вступление нет",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(requests, key = { it.userId }) { req ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FluxAvatar(
                                        title = req.displayName,
                                        localPath = req.avatarPath,
                                        size = 42.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.displayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOfNotNull(
                                            req.username.takeIf(String::isNotBlank),
                                            req.note.takeIf(String::isNotBlank),
                                            req.requestedAtSec.takeIf { it > 0L }?.let { MaxUiHelpers.formatTimestamp(it.toInt()) }
                                        ).joinToString(" • ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        enabled = busyUserId != req.userId,
                                        onClick = {
                                            scope.launch {
                                                busyUserId = req.userId
                                                onHandleRequest(chatId, req.userId, true)
                                                requests = requests.filterNot { it.userId == req.userId }
                                                busyUserId = null
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Принять")
                                    }
                                    OutlinedButton(
                                        enabled = busyUserId != req.userId,
                                        onClick = {
                                            scope.launch {
                                                busyUserId = req.userId
                                                onHandleRequest(chatId, req.userId, false)
                                                requests = requests.filterNot { it.userId == req.userId }
                                                busyUserId = null
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Отклонить")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatBanListSheet(
    chatId: Long,
    onDismiss: () -> Unit,
    onLoadBanned: suspend (Long) -> List<ChatMemberUi>,
    onUnbanUser: suspend (Long, Long) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var loading by remember(chatId) { mutableStateOf(true) }
    var banned by remember(chatId) { mutableStateOf<List<ChatMemberUi>>(emptyList()) }
    var busyUserId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(chatId) {
        loading = true
        banned = onLoadBanned(chatId)
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("chat_ban_list_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = "Чёрный список чата (${banned.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (banned.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "В чёрном списке чата никого нет",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(banned, key = { it.userId }) { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(
                                title = user.displayName,
                                localPath = user.avatarPath,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Заблокирован в чате",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            OutlinedButton(
                                enabled = busyUserId != user.userId,
                                onClick = {
                                    scope.launch {
                                        busyUserId = user.userId
                                        onUnbanUser(chatId, user.userId)
                                        banned = banned.filterNot { it.userId == user.userId }
                                        busyUserId = null
                                    }
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Разбанить")
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupChannelWizardSheet(
    initialIsChannel: Boolean,
    contacts: List<UserProfileUi>,
    onDismiss: () -> Unit,
    onCreate: suspend (
        title: String,
        description: String,
        isChannel: Boolean,
        isPublic: Boolean,
        publicLink: String,
        memberIds: List<Long>,
        avatarUri: Uri?
    ) -> Long?,
    onCreated: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isChannel by remember(initialIsChannel) { mutableStateOf(initialIsChannel) }
    var isPublic by remember(initialIsChannel) { mutableStateOf(initialIsChannel) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var publicSlug by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedMemberIds = remember { mutableStateListOf<Long>() }
    var creating by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var pendingCropGroupAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCropGroupAvatarUri = uri
    }

    pendingCropGroupAvatarUri?.let { rawUri ->
        com.example.ui.components.AvatarCropDialog(
            sourceUri = rawUri,
            title = if (isChannel) "Аватар канала" else "Аватар группы",
            onDismiss = { pendingCropGroupAvatarUri = null },
            onCropped = { croppedUri ->
                pendingCropGroupAvatarUri = null
                avatarUri = croppedUri
            }
        )
    }

    val filteredContacts = remember(contacts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) contacts else contacts.filter {
            it.fullName.contains(q, ignoreCase = true) ||
                it.username.contains(q, ignoreCase = true) ||
                it.phoneNumber.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!creating) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("create_group_channel_wizard"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isChannel) "Создать канал" else "Создать группу",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(enabled = !creating, onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            // Kind selector: Group vs Channel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isChannel,
                    onClick = { isChannel = false },
                    label = { Text("Группа") },
                    leadingIcon = { Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wizard_kind_group")
                )
                FilterChip(
                    selected = isChannel,
                    onClick = { isChannel = true },
                    label = { Text("Канал") },
                    leadingIcon = { Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wizard_kind_channel")
                )
            }

            // Avatar + Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                        .clickable {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        .testTag("wizard_avatar_picker"),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarUri != null) {
                        Image(
                            painter = rememberAsyncImagePainter(model = avatarUri),
                            contentDescription = "Аватар",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AddAPhoto,
                            contentDescription = "Выбрать аватар",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = null
                    },
                    label = { Text(if (isChannel) "Название канала" else "Название группы") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wizard_title_input")
                )
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание (необязательно)") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wizard_description_input")
            )

            // Privacy selector: Public vs Private
            Text(
                text = "Тип доступа",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = isPublic,
                    onClick = { isPublic = true },
                    label = { Text("Публичный") },
                    leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wizard_privacy_public")
                )
                FilterChip(
                    selected = !isPublic,
                    onClick = { isPublic = false },
                    label = { Text("Частный") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wizard_privacy_private")
                )
            }

            if (isPublic) {
                OutlinedTextField(
                    value = publicSlug,
                    onValueChange = { raw ->
                        publicSlug = raw.filter { it.isLetterOrDigit() || it == '_' }.take(32)
                    },
                    label = { Text("Публичная ссылка (необязательно)") },
                    prefix = { Text("max.ru/") },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wizard_public_link_input")
                )
            } else {
                Text(
                    text = "Присоединиться можно только по приглашению или ссылке-приглашению.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            // Initial members multi-select
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Начальные участники (${selectedMemberIds.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (selectedMemberIds.isNotEmpty()) {
                    TextButton(onClick = { selectedMemberIds.clear() }) {
                        Text("Сбросить")
                    }
                }
            }

            if (selectedMemberIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedMemberIds.forEach { uid ->
                        val name = contacts.firstOrNull { it.id == uid }?.fullName ?: "ID $uid"
                        InputChip(
                            selected = true,
                            onClick = { selectedMemberIds.remove(uid) },
                            label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Поиск контактов") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (filteredContacts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Контакты не найдены",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        items(filteredContacts, key = { it.id }) { contact ->
                            val selected = contact.id in selectedMemberIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (selected) selectedMemberIds.remove(contact.id)
                                        else selectedMemberIds.add(contact.id)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FluxAvatar(
                                    title = contact.fullName,
                                    localPath = contact.avatarLocalPath,
                                    size = 38.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (contact.username.isNotBlank()) {
                                        Text(
                                            text = contact.username,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Выбран",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                enabled = !creating && title.isNotBlank(),
                onClick = {
                    scope.launch {
                        creating = true
                        errorText = null
                        val createdId = onCreate(
                            title.trim(),
                            description.trim(),
                            isChannel,
                            isPublic,
                            if (isPublic) publicSlug.trim() else "",
                            selectedMemberIds.toList(),
                            avatarUri
                        )
                        creating = false
                        if (createdId != null && createdId != 0L) {
                            onCreated(createdId)
                        } else {
                            errorText = "Не удалось создать ${if (isChannel) "канал" else "группу"}. Попробуйте ещё раз."
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("wizard_create_submit_button")
            ) {
                if (creating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Создание...")
                } else {
                    Text(if (isChannel) "Создать канал" else "Создать группу")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
