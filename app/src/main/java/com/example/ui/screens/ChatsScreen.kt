package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material3.FilterChip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import coil.compose.rememberAsyncImagePainter
import com.example.data.AccountSlotUi
import com.example.data.ChatFilterTab
import com.example.data.ChatFolderUi
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.ConnectionUiState
import com.example.data.GroupCallUi
import com.example.data.MaxUiHelpers
import com.example.data.StoryContentUi
import com.example.data.StoryStatsUi
import com.example.data.StoryStatusUi
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.PlayingAudioUi
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MessageItemUi
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxEdgeRail
import com.example.ui.components.FluxFlowEntrance
import com.example.ui.components.FluxIcons
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxSearchBar
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.components.FluxWallpaperBackground
import com.example.ui.components.GlobalAudioMiniPlayerBar
import com.example.ui.components.TypingDotsIndicator
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.flux.shared.badges.FluxBadgesService
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class AuthorStoryGroup(
    val key: String,
    val authorId: Long,
    val senderChatId: Long,
    val senderName: String,
    val senderAvatarPath: String?,
    val stories: List<StoryStatusUi>
) {
    val hasUnseen: Boolean get() = stories.any { !it.isViewed }
}

internal fun StoryStatusUi.normalizedAuthorKey(): String = when {
    authorId > 0L -> "u:$authorId"
    senderChatId != 0L -> "c:$senderChatId"
    else -> "n:${senderName.trim().lowercase()}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    strings: FluxStrings,
    chats: List<ChatItemUi>,
    storyStatuses: List<StoryStatusUi>,
    chatFolders: List<ChatFolderUi> = emptyList(),
    selectedFolderId: Int? = null,
    playingAudio: PlayingAudioUi? = null,
    activeGroupCall: GroupCallUi? = null,
    accounts: List<AccountSlotUi> = emptyList(),
    activeAccountId: String = "default",
    connectionState: ConnectionUiState,
    connectionProtocolMode: com.flux.shared.max.MaxConnectionProtocolMode = com.flux.shared.max.MaxConnectionProtocolMode.MODERN_V13,
    connectionDiagnostics: String = "",
    onSelectConnectionProtocol: (com.flux.shared.max.MaxConnectionProtocolMode) -> Unit = {},
    onRetryConnection: () -> Unit = {},
    selectedTab: ChatFilterTab,
    searchQuery: String,
    globalSearchResults: List<ChatItemUi>?,
    isGlobalSearching: Boolean = false,
    messageSearchResults: List<MessageItemUi> = emptyList(),
    showEdgeRail: Boolean = true,
    onSelectTab: (ChatFilterTab) -> Unit,
    onSelectFolder: (Int?) -> Unit = {},
    onCreateFolder: suspend (String, Boolean, Boolean, Boolean, Boolean) -> Result<Unit> = { _, _, _, _, _ -> Result.success(Unit) },
    onPostPhotoStory: (String, String) -> Unit = { _, _ -> },
    onPostVideoStory: (String, Double, String) -> Unit = { _, _, _ -> },
    onTogglePlayPauseAudio: () -> Unit = {},
    onStopAudioPlayer: () -> Unit = {},
    onOpenGroupCallSheet: () -> Unit = {},
    onToggleGroupCallMute: (Int, Boolean) -> Unit = { _, _ -> },
    onLeaveGroupCall: (Int) -> Unit = {},
    onSwitchAccount: (String) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onOpenChat: (Long) -> Unit,
    onOpenSearchResult: (ChatItemUi) -> Unit = { onOpenChat(it.id) },
    onOpenChatAtMessage: (Long, Long) -> Unit = { cid, _ -> onOpenChat(cid) },
    onOpenSettings: () -> Unit,
    onOpenContacts: () -> Unit = {},
    onOpenCalls: () -> Unit = {},
    onOpenDiscovery: () -> Unit = {},
    onTogglePin: (Long, Boolean) -> Unit,
    onToggleMute: (Long, Boolean) -> Unit,
    onToggleArchive: (Long, Boolean) -> Unit,
    onMarkRead: (Long) -> Unit,
    onMarkAllRead: () -> Unit = {},
    onLeaveOrDelete: (Long) -> Unit,
    onLoadMoreChats: () -> Unit,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onImportPhoneContacts: suspend (List<String>) -> Int = { 0 },
    onCreatePrivateChat: suspend (Long) -> Long?,
    onOpenSavedMessages: suspend () -> Long?,
    onCreateGroup: suspend (String, List<Long>) -> Long?,
    onCreateChannel: suspend (String, String) -> Long?,
    onCreateGroupOrChannelWizard: suspend (String, String, Boolean, Boolean, String, List<Long>, Uri?) -> Long? = { title, desc, isCh, _, _, ids, _ ->
        if (isCh) onCreateChannel(title, desc) else onCreateGroup(title, ids)
    },
    currentUserId: Long = 0L,
    onLoadStory: suspend (Long, Long) -> StoryContentUi?,
    onFetchStoryStats: suspend (Long, Long) -> StoryStatsUi = { sid, _ -> StoryStatsUi(sid, 0, 0) },
    onEditStoryCaption: suspend (Long, String, Long) -> Boolean = { _, _, _ -> false },
    onDeleteStory: (Long) -> Unit = {},
    onRefreshStories: () -> Unit = {},
    onReactToStory: (Long, Long, String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val visual = LocalFluxVisualConfig.current
    val badgesSnap by FluxBadgesService.snapshot.collectAsStateWithLifecycle()
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    var showNewChatSheet by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var newSearchExpanded by remember { mutableStateOf(false) }
    var wizardInitialIsChannel by remember { mutableStateOf<Boolean?>(null) }
    var wizardContacts by remember { mutableStateOf<List<UserProfileUi>>(emptyList()) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showConfirmMarkAllRead by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<StoryStatusUi?>(null) }
    var storyEditorInput by remember { mutableStateOf<InAppMediaInput?>(null) }
    var showNewStoryCapture by remember { mutableStateOf(false) }

    val storyMediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val isVideo = mime.startsWith("video/")
                val file = withContext(Dispatchers.IO) {
                    MaxUiHelpers.copyUriToTempFile(context, uri, if (isVideo) "story_vid" else "story_img")
                }
                if (file != null) {
                    storyEditorInput = if (isVideo) {
                        InAppMediaInput.VideoSingle(file.absolutePath, startInEditor = true, isStoryMode = true)
                    } else {
                        InAppMediaInput.PhotoGallery(listOf(file.absolutePath), 0, startInEditor = true, isStoryMode = true)
                    }
                }
            }
        }
    }

    val subscribedOrActiveChats = remember(chats) {
        chats.filter { !(it.kind == ChatKind.CHANNEL && !it.isSubscribed) }
    }
    val archivedChats = remember(subscribedOrActiveChats) { subscribedOrActiveChats.filter { it.isArchived } }
    val localChatIdsSet = remember(subscribedOrActiveChats) { subscribedOrActiveChats.map { it.id }.toSet() }
    val localPeerIdsSet = remember(subscribedOrActiveChats) { subscribedOrActiveChats.mapNotNull { it.peerUserId }.filter { it > 0L }.toSet() }

    val displayedChats = remember(subscribedOrActiveChats, chatFolders, selectedTab, selectedFolderId, searchQuery) {
        val base = if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            val qLow = q.lowercase()
            val cleanQ = q.removePrefix("@").trim()
            val qDigits = com.flux.shared.max.MaxMappers.normalizePhoneDigits(q)
            val savedAliases = listOf("избранное", "избр", "изб", "saved", "saved messages", "заметки", "favorites", "сохраненные", "сохранённые", "себе")
            val matchesSavedAlias = savedAliases.any { alias ->
                alias.startsWith(qLow) || qLow.startsWith(alias) || alias.contains(qLow)
            }
            val matched = subscribedOrActiveChats.filter { c ->
                (c.kind == ChatKind.SAVED_MESSAGES && matchesSavedAlias) ||
                    c.title.contains(q, ignoreCase = true) ||
                    (cleanQ.isNotBlank() && c.title.contains(cleanQ, ignoreCase = true)) ||
                    c.lastMessagePreview.contains(q, ignoreCase = true) ||
                    (qDigits.length >= 6 && (
                        com.flux.shared.max.MaxMappers.phoneMatchesQuery(c.title, q) ||
                        com.flux.shared.max.MaxMappers.phoneMatchesQuery(c.lastMessagePreview, q)
                    ))
            }
            if (matchesSavedAlias && matched.none { it.kind == ChatKind.SAVED_MESSAGES || it.id == 0L }) {
                val existingSaved = subscribedOrActiveChats.firstOrNull { it.kind == ChatKind.SAVED_MESSAGES || it.id == 0L }
                    ?: ChatItemUi(
                        id = 0L,
                        title = "Избранное",
                        kind = ChatKind.SAVED_MESSAGES,
                        lastMessagePreview = "Личные заметки и сохранённые сообщения",
                        lastMessageTimestamp = 0,
                        unreadCount = 0,
                        isPinned = false,
                        isMuted = false,
                        avatarLocalPath = null,
                        isOnline = false,
                        peerUserId = currentUserId.takeIf { it > 0L }
                    )
                listOf(existingSaved) + matched
            } else {
                matched
            }
        } else {
            subscribedOrActiveChats.filter { !it.isArchived }
        }
        val activeFolder = selectedFolderId?.let { fid -> chatFolders.firstOrNull { it.id == fid } }
        val folderFiltered = if (searchQuery.isBlank() && activeFolder != null && activeFolder.chatIds.isNotEmpty()) {
            base.filter { it.id in activeFolder.chatIds }
        } else {
            base
        }
        if (searchQuery.isNotBlank()) {
            folderFiltered
        } else {
            val tabFiltered = when (selectedTab) {
                ChatFilterTab.ALL -> folderFiltered
                ChatFilterTab.CHANNELS -> folderFiltered.filter { it.kind == ChatKind.CHANNEL }
                ChatFilterTab.UNREAD -> folderFiltered.filter { it.unreadCount > 0 }
            }
            tabFiltered.sortedWith(
                compareByDescending<ChatItemUi> { it.isPinned }
                    .thenByDescending { it.lastMessageTimestamp }
            )
        }
    }

    val displayedChatIdsSet = remember(displayedChats) { displayedChats.map { it.id }.toSet() }
    val displayedPeerIdsSet = remember(displayedChats) { displayedChats.mapNotNull { it.peerUserId }.filter { it > 0L }.toSet() }

    val remoteGlobalResults = remember(searchQuery, globalSearchResults, displayedChatIdsSet, displayedPeerIdsSet) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            globalSearchResults.orEmpty()
                .filter { res ->
                    res.id !in displayedChatIdsSet &&
                        (res.peerUserId == null || res.peerUserId !in displayedPeerIdsSet)
                }
                .distinctBy { res -> res.peerUserId?.takeIf { it > 0L } ?: res.id }
        }
    }

    val unreadChatsCount = remember(subscribedOrActiveChats) {
        subscribedOrActiveChats.count { !it.isArchived && it.unreadCount > 0 }
    }
    val channelsCount = remember(subscribedOrActiveChats) {
        subscribedOrActiveChats.count { !it.isArchived && it.kind == ChatKind.CHANNEL }
    }

    var archiveRevealed by remember { mutableStateOf(false) }
    var showArchivedSheet by remember { mutableStateOf(false) }
    val chatsListState = rememberLazyListState()
    LaunchedEffect(archivedChats.isEmpty()) {
        if (archivedChats.isEmpty()) archiveRevealed = false
    }
    val isSearchActive = searchQuery.isNotBlank()
    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            chatsListState.scrollToItem(0)
        }
    }
    LaunchedEffect(chatsListState, chats.size) {
        androidx.compose.runtime.snapshotFlow {
            val info = chatsListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to info.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (total >= 8 && lastVisible >= total - 4 && searchQuery.isBlank()) {
                onLoadMoreChats()
            }
        }
    }

    val archivePullNestedScroll = remember(chatsListState, archivedChats.isNotEmpty()) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && archivedChats.isNotEmpty()) {
                    if (available.y > 16f && chatsListState.firstVisibleItemIndex == 0 && chatsListState.firstVisibleItemScrollOffset == 0) {
                        archiveRevealed = true
                    } else if (consumed.y < -28f && archiveRevealed && chatsListState.firstVisibleItemIndex > 0) {
                        archiveRevealed = false
                    }
                }
                return Offset.Zero
            }
        }
    }

    val storiesHorizontalLock = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Prevent horizontal swipe on Stories from flipping outer 3-tab HorizontalPager
                return Offset(x = available.x, y = 0f)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                return Velocity(x = available.x, y = 0f)
            }
        }
    }

    var topHeaderHeightPx by remember { mutableStateOf(0) }
    val topHeaderHeightDp = with(LocalDensity.current) { topHeaderHeightPx.toDp() }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Main column (left/center) with floating translucent top strip
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            FluxWallpaperBackground()

            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = chatsListState,
                    contentPadding = PaddingValues(
                        top = topHeaderHeightDp,
                        bottom = if (visual.isNewDesign) {
                            if (showEdgeRail) 88.dp else 104.dp
                        } else {
                            4.dp
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .nestedScroll(archivePullNestedScroll)
                        .testTag("chats_list")
                ) {
                    if (searchQuery.isBlank() && archivedChats.isNotEmpty() && archiveRevealed) {
                        item(key = "archive_banner") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .clickable { showArchivedSheet = true }
                                    .testTag("archived_chats_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Archive,
                                                contentDescription = strings.archiveChat,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Архив (${archivedChats.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = archivedChats.take(3).joinToString(", ") { it.title },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { archiveRevealed = false },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Скрыть архив",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (searchQuery.isBlank()) {
                    item(key = "statuses_header") {
                        Column(modifier = Modifier.fillMaxWidth()) {

            if (visual.isNewDesign) {
                val activeAccount = accounts.firstOrNull { it.id == activeAccountId }
                val ownAvatar = storyStatuses.firstOrNull {
                    it.senderChatId == 0L || (currentUserId > 0L && (it.authorId == currentUserId || it.senderChatId == currentUserId))
                }?.senderAvatarPath
                FluxNewStoriesRow(
                    storyStatuses = storyStatuses,
                    currentUserId = currentUserId,
                    currentUserName = activeAccount?.displayName.orEmpty().ifBlank { "Я" },
                    currentUserAvatarPath = ownAvatar,
                    nestedScrollLock = storiesHorizontalLock,
                    onAddStoryClick = { showNewStoryCapture = true },
                    onOpenStory = { startStory ->
                        activeStory = startStory
                        scope.launch {
                            val loaded = runCatching {
                                onLoadStory(startStory.senderChatId, startStory.storyId)
                            }.getOrNull()
                            if (loaded != null && activeStory?.storyId == startStory.storyId) {
                                activeStory = activeStory?.copy(content = loaded)
                            }
                        }
                    },
                    onOpenChat = onOpenChat,
                    onRefreshStories = onRefreshStories
                )
            } else {
            // Statuses / Stories row ("Статусы:") matching Sketch 1 + "+ Моя история"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.statuses,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp)
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 12.dp),
                    modifier = Modifier.nestedScroll(storiesHorizontalLock)
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(52.dp)
                                .clickable {
                                    storyMediaLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }
                                .testTag("add_my_story_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = strings.myStoryLabel,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Text(
                                text = strings.myStoryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val groupedStories = storyStatuses
                        .groupBy { it.normalizedAuthorKey() }
                        .values
                        .map { list ->
                            val ordered = list.sortedBy { it.date }
                            val first = ordered.first()
                            AuthorStoryGroup(
                                key = first.normalizedAuthorKey(),
                                authorId = first.authorId,
                                senderChatId = first.senderChatId,
                                senderName = first.senderName,
                                senderAvatarPath = ordered.firstNotNullOfOrNull { it.senderAvatarPath?.takeIf { p -> p.isNotBlank() } },
                                stories = ordered
                            )
                        }

                    items(groupedStories, key = { it.key }) { group ->
                        val latest = group.stories.last()
                        val previewThumb = group.senderAvatarPath ?: when (val c = latest.content) {
                            is StoryContentUi.Photo -> c.localPath?.takeIf { File(it).exists() } ?: c.remoteUrl
                            is StoryContentUi.Video -> group.senderAvatarPath
                        }
                        val unseenColor = MaterialTheme.colorScheme.primary
                        val seenColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(56.dp)
                                .clickable {
                                    val startStory = group.stories.firstOrNull { !it.isViewed } ?: group.stories.first()
                                    activeStory = startStory
                                    scope.launch {
                                        val loaded = runCatching {
                                            onLoadStory(startStory.senderChatId, startStory.storyId)
                                        }.getOrNull()
                                        if (loaded != null && activeStory?.storyId == startStory.storyId) {
                                            activeStory = activeStory?.copy(content = loaded)
                                        }
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val count = group.stories.size.coerceAtLeast(1)
                                    val strokePx = 2.4.dp.toPx()
                                    val inset = strokePx / 2f
                                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                                    val topLeft = Offset(inset, inset)
                                    if (count == 1) {
                                        drawArc(
                                            color = if (!group.stories[0].isViewed) unseenColor else seenColor,
                                            startAngle = -90f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                        )
                                    } else {
                                        val gapDeg = if (count <= 4) 12f else 8f
                                        val segDeg = (360f / count) - gapDeg
                                        group.stories.forEachIndexed { idx, s ->
                                            val start = -90f + idx * (360f / count) + gapDeg / 2f
                                            drawArc(
                                                color = if (!s.isViewed) unseenColor else seenColor,
                                                startAngle = start,
                                                sweepAngle = segDeg.coerceAtLeast(4f),
                                                useCenter = false,
                                                topLeft = topLeft,
                                                size = arcSize,
                                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                            )
                                        }
                                    }
                                }
                                FluxAvatar(
                                    title = group.senderName,
                                    localPath = previewThumb,
                                    size = 40.dp,
                                    hasUnreadStory = false
                                )
                                if (group.stories.size > 1) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (group.hasUnseen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.background),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(17.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = group.stories.size.toString(),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (group.hasUnseen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = group.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(48.dp)
                                .clickable(onClick = onRefreshStories)
                                .testTag("refresh_stories_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "Обновить истории",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Обнов.",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            }

            // Filter tabs row: "Все" | "Каналы" | "Непроч." — balanced weights so counters never wrap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChatFilterTabItem(
                    label = strings.tabAll,
                    count = 0,
                    selected = selectedTab == ChatFilterTab.ALL && selectedFolderId == null,
                    onClick = { onSelectTab(ChatFilterTab.ALL) },
                    testTag = "tab_all",
                    modifier = Modifier.weight(0.72f)
                )
                ChatFilterTabItem(
                    label = strings.tabChannels,
                    count = channelsCount,
                    selected = selectedTab == ChatFilterTab.CHANNELS,
                    onClick = { onSelectTab(ChatFilterTab.CHANNELS) },
                    testTag = "tab_channels",
                    modifier = Modifier.weight(1.14f)
                )
                ChatFilterTabItem(
                    label = strings.tabUnread,
                    count = unreadChatsCount,
                    selected = selectedTab == ChatFilterTab.UNREAD,
                    onClick = { onSelectTab(ChatFilterTab.UNREAD) },
                    testTag = "tab_unread",
                    modifier = Modifier.weight(1.14f)
                )
            }

            if (chatFolders.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    chatFolders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = {
                                onSelectFolder(if (selectedFolderId == folder.id) null else folder.id)
                            },
                            label = { Text(folder.title, maxLines = 1, softWrap = false) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showCreateFolderDialog = true },
                        label = { Text("+") },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = strings.createFolder, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                    }

                    if (searchQuery.isBlank() && displayedChats.isEmpty()) {
                        item(key = "empty_state") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 64.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = strings.noChatsTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = when (selectedTab) {
                                        ChatFilterTab.UNREAD -> strings.noUnreadSubtitle
                                        ChatFilterTab.CHANNELS -> strings.noChannelsSubtitle
                                        ChatFilterTab.ALL -> strings.noChatsSubtitle
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        if (searchQuery.isNotBlank() && displayedChats.isNotEmpty()) {
                            item(key = "search_chats_header") {
                                Text(
                                    text = "Ваши чаты",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                        items(
                            items = displayedChats,
                            key = { "chat_${it.id}_${it.peerUserId ?: 0L}" },
                            contentType = { it.kind }
                        ) { chat ->
                            val isLastDeletedInFlux = chat.lastMessageId != 0L &&
                                badgesSnap.deleted.containsKey(chat.lastMessageId.toString())
                            ChatRowItem(
                                chat = if (isLastDeletedInFlux) {
                                    chat.copy(lastMessagePreview = "Сообщение удалено в Flux")
                                } else {
                                    chat
                                },
                                strings = strings,
                                modifier = if (!visual.lowPerformanceMode && visual.animationDurationMillis > 0) {
                                    Modifier.animateItem(
                                        fadeInSpec = tween(animMs, easing = FastOutSlowInEasing),
                                        fadeOutSpec = tween((animMs * 0.72f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing),
                                        placementSpec = spring(
                                            dampingRatio = visual.springDamping,
                                            stiffness = visual.springStiffness
                                        )
                                    )
                                } else {
                                    Modifier
                                },
                                onClick = {
                                    if (searchQuery.isNotBlank()) onOpenSearchResult(chat)
                                    else onOpenChat(chat.id)
                                },
                                onPinToggle = { onTogglePin(chat.id, !chat.isPinned) },
                                onMuteToggle = { onToggleMute(chat.id, !chat.isMuted) },
                                onArchive = { onToggleArchive(chat.id, !chat.isArchived) },
                                onMarkRead = { onMarkRead(chat.id) },
                                onLeaveOrDelete = { onLeaveOrDelete(chat.id) }
                            )
                        }
                        if (searchQuery.isNotBlank() && messageSearchResults.isNotEmpty()) {
                            item(key = "search_messages_header") {
                                Text(
                                    text = "Сообщения",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                                )
                            }
                            items(
                                items = messageSearchResults,
                                key = { "msg_search_${it.chatId}_${it.id}" }
                            ) { msg ->
                                val parentChat = chats.firstOrNull { it.id == msg.chatId }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                        .clickable { onOpenChatAtMessage(msg.chatId, msg.id) }
                                        .testTag("search_message_result_${msg.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        FluxAvatar(
                                            title = parentChat?.title ?: msg.senderName,
                                            localPath = parentChat?.avatarLocalPath ?: msg.senderAvatarPath,
                                            size = 40.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = parentChat?.title ?: msg.senderName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = MaxUiHelpers.formatTimestamp(msg.timestamp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = msg.text.ifBlank { "Медиасообщение" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Dedicated Global Search section at the bottom — finds new users, bots, channels & groups across MAX
                        if (searchQuery.isNotBlank()) {
                            item(key = "global_search_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                                        .testTag("global_search_section_header"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = FluxIcons.Globe,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Глобальный поиск",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isGlobalSearching) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            if (isGlobalSearching && remoteGlobalResults.isEmpty()) {
                                item(key = "global_search_loading") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "Ищем людей, ботов, группы и каналы в MAX…",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else if (remoteGlobalResults.isEmpty()) {
                                item(key = "global_search_empty") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (searchQuery.trim().length < 2) {
                                                "Введите минимум 2 символа — имя, @username, номер телефона, ID или ссылку max.ru"
                                            } else {
                                                "В глобальном поиске MAX новых результатов по запросу «${searchQuery.trim()}» не найдено"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = remoteGlobalResults,
                                    key = { "global_${it.id}_${it.peerUserId ?: 0L}" }
                                ) { gChat ->
                                    val kindBadge = when {
                                        gChat.kind == ChatKind.CHANNEL -> "Канал"
                                        gChat.kind == ChatKind.GROUP || gChat.kind == ChatKind.SUPERGROUP -> "Группа"
                                        gChat.isBot -> "Бот"
                                        else -> "Пользователь MAX"
                                    }
                                    val subtitleText = gChat.lastMessagePreview.takeIf { it.isNotBlank() }?.let { prev ->
                                        if (prev.equals(kindBadge, ignoreCase = true)) kindBadge else "$kindBadge • $prev"
                                    } ?: kindBadge
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 3.dp)
                                            .clickable { onOpenSearchResult(gChat) }
                                            .testTag("global_search_result_${gChat.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            FluxAvatar(
                                                title = gChat.title,
                                                localPath = gChat.avatarLocalPath,
                                                size = 46.dp,
                                                isOnline = gChat.isOnline && !gChat.isBot
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = gChat.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (gChat.isBot) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.SmartToy,
                                                            contentDescription = "Бот",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                    if (gChat.isVerified) {
                                                        FluxVerifiedBadge(size = 15.dp)
                                                    }
                                                }
                                                Text(
                                                    text = subtitleText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = if (gChat.kind == ChatKind.PRIVATE) "Написать" else "Открыть",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // Background chat sync runs silently in MaxClientEngine without reloading on chat exit
                    }
                }

                // Bottom global search bar (Old design keeps bottom search bar; New design places search cleanly in header)
                val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (!visual.isNewDesign) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
                            .then(
                                when {
                                    imeVisible -> Modifier
                                    showEdgeRail -> Modifier.navigationBarsPadding()
                                    else -> Modifier.padding(bottom = 84.dp).navigationBarsPadding()
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        FluxSearchBar(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            placeholder = "Глобальный поиск",
                            testTag = "chats_search_bar"
                        )
                    }
                }
            }

            // Floating top header
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .zIndex(2f)
                    .onSizeChanged { topHeaderHeightPx = it.height }
            ) {
                if (visual.isNewDesign) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Чаты",
                                    fontFamily = com.example.ui.theme.UnboundedFontFamily,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                var showProtocolDialog by remember { mutableStateOf(false) }
                                var showStatusPill by remember { mutableStateOf(false) }
                                val hasCachedChats = chats.isNotEmpty()
                                val shouldDisplayStatus = when {
                                    connectionState == ConnectionUiState.READY -> false
                                    hasCachedChats && connectionState == ConnectionUiState.UPDATING -> false
                                    else -> true
                                }
                                LaunchedEffect(shouldDisplayStatus, hasCachedChats, connectionState) {
                                    if (!shouldDisplayStatus) {
                                        showStatusPill = false
                                    } else if (!hasCachedChats) {
                                        showStatusPill = true
                                    } else {
                                        delay(4_000L)
                                        showStatusPill = true
                                    }
                                }
                                if (showStatusPill && shouldDisplayStatus) {
                                    val statusText = when (connectionState) {
                                        ConnectionUiState.CONNECTING -> strings.connecting
                                        ConnectionUiState.UPDATING -> strings.updating
                                        ConnectionUiState.WAITING_FOR_NETWORK -> strings.waitingNetwork
                                        ConnectionUiState.READY -> strings.connected
                                    }
                                    val isWaiting = connectionState == ConnectionUiState.WAITING_FOR_NETWORK
                                    val pillTint = if (isWaiting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .clickable { showProtocolDialog = true }
                                            .testTag("chats_connection_status")
                                    ) {
                                        if (isWaiting) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = strings.waitingNetwork,
                                                tint = pillTint,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                strokeWidth = 1.6.dp,
                                                color = pillTint,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = pillTint,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (showProtocolDialog) {
                                    com.example.ui.components.ConnectionProtocolPickerDialog(
                                        currentMode = connectionProtocolMode,
                                        connectionDiagnostics = connectionDiagnostics,
                                        onSelectMode = onSelectConnectionProtocol,
                                        onRetryCurrent = onRetryConnection,
                                        onDismiss = { showProtocolDialog = false }
                                    )
                                }
                            }

                            val showFoldedStories by remember(chatsListState, storyStatuses.isNotEmpty(), searchQuery.isBlank()) {
                                androidx.compose.runtime.derivedStateOf {
                                    storyStatuses.isNotEmpty() &&
                                        searchQuery.isBlank() &&
                                        (chatsListState.firstVisibleItemIndex > 0 || chatsListState.firstVisibleItemScrollOffset > 140)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.height(48.dp)
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showFoldedStories,
                                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
                                    exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140))
                                ) {
                                    FluxNewFoldedStoriesStack(
                                        storyStatuses = storyStatuses,
                                        onClick = { scope.launch { chatsListState.animateScrollToItem(0) } },
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                                if (unreadChatsCount > 0 && !showFoldedStories) {
                                    IconButton(
                                        onClick = { showConfirmMarkAllRead = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("mark_all_read_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DoneAll,
                                            contentDescription = "Прочитать все",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (newSearchExpanded || searchQuery.isNotBlank()) {
                                            newSearchExpanded = false
                                            onSearchQueryChange("")
                                        } else {
                                            newSearchExpanded = true
                                        }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("chats_search_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (newSearchExpanded || searchQuery.isNotBlank()) Icons.Rounded.Close else FluxIcons.Search,
                                        contentDescription = "Поиск",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenCalls,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_calls_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = "Звонки",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenContacts,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_contacts_button")
                                ) {
                                    Icon(
                                        imageVector = FluxIcons.ContactsGroup,
                                        contentDescription = "Контакты",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = newSearchExpanded || searchQuery.isNotBlank()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                FluxSearchBar(
                                    query = searchQuery,
                                    onQueryChange = onSearchQueryChange,
                                    placeholder = "Поиск чатов, людей и каналов",
                                    testTag = "chats_search_bar"
                                )
                            }
                        }
                    }
                } else {
                    FluxPastelBanner(alphaScale = 0.40f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = strings.chatsAndCommunities,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                var showProtocolDialog by remember { mutableStateOf(false) }
                                var showStatusPill by remember { mutableStateOf(false) }
                                val hasCachedChats = chats.isNotEmpty()
                                val shouldDisplayStatus = when {
                                    connectionState == ConnectionUiState.READY -> false
                                    hasCachedChats && connectionState == ConnectionUiState.UPDATING -> false
                                    else -> true
                                }
                                LaunchedEffect(shouldDisplayStatus, hasCachedChats, connectionState) {
                                    if (!shouldDisplayStatus) {
                                        showStatusPill = false
                                    } else if (!hasCachedChats) {
                                        showStatusPill = true
                                    } else {
                                        delay(4_000L)
                                        showStatusPill = true
                                    }
                                }
                                if (showStatusPill && shouldDisplayStatus) {
                                    val statusText = when (connectionState) {
                                        ConnectionUiState.CONNECTING -> strings.connecting
                                        ConnectionUiState.UPDATING -> strings.updating
                                        ConnectionUiState.WAITING_FOR_NETWORK -> strings.waitingNetwork
                                        ConnectionUiState.READY -> strings.connected
                                    }
                                    val isWaiting = connectionState == ConnectionUiState.WAITING_FOR_NETWORK
                                    val pillTint = if (isWaiting) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                    Surface(
                                        onClick = { showProtocolDialog = true },
                                        shape = CircleShape,
                                        color = pillTint.copy(alpha = 0.14f),
                                        modifier = Modifier.testTag("chats_connection_status")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            if (isWaiting) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = strings.waitingNetwork,
                                                    tint = pillTint,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            } else {
                                                CircularProgressIndicator(
                                                    strokeWidth = 1.6.dp,
                                                    color = pillTint,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = pillTint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (showProtocolDialog) {
                                    com.example.ui.components.ConnectionProtocolPickerDialog(
                                        currentMode = connectionProtocolMode,
                                        connectionDiagnostics = connectionDiagnostics,
                                        onSelectMode = onSelectConnectionProtocol,
                                        onRetryCurrent = onRetryConnection,
                                        onDismiss = { showProtocolDialog = false }
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (unreadChatsCount > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                                        shadowElevation = 3.dp,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        IconButton(
                                            onClick = { showConfirmMarkAllRead = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("mark_all_read_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DoneAll,
                                                contentDescription = "Прочитать все",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                                    shadowElevation = 3.dp,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    IconButton(
                                        onClick = onOpenContacts,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("open_contacts_button")
                                    ) {
                                        Icon(
                                            imageVector = FluxIcons.ContactsGroup,
                                            contentDescription = "Контакты",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeGroupCall != null) {
                    GroupCallFloatingBanner(
                        groupCall = activeGroupCall,
                        strings = strings,
                        onOpenSheet = onOpenGroupCallSheet,
                        onToggleMute = { onToggleGroupCallMute(activeGroupCall.callId, !activeGroupCall.isMyMuted) },
                        onLeave = { onLeaveGroupCall(activeGroupCall.callId) }
                    )
                }
                if (playingAudio != null) {
                    GlobalAudioMiniPlayerBar(
                        playingAudio = playingAudio,
                        onTogglePlayPause = onTogglePlayPauseAudio,
                        onClose = onStopAudioPlayer
                    )
                }
            }

            // Signature New-design rotating '+' FAB + pill action menu (matches ChatsShell.kt 1:1)
            if (visual.isNewDesign && searchQuery.isBlank()) {
                val fabRotation by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (fabExpanded) 45f else 0f,
                    animationSpec = tween(220, easing = com.example.ui.components.FluxNavEaseOutQuint),
                    label = "fab_rot"
                )
                if (fabExpanded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(3f)
                            .background(Color.Black.copy(alpha = 0.24f))
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) { fabExpanded = false }
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .zIndex(4f)
                        .navigationBarsPadding()
                        .padding(
                            end = 16.dp,
                            bottom = if (showEdgeRail) 20.dp else 94.dp
                        )
                ) {
                    androidx.compose.animation.AnimatedVisibility(visible = fabExpanded) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple(Icons.Rounded.GroupAdd, "Создать группу") {
                                    fabExpanded = false
                                    wizardInitialIsChannel = false
                                    scope.launch { wizardContacts = onFetchContacts() }
                                    Unit
                                },
                                Triple(Icons.Rounded.Campaign, "Создать канал") {
                                    fabExpanded = false
                                    wizardInitialIsChannel = true
                                    scope.launch { wizardContacts = onFetchContacts() }
                                    Unit
                                },
                                Triple(Icons.Rounded.PersonAdd, "Новый чат") {
                                    fabExpanded = false
                                    showNewChatSheet = true
                                },
                                Triple(Icons.Rounded.Bookmark, strings.savedMessages) {
                                    fabExpanded = false
                                    scope.launch {
                                        val cid = onOpenSavedMessages()
                                        if (cid != null) onOpenChat(cid)
                                    }
                                    Unit
                                }
                            ).forEachIndexed { idx, (icon, label, action) ->
                                Surface(
                                    onClick = action,
                                    shape = RoundedCornerShape(100),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .widthIn(min = 196.dp)
                                        .height(48.dp)
                                        .testTag("chats_fab_menu_$idx")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(horizontal = 18.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = label,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = { fabExpanded = !fabExpanded },
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shadowElevation = if (visual.isUltraLite) 0.dp else 4.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("chats_new_fab")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = if (fabExpanded) "Закрыть меню" else "Новый чат",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer { rotationZ = fabRotation }
                            )
                        }
                    }
                }
            }
        }

        // Right-edge vertical navigation rail (shown only when NavigationBarStyle.RAIL is active)
        if (showEdgeRail) {
            FluxEdgeRail(
                label = strings.settings,
                isLeftEdge = false,
                onClick = onOpenSettings,
                testTag = "edge_rail_settings"
            )
        }
    }

    if (showArchivedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showArchivedSheet = false },
            contentWindowInsets = { WindowInsets(0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("archived_chats_sheet"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Архив чатов (${archivedChats.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { showArchivedSheet = false }) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                    }
                }
                if (archivedChats.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Архив пуст", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(archivedChats, key = { "arch_${it.id}" }) { archChat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        showArchivedSheet = false
                                        onOpenChat(archChat.id)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FluxAvatar(
                                    title = archChat.title,
                                    localPath = archChat.avatarLocalPath,
                                    size = 44.dp,
                                    isOnline = archChat.isOnline && !archChat.isBot
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = archChat.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = archChat.lastMessagePreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleArchive(archChat.id, false) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Unarchive,
                                        contentDescription = strings.unarchiveChat,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showNewChatSheet) {
        NewChatBottomSheet(
            strings = strings,
            onDismiss = { showNewChatSheet = false },
            onFetchContacts = onFetchContacts,
            onImportPhoneContacts = onImportPhoneContacts,
            onOpenUserChat = { uid ->
                scope.launch {
                    val cid = onCreatePrivateChat(uid)
                    showNewChatSheet = false
                    if (cid != null) onOpenChat(cid)
                }
            },
            onOpenSavedMessages = {
                scope.launch {
                    val cid = onOpenSavedMessages()
                    showNewChatSheet = false
                    if (cid != null) onOpenChat(cid)
                }
            },
            onCreateGroup = { _, _ ->
                showNewChatSheet = false
                wizardInitialIsChannel = false
                scope.launch { wizardContacts = onFetchContacts() }
            },
            onCreateChannel = { _, _ ->
                showNewChatSheet = false
                wizardInitialIsChannel = true
                scope.launch { wizardContacts = onFetchContacts() }
            },
            onOpenCreateWizard = { isChannel, loadedContacts ->
                showNewChatSheet = false
                wizardContacts = loadedContacts
                wizardInitialIsChannel = isChannel
                if (loadedContacts.isEmpty()) {
                    scope.launch { wizardContacts = onFetchContacts() }
                }
            }
        )
    }

    wizardInitialIsChannel?.let { initIsChannel ->
        CreateGroupChannelWizardSheet(
            initialIsChannel = initIsChannel,
            contacts = wizardContacts,
            onDismiss = { wizardInitialIsChannel = null },
            onCreate = onCreateGroupOrChannelWizard,
            onCreated = { createdId ->
                wizardInitialIsChannel = null
                onOpenChat(createdId)
            }
        )
    }

    if (showConfirmMarkAllRead) {
        AlertDialog(
            onDismissRequest = { showConfirmMarkAllRead = false },
            title = { Text("Прочитать все чаты?") },
            text = {
                Text("Все непрочитанные сообщения ($unreadChatsCount) будут отмечены прочитанными.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmMarkAllRead = false
                        onMarkAllRead()
                    },
                    modifier = Modifier.testTag("confirm_mark_all_read_button")
                ) {
                    Text("Прочитать")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmMarkAllRead = false },
                    modifier = Modifier.testTag("cancel_mark_all_read_button")
                ) {
                    Text("Отмена")
                }
            }
        )
    }

    activeStory?.let { story ->
        val selectedOwnerKey = story.normalizedAuthorKey()
        val authorStories = storyStatuses
            .filter { it.normalizedAuthorKey() == selectedOwnerKey }
            .sortedBy { it.date }
            .ifEmpty { listOf(story) }
        val currentIdx = authorStories.indexOfFirst { it.storyId == story.storyId }.coerceAtLeast(0)
        val hasPrev = currentIdx > 0
        val hasNext = currentIdx < authorStories.lastIndex
        val resolvedOwnerId = story.authorId.takeIf { it > 0L } ?: story.senderChatId
        val isOwnStory = story.senderChatId == 0L ||
            (currentUserId > 0L && (story.authorId == currentUserId || story.senderChatId == currentUserId))
        if (visual.isNewDesign) {
            FluxNewStoryViewerDialog(
                story = story,
                storyIndex = currentIdx,
                totalStories = authorStories.size.coerceAtLeast(1),
                isOwnStory = isOwnStory,
                strings = strings,
                onDismiss = { activeStory = null },
                onPrev = if (hasPrev) {
                    {
                        val prev = authorStories[currentIdx - 1]
                        activeStory = prev
                        scope.launch {
                            val loaded = runCatching {
                                onLoadStory(prev.senderChatId, prev.storyId)
                            }.getOrNull()
                            if (loaded != null && activeStory?.storyId == prev.storyId) {
                                activeStory = activeStory?.copy(content = loaded)
                            }
                        }
                    }
                } else null,
                onNext = if (hasNext) {
                    {
                        val next = authorStories[currentIdx + 1]
                        activeStory = next
                        scope.launch {
                            val loaded = runCatching {
                                onLoadStory(next.senderChatId, next.storyId)
                            }.getOrNull()
                            if (loaded != null && activeStory?.storyId == next.storyId) {
                                activeStory = activeStory?.copy(content = loaded)
                            }
                        }
                    }
                } else null,
                onOpenChat = {
                    activeStory = null
                    if (story.senderChatId != 0L) onOpenChat(story.senderChatId)
                },
                onReact = { emoji ->
                    onReactToStory(story.storyId, resolvedOwnerId, emoji)
                },
                onFetchStats = {
                    onFetchStoryStats(story.storyId, resolvedOwnerId)
                },
                onEditCaption = { newCaption ->
                    val ok = onEditStoryCaption(story.storyId, newCaption, resolvedOwnerId)
                    if (ok) activeStory = activeStory?.copy(caption = newCaption)
                    ok
                },
                onDelete = if (isOwnStory) {
                    {
                        activeStory = null
                        onDeleteStory(story.storyId)
                    }
                } else null,
                onSaveToGallery = { src, isVid ->
                    saveStoryMediaToGallery(context, src, isVid)
                }
            )
        } else {
            StoryViewerDialog(
                story = story,
                storyIndex = currentIdx,
                totalStories = authorStories.size.coerceAtLeast(1),
                isOwnStory = isOwnStory,
                strings = strings,
                onDismiss = { activeStory = null },
                onPrev = if (hasPrev) {
                    {
                        val prev = authorStories[currentIdx - 1]
                        activeStory = prev
                        scope.launch {
                            val loaded = runCatching {
                                onLoadStory(prev.senderChatId, prev.storyId)
                            }.getOrNull()
                            if (loaded != null && activeStory?.storyId == prev.storyId) {
                                activeStory = activeStory?.copy(content = loaded)
                            }
                        }
                    }
                } else null,
                onNext = if (hasNext) {
                    {
                        val next = authorStories[currentIdx + 1]
                        activeStory = next
                        scope.launch {
                            val loaded = runCatching {
                                onLoadStory(next.senderChatId, next.storyId)
                            }.getOrNull()
                            if (loaded != null && activeStory?.storyId == next.storyId) {
                                activeStory = activeStory?.copy(content = loaded)
                            }
                        }
                    }
                } else null,
                onOpenChat = {
                    activeStory = null
                    if (story.senderChatId != 0L) onOpenChat(story.senderChatId)
                },
                onReact = { emoji ->
                    onReactToStory(story.storyId, resolvedOwnerId, emoji)
                },
                onFetchStats = {
                    onFetchStoryStats(story.storyId, resolvedOwnerId)
                },
                onEditCaption = { newCaption ->
                    val ok = onEditStoryCaption(story.storyId, newCaption, resolvedOwnerId)
                    if (ok) {
                        activeStory = activeStory?.copy(caption = newCaption)
                    }
                    ok
                },
                onDelete = if (isOwnStory) {
                    {
                        activeStory = null
                        onDeleteStory(story.storyId)
                    }
                } else null
            )
        }
    }

    if (showNewStoryCapture) {
        FluxNewStoryCaptureDialog(
            onDismiss = { showNewStoryCapture = false },
            onPickPhotoOrVideo = {
                showNewStoryCapture = false
                storyMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onTextStoryRendered = { renderedPath ->
                showNewStoryCapture = false
                storyEditorInput = InAppMediaInput.PhotoGallery(
                    paths = listOf(renderedPath),
                    initialIndex = 0,
                    startInEditor = true,
                    isStoryMode = true
                )
            },
            onCapturedMedia = { capturedPath, isVideo ->
                showNewStoryCapture = false
                storyEditorInput = if (isVideo) {
                    InAppMediaInput.VideoSingle(
                        path = capturedPath,
                        isStoryMode = true
                    )
                } else {
                    InAppMediaInput.PhotoGallery(
                        paths = listOf(capturedPath),
                        initialIndex = 0,
                        startInEditor = true,
                        isStoryMode = true
                    )
                }
            }
        )
    }

    storyEditorInput?.let { mediaInput ->
        InAppMediaViewerAndEditor(
            input = mediaInput,
            strings = strings,
            onDismiss = { storyEditorInput = null },
            onSendPhoto = { path, caption, _ ->
                storyEditorInput = null
                onPostPhotoStory(path, caption)
            },
            onSendVideo = { path, caption, _, dur, _ ->
                storyEditorInput = null
                onPostVideoStory(path, dur.toDouble().coerceAtLeast(1.0), caption)
            },
            onPostPhotoStory = { path, caption ->
                storyEditorInput = null
                onPostPhotoStory(path, caption)
            },
            onPostVideoStory = { path, dur, caption ->
                storyEditorInput = null
                onPostVideoStory(path, dur, caption)
            }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            strings = strings,
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { title, grp, ch, cnt, bots ->
                scope.launch {
                    onCreateFolder(title, grp, ch, cnt, bots)
                    showCreateFolderDialog = false
                }
            }
        )
    }
}

@Composable
private fun ChatFilterTabItem(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val visual = LocalFluxVisualConfig.current
    if (visual.isNewDesign) {
        com.example.ui.components.FluxUnderlineTabPill(
            label = label,
            count = count,
            selected = selected,
            onClick = onClick,
            testTag = testTag,
            modifier = modifier
        )
        return
    }
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(animMs, easing = FastOutSlowInEasing),
        label = "tab_bg"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 30.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = visual.springDamping,
            stiffness = visual.springStiffness
        ),
        label = "tab_indicator"
    )

    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = bgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (count > 0) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (indicatorWidth > 0.dp) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .width(indicatorWidth)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    chat: ChatItemUi,
    strings: FluxStrings,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPinToggle: () -> Unit,
    onMuteToggle: () -> Unit,
    onArchive: () -> Unit,
    onMarkRead: () -> Unit,
    onLeaveOrDelete: () -> Unit
) {
    val fluxColors = LocalFluxColors.current
    val visual = LocalFluxVisualConfig.current
    val compactMode = visual.compactMode
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    var menuExpanded by remember { mutableStateOf(false) }

    val rowSurfaceColor = if (visual.isNewDesign) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    }
    val rowBorderColor = if (visual.isNewDesign) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }

    Box(
        modifier = modifier.padding(
            horizontal = if (visual.isNewDesign) 0.dp else 10.dp,
            vertical = if (visual.isNewDesign) 0.dp else if (compactMode) 2.5.dp else 4.dp
        )
    ) {
        Surface(
            shape = if (visual.isNewDesign) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
            color = rowSurfaceColor,
            border = if (visual.isNewDesign) null else BorderStroke(0.8.dp, rowBorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = { menuExpanded = true }
                    )
                    .padding(
                        horizontal = if (visual.isNewDesign) 16.dp else 14.dp,
                        vertical = if (compactMode) 7.dp else if (visual.isNewDesign) 10.dp else 12.dp
                    )
                    .testTag("chat_item_${chat.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FluxAvatar(
                    title = chat.title,
                    localPath = chat.avatarLocalPath,
                    size = if (compactMode) 42.dp else 52.dp,
                    isOnline = chat.isOnline && !chat.isBot,
                    isSavedMessages = chat.kind == ChatKind.SAVED_MESSAGES
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (chat.isBot) {
                                Icon(
                                    imageVector = Icons.Rounded.SmartToy,
                                    contentDescription = "Бот",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(end = 3.dp)
                                )
                            } else if (chat.kind == ChatKind.CHANNEL) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .padding(end = 3.dp)
                                )
                            }
                            com.example.ui.components.AppleEmojiText(
                                text = if (chat.kind == ChatKind.SAVED_MESSAGES) strings.savedMessages else chat.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (chat.isVerified) {
                                FluxVerifiedBadge(
                                    size = 16.dp,
                                    contentDescription = strings.verifiedBadgeLabel,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                            FluxBadge(
                                userId = chat.peerUserId,
                                fallbackId = chat.id,
                                displayName = chat.title,
                                size = 16.dp,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            if (chat.isMuted) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .size(14.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (chat.lastMessageIsOutgoing) {
                                Icon(
                                    imageVector = if (chat.lastMessageIsRead) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = MaxUiHelpers.formatTimestamp(chat.lastMessageTimestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val typingTxt = chat.typingIndicatorText
                        if (typingTxt != null) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TypingDotsIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = typingTxt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (chat.draftText.isNotBlank()) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Черновик:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1
                                )
                                com.example.ui.components.AppleEmojiText(
                                    text = chat.draftText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            val thumbUrl = chat.lastMessageThumbUrl
                            val cleanPreview = if (!thumbUrl.isNullOrBlank()) {
                                chat.lastMessagePreview
                                    .removePrefix("📷 ")
                                    .removePrefix("🎬 ")
                                    .removePrefix("⭕ ")
                                    .removePrefix("✨ ")
                                    .trim()
                                    .ifBlank { chat.lastMessagePreview }
                            } else {
                                chat.lastMessagePreview
                            }
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!thumbUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                }
                                com.example.ui.components.AppleEmojiText(
                                    text = cleanPreview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (chat.isPinned) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = strings.pin,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            if (chat.unreadCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (chat.isMuted) MaterialTheme.colorScheme.outline
                                    else fluxColors.unreadBadge
                                ) {
                                    Text(
                                        text = chat.unreadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (chat.isMuted) MaterialTheme.colorScheme.onSurface
                                        else fluxColors.unreadBadgeText,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(if (chat.isPinned) strings.unpin else strings.pin) },
                onClick = {
                    menuExpanded = false
                    onPinToggle()
                }
            )
            DropdownMenuItem(
                text = { Text(if (chat.isMuted) strings.unmute else strings.mute) },
                onClick = {
                    menuExpanded = false
                    onMuteToggle()
                }
            )
            if (chat.unreadCount > 0) {
                DropdownMenuItem(
                    text = { Text(strings.markAsRead) },
                    onClick = {
                        menuExpanded = false
                        onMarkRead()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(if (chat.isArchived) strings.unarchiveChat else strings.archiveChat) },
                onClick = {
                    menuExpanded = false
                    onArchive()
                }
            )
            DropdownMenuItem(
                text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                onClick = {
                    menuExpanded = false
                    onLeaveOrDelete()
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatBottomSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onImportPhoneContacts: suspend (List<String>) -> Int,
    onOpenUserChat: (Long) -> Unit,
    onOpenSavedMessages: () -> Unit,
    onCreateGroup: (String, List<Long>) -> Unit,
    onCreateChannel: (String, String) -> Unit,
    onOpenCreateWizard: (Boolean, List<UserProfileUi>) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<UserProfileUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var importingContacts by remember { mutableStateOf(false) }
    var importStatusMessage by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf(0) } // 0 = Contacts, 1 = New Group, 2 = New Channel
    var titleInput by remember { mutableStateOf("") }
    var descInput by remember { mutableStateOf("") }
    val selectedMembers = remember { mutableStateListOf<Long>() }

    fun runPhoneContactsImport() {
        scope.launch {
            importingContacts = true
            importStatusMessage = null
            val phones = withContext(Dispatchers.IO) {
                val collected = linkedSetOf<String>()
                runCatching {
                    context.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        while (cursor.moveToNext() && collected.size < 180) {
                            if (numIdx >= 0) {
                                val raw = cursor.getString(numIdx).orEmpty().trim()
                                if (raw.length >= 7) collected.add(raw)
                            }
                        }
                    }
                }
                collected.toList()
            }
            val synced = onImportPhoneContacts(phones)
            contacts = onFetchContacts()
            importingContacts = false
            importStatusMessage = if (synced > 0) "+$synced" else "${contacts.size}"
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) runPhoneContactsImport()
    }

    LaunchedEffect(Unit) {
        contacts = onFetchContacts()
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
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = when (mode) {
                    1 -> strings.newGroup
                    2 -> strings.newChannel
                    else -> strings.newChat
                },
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (mode == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenSavedMessages),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null)
                            Text(strings.savedMessages, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenCreateWizard(false, contacts) }
                            .testTag("new_chat_create_group_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.GroupAdd, contentDescription = null)
                            Text(strings.newGroup, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenCreateWizard(true, contacts) }
                            .testTag("new_chat_create_channel_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Campaign, contentDescription = null)
                            Text(strings.newChannel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !importingContacts) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.READ_CONTACTS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    runPhoneContactsImport()
                                } else {
                                    contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                }
                            }
                            .testTag("import_phone_contacts_button"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (importingContacts) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.ContactPhone, contentDescription = strings.importContactsAction)
                            }
                            Text(
                                text = importStatusMessage?.let { "${strings.importContactsAction} ($it)" }
                                    ?: strings.importContactsAction,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(strings.contacts, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                if (loading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(modifier = Modifier.height(280.dp)) {
                        items(contacts, key = { it.id }) { contact ->
                            val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUserChat(contact.id) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FluxAvatar(title = fullName, localPath = contact.avatarLocalPath, size = 42.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(fullName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        if (contact.isVerified) {
                                            FluxVerifiedBadge(size = 15.dp, contentDescription = strings.verifiedBadgeLabel)
                                        }
                                        FluxBadge(
                                            userId = contact.id,
                                            displayName = fullName,
                                            size = 16.dp
                                        )
                                    }
                                    if (contact.username.isNotBlank()) {
                                        Text(contact.username, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (mode == 1) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text(strings.newGroup) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(contacts, key = { it.id }) { contact ->
                        val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
                        val checked = contact.id in selectedMembers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedMembers.remove(contact.id) else selectedMembers.add(contact.id)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FluxAvatar(title = fullName, localPath = contact.avatarLocalPath, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(fullName, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (checked) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { mode = 0 }, modifier = Modifier.weight(1f)) { Text(strings.cancel) }
                    Button(
                        onClick = { onCreateGroup(titleInput.trim(), selectedMembers.toList()) },
                        enabled = titleInput.isNotBlank() && selectedMembers.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text(strings.continueAction) }
                }
            } else {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text(strings.newChannel) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = descInput,
                    onValueChange = { descInput = it },
                    label = { Text("Описание") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { mode = 0 }, modifier = Modifier.weight(1f)) { Text(strings.cancel) }
                    Button(
                        onClick = { onCreateChannel(titleInput.trim(), descInput.trim()) },
                        enabled = titleInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text(strings.continueAction) }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun StoryViewerDialog(
    story: StoryStatusUi,
    storyIndex: Int = 0,
    totalStories: Int = 1,
    isOwnStory: Boolean = false,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onPrev: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onOpenChat: () -> Unit,
    onReact: ((String) -> Unit)? = null,
    onFetchStats: (suspend () -> StoryStatsUi)? = null,
    onEditCaption: (suspend (String) -> Boolean)? = null,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val storyScope = rememberCoroutineScope()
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
    var showEditDialog by remember(story.storyId) { mutableStateOf(false) }
    var isHolding by remember(story.storyId) { mutableStateOf(false) }
    var isDownloadingStory by remember(story.storyId) { mutableStateOf(false) }
    var isMediaReady by remember(story.storyId, mediaSrc) { mutableStateOf(false) }
    var mediaError by remember(story.storyId, mediaSrc) { mutableStateOf(false) }
    var reloadNonce by remember(story.storyId) { mutableIntStateOf(0) }
    var isMuted by remember { mutableStateOf(false) }
    var emptySrcTimedOut by remember(story.storyId, mediaSrc) { mutableStateOf(false) }
    var liveStats by remember(story.storyId) {
        mutableStateOf<StoryStatsUi?>(
            if (story.viewsCount > 0 || story.reactionsCount > 0) {
                StoryStatsUi(
                    storyId = story.storyId,
                    viewsCount = story.viewsCount,
                    reactionsCount = story.reactionsCount,
                    viewers = emptyList()
                )
            } else null
        )
    }

    LaunchedEffect(story.storyId, isOwnStory) {
        if (isOwnStory && onFetchStats != null) {
            val loaded = runCatching { onFetchStats() }.getOrNull()
            if (loaded != null) {
                liveStats = loaded
            }
        }
    }

    LaunchedEffect(story.storyId, mediaSrc) {
        emptySrcTimedOut = false
        if (mediaSrc.isNullOrBlank()) {
            delay(5_000L)
            emptySrcTimedOut = true
        }
    }

    val paused = showStatsSheet || showEditDialog || isHolding || isDownloadingStory || !isMediaReady || mediaError

    LaunchedEffect(story.storyId, paused, durationMs) {
        if (paused) return@LaunchedEffect
        val remaining = ((1f - progress.value).coerceIn(0f, 1f) * durationMs).toInt().coerceAtLeast(150)
        progress.animateTo(1f, animationSpec = tween(durationMillis = remaining, easing = LinearEasing))
        if (onNext != null) onNext() else onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Fullscreen media content with proper Fit scaling, loading spinner, and error retry
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                when (story.content) {
                    is StoryContentUi.Photo -> {
                        if (!mediaSrc.isNullOrBlank()) {
                            val imageRequest = remember(mediaSrc, reloadNonce) {
                                ImageRequest.Builder(context)
                                    .data(if (mediaSrc.startsWith("http")) mediaSrc else File(mediaSrc))
                                    .crossfade(true)
                                    .setParameter("story_retry", reloadNonce)
                                    .build()
                            }
                            val painter = rememberAsyncImagePainter(model = imageRequest)
                            val painterState = painter.state
                            LaunchedEffect(painterState) {
                                when (painterState) {
                                    is AsyncImagePainter.State.Success -> {
                                        isMediaReady = true
                                        mediaError = false
                                    }
                                    is AsyncImagePainter.State.Error -> {
                                        isMediaReady = false
                                        mediaError = true
                                    }
                                    else -> {
                                        isMediaReady = false
                                        mediaError = false
                                    }
                                }
                            }
                            Image(
                                painter = painter,
                                contentDescription = story.senderName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    is StoryContentUi.Video -> {
                        if (!mediaSrc.isNullOrBlank()) {
                            val videoUri = remember(mediaSrc) {
                                if (mediaSrc.startsWith("http") || mediaSrc.startsWith("content://") || mediaSrc.startsWith("file://")) {
                                    Uri.parse(mediaSrc)
                                } else {
                                    Uri.fromFile(File(mediaSrc))
                                }
                            }
                            val exoPlayer = remember(story.storyId, mediaSrc, reloadNonce) {
                                ExoPlayer.Builder(context).build().apply {
                                    repeatMode = Player.REPEAT_MODE_ONE
                                    setMediaItem(MediaItem.fromUri(videoUri))
                                    prepare()
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                val listener = object : Player.Listener {
                                    override fun onPlaybackStateChanged(state: Int) {
                                        when (state) {
                                            Player.STATE_READY -> {
                                                val dur = exoPlayer.duration
                                                if (dur in 2_000L..120_000L) {
                                                    videoDurationMs = dur.coerceIn(4_000L, 60_000L)
                                                }
                                                isMediaReady = true
                                                mediaError = false
                                            }
                                            Player.STATE_BUFFERING -> {
                                                isMediaReady = false
                                            }
                                            else -> Unit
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
                            LaunchedEffect(exoPlayer, showStatsSheet, showEditDialog, isHolding, mediaError, isMuted) {
                                exoPlayer.volume = if (isMuted) 0f else 1f
                                exoPlayer.playWhenReady = !showStatsSheet && !showEditDialog && !isHolding && !mediaError
                            }
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        player = exoPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== exoPlayer) {
                                        view.player = exoPlayer
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                if ((mediaSrc.isNullOrBlank() && !emptySrcTimedOut) || (!mediaSrc.isNullOrBlank() && !isMediaReady && !mediaError)) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            // Gesture layer: press-and-hold to pause, tap left 1/3 for prev, tap right 2/3 for next/close
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(story.storyId, onPrev, onNext) {
                        detectTapGestures(
                            onPress = {
                                isHolding = true
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    isHolding = false
                                }
                            },
                            onTap = { offset ->
                                if (offset.x < size.width * 0.35f) {
                                    onPrev?.invoke()
                                } else {
                                    if (onNext != null) onNext() else onDismiss()
                                }
                            }
                        )
                    }
            )

            // Error / Retry overlay above gesture layer so retry button is directly clickable
            if (mediaError || (mediaSrc.isNullOrBlank() && emptySrcTimedOut)) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isVideo) "Не удалось загрузить видео истории" else "Не удалось загрузить фото истории",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            mediaError = false
                            isMediaReady = false
                            reloadNonce += 1
                        },
                        modifier = Modifier.testTag("story_media_retry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Повторить")
                    }
                }
            }

            // Top segmented progress + header
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val count = totalStories.coerceIn(1, 12)
                    repeat(count) { idx ->
                        val segProgress = when {
                            idx < storyIndex -> 1f
                            idx == storyIndex -> progress.value
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { segProgress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        FluxAvatar(title = story.senderName, localPath = story.senderAvatarPath, size = 38.dp)
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                com.example.ui.components.AppleEmojiText(
                                    text = story.senderName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FluxBadge(
                                    userId = story.senderChatId.takeIf { it != 0L },
                                    displayName = story.senderName,
                                    size = 17.dp
                                )
                            }
                            Text(
                                text = MaxUiHelpers.formatTimestamp(story.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isVideo) {
                            IconButton(
                                onClick = { isMuted = !isMuted },
                                modifier = Modifier.testTag("story_mute_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (isMuted) "Включить звук" else "Выключить звук",
                                    tint = Color.White
                                )
                            }
                        }
                        if (!mediaSrc.isNullOrBlank()) {
                            IconButton(
                                enabled = !isDownloadingStory,
                                onClick = {
                                    isDownloadingStory = true
                                    storyScope.launch {
                                        val ok = saveStoryMediaToGallery(context, mediaSrc, isVideo)
                                        isDownloadingStory = false
                                        android.widget.Toast.makeText(
                                            context,
                                            if (ok) "История сохранена в галерею" else "Не удалось сохранить историю",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.testTag("story_download_button")
                            ) {
                                if (isDownloadingStory) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Скачать историю",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                        if (onDelete != null) {
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = Color.White)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                        }
                    }
                }
            }

            // Bottom caption + reply bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (story.caption.isNotBlank()) {
                    com.example.ui.components.AppleEmojiText(
                        text = story.caption,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
                if (onReact != null && !isOwnStory) {
                    var isLiked by remember(story.storyId, story.myReaction) {
                        mutableStateOf(story.myReaction.isNotBlank())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                val nextLiked = !isLiked
                                isLiked = nextLiked
                                onReact(if (nextLiked) "❤️" else "")
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isLiked) Color(0x45FF4D67) else Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("story_like_toggle_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isLiked) "Убрать лайк" else "Нравится",
                                    tint = if (isLiked) Color(0xFFFF4D67) else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = if (isLiked) "Понравилось" else "Нравится",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isOwnStory && onFetchStats != null) {
                        val viewsDisplay = maxOf(story.viewsCount, liveStats?.viewsCount ?: 0)
                        val reactsDisplay = maxOf(story.reactionsCount, liveStats?.reactionsCount ?: 0)
                        Button(
                            onClick = { showStatsSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("story_views_stats_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (viewsDisplay > 0 || reactsDisplay > 0) {
                                    "Просмотры: $viewsDisplay  •  ❤️ $reactsDisplay"
                                } else {
                                    "Просмотры и реакции"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (story.senderChatId != 0L) {
                        Button(
                            onClick = onOpenChat,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.reply)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(if (isOwnStory || story.senderChatId != 0L) 0.55f else 1f)
                    ) {
                        Text(strings.close, color = Color.White)
                    }
                }
            }
        }
    }

    if (showStatsSheet && onFetchStats != null) {
        StoryStatsBottomSheet(
            storyId = story.storyId,
            initialStats = liveStats,
            onDismiss = { showStatsSheet = false },
            onLoadStats = {
                val loaded = onFetchStats()
                liveStats = loaded
                loaded
            }
        )
    }

    if (showEditDialog && onEditCaption != null) {
        EditStoryCaptionDialog(
            initialCaption = story.caption,
            onDismiss = { showEditDialog = false },
            onSave = onEditCaption
        )
    }
}

internal suspend fun saveStoryMediaToGallery(
    context: android.content.Context,
    mediaSrc: String,
    isVideo: Boolean
): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        val bytes: ByteArray = if (mediaSrc.startsWith("http://", ignoreCase = true) || mediaSrc.startsWith("https://", ignoreCase = true)) {
            val conn = java.net.URL(mediaSrc).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.inputStream.use { it.readBytes() }
        } else {
            val f = File(mediaSrc)
            if (f.exists()) f.readBytes() else {
                context.contentResolver.openInputStream(Uri.parse(mediaSrc))?.use { it.readBytes() }
                    ?: return@runCatching false
            }
        }
        if (bytes.isEmpty()) return@runCatching false

        val ext = if (isVideo) "mp4" else "jpg"
        val mime = if (isVideo) "video/mp4" else "image/jpeg"
        val fileName = "flux_story_${System.currentTimeMillis()}.$ext"

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val collection = if (isVideo) {
                android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = if (isVideo) {
                "${android.os.Environment.DIRECTORY_MOVIES}/Flux"
            } else {
                "${android.os.Environment.DIRECTORY_PICTURES}/Flux"
            }
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@runCatching false
            values.clear()
            values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            val dir = context.getExternalFilesDir(
                if (isVideo) android.os.Environment.DIRECTORY_MOVIES else android.os.Environment.DIRECTORY_PICTURES
            ) ?: context.filesDir
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            true
        }
    }.getOrDefault(false)
}

