package com.example.data

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.calls.TelegramCallEngine
import com.example.notifications.FluxNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class TdLibClientManager(private val context: Context) {

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal val chatsMap = ConcurrentHashMap<Long, TdApi.Chat>()
    internal val usersMap = ConcurrentHashMap<Long, TdApi.User>()
    internal val basicGroupsMap = ConcurrentHashMap<Long, TdApi.BasicGroup>()
    internal val supergroupsMap = ConcurrentHashMap<Long, TdApi.Supergroup>()
    internal val secretChatsMap = ConcurrentHashMap<Int, TdApi.SecretChat>()
    internal val filesMap = ConcurrentHashMap<Int, TdApi.File>()
    internal val activeStoriesMap = ConcurrentHashMap<Long, TdApi.ChatActiveStories>()
    internal val typingChatsMap = ConcurrentHashMap<Long, String>()
    internal val chatMessagesMap = ConcurrentHashMap<Long, MutableList<TdApi.Message>>()
    internal val translatedMessagesMap = ConcurrentHashMap<Long, String>()
    internal val groupCallsMap = ConcurrentHashMap<Int, TdApi.GroupCall>()
    internal val groupCallParticipantsMap = ConcurrentHashMap<Int, MutableList<TdApi.GroupCallParticipant>>()
    private val downloadedRequestedIds = ConcurrentHashMap.newKeySet<Int>()

    internal val callEngine = TelegramCallEngine(context)

    internal var client: Client? = null
    internal var myUserId: Long = 0L
    @Volatile
    private var activeDbDirName: String = "tdlib"
    @Volatile
    private var switchingAccountDir: String? = null

    private val _authState = MutableStateFlow<AuthUiState>(AuthUiState.Loading)
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionUiState.CONNECTING)
    val connectionState: StateFlow<ConnectionUiState> = _connectionState.asStateFlow()

    private val _chats = MutableStateFlow<List<ChatItemUi>>(emptyList())
    val chats: StateFlow<List<ChatItemUi>> = _chats.asStateFlow()

    private val _storyStatuses = MutableStateFlow<List<StoryStatusUi>>(emptyList())
    val storyStatuses: StateFlow<List<StoryStatusUi>> = _storyStatuses.asStateFlow()

    private val _currentUser = MutableStateFlow<UserProfileUi?>(null)
    val currentUser: StateFlow<UserProfileUi?> = _currentUser.asStateFlow()

    private val _chatFolders = MutableStateFlow<List<ChatFolderUi>>(emptyList())
    val chatFolders: StateFlow<List<ChatFolderUi>> = _chatFolders.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<Map<Long, List<MessageItemUi>>>(emptyMap())
    val activeChatMessages: StateFlow<Map<Long, List<MessageItemUi>>> = _activeChatMessages.asStateFlow()

    private val _activeCall = MutableStateFlow<ActiveCallUi?>(null)
    val activeCall: StateFlow<ActiveCallUi?> = _activeCall.asStateFlow()

    internal val _activeGroupCall = MutableStateFlow<GroupCallUi?>(null)
    val activeGroupCall: StateFlow<GroupCallUi?> = _activeGroupCall.asStateFlow()

    internal val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors = _errors.asSharedFlow()

    private var currentWatchedChatId: Long? = null
    private val sessionStartEpochSec: Long = System.currentTimeMillis() / 1000L
    @Volatile
    private var pendingQrAfterReset: Boolean = false

    private fun parsedApiId(): Int? =
        BuildConfig.TELEGRAM_API_ID.trim().toIntOrNull() ?: 29018966

    private fun parsedApiHash(): String? {
        val hash = BuildConfig.TELEGRAM_API_HASH.trim()
        return if (hash.isBlank() || hash.startsWith("MY_") || hash.length < 16) {
            "6c8e43ac58876589365e9609c78933ba"
        } else {
            hash
        }
    }

    fun hasValidApiCredentials(): Boolean = parsedApiId() != null && parsedApiHash() != null

    fun initialize(dbDirName: String = activeDbDirName) {
        activeDbDirName = dbDirName.ifBlank { "tdlib" }
        if (client != null) return
        if (!hasValidApiCredentials()) {
            _authState.value = AuthUiState.MissingApiCredentials
            return
        }
        try {
            Client.setLogMessageHandler(1) { _, _ -> }
            client = Client.create(
                { obj -> handleUpdate(obj) },
                { err -> err?.message?.let { _errors.tryEmit(it) } },
                { err -> err?.message?.let { _errors.tryEmit(it) } }
            )
        } catch (t: Throwable) {
            _errors.tryEmit(t.message ?: "TDLib initialization error")
        }
    }

    fun switchAccountDirectory(newDirName: String) {
        val clean = newDirName.ifBlank { "tdlib" }
        if (clean == activeDbDirName && client != null) return
        switchingAccountDir = clean
        _authState.value = AuthUiState.Loading
        val c = client
        if (c != null) {
            c.send(TdApi.Close()) { }
        } else {
            resetInMemoryState()
            initialize(clean)
        }
    }

    private fun handleUpdate(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthUpdate(obj.authorizationState)
            is TdApi.UpdateConnectionState -> handleConnectionUpdate(obj.state)
            is TdApi.UpdateUser -> {
                usersMap[obj.user.id] = obj.user
                obj.user.profilePhoto?.small?.let { updateAndDownloadFile(it) }
                if (obj.user.id == myUserId) {
                    refreshCurrentUser()
                }
                emitChatsAndStatuses()
            }
            is TdApi.UpdateUserStatus -> {
                usersMap[obj.userId]?.let { user ->
                    user.status = obj.status
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateBasicGroup -> {
                basicGroupsMap[obj.basicGroup.id] = obj.basicGroup
                emitChatsAndStatuses()
            }
            is TdApi.UpdateSupergroup -> {
                supergroupsMap[obj.supergroup.id] = obj.supergroup
                emitChatsAndStatuses()
            }
            is TdApi.UpdateNewChat -> {
                chatsMap[obj.chat.id] = obj.chat
                obj.chat.photo?.small?.let { updateAndDownloadFile(it) }
                emitChatsAndStatuses()
            }
            is TdApi.UpdateChatTitle -> {
                chatsMap[obj.chatId]?.let {
                    it.title = obj.title
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatPhoto -> {
                chatsMap[obj.chatId]?.let {
                    it.photo = obj.photo
                    obj.photo?.small?.let { f -> updateAndDownloadFile(f) }
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatLastMessage -> {
                chatsMap[obj.chatId]?.let { chat ->
                    chat.lastMessage = obj.lastMessage
                    if (obj.positions.isNotEmpty()) {
                        chat.positions = obj.positions
                    }
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatPosition -> {
                chatsMap[obj.chatId]?.let { chat ->
                    val existing = chat.positions.filterNot {
                        it.list?.constructor == obj.position.list?.constructor
                    }.toMutableList()
                    if (obj.position.order != 0L) {
                        existing.add(obj.position)
                    }
                    chat.positions = existing.toTypedArray()
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatReadInbox -> {
                chatsMap[obj.chatId]?.let { chat ->
                    chat.lastReadInboxMessageId = obj.lastReadInboxMessageId
                    chat.unreadCount = obj.unreadCount
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatReadOutbox -> {
                chatsMap[obj.chatId]?.let { chat ->
                    chat.lastReadOutboxMessageId = obj.lastReadOutboxMessageId
                    emitChatsAndStatuses()
                    if (currentWatchedChatId == obj.chatId) {
                        emitMessagesForChat(obj.chatId)
                    }
                }
            }
            is TdApi.UpdateChatIsMarkedAsUnread -> {
                chatsMap[obj.chatId]?.let {
                    it.isMarkedAsUnread = obj.isMarkedAsUnread
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatNotificationSettings -> {
                chatsMap[obj.chatId]?.let {
                    it.notificationSettings = obj.notificationSettings
                    emitChatsAndStatuses()
                }
            }
            is TdApi.UpdateChatAction -> {
                val actionText = when (obj.action) {
                    is TdApi.ChatActionTyping -> "печатает…"
                    is TdApi.ChatActionRecordingVoiceNote -> "записывает голосовое…"
                    is TdApi.ChatActionUploadingPhoto -> "отправляет фото…"
                    is TdApi.ChatActionUploadingDocument -> "отправляет файл…"
                    else -> null
                }
                if (actionText == null) {
                    typingChatsMap.remove(obj.chatId)
                } else {
                    typingChatsMap[obj.chatId] = actionText
                }
                emitChatsAndStatuses()
            }
            is TdApi.UpdateChatActiveStories -> {
                activeStoriesMap[obj.activeStories.chatId] = obj.activeStories
                emitChatsAndStatuses()
            }
            is TdApi.UpdateChatFolders -> {
                _chatFolders.value = obj.chatFolders.map { ChatFolderUi(it.id, it.name.text.text) }
            }
            is TdApi.UpdateFile -> {
                filesMap[obj.file.id] = obj.file
                if (obj.file.local?.isDownloadingCompleted == true) {
                    emitChatsAndStatuses()
                    refreshCurrentUser()
                    currentWatchedChatId?.let { emitMessagesForChat(it) }
                }
            }
            is TdApi.UpdateNewMessage -> {
                val msg = obj.message
                val list = chatMessagesMap.getOrPut(msg.chatId) { mutableListOf() }
                synchronized(list) {
                    list.removeAll { it.id == msg.id }
                    list.add(msg)
                    list.sortBy { it.id }
                }
                downloadMessageMediaThumbnail(msg)
                if (currentWatchedChatId == msg.chatId) {
                    emitMessagesForChat(msg.chatId)
                } else if (!msg.isOutgoing && msg.date.toLong() >= sessionStartEpochSec) {
                    val chat = chatsMap[msg.chatId]
                    val isMuted = (chat?.notificationSettings?.muteFor ?: 0) > 0
                    if (!isMuted) {
                        val senderName = when (val sid = msg.senderId) {
                            is TdApi.MessageSenderUser -> usersMap[sid.userId]?.let { "${it.firstName} ${it.lastName}".trim() }.orEmpty()
                            is TdApi.MessageSenderChat -> chatsMap[sid.chatId]?.title.orEmpty()
                            else -> ""
                        }
                        val isGroupOrChannel = chat?.type is TdApi.ChatTypeBasicGroup || chat?.type is TdApi.ChatTypeSupergroup
                        FluxNotificationHelper.showIncomingMessage(
                            context = context,
                            chatId = msg.chatId,
                            chatTitle = chat?.title.orEmpty().ifBlank { senderName },
                            senderName = senderName,
                            messageText = TdLibMappers.formatMessagePreview(msg.content),
                            isGroupOrChannel = isGroupOrChannel
                        )
                    }
                }
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                val msg = obj.message
                val list = chatMessagesMap.getOrPut(msg.chatId) { mutableListOf() }
                synchronized(list) {
                    list.removeAll { it.id == obj.oldMessageId || it.id == msg.id }
                    list.add(msg)
                    list.sortBy { it.id }
                }
                if (currentWatchedChatId == msg.chatId) {
                    emitMessagesForChat(msg.chatId)
                }
            }
            is TdApi.UpdateMessageSendFailed -> {
                val msg = obj.message
                val list = chatMessagesMap.getOrPut(msg.chatId) { mutableListOf() }
                synchronized(list) {
                    list.removeAll { it.id == obj.oldMessageId || it.id == msg.id }
                    list.add(msg)
                    list.sortBy { it.id }
                }
                _errors.tryEmit(obj.error?.message ?: "Message send failed")
                if (currentWatchedChatId == msg.chatId) {
                    emitMessagesForChat(msg.chatId)
                }
            }
            is TdApi.UpdateMessageContent -> {
                val list = chatMessagesMap[obj.chatId] ?: return
                synchronized(list) {
                    val idx = list.indexOfFirst { it.id == obj.messageId }
                    if (idx >= 0) {
                        list[idx].content = obj.newContent
                    }
                }
                if (currentWatchedChatId == obj.chatId) {
                    emitMessagesForChat(obj.chatId)
                }
            }
            is TdApi.UpdateMessageInteractionInfo -> {
                val list = chatMessagesMap[obj.chatId] ?: return
                synchronized(list) {
                    val idx = list.indexOfFirst { it.id == obj.messageId }
                    if (idx >= 0) {
                        list[idx].interactionInfo = obj.interactionInfo
                    }
                }
                if (currentWatchedChatId == obj.chatId) {
                    emitMessagesForChat(obj.chatId)
                }
            }
            is TdApi.UpdateDeleteMessages -> {
                if (obj.isPermanent || !obj.fromCache) {
                    val list = chatMessagesMap[obj.chatId] ?: return
                    val toDelete = obj.messageIds.toSet()
                    synchronized(list) {
                        list.removeAll { it.id in toDelete }
                    }
                    if (currentWatchedChatId == obj.chatId) {
                        emitMessagesForChat(obj.chatId)
                    }
                }
            }
            is TdApi.UpdateCall -> {
                handleCallUpdate(obj.call)
            }
            is TdApi.UpdateNewCallSignalingData -> {
                callEngine.onSignalingDataReceived(obj.callId, obj.data)
            }
            is TdApi.UpdateSecretChat -> {
                secretChatsMap[obj.secretChat.id] = obj.secretChat
                emitChatsAndStatuses()
            }
            is TdApi.UpdateChatVideoChat -> {
                chatsMap[obj.chatId]?.let { it.videoChat = obj.videoChat }
                emitChatsAndStatuses()
            }
            is TdApi.UpdateGroupCall -> {
                groupCallsMap[obj.groupCall.id] = obj.groupCall
                refreshActiveGroupCallIfMatched(obj.groupCall.id)
            }
            is TdApi.UpdateGroupCallParticipant -> {
                val plist = groupCallParticipantsMap.getOrPut(obj.groupCallId) { mutableListOf() }
                synchronized(plist) {
                    plist.removeAll { it.participantId.constructor == obj.participant.participantId.constructor && it.audioSourceId == obj.participant.audioSourceId }
                    if (obj.participant.order.isNotEmpty()) {
                        plist.add(obj.participant)
                    }
                }
                refreshActiveGroupCallIfMatched(obj.groupCallId)
            }
        }
    }

    private fun handleConnectionUpdate(state: TdApi.ConnectionState) {
        _connectionState.value = when (state) {
            is TdApi.ConnectionStateConnecting,
            is TdApi.ConnectionStateConnectingToProxy -> ConnectionUiState.CONNECTING
            is TdApi.ConnectionStateUpdating -> ConnectionUiState.UPDATING
            is TdApi.ConnectionStateReady -> ConnectionUiState.READY
            is TdApi.ConnectionStateWaitingForNetwork -> ConnectionUiState.WAITING_FOR_NETWORK
            else -> ConnectionUiState.CONNECTING
        }
    }

    private fun handleAuthUpdate(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> sendTdlibParameters()
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                if (pendingQrAfterReset) {
                    pendingQrAfterReset = false
                    scope.launch { requestQrCodeAuthentication() }
                } else {
                    _authState.value = AuthUiState.WaitPhoneNumber
                }
            }
            is TdApi.AuthorizationStateWaitCode -> {
                val (typeDesc, codeLen, isTelegramApp) = describeCodeType(state.codeInfo.type)
                val nextDesc = state.codeInfo.nextType?.let { describeCodeType(it).first }
                val fragUrl = (state.codeInfo.type as? TdApi.AuthenticationCodeTypeFragment)?.url
                val missedPrefix = (state.codeInfo.type as? TdApi.AuthenticationCodeTypeMissedCall)?.phoneNumberPrefix
                _authState.value = AuthUiState.WaitCode(
                    phoneNumber = state.codeInfo.phoneNumber,
                    deliveryType = typeDesc,
                    nextDeliveryType = nextDesc,
                    isInAppTelegramCode = isTelegramApp,
                    codeLength = codeLen,
                    timeoutSeconds = state.codeInfo.timeout,
                    fragmentUrl = fragUrl,
                    missedCallPrefix = missedPrefix
                )
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                _authState.value = AuthUiState.WaitQrConfirmation(link = state.link)
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = AuthUiState.WaitPassword(
                    passwordHint = state.passwordHint,
                    hasRecoveryEmail = state.hasRecoveryEmailAddress,
                    recoveryEmailPattern = state.recoveryEmailAddressPattern
                )
            }
            is TdApi.AuthorizationStateWaitRegistration -> {
                _authState.value = AuthUiState.WaitRegistration
            }
            is TdApi.AuthorizationStateReady -> {
                _authState.value = AuthUiState.Ready
                onAuthorizedReady()
            }
            is TdApi.AuthorizationStateLoggingOut,
            is TdApi.AuthorizationStateClosing -> {
                _authState.value = AuthUiState.Loading
            }
            is TdApi.AuthorizationStateClosed -> {
                resetInMemoryState()
                client = null
                val nextDir = switchingAccountDir ?: activeDbDirName
                switchingAccountDir = null
                initialize(nextDir)
            }
        }
    }

    private fun resetInMemoryState() {
        callEngine.stopSession()
        chatsMap.clear()
        usersMap.clear()
        basicGroupsMap.clear()
        supergroupsMap.clear()
        secretChatsMap.clear()
        filesMap.clear()
        activeStoriesMap.clear()
        typingChatsMap.clear()
        chatMessagesMap.clear()
        translatedMessagesMap.clear()
        groupCallsMap.clear()
        groupCallParticipantsMap.clear()
        downloadedRequestedIds.clear()
        myUserId = 0L
        _chats.value = emptyList()
        _storyStatuses.value = emptyList()
        _currentUser.value = null
        _chatFolders.value = emptyList()
        _activeChatMessages.value = emptyMap()
        _activeCall.value = null
        _activeGroupCall.value = null
    }

    private fun sendTdlibParameters() {
        val apiId = parsedApiId() ?: return
        val apiHash = parsedApiHash() ?: return
        val tdRoot = File(context.filesDir, activeDbDirName).apply { mkdirs() }
        val dbDir = File(tdRoot, "db").apply { mkdirs() }
        val filesDir = File(tdRoot, "files").apply { mkdirs() }

        val req = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = dbDir.absolutePath
            filesDirectory = filesDir.absolutePath
            databaseEncryptionKey = ByteArray(0)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = true
            this.apiId = apiId
            this.apiHash = apiHash
            systemLanguageCode = Locale.getDefault().language.ifBlank { "ru" }
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }
            systemVersion = (Build.VERSION.RELEASE ?: "Android").ifBlank { "Android" }
            applicationVersion = "1.0"
        }
        scope.launch {
            sendRequest(req).onFailure { _errors.tryEmit(it.message ?: "SetTdlibParameters failed") }
        }
    }

    private fun onAuthorizedReady() {
        scope.launch {
            sendRequest(TdApi.GetMe()).onSuccess { user ->
                myUserId = user.id
                usersMap[user.id] = user
                user.profilePhoto?.small?.let { updateAndDownloadFile(it) }
                refreshCurrentUser()
            }
            loadMoreChats(50)
            sendRequest(TdApi.LoadActiveStories(TdApi.StoryListMain()))
            sendRequest(TdApi.GetContacts())
            emitChatsAndStatuses()
        }
    }

    private fun refreshCurrentUser() {
        val me = usersMap[myUserId] ?: return
        scope.launch {
            val fullInfo = sendRequest(TdApi.GetUserFullInfo(myUserId)).getOrNull()
            val bioText = fullInfo?.bio?.text.orEmpty()
            val bd = fullInfo?.birthdate?.let { BirthdateUi(it.day, it.month, it.year) }
            val avatarPath = resolveFilePath(me.profilePhoto?.small)
            _currentUser.value = UserProfileUi(
                id = me.id,
                firstName = me.firstName,
                lastName = me.lastName,
                phoneNumber = if (me.phoneNumber.startsWith("+")) me.phoneNumber else "+${me.phoneNumber}",
                username = TdLibMappers.getUserHandle(me),
                bio = bioText,
                avatarLocalPath = avatarPath,
                birthdate = bd
            )
        }
    }

    internal fun updateAndDownloadFile(file: TdApi.File?) {
        if (file == null) return
        filesMap[file.id] = file
        if (file.local?.isDownloadingCompleted == false &&
            file.local?.canBeDownloaded == true &&
            downloadedRequestedIds.add(file.id)
        ) {
            client?.send(TdApi.DownloadFile(file.id, 4, 0, 0, false)) { }
        }
    }

    internal fun resolveFilePath(file: TdApi.File?): String? {
        if (file == null) return null
        val latest = filesMap[file.id] ?: file
        val path = TdLibMappers.extractLocalFilePath(latest)
        if (path == null) {
            updateAndDownloadFile(latest)
        }
        return path
    }

    private fun downloadMessageMediaThumbnail(msg: TdApi.Message) {
        when (val c = msg.content) {
            is TdApi.MessagePhoto -> c.photo.sizes.lastOrNull()?.photo?.let { updateAndDownloadFile(it) }
            is TdApi.MessageVideo -> c.video.thumbnail?.file?.let { updateAndDownloadFile(it) }
            is TdApi.MessageVideoNote -> {
                c.videoNote.thumbnail?.file?.let { updateAndDownloadFile(it) }
                updateAndDownloadFile(c.videoNote.video)
            }
            is TdApi.MessageAnimation -> {
                c.animation.thumbnail?.file?.let { updateAndDownloadFile(it) }
                updateAndDownloadFile(c.animation.animation)
            }
            is TdApi.MessageSticker -> {
                c.sticker.thumbnail?.file?.let { updateAndDownloadFile(it) }
                updateAndDownloadFile(c.sticker.sticker)
            }
            is TdApi.MessageGift -> c.gift.sticker.thumbnail?.file?.let { updateAndDownloadFile(it) }
            is TdApi.MessageUpgradedGift -> c.gift.model.sticker.thumbnail?.file?.let { updateAndDownloadFile(it) }
            else -> Unit
        }
    }

    private fun emitChatsAndStatuses() {
        val chatItems = chatsMap.values.mapNotNull { chat ->
            val mainPos = chat.positions.firstOrNull { it.list is TdApi.ChatListMain }
            val folderIds = chat.positions.mapNotNull { pos ->
                (pos.list as? TdApi.ChatListFolder)?.takeIf { pos.order != 0L }?.chatFolderId
            }.toSet()
            val order = mainPos?.order ?: if (folderIds.isNotEmpty()) 1L else return@mapNotNull null
            if (order == 0L && folderIds.isEmpty()) return@mapNotNull null

            val chatType = chat.type
            var peerUserId: Long? = null
            var isOnline = false
            var memberCount = 0
            var isForum = false
            var secretChatId: Int? = null
            val kind = when (chatType) {
                is TdApi.ChatTypePrivate -> {
                    peerUserId = chatType.userId
                    val u = usersMap[chatType.userId]
                    isOnline = u?.status is TdApi.UserStatusOnline
                    when {
                        chatType.userId == myUserId -> ChatKind.SAVED_MESSAGES
                        u?.type is TdApi.UserTypeBot -> ChatKind.BOT
                        else -> ChatKind.PRIVATE
                    }
                }
                is TdApi.ChatTypeSecret -> {
                    peerUserId = chatType.userId
                    secretChatId = chatType.secretChatId
                    isOnline = usersMap[chatType.userId]?.status is TdApi.UserStatusOnline
                    ChatKind.SECRET
                }
                is TdApi.ChatTypeBasicGroup -> {
                    memberCount = basicGroupsMap[chatType.basicGroupId]?.memberCount ?: 0
                    ChatKind.GROUP
                }
                is TdApi.ChatTypeSupergroup -> {
                    val sg = supergroupsMap[chatType.supergroupId]
                    memberCount = sg?.memberCount ?: 0
                    isForum = sg?.isForum == true
                    if (sg?.isChannel == true) ChatKind.CHANNEL else ChatKind.SUPERGROUP
                }
                else -> ChatKind.PRIVATE
            }

            val lastMsg = chat.lastMessage
            val isOutgoing = lastMsg?.isOutgoing == true
            val isReadByPeer = if (lastMsg != null && isOutgoing) {
                lastMsg.id <= chat.lastReadOutboxMessageId
            } else {
                false
            }
            val preview = if (lastMsg != null) {
                val base = TdLibMappers.formatMessagePreview(lastMsg.content)
                if (isOutgoing) "Вы: $base" else base
            } else {
                ""
            }

            ChatItemUi(
                id = chat.id,
                title = chat.title.ifBlank { "Telegram" },
                kind = kind,
                avatarLocalPath = resolveFilePath(chat.photo?.small),
                lastMessagePreview = preview,
                lastMessageTimestamp = lastMsg?.date ?: 0,
                unreadCount = chat.unreadCount,
                isMarkedAsUnread = chat.isMarkedAsUnread,
                isMuted = chat.notificationSettings.muteFor > 0,
                isPinned = mainPos?.isPinned == true,
                isOutgoingLast = isOutgoing,
                isLastReadByPeer = isReadByPeer,
                order = order,
                peerUserId = peerUserId,
                isOnline = isOnline,
                typingText = typingChatsMap[chat.id],
                memberCount = memberCount,
                folderIds = folderIds,
                isForum = isForum,
                secretChatId = secretChatId
            )
        }.sortedByDescending { it.order }

        _chats.value = chatItems

        // Build real Statuses row from active Telegram Stories + online contacts
        val storyItems = mutableListOf<StoryStatusUi>()
        val addedChatIds = mutableSetOf<Long>()

        activeStoriesMap.values
            .sortedByDescending { it.order }
            .forEach { active ->
                val chat = chatsMap[active.chatId]
                val latest = active.stories.lastOrNull()
                if (chat != null && latest != null) {
                    addedChatIds.add(chat.id)
                    storyItems.add(
                        StoryStatusUi(
                            chatId = chat.id,
                            title = chat.title,
                            avatarLocalPath = resolveFilePath(chat.photo?.small),
                            hasUnreadStory = latest.storyId > active.maxReadStoryId,
                            latestStoryId = latest.storyId,
                            isOnlineStatus = false
                        )
                    )
                }
            }

        chatItems.filter { it.isOnline && it.id !in addedChatIds && it.kind == ChatKind.PRIVATE }
            .take(12)
            .forEach { onlineChat ->
                addedChatIds.add(onlineChat.id)
                storyItems.add(
                    StoryStatusUi(
                        chatId = onlineChat.id,
                        title = onlineChat.title,
                        avatarLocalPath = onlineChat.avatarLocalPath,
                        hasUnreadStory = false,
                        latestStoryId = null,
                        isOnlineStatus = true
                    )
                )
            }

        _storyStatuses.value = storyItems
    }

    internal fun emitMessagesForChat(chatId: Long) {
        val chat = chatsMap[chatId]
        val raw = chatMessagesMap[chatId]?.let { synchronized(it) { it.toList() } }.orEmpty()
        val msgById = raw.associateBy { it.id }
        val uiList = raw.map { msg -> mapMessageToUi(msg, chat, msgById) }
        _activeChatMessages.value = _activeChatMessages.value + (chatId to uiList)
    }

    internal fun mapMessageToUi(
        msg: TdApi.Message,
        chat: TdApi.Chat?,
        msgById: Map<Long, TdApi.Message>
    ): MessageItemUi {
        val senderUserId = (msg.senderId as? TdApi.MessageSenderUser)?.userId
        val senderName = when (val s = msg.senderId) {
            is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[s.userId])
            is TdApi.MessageSenderChat -> chatsMap[s.chatId]?.title ?: "Chat"
            else -> "Telegram"
        }
        val senderAvatar = when (val s = msg.senderId) {
            is TdApi.MessageSenderUser -> resolveFilePath(usersMap[s.userId]?.profilePhoto?.small)
            is TdApi.MessageSenderChat -> resolveFilePath(chatsMap[s.chatId]?.photo?.small)
            else -> null
        }

        val forwardedFrom = when (val origin = msg.forwardInfo?.origin) {
            is TdApi.MessageOriginUser -> TdLibMappers.getUserFullName(usersMap[origin.senderUserId])
            is TdApi.MessageOriginChat -> chatsMap[origin.senderChatId]?.title ?: "Chat"
            is TdApi.MessageOriginChannel -> chatsMap[origin.chatId]?.title ?: "Channel"
            is TdApi.MessageOriginHiddenUser -> origin.senderName
            else -> null
        }

        val replyPreview = (msg.replyTo as? TdApi.MessageReplyToMessage)?.let { reply ->
            val target = msgById[reply.messageId]
            val rSender = when (val rs = target?.senderId) {
                is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[rs.userId])
                is TdApi.MessageSenderChat -> chatsMap[rs.chatId]?.title ?: "Chat"
                else -> ""
            }
            val rText = target?.let { TdLibMappers.formatMessagePreview(it.content) } ?: "Сообщение"
            MessageReplyPreview(
                messageId = reply.messageId,
                senderName = rSender,
                snippet = rText
            )
        }

        val media: MessageMediaUi = when (val content = msg.content) {
            is TdApi.MessagePhoto -> {
                val best = content.photo.sizes.lastOrNull()
                if (best != null) {
                    MessageMediaUi.Photo(
                        fileId = best.photo.id,
                        localPath = resolveFilePath(best.photo),
                        width = best.width,
                        height = best.height,
                        hasSpoiler = content.hasSpoiler
                    )
                } else MessageMediaUi.None
            }
            is TdApi.MessageVideo -> MessageMediaUi.Video(
                fileId = content.video.video.id,
                localPath = resolveFilePath(content.video.video),
                thumbnailPath = resolveFilePath(content.video.thumbnail?.file),
                durationSec = content.video.duration,
                width = content.video.width,
                height = content.video.height,
                hasSpoiler = content.hasSpoiler
            )
            is TdApi.MessageVideoNote -> MessageMediaUi.VideoNote(
                fileId = content.videoNote.video.id,
                localPath = resolveFilePath(content.videoNote.video),
                thumbnailPath = resolveFilePath(content.videoNote.thumbnail?.file),
                durationSec = content.videoNote.duration,
                length = content.videoNote.length,
                isViewed = content.isViewed
            )
            is TdApi.MessageAnimation -> MessageMediaUi.Animation(
                fileId = content.animation.animation.id,
                localPath = resolveFilePath(content.animation.animation),
                thumbnailPath = resolveFilePath(content.animation.thumbnail?.file),
                width = content.animation.width,
                height = content.animation.height,
                durationSec = content.animation.duration,
                mimeType = content.animation.mimeType,
                hasSpoiler = content.hasSpoiler
            )
            is TdApi.MessageAudio -> MessageMediaUi.Audio(
                fileId = content.audio.audio.id,
                localPath = resolveFilePath(content.audio.audio),
                title = content.audio.title.ifBlank { content.audio.fileName },
                performer = content.audio.performer,
                durationSec = content.audio.duration,
                fileName = content.audio.fileName
            )
            is TdApi.MessageVoiceNote -> MessageMediaUi.VoiceNote(
                fileId = content.voiceNote.voice.id,
                localPath = resolveFilePath(content.voiceNote.voice),
                durationSec = content.voiceNote.duration
            )
            is TdApi.MessageDocument -> MessageMediaUi.Document(
                fileId = content.document.document.id,
                localPath = resolveFilePath(content.document.document),
                fileName = content.document.fileName,
                sizeBytes = content.document.document.size
            )
            is TdApi.MessageLocation -> MessageMediaUi.Location(
                latitude = content.location.latitude,
                longitude = content.location.longitude,
                livePeriod = content.livePeriod,
                expiresIn = content.expiresIn
            )
            is TdApi.MessageContact -> MessageMediaUi.Contact(
                firstName = content.contact.firstName,
                lastName = content.contact.lastName,
                phoneNumber = content.contact.phoneNumber,
                userId = content.contact.userId
            )
            is TdApi.MessageSticker -> {
                val fmt = when (content.sticker.format) {
                    is TdApi.StickerFormatTgs -> StickerFormatKind.TGS
                    is TdApi.StickerFormatWebm -> StickerFormatKind.WEBM
                    else -> StickerFormatKind.WEBP
                }
                MessageMediaUi.Sticker(
                    fileId = content.sticker.sticker.id,
                    localPath = resolveFilePath(content.sticker.sticker)
                        ?: resolveFilePath(content.sticker.thumbnail?.file),
                    emoji = content.sticker.emoji,
                    format = fmt
                )
            }
            is TdApi.MessageGift -> {
                val thumbFile = content.gift.sticker.thumbnail?.file ?: content.gift.sticker.sticker
                val giftSender = when (val gs = content.senderId) {
                    is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[gs.userId])
                    is TdApi.MessageSenderChat -> chatsMap[gs.chatId]?.title ?: ""
                    else -> ""
                }
                MessageMediaUi.Gift(
                    receivedGiftId = content.receivedGiftId,
                    title = "Telegram Gift",
                    emoji = content.gift.sticker.emoji.ifBlank { "🎁" },
                    starCount = content.gift.starCount,
                    sellStarCount = content.sellStarCount,
                    senderName = giftSender,
                    caption = content.text?.text.orEmpty(),
                    isSaved = content.isSaved,
                    isUpgraded = content.wasUpgraded,
                    giftNumber = 0,
                    backdropCenterColor = null,
                    backdropEdgeColor = null,
                    stickerFileId = thumbFile.id,
                    stickerPath = resolveFilePath(thumbFile)
                )
            }
            is TdApi.MessageUpgradedGift -> {
                val thumbFile = content.gift.model.sticker.thumbnail?.file ?: content.gift.model.sticker.sticker
                val giftSender = when (val gs = content.senderId) {
                    is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[gs.userId])
                    is TdApi.MessageSenderChat -> chatsMap[gs.chatId]?.title ?: ""
                    else -> ""
                }
                MessageMediaUi.Gift(
                    receivedGiftId = content.receivedGiftId,
                    title = content.gift.title,
                    emoji = content.gift.model.sticker.emoji.ifBlank { "✨" },
                    starCount = 0L,
                    sellStarCount = 0L,
                    senderName = giftSender,
                    caption = content.gift.model.name,
                    isSaved = content.isSaved,
                    isUpgraded = true,
                    giftNumber = content.gift.number,
                    backdropCenterColor = content.gift.backdrop.colors.centerColor,
                    backdropEdgeColor = content.gift.backdrop.colors.edgeColor,
                    stickerFileId = thumbFile.id,
                    stickerPath = resolveFilePath(thumbFile)
                )
            }
            is TdApi.MessagePoll -> {
                val allowMultiple = (content.poll.type as? TdApi.PollTypeRegular)?.allowMultipleAnswers == true
                MessageMediaUi.Poll(
                    pollId = content.poll.id,
                    question = content.poll.question.text,
                    options = content.poll.options.mapIndexed { idx, opt ->
                        PollOptionUi(
                            id = idx,
                            text = opt.text.text,
                            voterCount = opt.voterCount,
                            votePercentage = opt.votePercentage,
                            isChosen = opt.isChosen
                        )
                    },
                    totalVoterCount = content.poll.totalVoterCount,
                    isAnonymous = content.poll.isAnonymous,
                    allowMultipleAnswers = allowMultiple,
                    isClosed = content.poll.isClosed
                )
            }
            else -> MessageMediaUi.None
        }

        val formattedText: TdApi.FormattedText? = when (val c = msg.content) {
            is TdApi.MessageText -> c.text
            is TdApi.MessagePhoto -> c.caption
            is TdApi.MessageVideo -> c.caption
            is TdApi.MessageDocument -> c.caption
            is TdApi.MessageAnimation -> c.caption
            is TdApi.MessageAudio -> c.caption
            else -> null
        }

        val entities = formattedText?.entities?.mapNotNull { e ->
            val kind = when (e.type) {
                is TdApi.TextEntityTypeBold -> TextEntityKind.BOLD
                is TdApi.TextEntityTypeItalic -> TextEntityKind.ITALIC
                is TdApi.TextEntityTypeStrikethrough -> TextEntityKind.STRIKETHROUGH
                is TdApi.TextEntityTypeUnderline -> TextEntityKind.UNDERLINE
                is TdApi.TextEntityTypeCode, is TdApi.TextEntityTypePre, is TdApi.TextEntityTypePreCode -> TextEntityKind.CODE
                is TdApi.TextEntityTypeSpoiler -> TextEntityKind.SPOILER
                is TdApi.TextEntityTypeTextUrl, is TdApi.TextEntityTypeUrl -> TextEntityKind.URL
                else -> null
            } ?: return@mapNotNull null
            val url = (e.type as? TdApi.TextEntityTypeTextUrl)?.url.orEmpty()
            TextEntityUi(offset = e.offset, length = e.length, kind = kind, url = url)
        }.orEmpty()

        val inlineButtons = (msg.replyMarkup as? TdApi.ReplyMarkupInlineKeyboard)?.rows?.map { row ->
            row.mapNotNull { btn ->
                when (val t = btn.type) {
                    is TdApi.InlineKeyboardButtonTypeCallback -> InlineButtonUi(
                        text = btn.text,
                        kind = InlineButtonTypeKind.CALLBACK,
                        callbackData = t.data
                    )
                    is TdApi.InlineKeyboardButtonTypeUrl -> InlineButtonUi(
                        text = btn.text,
                        kind = InlineButtonTypeKind.URL,
                        url = t.url
                    )
                    is TdApi.InlineKeyboardButtonTypeWebApp -> InlineButtonUi(
                        text = btn.text,
                        kind = InlineButtonTypeKind.WEB_APP,
                        url = t.url,
                        botUserId = senderUserId ?: msg.viaBotUserId
                    )
                    else -> null
                }
            }
        }?.filter { it.isNotEmpty() }.orEmpty()

        val reactions = msg.interactionInfo?.reactions?.reactions?.mapNotNull { r ->
            val emoji = (r.type as? TdApi.ReactionTypeEmoji)?.emoji ?: return@mapNotNull null
            MessageReactionUi(emoji = emoji, count = r.totalCount, isChosen = r.isChosen)
        }.orEmpty()

        val replyCount = msg.interactionInfo?.replyInfo?.replyCount ?: 0
        val schedDate = (msg.schedulingState as? TdApi.MessageSchedulingStateSendAtDate)?.sendDate ?: 0

        return MessageItemUi(
            id = msg.id,
            chatId = msg.chatId,
            senderName = senderName,
            senderUserId = senderUserId,
            senderAvatarPath = senderAvatar,
            isOutgoing = msg.isOutgoing,
            text = TdLibMappers.extractMessageText(msg.content),
            timestamp = msg.date,
            isEdited = msg.editDate > 0,
            isRead = msg.isOutgoing && msg.id <= (chat?.lastReadOutboxMessageId ?: 0L),
            isSending = msg.sendingState is TdApi.MessageSendingStatePending,
            isFailed = msg.sendingState is TdApi.MessageSendingStateFailed,
            isPinned = msg.isPinned,
            views = msg.interactionInfo?.viewCount ?: 0,
            forwardedFrom = forwardedFrom,
            replyTo = replyPreview,
            media = media,
            reactions = reactions,
            entities = entities,
            inlineButtons = inlineButtons,
            replyCount = replyCount,
            canGetThread = msg.isChannelPost && replyCount >= 0 && chat?.type is TdApi.ChatTypeSupergroup,
            isScheduled = msg.schedulingState != null,
            scheduledDate = schedDate,
            translatedText = translatedMessagesMap[msg.id]
        )
    }

    internal suspend fun <T : TdApi.Object> sendRequest(function: TdApi.Function<T>): Result<T> {
        val activeClient = client ?: return Result.failure(IllegalStateException("TDLib not initialized"))
        return suspendCancellableCoroutine { cont ->
            activeClient.send(function) { result ->
                if (!cont.isActive) return@send
                if (result is TdApi.Error) {
                    val errText = if (result.code != 0) "${result.code}: ${result.message}" else result.message
                    cont.resume(Result.failure(Exception(errText)))
                } else {
                    @Suppress("UNCHECKED_CAST")
                    cont.resume(Result.success(result as T))
                }
            }
        }
    }

    private fun describeCodeType(type: TdApi.AuthenticationCodeType?): Triple<String, Int, Boolean> {
        return when (type) {
            is TdApi.AuthenticationCodeTypeTelegramMessage -> Triple("Telegram (чат «Telegram»)", type.length, true)
            is TdApi.AuthenticationCodeTypeSms -> Triple("SMS", type.length, false)
            is TdApi.AuthenticationCodeTypeCall -> Triple("Звонок", type.length, false)
            is TdApi.AuthenticationCodeTypeFlashCall -> Triple("Flash Call", 5, false)
            is TdApi.AuthenticationCodeTypeMissedCall -> Triple("Пропущенный вызов", type.length, false)
            is TdApi.AuthenticationCodeTypeFragment -> Triple("Fragment", type.length, false)
            is TdApi.AuthenticationCodeTypeFirebaseAndroid -> Triple("Firebase SMS", type.length, false)
            is TdApi.AuthenticationCodeTypeSmsWord -> Triple("SMS-слово", 0, false)
            is TdApi.AuthenticationCodeTypeSmsPhrase -> Triple("SMS-фраза", 0, false)
            else -> Triple("Telegram / SMS", 5, false)
        }
    }

    // --- Auth actions ---
    suspend fun sendPhoneNumber(phone: String): Result<TdApi.Ok> {
        val settings = TdApi.PhoneNumberAuthenticationSettings().apply {
            allowFlashCall = false
            allowMissedCall = false
            isCurrentPhoneNumber = false
            hasUnknownPhoneNumber = false
            allowSmsRetrieverApi = false
            firebaseAuthenticationSettings = null
            authenticationTokens = emptyArray()
        }
        return sendRequest(TdApi.SetAuthenticationPhoneNumber(phone, settings))
    }

    suspend fun requestQrCodeAuthentication(): Result<TdApi.Ok> {
        val current = _authState.value
        return when (current) {
            is AuthUiState.WaitPhoneNumber,
            is AuthUiState.WaitQrConfirmation -> {
                sendRequest(TdApi.RequestQrCodeAuthentication(longArrayOf()))
            }
            is AuthUiState.Loading -> {
                pendingQrAfterReset = true
                Result.success(TdApi.Ok())
            }
            else -> {
                pendingQrAfterReset = true
                sendRequest(TdApi.Close())
            }
        }
    }

    suspend fun resetToPhoneAuth(): Result<TdApi.Ok> {
        pendingQrAfterReset = false
        val current = _authState.value
        return if (current is AuthUiState.WaitPhoneNumber) {
            Result.success(TdApi.Ok())
        } else {
            // Destroy wipes incomplete QR/code session DB so TDLib restarts cleanly on WaitPhoneNumber
            sendRequest(TdApi.Destroy())
        }
    }

    suspend fun checkAuthCode(code: String): Result<TdApi.Ok> =
        sendRequest(TdApi.CheckAuthenticationCode(code.trim()))

    suspend fun resendAuthCode(): Result<TdApi.Ok> =
        sendRequest(TdApi.ResendAuthenticationCode(TdApi.ResendCodeReasonUserRequest()))

    suspend fun checkAuthPassword(password: String): Result<TdApi.Ok> =
        sendRequest(TdApi.CheckAuthenticationPassword(password))

    suspend fun registerUser(firstName: String, lastName: String): Result<TdApi.Ok> =
        sendRequest(TdApi.RegisterUser(firstName.trim(), lastName.trim(), false))

    suspend fun logOut(): Result<TdApi.Ok> = sendRequest(TdApi.LogOut())

    // --- Chats & Search ---
    suspend fun loadMoreChats(limit: Int = 50) {
        sendRequest(TdApi.LoadChats(TdApi.ChatListMain(), limit))
    }

    suspend fun searchChatsAndGlobal(query: String): List<ChatItemUi> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return _chats.value
        val localRes = sendRequest(TdApi.SearchChats(trimmed, 30)).getOrNull()
        val publicRes = sendRequest(TdApi.SearchPublicChats(trimmed)).getOrNull()
        val ids = (localRes?.chatIds?.toList().orEmpty() + publicRes?.chatIds?.toList().orEmpty()).distinct()
        val existingById = _chats.value.associateBy { it.id }
        val result = mutableListOf<ChatItemUi>()
        for (id in ids) {
            val cached = existingById[id]
            if (cached != null) {
                result.add(cached)
            } else {
                val c = chatsMap[id] ?: sendRequest(TdApi.GetChat(id)).getOrNull()?.also { chatsMap[it.id] = it }
                if (c != null) {
                    val kind = when (c.type) {
                        is TdApi.ChatTypeSupergroup -> {
                            val sg = supergroupsMap[(c.type as TdApi.ChatTypeSupergroup).supergroupId]
                            if (sg?.isChannel == true) ChatKind.CHANNEL else ChatKind.SUPERGROUP
                        }
                        is TdApi.ChatTypeBasicGroup -> ChatKind.GROUP
                        else -> ChatKind.PRIVATE
                    }
                    result.add(
                        ChatItemUi(
                            id = c.id,
                            title = c.title,
                            kind = kind,
                            avatarLocalPath = resolveFilePath(c.photo?.small),
                            lastMessagePreview = c.lastMessage?.let { TdLibMappers.formatMessagePreview(it.content) }.orEmpty(),
                            lastMessageTimestamp = c.lastMessage?.date ?: 0,
                            unreadCount = c.unreadCount,
                            isMarkedAsUnread = c.isMarkedAsUnread,
                            isMuted = c.notificationSettings.muteFor > 0,
                            isPinned = false,
                            isOutgoingLast = false,
                            isLastReadByPeer = false,
                            order = 0L,
                            peerUserId = (c.type as? TdApi.ChatTypePrivate)?.userId,
                            isOnline = false
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun getContactsList(): List<UserProfileUi> {
        val usersRes = sendRequest(TdApi.GetContacts()).getOrNull() ?: return emptyList()
        val list = mutableListOf<UserProfileUi>()
        for (uid in usersRes.userIds) {
            val u = usersMap[uid] ?: sendRequest(TdApi.GetUser(uid)).getOrNull()?.also { usersMap[it.id] = it }
            if (u != null) {
                list.add(
                    UserProfileUi(
                        id = u.id,
                        firstName = u.firstName,
                        lastName = u.lastName,
                        phoneNumber = u.phoneNumber,
                        username = TdLibMappers.getUserHandle(u),
                        bio = "",
                        avatarLocalPath = resolveFilePath(u.profilePhoto?.small)
                    )
                )
            }
        }
        return list
    }

    suspend fun openPrivateChat(userId: Long): Result<Long> {
        return sendRequest(TdApi.CreatePrivateChat(userId, false)).map { chat ->
            chatsMap[chat.id] = chat
            emitChatsAndStatuses()
            chat.id
        }
    }

    suspend fun openSavedMessages(): Result<Long> {
        if (myUserId == 0L) {
            val me = sendRequest(TdApi.GetMe()).getOrNull()
            if (me != null) myUserId = me.id
        }
        return openPrivateChat(myUserId)
    }

    suspend fun createNewGroup(title: String, userIds: List<Long>): Result<Long> {
        return sendRequest(TdApi.CreateNewBasicGroupChat(userIds.toLongArray(), title, 0)).map {
            it.chatId
        }
    }

    suspend fun createNewChannel(title: String, description: String): Result<Long> {
        return sendRequest(
            TdApi.CreateNewSupergroupChat(title, false, true, description, null, 0, false)
        ).map { chat ->
            chatsMap[chat.id] = chat
            emitChatsAndStatuses()
            chat.id
        }
    }

    suspend fun toggleChatPinned(chatId: Long, pinned: Boolean) {
        sendRequest(TdApi.ToggleChatIsPinned(TdApi.ChatListMain(), chatId, pinned))
    }

    suspend fun toggleChatMuted(chatId: Long, mute: Boolean) {
        val chat = chatsMap[chatId] ?: return
        val settings = chat.notificationSettings
        settings.useDefaultMuteFor = false
        settings.muteFor = if (mute) Int.MAX_VALUE else 0
        sendRequest(TdApi.SetChatNotificationSettings(chatId, settings))
    }

    suspend fun markChatRead(chatId: Long) {
        val chat = chatsMap[chatId] ?: return
        val lastId = chat.lastMessage?.id ?: 0L
        if (lastId > 0L) {
            sendRequest(TdApi.ViewMessages(chatId, longArrayOf(lastId), null, true))
        }
        sendRequest(TdApi.ToggleChatIsMarkedAsUnread(chatId, false))
    }

    suspend fun leaveOrDeleteChat(chatId: Long) {
        val chat = chatsMap[chatId] ?: return
        when (chat.type) {
            is TdApi.ChatTypePrivate -> sendRequest(TdApi.DeleteChatHistory(chatId, true, false))
            else -> sendRequest(TdApi.LeaveChat(chatId))
        }
    }

    // --- Messages ---
    fun watchChat(chatId: Long?) {
        currentWatchedChatId = chatId
        if (chatId != null) {
            FluxNotificationHelper.cancelChatNotification(context, chatId)
            emitMessagesForChat(chatId)
            scope.launch {
                sendRequest(TdApi.OpenChat(chatId))
                loadChatHistory(chatId, 0L, 40)
            }
        }
    }

    fun closeChatWatch(chatId: Long) {
        if (currentWatchedChatId == chatId) {
            currentWatchedChatId = null
        }
        scope.launch { sendRequest(TdApi.CloseChat(chatId)) }
    }

    suspend fun loadChatHistory(chatId: Long, fromMessageId: Long = 0L, limit: Int = 40) {
        sendRequest(TdApi.GetChatHistory(chatId, fromMessageId, 0, limit, false)).onSuccess { msgs ->
            if (msgs.messages.isNotEmpty()) {
                val list = chatMessagesMap.getOrPut(chatId) { mutableListOf() }
                synchronized(list) {
                    val existingIds = list.map { it.id }.toMutableSet()
                    msgs.messages.forEach { m ->
                        if (existingIds.add(m.id)) {
                            list.add(m)
                        }
                        downloadMessageMediaThumbnail(m)
                    }
                    list.sortBy { it.id }
                }
                emitMessagesForChat(chatId)
            }
        }
    }

    fun markMessagesVisible(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        scope.launch {
            sendRequest(TdApi.ViewMessages(chatId, messageIds.toLongArray(), null, true))
        }
    }

    fun sendTyping(chatId: Long) {
        scope.launch {
            sendRequest(TdApi.SendChatAction(chatId, null, null, TdApi.ChatActionTyping()))
        }
    }

    suspend fun sendTextMessage(chatId: Long, text: String, replyToMessageId: Long? = null): Result<TdApi.Message> {
        val formatted = TdApi.FormattedText(text, emptyArray())
        val content = TdApi.InputMessageText(formatted, null, true)
        val reply = replyToMessageId?.let { TdApi.InputMessageReplyToMessage(it, null, 0) }
        return sendRequest(TdApi.SendMessage(chatId, null, reply, TdApi.MessageSendOptions(), null, content))
    }

    suspend fun sendPhotoMessage(chatId: Long, filePath: String, caption: String = ""): Result<TdApi.Message> {
        val content = TdApi.InputMessagePhoto().apply {
            photo = TdApi.InputFileLocal(filePath)
            this.caption = TdApi.FormattedText(caption, emptyArray())
        }
        return sendRequest(TdApi.SendMessage(chatId, null, null, TdApi.MessageSendOptions(), null, content))
    }

    suspend fun sendDocumentMessage(chatId: Long, filePath: String, caption: String = ""): Result<TdApi.Message> {
        val content = TdApi.InputMessageDocument().apply {
            document = TdApi.InputFileLocal(filePath)
            this.caption = TdApi.FormattedText(caption, emptyArray())
        }
        return sendRequest(TdApi.SendMessage(chatId, null, null, TdApi.MessageSendOptions(), null, content))
    }

    suspend fun sendVoiceMessage(chatId: Long, filePath: String, durationSec: Int): Result<TdApi.Message> {
        val content = TdApi.InputMessageVoiceNote().apply {
            voiceNote = TdApi.InputFileLocal(filePath)
            duration = durationSec.coerceAtLeast(1)
            waveform = ByteArray(0)
        }
        return sendRequest(TdApi.SendMessage(chatId, null, null, TdApi.MessageSendOptions(), null, content))
    }

    suspend fun editMessageText(chatId: Long, messageId: Long, newText: String): Result<TdApi.Message> {
        val content = TdApi.InputMessageText(TdApi.FormattedText(newText, emptyArray()), null, false)
        return sendRequest(TdApi.EditMessageText(chatId, messageId, null, content))
    }

    suspend fun deleteMessages(chatId: Long, messageIds: List<Long>, revokeForAll: Boolean) {
        sendRequest(TdApi.DeleteMessages(chatId, messageIds.toLongArray(), revokeForAll))
    }

    suspend fun forwardMessages(toChatId: Long, fromChatId: Long, messageIds: List<Long>) {
        sendRequest(TdApi.ForwardMessages(toChatId, null, fromChatId, messageIds.toLongArray(), TdApi.MessageSendOptions(), false, false))
    }

    suspend fun pinMessage(chatId: Long, messageId: Long) {
        sendRequest(TdApi.PinChatMessage(chatId, messageId, false, false))
    }

    suspend fun toggleReaction(chatId: Long, messageId: Long, emoji: String, currentlyChosen: Boolean) {
        val reaction = TdApi.ReactionTypeEmoji(emoji)
        if (currentlyChosen) {
            sendRequest(TdApi.RemoveMessageReaction(chatId, messageId, reaction))
        } else {
            sendRequest(TdApi.AddMessageReaction(chatId, messageId, reaction, false, true))
        }
    }

    fun requestFileDownload(fileId: Int) {
        if (fileId != 0) {
            client?.send(TdApi.DownloadFile(fileId, 8, 0, 0, false)) { }
        }
    }

    // --- Stories ---
    suspend fun loadStory(chatId: Long, storyId: Int): StoryContentUi? {
        val story = sendRequest(TdApi.GetStory(chatId, storyId, false)).getOrNull() ?: return null
        sendRequest(TdApi.OpenStory(chatId, storyId))
        val chat = chatsMap[chatId]
        val photoFile = (story.content as? TdApi.StoryContentPhoto)?.photo?.sizes?.lastOrNull()?.photo
        val isVideo = story.content is TdApi.StoryContentVideo
        photoFile?.let { updateAndDownloadFile(it) }
        return StoryContentUi(
            storyId = story.id,
            chatId = chatId,
            posterTitle = chat?.title ?: "Telegram",
            posterAvatarPath = resolveFilePath(chat?.photo?.small),
            date = story.date,
            caption = story.caption?.text.orEmpty(),
            photoPath = resolveFilePath(photoFile),
            isVideo = isVideo
        )
    }

    // --- Profile & Settings ---
    suspend fun updateProfile(firstName: String, lastName: String, bio: String, username: String): Result<Unit> {
        val r1 = sendRequest(TdApi.SetName(firstName.trim(), lastName.trim()))
        if (r1.isFailure) return Result.failure(r1.exceptionOrNull()!!)
        val r2 = sendRequest(TdApi.SetBio(bio.trim()))
        if (r2.isFailure) return Result.failure(r2.exceptionOrNull()!!)
        val cleanUser = username.trim().removePrefix("@")
        val currentHandle = _currentUser.value?.username?.removePrefix("@").orEmpty()
        if (cleanUser != currentHandle) {
            val r3 = sendRequest(TdApi.SetUsername(cleanUser))
            if (r3.isFailure) return Result.failure(r3.exceptionOrNull()!!)
        }
        sendRequest(TdApi.GetMe()).onSuccess { user ->
            usersMap[user.id] = user
            refreshCurrentUser()
        }
        return Result.success(Unit)
    }

    suspend fun updateProfilePhoto(filePath: String): Result<TdApi.Ok> {
        val photo = TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(filePath))
        return sendRequest(TdApi.SetProfilePhoto(photo, true)).also {
            sendRequest(TdApi.GetMe()).onSuccess { user ->
                usersMap[user.id] = user
                refreshCurrentUser()
            }
        }
    }

    suspend fun getActiveSessions(): List<SessionItemUi> {
        val sessions = sendRequest(TdApi.GetActiveSessions()).getOrNull()?.sessions ?: return emptyList()
        return sessions.map { s ->
            SessionItemUi(
                id = s.id,
                isCurrent = s.isCurrent,
                appName = s.applicationName,
                appVersion = s.applicationVersion,
                deviceModel = s.deviceModel,
                platform = s.platform,
                location = s.location,
                ipAddress = s.ipAddress,
                lastActiveDate = s.lastActiveDate
            )
        }
    }

    suspend fun terminateSession(sessionId: Long): Result<TdApi.Ok> =
        sendRequest(TdApi.TerminateSession(sessionId))

    suspend fun getScopeNotifications(scopeType: TdApi.NotificationSettingsScope): ScopeNotificationUi {
        val s = sendRequest(TdApi.GetScopeNotificationSettings(scopeType)).getOrNull()
        return ScopeNotificationUi(
            isMuted = (s?.muteFor ?: 0) > 0,
            showPreview = s?.showPreview ?: true
        )
    }

    suspend fun setScopeNotifications(scopeType: TdApi.NotificationSettingsScope, muted: Boolean, showPreview: Boolean) {
        val settings = TdApi.ScopeNotificationSettings().apply {
            muteFor = if (muted) Int.MAX_VALUE else 0
            this.showPreview = showPreview
        }
        sendRequest(TdApi.SetScopeNotificationSettings(scopeType, settings))
    }

    suspend fun getPrivacyOption(setting: TdApi.UserPrivacySetting): PrivacyOption {
        val rules = sendRequest(TdApi.GetUserPrivacySettingRules(setting)).getOrNull()?.rules ?: return PrivacyOption.EVERYBODY
        return when {
            rules.any { it is TdApi.UserPrivacySettingRuleAllowAll } -> PrivacyOption.EVERYBODY
            rules.any { it is TdApi.UserPrivacySettingRuleAllowContacts } -> PrivacyOption.CONTACTS
            else -> PrivacyOption.NOBODY
        }
    }

    suspend fun setPrivacyOption(setting: TdApi.UserPrivacySetting, option: PrivacyOption) {
        val rule: TdApi.UserPrivacySettingRule = when (option) {
            PrivacyOption.EVERYBODY -> TdApi.UserPrivacySettingRuleAllowAll()
            PrivacyOption.CONTACTS -> TdApi.UserPrivacySettingRuleAllowContacts()
            PrivacyOption.NOBODY -> TdApi.UserPrivacySettingRuleRestrictAll()
        }
        sendRequest(TdApi.SetUserPrivacySettingRules(setting, TdApi.UserPrivacySettingRules(arrayOf(rule))))
    }

    suspend fun getBlockedUsers(): List<BlockedUserUi> {
        val senders = sendRequest(TdApi.GetBlockedMessageSenders(TdApi.BlockListMain(), 0, 50)).getOrNull() ?: return emptyList()
        val list = mutableListOf<BlockedUserUi>()
        for (sender in senders.senders) {
            val uid = (sender as? TdApi.MessageSenderUser)?.userId ?: continue
            val u = usersMap[uid] ?: sendRequest(TdApi.GetUser(uid)).getOrNull()?.also { usersMap[it.id] = it }
            if (u != null) {
                list.add(
                    BlockedUserUi(
                        userId = u.id,
                        name = TdLibMappers.getUserFullName(u),
                        username = TdLibMappers.getUserHandle(u),
                        avatarPath = resolveFilePath(u.profilePhoto?.small)
                    )
                )
            }
        }
        return list
    }

    suspend fun unblockUser(userId: Long) {
        sendRequest(TdApi.SetMessageSenderBlockList(TdApi.MessageSenderUser(userId), null))
    }

    // --- Telegram Gifts & Stars ---
    suspend fun getMyStarBalance(): StarBalanceUi? {
        if (myUserId == 0L) {
            myUserId = sendRequest(TdApi.GetMe()).getOrNull()?.id ?: 0L
        }
        if (myUserId == 0L) return null
        val tx = sendRequest(
            TdApi.GetStarTransactions(TdApi.MessageSenderUser(myUserId), "", null, "", 1)
        ).getOrNull() ?: return null
        return StarBalanceUi(tx.starAmount.starCount, tx.starAmount.nanostarCount)
    }

    suspend fun getAvailableGifts(): List<AvailableGiftUi> {
        val res = sendRequest(TdApi.GetAvailableGifts()).getOrNull() ?: return emptyList()
        return res.gifts.map { ag ->
            val g = ag.gift
            val thumb = g.sticker.thumbnail?.file ?: g.sticker.sticker
            updateAndDownloadFile(thumb)
            val remaining = g.overallLimits?.remainingCount ?: 0
            val total = g.overallLimits?.totalCount ?: 0
            AvailableGiftUi(
                id = g.id,
                title = ag.title.ifBlank { g.sticker.emoji.ifBlank { "Gift" } },
                emoji = g.sticker.emoji.ifBlank { "🎁" },
                starCount = g.starCount,
                sellStarCount = g.defaultSellStarCount,
                upgradeStarCount = g.upgradeStarCount,
                isLimited = total > 0,
                remainingCount = remaining,
                totalCount = total,
                isBirthday = g.isForBirthday,
                isPremium = g.isPremium,
                stickerFileId = thumb.id,
                stickerPath = resolveFilePath(thumb)
            )
        }
    }

    suspend fun getReceivedGifts(ownerUserId: Long = myUserId): List<ReceivedGiftUi> {
        val uid = if (ownerUserId == 0L) {
            sendRequest(TdApi.GetMe()).getOrNull()?.id?.also { myUserId = it } ?: 0L
        } else ownerUserId
        if (uid == 0L) return emptyList()
        val res = sendRequest(
            TdApi.GetReceivedGifts(
                "",
                TdApi.MessageSenderUser(uid),
                0,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                "",
                50
            )
        ).getOrNull() ?: return emptyList()

        val list = mutableListOf<ReceivedGiftUi>()
        for (rg in res.gifts) {
            val senderName = when (val s = rg.senderId) {
                is TdApi.MessageSenderUser -> {
                    val u = usersMap[s.userId] ?: sendRequest(TdApi.GetUser(s.userId)).getOrNull()?.also { usersMap[it.id] = it }
                    TdLibMappers.getUserFullName(u)
                }
                is TdApi.MessageSenderChat -> chatsMap[s.chatId]?.title ?: ""
                else -> ""
            }
            when (val sg = rg.gift) {
                is TdApi.SentGiftRegular -> {
                    val thumb = sg.gift.sticker.thumbnail?.file ?: sg.gift.sticker.sticker
                    updateAndDownloadFile(thumb)
                    list.add(
                        ReceivedGiftUi(
                            receivedGiftId = rg.receivedGiftId,
                            title = sg.gift.sticker.emoji.ifBlank { "Подарок" },
                            emoji = sg.gift.sticker.emoji.ifBlank { "🎁" },
                            senderName = senderName,
                            messageText = rg.text?.text.orEmpty(),
                            date = rg.date,
                            isSaved = rg.isSaved,
                            isPrivate = rg.isPrivate,
                            isUpgraded = false,
                            giftNumber = 0,
                            totalUpgraded = 0,
                            modelName = "",
                            backdropCenterColor = null,
                            backdropEdgeColor = null,
                            sellStarCount = rg.sellStarCount,
                            canBeUpgraded = rg.canBeUpgraded,
                            stickerFileId = thumb.id,
                            stickerPath = resolveFilePath(thumb)
                        )
                    )
                }
                is TdApi.SentGiftUpgraded -> {
                    val thumb = sg.gift.model.sticker.thumbnail?.file ?: sg.gift.model.sticker.sticker
                    updateAndDownloadFile(thumb)
                    list.add(
                        ReceivedGiftUi(
                            receivedGiftId = rg.receivedGiftId,
                            title = sg.gift.title,
                            emoji = sg.gift.model.sticker.emoji.ifBlank { "✨" },
                            senderName = senderName,
                            messageText = rg.text?.text.orEmpty(),
                            date = rg.date,
                            isSaved = rg.isSaved,
                            isPrivate = rg.isPrivate,
                            isUpgraded = true,
                            giftNumber = sg.gift.number,
                            totalUpgraded = sg.gift.totalUpgradedCount,
                            modelName = sg.gift.model.name,
                            backdropCenterColor = sg.gift.backdrop.colors.centerColor,
                            backdropEdgeColor = sg.gift.backdrop.colors.edgeColor,
                            sellStarCount = rg.sellStarCount,
                            canBeUpgraded = false,
                            stickerFileId = thumb.id,
                            stickerPath = resolveFilePath(thumb)
                        )
                    )
                }
            }
        }
        return list
    }

    suspend fun sendGift(giftId: Long, targetUserId: Long, messageText: String, isPrivate: Boolean): Result<TdApi.Ok> {
        val formatted = TdApi.FormattedText(messageText.trim(), emptyArray())
        return sendRequest(
            TdApi.SendGift(giftId, TdApi.MessageSenderUser(targetUserId), formatted, isPrivate, false)
        )
    }

    suspend fun toggleGiftSaved(receivedGiftId: String, isSaved: Boolean): Result<TdApi.Ok> =
        sendRequest(TdApi.ToggleGiftIsSaved(receivedGiftId, isSaved))

    suspend fun sellGift(receivedGiftId: String): Result<TdApi.Ok> =
        sendRequest(TdApi.SellGift("", receivedGiftId))

    // --- Stickers & Polls ---
    suspend fun getInstalledStickerSets(): List<StickerSetUi> {
        val sets = sendRequest(TdApi.GetInstalledStickerSets(TdApi.StickerTypeRegular())).getOrNull()?.sets ?: return emptyList()
        val result = mutableListOf<StickerSetUi>()
        for (info in sets.take(6)) {
            val full = sendRequest(TdApi.GetStickerSet(info.id)).getOrNull() ?: continue
            val stickers = full.stickers.take(24).map { st ->
                val thumb = st.thumbnail?.file
                if (thumb != null) updateAndDownloadFile(thumb)
                updateAndDownloadFile(st.sticker)
                val fmt = when (st.format) {
                    is TdApi.StickerFormatTgs -> StickerFormatKind.TGS
                    is TdApi.StickerFormatWebm -> StickerFormatKind.WEBM
                    else -> StickerFormatKind.WEBP
                }
                StickerItemUi(
                    fileId = st.sticker.id,
                    localPath = resolveFilePath(st.sticker),
                    thumbFileId = thumb?.id ?: st.sticker.id,
                    thumbPath = resolveFilePath(thumb ?: st.sticker),
                    emoji = st.emoji,
                    width = st.width,
                    height = st.height,
                    format = fmt
                )
            }
            if (stickers.isNotEmpty()) {
                result.add(StickerSetUi(id = full.id, title = full.title, stickers = stickers))
            }
        }
        return result
    }

    suspend fun sendStickerMessage(chatId: Long, stickerPath: String, width: Int, height: Int, emoji: String): Result<TdApi.Message> {
        val content = TdApi.InputMessageSticker(
            TdApi.InputFileLocal(stickerPath),
            null,
            width.coerceAtLeast(128),
            height.coerceAtLeast(128),
            emoji
        )
        return sendRequest(TdApi.SendMessage(chatId, null, null, TdApi.MessageSendOptions(), null, content))
    }

    suspend fun sendPollMessage(
        chatId: Long,
        question: String,
        options: List<String>,
        isAnonymous: Boolean,
        allowMultipleAnswers: Boolean
    ): Result<TdApi.Message> {
        val formattedOpts = options.filter { it.isNotBlank() }.map { TdApi.FormattedText(it.trim(), emptyArray()) }.toTypedArray()
        val content = TdApi.InputMessagePoll(
            TdApi.FormattedText(question.trim(), emptyArray()),
            formattedOpts,
            isAnonymous,
            TdApi.PollTypeRegular(allowMultipleAnswers),
            0,
            0,
            false
        )
        return sendRequest(TdApi.SendMessage(chatId, null, null, TdApi.MessageSendOptions(), null, content))
    }

    suspend fun votePoll(chatId: Long, messageId: Long, optionIds: IntArray): Result<TdApi.Ok> =
        sendRequest(TdApi.SetPollAnswer(chatId, messageId, optionIds))

    suspend fun toggleArchiveChat(chatId: Long, archive: Boolean) {
        val targetList = if (archive) TdApi.ChatListArchive() else TdApi.ChatListMain()
        sendRequest(TdApi.AddChatToList(chatId, targetList))
    }

    // --- Proxy / VPN Bridge Integration ---
    suspend fun applySocks5Proxy(host: String, port: Int): Result<TdApi.Proxy> {
        clearProxiesInternal()
        return sendRequest(
            TdApi.AddProxy(
                host,
                port,
                true,
                TdApi.ProxyTypeSocks5("", "")
            )
        )
    }

    suspend fun applyMtprotoProxy(host: String, port: Int, secret: String): Result<TdApi.Proxy> {
        clearProxiesInternal()
        return sendRequest(
            TdApi.AddProxy(
                host,
                port,
                true,
                TdApi.ProxyTypeMtproto(secret)
            )
        )
    }

    suspend fun clearProxies() {
        sendRequest(TdApi.DisableProxy())
        clearProxiesInternal()
    }

    private suspend fun clearProxiesInternal() {
        val existing = sendRequest(TdApi.GetProxies()).getOrNull()?.proxies ?: return
        for (p in existing) {
            sendRequest(TdApi.RemoveProxy(p.id))
        }
    }

    fun getChatById(chatId: Long): ChatItemUi? = _chats.value.firstOrNull { it.id == chatId }

    // --- Full Profiles, Contacts, Birthdate & In-Chat Search ---
    private fun formatUserStatusText(status: TdApi.UserStatus?): String {
        return when (status) {
            is TdApi.UserStatusOnline -> "в сети"
            is TdApi.UserStatusOffline -> {
                if (status.wasOnline > 0) "был(а) ${TdLibMappers.formatTimestamp(status.wasOnline)}"
                else "не в сети"
            }
            is TdApi.UserStatusRecently -> "был(а) недавно"
            is TdApi.UserStatusLastWeek -> "был(а) на этой неделе"
            is TdApi.UserStatusLastMonth -> "был(а) в этом месяце"
            else -> "был(а) давно"
        }
    }

    suspend fun getUserFullProfile(userId: Long): UserFullProfileUi? {
        val u = usersMap[userId] ?: sendRequest(TdApi.GetUser(userId)).getOrNull()?.also { usersMap[it.id] = it } ?: return null
        val full = sendRequest(TdApi.GetUserFullInfo(userId)).getOrNull()
        u.profilePhoto?.small?.let { updateAndDownloadFile(it) }
        val phone = u.phoneNumber.trim().let {
            if (it.isBlank()) "" else if (it.startsWith("+")) it else "+$it"
        }
        return UserFullProfileUi(
            userId = u.id,
            firstName = u.firstName,
            lastName = u.lastName,
            fullName = TdLibMappers.getUserFullName(u),
            username = TdLibMappers.getUserHandle(u),
            phoneNumber = phone,
            bio = full?.bio?.text.orEmpty(),
            statusText = if (u.type is TdApi.UserTypeBot) "бот" else formatUserStatusText(u.status),
            isOnline = u.status is TdApi.UserStatusOnline,
            isContact = u.isContact,
            isMutualContact = u.isMutualContact,
            isBlocked = full?.blockList != null,
            isBot = u.type is TdApi.UserTypeBot,
            isPremium = u.isPremium,
            isVerified = u.verificationStatus?.isVerified == true,
            birthdate = full?.birthdate?.let { BirthdateUi(it.day, it.month, it.year) },
            commonGroupCount = full?.groupInCommonCount ?: 0,
            giftCount = full?.giftCount ?: 0,
            canBeCalled = full?.canBeCalled ?: (u.type !is TdApi.UserTypeBot && u.id != myUserId),
            supportsVideoCalls = full?.supportsVideoCalls ?: false,
            avatarLocalPath = resolveFilePath(u.profilePhoto?.small)
        )
    }

    suspend fun getChatFullProfile(chatId: Long): ChatFullProfileUi? {
        val chat = chatsMap[chatId] ?: sendRequest(TdApi.GetChat(chatId)).getOrNull()?.also { chatsMap[it.id] = it } ?: return null
        return when (val t = chat.type) {
            is TdApi.ChatTypePrivate -> {
                val u = getUserFullProfile(t.userId)
                ChatFullProfileUi(
                    chatId = chat.id,
                    title = u?.fullName ?: chat.title,
                    kind = if (t.userId == myUserId) ChatKind.SAVED_MESSAGES else if (u?.isBot == true) ChatKind.BOT else ChatKind.PRIVATE,
                    description = u?.bio.orEmpty(),
                    username = u?.username.orEmpty(),
                    inviteLink = "",
                    memberCount = 0,
                    adminCount = 0,
                    giftCount = u?.giftCount ?: 0,
                    isMuted = chat.notificationSettings.muteFor > 0,
                    avatarLocalPath = u?.avatarLocalPath ?: resolveFilePath(chat.photo?.small),
                    peerUserId = t.userId
                )
            }
            is TdApi.ChatTypeBasicGroup -> {
                val bg = basicGroupsMap[t.basicGroupId]
                val full = sendRequest(TdApi.GetBasicGroupFullInfo(t.basicGroupId)).getOrNull()
                ChatFullProfileUi(
                    chatId = chat.id,
                    title = chat.title,
                    kind = ChatKind.GROUP,
                    description = full?.description.orEmpty(),
                    username = "",
                    inviteLink = full?.inviteLink?.inviteLink.orEmpty(),
                    memberCount = bg?.memberCount ?: full?.members?.size ?: 0,
                    adminCount = 0,
                    giftCount = 0,
                    isMuted = chat.notificationSettings.muteFor > 0,
                    avatarLocalPath = resolveFilePath(chat.photo?.small),
                    peerUserId = null
                )
            }
            is TdApi.ChatTypeSupergroup -> {
                val sg = supergroupsMap[t.supergroupId] ?: sendRequest(TdApi.GetSupergroup(t.supergroupId)).getOrNull()?.also { supergroupsMap[it.id] = it }
                val full = sendRequest(TdApi.GetSupergroupFullInfo(t.supergroupId)).getOrNull()
                val handle = sg?.usernames?.activeUsernames?.firstOrNull()
                    ?: sg?.usernames?.editableUsername
                ChatFullProfileUi(
                    chatId = chat.id,
                    title = chat.title,
                    kind = if (sg?.isChannel == true) ChatKind.CHANNEL else ChatKind.SUPERGROUP,
                    description = full?.description.orEmpty(),
                    username = if (!handle.isNullOrBlank()) "@$handle" else "",
                    inviteLink = full?.inviteLink?.inviteLink.orEmpty(),
                    memberCount = full?.memberCount ?: sg?.memberCount ?: 0,
                    adminCount = full?.administratorCount ?: 0,
                    giftCount = full?.giftCount ?: 0,
                    isMuted = chat.notificationSettings.muteFor > 0,
                    avatarLocalPath = resolveFilePath(chat.photo?.small),
                    peerUserId = null,
                    isForum = sg?.isForum == true,
                    autoDeleteTime = chat.messageAutoDeleteTime,
                    activeGroupCallId = chat.videoChat.groupCallId.takeIf { it > 0 }
                )
            }
            is TdApi.ChatTypeSecret -> {
                val u = getUserFullProfile(t.userId)
                val sc = secretChatsMap[t.secretChatId]
                    ?: sendRequest(TdApi.GetSecretChat(t.secretChatId)).getOrNull()?.also { secretChatsMap[it.id] = it }
                val keyHex = sc?.keyHash?.take(12)?.joinToString("") { "%02X".format(it) }.orEmpty()
                ChatFullProfileUi(
                    chatId = chat.id,
                    title = u?.fullName ?: chat.title,
                    kind = ChatKind.SECRET,
                    description = u?.bio.orEmpty(),
                    username = u?.username.orEmpty(),
                    inviteLink = "",
                    memberCount = 0,
                    adminCount = 0,
                    giftCount = 0,
                    isMuted = chat.notificationSettings.muteFor > 0,
                    avatarLocalPath = u?.avatarLocalPath ?: resolveFilePath(chat.photo?.small),
                    peerUserId = t.userId,
                    isSecretChat = true,
                    secretChatId = t.secretChatId,
                    secretKeyHex = keyHex,
                    autoDeleteTime = chat.messageAutoDeleteTime
                )
            }
            else -> null
        }
    }

    suspend fun getCommonGroups(userId: Long): List<ChatItemUi> {
        val res = sendRequest(TdApi.GetGroupsInCommon(userId, 0L, 40)).getOrNull() ?: return emptyList()
        val existingById = _chats.value.associateBy { it.id }
        val result = mutableListOf<ChatItemUi>()
        for (cid in res.chatIds) {
            val existing = existingById[cid]
            if (existing != null) {
                result.add(existing)
            } else {
                val c = chatsMap[cid] ?: sendRequest(TdApi.GetChat(cid)).getOrNull()?.also { chatsMap[it.id] = it }
                if (c != null) {
                    result.add(
                        ChatItemUi(
                            id = c.id,
                            title = c.title,
                            kind = ChatKind.GROUP,
                            avatarLocalPath = resolveFilePath(c.photo?.small),
                            lastMessagePreview = "",
                            lastMessageTimestamp = 0,
                            unreadCount = c.unreadCount,
                            isMarkedAsUnread = false,
                            isMuted = c.notificationSettings.muteFor > 0,
                            isPinned = false,
                            isOutgoingLast = false,
                            isLastReadByPeer = false,
                            order = 0L,
                            peerUserId = null,
                            isOnline = false
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun getChatMembers(chatId: Long): List<ChatMemberUi> {
        val chat = chatsMap[chatId] ?: sendRequest(TdApi.GetChat(chatId)).getOrNull() ?: return emptyList()
        val rawMembers: Array<TdApi.ChatMember> = when (val t = chat.type) {
            is TdApi.ChatTypeBasicGroup -> {
                sendRequest(TdApi.GetBasicGroupFullInfo(t.basicGroupId)).getOrNull()?.members ?: emptyArray()
            }
            is TdApi.ChatTypeSupergroup -> {
                sendRequest(
                    TdApi.GetSupergroupMembers(t.supergroupId, TdApi.SupergroupMembersFilterRecent(), 0, 50)
                ).getOrNull()?.members ?: emptyArray()
            }
            else -> emptyArray()
        }
        val list = mutableListOf<ChatMemberUi>()
        for (m in rawMembers) {
            val uid = (m.memberId as? TdApi.MessageSenderUser)?.userId ?: continue
            val u = usersMap[uid] ?: sendRequest(TdApi.GetUser(uid)).getOrNull()?.also { usersMap[it.id] = it }
            val role = when (m.status) {
                is TdApi.ChatMemberStatusCreator -> "владелец"
                is TdApi.ChatMemberStatusAdministrator -> "админ"
                else -> ""
            }
            list.add(
                ChatMemberUi(
                    userId = uid,
                    name = TdLibMappers.getUserFullName(u).ifBlank { "User #$uid" },
                    username = TdLibMappers.getUserHandle(u),
                    roleLabel = role,
                    isOnline = u?.status is TdApi.UserStatusOnline,
                    avatarPath = resolveFilePath(u?.profilePhoto?.small)
                )
            )
        }
        return list
    }

    suspend fun addOrEditContact(userId: Long, firstName: String, lastName: String, phone: String): Result<Unit> {
        val contact = TdApi.ImportedContact(phone.trim(), firstName.trim(), lastName.trim(), null)
        return sendRequest(TdApi.AddContact(userId, contact, true)).map {
            sendRequest(TdApi.GetUser(userId)).onSuccess { u ->
                usersMap[u.id] = u
                emitChatsAndStatuses()
            }
        }
    }

    suspend fun setUserBlocked(userId: Long, blocked: Boolean): Result<Unit> {
        val blockList = if (blocked) TdApi.BlockListMain() else null
        return sendRequest(TdApi.SetMessageSenderBlockList(TdApi.MessageSenderUser(userId), blockList)).map { }
    }

    suspend fun setMyBirthdate(day: Int, month: Int, year: Int): Result<Unit> {
        val bd = if (day in 1..31 && month in 1..12) TdApi.Birthdate(day, month, year) else null
        return sendRequest(TdApi.SetBirthdate(bd)).map {
            refreshCurrentUser()
        }
    }

    suspend fun searchChatMessages(chatId: Long, query: String): List<MessageItemUi> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val found = sendRequest(
            TdApi.SearchChatMessages(chatId, null, trimmed, null, 0L, 0, 30, null)
        ).getOrNull() ?: return emptyList()
        val chat = chatsMap[chatId]
        val list = chatMessagesMap.getOrPut(chatId) { mutableListOf() }
        synchronized(list) {
            val existingIds = list.map { it.id }.toMutableSet()
            found.messages.forEach { m ->
                if (existingIds.add(m.id)) list.add(m)
            }
            list.sortBy { it.id }
        }
        val msgById = synchronized(list) { list.associateBy { it.id } }
        return found.messages.map { msg ->
            val senderUserId = (msg.senderId as? TdApi.MessageSenderUser)?.userId
            val senderName = when (val s = msg.senderId) {
                is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[s.userId])
                is TdApi.MessageSenderChat -> chatsMap[s.chatId]?.title ?: "Chat"
                else -> "Telegram"
            }
            val replyPreview = (msg.replyTo as? TdApi.MessageReplyToMessage)?.let { r ->
                val target = msgById[r.messageId]
                MessageReplyPreview(r.messageId, "", target?.let { TdLibMappers.formatMessagePreview(it.content) } ?: "")
            }
            MessageItemUi(
                id = msg.id,
                chatId = msg.chatId,
                senderName = senderName,
                senderUserId = senderUserId,
                senderAvatarPath = null,
                isOutgoing = msg.isOutgoing,
                text = TdLibMappers.extractMessageText(msg.content).ifBlank { TdLibMappers.formatMessagePreview(msg.content) },
                timestamp = msg.date,
                isEdited = msg.editDate > 0,
                isRead = msg.isOutgoing && msg.id <= (chat?.lastReadOutboxMessageId ?: 0L),
                isSending = false,
                isFailed = false,
                isPinned = msg.isPinned,
                views = msg.interactionInfo?.viewCount ?: 0,
                forwardedFrom = null,
                replyTo = replyPreview,
                media = MessageMediaUi.None,
                reactions = emptyList()
            )
        }
    }

    // --- Telegram VoIP Calls (Real TDLib Signaling) ---
    private fun defaultCallProtocol(): TdApi.CallProtocol =
        TdApi.CallProtocol(true, true, 65, 92, arrayOf("2.4.4", "2.7.7", "4.0.0", "5.0.0"))

    private fun handleCallUpdate(call: TdApi.Call) {
        scope.launch {
            val u = usersMap[call.userId] ?: sendRequest(TdApi.GetUser(call.userId)).getOrNull()?.also { usersMap[it.id] = it }
            val peerName = TdLibMappers.getUserFullName(u).ifBlank { "Telegram User" }
            val peerAvatar = resolveFilePath(u?.profilePhoto?.small)
            val prev = _activeCall.value

            when (val st = call.state) {
                is TdApi.CallStatePending -> {
                    _activeCall.value = ActiveCallUi(
                        callId = call.id,
                        userId = call.userId,
                        peerName = peerName,
                        peerAvatarPath = peerAvatar,
                        isOutgoing = call.isOutgoing,
                        isVideo = call.isVideo,
                        phase = if (call.isOutgoing) CallUiPhase.OUTGOING_RINGING else CallUiPhase.INCOMING_RINGING
                    )
                    if (!call.isOutgoing && prev?.callId != call.id) {
                        FluxNotificationHelper.showIncomingMessage(
                            context = context,
                            chatId = call.userId,
                            chatTitle = peerName,
                            senderName = peerName,
                            messageText = if (call.isVideo) "Входящий видеозвонок" else "Входящий звонок",
                            isGroupOrChannel = false
                        )
                    }
                }
                is TdApi.CallStateExchangingKeys -> {
                    _activeCall.value = ActiveCallUi(
                        callId = call.id,
                        userId = call.userId,
                        peerName = peerName,
                        peerAvatarPath = peerAvatar,
                        isOutgoing = call.isOutgoing,
                        isVideo = call.isVideo,
                        phase = CallUiPhase.EXCHANGING_KEYS
                    )
                }
                is TdApi.CallStateReady -> {
                    val serversUi = st.servers.map { srv ->
                        val webrtc = srv.type as? TdApi.CallServerTypeWebrtc
                        CallServerUi(
                            id = srv.id,
                            ipAddress = srv.ipAddress,
                            ipv6Address = srv.ipv6Address,
                            port = srv.port,
                            isWebrtc = webrtc != null,
                            supportsStun = webrtc?.supportsStun == true,
                            supportsTurn = webrtc?.supportsTurn == true,
                            username = webrtc?.username.orEmpty(),
                            password = webrtc?.password.orEmpty()
                        )
                    }
                    _activeCall.value = ActiveCallUi(
                        callId = call.id,
                        userId = call.userId,
                        peerName = peerName,
                        peerAvatarPath = peerAvatar,
                        isOutgoing = call.isOutgoing,
                        isVideo = call.isVideo,
                        phase = CallUiPhase.ACTIVE,
                        emojis = st.emojis.toList(),
                        connectedAtMillis = prev?.takeIf { it.callId == call.id && it.connectedAtMillis > 0L }?.connectedAtMillis
                            ?: System.currentTimeMillis(),
                        servers = serversUi,
                        encryptionKey = st.encryptionKey,
                        allowP2p = st.allowP2p,
                        isMediaConnected = callEngine.isMediaConnected.value
                    )
                    callEngine.startSession(
                        callId = call.id,
                        isOutgoing = call.isOutgoing,
                        isVideo = call.isVideo,
                        allowP2p = st.allowP2p,
                        servers = serversUi,
                        encryptionKey = st.encryptionKey
                    ) { cid, payload ->
                        scope.launch {
                            sendRequest(TdApi.SendCallSignalingData(cid, payload))
                        }
                    }
                }
                is TdApi.CallStateHangingUp -> {
                    callEngine.stopSession()
                    _activeCall.value = (prev ?: ActiveCallUi(
                        callId = call.id,
                        userId = call.userId,
                        peerName = peerName,
                        peerAvatarPath = peerAvatar,
                        isOutgoing = call.isOutgoing,
                        isVideo = call.isVideo,
                        phase = CallUiPhase.HANGING_UP
                    )).copy(phase = CallUiPhase.HANGING_UP)
                }
                is TdApi.CallStateDiscarded -> {
                    callEngine.stopSession()
                    if (st.needRating) {
                        _activeCall.value = (prev ?: ActiveCallUi(
                            callId = call.id,
                            userId = call.userId,
                            peerName = peerName,
                            peerAvatarPath = peerAvatar,
                            isOutgoing = call.isOutgoing,
                            isVideo = call.isVideo,
                            phase = CallUiPhase.ENDED
                        )).copy(phase = CallUiPhase.ENDED, needRating = true)
                    } else {
                        _activeCall.value = null
                    }
                }
                is TdApi.CallStateError -> {
                    callEngine.stopSession()
                    _errors.tryEmit(st.error?.message ?: "Ошибка звонка")
                    _activeCall.value = null
                }
            }
        }
    }

    suspend fun createCall(userId: Long, isVideo: Boolean): Result<TdApi.CallId> =
        sendRequest(TdApi.CreateCall(userId, defaultCallProtocol(), isVideo))

    suspend fun acceptCall(callId: Int): Result<TdApi.Ok> =
        sendRequest(TdApi.AcceptCall(callId, defaultCallProtocol()))

    suspend fun discardCall(callId: Int, durationSec: Int, isVideo: Boolean): Result<TdApi.Ok> {
        callEngine.stopSession()
        val res = sendRequest(TdApi.DiscardCall(callId, false, "", durationSec.coerceAtLeast(0), isVideo, 0L))
        if (_activeCall.value?.needRating != true) {
            _activeCall.value = null
        }
        return res
    }

    suspend fun sendCallRating(callId: Int, rating: Int, comment: String): Result<TdApi.Ok> {
        val res = sendRequest(TdApi.SendCallRating(callId, rating.coerceIn(1, 5), comment.trim(), emptyArray()))
        _activeCall.value = null
        return res
    }

    fun dismissEndedCall() {
        callEngine.stopSession()
        _activeCall.value = null
    }
}
