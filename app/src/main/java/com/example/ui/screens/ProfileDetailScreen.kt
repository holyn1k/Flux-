package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RemoveModerator
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import com.example.data.AdminPermissionsUi
import com.example.data.ChatFullProfileUi
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.ChatMemberUi
import com.example.data.JoinRequestUi
import com.example.data.MaxUiHelpers
import com.example.data.UserFullProfileUi
import com.example.data.UserStatusUi
import com.example.localization.FluxStrings
import androidx.compose.ui.graphics.Brush
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxFlowEntrance
import androidx.compose.runtime.collectAsState
import com.example.ui.components.FluxIcons
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxVerifiedBadge
import com.flux.shared.badges.FluxBadgesService
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileDetailScreen(
    chatId: Long,
    strings: FluxStrings,
    onBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onCreatePrivateChat: suspend (Long) -> Long?,
    onFetchChatProfile: suspend (Long) -> ChatFullProfileUi?,
    onFetchUserProfile: suspend (Long) -> UserFullProfileUi?,
    onFetchCommonGroups: suspend (Long) -> List<ChatItemUi>,
    onFetchChatMembers: suspend (Long) -> List<ChatMemberUi>,
    onStartCall: (Long, Boolean) -> Unit,
    onToggleMute: (Long, Boolean) -> Unit,
    onLeaveOrDelete: (Long) -> Unit,
    onAddOrEditContact: suspend (Long, String, String, String) -> Result<Unit>,
    onSetBlocked: suspend (Long, Boolean) -> Result<Unit>,
    onStartOrJoinVoiceChat: (Long, String) -> Unit = { _, _ -> },
    onUpdateChatDetails: (Long, String, String) -> Unit = { _, _, _ -> },
    onFetchContacts: suspend () -> List<com.example.data.UserProfileUi> = { emptyList() },
    onAddChatMember: (Long, Long) -> Unit = { _, _ -> },
    onRemoveChatMember: (Long, Long) -> Unit = { _, _ -> },
    onSetChatMemberAdmin: (Long, Long, Boolean) -> Unit = { _, _, _ -> },
    onUpdateChatMemberAdminPermissions: suspend (Long, Long, Boolean, AdminPermissionsUi) -> Boolean = { _, _, _, _ -> false },
    onFetchChatBannedMembers: suspend (Long) -> List<ChatMemberUi> = { emptyList() },
    onBanChatMember: suspend (Long, Long, Boolean) -> Boolean = { _, _, _ -> false },
    onFetchChatJoinRequests: suspend (Long) -> List<JoinRequestUi> = { emptyList() },
    onHandleChatJoinRequest: suspend (Long, Long, Boolean) -> Boolean = { _, _, _ -> false },
    onRevokeInviteLink: (Long) -> Unit = {},
    onSetChatNoForwards: (Long, Boolean) -> Unit = { _, _ -> },
    onSavePhoto: suspend (String) -> Boolean = { false },
    onShowToast: (String) -> Unit,
    onSubscribeChannel: ((Long, String) -> Unit)? = null,
    onUnsubscribeChannel: ((Long) -> Unit)? = null,
    initialUserId: Long = 0L
) {
    val badgesSnap by FluxBadgesService.snapshot.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var chatProfile by remember(chatId, initialUserId) { mutableStateOf<ChatFullProfileUi?>(null) }
    var userProfile by remember(chatId, initialUserId) { mutableStateOf<UserFullProfileUi?>(null) }
    var commonGroups by remember(chatId, initialUserId) { mutableStateOf<List<ChatItemUi>>(emptyList()) }
    var members by remember(chatId, initialUserId) { mutableStateOf<List<ChatMemberUi>>(emptyList()) }
    var loading by remember(chatId, initialUserId) { mutableStateOf(true) }

    var showAvatarPreview by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showEditGroupDialog by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var editingAdminMember by remember { mutableStateOf<ChatMemberUi?>(null) }
    var showJoinRequestsSheet by remember { mutableStateOf(false) }
    var showBanListSheet by remember { mutableStateOf(false) }
    var showProfileMoreMenu by remember { mutableStateOf(false) }
    var availableContacts by remember { mutableStateOf<List<com.example.data.UserProfileUi>>(emptyList()) }
    var pendingCallArgs by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingCallArgs
        pendingCallArgs = null
        if (granted && pending != null) {
            onStartCall(pending.first, pending.second)
        } else if (!granted) {
            onShowToast(strings.micPermissionNeeded)
        }
    }

    fun startCallWithPermission(userId: Long, isVideo: Boolean) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartCall(userId, isVideo)
        } else {
            pendingCallArgs = userId to isVideo
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    suspend fun reload() {
        loading = true
        val cp = if (chatId != 0L) onFetchChatProfile(chatId) else null
        if (cp != null) {
            chatProfile = cp
        }
        val activeCp = cp ?: chatProfile
        val isGroupLike = activeCp != null && (
            activeCp.kind == ChatKind.GROUP ||
            activeCp.kind == ChatKind.SUPERGROUP ||
            activeCp.kind == ChatKind.CHANNEL
        )
        if (isGroupLike) {
            userProfile = null
            members = onFetchChatMembers(chatId)
        } else {
            val uid = activeCp?.peerUserId?.takeIf { it > 0L } ?: initialUserId.takeIf { it > 0L }
            if (uid != null && uid > 0L) {
                val fetchedUser = onFetchUserProfile(uid)
                if (fetchedUser != null) {
                    userProfile = fetchedUser
                }
                commonGroups = onFetchCommonGroups(uid)
            }
        }
        loading = false
    }

    LaunchedEffect(chatId, initialUserId) {
        reload()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        val glassSurface = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
        val glassBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        val cp = chatProfile
        val up = userProfile

        if (loading && cp == null && up == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Hero avatar + title + status (Screenshots 2, 3, 6)
            item {
                FluxFlowEntrance(delayMs = 30, offsetYDp = 20f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(vertical = 18.dp, horizontal = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val isUserOnline = up?.status == UserStatusUi.ONLINE && up.isBot != true
                            val heroPhotos = remember(up?.photoUrls, up?.avatarLocalPath, cp?.photoUrls, cp?.avatarLocalPath) {
                                buildList {
                                    up?.photoUrls?.forEach { if (it.isNotBlank() && it !in this) add(it) }
                                    up?.avatarLocalPath?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
                                    cp?.photoUrls?.forEach { if (it.isNotBlank() && it !in this) add(it) }
                                    cp?.avatarLocalPath?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
                                }
                            }
                            Box(contentAlignment = Alignment.BottomCenter) {
                                FluxAvatar(
                                    title = cpTitleFallback(cp, up, strings.profile),
                                    localPath = heroPhotos.firstOrNull() ?: cp?.avatarLocalPath,
                                    size = 104.dp,
                                    isOnline = isUserOnline,
                                    isSavedMessages = cp?.kind == ChatKind.SAVED_MESSAGES,
                                    modifier = Modifier.clickable(enabled = heroPhotos.isNotEmpty()) {
                                        showAvatarPreview = true
                                    }
                                )
                                if (heroPhotos.size > 1) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Text(
                                            text = "${heroPhotos.size} фото",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            val resolvedPeerUid = up?.userId ?: cp?.peerUserId ?: initialUserId.takeIf { it > 0L }
                            val isPeerBannedInFlux = resolvedPeerUid != null && badgesSnap.users[resolvedPeerUid.toString()]?.banned == true
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = cpTitleFallback(cp, up, strings.profile),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                if (cp?.isVerified == true || up?.isVerified == true) {
                                    FluxVerifiedBadge(
                                        size = 20.dp,
                                        contentDescription = strings.verifiedBadgeLabel
                                    )
                                }
                                FluxBadge(
                                    userId = resolvedPeerUid,
                                    fallbackId = cp?.chatId ?: chatId.takeIf { it != 0L },
                                    displayName = cpTitleFallback(cp, up, ""),
                                    size = 20.dp
                                )
                            }
                            if (isPeerBannedInFlux) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("profile_banned_in_flux_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = FluxIcons.Block,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Заблокирован в Flux",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            val sub = when {
                                up != null && up.isBot -> "Бот"
                                up != null -> MaxUiHelpers.formatLastSeen(up.lastSeenSeconds, up.status, strings)
                                cp?.kind == ChatKind.CHANNEL -> buildString {
                                    append("${cp.memberCount} ${strings.subscribers}")
                                    if (cp.isSubscribed) append(" • Вы подписаны")
                                }
                                cp != null -> "${cp.memberCount} ${strings.members}"
                                else -> ""
                            }
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUserOnline) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 4 Equal Frosted Glass Action Cards Row (Screenshots 2 & 3)
            item {
                FluxFlowEntrance(delayMs = 95, offsetYDp = 18f) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProfileActionPill(
                            icon = FluxIcons.ChatBubbleFilled,
                            label = "Чат",
                            onClick = {
                                if (chatId != 0L) {
                                    onOpenChat(chatId)
                                } else {
                                    val uid = up?.userId ?: initialUserId
                                    if (uid > 0L) {
                                        scope.launch {
                                            val opened = onCreatePrivateChat(uid)
                                            if (opened != null) {
                                                onOpenChat(opened)
                                            } else {
                                                onShowToast("Не удалось открыть чат с пользователем")
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (chatId != 0L) {
                            val muted = cp?.isMuted == true
                            ProfileActionPill(
                                icon = if (muted) FluxIcons.BellOff else FluxIcons.Bell,
                                label = "Звук",
                                isActive = !muted,
                                onClick = {
                                    onToggleMute(chatId, !muted)
                                    chatProfile = cp?.copy(isMuted = !muted)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (up != null && !up.isBot) {
                            ProfileActionPill(
                                icon = FluxIcons.Phone,
                                label = "Звонок",
                                onClick = { startCallWithPermission(up.userId, false) },
                                modifier = Modifier.weight(1f)
                            )
                            ProfileActionPill(
                                icon = FluxIcons.VideoCall,
                                label = "Видео",
                                onClick = { startCallWithPermission(up.userId, true) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (cp != null && (cp.kind == ChatKind.GROUP || cp.kind == ChatKind.SUPERGROUP || cp.kind == ChatKind.CHANNEL)) {
                            ProfileActionPill(
                                icon = Icons.Rounded.GraphicEq,
                                label = strings.voiceChatLabel,
                                onClick = { onStartOrJoinVoiceChat(chatId, cp.title) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Rounded Frosted Info Card with trailing QR icon (Screenshot 2)
            item {
                val targetId = up?.userId?.takeIf { it != 0L } ?: chatId
                val idLabel = if (up != null) "ID пользователя" else "ID чата"
                val hasInfo = targetId != 0L ||
                    up?.phoneNumber?.isNotBlank() == true ||
                    cp?.username?.isNotBlank() == true ||
                    cp?.description?.isNotBlank() == true ||
                    cp?.inviteLink?.isNotBlank() == true ||
                    up?.birthdate != null
                if (hasInfo) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(0.75.dp, glassBorder),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (cp != null && cp.username.isNotBlank()) {
                                ProfileInfoRow(
                                    label = "Имя пользователя",
                                    value = if (cp.username.startsWith("@")) cp.username else "@${cp.username}",
                                    trailingIcon = FluxIcons.QrCode,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(cp.username))
                                        onShowToast(strings.copiedToast)
                                    }
                                )
                            }
                            if (up != null && up.phoneNumber.isNotBlank()) {
                                ProfileInfoRow(
                                    label = "Телефон",
                                    value = up.phoneNumber,
                                    trailingIcon = if (cp?.username.isNullOrBlank()) FluxIcons.QrCode else FluxIcons.Copy,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(up.phoneNumber))
                                        onShowToast(strings.copiedToast)
                                    }
                                )
                            }
                            if (targetId != 0L) {
                                ProfileInfoRow(
                                    label = idLabel,
                                    value = targetId.toString(),
                                    trailingIcon = FluxIcons.Copy,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(targetId.toString()))
                                        onShowToast("ID скопирован: $targetId")
                                    }
                                )
                            }
                            if (up?.birthdate != null) {
                                val bd = up.birthdate
                                val bdStr = if (bd.year > 0) "%02d.%02d.%04d".format(bd.day, bd.month, bd.year)
                                else "%02d.%02d".format(bd.day, bd.month)
                                ProfileInfoRow(label = strings.birthdateLabel, value = bdStr)
                            }
                            if (cp != null && cp.description.isNotBlank()) {
                                ProfileInfoRow(label = "О себе / Описание", value = cp.description)
                            }
                            if (cp != null && cp.inviteLink.isNotBlank()) {
                                ProfileInfoRow(
                                    label = strings.inviteLinkLabel,
                                    value = cp.inviteLink,
                                    trailingIcon = FluxIcons.QrCode,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(cp.inviteLink))
                                        onShowToast(strings.copiedToast)
                                    }
                                )
                            }
                            if (cp != null && cp.canEditInfo && (cp.kind == ChatKind.GROUP || cp.kind == ChatKind.SUPERGROUP || cp.kind == ChatKind.CHANNEL)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showEditGroupDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).testTag("profile_admin_edit_button")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Управление", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onRevokeInviteLink(chatId)
                                            onShowToast("Ссылка обновлена")
                                            scope.launch { reload() }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).testTag("profile_admin_revoke_link_button")
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Новая ссылка", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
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
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Запретить копирование",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Блокирует копирование, пересылку и сохранение контента",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = cp.noForwards,
                                            onCheckedChange = { enabled ->
                                                chatProfile = cp.copy(noForwards = enabled)
                                                onSetChatNoForwards(chatId, enabled)
                                            },
                                            modifier = Modifier.testTag("profile_no_forwards_switch")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full-width Frosted Add Contact Card (Screenshot 2)
            if (up != null && !up.isBot) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                        border = BorderStroke(0.75.dp, glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { showContactDialog = true }
                            .testTag("profile_add_contact_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = if (up.isContact) FluxIcons.Edit else FluxIcons.PersonAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (up.isContact) strings.editContact else strings.addToContacts,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else if (cp != null && (cp.kind == ChatKind.GROUP || cp.kind == ChatKind.SUPERGROUP || cp.kind == ChatKind.CHANNEL)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (cp.inviteLink.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, cp.inviteLink)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, cp.title))
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Поделиться")
                            }
                        }
                        if (cp.kind == ChatKind.CHANNEL && !cp.isSubscribed) {
                            Button(
                                onClick = {
                                    onSubscribeChannel?.invoke(chatId, cp.inviteLink)
                                    chatProfile = cp.copy(isSubscribed = true)
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_subscribe_channel_button")
                            ) {
                                Text("Подписаться", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    if (cp.kind == ChatKind.CHANNEL && onUnsubscribeChannel != null) {
                                        onUnsubscribeChannel(chatId)
                                        chatProfile = cp.copy(isSubscribed = false)
                                    } else {
                                        onLeaveOrDelete(chatId)
                                        onBack()
                                    }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_leave_or_unsubscribe_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (cp.kind == ChatKind.CHANNEL) "Отписаться" else strings.leaveChatAction)
                            }
                        }
                    }
                    if (cp.canEditInfo) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showJoinRequestsSheet = true }
                                    .testTag("profile_join_requests_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Заявки",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showBanListSheet = true }
                                    .testTag("profile_ban_list_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Block,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Чёрный список",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Common Groups for users, Members for groups
            if (up != null) {
                item {
                    Text(
                        text = "${strings.commonGroups} (${commonGroups.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (commonGroups.isEmpty()) {
                    item {
                        Text(
                            text = "Нет общих групп",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(commonGroups, key = { it.id }) { grp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChat(grp.id) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(title = grp.title, localPath = grp.avatarLocalPath, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(grp.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else if (cp != null && (cp.kind == ChatKind.GROUP || cp.kind == ChatKind.SUPERGROUP || (cp.kind == ChatKind.CHANNEL && (cp.canEditInfo || members.isNotEmpty())) || members.isNotEmpty())) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.members} (${members.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (cp.canEditInfo || cp.kind != ChatKind.CHANNEL) {
                                TextButton(
                                    onClick = {
                                        showAddMemberDialog = true
                                        scope.launch { availableContacts = onFetchContacts() }
                                    },
                                    modifier = Modifier.testTag("profile_add_member_button")
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Добавить")
                                }
                            }
                            TextButton(
                                onClick = { scope.launch { reload() } },
                                modifier = Modifier.testTag("profile_refresh_members_button")
                            ) {
                                Text("Обновить")
                            }
                        }
                    }
                }
                if (loading && members.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                } else if (members.isEmpty()) {
                    item {
                        Text(
                            text = "Список участников пока не загружен. Нажмите «Обновить».",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(members, key = { it.userId }) { m ->
                        var memberMenuExpanded by remember(m.userId) { mutableStateOf(false) }
                        val isOwnerRole = m.roleLabel.equals("OWNER", ignoreCase = true) || m.roleLabel.contains("Владелец", ignoreCase = true)
                        val isAdminRole = m.roleLabel.isNotBlank()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val cid = onCreatePrivateChat(m.userId)
                                        if (cid != null) onOpenChat(cid)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(title = m.displayName, localPath = m.avatarPath, size = 42.dp, isOnline = m.isOnline)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(m.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    FluxBadge(
                                        userId = m.userId,
                                        displayName = m.displayName,
                                        size = 16.dp
                                    )
                                }
                            }
                            if (m.roleLabel.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = m.roleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (cp.canEditInfo && !isOwnerRole) {
                                Box {
                                    IconButton(
                                        onClick = { memberMenuExpanded = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Управление участником",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = memberMenuExpanded,
                                        onDismissRequest = { memberMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Настроить права админа") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                memberMenuExpanded = false
                                                editingAdminMember = m
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (isAdminRole) "Снять права админа" else "Быстро назначить админом") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isAdminRole) Icons.Rounded.RemoveModerator else Icons.Rounded.AdminPanelSettings,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                memberMenuExpanded = false
                                                val promote = !isAdminRole
                                                onSetChatMemberAdmin(chatId, m.userId, promote)
                                                members = members.map {
                                                    if (it.userId == m.userId) it.copy(roleLabel = if (promote) "Админ" else "") else it
                                                }
                                                onShowToast(if (promote) "Назначен администратором" else "Права администратора сняты")
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Заблокировать в чате", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Block,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                memberMenuExpanded = false
                                                scope.launch {
                                                    onBanChatMember(chatId, m.userId, true)
                                                    members = members.filterNot { it.userId == m.userId }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Удалить участника", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.PersonRemove,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                memberMenuExpanded = false
                                                onRemoveChatMember(chatId, m.userId)
                                                members = members.filterNot { it.userId == m.userId }
                                                onShowToast("Участник удалён")
                                            }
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

            // Floating Liquid-Glass Top Header (Back + More with frosted menu — Screenshots 2, 3, 6)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = glassSurface,
                    border = BorderStroke(1.dp, glassBorder),
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_back_button")
                    ) {
                        Icon(
                            imageVector = FluxIcons.Back,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                val hasGroupActions = cp != null && (
                    cp.kind == ChatKind.GROUP ||
                    cp.kind == ChatKind.SUPERGROUP ||
                    cp.kind == ChatKind.CHANNEL
                )
                val hasUserActions = up != null && !up.isBot
                if (hasGroupActions || hasUserActions) {
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = glassSurface,
                            border = BorderStroke(1.dp, glassBorder),
                            shadowElevation = 4.dp
                        ) {
                            IconButton(
                                onClick = { showProfileMoreMenu = true },
                                modifier = Modifier.testTag("profile_more_button")
                            ) {
                                Icon(
                                    imageVector = FluxIcons.MoreVert,
                                    contentDescription = strings.moreLabel,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showProfileMoreMenu,
                            onDismissRequest = { showProfileMoreMenu = false },
                            shape = RoundedCornerShape(22.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
                        ) {
                            if (up != null && !up.isBot) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (up.isContact) "Изменить контакт" else "Добавить контакт",
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (up.isContact) FluxIcons.Edit else FluxIcons.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showProfileMoreMenu = false
                                        showContactDialog = true
                                    }
                                )
                                val shareLink = up.username.takeIf { it.isNotBlank() }?.let { "https://max.ru/$it" }
                                    ?: up.phoneNumber.takeIf { it.isNotBlank() }
                                if (!shareLink.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Поделиться профилем", fontWeight = FontWeight.Medium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = FluxIcons.Share,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            showProfileMoreMenu = false
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareLink)
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Поделиться"))
                                        }
                                    )
                                }
                                val avatarUrlToSave = up.photoUrls.firstOrNull().orEmpty()
                                    .ifBlank { up.avatarLocalPath.orEmpty() }
                                    .ifBlank { cp?.photoUrls?.firstOrNull().orEmpty() }
                                    .ifBlank { cp?.avatarLocalPath.orEmpty() }
                                if (avatarUrlToSave.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Сохранить в галерею", fontWeight = FontWeight.Medium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = FluxIcons.SaveGallery,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            showProfileMoreMenu = false
                                            scope.launch {
                                                val ok = onSavePhoto(avatarUrlToSave)
                                                onShowToast(if (ok) "Фото сохранено в галерею" else "Не удалось сохранить фото")
                                            }
                                        }
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (up.isBlocked) "Разблокировать" else "Заблокировать",
                                            color = if (up.isBlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = FluxIcons.Block,
                                            contentDescription = null,
                                            tint = if (up.isBlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showProfileMoreMenu = false
                                        scope.launch {
                                            val targetBlock = !up.isBlocked
                                            val res = onSetBlocked(up.userId, targetBlock)
                                            if (res.isSuccess) {
                                                userProfile = up.copy(isBlocked = targetBlock)
                                                onShowToast(if (targetBlock) "Пользователь заблокирован" else "Пользователь разблокирован")
                                            } else {
                                                onShowToast("Не удалось обновить статус блокировки")
                                            }
                                        }
                                    }
                                )
                            } else if (cp != null) {
                                if (cp.canEditInfo) {
                                    DropdownMenuItem(
                                        text = { Text("Редактировать", fontWeight = FontWeight.Medium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = FluxIcons.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            showProfileMoreMenu = false
                                            showEditGroupDialog = true
                                        }
                                    )
                                }
                                val linkToShare = cp.inviteLink.ifBlank {
                                    cp.username.takeIf { it.isNotBlank() }?.let { "https://max.ru/$it" }.orEmpty()
                                }
                                if (linkToShare.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Поделиться ссылкой", fontWeight = FontWeight.Medium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = FluxIcons.Share,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            showProfileMoreMenu = false
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, linkToShare)
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Поделиться"))
                                        }
                                    )
                                }
                                val groupAvatarUrl = cp.photoUrls.firstOrNull().orEmpty()
                                    .ifBlank { cp.avatarLocalPath.orEmpty() }
                                if (groupAvatarUrl.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Сохранить в галерею", fontWeight = FontWeight.Medium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = FluxIcons.SaveGallery,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            showProfileMoreMenu = false
                                            scope.launch {
                                                val ok = onSavePhoto(groupAvatarUrl)
                                                onShowToast(if (ok) "Фото сохранено в галерею" else "Не удалось сохранить фото")
                                            }
                                        }
                                    )
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (cp.kind == ChatKind.CHANNEL) "Отписаться от канала" else "Покинуть чат",
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = FluxIcons.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        showProfileMoreMenu = false
                                        if (cp.kind == ChatKind.CHANNEL && onUnsubscribeChannel != null) {
                                            onUnsubscribeChannel(chatId)
                                        } else {
                                            onLeaveOrDelete(chatId)
                                        }
                                        onBack()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingAdminMember?.let { targetMember ->
        AdminPermissionsEditorSheet(
            member = targetMember,
            isChannel = chatProfile?.kind == ChatKind.CHANNEL,
            onDismiss = { editingAdminMember = null },
            onSave = { isAdmin, perms ->
                onUpdateChatMemberAdminPermissions(chatId, targetMember.userId, isAdmin, perms)
                val bitmask = if (isAdmin) perms.toMax().toBitmask() else 0
                val newRole = if (isAdmin) perms.customTitle.ifBlank { "Админ" } else ""
                members = members.map {
                    if (it.userId == targetMember.userId) {
                        it.copy(
                            roleLabel = newRole,
                            permissionsBitmask = bitmask,
                            customTitle = if (isAdmin) perms.customTitle else ""
                        )
                    } else it
                }
            }
        )
    }

    if (showJoinRequestsSheet && chatId != 0L) {
        ChatJoinRequestsSheet(
            chatId = chatId,
            onDismiss = { showJoinRequestsSheet = false },
            onLoadRequests = onFetchChatJoinRequests,
            onHandleRequest = { cid, uid, approve ->
                val ok = onHandleChatJoinRequest(cid, uid, approve)
                if (approve) scope.launch { reload() }
                ok
            }
        )
    }

    if (showBanListSheet && chatId != 0L) {
        ChatBanListSheet(
            chatId = chatId,
            onDismiss = { showBanListSheet = false },
            onLoadBanned = onFetchChatBannedMembers,
            onUnbanUser = { cid, uid -> onBanChatMember(cid, uid, false) }
        )
    }

    if (showEditGroupDialog && chatProfile != null) {
        var titleInput by remember(chatProfile) { mutableStateOf(chatProfile?.title.orEmpty()) }
        var descInput by remember(chatProfile) { mutableStateOf(chatProfile?.description.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditGroupDialog = false },
            title = { Text("Редактировать чат") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = descInput,
                        onValueChange = { descInput = it },
                        label = { Text("Описание") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanTitle = titleInput.trim()
                        if (cleanTitle.isNotEmpty()) {
                            onUpdateChatDetails(chatId, cleanTitle, descInput.trim())
                            chatProfile = chatProfile?.copy(title = cleanTitle, description = descInput.trim())
                            onShowToast("Изменения сохранены")
                            showEditGroupDialog = false
                        }
                    }
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditGroupDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showAddMemberDialog) {
        val existingIds = remember(members) { members.map { it.userId }.toSet() }
        val candidates = remember(availableContacts, existingIds) {
            availableContacts.filter { it.id > 0L && it.id !in existingIds }
        }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Добавить участника") },
            text = {
                if (candidates.isEmpty()) {
                    Text("Нет доступных контактов для добавления", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.height(280.dp)) {
                        items(candidates, key = { it.id }) { contact ->
                            val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { contact.username }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddChatMember(chatId, contact.id)
                                        showAddMemberDialog = false
                                        onShowToast("Участник добавлен")
                                        scope.launch { reload() }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FluxAvatar(title = fullName, localPath = contact.avatarLocalPath, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(fullName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddMemberDialog = false }) {
                    Text(strings.close)
                }
            }
        )
    }

    val allProfilePhotos = remember(userProfile?.photoUrls, userProfile?.avatarLocalPath, chatProfile?.photoUrls, chatProfile?.avatarLocalPath) {
        buildList {
            userProfile?.photoUrls?.forEach { if (it.isNotBlank() && it !in this) add(it) }
            userProfile?.avatarLocalPath?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
            chatProfile?.photoUrls?.forEach { if (it.isNotBlank() && it !in this) add(it) }
            chatProfile?.avatarLocalPath?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
        }
    }

    if (showAvatarPreview && allProfilePhotos.isNotEmpty()) {
        com.example.ui.components.FluxZoomablePhotoViewerDialog(
            photoSources = allProfilePhotos,
            initialIndex = 0,
            title = cpTitleFallback(chatProfile, userProfile, strings.profile),
            closeContentDescription = "Закрыть",
            onDismiss = { showAvatarPreview = false },
            onSavePhoto = { currentUrl -> onSavePhoto(currentUrl) }
        )
    }

    if (showContactDialog && userProfile != null) {
        val up = userProfile!!
        var fName by remember { mutableStateOf(up.firstName) }
        var lName by remember { mutableStateOf(up.lastName) }
        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            title = { Text(if (up.isContact) strings.editContact else strings.addToContacts) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = fName,
                        onValueChange = { fName = it },
                        label = { Text(strings.firstName) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = lName,
                        onValueChange = { lName = it },
                        label = { Text(strings.lastName) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            onAddOrEditContact(up.userId, fName, lName, up.phoneNumber).onSuccess {
                                showContactDialog = false
                                reload()
                            }
                        }
                    },
                    enabled = fName.isNotBlank()
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showContactDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun ProfileActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    isActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        color = if (isActive) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProfileInfoRow(
    label: String,
    value: String,
    trailingIcon: ImageVector? = FluxIcons.Copy,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onClick != null && trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun cpTitleFallback(
    chatProfile: ChatFullProfileUi?,
    userProfile: UserFullProfileUi?,
    fallback: String
): String {
    val chatTitle = chatProfile?.title?.takeIf {
        it.isNotBlank() && it != "Чат MAX" && it != "Чат" && !it.startsWith("Чат #")
    }
    if (!chatTitle.isNullOrBlank()) return chatTitle
    val userFullName = userProfile?.fullName?.takeIf { it.isNotBlank() }
    if (!userFullName.isNullOrBlank()) return userFullName
    val username = userProfile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
    if (!username.isNullOrBlank()) return username
    return fallback
}
