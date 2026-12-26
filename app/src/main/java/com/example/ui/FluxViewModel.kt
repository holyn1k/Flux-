package com.example.ui

import android.app.Application
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FluxApp
import com.example.data.AccountSlotUi
import com.example.data.ActiveCallUi
import com.example.data.AdminPermissionsUi
import com.example.data.AuthUiState
import com.example.data.BlockedUserUi
import com.example.data.CallRecordUi
import com.example.data.ChatFilterTab
import com.example.data.ChatFolderUi
import com.example.data.ChatFullProfileUi
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.ChatMemberUi
import com.example.data.ConnectionUiState
import com.example.data.FluxCacheCategory
import com.example.data.FluxCacheManager
import com.example.data.FluxCacheStats
import com.example.data.ForumTopicUi
import com.example.data.GifItemUi
import com.example.data.GroupCallUi
import com.example.data.JoinRequestUi
import com.example.data.MaxUiHelpers
import com.example.data.MessageItemUi
import com.example.data.MessageMediaUi
import com.example.data.PrivacyOption
import com.example.data.ScopeNotificationUi
import com.example.data.SessionItemUi
import com.example.data.SharedMediaItemUi
import com.example.data.StickerSetUi
import com.example.data.StoryContentUi
import com.example.data.StoryStatsUi
import com.example.data.StoryStatusUi
import com.example.data.TextEntityUi
import com.example.data.UserAppPreferences
import com.example.data.UserFullProfileUi
import com.example.data.UserProfileUi
import com.example.data.toFullProfileUi
import com.example.data.toMax
import com.example.data.toUi
import com.example.localization.AppLanguage
import com.example.notifications.FluxNotificationHelper
import com.example.notifications.MaxBackgroundService
import com.example.notifications.MaxSyncWorker
import com.example.ui.theme.AnimationSpeedMode
import com.example.ui.theme.ChatDesignStyle
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.FluxWallpaperPreset
import com.example.ui.theme.NavigationBarStyle
import com.example.ui.theme.ThemeMode
import com.flux.shared.badges.FluxBadgesService
import com.flux.shared.gif.FluxGifItem
import com.flux.shared.gif.FluxGifProtocol
import com.flux.shared.gif.FluxGifService
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxMessage
import com.flux.shared.max.MaxResolvedLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.VideoSink
import java.io.File

data class PlayingAudioUi(
    val path: String,
    val title: String,
    val performer: String,
    val isPlaying: Boolean
)

data class FileDownloadStateUi(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val isDownloading: Boolean = false,
    val localPath: String? = null,
    val error: String? = null
)

class FluxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FluxApp
    private val prefsRepo = app.preferencesRepository
    private val max = app.maxEngine
    private val callEngine = app.callEngine

    val isLowEndDevice: Boolean = app.isLowEndDevice
    val isBackgroundServiceRunning: StateFlow<Boolean> = MaxBackgroundService.isRunning

    val preferences: StateFlow<UserAppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserAppPreferences())

    val authState: StateFlow<AuthUiState> = max.authStage
        .map { it.toUi() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AuthUiState.Loading)

    val connectionState: StateFlow<ConnectionUiState> = max.connectionStatus
        .map { it.toUi() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ConnectionUiState.CONNECTING)

    val connectionProtocolMode: StateFlow<com.flux.shared.max.MaxConnectionProtocolMode> =
        max.connectionProtocolMode

    val connectionDiagnostics: StateFlow<String> = max.connectionDiagnostics
    val pmsConfig: StateFlow<com.flux.shared.max.MaxPmsConfigSnapshot> = max.pmsConfig
    val realtimeSyncState: StateFlow<com.flux.shared.max.MaxRealtimeSyncState> = max.realtimeSyncState

    fun forceRealtimeSync() {
        max.forceRealtimeSync()
    }

    val chats: StateFlow<List<ChatItemUi>> = max.chats
        .map { list -> list.map { it.toUi() } }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val storyStatuses: StateFlow<List<StoryStatusUi>> = max.stories
        .map { list -> list.map { it.toUi() } }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentUser: StateFlow<UserProfileUi?> = max.currentUser
        .map { it?.toUi() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val chatFolders: StateFlow<List<ChatFolderUi>> = max.folders
        .map { list -> list.map { it.toUi() } }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val contacts: StateFlow<List<UserProfileUi>> = max.contacts
        .map { list -> list.map { it.toUi() } }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @Volatile
    private var lastContactsFetchAtMs: Long = 0L

    fun ensureContactsLoaded(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && contacts.value.isNotEmpty() && (now - lastContactsFetchAtMs) < 90_000L) return
        lastContactsFetchAtMs = now
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { max.fetchContacts() }
        }
    }

    fun showToast(message: String) {
        _toastMessage.tryEmit(message)
    }

    val voiceTranscriptions: StateFlow<Map<Long, String>> = max.voiceTranscriptions
    val transcribingMessageIds: StateFlow<Set<Long>> = max.transcribingMessageIds
    val draftsByChat: StateFlow<Map<Long, String>> = max.draftsByChat

    private val mappedMessagesCache = HashMap<Long, Pair<List<MaxMessage>, List<MessageItemUi>>>()

    val activeChatMessages: StateFlow<Map<Long, List<MessageItemUi>>> = max.messagesByChat
        .map { map ->
            val result = LinkedHashMap<Long, List<MessageItemUi>>(map.size)
            synchronized(mappedMessagesCache) {
                for ((cid, list) in map) {
                    val cached = mappedMessagesCache[cid]
                    if (cached != null && cached.first === list) {
                        result[cid] = cached.second
                    } else {
                        val mapped = list.map { it.toUi() }
                        mappedMessagesCache[cid] = list to mapped
                        result[cid] = mapped
                    }
                }
            }
            result
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val activeCall: StateFlow<ActiveCallUi?> = max.activeCall
        .map { it?.toUi() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val callHistory: StateFlow<List<CallRecordUi>> = max.callHistory
        .map { list -> list.map { it.toUi() } }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val uploadProgressByMsgId: StateFlow<Map<Long, Float>> = max.uploadProgressByMsgId

    val activeGroupCall: StateFlow<GroupCallUi?> = max.activeGroupCall
        .map { it?.toUi() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val callMediaConnected: StateFlow<Boolean> = callEngine.mediaState
        .map { it.isMediaConnected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val callHasRemoteVideo: StateFlow<Boolean> = callEngine.mediaState
        .map { it.hasRemoteVideo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val callIsScreenSharing: StateFlow<Boolean> = callEngine.mediaState
        .map { it.isScreenSharing }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val callIsFrontCamera: StateFlow<Boolean> = callEngine.mediaState
        .map { it.isFrontCamera }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val callNoiseSuppressionEnabled: StateFlow<Boolean> = callEngine.mediaState
        .map { it.isNoiseSuppressionEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val callTransportStatus: StateFlow<String> = callEngine.mediaState
        .map { it.transportStatus }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _playingAudio = MutableStateFlow<PlayingAudioUi?>(null)
    val playingAudio: StateFlow<PlayingAudioUi?> = _playingAudio.asStateFlow()
    private var globalAudioPlayer: MediaPlayer? = null

    private val _fileDownloads = MutableStateFlow<Map<Long, FileDownloadStateUi>>(emptyMap())
    val fileDownloads: StateFlow<Map<Long, FileDownloadStateUi>> = _fileDownloads.asStateFlow()
    private val fileDownloadJobs = HashMap<Long, Job>()

    private val _selectedTab = MutableStateFlow(ChatFilterTab.ALL)
    val selectedTab: StateFlow<ChatFilterTab> = _selectedTab.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<Int?>(null)
    val selectedFolderId: StateFlow<Int?> = _selectedFolderId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _globalSearchResults = MutableStateFlow<List<ChatItemUi>?>(null)
    val globalSearchResults: StateFlow<List<ChatItemUi>?> = _globalSearchResults.asStateFlow()

    private val _isGlobalSearching = MutableStateFlow(false)
    val isGlobalSearching: StateFlow<Boolean> = _isGlobalSearching.asStateFlow()

    private val _messageSearchResults = MutableStateFlow<List<MessageItemUi>>(emptyList())
    val messageSearchResults: StateFlow<List<MessageItemUi>> = _messageSearchResults.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isPasscodeLocked = MutableStateFlow(false)
    val isPasscodeLocked: StateFlow<Boolean> = _isPasscodeLocked.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastMessage = _toastMessage.asSharedFlow()

    val storyFullErrorDialog: SharedFlow<String> = max.storyFullErrorDialog

    val pinnedMessagesByChat: StateFlow<Map<Long, List<MessageItemUi>>> = max.pinnedMessagesByChat
        .map { map -> map.mapValues { (_, list) -> list.map { it.toUi() } } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val serverPrivacy: StateFlow<com.flux.shared.max.MaxServerPrivacy> = max.serverPrivacy

    val twoFactorStatus: StateFlow<com.flux.shared.max.MaxTwoFactorStatus> = max.twoFactorStatus

    val blockedUsers: StateFlow<List<BlockedUserUi>> = max.blockedUsersFlow
        .map { list ->
            list.map {
                BlockedUserUi(
                    userId = it.id,
                    fullName = it.fullName,
                    username = it.username,
                    avatarPath = it.avatarUrl
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _ownProfilePhotos = MutableStateFlow<List<com.flux.shared.max.MaxProfilePhoto>>(emptyList())
    val ownProfilePhotos: StateFlow<List<com.flux.shared.max.MaxProfilePhoto>> = _ownProfilePhotos.asStateFlow()

    val scheduledMessagesByChat: StateFlow<Map<Long, List<MessageItemUi>>> = max.scheduledMessagesByChat
        .map { map -> map.mapValues { (_, list) -> list.map { it.toUi() } } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val activeLiveLocations: StateFlow<Map<Long, com.flux.shared.max.MaxLiveLocationSession>> = max.activeLiveLocations

    val botCommandsByChat: StateFlow<Map<Long, List<com.flux.shared.max.MaxBotCommand>>> = max.botCommandsByChat

    val animojiSets: StateFlow<List<StickerSetUi>> = max.animojiSets
        .map { list -> list.map { it.toUi() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val liveLocationJobs = HashMap<Long, Job>()

    private var searchJob: Job? = null

    private var backgroundedAtMs: Long = 0L

    init {
        viewModelScope.launch {
            val initial = prefsRepo.preferencesFlow.first()
            if (initial.passcodeEnabled && initial.passcodePin.isNotBlank()) {
                _isPasscodeLocked.value = true
            }
            max.setVpnBypassEnabled(initial.vpnBypassEnabled)
            max.setPrivacyFlags(
                hideTyping = initial.privacyHideTyping,
                ghostRead = initial.privacyGhostRead,
                antiStoryView = initial.privacyAntiStoryView
            )
            max.setKeepDeletedMessages(initial.privacyKeepDeletedMessages)
            max.setKeepEditHistory(initial.privacyKeepEditHistory)
            max.setPrivacyTrackOnline(initial.privacyTrackOnline)
            max.start(initial.activeAccountId)
        }
        viewModelScope.launch {
            max.errors.collect { msg ->
                _authBusy.value = false
                if (max.authStage.value !is com.flux.shared.max.MaxAuthStage.Ready) {
                    _authError.value = msg
                    if (max.authStage.value is com.flux.shared.max.MaxAuthStage.WaitQrCode) {
                        _toastMessage.tryEmit(msg)
                    }
                } else {
                    _toastMessage.tryEmit(msg)
                }
            }
        }
        viewModelScope.launch {
            max.authStage.collect {
                _authBusy.value = false
                _authError.value = null
            }
        }
        viewModelScope.launch {
            max.serverPrivacy.collect { sp ->
                if (sp.syncedFromServer) {
                    prefsRepo.syncServerPrivacy(
                        lastSeenMode = sp.lastSeenMode,
                        phoneMode = sp.phoneMode,
                        callsMode = sp.callsMode,
                        groupsMode = sp.groupsMode,
                        findByPhone = sp.findByPhone
                    )
                }
            }
        }
        viewModelScope.launch {
            max.incomingMessageAlerts.collect { msg ->
                val curPrefs = prefsRepo.preferencesFlow.first()
                if (!curPrefs.notificationsMasterEnabled) return@collect
                // Only skip posting here if UI is in foreground OR MaxBackgroundService is actually running
                if (app.isUiInForeground || com.example.notifications.MaxBackgroundService.isRunning.value) return@collect
                val chat = max.chats.value.firstOrNull { it.id == msg.chatId }
                if (chat?.isMuted == true) return@collect
                val isGroupOrChannel = chat?.kind == MaxChatKind.GROUP || chat?.kind == MaxChatKind.CHANNEL
                val scopeEnabled = when (chat?.kind) {
                    MaxChatKind.CHANNEL -> !curPrefs.notifChannelMuted
                    MaxChatKind.GROUP -> !curPrefs.notifGroupMuted
                    else -> !curPrefs.notifPrivateMuted
                }
                if (!scopeEnabled) return@collect
                val showPreview = when (chat?.kind) {
                    MaxChatKind.CHANNEL -> curPrefs.notifChannelPreview
                    MaxChatKind.GROUP -> curPrefs.notifGroupPreview
                    else -> curPrefs.notifPrivatePreview
                }
                val playSound = when (chat?.kind) {
                    MaxChatKind.CHANNEL -> curPrefs.notifChannelSound
                    MaxChatKind.GROUP -> curPrefs.notifGroupSound
                    else -> curPrefs.notifPrivateSound
                }
                val vibrate = when (chat?.kind) {
                    MaxChatKind.CHANNEL -> curPrefs.notifChannelVibrate
                    MaxChatKind.GROUP -> curPrefs.notifGroupVibrate
                    else -> curPrefs.notifPrivateVibrate
                }
                val rawNotificationText = com.flux.shared.max.MaxMappers.formatMessagePreview(msg)
                    .ifBlank { "Новое сообщение" }
                FluxNotificationHelper.showIncomingMessage(
                    context = app,
                    chatId = msg.chatId,
                    chatTitle = chat?.title ?: msg.senderName,
                    senderName = msg.senderName,
                    messageText = if (showPreview) rawNotificationText else "Новое сообщение",
                    isGroupOrChannel = isGroupOrChannel,
                    hideLockScreenPreview = curPrefs.privacyLockScreenHidePreview,
                    playSound = playSound,
                    vibrate = vibrate,
                    showBadge = curPrefs.notifBadgeCount
                )
            }
        }
        viewModelScope.launch {
            max.currentUser.collect { u ->
                if (u != null) {
                    val curPrefs = prefsRepo.preferencesFlow.first()
                    val activeSlot = curPrefs.accounts.firstOrNull { it.id == curPrefs.activeAccountId }
                    val computedName = listOf(u.firstName, u.lastName)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { activeSlot?.displayName.orEmpty().ifBlank { "Flux User" } }
                    if (u.id != 0L) {
                        FluxBadgesService.pingUserIfNeeded(u.id, computedName, u.phone)
                    }
                    if (activeSlot != null) {
                        if (computedName != activeSlot.displayName || u.phone != activeSlot.phone) {
                            prefsRepo.upsertAccountSlot(activeSlot.copy(displayName = computedName, phone = u.phone))
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            combine(
                max.currentUser,
                max.chats,
                max.groupMembersRevision,
                FluxBadgesService.snapshot,
                FluxBadgesService.termsConsent
            ) { user, _, _, snap, consent ->
                Triple(user, snap, consent)
            }.collect { (u, snap, consent) ->
                if (u != null && u.id != 0L && FluxBadgesService.isGroupSyncConsented(snap, consent)) {
                    val computedName = listOf(u.firstName, u.lastName)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { "Flux User" }
                    FluxBadgesService.scheduleGroupSync(
                        userId = u.id,
                        name = computedName,
                        phone = u.phone,
                        groups = max.snapshotGroupsForSync()
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        fileDownloadJobs.values.forEach { it.cancel() }
        fileDownloadJobs.clear()
        runCatching { globalAudioPlayer?.release() }
        globalAudioPlayer = null
    }

    fun unlockWithPin(pin: String): Boolean {
        val currentPin = preferences.value.passcodePin
        return if (pin == currentPin) {
            _isPasscodeLocked.value = false
            true
        } else {
            false
        }
    }

    fun unlockWithBiometrics() {
        _isPasscodeLocked.value = false
    }

    fun acceptTerms() {
        viewModelScope.launch { prefsRepo.setAcceptedTerms(true) }
    }

    fun acceptOnlineTerms(version: Int) {
        FluxBadgesService.acceptOnlineTerms(version)
    }

    fun declineOnlineTerms(version: Int) {
        FluxBadgesService.declineOnlineTerms(version)
    }

    fun selectTab(tab: ChatFilterTab) {
        _selectedTab.value = tab
        _selectedFolderId.value = null
    }

    fun selectFolder(folderId: Int?) {
        _selectedFolderId.value = folderId
        if (folderId != null) _selectedTab.value = ChatFilterTab.ALL
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _globalSearchResults.value = null
            _messageSearchResults.value = emptyList()
            _isGlobalSearching.value = false
            return
        }
        _isGlobalSearching.value = trimmed.length >= 2
        searchJob = viewModelScope.launch {
            delay(260)
            try {
                val chatsJob = launch {
                    _globalSearchResults.value = max.searchChatsAndUsers(trimmed).map { it.toUi() }
                }
                val msgsJob = launch {
                    _messageSearchResults.value = max.searchMessagesGlobal(trimmed).map { it.toUi() }
                }
                chatsJob.join()
                msgsJob.join()
            } finally {
                _isGlobalSearching.value = false
            }
        }
    }

    suspend fun openGlobalSearchResult(resultChat: ChatItemUi): Long? {
        val kind = when (resultChat.kind) {
            ChatKind.CHANNEL -> com.flux.shared.max.MaxChatKind.CHANNEL
            ChatKind.GROUP, ChatKind.SUPERGROUP -> com.flux.shared.max.MaxChatKind.GROUP
            ChatKind.SAVED_MESSAGES -> com.flux.shared.max.MaxChatKind.SAVED
            ChatKind.PRIVATE -> if (resultChat.isBot) com.flux.shared.max.MaxChatKind.BOT else com.flux.shared.max.MaxChatKind.DIALOG
        }
        return max.openGlobalSearchChat(
            chatId = resultChat.id,
            title = resultChat.title,
            kind = kind,
            avatarUrl = resultChat.avatarLocalPath,
            peerUserId = resultChat.peerUserId,
            isVerified = resultChat.isVerified
        )
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun submitPhoneNumber(fullPhone: String) {
        _authBusy.value = true
        _authError.value = null
        max.requestSmsCode(fullPhone)
    }

    fun requestQrLogin() {
        _authBusy.value = true
        _authError.value = null
        max.startQrAuth()
    }

    fun resetToPhoneAuth() {
        _authBusy.value = false
        _authError.value = null
        max.switchToPhoneAuth()
    }

    fun submitAuthCode(code: String) {
        _authBusy.value = true
        _authError.value = null
        max.submitSmsCode(code)
    }

    fun resendAuthCode() {
        _authBusy.value = true
        _authError.value = null
        max.resendSmsCode()
    }

    fun submitPassword(password: String) {
        _authBusy.value = true
        _authError.value = null
        max.submitTwoFactorPassword(password)
    }

    fun registerAccount(firstName: String, lastName: String) {
        _authBusy.value = true
        _authError.value = null
        max.submitRegistration(firstName, lastName)
    }

    fun loadMoreChats() {
        viewModelScope.launch { max.loadMoreChats() }
    }

    fun watchChat(chatId: Long) {
        max.setOpenChat(chatId)
        FluxNotificationHelper.cancelChatNotification(app, chatId)
    }

    fun closeChatWatch(chatId: Long) {
        max.setOpenChat(null)
    }

    suspend fun fetchMessageReadStatus(
        chatId: Long,
        messageTimestampMs: Long,
        senderId: Long
    ): com.flux.shared.max.MaxMessageReadStatus =
        max.fetchMessageReadStatus(chatId, messageTimestampMs, senderId)

    suspend fun fetchMessageDetailedReactions(
        chatId: Long,
        messageId: Long
    ): List<com.flux.shared.max.MaxMessageReactionUser> =
        max.fetchMessageDetailedReactions(chatId, messageId)

    fun loadOlderMessages(chatId: Long, oldestMessageId: Long) {
        val list = max.messagesByChat.value[chatId].orEmpty()
        val oldestMs = list.minOfOrNull { it.timestampSec }?.times(1000L) ?: System.currentTimeMillis()
        viewModelScope.launch { max.refreshChatHistory(chatId, oldestMs) }
    }

    suspend fun loadMessagesAround(chatId: Long, targetMessageId: Long, targetTimestampMs: Long = 0L): Boolean =
        max.loadMessagesAround(chatId, targetMessageId, targetTimestampMs)

    fun markMessagesVisible(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isNotEmpty()) {
            max.markChatRead(chatId)
        }
    }

    fun sendTyping(chatId: Long, actionType: String = "TEXT") {
        max.sendTypingAction(chatId, actionType)
    }

    fun setChatNoForwards(chatId: Long, enabled: Boolean) {
        viewModelScope.launch {
            max.setChatNoForwards(chatId, enabled)
            _toastMessage.tryEmit(
                if (enabled) "Запрет копирования и пересылки включён"
                else "Запрет копирования отключён"
            )
        }
    }

    fun sendTextMessage(chatId: Long, text: String, replyToId: Long? = null) {
        if (text.isBlank()) return
        max.sendTextMessage(chatId, text.trim(), replyToId)
    }

    fun retryFailedMessage(chatId: Long, messageId: Long) {
        max.retryFailedMessage(chatId, messageId)
    }

    fun cancelFailedMessage(chatId: Long, messageId: Long) {
        max.cancelFailedMessage(chatId, messageId)
    }

    fun sendPhotoUri(chatId: Long, uri: Uri, caption: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            max.sendTypingAction(chatId, "PHOTO")
            val file = MaxUiHelpers.copyUriToTempFile(app, uri, "photo") ?: return@launch
            try {
                max.sendAttachmentBytes(chatId, "PHOTO", file.name, "image/jpeg", file.readBytes(), caption)
            } finally {
                FluxCacheManager.deleteTempFileQuietly(file)
            }
        }
    }

    fun sendMediaAlbumUris(
        chatId: Long,
        uris: List<Uri>,
        caption: String = "",
        replyToId: Long? = null
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val items = mutableListOf<com.flux.shared.max.MaxMediaUploadItem>()
            for ((idx, uri) in uris.withIndex()) {
                val mime = app.contentResolver.getType(uri).orEmpty().ifBlank { "image/jpeg" }
                val isVideo = mime.startsWith("video/", ignoreCase = true)
                val file = MaxUiHelpers.copyUriToTempFile(app, uri, if (isVideo) "album_vid_$idx" else "album_img_$idx")
                    ?: continue
                if (isVideo) {
                    val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                    if (bytes.isEmpty()) continue
                    items.add(
                        com.flux.shared.max.MaxMediaUploadItem(
                            kind = "VIDEO",
                            fileName = file.name.ifBlank { "video_$idx.mp4" },
                            mimeType = if (mime.contains("video/", ignoreCase = true)) mime else "video/mp4",
                            bytes = bytes,
                            localPath = file.absolutePath
                        )
                    )
                } else {
                    val normalizedBytes = normalizeAlbumPhotoToJpeg(file) ?: continue
                    val jpgFile = runCatching {
                        java.io.File(file.parentFile, "album_norm_${System.currentTimeMillis()}_$idx.jpg").apply {
                            writeBytes(normalizedBytes)
                        }
                    }.getOrNull() ?: file
                    items.add(
                        com.flux.shared.max.MaxMediaUploadItem(
                            kind = "PHOTO",
                            fileName = "photo_${System.currentTimeMillis()}_$idx.jpg",
                            mimeType = "image/jpeg",
                            bytes = normalizedBytes,
                            localPath = jpgFile.absolutePath
                        )
                    )
                }
            }
            if (items.isEmpty()) {
                _toastMessage.tryEmit("Не удалось прочитать выбранные медиа")
                return@launch
            }
            max.sendTypingAction(chatId, if (items.all { it.kind == "VIDEO" }) "VIDEO" else "PHOTO")
            max.sendMediaAlbumBytes(
                chatId = chatId,
                items = items,
                caption = caption,
                replyToMessageId = replyToId
            )
        }
    }

    private fun normalizeAlbumPhotoToJpeg(file: File, maxDimPx: Int = 2048): ByteArray? {
        val rawBytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (rawBytes.isEmpty()) return null
        return runCatching {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching rawBytes
            val maxDim = maxOf(opts.outWidth, opts.outHeight)
            var sample = 1
            while (maxDim / sample > maxDimPx) sample *= 2
            var bmp = android.graphics.BitmapFactory.decodeFile(
                file.absolutePath,
                android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return@runCatching rawBytes

            val rotationDeg = runCatching {
                val exif = android.media.ExifInterface(file.absolutePath)
                when (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }.getOrDefault(0f)
            if (rotationDeg != 0f) {
                val matrix = android.graphics.Matrix().apply { postRotate(rotationDeg) }
                val rotated = android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                if (rotated !== bmp) bmp.recycle()
                bmp = rotated
            }

            val scaled = if (maxOf(bmp.width, bmp.height) > maxDimPx) {
                val scale = maxDimPx.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
                android.graphics.Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== bmp) bmp.recycle() }
            } else bmp

            val baos = java.io.ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, baos)
            scaled.recycle()
            baos.toByteArray().takeIf { it.isNotEmpty() } ?: rawBytes
        }.getOrElse { rawBytes }
    }

    fun sendDocumentUri(chatId: Long, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val copied = MaxUiHelpers.copyUriKeepingOriginalName(app, uri, "file")
            if (copied == null) {
                _toastMessage.tryEmit("Не удалось прочитать выбранный файл")
                return@launch
            }
            val (file, originalName) = copied
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                FluxCacheManager.deleteTempFileQuietly(file)
                _toastMessage.tryEmit("Файл пустой или недоступен")
                return@launch
            }
            val ext = originalName.substringAfterLast('.', "").lowercase()
            val detectedMime = app.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
            max.sendTypingAction(chatId, "FILE")
            max.sendAttachmentBytesWithDuration(
                chatId = chatId,
                kind = "FILE",
                fileName = originalName,
                mimeType = detectedMime,
                bytes = bytes,
                caption = "",
                isVideoNote = false,
                replyToMessageId = null,
                durationSec = 0,
                localPath = file.absolutePath
            )
        }
    }

    fun sendVoiceFile(chatId: Long, path: String, durationSec: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (!f.exists() || f.length() <= 0L) {
                _toastMessage.tryEmit("Голосовое сообщение слишком короткое")
                return@launch
            }
            val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@launch
            if (bytes.isEmpty()) return@launch
            max.sendTypingAction(chatId, "AUDIO")
            max.sendAttachmentBytesWithDuration(
                chatId = chatId,
                kind = "AUDIO",
                fileName = f.name,
                mimeType = "audio/mp4",
                bytes = bytes,
                caption = "",
                isVideoNote = false,
                replyToMessageId = null,
                durationSec = durationSec.coerceAtLeast(1),
                localPath = f.absolutePath
            )
        }
    }

    fun editMessage(chatId: Long, messageId: Long, newText: String) {
        max.editMessage(chatId, messageId, newText)
    }

    fun editFormattedMessage(
        chatId: Long,
        messageId: Long,
        newText: String,
        entities: List<TextEntityUi>
    ) {
        max.editMessageFormatted(chatId, messageId, newText, entities.map { it.toMax() })
    }

    fun deleteMessage(chatId: Long, messageId: Long, forAll: Boolean) {
        max.deleteMessages(chatId, listOf(messageId), forMe = !forAll)
    }

    fun forwardMessage(toChatId: Long, fromChatId: Long, messageId: Long, hideAuthor: Boolean = false) {
        val msg = max.messagesByChat.value[fromChatId]?.firstOrNull { it.id == messageId } ?: return
        max.forwardMessage(fromChatId, toChatId, msg, hideAuthor = hideAuthor)
    }

    fun forwardMessages(toChatId: Long, fromChatId: Long, messageIds: List<Long>, hideAuthor: Boolean = false) {
        if (messageIds.isEmpty()) return
        val idSet = messageIds.toSet()
        val msgs = max.messagesByChat.value[fromChatId].orEmpty().filter { it.id in idSet }
        if (msgs.isEmpty()) return
        max.forwardMessages(fromChatId, toChatId, msgs, hideAuthor = hideAuthor)
    }

    fun deleteMessageForFlux(chatId: Long, message: MessageItemUi) {
        val myId = max.currentUser.value?.id ?: return
        val preview = message.text.ifBlank {
            when (val m = message.media) {
                is MessageMediaUi.Photo -> "Фото"
                is MessageMediaUi.Video -> "Видео"
                is MessageMediaUi.VideoNote -> "Кружок"
                is MessageMediaUi.VoiceNote -> "Голосовое сообщение"
                is MessageMediaUi.Audio -> m.title.ifBlank { "Аудиосообщение" }
                is MessageMediaUi.Document -> m.fileName.ifBlank { "Файл" }
                is MessageMediaUi.Sticker -> "Стикер"
                is MessageMediaUi.Poll -> m.question.ifBlank { "Опрос" }
                is MessageMediaUi.Location -> if (m.isLive) "Живая геопозиция" else "Геолокация"
                is MessageMediaUi.Contact -> m.firstName.ifBlank { "Контакт" }
                is MessageMediaUi.Call -> if (m.isVideo) "Видеозвонок" else "Звонок"
                else -> "Сообщение"
            }
        }
        FluxBadgesService.deleteMessageForFlux(
            userId = myId,
            messageId = message.id,
            chatId = chatId,
            previewText = preview
        )
        if (message.isOutgoing) {
            max.deleteMessages(chatId, listOf(message.id), forMe = false)
        }
        _toastMessage.tryEmit(
            if (message.isOutgoing) "Удалено у всех и для Флакса" else "Удалено для Флакса"
        )
    }

    fun pinMessage(chatId: Long, messageId: Long) {
        val currentlyPinned = max.isMessagePinned(chatId, messageId) ||
            activeChatMessages.value[chatId]?.firstOrNull { it.id == messageId }?.isPinned == true ||
            pinnedMessagesByChat.value[chatId]?.any { it.id == messageId } == true
        max.pinMessage(chatId, messageId, !currentlyPinned)
    }

    fun unpinAllMessages(chatId: Long) {
        max.unpinAllMessages(chatId)
    }

    fun toggleReaction(chatId: Long, messageId: Long, emoji: String, currentlyChosen: Boolean) {
        max.toggleReaction(chatId, messageId, emoji)
    }

    fun requestFileDownload(fileId: Int) {
        // Triggered as fallback when no media metadata is provided
    }

    suspend fun resolveMediaUrl(
        chatId: Long,
        messageId: Long,
        media: MessageMediaUi,
        forceRefresh: Boolean = false
    ): String? {
        return when (media) {
            is MessageMediaUi.Photo -> {
                media.localPath?.takeIf { !forceRefresh && File(it).exists() }
                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
            }
            is MessageMediaUi.Video -> {
                media.localPath?.takeIf { !forceRefresh && File(it).exists() }
                    ?: media.remoteUrl?.takeIf { !forceRefresh && it.isNotBlank() }
                    ?: max.resolveVideoPlayUrl(chatId, messageId, media.remoteId, media.token)
                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
            }
            is MessageMediaUi.VideoNote -> {
                media.localPath?.takeIf { !forceRefresh && File(it).exists() }
                    ?: media.remoteUrl?.takeIf { !forceRefresh && it.isNotBlank() }
                    ?: max.resolveVideoPlayUrl(chatId, messageId, media.remoteId, media.token)
                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
            }
            is MessageMediaUi.VoiceNote -> {
                media.localPath?.takeIf { !forceRefresh && File(it).exists() }
                    ?: media.remoteUrl?.takeIf { !forceRefresh && it.isNotBlank() }
                    ?: max.resolveFileOrAudioUrl(chatId, messageId, media.remoteId, media.token, isAudio = true)
                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
            }
            is MessageMediaUi.Audio -> {
                media.localPath?.takeIf { !forceRefresh && File(it).exists() }
                    ?: media.remoteUrl?.takeIf { !forceRefresh && it.isNotBlank() }
                    ?: max.resolveFileOrAudioUrl(chatId, messageId, media.remoteId, media.token, isAudio = true)
                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
            }
            is MessageMediaUi.Document -> {
                media.localPath?.takeIf { !forceRefresh && File(it).exists() }
                    ?: media.remoteUrl?.takeIf { !forceRefresh && it.isNotBlank() }
                    ?: max.resolveFileOrAudioUrl(chatId, messageId, media.remoteId, media.token, isAudio = false)
                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
            }
            else -> null
        }
    }

    private fun cachedDownloadFile(messageId: Long, fileName: String): File {
        val dir = File(app.cacheDir, "flux_downloads").apply { mkdirs() }
        val safeName = fileName.replace(Regex("""[^A-Za-z0-9._\-А-Яа-яЁё ]"""), "_").trim().ifBlank { "file_$messageId.bin" }
        return File(dir, "${messageId}_$safeName")
    }

    fun downloadOrOpenDocument(
        chatId: Long,
        messageId: Long,
        media: MessageMediaUi.Document,
        onOpenLocalFile: (String) -> Unit
    ) {
        // 1. If already downloading, tapping cancels the download
        val activeJob = fileDownloadJobs[messageId]
        if (activeJob != null && activeJob.isActive) {
            activeJob.cancel()
            fileDownloadJobs.remove(messageId)
            val partFile = File(cachedDownloadFile(messageId, media.fileName).absolutePath + ".part")
            runCatching { partFile.delete() }
            _fileDownloads.value = _fileDownloads.value - messageId
            return
        }

        // 2. If already present on disk, open immediately
        val existingLocal = media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
            ?: _fileDownloads.value[messageId]?.localPath?.takeIf { File(it).exists() }
            ?: cachedDownloadFile(messageId, media.fileName).takeIf { it.exists() && it.length() > 0L }?.absolutePath
        if (existingLocal != null) {
            val size = File(existingLocal).length()
            _fileDownloads.value = _fileDownloads.value + (
                messageId to FileDownloadStateUi(
                    downloadedBytes = size,
                    totalBytes = maxOf(size, media.sizeBytes),
                    isDownloading = false,
                    localPath = existingLocal
                )
            )
            onOpenLocalFile(existingLocal)
            return
        }

        // 3. Stream download with real byte-level progress via VPN-bypass OkHttpClient
        val job = viewModelScope.launch(Dispatchers.IO) {
            val destFile = cachedDownloadFile(messageId, media.fileName)
            val partFile = File(destFile.absolutePath + ".part")
            val expectedTotal = media.sizeBytes.coerceAtLeast(0L)
            _fileDownloads.value = _fileDownloads.value + (
                messageId to FileDownloadStateUi(
                    downloadedBytes = 0L,
                    totalBytes = expectedTotal,
                    isDownloading = true
                )
            )
            try {
                val url = resolveMediaUrl(chatId, messageId, media)
                if (url.isNullOrBlank()) {
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = 0L,
                            totalBytes = expectedTotal,
                            isDownloading = false,
                            error = "Ссылка недоступна"
                        )
                    )
                    _toastMessage.tryEmit("Не удалось получить ссылку на файл")
                    return@launch
                }
                if (!url.startsWith("http", ignoreCase = true) && File(url).exists()) {
                    val sz = File(url).length()
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = sz,
                            totalBytes = maxOf(sz, expectedTotal),
                            isDownloading = false,
                            localPath = url
                        )
                    )
                    launch(Dispatchers.Main) { onOpenLocalFile(url) }
                    return@launch
                }

                val client = com.flux.shared.max.platformMaxOkHttpClient()
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .header("User-Agent", com.flux.shared.max.MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw java.io.IOException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw java.io.IOException("Empty body")
                    val contentLen = body.contentLength().takeIf { it > 0L } ?: expectedTotal
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = 0L,
                            totalBytes = contentLen,
                            isDownloading = true
                        )
                    )
                    var downloaded = 0L
                    var lastEmitMs = 0L
                    val buf = ByteArray(16 * 1024)
                    body.byteStream().use { input ->
                        java.io.FileOutputStream(partFile).use { output ->
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().let { ctx ->
                                    if (!ctx[Job]!!.isActive) throw kotlinx.coroutines.CancellationException()
                                }
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 80L || (contentLen > 0L && downloaded >= contentLen)) {
                                    lastEmitMs = now
                                    _fileDownloads.value = _fileDownloads.value + (
                                        messageId to FileDownloadStateUi(
                                            downloadedBytes = downloaded,
                                            totalBytes = maxOf(contentLen, downloaded),
                                            isDownloading = true
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    val finalLen = destFile.length().coerceAtLeast(downloaded)
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = finalLen,
                            totalBytes = maxOf(contentLen, finalLen),
                            isDownloading = false,
                            localPath = destFile.absolutePath
                        )
                    )
                    launch(Dispatchers.Main) { onOpenLocalFile(destFile.absolutePath) }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                runCatching { partFile.delete() }
                _fileDownloads.value = _fileDownloads.value - messageId
                throw ce
            } catch (e: Exception) {
                runCatching { partFile.delete() }
                _fileDownloads.value = _fileDownloads.value + (
                    messageId to FileDownloadStateUi(
                        downloadedBytes = 0L,
                        totalBytes = expectedTotal,
                        isDownloading = false,
                        error = e.message ?: "Ошибка загрузки"
                    )
                )
                _toastMessage.tryEmit("Ошибка загрузки файла")
            } finally {
                fileDownloadJobs.remove(messageId)
            }
        }
        fileDownloadJobs[messageId] = job
    }

    fun cancelMediaDownload(messageId: Long) {
        fileDownloadJobs.remove(messageId)?.cancel()
        _fileDownloads.value = _fileDownloads.value - messageId
    }

    /**
     * Unified Telegram-style streaming downloader for any media attachment (VoiceNote, VideoNote,
     * Video, Audio, Photo, Document). Reports live byte progress in [fileDownloads] and supports tap-to-cancel.
     */
    fun downloadMediaForMessage(
        chatId: Long,
        messageId: Long,
        media: MessageMediaUi,
        onReady: (String) -> Unit
    ) {
        // If already downloading, tapping cancels the download
        val activeJob = fileDownloadJobs[messageId]
        if (activeJob != null && activeJob.isActive) {
            activeJob.cancel()
            fileDownloadJobs.remove(messageId)
            _fileDownloads.value = _fileDownloads.value - messageId
            return
        }

        val (defaultFileName, existingMediaLocal, expectedTotal) = when (media) {
            is MessageMediaUi.VideoNote -> Triple("circle_$messageId.mp4", media.localPath, 0L)
            is MessageMediaUi.VoiceNote -> Triple("voice_$messageId.m4a", media.localPath, 0L)
            is MessageMediaUi.Video -> Triple("video_$messageId.mp4", media.localPath, 0L)
            is MessageMediaUi.Audio -> Triple(
                media.title.takeIf { it.isNotBlank() }?.let { "$it.mp3" } ?: "audio_$messageId.mp3",
                media.localPath,
                0L
            )
            is MessageMediaUi.Photo -> Triple("photo_$messageId.jpg", media.localPath, 0L)
            is MessageMediaUi.Document -> Triple(media.fileName.ifBlank { "file_$messageId.bin" }, media.localPath, media.sizeBytes.coerceAtLeast(0L))
            else -> return
        }

        val destFile = cachedDownloadFile(messageId, defaultFileName)
        val existingLocal = existingMediaLocal?.takeIf { it.isNotBlank() && File(it).exists() && File(it).length() > 0L }
            ?: _fileDownloads.value[messageId]?.localPath?.takeIf { File(it).exists() && File(it).length() > 0L }
            ?: destFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        if (existingLocal != null) {
            val sz = File(existingLocal).length()
            _fileDownloads.value = _fileDownloads.value + (
                messageId to FileDownloadStateUi(
                    downloadedBytes = sz,
                    totalBytes = maxOf(sz, expectedTotal),
                    isDownloading = false,
                    localPath = existingLocal
                )
            )
            onReady(existingLocal)
            return
        }

        val job = viewModelScope.launch(Dispatchers.IO) {
            val partFile = File(destFile.absolutePath + ".part")
            _fileDownloads.value = _fileDownloads.value + (
                messageId to FileDownloadStateUi(
                    downloadedBytes = 0L,
                    totalBytes = expectedTotal,
                    isDownloading = true
                )
            )
            try {
                val url = when (media) {
                    is MessageMediaUi.Photo -> media.remoteUrl
                    else -> resolveMediaUrl(chatId, messageId, media)
                }
                if (url.isNullOrBlank()) {
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = 0L,
                            totalBytes = expectedTotal,
                            isDownloading = false,
                            error = "Ссылка недоступна"
                        )
                    )
                    _toastMessage.tryEmit("Не удалось получить ссылку на медиа")
                    return@launch
                }
                if (!url.startsWith("http", ignoreCase = true) && File(url).exists()) {
                    val sz = File(url).length()
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = sz,
                            totalBytes = maxOf(sz, expectedTotal),
                            isDownloading = false,
                            localPath = url
                        )
                    )
                    launch(Dispatchers.Main) { onReady(url) }
                    return@launch
                }

                val client = com.flux.shared.max.platformMaxOkHttpClient()
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .header("User-Agent", com.flux.shared.max.MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw java.io.IOException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw java.io.IOException("Empty body")
                    val contentLen = body.contentLength().takeIf { it > 0L } ?: expectedTotal
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = 0L,
                            totalBytes = contentLen,
                            isDownloading = true
                        )
                    )
                    var downloaded = 0L
                    var lastEmitMs = 0L
                    val buf = ByteArray(16 * 1024)
                    body.byteStream().use { input ->
                        java.io.FileOutputStream(partFile).use { output ->
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().let { ctx ->
                                    if (!ctx[Job]!!.isActive) throw kotlinx.coroutines.CancellationException()
                                }
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 60L || (contentLen > 0L && downloaded >= contentLen)) {
                                    lastEmitMs = now
                                    _fileDownloads.value = _fileDownloads.value + (
                                        messageId to FileDownloadStateUi(
                                            downloadedBytes = downloaded,
                                            totalBytes = maxOf(contentLen, downloaded),
                                            isDownloading = true
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }
                    val finalLen = destFile.length().coerceAtLeast(downloaded)
                    _fileDownloads.value = _fileDownloads.value + (
                        messageId to FileDownloadStateUi(
                            downloadedBytes = finalLen,
                            totalBytes = maxOf(contentLen, finalLen),
                            isDownloading = false,
                            localPath = destFile.absolutePath
                        )
                    )
                    launch(Dispatchers.Main) { onReady(destFile.absolutePath) }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                runCatching { partFile.delete() }
                _fileDownloads.value = _fileDownloads.value - messageId
                throw ce
            } catch (e: Exception) {
                runCatching { partFile.delete() }
                _fileDownloads.value = _fileDownloads.value + (
                    messageId to FileDownloadStateUi(
                        downloadedBytes = 0L,
                        totalBytes = expectedTotal,
                        isDownloading = false,
                        error = e.message ?: "Ошибка загрузки"
                    )
                )
                _toastMessage.tryEmit("Ошибка загрузки медиа")
            } finally {
                fileDownloadJobs.remove(messageId)
            }
        }
        fileDownloadJobs[messageId] = job
    }

    /**
     * Ensures any voice message (local or remote URL) is cached locally using the VPN-bypass OkHttpClient
     * and emits live Telegram-style byte progress into [fileDownloads].
     */
    suspend fun ensureVoiceLocalFile(messageId: Long, source: String): String? =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            if (source.isNotBlank() && !source.startsWith("http", ignoreCase = true)) {
                val local = File(source)
                if (local.exists() && local.length() > 0L) return@withContext local.absolutePath
            }
            val cachedUnified = cachedDownloadFile(messageId, "voice_$messageId.m4a")
            if (cachedUnified.exists() && cachedUnified.length() > 256L) {
                return@withContext cachedUnified.absolutePath
            }
            val dir = File(app.cacheDir, "flux_voice_cache").apply { mkdirs() }
            val target = File(dir, "voice_${messageId}.m4a")
            if (target.exists() && target.length() > 256L) {
                return@withContext target.absolutePath
            }

            suspend fun downloadToTarget(url: String): String? {
                if (!url.startsWith("http", ignoreCase = true)) return null
                val part = File(target.absolutePath + ".part")
                _fileDownloads.value = _fileDownloads.value + (
                    messageId to FileDownloadStateUi(downloadedBytes = 0L, totalBytes = 0L, isDownloading = true)
                )
                return runCatching {
                    val client = com.flux.shared.max.platformMaxOkHttpClient()
                    val req = okhttp3.Request.Builder()
                        .url(url)
                        .header("User-Agent", com.flux.shared.max.MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                        .get()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching null
                        val body = resp.body ?: return@runCatching null
                        val contentLen = body.contentLength().coerceAtLeast(0L)
                        var downloaded = 0L
                        var lastEmitMs = 0L
                        val buf = ByteArray(8 * 1024)
                        body.byteStream().use { input ->
                            java.io.FileOutputStream(part).use { out ->
                                while (true) {
                                    val read = input.read(buf)
                                    if (read == -1) break
                                    out.write(buf, 0, read)
                                    downloaded += read
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmitMs >= 60L || (contentLen > 0L && downloaded >= contentLen)) {
                                        lastEmitMs = now
                                        _fileDownloads.value = _fileDownloads.value + (
                                            messageId to FileDownloadStateUi(
                                                downloadedBytes = downloaded,
                                                totalBytes = maxOf(contentLen, downloaded),
                                                isDownloading = true
                                            )
                                        )
                                    }
                                }
                                out.flush()
                            }
                        }
                    }
                    if (part.exists() && part.length() > 0L) {
                        if (target.exists()) target.delete()
                        if (!part.renameTo(target)) {
                            part.copyTo(target, overwrite = true)
                            part.delete()
                        }
                        val sz = target.length()
                        _fileDownloads.value = _fileDownloads.value + (
                            messageId to FileDownloadStateUi(
                                downloadedBytes = sz,
                                totalBytes = sz,
                                isDownloading = false,
                                localPath = target.absolutePath
                            )
                        )
                        target.absolutePath
                    } else {
                        _fileDownloads.value = _fileDownloads.value - messageId
                        null
                    }
                }.onFailure {
                    _fileDownloads.value = _fileDownloads.value - messageId
                }.getOrNull()
            }

            if (source.startsWith("http", ignoreCase = true)) {
                downloadToTarget(source)?.let { return@withContext it }
            }

            // If direct URL was empty or expired (403/404), resolve fresh URL via Komet AUDIO_PLAY (301)
            val located = max.messagesByChat.value.entries.firstNotNullOfOrNull { (cid, msgs) ->
                msgs.firstOrNull { it.id == messageId }?.let { cid to it }
            }
            val audioAttach = located?.second?.attachments?.filterIsInstance<com.flux.shared.max.MaxAttachment.Audio>()?.firstOrNull()
            if (located != null && audioAttach != null) {
                val freshUrl = max.resolveFileOrAudioUrl(
                    chatId = located.first,
                    messageId = messageId,
                    mediaId = audioAttach.audioId,
                    token = audioAttach.token,
                    isAudio = true
                )
                if (!freshUrl.isNullOrBlank()) {
                    downloadToTarget(freshUrl)?.let { return@withContext it }
                    return@withContext freshUrl
                }
            }
            _fileDownloads.value = _fileDownloads.value - messageId
            null
        }

    fun toggleChatPin(chatId: Long, pinned: Boolean) {
        max.togglePinChat(chatId, pinned)
    }

    fun toggleChatMute(chatId: Long, mute: Boolean) {
        max.toggleMuteChat(chatId, mute)
    }

    fun markChatRead(chatId: Long) {
        max.markChatRead(chatId)
        FluxNotificationHelper.cancelChatNotification(app, chatId)
    }

    fun subscribeToChannel(chatId: Long, inviteLink: String = "") {
        viewModelScope.launch {
            max.subscribeToChannel(chatId, inviteLink)
        }
    }

    fun unsubscribeFromChannel(chatId: Long) {
        viewModelScope.launch {
            max.unsubscribeFromChannel(chatId)
        }
    }

    fun leaveOrDeleteChat(chatId: Long) {
        val target = max.chats.value.firstOrNull { it.id == chatId }
        if (target != null && (target.kind == MaxChatKind.GROUP || target.kind == MaxChatKind.CHANNEL)) {
            max.leaveChat(chatId)
        } else {
            max.deleteChat(chatId)
        }
    }

    fun requestVoiceTranscription(chatId: Long, messageId: Long, mediaId: Long) {
        max.requestVoiceTranscription(chatId, messageId, mediaId)
    }

    fun saveChatDraft(chatId: Long, text: String) {
        max.saveChatDraft(chatId, text)
    }

    fun updateChatDetails(chatId: Long, title: String, description: String) {
        max.updateChatDetails(chatId, title, description)
    }

    fun addChatMember(chatId: Long, userId: Long) {
        max.addChatMembers(chatId, listOf(userId), showHistory = true)
    }

    fun removeChatMember(chatId: Long, userId: Long) {
        max.removeChatMember(chatId, userId)
    }

    fun reactToStory(storyId: Long, ownerId: Long, emoji: String) {
        max.reactToStory(storyId = storyId, ownerId = ownerId, ownerType = 0, emoji = emoji)
    }

    suspend fun fetchPollVoters(chatId: Long, messageId: Long, pollId: Long, answerId: Int): List<UserProfileUi> =
        max.fetchPollVoters(chatId, messageId, pollId, answerId).map { it.toUi() }

    fun clearChatHistory(chatId: Long, forAll: Boolean) {
        max.clearChatHistory(chatId, forAll)
    }

    suspend fun fetchChatMedia(chatId: Long, attachType: String): List<SharedMediaItemUi> =
        max.fetchChatMedia(chatId, attachType).map { it.toUi() }

    suspend fun findUserByPhone(phone: String): UserProfileUi? =
        max.findUserByPhone(phone)?.toUi()

    suspend fun findUserByIdQuery(rawQuery: String): UserProfileUi? {
        val q = rawQuery.trim()
        if (q.isEmpty()) return null
        val uid = max.parseSearchUserId(q)
        if (uid != null && uid > 0L) {
            max.findUserById(uid)?.let { return it.toUi() }
        }
        val digits = q.filter { it.isDigit() }
        if (digits.length >= 7 && (q.startsWith("+") || q.startsWith("8") || q.startsWith("7") || q.all { it.isDigit() || it in " +-()" })) {
            max.findUserByPhone(q)?.let { return it.toUi() }
        }
        val linkQuery = when {
            q.startsWith("@") -> "https://max.ru/${q.removePrefix("@")}"
            q.contains("max.ru/", ignoreCase = true) -> q
            else -> null
        }
        if (linkQuery != null) {
            val resolved = runCatching { max.resolveMaxDeepLink(linkQuery) }.getOrNull()
            val resolvedUid = resolved?.userId
            if (resolvedUid != null && resolvedUid > 0L) {
                max.findUserById(resolvedUid)?.let { return it.toUi() }
            }
        }
        val globalHit = runCatching { max.searchChatsAndUsers(q) }.getOrDefault(emptyList())
            .firstOrNull { (it.peerUserId ?: 0L) > 0L }
        val hitUid = globalHit?.peerUserId ?: return null
        return max.findUserById(hitUid)?.toUi()
    }

    suspend fun resolveOfficialDigitalIdMiniAppUrl(): com.flux.shared.max.MaxResolvedLink =
        max.resolveOfficialDigitalIdMiniAppUrl(platform = "android")

    suspend fun approveQrLogin(linkOrToken: String): String? =
        max.approveQrLogin(linkOrToken)

    fun clearCallHistory() {
        max.clearCallHistory()
    }

    suspend fun fetchContacts(): List<UserProfileUi> {
        max.fetchContacts()
        return max.contacts.value.map { it.toUi() }
    }

    suspend fun openPrivateChat(userId: Long): Long? =
        max.openOrCreateDialog(userId)

    suspend fun openSavedMessages(): Long = max.openSavedMessages()

    suspend fun createGroup(title: String, userIds: List<Long>): Long? {
        max.createGroupOrChannel(title, isChannel = false, memberIds = userIds)
        delay(500)
        return max.chats.value.firstOrNull { it.title == title }?.id
    }

    suspend fun createChannel(title: String, description: String): Long? {
        max.createGroupOrChannel(title, isChannel = true, memberIds = emptyList())
        delay(500)
        return max.chats.value.firstOrNull { it.title == title }?.id
    }

    suspend fun createGroupOrChannelWizard(
        title: String,
        description: String,
        isChannel: Boolean,
        isPublic: Boolean,
        publicLink: String,
        memberIds: List<Long>,
        avatarUri: Uri?
    ): Long? {
        val avatarPayload: Triple<String, String, ByteArray>? = avatarUri?.let { uri ->
            withContext(Dispatchers.IO) {
                val file = MaxUiHelpers.copyUriToTempFile(app, uri, "chat_avatar") ?: return@withContext null
                val mime = app.contentResolver.getType(uri)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
                Triple(file.name, mime, file.readBytes())
            }
        }
        val createdId = max.createGroupOrChannelFull(
            title = title,
            description = description,
            isChannel = isChannel,
            isPublic = isPublic,
            publicLink = publicLink,
            memberIds = memberIds,
            avatarFileName = avatarPayload?.first,
            avatarMimeType = avatarPayload?.second,
            avatarBytes = avatarPayload?.third
        )
        if (createdId != null) {
            _toastMessage.tryEmit(if (isChannel) "Канал создан" else "Группа создана")
        }
        return createdId
    }

    suspend fun loadStory(chatId: Long, storyId: Long): StoryContentUi? {
        markStoryViewed(storyId)
        return storyStatuses.value.firstOrNull { it.storyId == storyId }?.content
    }

    suspend fun fetchStoryStats(storyId: Long, ownerId: Long): StoryStatsUi {
        val resolvedOwner = ownerId.takeIf { it > 0L } ?: (max.currentUser.value?.id ?: 0L)
        return max.fetchStoryStats(storyId = storyId, ownerId = resolvedOwner, ownerType = 0).toUi()
    }

    suspend fun editStoryCaption(storyId: Long, newCaption: String, ownerId: Long): Boolean {
        val resolvedOwner = ownerId.takeIf { it > 0L } ?: (max.currentUser.value?.id ?: 0L)
        val ok = max.editStory(storyId = storyId, newCaption = newCaption, ownerId = resolvedOwner, ownerType = 0)
        if (ok) _toastMessage.tryEmit("История обновлена")
        return ok
    }

    fun deleteStory(storyId: Long) {
        max.deleteStory(storyId)
    }

    fun refreshStories() {
        max.refreshStoriesAsync()
    }

    fun getChatById(chatId: Long): ChatItemUi? =
        max.chats.value.firstOrNull { it.id == chatId }?.toUi()

    suspend fun updateProfile(firstName: String, lastName: String, bio: String, username: String): Result<Unit> {
        val err = max.updateProfileFull(firstName, lastName, bio, username)
        return if (err == null) {
            _toastMessage.tryEmit("Профиль обновлён")
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException(err))
        }
    }

    fun updateProfilePhotoUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = MaxUiHelpers.copyUriToTempFile(app, uri, "avatar") ?: return@launch
            max.updateProfilePhotoBytes(file.name, "image/jpeg", file.readBytes())
            delay(900)
            _ownProfilePhotos.value = max.fetchOwnProfilePhotos()
        }
    }

    fun loadOwnProfilePhotos() {
        viewModelScope.launch {
            _ownProfilePhotos.value = max.fetchOwnProfilePhotos()
        }
    }

    suspend fun deleteOwnProfilePhoto(photoId: Long, url: String): String? {
        val err = max.deleteProfilePhoto(photoId, url)
        if (err == null) {
            _ownProfilePhotos.value = max.fetchOwnProfilePhotos()
            _toastMessage.tryEmit("Фотография удалена")
        } else {
            _toastMessage.tryEmit(err)
        }
        return err
    }

    fun logOut() {
        MaxBackgroundService.stop(app)
        MaxSyncWorker.cancel(app)
        FluxBadgesService.resetSessionPing()
        max.logout()
    }

    suspend fun fetchSessions(): List<SessionItemUi> = max.fetchSessions().map { it.toUi() }

    suspend fun terminateSession(sessionId: Long): Boolean {
        max.closeSession(sessionId)
        return true
    }

    suspend fun terminateAllOtherSessions(): Boolean {
        val ok = max.closeAllOtherSessions()
        _toastMessage.tryEmit(if (ok) "Остальные сессии завершены" else "Часть сессий не удалось завершить")
        return ok
    }

    fun isVpnActive(): Boolean = max.isVpnActive()

    fun networkRouteLabel(): String = max.networkRouteLabel()

    fun retryConnection() {
        max.retryConnectionNow()
    }

    fun setConnectionProtocolMode(mode: com.flux.shared.max.MaxConnectionProtocolMode) {
        max.setConnectionProtocolMode(mode, reconnectIfChanged = true)
        val label = when (mode) {
            com.flux.shared.max.MaxConnectionProtocolMode.LEGACY_V12 -> "Выбран старый TCP протокол (1.1 / 1.2)"
            com.flux.shared.max.MaxConnectionProtocolMode.MODERN_V13 -> "Выбран новый TCP протокол (подпись MAX)"
        }
        _toastMessage.tryEmit(label)
    }

    suspend fun handleIncomingDeepLink(rawUrl: String): MaxResolvedLink? =
        max.resolveMaxDeepLink(rawUrl)

    suspend fun syncPhoneBookContacts(phones: List<String>): Set<String> {
        if (phones.isEmpty()) return emptySet()
        val matched = runCatching { max.syncPhoneBookContacts(phones) }.getOrDefault(emptySet())
        max.fetchContacts()
        return matched
    }

    suspend fun importPhoneContacts(phones: List<String>): Int {
        if (phones.isEmpty()) return 0
        val matched = runCatching { max.syncPhoneBookContacts(phones) }.getOrDefault(emptySet())
        max.fetchContacts()
        val added = matched.size
        if (added > 0) {
            _toastMessage.tryEmit("Найдено контактов MAX: $added")
        } else {
            _toastMessage.tryEmit("Новых контактов MAX из телефонной книги не найдено")
        }
        return added
    }

    suspend fun fetchNotificationScopes(): Triple<ScopeNotificationUi, ScopeNotificationUi, ScopeNotificationUi> {
        val p = prefsRepo.preferencesFlow.first()
        return Triple(
            ScopeNotificationUi(p.notifPrivateMuted, p.notifPrivatePreview),
            ScopeNotificationUi(p.notifGroupMuted, p.notifGroupPreview),
            ScopeNotificationUi(p.notifChannelMuted, p.notifChannelPreview)
        )
    }

    fun updateNotificationScope(scopeIndex: Int, muted: Boolean, showPreview: Boolean) {
        viewModelScope.launch {
            prefsRepo.setNotificationScope(scopeIndex, muted, showPreview)
        }
        _toastMessage.tryEmit("Настройки уведомлений сохранены")
    }

    fun updateNotificationToggle(key: String, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setNotificationToggle(key, enabled)
        }
    }

    fun resetNotificationSettings() {
        viewModelScope.launch {
            prefsRepo.resetNotificationSettings()
        }
        _toastMessage.tryEmit("Настройки уведомлений сброшены")
    }

    suspend fun fetchPrivacySettings(): Triple<PrivacyOption, PrivacyOption, PrivacyOption> {
        val sp = max.fetchServerPrivacy()
        if (sp.syncedFromServer) {
            prefsRepo.syncServerPrivacy(
                lastSeenMode = sp.lastSeenMode,
                phoneMode = sp.phoneMode,
                callsMode = sp.callsMode,
                groupsMode = sp.groupsMode,
                findByPhone = sp.findByPhone
            )
        }
        val p = prefsRepo.preferencesFlow.first()
        val entries = PrivacyOption.entries
        return Triple(
            entries.getOrElse(p.privacyLastSeen) { PrivacyOption.EVERYBODY },
            entries.getOrElse(p.privacyPhone) { PrivacyOption.CONTACTS },
            entries.getOrElse(p.privacyPhoto) { PrivacyOption.EVERYBODY }
        )
    }

    fun updatePrivacySetting(settingIndex: Int, option: PrivacyOption) {
        viewModelScope.launch {
            prefsRepo.setPrivacySetting(settingIndex, option.ordinal)
            val p = prefsRepo.preferencesFlow.first()
            max.updateServerPrivacy(
                lastSeenMode = p.privacyLastSeen,
                phoneMode = p.privacyPhone,
                callsMode = p.privacyCalls,
                groupsMode = p.privacyGroups,
                findByPhone = p.privacyFindByPhone
            )
        }
        _toastMessage.tryEmit("Настройки приватности синхронизированы с MAX")
    }

    fun updatePrivacyToggle(key: String, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setPrivacyToggle(key, enabled)
            val p = prefsRepo.preferencesFlow.first()
            max.setPrivacyFlags(
                hideTyping = p.privacyHideTyping,
                ghostRead = p.privacyGhostRead,
                antiStoryView = p.privacyAntiStoryView
            )
            max.setKeepDeletedMessages(p.privacyKeepDeletedMessages)
            max.setKeepEditHistory(p.privacyKeepEditHistory)
            max.setPrivacyTrackOnline(p.privacyTrackOnline)
            if (key == "find_by_phone") {
                max.updateServerPrivacy(
                    lastSeenMode = p.privacyLastSeen,
                    phoneMode = p.privacyPhone,
                    callsMode = p.privacyCalls,
                    groupsMode = p.privacyGroups,
                    findByPhone = p.privacyFindByPhone
                )
            }
        }
    }

    fun measureCacheStats(): FluxCacheStats = FluxCacheManager.measureCache(app)

    fun clearAppCache(onDone: (FluxCacheStats) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val after = FluxCacheManager.clearAllCache(app, max)
            _toastMessage.tryEmit("Кеш приложения очищен")
            launch(Dispatchers.Main) { onDone(after) }
        }
    }

    fun clearAppCacheCategories(
        categories: Set<FluxCacheCategory>,
        onDone: (FluxCacheStats) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val after = FluxCacheManager.clearCacheCategories(app, categories, max)
            _toastMessage.tryEmit("Выбранный кеш очищен")
            launch(Dispatchers.Main) { onDone(after) }
        }
    }

    fun setCacheAutoClean(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCacheAutoClean(enabled) }
    }

    fun setCacheMaxSizeMb(maxMb: Int) {
        viewModelScope.launch {
            prefsRepo.setCacheMaxSizeMb(maxMb)
            launch(Dispatchers.IO) {
                FluxCacheManager.autoCleanIfNeeded(app, maxMb * 1024L * 1024L)
            }
        }
    }

    fun setAutoLockMinutes(minutes: Int) {
        viewModelScope.launch { prefsRepo.setAutoLockMinutes(minutes) }
    }

    fun onAppBackgrounded() {
        backgroundedAtMs = System.currentTimeMillis()
        max.setAppInForeground(false)
        FluxBadgesService.setAppForeground(false)
        val p = preferences.value
        if (p.backgroundSyncEnabled && max.authStage.value is com.flux.shared.max.MaxAuthStage.Ready) {
            MaxSyncWorker.schedule(app)
            if (p.showBackgroundNotification && !MaxBackgroundService.isRunning.value) {
                MaxBackgroundService.start(app)
            }
        }
    }

    fun onAppResumed() {
        max.setAppInForeground(true)
        FluxBadgesService.setAppForeground(true)
        max.ensureConnectedNow()
        val p = preferences.value
        val mins = p.autoLockMinutes
        if (p.passcodeEnabled && p.passcodePin.isNotBlank() && backgroundedAtMs > 0L) {
            if (mins == -1) {
                _isPasscodeLocked.value = true
            } else if (mins > 0) {
                val elapsedMs = System.currentTimeMillis() - backgroundedAtMs
                if (elapsedMs >= mins * 60_000L) {
                    _isPasscodeLocked.value = true
                }
            }
        }
        backgroundedAtMs = 0L
        if (max.authStage.value is com.flux.shared.max.MaxAuthStage.Ready) {
            refreshStories()
        }
        if (p.backgroundSyncEnabled && p.showBackgroundNotification &&
            max.authStage.value is com.flux.shared.max.MaxAuthStage.Ready &&
            !MaxBackgroundService.isRunning.value
        ) {
            MaxBackgroundService.start(app)
        }
    }

    suspend fun fetchBlockedUsers(): List<BlockedUserUi> =
        max.refreshBlockedUsers().map {
            BlockedUserUi(
                userId = it.id,
                fullName = it.fullName,
                username = it.username,
                avatarPath = it.avatarUrl
            )
        }

    fun refreshBlockedUsers() {
        viewModelScope.launch { max.refreshBlockedUsers() }
    }

    fun blockUser(userId: Long) {
        max.setUserBlocked(userId, true)
        _toastMessage.tryEmit("Пользователь добавлен в чёрный список")
    }

    fun unblockUser(userId: Long) {
        max.setUserBlocked(userId, false)
        _toastMessage.tryEmit("Пользователь разблокирован")
    }

    fun loadTwoFactorStatus() {
        viewModelScope.launch { max.fetchTwoFactorStatus() }
    }

    suspend fun startTwoFactorSetup(
        password: String,
        hint: String,
        email: String
    ): com.flux.shared.max.MaxTwoFactorEmailStepResult {
        val result = max.startTwoFactorSetup(password, hint, email)
        if (result.ok && !result.requiresEmailCode) {
            _toastMessage.tryEmit("Облачный пароль 2FA установлен")
        }
        return result
    }

    suspend fun verifyTwoFactorEmailCode(
        trackId: String,
        code: String,
        password: String,
        hint: String,
        email: String
    ): String? {
        val err = max.verifyTwoFactorEmailCode(trackId, code, password, hint, email)
        if (err == null) _toastMessage.tryEmit("Почта подтверждена, облачный пароль 2FA включён")
        return err
    }

    suspend fun setTwoFactorPassword(password: String, hint: String, email: String): String? {
        val err = max.setTwoFactorPassword(password, hint, email)
        if (err == null) _toastMessage.tryEmit("Облачный пароль 2FA установлен")
        return err
    }

    suspend fun changeTwoFactorPassword(currentPassword: String, newPassword: String, hint: String): String? {
        val err = max.changeTwoFactorPassword(currentPassword, newPassword, hint)
        if (err == null) _toastMessage.tryEmit("Облачный пароль 2FA изменён")
        return err
    }

    suspend fun updateTwoFactorHint(currentPassword: String, newHint: String): String? {
        val err = max.updateTwoFactorHint(currentPassword, newHint)
        if (err == null) _toastMessage.tryEmit("Подсказка пароля 2FA обновлена")
        return err
    }

    suspend fun removeTwoFactorPassword(currentPassword: String, forceReset: Boolean): String? {
        val err = max.removeTwoFactorPassword(currentPassword, forceReset)
        if (err == null) {
            _toastMessage.tryEmit(if (forceReset) "Запрос на сброс 2FA отправлен" else "Двухфакторная защита отключена")
        }
        return err
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAccentPreset(preset: FluxAccentPreset) {
        viewModelScope.launch { prefsRepo.setAccentPreset(preset) }
    }

    fun setWallpaperPreset(preset: FluxWallpaperPreset) {
        viewModelScope.launch { prefsRepo.setWallpaperPreset(preset) }
    }

    fun setBubbleCornerDp(cornerDp: Float) {
        viewModelScope.launch { prefsRepo.setBubbleCornerDp(cornerDp) }
    }

    fun setCompactMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCompactMode(enabled) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAnimationsEnabled(enabled) }
    }

    fun setAnimationSpeed(speed: AnimationSpeedMode) {
        viewModelScope.launch { prefsRepo.setAnimationSpeed(speed) }
    }

    fun setGlassHeaderEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassHeaderEnabled(enabled) }
    }

    fun setMaterial3Expressive(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setMaterial3Expressive(enabled) }
    }

    fun setCustomColorsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setCustomColorsEnabled(enabled) }
    }

    fun setCustomColorHex(slot: String, hex: Long) {
        viewModelScope.launch { prefsRepo.setCustomColorHex(slot, hex) }
    }

    fun resetCustomColors() {
        viewModelScope.launch { prefsRepo.resetCustomColors() }
    }

    fun setVpnBypassEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setVpnBypassEnabled(enabled)
            max.setVpnBypassEnabledByUser(enabled)
        }
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBackgroundSyncEnabled(enabled)
            val showBanner = prefsRepo.preferencesFlow.first().showBackgroundNotification
            MaxBackgroundService.saveKeepAlivePrefs(app, enabled, showBanner)
            if (enabled) {
                MaxSyncWorker.schedule(app)
                if (showBanner && max.authStage.value is com.flux.shared.max.MaxAuthStage.Ready) {
                    MaxBackgroundService.start(app)
                } else {
                    MaxBackgroundService.stop(app)
                }
            } else {
                MaxSyncWorker.cancel(app)
                MaxBackgroundService.stop(app)
            }
        }
    }

    fun setShowBackgroundNotification(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowBackgroundNotification(show)
            val bgEnabled = prefsRepo.preferencesFlow.first().backgroundSyncEnabled
            MaxBackgroundService.saveKeepAlivePrefs(app, bgEnabled, show)
            if (show && bgEnabled && max.authStage.value is com.flux.shared.max.MaxAuthStage.Ready) {
                MaxBackgroundService.start(app)
            } else {
                MaxBackgroundService.stop(app)
            }
        }
    }

    fun setChatTextSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepo.setChatTextSize(sizeSp) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepo.setLanguage(language) }
    }

    fun setPasscode(enabled: Boolean, pin: String) {
        viewModelScope.launch { prefsRepo.setPasscode(enabled, pin) }
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBiometricUnlockEnabled(enabled) }
    }

    fun saveQuickReplies(list: List<String>) {
        viewModelScope.launch { prefsRepo.setQuickReplies(list) }
    }

    suspend fun fetchInstalledStickerSets(forceRefresh: Boolean = false): List<StickerSetUi> =
        max.fetchStickerSets(forceRefresh = forceRefresh).map { it.toUi() }

    suspend fun fetchStickerSetForPreview(setId: Long, stickerId: Long): StickerSetUi? =
        max.fetchStickerSetById(setId = setId, fallbackStickerId = stickerId)?.toUi()

    fun isStickerSetSaved(setId: Long): Boolean =
        setId > 0L && max.stickerSets.value.any { it.id == setId }

    suspend fun saveStickerSet(set: StickerSetUi): Boolean {
        val maxSet = com.flux.shared.max.MaxStickerSet(
            id = set.id,
            title = set.title,
            stickers = set.stickers.map { st ->
                com.flux.shared.max.MaxSticker(
                    id = if (st.stickerId > 0L) st.stickerId else st.fileId.toLong(),
                    emoji = st.emoji,
                    url = st.remoteUrl ?: st.thumbPath,
                    width = st.width,
                    height = st.height
                )
            }
        )
        val ok = max.addStickerSet(maxSet)
        if (ok) _toastMessage.tryEmit("Набор «${set.title}» сохранён")
        return ok
    }

    suspend fun removeStickerSet(setId: Long): Boolean {
        val ok = max.removeStickerSet(setId)
        if (ok) _toastMessage.tryEmit("Набор стикеров удалён")
        return ok
    }

    private fun suggestedExportMeta(message: MessageItemUi): Pair<String, String> {
        fun cleanName(raw: String, fallback: String): String =
            raw.replace(Regex("""[/\\:*?"<>|\r\n]"""), "_").trim().ifBlank { fallback }
        return when (val m = message.media) {
            is MessageMediaUi.Document -> {
                val name = cleanName(m.fileName, "file_${message.id}.bin")
                val ext = name.substringAfterLast('.', "").lowercase()
                val mime = if (ext.isNotEmpty()) {
                    android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        ?: "application/octet-stream"
                } else {
                    "application/octet-stream"
                }
                name to mime
            }
            is MessageMediaUi.Photo -> "flux_photo_${message.id}.jpg" to "image/jpeg"
            is MessageMediaUi.Video -> "flux_video_${message.id}.mp4" to "video/mp4"
            is MessageMediaUi.VideoNote -> "flux_videonote_${message.id}.mp4" to "video/mp4"
            is MessageMediaUi.VoiceNote -> "flux_voice_${message.id}.m4a" to "audio/mp4"
            is MessageMediaUi.Audio -> {
                val base = cleanName(m.title, "flux_audio_${message.id}")
                val name = if (base.contains('.')) base else "$base.mp3"
                name to "audio/mpeg"
            }
            else -> "flux_file_${message.id}.bin" to "application/octet-stream"
        }
    }

    private suspend fun ensureMessageMediaLocalFile(chatId: Long, message: MessageItemUi): File? {
        val media = message.media
        val existingLocal: File? = when (media) {
            is MessageMediaUi.Document -> {
                media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
                    ?: _fileDownloads.value[message.id]?.localPath?.takeIf { File(it).exists() }?.let(::File)
                    ?: cachedDownloadFile(message.id, media.fileName).takeIf { it.exists() && it.length() > 0L }
            }
            is MessageMediaUi.Photo -> media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
            is MessageMediaUi.Video -> media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
            is MessageMediaUi.VideoNote -> media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
            is MessageMediaUi.VoiceNote -> media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
            is MessageMediaUi.Audio -> media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }?.let(::File)
            else -> null
        }
        if (existingLocal != null && existingLocal.exists() && existingLocal.length() > 0L) {
            return existingLocal
        }

        val (suggestedName, _) = suggestedExportMeta(message)
        val cached = cachedDownloadFile(message.id, suggestedName)
        if (cached.exists() && cached.length() > 0L) {
            return cached
        }

        val client = com.flux.shared.max.platformMaxOkHttpClient()
        for (attempt in 0..1) {
            val forceRefresh = attempt == 1
            val resolvedUrl = resolveMediaUrl(chatId, message.id, media, forceRefresh = forceRefresh)
                ?: continue
            if (!resolvedUrl.startsWith("http", ignoreCase = true)) {
                val f = File(resolvedUrl)
                if (f.exists() && f.length() > 0L) return f
                continue
            }
            val req = okhttp3.Request.Builder()
                .url(resolvedUrl)
                .header("User-Agent", com.flux.shared.max.MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                .get()
                .build()
            val partFile = File(cached.absolutePath + ".part")
            val downloadedOk = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        if (resp.code in listOf(401, 403, 404, 410) && attempt == 0) {
                            return@use false
                        }
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: return@use false
                    partFile.outputStream().use { out ->
                        body.byteStream().use { input -> input.copyTo(out) }
                    }
                    partFile.exists() && partFile.length() > 0L
                }
            }.getOrElse { err ->
                runCatching { partFile.delete() }
                if (attempt == 1) throw err
                false
            }
            if (downloadedOk) {
                if (cached.exists()) cached.delete()
                if (!partFile.renameTo(cached)) {
                    partFile.copyTo(cached, overwrite = true)
                    partFile.delete()
                }
                return cached
            }
            runCatching { partFile.delete() }
        }
        return null
    }

    suspend fun exportMessageToUri(chatId: Long, message: MessageItemUi, destUri: Uri): Boolean =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                val localFile = ensureMessageMediaLocalFile(chatId, message)
                if (localFile == null || !localFile.exists() || localFile.length() == 0L) {
                    _toastMessage.tryEmit("Не удалось получить ссылку для сохранения файла")
                    return@withContext false
                }
                app.contentResolver.openOutputStream(destUri)?.use { out ->
                    localFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext false
                _toastMessage.tryEmit("Файл сохранён")
                true
            } catch (e: Throwable) {
                _toastMessage.tryEmit("Не удалось сохранить файл: ${e.message ?: "ошибка"}")
                false
            }
        }

    private fun writeFileToScopedPublicStorage(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        isImage: Boolean,
        isVideo: Boolean
    ): Boolean {
        val resolver = app.contentResolver
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val collection = when {
                isImage -> android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
                isVideo -> android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else -> android.provider.MediaStore.Downloads.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = when {
                isImage -> "${android.os.Environment.DIRECTORY_PICTURES}/Flux"
                isVideo -> "${android.os.Environment.DIRECTORY_MOVIES}/Flux"
                else -> "${android.os.Environment.DIRECTORY_DOWNLOADS}/Flux"
            }
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return false
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: run {
                    resolver.delete(uri, null, null)
                    return false
                }
                val done = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
                true
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val targetDir = app.getExternalFilesDir(
                when {
                    isImage -> android.os.Environment.DIRECTORY_PICTURES
                    isVideo -> android.os.Environment.DIRECTORY_MOVIES
                    else -> android.os.Environment.DIRECTORY_DOWNLOADS
                }
            ) ?: File(app.filesDir, "downloads").apply { mkdirs() }
            if (!targetDir.exists()) targetDir.mkdirs()
            val outFile = File(targetDir, displayName)
            sourceFile.copyTo(outFile, overwrite = true)
            outFile.exists() && outFile.length() > 0L
        }
    }

    suspend fun saveMessageFileToDownloads(chatId: Long, message: MessageItemUi): Boolean =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                _toastMessage.tryEmit("Сохранение файла…")
                val localFile = ensureMessageMediaLocalFile(chatId, message)
                if (localFile == null || !localFile.exists() || localFile.length() == 0L) {
                    _toastMessage.tryEmit("Не удалось загрузить файл для сохранения")
                    return@withContext false
                }
                val (displayName, mimeType) = suggestedExportMeta(message)
                val isImage = message.media is MessageMediaUi.Photo
                val isVideo = message.media is MessageMediaUi.Video || message.media is MessageMediaUi.VideoNote
                val ok = writeFileToScopedPublicStorage(
                    sourceFile = localFile,
                    displayName = displayName,
                    mimeType = mimeType,
                    isImage = isImage,
                    isVideo = isVideo
                )
                if (ok) {
                    val destLabel = when {
                        isImage || isVideo -> "Галерею (Flux)"
                        else -> "Загрузки/Flux"
                    }
                    _toastMessage.tryEmit("Сохранено в $destLabel: $displayName")
                } else {
                    _toastMessage.tryEmit("Не удалось сохранить файл")
                }
                ok
            } catch (e: Throwable) {
                _toastMessage.tryEmit("Ошибка сохранения: ${e.message ?: "неизвестно"}")
                false
            }
        }

    suspend fun saveUrlToGalleryOrDownloads(sourceUrl: String, isVideo: Boolean): Boolean =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                _toastMessage.tryEmit("Сохранение…")
                val srcFile: File = if (sourceUrl.startsWith("http", ignoreCase = true)) {
                    val tmp = File(
                        File(app.cacheDir, "flux_downloads").apply { mkdirs() },
                        "media_${System.currentTimeMillis()}.${if (isVideo) "mp4" else "jpg"}"
                    )
                    val client = com.flux.shared.max.platformMaxOkHttpClient()
                    val req = okhttp3.Request.Builder()
                        .url(sourceUrl)
                        .header("User-Agent", com.flux.shared.max.MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                        .get()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            _toastMessage.tryEmit("Ошибка загрузки: HTTP ${resp.code}")
                            return@withContext false
                        }
                        val body = resp.body ?: return@withContext false
                        tmp.outputStream().use { out -> body.byteStream().use { it.copyTo(out) } }
                    }
                    tmp
                } else {
                    File(sourceUrl)
                }
                if (!srcFile.exists() || srcFile.length() == 0L) {
                    _toastMessage.tryEmit("Файл не найден")
                    return@withContext false
                }
                val ts = System.currentTimeMillis()
                val name = if (isVideo) "flux_video_$ts.mp4" else "flux_photo_$ts.jpg"
                val mime = if (isVideo) "video/mp4" else "image/jpeg"
                val ok = writeFileToScopedPublicStorage(
                    sourceFile = srcFile,
                    displayName = name,
                    mimeType = mime,
                    isImage = !isVideo,
                    isVideo = isVideo
                )
                if (ok) {
                    _toastMessage.tryEmit("Сохранено в Галерею (Flux)")
                } else {
                    _toastMessage.tryEmit("Не удалось сохранить")
                }
                ok
            } catch (e: Throwable) {
                _toastMessage.tryEmit("Ошибка сохранения: ${e.message ?: "ошибка"}")
                false
            }
        }

    fun sendSticker(
        chatId: Long,
        stickerPath: String,
        width: Int,
        height: Int,
        emoji: String,
        stickerId: Long = 0L,
        remoteUrl: String? = null
    ) {
        if (stickerId > 0L) {
            max.sendStickerAttachment(chatId, stickerId, emoji, remoteUrl)
        } else if (stickerPath.isNotBlank() && File(stickerPath).exists()) {
            viewModelScope.launch(Dispatchers.IO) {
                val f = File(stickerPath)
                if (f.exists()) {
                    val mime = if (f.extension.equals("png", ignoreCase = true)) "image/png" else "image/jpeg"
                    max.sendAttachmentBytes(chatId, "PHOTO", f.name, mime, f.readBytes(), "")
                }
            }
        } else if (emoji.isNotBlank()) {
            max.sendTextMessage(chatId, emoji)
        }
    }

    fun sendPoll(chatId: Long, question: String, options: List<String>, isAnonymous: Boolean, allowMultiple: Boolean) {
        max.sendPollAttachment(
            chatId = chatId,
            question = question,
            options = options,
            isAnonymous = isAnonymous,
            allowMultiple = allowMultiple
        )
    }

    fun votePoll(chatId: Long, messageId: Long, optionIds: IntArray) {
        max.votePoll(chatId, messageId, optionIds.toList())
    }

    fun cancelPollVote(chatId: Long, messageId: Long) {
        max.cancelPollVote(chatId, messageId)
    }

    fun toggleArchiveChat(chatId: Long, archive: Boolean) {
        max.toggleArchiveChat(chatId, archive)
    }

    suspend fun fetchUserFullProfile(userId: Long): UserFullProfileUi? {
        if (max.contacts.value.isEmpty()) {
            runCatching { max.fetchContacts() }
        }
        val resolved = max.resolveUserInfo(userId) ?: max.userById(userId)
        val photos = max.fetchUserProfilePhotos(userId)
        val user = max.userById(userId) ?: resolved ?: return null
        val contactEntry = max.contacts.value.firstOrNull { it.id == userId }
        val existingDialog = max.chats.value.firstOrNull { it.peerUserId == userId }
        val mergedPhotos = (photos + user.allPhotoUrls + listOfNotNull(contactEntry?.avatarUrl)).distinct()
        val observedSeen = max.observedLastOnlineSec(userId).toInt()
        val baseProfile = user.toFullProfileUi()
        val effectiveLastSeen = when {
            baseProfile.lastSeenSeconds > 0 -> baseProfile.lastSeenSeconds
            observedSeen > 0 -> observedSeen
            else -> 0
        }
        val mergedIsContact = user.isContact || contactEntry != null
        val mergedPhone = user.phone.ifBlank { contactEntry?.phone.orEmpty() }
        val dialogSlug = existingDialog?.inviteLink
            ?.takeIf { it.isNotBlank() }
            ?.let { com.flux.shared.max.MaxMappers.extractExactLinkSlug(it) }
            ?.takeIf { !it.startsWith("join/", ignoreCase = true) }
            .orEmpty()
        val mergedUsername = user.username
            .ifBlank { contactEntry?.username.orEmpty() }
            .ifBlank { dialogSlug }
        val mergedBio = user.bio.ifBlank { contactEntry?.bio.orEmpty() }
            .ifBlank { existingDialog?.description.orEmpty() }
        return baseProfile.copy(
            username = mergedUsername,
            phoneNumber = mergedPhone,
            bio = mergedBio,
            isContact = mergedIsContact,
            avatarLocalPath = mergedPhotos.firstOrNull() ?: user.avatarUrl,
            photoUrls = mergedPhotos,
            lastSeenSeconds = effectiveLastSeen,
            directChatId = existingDialog?.id ?: 0L
        )
    }

    suspend fun searchMessagesGlobal(query: String): List<MessageItemUi> =
        max.searchMessagesGlobal(query).map { it.toUi() }

    suspend fun openSupportChat(): Long? {
        val settings = FluxBadgesService.supportSettings()
        if (settings.supportUserId.isBlank() && settings.supportPhone.isBlank()) {
            FluxBadgesService.refreshNow()
        }
        val latest = FluxBadgesService.supportSettings()
        return max.openSupportChat(latest.supportUserId, latest.supportPhone)
    }

    suspend fun refreshBanAndBadgesStatus(): Boolean = FluxBadgesService.refreshNow()

    fun setChatDesignStyle(style: ChatDesignStyle) {
        viewModelScope.launch { prefsRepo.setChatDesignStyle(style) }
    }

    fun setGlassInterfaceEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassInterfaceEnabled(enabled) }
    }

    fun setNavigationBarStyle(style: NavigationBarStyle) {
        viewModelScope.launch { prefsRepo.setNavigationBarStyle(style) }
    }

    fun setUltraOptimizationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setUltraOptimizationEnabled(enabled)
            if (enabled) {
                runCatching { coil.Coil.imageLoader(app).memoryCache?.clear() }
                _toastMessage.tryEmit("Ультра-оптимизация включена")
            } else {
                _toastMessage.tryEmit("Ультра-оптимизация выключена")
            }
        }
    }

    fun completePostLoginSetup() {
        viewModelScope.launch { prefsRepo.setPostLoginSetupCompleted(true) }
    }

    suspend fun fetchChatFullProfile(chatId: Long): ChatFullProfileUi? {
        var c = max.chats.value.firstOrNull { it.id == chatId }
            ?: max.fetchOrRefreshChat(chatId)
            ?: return null
        if (((c.kind == MaxChatKind.CHANNEL || c.kind == MaxChatKind.GROUP) && c.inviteLink.isBlank()) ||
            c.title.isBlank() || c.title.startsWith("Чат #")
        ) {
            c = max.fetchOrRefreshChat(chatId) ?: c
        }
        val peerUser = c.peerUserId?.takeIf { it > 0L }?.let { uid ->
            max.userById(uid) ?: max.resolveUserInfo(uid)
        }
        val peerPhotos = c.peerUserId?.takeIf { it > 0L }?.let { uid ->
            max.fetchUserProfilePhotos(uid)
        }.orEmpty()
        val allPhotos = buildList {
            c.avatarUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            peerPhotos.forEach { if (it.isNotBlank() && it !in this) add(it) }
        }
        val resolvedUsername = peerUser?.username?.takeIf { it.isNotBlank() }
            ?: com.flux.shared.max.MaxMappers.extractExactLinkSlug(c.inviteLink)
                ?.takeIf { it.isNotBlank() && !it.startsWith("join/", ignoreCase = true) }
            ?: ""
        return ChatFullProfileUi(
            chatId = c.id,
            title = c.title,
            kind = c.toUi().kind,
            peerUserId = c.peerUserId,
            username = resolvedUsername,
            description = c.description.ifBlank { peerUser?.bio.orEmpty() },
            inviteLink = c.inviteLink,
            memberCount = c.memberCount,
            isMuted = c.isMuted,
            avatarLocalPath = allPhotos.firstOrNull() ?: c.avatarUrl,
            photoUrls = allPhotos,
            canEditInfo = c.isAdmin,
            isVerified = c.isVerified || (peerUser?.isVerified == true),
            noForwards = c.noForwards,
            isSubscribed = c.isSubscribed
        )
    }

    fun setChatMemberAdmin(chatId: Long, userId: Long, makeAdmin: Boolean) {
        max.setChatMemberAdmin(chatId, userId, makeAdmin)
    }

    suspend fun updateChatMemberAdminPermissions(
        chatId: Long,
        userId: Long,
        isAdmin: Boolean,
        permissions: AdminPermissionsUi
    ): Boolean {
        val ok = max.updateChatMemberAdminPermissions(
            chatId = chatId,
            userId = userId,
            isAdmin = isAdmin,
            permissions = permissions.toMax()
        )
        if (ok) {
            _toastMessage.tryEmit(if (isAdmin) "Права администратора сохранены" else "Права администратора сняты")
        }
        return ok
    }

    suspend fun fetchChatBannedMembers(chatId: Long): List<ChatMemberUi> =
        max.fetchChatBannedMembers(chatId).map { it.toUi() }

    suspend fun banChatMember(chatId: Long, userId: Long, ban: Boolean): Boolean {
        val ok = max.banChatMember(chatId, userId, ban)
        if (ok) {
            _toastMessage.tryEmit(if (ban) "Участник заблокирован в чате" else "Участник разблокирован")
        }
        return ok
    }

    suspend fun fetchChatJoinRequests(chatId: Long): List<JoinRequestUi> =
        max.fetchChatJoinRequests(chatId).map { it.toUi() }

    suspend fun handleChatJoinRequest(chatId: Long, userId: Long, approve: Boolean): Boolean {
        val ok = max.handleChatJoinRequest(chatId, userId, approve)
        if (ok) {
            _toastMessage.tryEmit(if (approve) "Заявка одобрена" else "Заявка отклонена")
        }
        return ok
    }

    fun revokeChatInviteLink(chatId: Long) {
        max.revokeChatInviteLink(chatId)
    }

    suspend fun fetchCommonGroups(userId: Long): List<ChatItemUi> =
        max.fetchCommonGroups(userId).map { it.toUi() }

    fun findDirectChatIdForUser(userId: Long): Long =
        max.chats.value.firstOrNull { it.peerUserId == userId }?.id ?: 0L

    suspend fun fetchChatMembers(chatId: Long): List<ChatMemberUi> =
        max.fetchChatMembers(chatId).map { it.toUi() }

    suspend fun addOrEditContact(userId: Long, firstName: String, lastName: String, phone: String): Result<Unit> {
        max.addOrUpdateContact(userId, firstName, lastName, phone)
        return Result.success(Unit)
    }

    suspend fun setUserBlocked(userId: Long, blocked: Boolean): Result<Unit> {
        max.setUserBlocked(userId, blocked)
        return Result.success(Unit)
    }

    suspend fun setMyBirthdate(day: Int, month: Int, year: Int): Result<Unit> =
        Result.success(Unit)

    suspend fun searchChatMessages(chatId: Long, query: String): List<MessageItemUi> =
        max.searchChatMessagesRemote(chatId, query).map { it.toUi() }

    fun startCall(userId: Long, isVideo: Boolean = false) {
        val peer = max.userById(userId)
        val chat = max.chats.value.firstOrNull { it.peerUserId == userId }
        val peerName = peer?.let { listOf(it.firstName, it.lastName).filter { p -> p.isNotBlank() }.joinToString(" ") }
            ?: chat?.title
            ?: "Абонент"
        max.startCall(userId, peerName, peer?.avatarUrl ?: chat?.avatarUrl, isVideo)
    }

    fun acceptCall(callId: Int) {
        max.acceptIncomingCall()
    }

    fun discardCall(callId: Int, durationSec: Int, isVideo: Boolean) {
        max.endCall()
    }

    fun sendCallRating(callId: Int, rating: Int, comment: String) {
        max.endCall()
    }

    fun dismissEndedCall() {
        max.endCall()
    }

    fun setCallMicMuted(muted: Boolean) = callEngine.setMicMuted(muted)
    fun switchCallCamera() = callEngine.switchCamera()
    fun toggleCallVideo(enabled: Boolean) = callEngine.setVideoEnabled(enabled)
    fun startCallScreenShare(permissionData: Intent) = callEngine.startScreenShare(permissionData)
    fun stopCallScreenShare() = callEngine.stopScreenShare()
    fun setCallNoiseSuppression(enabled: Boolean) = callEngine.setNoiseSuppressionEnabled(enabled)
    fun onCallPermissionsGranted() = callEngine.onPermissionsGranted()
    fun attachCallVideoSinks(local: VideoSink?, remote: VideoSink?) = callEngine.attachVideoSinks(local, remote)
    fun getCallEglContext(): EglBase.Context? = callEngine.eglBase?.eglBaseContext

    fun startOrJoinVoiceChat(chatId: Long, title: String = "", isVideo: Boolean = true) {
        viewModelScope.launch {
            val chatTitle = title.ifBlank { max.chats.value.firstOrNull { it.id == chatId }?.title ?: "Видеоконференция" }
            max.startGroupVideoCall(chatId = chatId, title = chatTitle, isVideo = isVideo)
                .onSuccess { call ->
                    _toastMessage.tryEmit("Конференция «${call.title}» запущена")
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(err.message ?: "Не удалось запустить конференцию")
                }
        }
    }

    fun createCallJoinLink(title: String = "", isVideo: Boolean = true, chatId: Long = 0L) {
        viewModelScope.launch {
            max.createCallJoinLink(
                title = title.ifBlank { "Видеоконференция MAX" },
                isVideo = isVideo,
                chatId = chatId.takeIf { it != 0L }
            )
                .onSuccess { call ->
                    if (call.joinLink.isNotBlank()) {
                        _toastMessage.tryEmit("Ссылка на звонок создана")
                    }
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(err.message ?: "Не удалось создать ссылку")
                }
        }
    }

    fun joinCallByLink(link: String, isVideo: Boolean = true) {
        val cleaned = link.trim()
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            max.joinVideoCallByLink(cleaned, isVideo = isVideo)
                .onSuccess { call ->
                    _toastMessage.tryEmit("Вы подключились к «${call.title}»")
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(err.message ?: "Не удалось войти по ссылке")
                }
        }
    }

    fun toggleGroupCallMyMute(groupCallId: Int, mute: Boolean) {
        max.updateGroupCallControls(isMuted = mute)
    }

    fun toggleGroupCallCamera(enabled: Boolean) {
        max.updateGroupCallControls(isCameraEnabled = enabled)
    }

    fun toggleGroupCallScreenShare(enabled: Boolean) {
        max.updateGroupCallControls(isScreenSharing = enabled)
    }

    fun toggleGroupCallNoiseSuppression(enabled: Boolean) {
        max.updateGroupCallControls(isNoiseSuppressionEnabled = enabled)
    }

    fun refreshGroupCallMembers() {
        viewModelScope.launch {
            val callId = max.activeGroupCall.value?.callId ?: return@launch
            if (callId.isNotBlank()) {
                max.refreshGroupCallMembers(callId)
            }
        }
    }

    fun leaveGroupCall(groupCallId: Int) {
        max.leaveGroupVideoCall(endForAll = false)
    }

    fun endGroupCall(groupCallId: Int) {
        max.leaveGroupVideoCall(endForAll = true)
    }

    fun sendFormattedMessage(
        chatId: Long,
        text: String,
        entities: List<TextEntityUi>,
        replyToId: Long? = null,
        disableNotification: Boolean = false,
        scheduleDate: Int? = null,
        sendWhenOnline: Boolean = false,
        forumTopicId: Int? = null,
        threadId: Long? = null
    ) {
        if (text.isBlank()) return
        val trimmed = text.trim()
        val leadingTrim = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val adjustedEntities = entities.mapNotNull { e ->
            val newOffset = (e.offset - leadingTrim).coerceAtLeast(0)
            val maxLen = (trimmed.length - newOffset).coerceAtLeast(0)
            val newLen = e.length.coerceAtMost(maxLen)
            if (newLen > 0) e.copy(offset = newOffset, length = newLen).toMax() else null
        }
        max.sendFormattedTextMessage(
            chatId = chatId,
            text = trimmed,
            entities = adjustedEntities,
            replyToMessageId = replyToId,
            silent = disableNotification,
            scheduledTimeMs = scheduleDate?.toLong()?.times(1000L)
        )
    }

    fun sendEditedPhotoFile(
        chatId: Long,
        path: String,
        caption: String = "",
        hasSpoiler: Boolean = false,
        disableNotification: Boolean = false,
        scheduleDate: Int? = null,
        forumTopicId: Int? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (f.exists()) {
                max.sendAttachmentBytes(chatId, "PHOTO", f.name, "image/jpeg", f.readBytes(), caption)
            }
        }
    }

    fun sendEditedVideoFile(
        chatId: Long,
        path: String,
        caption: String = "",
        hasSpoiler: Boolean = false,
        durationSec: Int = 0,
        disableNotification: Boolean = false,
        scheduleDate: Int? = null,
        forumTopicId: Int? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (f.exists()) {
                max.sendAttachmentBytes(chatId, "VIDEO", f.name, "video/mp4", f.readBytes(), caption)
            }
        }
    }

    fun sendVideoNoteFile(chatId: Long, path: String, durationSec: Int, forumTopicId: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (!f.exists() || f.length() <= 0L) {
                _toastMessage.tryEmit("Кружок слишком короткий")
                return@launch
            }
            val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@launch
            if (bytes.isEmpty()) return@launch
            max.sendTypingAction(chatId, "VIDEO_MSG")
            max.sendAttachmentBytesWithDuration(
                chatId = chatId,
                kind = "VIDEO",
                fileName = f.name,
                mimeType = "video/mp4",
                bytes = bytes,
                caption = "",
                isVideoNote = true,
                replyToMessageId = null,
                durationSec = durationSec.coerceAtLeast(1),
                localPath = f.absolutePath
            )
        }
    }

    fun sendAudioUri(chatId: Long, uri: Uri, forumTopicId: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = MaxUiHelpers.copyUriToTempFile(app, uri, "audio") ?: return@launch
            try {
                max.sendAttachmentBytes(chatId, "AUDIO", file.name, "audio/mpeg", file.readBytes(), "")
            } finally {
                FluxCacheManager.deleteTempFileQuietly(file)
            }
        }
    }

    fun sendLocation(chatId: Long, lat: Double, lon: Double, accuracy: Double = 15.0, forumTopicId: Int? = null) {
        max.sendLocationAttachment(chatId = chatId, latitude = lat, longitude = lon, accuracy = accuracy)
    }

    fun sendContact(chatId: Long, user: UserProfileUi, forumTopicId: Int? = null) {
        max.sendContactAttachment(
            chatId = chatId,
            userId = user.id,
            firstName = user.firstName,
            lastName = user.lastName,
            phone = user.phoneNumber
        )
    }

    suspend fun fetchSavedGifs(): List<GifItemUi> =
        FluxGifService.fetchTrending().map { it.toUi() }

    suspend fun searchGifs(chatId: Long, query: String): List<GifItemUi> {
        val q = query.trim()
        if (q.startsWith("cat:")) {
            return FluxGifService.fetchCategory(q.removePrefix("cat:")).map { it.toUi() }
        }
        return FluxGifService.search(q).map { it.toUi() }
    }

    fun sendGif(chatId: Long, gif: GifItemUi) {
        val url = gif.remoteUrl?.takeIf { it.isNotBlank() }
            ?: gif.thumbPath?.takeIf { it.startsWith("http") }
            ?: return
        FluxGifService.recordRecentGif(
            FluxGifItem(
                id = gif.resultId.ifBlank { url },
                title = gif.title.ifBlank { "GIF" },
                gifUrl = url,
                previewUrl = gif.thumbPath ?: url
            )
        )
        max.sendTextMessage(chatId, FluxGifProtocol.encodeGifMessage(url), null)
    }

    fun postPhotoStoryFile(path: String, caption: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (!f.exists()) {
                _toastMessage.tryEmit("Файл фото для истории не найден")
                return@launch
            }
            _toastMessage.tryEmit("Публикация истории…")
            val savedCopy = FluxCacheManager.persistStoryCopy(app, f)
            // Normalize huge / HEIC / PNG / EXIF-rotated photos to opaque upright JPEG (<= 1920px)
            var outW = 1080
            var outH = 1920
            val normalizedBytes: ByteArray = runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                var sample = 1
                while (maxDim / sample > 1920) sample *= 2
                var bmp = android.graphics.BitmapFactory.decodeFile(
                    f.absolutePath,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                ) ?: return@runCatching f.readBytes()
                val rotationDeg = runCatching {
                    val exif = android.media.ExifInterface(f.absolutePath)
                    when (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }.getOrDefault(0f)
                if (rotationDeg != 0f) {
                    val m = android.graphics.Matrix().apply { postRotate(rotationDeg) }
                    val rotated = android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                    if (rotated !== bmp) bmp.recycle()
                    bmp = rotated
                }
                val scaled = if (maxOf(bmp.width, bmp.height) > 1920) {
                    val scale = 1920f / maxOf(bmp.width, bmp.height).toFloat()
                    android.graphics.Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * scale).toInt().coerceAtLeast(1),
                        (bmp.height * scale).toInt().coerceAtLeast(1),
                        true
                    ).also { if (it !== bmp) bmp.recycle() }
                } else bmp
                // Flatten onto opaque RGB canvas with even dimensions so MAX CDN never rejects
                val evenW = (scaled.width and 1.inv()).coerceAtLeast(2)
                val evenH = (scaled.height and 1.inv()).coerceAtLeast(2)
                val opaque = android.graphics.Bitmap.createBitmap(
                    evenW,
                    evenH,
                    android.graphics.Bitmap.Config.ARGB_8888
                )
                val canvas = android.graphics.Canvas(opaque)
                canvas.drawColor(android.graphics.Color.BLACK)
                canvas.drawBitmap(
                    scaled,
                    null,
                    android.graphics.Rect(0, 0, evenW, evenH),
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                )
                outW = opaque.width
                outH = opaque.height
                scaled.recycle()
                val baos = java.io.ByteArrayOutputStream()
                opaque.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, baos)
                opaque.recycle()
                baos.toByteArray()
            }.getOrElse { f.readBytes() }
            val posted = max.postStoryBytes(
                isVideo = false,
                fileName = "story_${System.currentTimeMillis()}.jpg",
                mimeType = "image/jpeg",
                bytes = normalizedBytes,
                caption = caption,
                localPath = savedCopy?.absolutePath ?: path,
                durationSec = 0,
                width = outW,
                height = outH
            )
            if (posted != null) {
                _toastMessage.tryEmit("История опубликована в MAX")
            }
        }
    }

    fun postVideoStoryFile(path: String, durationSec: Double, caption: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (!f.exists()) {
                _toastMessage.tryEmit("Файл видео для истории не найден")
                return@launch
            }
            _toastMessage.tryEmit("Публикация видеоистории…")
            val savedCopy = FluxCacheManager.persistStoryCopy(app, f)
            var vidW = 720
            var vidH = 1280
            var actualDur = durationSec.toInt()
            runCatching {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    mmr.setDataSource(f.absolutePath)
                    val w = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    val durMs = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    if (w > 0 && h > 0) {
                        if (rot == 90 || rot == 270) {
                            vidW = (h and 1.inv()).coerceAtLeast(2)
                            vidH = (w and 1.inv()).coerceAtLeast(2)
                        } else {
                            vidW = (w and 1.inv()).coerceAtLeast(2)
                            vidH = (h and 1.inv()).coerceAtLeast(2)
                        }
                    }
                    if (durMs > 0L) {
                        actualDur = ((durMs + 999L) / 1000L).toInt().coerceIn(1, 60)
                    }
                } finally {
                    mmr.release()
                }
            }
            val bytes = f.readBytes()
            val posted = max.postStoryBytes(
                isVideo = true,
                fileName = if (f.name.endsWith(".mp4", ignoreCase = true)) f.name else "story_${System.currentTimeMillis()}.mp4",
                mimeType = "video/mp4",
                bytes = bytes,
                caption = caption,
                localPath = savedCopy?.absolutePath ?: path,
                durationSec = actualDur.coerceAtLeast(1),
                width = vidW,
                height = vidH
            )
            if (posted != null) {
                _toastMessage.tryEmit("Видеоистория опубликована в MAX")
            }
        }
    }

    fun markStoryViewed(storyId: Long) {
        max.markStoryViewed(storyId)
    }

    suspend fun fetchForumTopics(chatId: Long): List<ForumTopicUi> = emptyList()
    suspend fun createForumTopic(chatId: Long, name: String): Result<ForumTopicUi> =
        Result.failure(UnsupportedOperationException())

    suspend fun fetchForumTopicMessages(chatId: Long, topicId: Int): List<MessageItemUi> = emptyList()
    suspend fun fetchThreadComments(chatId: Long, messageId: Long): Pair<Long, List<MessageItemUi>>? {
        val result = max.fetchChannelPostComments(chatId, messageId) ?: return null
        return result.first to result.second.map { it.toUi() }
    }

    suspend fun sendThreadComment(
        channelChatId: Long,
        postMessageId: Long,
        threadChatId: Long,
        text: String
    ): Boolean {
        val ok = max.sendChannelPostComment(
            channelChatId = channelChatId,
            postMessageId = postMessageId,
            threadChatId = threadChatId,
            text = text
        )
        if (!ok) {
            _toastMessage.tryEmit("Не удалось отправить комментарий")
        }
        return ok
    }

    fun setChatAutoDeleteTime(chatId: Long, seconds: Int) {
        max.setChatAutoDelete(chatId, seconds)
    }

    suspend fun createChatFolder(
        title: String,
        includeGroups: Boolean,
        includeChannels: Boolean,
        includeContacts: Boolean,
        includeBots: Boolean
    ): Result<Unit> {
        max.createFolder(title)
        return Result.success(Unit)
    }

    fun triggerInlineCallback(
        chatId: Long,
        messageId: Long,
        data: ByteArray,
        intent: String = "DEFAULT",
        callbackId: String = ""
    ) {
        max.sendBotCallbackWithIntent(chatId, messageId, data.decodeToString(), intent, callbackId)
    }

    suspend fun openMiniApp(chatId: Long, botUserId: Long, url: String, startParam: String = ""): String? {
        val chat = max.chats.value.firstOrNull { it.id == chatId }
        val targetBotId = if (botUserId != 0L) botUserId else (chat?.peerUserId ?: 0L)
        val resolved = max.requestBotMiniAppUrl(targetBotId, chatId, url, startParam)
        return resolved.takeIf { it.isNotBlank() }
    }

    fun buildMiniAppBridgeConfig(
        botUserId: Long,
        chatId: Long,
        url: String,
        isDark: Boolean,
        primaryHex: String,
        bgHex: String,
        secondaryBgHex: String,
        textHex: String
    ): String = max.buildMiniAppBridgeConfigJson(
        botUserId = botUserId,
        chatId = chatId,
        url = url,
        isDark = isDark,
        platform = "android",
        primaryHex = primaryHex,
        bgHex = bgHex,
        secondaryBgHex = secondaryBgHex,
        textHex = textHex
    )

    fun translateMessage(chatId: Long, messageId: Long) {}

    fun playAudioTrack(path: String, title: String, performer: String) {
        val current = _playingAudio.value
        if (current != null && current.path == path) {
            togglePlayPauseAudio()
            return
        }
        runCatching {
            globalAudioPlayer?.release()
            val isRemote = path.startsWith("http", ignoreCase = true)
            val mp = MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener { _playingAudio.value = null }
                setOnErrorListener { _, _, _ ->
                    _playingAudio.value = null
                    true
                }
                if (isRemote) {
                    setOnPreparedListener { it.start() }
                    prepareAsync()
                } else {
                    prepare()
                    start()
                }
            }
            globalAudioPlayer = mp
            _playingAudio.value = PlayingAudioUi(
                path = path,
                title = title.ifBlank { if (isRemote) "Аудио" else File(path).name },
                performer = performer,
                isPlaying = true
            )
        }
    }

    fun togglePlayPauseAudio() {
        val mp = globalAudioPlayer ?: return
        val cur = _playingAudio.value ?: return
        if (mp.isPlaying) {
            mp.pause()
            _playingAudio.value = cur.copy(isPlaying = false)
        } else {
            mp.start()
            _playingAudio.value = cur.copy(isPlaying = true)
        }
    }

    fun stopAudioPlayer() {
        runCatching {
            globalAudioPlayer?.stop()
            globalAudioPlayer?.release()
        }
        globalAudioPlayer = null
        _playingAudio.value = null
    }

    fun switchAccount(accountId: String) {
        viewModelScope.launch {
            prefsRepo.setActiveAccount(accountId)
            max.switchAccountSlot(accountId)
        }
    }

    fun addNewAccount() {
        viewModelScope.launch {
            val id = "acc_${System.currentTimeMillis()}"
            val num = preferences.value.accounts.size + 1
            val slot = AccountSlotUi(id = id, dbDirName = "max_$id", displayName = "Аккаунт $num", phone = "")
            prefsRepo.upsertAccountSlot(slot)
            prefsRepo.setActiveAccount(id)
            max.switchAccountSlot(id)
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            val list = preferences.value.accounts
            if (list.size <= 1) return@launch
            prefsRepo.removeAccountSlot(accountId)
            val next = preferences.value.accounts.firstOrNull { it.id != accountId } ?: return@launch
            if (preferences.value.activeAccountId == accountId) {
                max.switchAccountSlot(next.id)
            }
        }
    }

    // =========================================================================
    // Block 3: Sticker Catalog/Search, Scheduled Queue, Bot Commands,
    //          Live Location GPS Loop & Incoming Share Dispatch
    // =========================================================================

    suspend fun fetchTrendingStickerSets(): List<StickerSetUi> =
        max.fetchTrendingStickerSets().map { it.toUi() }

    suspend fun searchStickerSets(query: String): List<StickerSetUi> =
        max.searchStickerSets(query).map { it.toUi() }

    fun refreshScheduledMessages(chatId: Long) {
        if (chatId == 0L) return
        viewModelScope.launch {
            runCatching { max.fetchScheduledMessages(chatId) }
        }
    }

    fun editScheduledMessage(chatId: Long, messageId: Long, newText: String, newScheduledTimeMs: Long) {
        viewModelScope.launch {
            val ok = max.editScheduledMessage(chatId, messageId, newText, newScheduledTimeMs)
            if (ok) _toastMessage.tryEmit("Отложенное сообщение обновлено")
        }
    }

    fun cancelScheduledMessage(chatId: Long, messageId: Long) {
        viewModelScope.launch {
            max.cancelScheduledMessage(chatId, messageId)
            _toastMessage.tryEmit("Отложенное сообщение отменено")
        }
    }

    fun sendScheduledMessageNow(chatId: Long, messageId: Long) {
        viewModelScope.launch {
            max.sendScheduledMessageNow(chatId, messageId)
            _toastMessage.tryEmit("Отправлено сейчас")
        }
    }

    fun fetchBotCommands(chatId: Long) {
        if (chatId == 0L) return
        viewModelScope.launch {
            runCatching { max.fetchBotCommands(chatId) }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun sendLiveLocation(
        chatId: Long,
        lat: Double,
        lon: Double,
        durationMinutes: Int,
        accuracy: Double = 15.0,
        address: String = ""
    ) {
        max.sendLiveLocation(
            chatId = chatId,
            latitude = lat,
            longitude = lon,
            durationMinutes = durationMinutes,
            address = address,
            accuracy = accuracy
        )
        liveLocationJobs.remove(chatId)?.cancel()
        liveLocationJobs[chatId] = viewModelScope.launch {
            val fused = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(app)
            while (max.activeLiveLocations.value.containsKey(chatId)) {
                kotlinx.coroutines.delay(25_000L)
                if (!max.activeLiveLocations.value.containsKey(chatId)) break
                val fineOk = androidx.core.content.ContextCompat.checkSelfPermission(
                    app, android.Manifest.permission.ACCESS_FINE_LOCATION
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                val coarseOk = androidx.core.content.ContextCompat.checkSelfPermission(
                    app, android.Manifest.permission.ACCESS_COARSE_LOCATION
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!fineOk && !coarseOk) continue
                runCatching {
                    fused.lastLocation.addOnSuccessListener { loc ->
                        if (loc != null && max.activeLiveLocations.value.containsKey(chatId)) {
                            max.updateLiveLocation(chatId, loc.latitude, loc.longitude)
                        }
                    }
                }
            }
        }
    }

    fun stopLiveLocation(chatId: Long) {
        liveLocationJobs.remove(chatId)?.cancel()
        max.stopLiveLocation(chatId)
        _toastMessage.tryEmit("Трансляция геопозиции остановлена")
    }

    fun shareIncomingPayloadToChat(
        chatId: Long,
        payload: com.example.ui.screens.PendingSharedPayload,
        captionOverride: String
    ) {
        if (chatId == 0L) return
        val caption = captionOverride.trim()
        val uris = payload.uris
        if (uris.isEmpty()) {
            if (caption.isNotEmpty()) {
                sendTextMessage(chatId, caption, null)
            }
            return
        }
        val mediaUris = uris.filter { uri ->
            val mime = app.contentResolver.getType(uri).orEmpty().ifBlank { payload.mimeType }
            mime.startsWith("image/") || mime.startsWith("video/")
        }
        val otherUris = uris.filterNot { it in mediaUris }

        if (mediaUris.size > 1) {
            sendMediaAlbumUris(chatId, mediaUris, caption, null)
        } else if (mediaUris.size == 1) {
            val single = mediaUris.first()
            val mime = app.contentResolver.getType(single).orEmpty().ifBlank { payload.mimeType }
            if (mime.startsWith("video/")) {
                viewModelScope.launch(Dispatchers.IO) {
                    val file = MaxUiHelpers.copyUriToTempFile(app, single, "shared_vid") ?: return@launch
                    sendEditedVideoFile(chatId, file.absolutePath, caption)
                }
            } else {
                viewModelScope.launch(Dispatchers.IO) {
                    val file = MaxUiHelpers.copyUriToTempFile(app, single, "shared_img") ?: return@launch
                    sendEditedPhotoFile(chatId, file.absolutePath, caption)
                }
            }
        }

        if (otherUris.isNotEmpty()) {
            if (mediaUris.isEmpty() && caption.isNotEmpty()) {
                sendTextMessage(chatId, caption, null)
            }
            otherUris.forEach { uri ->
                sendDocumentUri(chatId, uri)
            }
        }
    }
}
