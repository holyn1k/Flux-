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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import com.example.data.AvailableGiftUi
import com.example.data.ChatFullProfileUi
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.ChatMemberUi
import com.example.data.ReceivedGiftUi
import com.example.data.TdLibMappers
import com.example.data.UserFullProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.GiftSparkleOverlay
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
    onFetchUserGifts: suspend (Long) -> List<ReceivedGiftUi>,
    onFetchAvailableGifts: suspend () -> List<AvailableGiftUi>,
    onSendGift: suspend (Long, Long, String, Boolean) -> Result<Unit>,
    onStartCall: (Long, Boolean) -> Unit,
    onToggleMute: (Long, Boolean) -> Unit,
    onLeaveOrDelete: (Long) -> Unit,
    onAddOrEditContact: suspend (Long, String, String, String) -> Result<Unit>,
    onSetBlocked: suspend (Long, Boolean) -> Result<Unit>,
    onStartSecretChat: suspend (Long) -> Long? = { null },
    onStartOrJoinVoiceChat: (Long, String) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var chatProfile by remember { mutableStateOf<ChatFullProfileUi?>(null) }
    var userProfile by remember { mutableStateOf<UserFullProfileUi?>(null) }
    var commonGroups by remember { mutableStateOf<List<ChatItemUi>>(emptyList()) }
    var members by remember { mutableStateOf<List<ChatMemberUi>>(emptyList()) }
    var userGifts by remember { mutableStateOf<List<ReceivedGiftUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedSubTab by remember { mutableIntStateOf(0) }

    var showAvatarPreview by remember { mutableStateOf(false) }
    var showContactDialog by remember { mutableStateOf(false) }
    var showGiftSheet by remember { mutableStateOf(false) }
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
        val cp = onFetchChatProfile(chatId)
        chatProfile = cp
        val uid = cp?.peerUserId
        if (uid != null && uid > 0L) {
            userProfile = onFetchUserProfile(uid)
            userGifts = onFetchUserGifts(uid)
            commonGroups = onFetchCommonGroups(uid)
        } else if (cp != null && (cp.kind == ChatKind.GROUP || cp.kind == ChatKind.SUPERGROUP)) {
            members = onFetchChatMembers(chatId)
        }
        loading = false
    }

    LaunchedEffect(chatId) {
        reload()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FluxPastelBanner {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("profile_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = chatProfile?.title ?: strings.profile,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (userProfile != null && userProfile?.isBot == false) {
                        IconButton(
                            onClick = { showContactDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("profile_edit_contact_button")
                        ) {
                            Icon(
                                imageVector = if (userProfile?.isContact == true) Icons.Rounded.Edit else Icons.Rounded.PersonAdd,
                                contentDescription = strings.editContact
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (loading && chatProfile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val cp = chatProfile
        val up = userProfile

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Hero avatar + title + status
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FluxAvatar(
                        title = cp?.title ?: strings.profile,
                        localPath = cp?.avatarLocalPath,
                        size = 92.dp,
                        isOnline = up?.isOnline == true,
                        isSavedMessages = cp?.kind == ChatKind.SAVED_MESSAGES,
                        modifier = Modifier.clickable(enabled = !cp?.avatarLocalPath.isNullOrBlank()) {
                            showAvatarPreview = true
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = cp?.title.orEmpty(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (up?.isVerified == true) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Verified",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (up?.isPremium == true) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Premium",
                                tint = Color(0xFFFFA000),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val sub = when {
                        up != null -> up.statusText
                        cp?.kind == ChatKind.CHANNEL -> "${cp.memberCount} ${strings.subscribers}"
                        cp != null -> "${cp.memberCount} ${strings.members}"
                        else -> ""
                    }
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (up?.isOnline == true) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Primary Action Pills Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileActionPill(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        label = strings.writeMessage,
                        onClick = { onOpenChat(chatId) },
                        modifier = Modifier.weight(1f)
                    )
                    if (up != null && up.canBeCalled && !up.isBot) {
                        ProfileActionPill(
                            icon = Icons.Rounded.Call,
                            label = strings.callAction,
                            onClick = { startCallWithPermission(up.userId, false) },
                            modifier = Modifier.weight(1f)
                        )
                        if (up.supportsVideoCalls) {
                            ProfileActionPill(
                                icon = Icons.Rounded.Videocam,
                                label = strings.videoCallAction,
                                onClick = { startCallWithPermission(up.userId, true) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (up != null && !up.isBot) {
                        ProfileActionPill(
                            icon = Icons.Rounded.CardGiftcard,
                            label = strings.giftLabel,
                            onClick = { showGiftSheet = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val muted = cp?.isMuted == true
                    ProfileActionPill(
                        icon = if (muted) Icons.Rounded.NotificationsActive else Icons.AutoMirrored.Rounded.VolumeOff,
                        label = if (muted) strings.unmute else strings.mute,
                        onClick = {
                            onToggleMute(chatId, !muted)
                            chatProfile = cp?.copy(isMuted = !muted)
                        },
                        modifier = Modifier.weight(1f)
                    )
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

            // Info details card
            item {
                val hasInfo = up?.phoneNumber?.isNotBlank() == true ||
                    cp?.username?.isNotBlank() == true ||
                    cp?.description?.isNotBlank() == true ||
                    cp?.inviteLink?.isNotBlank() == true ||
                    up?.birthdate != null
                if (hasInfo) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (up != null && up.phoneNumber.isNotBlank()) {
                                ProfileInfoRow(
                                    label = "Телефон",
                                    value = up.phoneNumber,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(up.phoneNumber))
                                        onShowToast(strings.copiedToast)
                                    }
                                )
                            }
                            if (cp != null && cp.username.isNotBlank()) {
                                ProfileInfoRow(
                                    label = "Username",
                                    value = cp.username,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(cp.username))
                                        onShowToast(strings.copiedToast)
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
                                    onClick = {
                                        clipboard.setText(AnnotatedString(cp.inviteLink))
                                        onShowToast(strings.copiedToast)
                                    }
                                )
                            }
                            if (cp != null && cp.isSecretChat) {
                                ProfileInfoRow(
                                    label = "${strings.secretChatLabel} (E2E Ключ)",
                                    value = cp.secretKeyHex.ifBlank { "Активно шифрование" }
                                )
                                if (cp.autoDeleteTime > 0) {
                                    ProfileInfoRow(
                                        label = strings.autoDeleteTimer,
                                        value = TdLibMappers.formatDuration(cp.autoDeleteTime)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Contact & Block / Leave actions
            if (up != null && !up.isBot) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showContactDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (up.isContact) Icons.Rounded.Edit else Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (up.isContact) strings.editContact else strings.addToContacts,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val nextBlocked = !up.isBlocked
                                    onSetBlocked(up.userId, nextBlocked).onSuccess {
                                        userProfile = up.copy(isBlocked = nextBlocked)
                                    }
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (up.isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (up.isBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (up.isBlocked) strings.unblockUser else strings.blockUser,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (cp?.isSecretChat != true) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val secretCid = onStartSecretChat(up.userId)
                                    if (secretCid != null) onOpenChat(secretCid)
                                    else onShowToast("Не удалось создать секретный чат")
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.startSecretChat)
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
                        OutlinedButton(
                            onClick = {
                                onLeaveOrDelete(chatId)
                                onBack()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.leaveChatAction)
                        }
                    }
                }
            }

            // Profile Tabs (Gifts / Common Groups for users, Members for groups)
            if (up != null) {
                item {
                    TabRow(selectedTabIndex = selectedSubTab) {
                        Tab(
                            selected = selectedSubTab == 0,
                            onClick = { selectedSubTab = 0 },
                            text = { Text("${strings.giftLabel} (${userGifts.size})") }
                        )
                        Tab(
                            selected = selectedSubTab == 1,
                            onClick = { selectedSubTab = 1 },
                            text = { Text("${strings.commonGroups} (${commonGroups.size})") }
                        )
                    }
                }

                if (selectedSubTab == 0) {
                    if (userGifts.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(strings.noGiftsYet, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!up.isBot) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(onClick = { showGiftSheet = true }) {
                                        Icon(Icons.Rounded.CardGiftcard, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.sendGift)
                                    }
                                }
                            }
                        }
                    } else {
                        items(userGifts.chunked(2)) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { gift ->
                                    ProfileGiftCard(gift = gift, modifier = Modifier.weight(1f))
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    if (commonGroups.isEmpty()) {
                        item {
                            Text(
                                text = "Нет общих групп",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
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
                }
            } else if (members.isNotEmpty()) {
                item {
                    Text(
                        text = "${strings.members} (${members.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(members, key = { it.userId }) { m ->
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
                        FluxAvatar(title = m.name, localPath = m.avatarPath, size = 42.dp, isOnline = m.isOnline)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            if (m.username.isNotBlank()) {
                                Text(m.username, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    }
                }
            }
        }
    }

    if (showAvatarPreview && !chatProfile?.avatarLocalPath.isNullOrBlank()) {
        Dialog(onDismissRequest = { showAvatarPreview = false }) {
            Surface(shape = RoundedCornerShape(20.dp)) {
                Image(
                    painter = rememberAsyncImagePainter(File(chatProfile!!.avatarLocalPath!!)),
                    contentDescription = chatProfile?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(300.dp)
                        .clickable { showAvatarPreview = false }
                )
            }
        }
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

    if (showGiftSheet && userProfile != null) {
        SendGiftToUserSheet(
            targetUser = userProfile!!,
            strings = strings,
            onDismiss = { showGiftSheet = false },
            onFetchAvailableGifts = onFetchAvailableGifts,
            onSendGift = { giftId, msg, priv ->
                val res = onSendGift(giftId, userProfile!!.userId, msg, priv)
                if (res.isSuccess) {
                    showGiftSheet = false
                    reload()
                    onShowToast("${strings.giftLabel} ✓")
                } else {
                    onShowToast(res.exceptionOrNull()?.message ?: "Ошибка отправки подарка")
                }
            }
        )
    }
}

@Composable
private fun ProfileActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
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
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ProfileGiftCard(gift: ReceivedGiftUi, modifier: Modifier = Modifier) {
    val bgBrush = if (gift.backdropCenterColor != null && gift.backdropEdgeColor != null) {
        Brush.radialGradient(
            listOf(Color(gift.backdropCenterColor or 0xFF000000.toInt()), Color(gift.backdropEdgeColor or 0xFF000000.toInt()))
        )
    } else {
        Brush.linearGradient(
            listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer)
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(12.dp)
        ) {
            if (gift.isUpgraded) {
                GiftSparkleOverlay(modifier = Modifier.matchParentSize())
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!gift.stickerPath.isNullOrBlank() && File(gift.stickerPath).exists()) {
                    Image(
                        painter = rememberAsyncImagePainter(File(gift.stickerPath)),
                        contentDescription = gift.title,
                        modifier = Modifier.size(64.dp)
                    )
                } else {
                    Text(gift.emoji, fontSize = 42.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (gift.isUpgraded && gift.giftNumber > 0) "${gift.title} #${gift.giftNumber}" else gift.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (gift.senderName.isNotBlank()) {
                    Text(
                        text = gift.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SendGiftToUserSheet(
    targetUser: UserFullProfileUi,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchAvailableGifts: suspend () -> List<AvailableGiftUi>,
    onSendGift: suspend (Long, String, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var gifts by remember { mutableStateOf<List<AvailableGiftUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<AvailableGiftUi?>(null) }
    var message by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        gifts = onFetchAvailableGifts()
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, contentWindowInsets = { WindowInsets(0) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("${strings.sendGift} → ${targetUser.fullName}", style = MaterialTheme.typography.titleLarge)
            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(modifier = Modifier.height(230.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(gifts.chunked(3)) { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { gift ->
                                val isSel = selected?.id == gift.id
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selected = gift }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(gift.emoji, fontSize = 30.sp)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("${gift.starCount} ★", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(strings.giftMessageHint) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.sendAnonymously, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
                Button(
                    onClick = {
                        selected?.let { g -> scope.launch { onSendGift(g.id, message, isPrivate) } }
                    },
                    enabled = selected != null,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(strings.sendGift)
                }
            }
        }
    }
}
