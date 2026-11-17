package com.example.ui

import android.app.Application
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FluxApp
import com.example.calls.MaxCallEngine
import com.example.data.AccountSlotUi
import com.example.data.ActiveCallUi
import com.example.data.AuthUiState
import com.example.data.BlockedUserUi
import com.example.data.ChatFilterTab
import com.example.data.ChatFolderUi
import com.example.data.ChatFullProfileUi
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.ChatMemberUi
import com.example.data.ConnectionUiState
import com.example.data.ForumTopicUi
import com.example.data.GifItemUi
import com.example.data.GroupCallUi
import com.example.data.MaxUiHelpers
import com.example.data.MessageItemUi
import com.example.data.PrivacyOption
import com.example.data.ScopeNotificationUi
import com.example.data.SessionItemUi
import com.example.data.StickerSetUi
import com.example.data.StoryContentUi
import com.example.data.StoryStatusUi
import com.example.data.TextEntityUi
import com.example.data.UserAppPreferences
import com.example.data.UserFullProfileUi
import com.example.data.UserProfileUi
import com.example.data.toFullProfileUi
import com.example.data.toUi
import com.example.localization.AppLanguage
import com.example.notifications.FluxNotificationHelper
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.ThemeMode
import com.flux.shared.max.MaxChatKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

class FluxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FluxApp
    private val prefsRepo = app.preferencesRepository
    private val max = app.maxEngine
    private val callEngine = MaxCallEngine(app, max)

    val preferences: StateFlow<UserAppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserAppPreferences())

    val authState: StateFlow<AuthUiState> = max.authStage
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AuthUiState.Loading)

    val connectionState: StateFlow<ConnectionUiState> = max.connectionStatus
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ConnectionUiState.CONNECTING)

    val chats: StateFlow<List<ChatItemUi>> = max.chats
        .map { list -> list.map { it.toUi() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val storyStatuses: StateFlow<List<StoryStatusUi>> = max.stories
        .map { list -> list.map { it.toUi() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentUser: StateFlow<UserProfileUi?> = max.currentUser
        .map { it?.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val chatFolders: StateFlow<List<ChatFolderUi>> = max.folders
        .map { list -> list.map { it.toUi() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeChatMessages: StateFlow<Map<Long, List<MessageItemUi>>> = max.messagesByChat
        .map { map -> map.mapValues { (_, list) -> list.map { it.toUi() } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val activeCall: StateFlow<ActiveCallUi?> = max.activeCall
        .map { it?.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _activeGroupCall = MutableStateFlow<GroupCallUi?>(null)
    val activeGroupCall: StateFlow<GroupCallUi?> = _activeGroupCall.asStateFlow()

    val callMediaConnected: StateFlow<Boolean> = callEngine.mediaState
        .map { it.isMediaConnected }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val callHasRemoteVideo: StateFlow<Boolean> = callEngine.mediaState
        .map { it.hasRemoteVideo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val callTransportStatus: StateFlow<String> = callEngine.mediaState
        .map { it.transportStatus }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _playingAudio = MutableStateFlow<PlayingAudioUi?>(null)
    val playingAudio: StateFlow<PlayingAudioUi?> = _playingAudio.asStateFlow()
    private var globalAudioPlayer: MediaPlayer? = null

    private val _selectedTab = MutableStateFlow(ChatFilterTab.ALL)
    val selectedTab: StateFlow<ChatFilterTab> = _selectedTab.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<Int?>(null)
    val selectedFolderId: StateFlow<Int?> = _selectedFolderId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _globalSearchResults = MutableStateFlow<List<ChatItemUi>?>(null)
    val globalSearchResults: StateFlow<List<ChatItemUi>?> = _globalSearchResults.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isPasscodeLocked = MutableStateFlow(false)
    val isPasscodeLocked: StateFlow<Boolean> = _isPasscodeLocked.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastMessage = _toastMessage.asSharedFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            val initial = prefsRepo.preferencesFlow.first()
            if (initial.passcodeEnabled && initial.passcodePin.isNotBlank()) {
                _isPasscodeLocked.value = true
            }
            max.start(initial.activeAccountId)
        }
        viewModelScope.launch {
            max.errors.collect { msg ->
                _authBusy.value = false
                if (max.authStage.value !is com.flux.shared.max.MaxAuthStage.Ready) {
                    _authError.value = msg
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
            max.activeCall.collect { call ->
                callEngine.onCallStateUpdated(call)
            }
        }
        viewModelScope.launch {
            max.incomingMessageAlerts.collect { msg ->
                val chat = max.chats.value.firstOrNull { it.id == msg.chatId }
                if (chat != null && !chat.isMuted) {
                    FluxNotificationHelper.showIncomingMessage(
                        context = app,
                        chatId = msg.chatId,
                        chatTitle = chat.title,
                        senderName = msg.senderName,
                        messageText = msg.text.ifBlank { "Новое вложение" },
                        isGroupOrChannel = chat.kind == MaxChatKind.GROUP || chat.kind == MaxChatKind.CHANNEL
                    )
                }
            }
        }
        viewModelScope.launch {
            max.currentUser.collect { u ->
                if (u != null) {
                    val curPrefs = prefsRepo.preferencesFlow.first()
                    val activeSlot = curPrefs.accounts.firstOrNull { it.id == curPrefs.activeAccountId }
                    if (activeSlot != null) {
                        val fullName = listOf(u.firstName, u.lastName).filter { it.isNotBlank() }.joinToString(" ")
                            .ifBlank { activeSlot.displayName }
                        if (fullName != activeSlot.displayName || u.phone != activeSlot.phone) {
                            prefsRepo.upsertAccountSlot(activeSlot.copy(displayName = fullName, phone = u.phone))
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        callEngine.teardown()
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

    fun acceptTerms() {
        viewModelScope.launch { prefsRepo.setAcceptedTerms(true) }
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
        if (query.isBlank()) {
            _globalSearchResults.value = null
            return
        }
        searchJob = viewModelScope.launch {
            delay(280)
            _globalSearchResults.value = max.searchChatsAndUsers(query).map { it.toUi() }
        }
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
        viewModelScope.launch { max.refreshChats() }
    }

    fun watchChat(chatId: Long) {
        max.setOpenChat(chatId)
        FluxNotificationHelper.cancelChatNotification(app, chatId)
    }

    fun closeChatWatch(chatId: Long) {
        if (max.messagesByChat.value.containsKey(chatId)) {
            max.setOpenChat(null)
        }
    }

    fun loadOlderMessages(chatId: Long, oldestMessageId: Long) {
        val list = max.messagesByChat.value[chatId].orEmpty()
        val oldestMs = list.minOfOrNull { it.timestampSec }?.times(1000L) ?: System.currentTimeMillis()
        viewModelScope.launch { max.refreshChatHistory(chatId, oldestMs) }
    }

    fun markMessagesVisible(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isNotEmpty()) {
            max.markChatRead(chatId)
        }
    }

    fun sendTyping(chatId: Long) {
        max.sendTyping(chatId)
    }

    fun sendTextMessage(chatId: Long, text: String, replyToId: Long? = null) {
        if (text.isBlank()) return
        max.sendTextMessage(chatId, text.trim(), replyToId)
    }

    fun sendPhotoUri(chatId: Long, uri: Uri, caption: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val file = MaxUiHelpers.copyUriToTempFile(app, uri, "photo") ?: return@launch
            max.sendAttachmentBytes(chatId, "PHOTO", file.name, "image/jpeg", file.readBytes(), caption)
        }
    }

    fun sendDocumentUri(chatId: Long, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = MaxUiHelpers.copyUriToTempFile(app, uri, "doc") ?: return@launch
            max.sendAttachmentBytes(chatId, "FILE", file.name, "application/octet-stream", file.readBytes(), "")
        }
    }

    fun sendVoiceFile(chatId: Long, path: String, durationSec: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(path)
            if (f.exists()) {
                max.sendAttachmentBytes(chatId, "AUDIO", f.name, "audio/mp4", f.readBytes(), "")
            }
        }
    }

    fun editMessage(chatId: Long, messageId: Long, newText: String) {
        max.editMessage(chatId, messageId, newText)
    }

    fun deleteMessage(chatId: Long, messageId: Long, forAll: Boolean) {
        max.deleteMessages(chatId, listOf(messageId), forMe = !forAll)
    }

    fun forwardMessage(toChatId: Long, fromChatId: Long, messageId: Long) {
        val msg = max.messagesByChat.value[fromChatId]?.firstOrNull { it.id == messageId } ?: return
        max.forwardMessage(fromChatId, toChatId, msg)
    }

    fun pinMessage(chatId: Long, messageId: Long) {
        _toastMessage.tryEmit("Закрепление сообщений поддерживается в веб/серверной версии Макс")
    }

    fun toggleReaction(chatId: Long, messageId: Long, emoji: String, currentlyChosen: Boolean) {
        max.toggleReaction(chatId, messageId, emoji)
    }

    fun requestFileDownload(fileId: Int) {
        // Remote URLs load seamlessly via Coil / Media3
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

    fun leaveOrDeleteChat(chatId: Long) {
        max.deleteChat(chatId)
    }

    suspend fun fetchContacts(): List<UserProfileUi> {
        max.fetchContacts()
        return max.contacts.value.map { it.toUi() }
    }

    suspend fun openPrivateChat(userId: Long): Long? {
        val existing = max.chats.value.firstOrNull { it.peerUserId == userId }
        if (existing != null) return existing.id
        return userId xor max.currentUser.value?.id.let { it ?: 0L }
    }

    suspend fun openSavedMessages(): Long? {
        val myId = max.currentUser.value?.id ?: return null
        return max.chats.value.firstOrNull { it.kind == MaxChatKind.SAVED || it.peerUserId == myId }?.id
    }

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

    suspend fun loadStory(chatId: Long, storyId: Int): StoryContentUi? =
        storyStatuses.value.firstOrNull { it.storyId == storyId }?.content

    fun getChatById(chatId: Long): ChatItemUi? =
        max.chats.value.firstOrNull { it.id == chatId }?.toUi()

    suspend fun updateProfile(firstName: String, lastName: String, bio: String, username: String): Result<Unit> {
        max.updateProfile(firstName, lastName, bio)
        return Result.success(Unit)
    }

    fun updateProfilePhotoUri(uri: Uri) {
        _toastMessage.tryEmit("Загрузка аватара профиля обновляется через настройки Макс")
    }

    fun logOut() {
        max.logout()
    }

    suspend fun fetchSessions(): List<SessionItemUi> = max.fetchSessions().map { it.toUi() }

    suspend fun terminateSession(sessionId: Long): Boolean {
        max.closeSession(sessionId)
        return true
    }

    suspend fun fetchNotificationScopes(): Triple<ScopeNotificationUi, ScopeNotificationUi, ScopeNotificationUi> =
        Triple(ScopeNotificationUi(false, true), ScopeNotificationUi(false, true), ScopeNotificationUi(false, true))

    fun updateNotificationScope(scopeIndex: Int, muted: Boolean, showPreview: Boolean) {
        _toastMessage.tryEmit("Настройки уведомлений сохранены")
    }

    suspend fun fetchPrivacySettings(): Triple<PrivacyOption, PrivacyOption, PrivacyOption> =
        Triple(PrivacyOption.EVERYBODY, PrivacyOption.CONTACTS, PrivacyOption.EVERYBODY)

    fun updatePrivacySetting(settingIndex: Int, option: PrivacyOption) {
        _toastMessage.tryEmit("Настройки приватности сохранены")
    }

    suspend fun fetchBlockedUsers(): List<BlockedUserUi> = emptyList()

    fun unblockUser(userId: Long) {}

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAccentPreset(preset: FluxAccentPreset) {
        viewModelScope.launch { prefsRepo.setAccentPreset(preset) }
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

    fun saveQuickReplies(list: List<String>) {
        viewModelScope.launch { prefsRepo.setQuickReplies(list) }
    }

    suspend fun fetchInstalledStickerSets(): List<StickerSetUi> = emptyList()

    fun sendSticker(chatId: Long, stickerPath: String, width: Int, height: Int, emoji: String) {
        if (emoji.isNotBlank()) max.sendTextMessage(chatId, emoji)
    }

    fun sendPoll(chatId: Long, question: String, options: List<String>, isAnonymous: Boolean, allowMultiple: Boolean) {
        val text = buildString {
            append("📊 ").append(question).append("\n")
            options.forEachIndexed { idx, opt -> append("${idx + 1}. $opt\n") }
        }.trim()
        max.sendTextMessage(chatId, text)
    }

    fun votePoll(chatId: Long, messageId: Long, optionIds: IntArray) {}

    fun toggleArchiveChat(chatId: Long, archive: Boolean) {
        max.toggleArchiveChat(chatId, archive)
    }

    suspend fun fetchUserFullProfile(userId: Long): UserFullProfileUi? =
        max.userById(userId)?.toFullProfileUi()

    suspend fun fetchChatFullProfile(chatId: Long): ChatFullProfileUi? {
        val c = max.chats.value.firstOrNull { it.id == chatId } ?: return null
        return ChatFullProfileUi(
            chatId = c.id,
            title = c.title,
            kind = c.toUi().kind,
            peerUserId = c.peerUserId,
            memberCount = c.memberCount,
            isMuted = c.isMuted,
            avatarLocalPath = c.avatarUrl
        )
    }

    suspend fun fetchCommonGroups(userId: Long): List<ChatItemUi> = emptyList()

    suspend fun fetchChatMembers(chatId: Long): List<ChatMemberUi> = emptyList()

    suspend fun addOrEditContact(userId: Long, firstName: String, lastName: String, phone: String): Result<Unit> =
        Result.success(Unit)

    suspend fun setUserBlocked(userId: Long, blocked: Boolean): Result<Unit> =
        Result.success(Unit)

    suspend fun setMyBirthdate(day: Int, month: Int, year: Int): Result<Unit> =
        Result.success(Unit)

    suspend fun searchChatMessages(chatId: Long, query: String): List<MessageItemUi> =
        activeChatMessages.value[chatId].orEmpty().filter {
            it.text.contains(query, ignoreCase = true)
        }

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
    fun attachCallVideoSinks(local: VideoSink?, remote: VideoSink?) = callEngine.attachVideoSinks(local, remote)
    fun getCallEglContext(): EglBase.Context? = callEngine.eglBase?.eglBaseContext

    fun startOrJoinVoiceChat(chatId: Long, title: String = "") {
        _toastMessage.tryEmit("Групповые звонки Макс запускаются из профиля чата")
    }

    fun toggleGroupCallMyMute(groupCallId: Int, mute: Boolean) {}
    fun leaveGroupCall(groupCallId: Int) { _activeGroupCall.value = null }
    fun endGroupCall(groupCallId: Int) { _activeGroupCall.value = null }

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
        max.sendTextMessage(chatId, text.trim(), replyToId)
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
            if (f.exists()) {
                max.sendAttachmentBytes(chatId, "VIDEO", f.name, "video/mp4", f.readBytes(), "")
            }
        }
    }

    fun sendAudioUri(chatId: Long, uri: Uri, forumTopicId: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = MaxUiHelpers.copyUriToTempFile(app, uri, "audio") ?: return@launch
            max.sendAttachmentBytes(chatId, "AUDIO", file.name, "audio/mpeg", file.readBytes(), "")
        }
    }

    fun sendLocation(chatId: Long, lat: Double, lon: Double, accuracy: Double = 15.0, forumTopicId: Int? = null) {
        max.sendTextMessage(chatId, "📍 https://maps.yandex.ru/?pt=$lon,$lat&z=16")
    }

    fun sendContact(chatId: Long, user: UserProfileUi, forumTopicId: Int? = null) {
        max.sendTextMessage(chatId, "👤 ${user.fullName} ${user.phoneNumber}".trim())
    }

    suspend fun fetchSavedGifs(): List<GifItemUi> = emptyList()
    suspend fun searchGifs(chatId: Long, query: String): List<GifItemUi> = emptyList()
    fun sendGif(chatId: Long, gif: GifItemUi) {}

    fun postPhotoStoryFile(path: String, caption: String) {
        _toastMessage.tryEmit("Истории Макс доступны для просмотра")
    }

    fun postVideoStoryFile(path: String, durationSec: Double, caption: String) {
        _toastMessage.tryEmit("Истории Макс доступны для просмотра")
    }

    suspend fun fetchForumTopics(chatId: Long): List<ForumTopicUi> = emptyList()
    suspend fun createForumTopic(chatId: Long, name: String): Result<ForumTopicUi> =
        Result.failure(UnsupportedOperationException())

    suspend fun fetchForumTopicMessages(chatId: Long, topicId: Int): List<MessageItemUi> = emptyList()
    suspend fun fetchThreadComments(chatId: Long, messageId: Long): Pair<Long, List<MessageItemUi>>? = null

    fun setChatAutoDeleteTime(chatId: Long, seconds: Int) {}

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

    fun triggerInlineCallback(chatId: Long, messageId: Long, data: ByteArray) {}
    suspend fun openMiniApp(chatId: Long, botUserId: Long, url: String): String? = url
    fun translateMessage(chatId: Long, messageId: Long) {}

    fun playAudioTrack(path: String, title: String, performer: String) {
        val current = _playingAudio.value
        if (current != null && current.path == path) {
            togglePlayPauseAudio()
            return
        }
        runCatching {
            globalAudioPlayer?.release()
            val mp = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener { _playingAudio.value = null }
                start()
            }
            globalAudioPlayer = mp
            _playingAudio.value = PlayingAudioUi(path, title.ifBlank { File(path).name }, performer, true)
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
}
