package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FluxApp
import com.example.data.ActiveCallUi
import com.example.data.AuthUiState
import com.example.data.AvailableGiftUi
import com.example.data.BlockedUserUi
import com.example.data.ChatFilterTab
import com.example.data.ChatFolderUi
import com.example.data.ChatFullProfileUi
import com.example.data.ChatItemUi
import com.example.data.ChatMemberUi
import com.example.data.ConnectionUiState
import com.example.data.MessageItemUi
import com.example.data.UserFullProfileUi
import com.example.data.PrivacyOption
import com.example.data.ReceivedGiftUi
import com.example.data.ScopeNotificationUi
import com.example.data.SessionItemUi
import com.example.data.StarBalanceUi
import com.example.data.StickerSetUi
import com.example.data.StoryContentUi
import com.example.data.StoryStatusUi
import com.example.data.TdLibMappers
import com.example.data.UserAppPreferences
import com.example.data.UserProfileUi
import com.example.localization.AppLanguage
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.ThemeMode
import com.example.vpn.VpnUiState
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import com.example.data.AccountSlotUi
import com.example.data.ForumTopicUi
import com.example.data.GifItemUi
import com.example.data.GroupCallUi
import com.example.data.TextEntityUi
import com.example.data.attachCallVideoSinks
import com.example.data.createChatFolder
import com.example.data.createForumTopic
import com.example.data.createSecretChat
import com.example.data.endActiveGroupCall
import com.example.data.getCallEglContext
import com.example.data.getForumTopicMessages
import com.example.data.getForumTopics
import com.example.data.getSavedGifs
import com.example.data.getThreadComments
import com.example.data.leaveActiveGroupCall
import com.example.data.openMiniAppUrl
import com.example.data.postPhotoStory
import com.example.data.postVideoStory
import com.example.data.searchInlineGifs
import com.example.data.sendAudioMessage
import com.example.data.sendContactMessage
import com.example.data.sendFormattedTextMessage
import com.example.data.sendGifItem
import com.example.data.sendLocationMessage
import com.example.data.sendPhotoMessageEx
import com.example.data.sendVideoMessage
import com.example.data.sendVideoNoteMessage
import com.example.data.setCallMicMuted
import com.example.data.setChatAutoDeleteTime
import com.example.data.startOrJoinVideoChat
import com.example.data.switchCallCamera
import com.example.data.toggleCallVideo
import com.example.data.toggleGroupCallMyMute
import com.example.data.translateMessageText
import com.example.data.triggerInlineCallback
import org.webrtc.EglBase
import org.webrtc.VideoSink
import java.io.File
import org.drinkless.tdlib.TdApi

data class PlayingAudioUi(
    val path: String,
    val title: String,
    val performer: String,
    val isPlaying: Boolean
)

class FluxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FluxApp
    private val prefsRepo = app.preferencesRepository
    private val td = app.tdLibManager
    private val vpn = app.vpnController

    val preferences: StateFlow<UserAppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserAppPreferences())

    val vpnState: StateFlow<VpnUiState> = vpn.vpnState
    val vpnPermissionRequest = vpn.vpnPermissionRequest

    val authState: StateFlow<AuthUiState> = td.authState
    val connectionState: StateFlow<ConnectionUiState> = td.connectionState
    val chats: StateFlow<List<ChatItemUi>> = td.chats
    val storyStatuses: StateFlow<List<StoryStatusUi>> = td.storyStatuses
    val currentUser: StateFlow<UserProfileUi?> = td.currentUser
    val chatFolders: StateFlow<List<ChatFolderUi>> = td.chatFolders
    val activeChatMessages: StateFlow<Map<Long, List<MessageItemUi>>> = td.activeChatMessages
    val activeCall: StateFlow<ActiveCallUi?> = td.activeCall
    val activeGroupCall: StateFlow<GroupCallUi?> = td.activeGroupCall
    val callMediaConnected: StateFlow<Boolean> = td.callEngine.isMediaConnected
    val callHasRemoteVideo: StateFlow<Boolean> = td.callEngine.hasRemoteVideo
    val callTransportStatus: StateFlow<String> = td.callEngine.transportStatus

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
        }
        viewModelScope.launch {
            td.errors.collect { msg ->
                _toastMessage.tryEmit(msg)
            }
        }
        viewModelScope.launch {
            td.authState.collect {
                _authError.value = null
            }
        }
        viewModelScope.launch {
            td.currentUser.collect { u ->
                if (u != null) {
                    val curPrefs = prefsRepo.preferencesFlow.first()
                    val activeSlot = curPrefs.accounts.firstOrNull { it.id == curPrefs.activeAccountId }
                    if (activeSlot != null) {
                        val fullName = listOf(u.firstName, u.lastName).filter { it.isNotBlank() }.joinToString(" ")
                            .ifBlank { activeSlot.displayName }
                        if (fullName != activeSlot.displayName || u.phoneNumber != activeSlot.phone) {
                            prefsRepo.upsertAccountSlot(activeSlot.copy(displayName = fullName, phone = u.phoneNumber))
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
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
            _globalSearchResults.value = td.searchChatsAndGlobal(query)
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    private fun humanizeAuthError(raw: String?): String {
        val msg = raw.orEmpty()
        return when {
            msg.contains("PHONE_NUMBER_INVALID", ignoreCase = true) ->
                "Неверный формат номера телефона. Проверьте код страны и цифры."
            msg.contains("PHONE_NUMBER_BANNED", ignoreCase = true) ->
                "Этот номер заблокирован в Telegram."
            msg.contains("PHONE_CODE_INVALID", ignoreCase = true) ->
                "Неверный код подтверждения."
            msg.contains("PHONE_CODE_EXPIRED", ignoreCase = true) ->
                "Срок действия кода истёк. Запросите код заново."
            msg.contains("PHONE_NUMBER_FLOOD", ignoreCase = true) || msg.contains("FLOOD_WAIT", ignoreCase = true) ->
                "Слишком много попыток входа. Подождите немного и попробуйте снова."
            msg.contains("PASSWORD_HASH_INVALID", ignoreCase = true) ->
                "Неверный облачный пароль."
            msg.contains("UPDATE_APP_TO_LOGIN", ignoreCase = true) || msg.contains("406", ignoreCase = true) ->
                "Telegram требует подтвердить вход через официальное приложение Telegram или по QR-коду."
            msg.contains("SEND_CODE_UNAVAILABLE", ignoreCase = true) ||
                msg.contains("SMS", ignoreCase = true) ||
                msg.contains("Resend", ignoreCase = true) ||
                msg.contains("400", ignoreCase = true) ->
                "Не удалось отправить код ($msg). Попробуйте войти по QR-коду или проверьте чат «Telegram» на другом устройстве."
            msg.isBlank() -> "Ошибка авторизации"
            else -> msg
        }
    }

    fun submitPhoneNumber(fullPhone: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.sendPhoneNumber(fullPhone).onFailure {
                _authError.value = humanizeAuthError(it.message)
            }
            _authBusy.value = false
        }
    }

    fun requestQrLogin() {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.requestQrCodeAuthentication().onFailure {
                _authError.value = humanizeAuthError(it.message)
            }
            _authBusy.value = false
        }
    }

    fun resetToPhoneAuth() {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.resetToPhoneAuth()
            _authBusy.value = false
        }
    }

    fun submitAuthCode(code: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.checkAuthCode(code).onFailure {
                _authError.value = humanizeAuthError(it.message)
            }
            _authBusy.value = false
        }
    }

    fun resendAuthCode() {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.resendAuthCode().onFailure {
                _authError.value = humanizeAuthError(it.message)
            }
            _authBusy.value = false
        }
    }

    fun submitPassword(password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.checkAuthPassword(password).onFailure {
                _authError.value = humanizeAuthError(it.message)
            }
            _authBusy.value = false
        }
    }

    fun registerAccount(firstName: String, lastName: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            td.registerUser(firstName, lastName).onFailure {
                _authError.value = it.message ?: "Ошибка регистрации"
            }
            _authBusy.value = false
        }
    }

    fun loadMoreChats() {
        viewModelScope.launch { td.loadMoreChats(50) }
    }

    fun watchChat(chatId: Long) {
        td.watchChat(chatId)
    }

    fun closeChatWatch(chatId: Long) {
        td.closeChatWatch(chatId)
    }

    fun loadOlderMessages(chatId: Long, oldestMessageId: Long) {
        viewModelScope.launch { td.loadChatHistory(chatId, oldestMessageId, 40) }
    }

    fun markMessagesVisible(chatId: Long, messageIds: List<Long>) {
        td.markMessagesVisible(chatId, messageIds)
    }

    fun sendTyping(chatId: Long) {
        td.sendTyping(chatId)
    }

    fun sendTextMessage(chatId: Long, text: String, replyToId: Long? = null) {
        if (text.isBlank()) return
        viewModelScope.launch {
            td.sendTextMessage(chatId, text.trim(), replyToId).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки")
            }
        }
    }

    fun sendPhotoUri(chatId: Long, uri: Uri, caption: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            val file = TdLibMappers.copyUriToTempFile(app, uri, "photo")
            if (file != null) {
                td.sendPhotoMessage(chatId, file.absolutePath, caption).onFailure {
                    _toastMessage.tryEmit(it.message ?: "Ошибка отправки фото")
                }
            }
        }
    }

    fun sendDocumentUri(chatId: Long, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = TdLibMappers.copyUriToTempFile(app, uri, "doc")
            if (file != null) {
                td.sendDocumentMessage(chatId, file.absolutePath).onFailure {
                    _toastMessage.tryEmit(it.message ?: "Ошибка отправки файла")
                }
            }
        }
    }

    fun sendVoiceFile(chatId: Long, path: String, durationSec: Int) {
        viewModelScope.launch {
            td.sendVoiceMessage(chatId, path, durationSec).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки голосового")
            }
        }
    }

    fun editMessage(chatId: Long, messageId: Long, newText: String) {
        viewModelScope.launch {
            td.editMessageText(chatId, messageId, newText).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка редактирования")
            }
        }
    }

    fun deleteMessage(chatId: Long, messageId: Long, forAll: Boolean) {
        viewModelScope.launch { td.deleteMessages(chatId, listOf(messageId), forAll) }
    }

    fun forwardMessage(toChatId: Long, fromChatId: Long, messageId: Long) {
        viewModelScope.launch { td.forwardMessages(toChatId, fromChatId, listOf(messageId)) }
    }

    fun pinMessage(chatId: Long, messageId: Long) {
        viewModelScope.launch { td.pinMessage(chatId, messageId) }
    }

    fun toggleReaction(chatId: Long, messageId: Long, emoji: String, currentlyChosen: Boolean) {
        viewModelScope.launch { td.toggleReaction(chatId, messageId, emoji, currentlyChosen) }
    }

    fun requestFileDownload(fileId: Int) {
        td.requestFileDownload(fileId)
    }

    fun toggleChatPin(chatId: Long, pinned: Boolean) {
        viewModelScope.launch { td.toggleChatPinned(chatId, pinned) }
    }

    fun toggleChatMute(chatId: Long, mute: Boolean) {
        viewModelScope.launch { td.toggleChatMuted(chatId, mute) }
    }

    fun markChatRead(chatId: Long) {
        viewModelScope.launch { td.markChatRead(chatId) }
    }

    fun leaveOrDeleteChat(chatId: Long) {
        viewModelScope.launch { td.leaveOrDeleteChat(chatId) }
    }

    suspend fun fetchContacts(): List<UserProfileUi> = td.getContactsList()

    suspend fun openPrivateChat(userId: Long): Long? = td.openPrivateChat(userId).getOrNull()

    suspend fun openSavedMessages(): Long? = td.openSavedMessages().getOrNull()

    suspend fun createGroup(title: String, userIds: List<Long>): Long? =
        td.createNewGroup(title, userIds).getOrNull()

    suspend fun createChannel(title: String, description: String): Long? =
        td.createNewChannel(title, description).getOrNull()

    suspend fun loadStory(chatId: Long, storyId: Int): StoryContentUi? = td.loadStory(chatId, storyId)

    fun getChatById(chatId: Long): ChatItemUi? = td.getChatById(chatId)

    // --- Settings & Profile ---
    suspend fun updateProfile(firstName: String, lastName: String, bio: String, username: String): Result<Unit> =
        td.updateProfile(firstName, lastName, bio, username)

    fun updateProfilePhotoUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = TdLibMappers.copyUriToTempFile(app, uri, "avatar")
            if (file != null) {
                td.updateProfilePhoto(file.absolutePath).onFailure {
                    _toastMessage.tryEmit(it.message ?: "Не удалось обновить фото")
                }
            }
        }
    }

    fun logOut() {
        viewModelScope.launch { td.logOut() }
    }

    suspend fun fetchSessions(): List<SessionItemUi> = td.getActiveSessions()

    suspend fun terminateSession(sessionId: Long): Boolean =
        td.terminateSession(sessionId).isSuccess

    suspend fun fetchNotificationScopes(): Triple<ScopeNotificationUi, ScopeNotificationUi, ScopeNotificationUi> {
        val priv = td.getScopeNotifications(TdApi.NotificationSettingsScopePrivateChats())
        val grp = td.getScopeNotifications(TdApi.NotificationSettingsScopeGroupChats())
        val ch = td.getScopeNotifications(TdApi.NotificationSettingsScopeChannelChats())
        return Triple(priv, grp, ch)
    }

    fun updateNotificationScope(scopeIndex: Int, muted: Boolean, showPreview: Boolean) {
        viewModelScope.launch {
            val scopeObj: TdApi.NotificationSettingsScope = when (scopeIndex) {
                0 -> TdApi.NotificationSettingsScopePrivateChats()
                1 -> TdApi.NotificationSettingsScopeGroupChats()
                else -> TdApi.NotificationSettingsScopeChannelChats()
            }
            td.setScopeNotifications(scopeObj, muted, showPreview)
        }
    }

    suspend fun fetchPrivacySettings(): Triple<PrivacyOption, PrivacyOption, PrivacyOption> {
        val lastSeen = td.getPrivacyOption(TdApi.UserPrivacySettingShowStatus())
        val phone = td.getPrivacyOption(TdApi.UserPrivacySettingShowPhoneNumber())
        val photo = td.getPrivacyOption(TdApi.UserPrivacySettingShowProfilePhoto())
        return Triple(lastSeen, phone, photo)
    }

    fun updatePrivacySetting(settingIndex: Int, option: PrivacyOption) {
        viewModelScope.launch {
            val setting: TdApi.UserPrivacySetting = when (settingIndex) {
                0 -> TdApi.UserPrivacySettingShowStatus()
                1 -> TdApi.UserPrivacySettingShowPhoneNumber()
                else -> TdApi.UserPrivacySettingShowProfilePhoto()
            }
            td.setPrivacyOption(setting, option)
        }
    }

    suspend fun fetchBlockedUsers(): List<BlockedUserUi> = td.getBlockedUsers()

    fun unblockUser(userId: Long) {
        viewModelScope.launch { td.unblockUser(userId) }
    }

    // --- Local App Preferences ---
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

    // --- Telegram Gifts & Stars ---
    suspend fun fetchStarBalance(): StarBalanceUi? = td.getMyStarBalance()

    suspend fun fetchAvailableGifts(): List<AvailableGiftUi> = td.getAvailableGifts()

    suspend fun fetchReceivedGifts(ownerUserId: Long = 0L): List<ReceivedGiftUi> =
        td.getReceivedGifts(ownerUserId)

    suspend fun sendGift(giftId: Long, targetUserId: Long, messageText: String, isPrivate: Boolean): Result<Unit> =
        td.sendGift(giftId, targetUserId, messageText, isPrivate).map { }

    suspend fun toggleGiftSaved(receivedGiftId: String, isSaved: Boolean): Result<Unit> =
        td.toggleGiftSaved(receivedGiftId, isSaved).map { }

    suspend fun sellGift(receivedGiftId: String): Result<Unit> =
        td.sellGift(receivedGiftId).map { }

    // --- Stickers, Polls & Archive ---
    suspend fun fetchInstalledStickerSets(): List<StickerSetUi> = td.getInstalledStickerSets()

    fun sendSticker(chatId: Long, stickerPath: String, width: Int, height: Int, emoji: String) {
        viewModelScope.launch {
            td.sendStickerMessage(chatId, stickerPath, width, height, emoji).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки стикера")
            }
        }
    }

    fun sendPoll(chatId: Long, question: String, options: List<String>, isAnonymous: Boolean, allowMultiple: Boolean) {
        viewModelScope.launch {
            td.sendPollMessage(chatId, question, options, isAnonymous, allowMultiple).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка создания опроса")
            }
        }
    }

    fun votePoll(chatId: Long, messageId: Long, optionIds: IntArray) {
        viewModelScope.launch {
            td.votePoll(chatId, messageId, optionIds).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка голосования")
            }
        }
    }

    fun toggleArchiveChat(chatId: Long, archive: Boolean) {
        viewModelScope.launch { td.toggleArchiveChat(chatId, archive) }
    }

    // --- VPN & Block Bypass ---
    fun connectBestVpn(serverId: String? = null) {
        vpn.connectBestServer(manualTrigger = true, specificServerId = serverId)
    }

    fun disconnectVpn() {
        vpn.disconnectVpn()
    }

    fun refreshVpnServers() {
        vpn.refreshSubscriptionAndPing()
    }

    fun setAutoVpnBypass(enabled: Boolean) {
        vpn.setAutoBypassEnabled(enabled)
    }

    fun updateVpnSubscriptionUrl(url: String) {
        vpn.updateSubscriptionUrl(url)
    }

    fun onVpnPermissionGranted() {
        vpn.onVpnPermissionGranted()
    }

    fun onVpnPermissionDenied() {
        vpn.onVpnPermissionDenied()
    }

    // --- Full Profiles, Contact Management & In-Chat Search ---
    suspend fun fetchUserFullProfile(userId: Long): UserFullProfileUi? = td.getUserFullProfile(userId)

    suspend fun fetchChatFullProfile(chatId: Long): ChatFullProfileUi? = td.getChatFullProfile(chatId)

    suspend fun fetchCommonGroups(userId: Long): List<ChatItemUi> = td.getCommonGroups(userId)

    suspend fun fetchChatMembers(chatId: Long): List<ChatMemberUi> = td.getChatMembers(chatId)

    suspend fun addOrEditContact(userId: Long, firstName: String, lastName: String, phone: String): Result<Unit> =
        td.addOrEditContact(userId, firstName, lastName, phone)

    suspend fun setUserBlocked(userId: Long, blocked: Boolean): Result<Unit> =
        td.setUserBlocked(userId, blocked)

    suspend fun setMyBirthdate(day: Int, month: Int, year: Int): Result<Unit> =
        td.setMyBirthdate(day, month, year)

    suspend fun searchChatMessages(chatId: Long, query: String): List<MessageItemUi> =
        td.searchChatMessages(chatId, query)

    // --- Telegram Calls ---
    fun startCall(userId: Long, isVideo: Boolean = false) {
        viewModelScope.launch {
            td.createCall(userId, isVideo).onFailure {
                _toastMessage.tryEmit(it.message ?: "Не удалось начать звонок")
            }
        }
    }

    fun acceptCall(callId: Int) {
        viewModelScope.launch {
            td.acceptCall(callId).onFailure {
                _toastMessage.tryEmit(it.message ?: "Не удалось принять звонок")
            }
        }
    }

    fun discardCall(callId: Int, durationSec: Int, isVideo: Boolean) {
        viewModelScope.launch {
            td.discardCall(callId, durationSec, isVideo)
        }
    }

    fun sendCallRating(callId: Int, rating: Int, comment: String) {
        viewModelScope.launch {
            td.sendCallRating(callId, rating, comment)
        }
    }

    fun dismissEndedCall() {
        td.dismissEndedCall()
    }

    fun setCallMicMuted(muted: Boolean) = td.setCallMicMuted(muted)
    fun switchCallCamera() = td.switchCallCamera()
    fun toggleCallVideo(enabled: Boolean) = td.toggleCallVideo(enabled)
    fun attachCallVideoSinks(local: VideoSink?, remote: VideoSink?) = td.attachCallVideoSinks(local, remote)
    fun getCallEglContext(): EglBase.Context? = td.getCallEglContext()

    // --- Group Voice/Video Chats ---
    fun startOrJoinVoiceChat(chatId: Long, title: String = "") {
        viewModelScope.launch {
            td.startOrJoinVideoChat(chatId, title).onFailure {
                _toastMessage.tryEmit(it.message ?: "Не удалось подключиться к голосовому чату")
            }
        }
    }

    fun toggleGroupCallMyMute(groupCallId: Int, mute: Boolean) {
        viewModelScope.launch { td.toggleGroupCallMyMute(groupCallId, mute) }
    }

    fun leaveGroupCall(groupCallId: Int) {
        viewModelScope.launch { td.leaveActiveGroupCall(groupCallId) }
    }

    fun endGroupCall(groupCallId: Int) {
        viewModelScope.launch { td.endActiveGroupCall(groupCallId) }
    }

    // --- Rich Messaging, Edited Photos/Videos, Video Notes, Audio, Location, Contact ---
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
        viewModelScope.launch {
            td.sendFormattedTextMessage(
                chatId, text.trim(), entities, replyToId, disableNotification, scheduleDate, sendWhenOnline, forumTopicId, threadId
            ).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки")
            }
        }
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
        viewModelScope.launch {
            td.sendPhotoMessageEx(
                chatId, path, caption, emptyList(), hasSpoiler, disableNotification, scheduleDate, false, forumTopicId
            ).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки фото")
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
            td.sendVideoMessage(
                chatId, path, caption, hasSpoiler, durationSec, disableNotification, scheduleDate, forumTopicId
            ).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки видео")
            }
        }
    }

    fun sendVideoNoteFile(chatId: Long, path: String, durationSec: Int, forumTopicId: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            td.sendVideoNoteMessage(chatId, path, durationSec, forumTopicId).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки кружочка")
            }
        }
    }

    fun sendAudioUri(chatId: Long, uri: Uri, forumTopicId: Int? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = TdLibMappers.copyUriToTempFile(app, uri, "audio") ?: return@launch
            val r = MediaMetadataRetriever()
            var title = file.nameWithoutExtension
            var performer = ""
            var dur = 0
            runCatching {
                r.setDataSource(file.absolutePath)
                title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: title
                performer = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
                dur = ((r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
            }
            runCatching { r.release() }
            td.sendAudioMessage(chatId, file.absolutePath, title, performer, dur, forumTopicId).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки аудио")
            }
        }
    }

    fun sendLocation(chatId: Long, lat: Double, lon: Double, accuracy: Double = 15.0, forumTopicId: Int? = null) {
        viewModelScope.launch {
            td.sendLocationMessage(chatId, lat, lon, accuracy, forumTopicId).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки геопозиции")
            }
        }
    }

    fun sendContact(chatId: Long, user: UserProfileUi, forumTopicId: Int? = null) {
        viewModelScope.launch {
            td.sendContactMessage(chatId, user.phoneNumber, user.firstName, user.lastName, user.id, forumTopicId).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки контакта")
            }
        }
    }

    // --- GIFs & Stories ---
    suspend fun fetchSavedGifs(): List<GifItemUi> = td.getSavedGifs()
    suspend fun searchGifs(chatId: Long, query: String): List<GifItemUi> = td.searchInlineGifs(chatId, query)
    fun sendGif(chatId: Long, gif: GifItemUi) {
        viewModelScope.launch {
            td.sendGifItem(chatId, gif).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка отправки GIF")
            }
        }
    }

    fun postPhotoStoryFile(path: String, caption: String) {
        viewModelScope.launch {
            td.postPhotoStory(path, caption).onSuccess {
                _toastMessage.tryEmit("✓")
            }.onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка публикации истории")
            }
        }
    }

    fun postVideoStoryFile(path: String, durationSec: Double, caption: String) {
        viewModelScope.launch(Dispatchers.IO) {
            td.postVideoStory(path, durationSec, caption).onSuccess {
                _toastMessage.tryEmit("✓")
            }.onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка публикации видео-истории")
            }
        }
    }

    // --- Topics, Channel Comments, Secret Chats, Folders, Bots, Translation ---
    suspend fun fetchForumTopics(chatId: Long): List<ForumTopicUi> = td.getForumTopics(chatId)
    suspend fun createForumTopic(chatId: Long, name: String): Result<ForumTopicUi> = td.createForumTopic(chatId, name)
    suspend fun fetchForumTopicMessages(chatId: Long, topicId: Int): List<MessageItemUi> = td.getForumTopicMessages(chatId, topicId)
    suspend fun fetchThreadComments(chatId: Long, messageId: Long): Pair<Long, List<MessageItemUi>>? =
        td.getThreadComments(chatId, messageId)

    suspend fun startSecretChat(userId: Long): Long? = td.createSecretChat(userId).getOrNull()
    fun setChatAutoDeleteTime(chatId: Long, seconds: Int) {
        viewModelScope.launch {
            td.setChatAutoDeleteTime(chatId, seconds).onFailure {
                _toastMessage.tryEmit(it.message ?: "Ошибка таймера")
            }
        }
    }

    suspend fun createChatFolder(
        title: String,
        includeGroups: Boolean,
        includeChannels: Boolean,
        includeContacts: Boolean,
        includeBots: Boolean
    ): Result<Unit> = td.createChatFolder(title, includeGroups, includeChannels, includeContacts, includeBots)

    fun triggerInlineCallback(chatId: Long, messageId: Long, data: ByteArray) {
        viewModelScope.launch {
            td.triggerInlineCallback(chatId, messageId, data).onSuccess { txt ->
                if (txt.isNotBlank()) _toastMessage.tryEmit(txt)
            }
        }
    }

    suspend fun openMiniApp(chatId: Long, botUserId: Long, url: String): String? =
        td.openMiniAppUrl(chatId, botUserId, url).getOrNull()

    fun translateMessage(chatId: Long, messageId: Long) {
        viewModelScope.launch {
            td.translateMessageText(chatId, messageId, preferences.value.language.code).onFailure {
                _toastMessage.tryEmit(it.message ?: "Перевод недоступен")
            }
        }
    }

    // --- Global Audio / Music Mini-Player ---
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
                setOnCompletionListener {
                    _playingAudio.value = null
                }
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

    // --- Multi-Account Switching ---
    fun switchAccount(accountId: String) {
        viewModelScope.launch {
            val slot = preferences.value.accounts.firstOrNull { it.id == accountId } ?: return@launch
            prefsRepo.setActiveAccount(accountId)
            td.switchAccountDirectory(slot.dbDirName)
        }
    }

    fun addNewAccount() {
        viewModelScope.launch {
            val id = "acc_${System.currentTimeMillis()}"
            val num = preferences.value.accounts.size + 1
            val slot = AccountSlotUi(id = id, dbDirName = "tdlib_$id", displayName = "Аккаунт $num", phone = "")
            prefsRepo.upsertAccountSlot(slot)
            prefsRepo.setActiveAccount(id)
            td.switchAccountDirectory(slot.dbDirName)
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            val list = preferences.value.accounts
            if (list.size <= 1) return@launch
            prefsRepo.removeAccountSlot(accountId)
            val next = preferences.value.accounts.firstOrNull { it.id != accountId } ?: return@launch
            if (preferences.value.activeAccountId == accountId) {
                td.switchAccountDirectory(next.dbDirName)
            }
        }
    }
}
