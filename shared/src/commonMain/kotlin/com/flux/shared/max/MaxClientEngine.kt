package com.flux.shared.max

import com.flux.shared.SharedCancellable
import com.flux.shared.SharedFormatting
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.random.Random

/**
 * Shared Kotlin Multiplatform MAX (OneMe) client engine powering both Android and iOS.
 * Connects over MAX's native TLS TCP binary protocol (api.oneme.ru:443, MessagePack + LZ4)
 * for Phone+SMS auth, sync, chats, media & calls, and uses WebSocket (web.max.ru) for QR MAX login.
 */
class MaxClientEngine {
    private enum class TransportMode {
        TCP_BINARY,
        WEBSOCKET_WEB
    }

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_SNAPSHOT = "cached_snapshot"
        private const val RESPONSE_TIMEOUT_MS = 18_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val storage = PlatformStorage()
    private val binarySocket = PlatformBinarySocket()
    private val webSocket = PlatformWebSocket()

    private val _authStage = MutableStateFlow<MaxAuthStage>(MaxAuthStage.Loading)
    val authStage: StateFlow<MaxAuthStage> = _authStage.asStateFlow()

    private val _connectionStatus = MutableStateFlow(MaxConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<MaxConnectionStatus> = _connectionStatus.asStateFlow()

    private val _currentUser = MutableStateFlow<MaxUser?>(null)
    val currentUser: StateFlow<MaxUser?> = _currentUser.asStateFlow()

    private val _chats = MutableStateFlow<List<MaxChat>>(emptyList())
    val chats: StateFlow<List<MaxChat>> = _chats.asStateFlow()

    private val _folders = MutableStateFlow<List<MaxFolder>>(emptyList())
    val folders: StateFlow<List<MaxFolder>> = _folders.asStateFlow()

    private val _stories = MutableStateFlow<List<MaxStory>>(emptyList())
    val stories: StateFlow<List<MaxStory>> = _stories.asStateFlow()

    private val _contacts = MutableStateFlow<List<MaxUser>>(emptyList())
    val contacts: StateFlow<List<MaxUser>> = _contacts.asStateFlow()

    private val _messagesByChat = MutableStateFlow<Map<Long, List<MaxMessage>>>(emptyMap())
    val messagesByChat: StateFlow<Map<Long, List<MaxMessage>>> = _messagesByChat.asStateFlow()

    private val _activeCall = MutableStateFlow<MaxActiveCall?>(null)
    val activeCall: StateFlow<MaxActiveCall?> = _activeCall.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _incomingMessageAlerts = MutableSharedFlow<MaxMessage>(extraBufferCapacity = 32)
    val incomingMessageAlerts: SharedFlow<MaxMessage> = _incomingMessageAlerts.asSharedFlow()

    private val usersById = LinkedHashMap<Long, MaxUser>()
    private val pendingResponses = LinkedHashMap<Int, CompletableDeferred<Result<JsonObject>>>()

    private var seqCounter = 0
    private var started = false
    private var isSocketOpen = false
    private var isConnecting = false
    private var handshakeCompleted = false
    private var activeSlotPrefix = "default"
    private var transportMode = TransportMode.TCP_BINARY
    private var connectionGeneration = 0
    private var pendingQrAuthOnOpen = false
    private var lastConnectionError: String? = null
    private var pingJob: Job? = null
    private var qrPollJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var openChatId: Long? = null

    private fun slotKey(base: String): String =
        if (activeSlotPrefix == "default") base else "${activeSlotPrefix}_$base"

    private fun deviceId(): String {
        val existing = storage.getString(slotKey(KEY_DEVICE_ID))
        if (!existing.isNullOrBlank()) return existing
        val generated = platformRandomUuid()
        storage.putString(slotKey(KEY_DEVICE_ID), generated)
        return generated
    }

    fun start(accountSlotId: String = "default") {
        if (started && activeSlotPrefix == accountSlotId) return
        activeSlotPrefix = accountSlotId
        started = true
        restoreCachedSnapshot()
        connectSocket()
    }

    fun switchAccountSlot(accountSlotId: String) {
        if (activeSlotPrefix == accountSlotId && started) return
        qrPollJob?.cancel()
        pingJob?.cancel()
        reconnectJob?.cancel()
        pendingQrAuthOnOpen = false
        transportMode = TransportMode.TCP_BINARY
        closeActiveSockets()
        isSocketOpen = false
        handshakeCompleted = false
        activeSlotPrefix = accountSlotId
        usersById.clear()
        _currentUser.value = null
        _chats.value = emptyList()
        _messagesByChat.value = emptyMap()
        _folders.value = emptyList()
        _stories.value = emptyList()
        _contacts.value = emptyList()
        _authStage.value = MaxAuthStage.Loading
        restoreCachedSnapshot()
        connectSocket()
    }

    private fun restoreCachedSnapshot() {
        val raw = storage.getString(slotKey(KEY_SNAPSHOT)) ?: return
        runCatching {
            val snap = MaxPacketCodec.json.decodeFromString(MaxCachedSnapshot.serializer(), raw)
            if (snap.me != null) {
                _currentUser.value = snap.me
                usersById[snap.me.id] = snap.me
            }
            if (snap.chats.isNotEmpty()) _chats.value = sortChats(snap.chats)
            if (snap.folders.isNotEmpty()) _folders.value = snap.folders
        }
    }

    private fun saveCachedSnapshot() {
        val snap = MaxCachedSnapshot(
            me = _currentUser.value,
            chats = _chats.value.take(60),
            folders = _folders.value
        )
        runCatching {
            val encoded = MaxPacketCodec.json.encodeToString(MaxCachedSnapshot.serializer(), snap)
            storage.putString(slotKey(KEY_SNAPSHOT), encoded)
        }
    }

    private fun closeActiveSockets() {
        connectionGeneration++
        runCatching { binarySocket.close() }
        runCatching { webSocket.close() }
    }

    private fun connectSocket() {
        reconnectJob?.cancel()
        closeActiveSockets()
        val gen = connectionGeneration
        isSocketOpen = false
        isConnecting = true
        handshakeCompleted = false
        _connectionStatus.value = if (reconnectAttempt == 0) {
            MaxConnectionStatus.CONNECTING
        } else {
            MaxConnectionStatus.RECONNECTING
        }

        when (transportMode) {
            TransportMode.TCP_BINARY -> {
                binarySocket.connect(
                    host = MaxEndpoints.TCP_HOST,
                    port = MaxEndpoints.TCP_PORT,
                    listener = object : MaxBinarySocketListener {
                        override fun onOpen() {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                isSocketOpen = true
                                isConnecting = false
                                lastConnectionError = null
                                reconnectAttempt = 0
                                performHandshakeAndAutoLogin(gen)
                            }
                        }

                        override fun onFrame(frame: MaxFrame) {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                handleIncomingMaxFrame(frame)
                            }
                        }

                        override fun onClosed(reason: String?) {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                handleDisconnect(reason ?: "closed")
                            }
                        }

                        override fun onFailure(error: String) {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                handleDisconnect(error)
                            }
                        }
                    }
                )
            }
            TransportMode.WEBSOCKET_WEB -> {
                val nativeProfile = platformDeviceProfile()
                val webProfile = MaxPacketCodec.webDeviceProfile(
                    locale = nativeProfile.locale,
                    timezone = nativeProfile.timezone
                )
                webSocket.connect(
                    url = MaxEndpoints.WS_URL,
                    origin = MaxEndpoints.ORIGIN,
                    userAgent = webProfile.headerUserAgent,
                    listener = object : MaxWebSocketListener {
                        override fun onOpen() {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                isSocketOpen = true
                                isConnecting = false
                                lastConnectionError = null
                                reconnectAttempt = 0
                                performHandshakeAndAutoLogin(gen)
                            }
                        }

                        override fun onMessage(text: String) {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                MaxPacketCodec.decodeFrame(text)?.let { handleIncomingMaxFrame(it) }
                            }
                        }

                        override fun onClosed(reason: String?) {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                handleDisconnect(reason ?: "closed")
                            }
                        }

                        override fun onFailure(error: String) {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                handleDisconnect(error)
                            }
                        }
                    }
                )
            }
        }
    }

    private fun handleDisconnect(reason: String) {
        isSocketOpen = false
        isConnecting = false
        handshakeCompleted = false
        lastConnectionError = reason
        pingJob?.cancel()
        failAllPending("Соединение разорвано: $reason")
        if (_authStage.value is MaxAuthStage.Loading &&
            !pendingQrAuthOnOpen &&
            storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
        ) {
            _authStage.value = MaxAuthStage.WaitPhoneNumber
        }
        _connectionStatus.value = MaxConnectionStatus.RECONNECTING
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        if (!started) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = when (reconnectAttempt) {
                0 -> 1500L
                1 -> 3000L
                2 -> 5000L
                else -> 8000L
            }
            reconnectAttempt++
            delay(delayMs)
            if (started && !isSocketOpen) {
                connectSocket()
            }
        }
    }

    private fun failAllPending(message: String) {
        val copy = pendingResponses.values.toList()
        pendingResponses.clear()
        copy.forEach { it.complete(Result.failure(IllegalStateException(message))) }
    }

    private suspend fun performHandshakeAndAutoLogin(expectedGen: Int) {
        try {
            val nativeProfile = platformDeviceProfile()
            val activeProfile = when (transportMode) {
                TransportMode.TCP_BINARY -> nativeProfile
                TransportMode.WEBSOCKET_WEB -> MaxPacketCodec.webDeviceProfile(
                    locale = nativeProfile.locale,
                    timezone = nativeProfile.timezone
                )
            }
            val helloPayload = MaxPacketCodec.buildClientHelloPayload(
                deviceId = deviceId(),
                profile = activeProfile
            )
            val helloRes = sendRequest(MaxOpcode.SESSION_INIT, helloPayload)
            if (expectedGen != connectionGeneration) return
            if (helloRes.isFailure) {
                val reason = helloRes.exceptionOrNull()?.message ?: "Handshake failed"
                lastConnectionError = reason
                closeActiveSockets()
                isSocketOpen = false
                isConnecting = false
                handshakeCompleted = false
                _connectionStatus.value = MaxConnectionStatus.RECONNECTING
                if (pendingQrAuthOnOpen) {
                    pendingQrAuthOnOpen = false
                    _authStage.value = MaxAuthStage.WaitPhoneNumber
                    _errors.tryEmit("Не удалось подключиться к серверу QR MAX: $reason")
                } else if (_authStage.value is MaxAuthStage.Loading &&
                    storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
                ) {
                    _authStage.value = MaxAuthStage.WaitPhoneNumber
                }
                scheduleReconnect()
                return
            }
            handshakeCompleted = true
            lastConnectionError = null
            startHeartbeat()

            if (pendingQrAuthOnOpen && transportMode == TransportMode.WEBSOCKET_WEB) {
                pendingQrAuthOnOpen = false
                requestQrCodeOnCurrentWebSocket()
                return
            }

            val savedToken = storage.getString(slotKey(KEY_AUTH_TOKEN))
            if (!savedToken.isNullOrBlank()) {
                _connectionStatus.value = MaxConnectionStatus.SYNCING
                val loginRes = performTokenLogin(savedToken)
                if (loginRes.isFailure) {
                    val errMsg = loginRes.exceptionOrNull()?.message.orEmpty()
                    if (errMsg.contains("token", ignoreCase = true) || errMsg.contains("auth", ignoreCase = true)) {
                        storage.remove(slotKey(KEY_AUTH_TOKEN))
                        _authStage.value = MaxAuthStage.WaitPhoneNumber
                    }
                    _errors.tryEmit(errMsg.ifBlank { "Не удалось обновить сессию MAX" })
                }
            } else {
                if (_authStage.value is MaxAuthStage.Loading) {
                    _authStage.value = MaxAuthStage.WaitPhoneNumber
                }
                _connectionStatus.value = MaxConnectionStatus.READY
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (expectedGen != connectionGeneration) return
            val reason = t.message ?: t::class.simpleName ?: "Ошибка handshake MAX"
            closeActiveSockets()
            handleDisconnect(reason)
        }
    }

    private fun startHeartbeat() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isSocketOpen && handshakeCompleted) {
                delay(25_000L)
                if (isSocketOpen && handshakeCompleted) {
                    val res = sendRequest(
                        MaxOpcode.PING,
                        buildJsonObject { put("interactive", JsonPrimitive(true)) }
                    )
                    if (res.isFailure && isSocketOpen) {
                        closeActiveSockets()
                        handleDisconnect("ping timeout")
                        break
                    }
                }
            }
        }
    }

    private suspend fun sendRequest(opcode: Int, payload: JsonObject): Result<JsonObject> {
        if (!isSocketOpen) {
            return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
        }
        val seq = ++seqCounter
        val deferred = CompletableDeferred<Result<JsonObject>>()
        pendingResponses[seq] = deferred
        val sent = when (transportMode) {
            TransportMode.TCP_BINARY -> {
                val frame = MaxPacketCodec.encodeBinaryFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = payload,
                    cmd = MaxCmd.REQUEST
                )
                binarySocket.sendFrame(frame)
            }
            TransportMode.WEBSOCKET_WEB -> {
                val raw = MaxPacketCodec.encodeFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = payload,
                    cmd = MaxCmd.REQUEST
                )
                webSocket.send(raw)
            }
        }
        if (!sent) {
            pendingResponses.remove(seq)
            return Result.failure(IllegalStateException("Ошибка отправки пакета MAX"))
        }
        val result = withTimeoutOrNull(RESPONSE_TIMEOUT_MS) { deferred.await() }
        pendingResponses.remove(seq)
        return result ?: Result.failure(IllegalStateException("Сервер MAX не ответил вовремя"))
    }

    private fun sendAck(seq: Int, opcode: Int) {
        if (!isSocketOpen) return
        val emptyPayload = buildJsonObject { }
        when (transportMode) {
            TransportMode.TCP_BINARY -> {
                val frame = MaxPacketCodec.encodeBinaryFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = emptyPayload,
                    cmd = MaxCmd.RESPONSE
                )
                binarySocket.sendFrame(frame)
            }
            TransportMode.WEBSOCKET_WEB -> {
                val raw = MaxPacketCodec.encodeFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = emptyPayload,
                    cmd = MaxCmd.RESPONSE
                )
                webSocket.send(raw)
            }
        }
    }

    private fun handleIncomingMaxFrame(frame: MaxFrame) {
        if (frame.cmd == MaxCmd.RESPONSE || frame.cmd == MaxCmd.ERROR) {
            val waiter = pendingResponses.remove(frame.seq)
            if (waiter != null) {
                if (frame.cmd == MaxCmd.ERROR) {
                    val err = frame.payload.str("localizedMessage")
                        ?: frame.payload.str("message")
                        ?: frame.payload.str("error")
                        ?: "Ошибка MAX (${frame.opcode})"
                    waiter.complete(Result.failure(IllegalStateException(err)))
                } else {
                    waiter.complete(Result.success(frame.payload))
                }
                return
            }
        }

        // Server-initiated push notification (cmd == 0)
        if (frame.cmd == MaxCmd.REQUEST) {
            sendAck(frame.seq, frame.opcode)
            handleServerPush(frame.opcode, frame.payload)
        }
    }

    private fun handleServerPush(opcode: Int, payload: JsonObject) {
        val myId = _currentUser.value?.id ?: 0L
        when (opcode) {
            MaxOpcode.NOTIF_MESSAGE -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val msgObj = payload.obj("message") ?: return
                val parsed = MaxMappers.parseMessage(msgObj, chatId, myId, usersById) ?: return
                upsertMessage(chatId, parsed)
                updateChatFromIncomingMessage(chatId, parsed)
                if (!parsed.isOutgoing && openChatId != chatId) {
                    _incomingMessageAlerts.tryEmit(parsed)
                }
            }
            MaxOpcode.NOTIF_MARK -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val unread = payload.intOrNull("unread") ?: 0
                _chats.value = _chats.value.map {
                    if (it.id == chatId) it.copy(unreadCount = unread.coerceAtLeast(0), isLastRead = true) else it
                }
            }
            MaxOpcode.NOTIF_TYPING -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val userId = payload.longOrNull("userId") ?: 0L
                if (userId == myId) return
                val who = usersById[userId]?.firstName
                _chats.value = _chats.value.map {
                    if (it.id == chatId) it.copy(typingText = if (who != null) "$who печатает…" else "печатает…") else it
                }
                scope.launch {
                    delay(4500L)
                    _chats.value = _chats.value.map {
                        if (it.id == chatId) it.copy(typingText = null) else it
                    }
                }
            }
            MaxOpcode.NOTIF_PRESENCE -> {
                val presenceObj = payload.obj("presence") ?: payload
                val uid = payload.longOrNull("userId") ?: payload.longOrNull("id") ?: return
                val seen = MaxMappers.normalizeTimestampSec(presenceObj.longOrNull("seen") ?: 0L)
                val statusOnline = presenceObj.str("status")?.uppercase() == "ONLINE"
                usersById[uid]?.let { u ->
                    val updated = u.copy(isOnline = statusOnline, lastSeenSeconds = seen)
                    usersById[uid] = updated
                    if (uid == myId) _currentUser.value = updated
                    _chats.value = _chats.value.map { c ->
                        if (c.peerUserId == uid) c.copy(isOnline = statusOnline) else c
                    }
                }
            }
            MaxOpcode.NOTIF_CHAT -> {
                val chatObj = payload.obj("chat") ?: return
                val chat = MaxMappers.parseChat(chatObj, myId, usersById) ?: return
                upsertChat(chat)
            }
            MaxOpcode.NOTIF_MSG_DELETE -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val ids = payload.arr("messageIds")?.mapNotNull {
                    runCatching { it.jsonPrimitive.longOrNull }.getOrNull()
                }?.toSet() ?: emptySet()
                if (ids.isNotEmpty()) {
                    val map = _messagesByChat.value.toMutableMap()
                    map[chatId] = map[chatId].orEmpty().filterNot { it.id in ids }
                    _messagesByChat.value = map
                }
            }
            MaxOpcode.NOTIF_REACTION -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val msgId = payload.longOrNull("messageId") ?: return
                val msgObj = payload.obj("message")
                if (msgObj != null) {
                    MaxMappers.parseMessage(msgObj, chatId, myId, usersById)?.let { upsertMessage(chatId, it) }
                } else {
                    scope.launch { refreshChatHistory(chatId) }
                }
            }
            MaxOpcode.NOTIF_CALL -> {
                val callId = payload.str("callId") ?: payload.str("id") ?: "call_${platformEpochMillis()}"
                val callerId = payload.longOrNull("callerId") ?: payload.longOrNull("userId") ?: 0L
                val caller = usersById[callerId]
                val event = payload.str("event")?.uppercase().orEmpty()
                if (event == "HANGUP" || event == "ENDED" || event == "DECLINED") {
                    _activeCall.value = _activeCall.value?.copy(phase = MaxCallPhase.ENDED)
                    scope.launch {
                        delay(1200L)
                        _activeCall.value = null
                    }
                } else if (event == "ANSWERED" || event == "CONNECTING") {
                    _activeCall.value = _activeCall.value?.copy(
                        phase = MaxCallPhase.ACTIVE,
                        connectedAtMillis = platformEpochMillis()
                    )
                } else {
                    _activeCall.value = MaxActiveCall(
                        callId = callId,
                        peerUserId = callerId,
                        peerName = payload.str("callerName") ?: caller?.fullName ?: "Звонок MAX",
                        peerAvatarUrl = caller?.avatarUrl,
                        isOutgoing = false,
                        isVideo = payload.boolOrNull("isVideo") ?: false,
                        phase = MaxCallPhase.INCOMING_RINGING,
                        callToken = payload.str("token").orEmpty(),
                        joinLink = payload.str("joinLink").orEmpty(),
                        endpointUrl = payload.str("endpoint").orEmpty()
                    )
                }
            }
        }
    }

    // --- Authentication Flows (Phone + SMS, QR Web Auth, 2FA, Registration) ---

    fun retryConnectionNow() {
        reconnectAttempt = 0
        lastConnectionError = null
        connectSocket()
    }

    private suspend fun ensureTcpHandshakeReady(maxWaitMs: Long = 16_000L): Boolean {
        if (transportMode != TransportMode.TCP_BINARY) {
            transportMode = TransportMode.TCP_BINARY
            reconnectAttempt = 0
            lastConnectionError = null
            connectSocket()
        } else if (!handshakeCompleted && !isConnecting && !isSocketOpen) {
            reconnectAttempt = 0
            lastConnectionError = null
            connectSocket()
        }

        var waitedMs = 0L
        var retriedAfterDrop = false
        while (!handshakeCompleted && waitedMs < maxWaitMs) {
            if (!isConnecting && !isSocketOpen) {
                if (!retriedAfterDrop) {
                    retriedAfterDrop = true
                    reconnectAttempt = 0
                    connectSocket()
                } else {
                    break
                }
            }
            delay(120L)
            waitedMs += 120L
        }
        return handshakeCompleted
    }

    fun requestSmsCode(phoneNumber: String) {
        val cleanPhone = SharedFormatting.sanitizePhoneDigits(phoneNumber)
        if (cleanPhone.length < 7) {
            _errors.tryEmit("Введите корректный номер телефона")
            return
        }
        qrPollJob?.cancel()
        pendingQrAuthOnOpen = false
        scope.launch {
            if (!ensureTcpHandshakeReady()) {
                val detail = lastConnectionError?.takeIf { it.isNotBlank() }
                _errors.tryEmit(
                    if (detail != null) "Не удалось подключиться к серверу MAX ($detail)"
                    else "Не удалось установить соединение с сервером MAX"
                )
                return@launch
            }
            val authPayload = buildJsonObject {
                put("phone", JsonPrimitive(cleanPhone))
                put("type", JsonPrimitive("START_AUTH"))
                put("language", JsonPrimitive(platformDeviceProfile().locale))
            }
            var res = sendRequest(MaxOpcode.AUTH_REQUEST, authPayload)
            val firstErr = res.exceptionOrNull()?.message.orEmpty()
            if (res.isFailure && (
                    firstErr.contains("разорвано", ignoreCase = true) ||
                        firstErr.contains("отправки", ignoreCase = true) ||
                        firstErr.contains("Нет подключения", ignoreCase = true)
                    )
            ) {
                handshakeCompleted = false
                isSocketOpen = false
                if (ensureTcpHandshakeReady(12_000L)) {
                    res = sendRequest(MaxOpcode.AUTH_REQUEST, authPayload)
                }
            }
            res.onSuccess { p ->
                val verifyToken = p.str("token").orEmpty()
                if (verifyToken.isBlank()) {
                    _errors.tryEmit("Сервер не вернул токен подтверждения")
                    return@onSuccess
                }
                val codeLen = p.intOrNull("codeLength") ?: 6
                val retryAfter = p.intOrNull("requestMaxDuration") ?: p.intOrNull("retryAfter") ?: 60
                _authStage.value = MaxAuthStage.WaitSmsCode(
                    phone = cleanPhone,
                    verifyToken = verifyToken,
                    codeLength = codeLen,
                    timeoutSeconds = retryAfter,
                    attemptMillis = platformEpochMillis()
                )
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось отправить код")
            }
        }
    }

    fun resendSmsCode() {
        val stage = _authStage.value as? MaxAuthStage.WaitSmsCode ?: return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.AUTH_REQUEST,
                buildJsonObject {
                    put("token", JsonPrimitive(stage.verifyToken))
                    put("type", JsonPrimitive("RESEND"))
                }
            )
            res.onSuccess { p ->
                val nextToken = p.str("token") ?: stage.verifyToken
                _authStage.value = stage.copy(
                    verifyToken = nextToken,
                    attemptMillis = platformEpochMillis()
                )
            }.onFailure {
                _errors.tryEmit(it.message ?: "Не удалось запросить код повторно")
            }
        }
    }

    fun submitSmsCode(code: String) {
        val stage = _authStage.value as? MaxAuthStage.WaitSmsCode ?: return
        val cleanCode = code.filter { it.isDigit() }
        if (cleanCode.isBlank()) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.AUTH,
                buildJsonObject {
                    put("token", JsonPrimitive(stage.verifyToken))
                    put("verifyCode", JsonPrimitive(cleanCode))
                    put("authTokenType", JsonPrimitive("CHECK_CODE"))
                }
            )
            res.onSuccess { p ->
                handleAuthTokenResponse(p)
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Неверный код подтверждения")
            }
        }
    }

    fun startQrAuth() {
        qrPollJob?.cancel()
        scope.launch {
            if (transportMode == TransportMode.WEBSOCKET_WEB && handshakeCompleted) {
                requestQrCodeOnCurrentWebSocket()
            } else {
                pendingQrAuthOnOpen = true
                transportMode = TransportMode.WEBSOCKET_WEB
                reconnectAttempt = 0
                connectSocket()
            }
        }
    }

    private suspend fun requestQrCodeOnCurrentWebSocket() {
        val res = sendRequest(MaxOpcode.QR_AUTH_REQUEST, buildJsonObject { })
        res.onSuccess { p ->
            val qrLink = p.str("qrLink") ?: p.str("url").orEmpty()
            val trackId = p.str("trackId").orEmpty()
            val intervalMs = (p.longOrNull("pollingInterval") ?: 3000L).coerceAtLeast(1500L)
            val expiresAt = p.longOrNull("expiresAt") ?: (platformEpochMillis() + 180_000L)
            if (qrLink.isBlank() || trackId.isBlank()) {
                _errors.tryEmit("Не удалось получить QR-код от MAX")
                return@onSuccess
            }
            _authStage.value = MaxAuthStage.WaitQrCode(
                qrLink = qrLink,
                trackId = trackId,
                pollingIntervalMs = intervalMs,
                expiresAtMillis = expiresAt
            )
            startQrPolling(trackId, intervalMs)
        }.onFailure { err ->
            _errors.tryEmit(err.message ?: "Ошибка запроса QR-кода")
        }
    }

    private fun startQrPolling(trackId: String, intervalMs: Long) {
        qrPollJob?.cancel()
        qrPollJob = scope.launch {
            while (_authStage.value is MaxAuthStage.WaitQrCode) {
                delay(intervalMs)
                if (_authStage.value !is MaxAuthStage.WaitQrCode) break
                val pollRes = sendRequest(
                    MaxOpcode.QR_AUTH_POLL,
                    buildJsonObject { put("trackId", JsonPrimitive(trackId)) }
                )
                pollRes.onSuccess { p ->
                    val statusObj = p.obj("status")
                    val loginAvail = statusObj?.boolOrNull("loginAvailable") ?: false
                    val tokenAttrs = p.obj("tokenAttrs")
                    val directToken = tokenAttrs?.obj("LOGIN")?.str("token") ?: p.str("token")
                    if (!directToken.isNullOrBlank()) {
                        performTokenLogin(directToken)
                        return@launch
                    } else if (loginAvail) {
                        val confirmRes = sendRequest(
                            MaxOpcode.AUTH_CONFIRM_TRACK,
                            buildJsonObject { put("trackId", JsonPrimitive(trackId)) }
                        )
                        confirmRes.onSuccess { cp ->
                            val tok = cp.obj("tokenAttrs")?.obj("LOGIN")?.str("token") ?: cp.str("token")
                            if (!tok.isNullOrBlank()) {
                                performTokenLogin(tok)
                                return@launch
                            } else {
                                handleAuthTokenResponse(cp)
                            }
                        }
                    }
                }
            }
        }
    }

    fun switchToPhoneAuth() {
        qrPollJob?.cancel()
        pendingQrAuthOnOpen = false
        _authStage.value = MaxAuthStage.WaitPhoneNumber
        if (transportMode != TransportMode.TCP_BINARY) {
            transportMode = TransportMode.TCP_BINARY
            reconnectAttempt = 0
            connectSocket()
        }
    }

    fun submitTwoFactorPassword(password: String) {
        val stage = _authStage.value as? MaxAuthStage.WaitTwoFactor ?: return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.TWO_FA_AUTH,
                buildJsonObject {
                    put("password", JsonPrimitive(password))
                    if (stage.trackId.isNotBlank()) put("trackId", JsonPrimitive(stage.trackId))
                }
            )
            res.onSuccess { handleAuthTokenResponse(it) }
                .onFailure { _errors.tryEmit(it.message ?: "Неверный пароль") }
        }
    }

    fun submitRegistration(firstName: String, lastName: String) {
        val stage = _authStage.value as? MaxAuthStage.WaitRegistration ?: return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.REGISTER_AUTH,
                buildJsonObject {
                    put("firstName", JsonPrimitive(firstName.trim()))
                    if (lastName.isNotBlank()) put("lastName", JsonPrimitive(lastName.trim()))
                    if (stage.token.isNotBlank()) put("token", JsonPrimitive(stage.token))
                    put("tokenType", JsonPrimitive("REGISTER"))
                }
            )
            res.onSuccess { handleAuthTokenResponse(it) }
                .onFailure { _errors.tryEmit(it.message ?: "Не удалось завершить регистрацию") }
        }
    }

    private suspend fun handleAuthTokenResponse(payload: JsonObject) {
        val tokenAttrs = payload.obj("tokenAttrs")
        val loginToken = tokenAttrs?.obj("LOGIN")?.str("token") ?: payload.str("loginToken")
        if (!loginToken.isNullOrBlank()) {
            performTokenLogin(loginToken)
            return
        }
        val registerToken = tokenAttrs?.obj("REGISTER")?.str("token")
        if (!registerToken.isNullOrBlank()) {
            _authStage.value = MaxAuthStage.WaitRegistration(token = registerToken)
            return
        }
        val passwordHint = payload.str("passwordHint")
        val needPassword = payload.boolOrNull("passwordRequired") ?: false
        if (needPassword || passwordHint != null) {
            _authStage.value = MaxAuthStage.WaitTwoFactor(
                hint = passwordHint.orEmpty(),
                trackId = payload.str("trackId").orEmpty()
            )
            return
        }
        val fallbackToken = payload.str("token")
        if (!fallbackToken.isNullOrBlank()) {
            performTokenLogin(fallbackToken)
        } else {
            _errors.tryEmit("Неизвестный ответ авторизации MAX")
        }
    }

    private suspend fun performTokenLogin(token: String): Result<JsonObject> {
        qrPollJob?.cancel()
        val res = sendRequest(MaxOpcode.LOGIN, MaxPacketCodec.buildLoginPayload(token, interactive = true))
        return res.onSuccess { payload ->
            storage.putString(slotKey(KEY_AUTH_TOKEN), token)
            applyLoginOrSyncPayload(payload)
            _authStage.value = MaxAuthStage.Ready
            _connectionStatus.value = MaxConnectionStatus.READY
            fetchFolders()
            fetchContacts()
            fetchStories()
        }
    }

    private fun applyLoginOrSyncPayload(payload: JsonObject) {
        val profileObj = payload.obj("profile")
        val contactInProfile = profileObj?.obj("contact") ?: profileObj
        val me = contactInProfile?.let { MaxMappers.parseUser(it, _currentUser.value) }
        if (me != null) {
            usersById[me.id] = me
            _currentUser.value = me
        }
        val myId = _currentUser.value?.id ?: 0L

        payload.arr("contacts")?.forEach { el ->
            el.asObjOrNull()?.let { cObj ->
                MaxMappers.parseUser(cObj, usersById[cObj.longOrNull("id") ?: -1L])?.let { u ->
                    usersById[u.id] = u
                }
            }
        }
        _contacts.value = usersById.values.filter { it.id != myId && it.isContact }

        val parsedChats = payload.arr("chats")?.mapNotNull { el ->
            el.asObjOrNull()?.let { MaxMappers.parseChat(it, myId, usersById) }
        }.orEmpty()

        if (parsedChats.isNotEmpty()) {
            _chats.value = sortChats(parsedChats)
        }
        saveCachedSnapshot()
    }

    fun logout() {
        scope.launch {
            runCatching { sendRequest(MaxOpcode.LOGOUT, buildJsonObject { }) }
            storage.remove(slotKey(KEY_AUTH_TOKEN))
            storage.remove(slotKey(KEY_SNAPSHOT))
            usersById.clear()
            _currentUser.value = null
            _chats.value = emptyList()
            _messagesByChat.value = emptyMap()
            _folders.value = emptyList()
            _stories.value = emptyList()
            _contacts.value = emptyList()
            _authStage.value = MaxAuthStage.WaitPhoneNumber
            if (transportMode != TransportMode.TCP_BINARY) {
                transportMode = TransportMode.TCP_BINARY
                reconnectAttempt = 0
                connectSocket()
            }
        }
    }

    // --- Chats & Messages ---

    fun setOpenChat(chatId: Long?) {
        openChatId = chatId
        if (chatId != null) {
            scope.launch {
                refreshChatHistory(chatId)
                markChatRead(chatId)
            }
        }
    }

    suspend fun refreshChats() {
        val res = sendRequest(
            MaxOpcode.GET_CHATS,
            buildJsonObject {
                put("marker", JsonPrimitive(0))
                put("count", JsonPrimitive(60))
            }
        )
        res.onSuccess { p ->
            val myId = _currentUser.value?.id ?: 0L
            val parsed = p.arr("chats")?.mapNotNull { el ->
                el.asObjOrNull()?.let { MaxMappers.parseChat(it, myId, usersById) }
            }.orEmpty()
            if (parsed.isNotEmpty()) {
                _chats.value = sortChats(parsed)
                saveCachedSnapshot()
            }
        }
    }

    suspend fun refreshChatHistory(chatId: Long, fromMillis: Long = platformEpochMillis()) {
        val res = sendRequest(
            MaxOpcode.CHAT_HISTORY,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("from", JsonPrimitive(fromMillis))
                put("forward", JsonPrimitive(0))
                put("backward", JsonPrimitive(50))
                put("getMessages", JsonPrimitive(true))
            }
        )
        res.onSuccess { p ->
            val myId = _currentUser.value?.id ?: 0L
            p.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj)?.let { usersById[it.id] = it }
                }
            }
            val parsed = p.arr("messages")?.mapNotNull { el ->
                el.asObjOrNull()?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
            }.orEmpty().sortedBy { it.timestampSec }

            val map = _messagesByChat.value.toMutableMap()
            map[chatId] = parsed
            _messagesByChat.value = map
        }
    }

    fun sendTextMessage(
        chatId: Long,
        text: String,
        replyToMessageId: Long? = null,
        silent: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = clean,
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true
        )
        upsertMessage(chatId, optimistic)

        scope.launch {
            val messageObj = buildJsonObject {
                put("text", JsonPrimitive(clean))
                put("cid", JsonPrimitive(cid))
                put("elements", JsonArray(emptyList()))
                put("attaches", JsonArray(emptyList()))
                if (replyToMessageId != null && replyToMessageId > 0L) {
                    put("link", buildJsonObject {
                        put("type", JsonPrimitive("REPLY"))
                        put("messageId", JsonPrimitive(replyToMessageId.toString()))
                    })
                }
            }
            val res = sendRequest(
                MaxOpcode.MSG_SEND,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("message", messageObj)
                    put("notify", JsonPrimitive(!silent))
                }
            )
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                replaceOptimisticMessage(chatId, cid, serverMsg ?: optimistic.copy(isSending = false))
            }.onFailure { err ->
                replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit(err.message ?: "Ошибка отправки")
            }
        }
    }

    fun sendAttachmentBytes(
        chatId: Long,
        kind: String, // "PHOTO", "VIDEO", "AUDIO", "FILE"
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String = ""
    ) {
        scope.launch {
            val uploadOpcode = when (kind) {
                "PHOTO" -> MaxOpcode.PHOTO_UPLOAD
                "VIDEO" -> MaxOpcode.VIDEO_UPLOAD
                "AUDIO" -> MaxOpcode.AUDIO_UPLOAD
                else -> MaxOpcode.FILE_UPLOAD
            }
            val initRes = sendRequest(
                uploadOpcode,
                buildJsonObject { put("count", JsonPrimitive(1)) }
            )
            val initPayload = initRes.getOrElse {
                _errors.tryEmit(it.message ?: "Ошибка подготовки загрузки")
                return@launch
            }
            val uploadUrl = initPayload.str("url")
                ?: initPayload.arr("info")?.firstOrNull()?.asObjOrNull()?.str("url")
            if (uploadUrl.isNullOrBlank()) {
                _errors.tryEmit("Сервер MAX не вернул URL загрузки")
                return@launch
            }
            val uploadedBody = platformHttpUpload(
                uploadUrl = uploadUrl,
                fieldName = "file",
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes
            )
            if (uploadedBody == null) {
                _errors.tryEmit("Не удалось загрузить файл на сервер MAX")
                return@launch
            }

            val parsedUpload = runCatching {
                MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), uploadedBody)
            }.getOrNull()

            val attachJson = when (kind) {
                "PHOTO" -> buildJsonObject {
                    put("_type", JsonPrimitive("PHOTO"))
                    val token = parsedUpload?.obj("photos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                        ?: parsedUpload?.str("token").orEmpty()
                    if (token.isNotBlank()) put("photoToken", JsonPrimitive(token))
                }
                "VIDEO" -> buildJsonObject {
                    put("_type", JsonPrimitive("VIDEO"))
                    val vidId = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()?.longOrNull("videoId") ?: 0L
                    put("videoId", JsonPrimitive(vidId))
                }
                "AUDIO" -> buildJsonObject {
                    put("_type", JsonPrimitive("AUDIO"))
                    val audId = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()?.longOrNull("audioId") ?: 0L
                    put("audioId", JsonPrimitive(audId))
                }
                else -> buildJsonObject {
                    put("_type", JsonPrimitive("FILE"))
                    val fileId = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()?.longOrNull("fileId") ?: 0L
                    put("fileId", JsonPrimitive(fileId))
                    put("name", JsonPrimitive(fileName))
                }
            }

            val cid = -Random.nextLong(100_000L, 9_999_999_999L)
            val msgObj = buildJsonObject {
                put("text", JsonPrimitive(caption))
                put("cid", JsonPrimitive(cid))
                put("elements", JsonArray(emptyList()))
                put("attaches", buildJsonArray { add(attachJson) })
            }
            val sendRes = sendRequest(
                MaxOpcode.MSG_SEND,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("message", msgObj)
                    put("notify", JsonPrimitive(true))
                }
            )
            sendRes.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                p.obj("message")?.let {
                    MaxMappers.parseMessage(it, chatId, myId, usersById)?.let { m ->
                        upsertMessage(chatId, m)
                        updateChatFromIncomingMessage(chatId, m)
                    }
                }
            }.onFailure {
                _errors.tryEmit(it.message ?: "Ошибка отправки медиа")
            }
        }
    }

    fun editMessage(chatId: Long, messageId: Long, newText: String) {
        scope.launch {
            val res = sendRequest(
                MaxOpcode.MSG_EDIT,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    put("text", JsonPrimitive(newText.trim()))
                    put("elements", JsonArray(emptyList()))
                    put("attaches", JsonArray(emptyList()))
                }
            )
            res.onSuccess {
                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = map[chatId].orEmpty().map {
                    if (it.id == messageId) it.copy(text = newText.trim(), isEdited = true) else it
                }
                _messagesByChat.value = map
            }.onFailure { _errors.tryEmit(it.message ?: "Ошибка редактирования") }
        }
    }

    fun deleteMessages(chatId: Long, messageIds: List<Long>, forMe: Boolean = false) {
        scope.launch {
            val res = sendRequest(
                MaxOpcode.MSG_DELETE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageIds", buildJsonArray { messageIds.forEach { add(JsonPrimitive(it)) } })
                    put("forMe", JsonPrimitive(forMe))
                }
            )
            res.onSuccess {
                val map = _messagesByChat.value.toMutableMap()
                val delSet = messageIds.toSet()
                map[chatId] = map[chatId].orEmpty().filterNot { it.id in delSet }
                _messagesByChat.value = map
            }
        }
    }

    fun toggleReaction(chatId: Long, messageId: Long, emoji: String) {
        val current = _messagesByChat.value[chatId].orEmpty().firstOrNull { it.id == messageId }
        val alreadyChosen = current?.reactions?.any { it.emoji == emoji && it.isChosen } == true
        scope.launch {
            val opcode = if (alreadyChosen) MaxOpcode.MSG_REACTION_REMOVE else MaxOpcode.MSG_REACTION_SET
            sendRequest(
                opcode,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("reaction", buildJsonObject {
                        put("reactionType", JsonPrimitive("EMOJI"))
                        put("id", JsonPrimitive(emoji))
                    })
                }
            ).onSuccess {
                refreshChatHistory(chatId)
            }
        }
    }

    fun forwardMessage(fromChatId: Long, toChatId: Long, message: MaxMessage) {
        scope.launch {
            val cid = -Random.nextLong(100_000L, 9_999_999_999L)
            val res = sendRequest(
                MaxOpcode.MSG_SEND,
                buildJsonObject {
                    put("chatId", JsonPrimitive(toChatId))
                    put("message", buildJsonObject {
                        put("text", JsonPrimitive(message.text))
                        put("cid", JsonPrimitive(cid))
                        put("link", buildJsonObject {
                            put("type", JsonPrimitive("FORWARD"))
                            put("chatId", JsonPrimitive(fromChatId))
                            put("messageId", JsonPrimitive(message.id.toString()))
                        })
                    })
                    put("notify", JsonPrimitive(true))
                }
            )
            res.onSuccess {
                val myId = _currentUser.value?.id ?: 0L
                it.obj("message")?.let { mObj ->
                    MaxMappers.parseMessage(mObj, toChatId, myId, usersById)?.let { parsed ->
                        upsertMessage(toChatId, parsed)
                        updateChatFromIncomingMessage(toChatId, parsed)
                    }
                }
            }
        }
    }

    fun sendTyping(chatId: Long) {
        scope.launch {
            sendRequest(
                MaxOpcode.MSG_TYPING,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("type", JsonPrimitive("TEXT"))
                }
            )
        }
    }

    fun markChatRead(chatId: Long) {
        val lastId = _messagesByChat.value[chatId].orEmpty().lastOrNull()?.id ?: 0L
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_MARK_READ,
                buildJsonObject {
                    put("type", JsonPrimitive("READ_MESSAGE"))
                    put("chatId", JsonPrimitive(chatId))
                    put("mark", JsonPrimitive(platformEpochMillis()))
                    if (lastId > 0L) put("messageId", JsonPrimitive(lastId.toString()))
                }
            )
            _chats.value = _chats.value.map {
                if (it.id == chatId) it.copy(unreadCount = 0) else it
            }
        }
    }

    fun togglePinChat(chatId: Long, pinned: Boolean) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("pinned", JsonPrimitive(pinned))
                }
            )
            _chats.value = sortChats(_chats.value.map {
                if (it.id == chatId) it.copy(isPinned = pinned) else it
            })
        }
    }

    fun toggleMuteChat(chatId: Long, muted: Boolean) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("dontDisturbUntil", JsonPrimitive(if (muted) -1L else 0L))
                }
            )
            _chats.value = _chats.value.map {
                if (it.id == chatId) it.copy(isMuted = muted) else it
            }
        }
    }

    fun toggleArchiveChat(chatId: Long, archived: Boolean) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("archived", JsonPrimitive(archived))
                }
            )
            _chats.value = _chats.value.map {
                if (it.id == chatId) it.copy(isArchived = archived) else it
            }
        }
    }

    fun deleteChat(chatId: Long) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_DELETE,
                buildJsonObject { put("chatId", JsonPrimitive(chatId)) }
            ).onSuccess {
                _chats.value = _chats.value.filterNot { it.id == chatId }
            }
        }
    }

    fun createGroupOrChannel(title: String, isChannel: Boolean, memberIds: List<Long> = emptyList()) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_CREATE,
                buildJsonObject {
                    put("title", JsonPrimitive(title.trim()))
                    put("type", JsonPrimitive(if (isChannel) "CHANNEL" else "CHAT"))
                    put("participants", buildJsonArray { memberIds.forEach { add(JsonPrimitive(it)) } })
                }
            ).onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                p.obj("chat")?.let { cObj ->
                    MaxMappers.parseChat(cObj, myId, usersById)?.let { upsertChat(it) }
                }
            }.onFailure { _errors.tryEmit(it.message ?: "Не удалось создать чат") }
        }
    }

    suspend fun searchChatsAndUsers(query: String): List<MaxChat> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val res = sendRequest(
            MaxOpcode.PUBLIC_SEARCH,
            buildJsonObject {
                put("query", JsonPrimitive(q))
                put("count", JsonPrimitive(20))
            }
        )
        val payload = res.getOrNull() ?: return emptyList()
        val myId = _currentUser.value?.id ?: 0L
        val chats = payload.arr("chats")?.mapNotNull { el ->
            el.asObjOrNull()?.let { MaxMappers.parseChat(it, myId, usersById) }
        }.orEmpty()
        val contacts = payload.arr("contacts")?.mapNotNull { el ->
            el.asObjOrNull()?.let { MaxMappers.parseUser(it) }
        }.orEmpty().map { u ->
            usersById[u.id] = u
            MaxChat(
                id = u.id,
                title = u.fullName,
                kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                avatarUrl = u.avatarUrl,
                peerUserId = u.id,
                isOnline = u.isOnline
            )
        }
        return (chats + contacts).distinctBy { it.id }
    }

    // --- Contacts, Profile, Folders, Stories, Sessions ---

    fun fetchContacts() {
        scope.launch {
            sendRequest(
                MaxOpcode.GET_CONTACTS,
                buildJsonObject { put("count", JsonPrimitive(100)) }
            ).onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                val parsed = p.arr("contacts")?.mapNotNull { el ->
                    el.asObjOrNull()?.let { MaxMappers.parseUser(it) }
                }.orEmpty()
                parsed.forEach { usersById[it.id] = it }
                _contacts.value = parsed.filter { it.id != myId }
            }
        }
    }

    fun updateProfile(firstName: String, lastName: String, bio: String) {
        scope.launch {
            sendRequest(
                MaxOpcode.PROFILE_UPDATE,
                buildJsonObject {
                    put("firstName", JsonPrimitive(firstName.trim()))
                    put("lastName", JsonPrimitive(lastName.trim()))
                    put("description", JsonPrimitive(bio.trim()))
                }
            ).onSuccess {
                _currentUser.value = _currentUser.value?.copy(
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    bio = bio.trim()
                )
                saveCachedSnapshot()
            }.onFailure { _errors.tryEmit(it.message ?: "Не удалось обновить профиль") }
        }
    }

    fun fetchFolders() {
        scope.launch {
            sendRequest(
                MaxOpcode.FOLDERS_GET,
                buildJsonObject { put("folderSync", JsonPrimitive(0)) }
            ).onSuccess { p ->
                val list = p.arr("folders")?.mapNotNull { el ->
                    el.asObjOrNull()?.let { MaxMappers.parseFolder(it) }
                }.orEmpty()
                _folders.value = list
                saveCachedSnapshot()
            }
        }
    }

    fun createFolder(title: String) {
        val id = "folder_${platformEpochMillis()}"
        scope.launch {
            sendRequest(
                MaxOpcode.FOLDER_UPDATE,
                buildJsonObject {
                    put("id", JsonPrimitive(id))
                    put("title", JsonPrimitive(title.trim()))
                }
            ).onSuccess {
                _folders.value = _folders.value + MaxFolder(id = id, title = title.trim())
                saveCachedSnapshot()
            }
        }
    }

    fun fetchStories() {
        scope.launch {
            sendRequest(MaxOpcode.STORIES_FEED, buildJsonObject { }).onSuccess { p ->
                val list = (p.arr("stories") ?: p.arr("items"))?.mapNotNull { el ->
                    el.asObjOrNull()?.let { MaxMappers.parseStory(it, usersById) }
                }.orEmpty()
                _stories.value = list
            }
        }
    }

    suspend fun fetchSessions(): List<MaxSession> {
        val res = sendRequest(MaxOpcode.SESSIONS_INFO, buildJsonObject { })
        val p = res.getOrNull() ?: return emptyList()
        return p.arr("sessions")?.mapNotNull { el ->
            el.asObjOrNull()?.let { MaxMappers.parseSession(it) }
        }.orEmpty()
    }

    fun closeSession(sessionId: Long) {
        scope.launch {
            sendRequest(
                MaxOpcode.SESSION_CLOSE,
                buildJsonObject { put("sessionId", JsonPrimitive(sessionId)) }
            )
        }
    }

    // --- Calls (MAX Call Token & Signaling) ---

    fun startCall(peerUserId: Long, peerName: String, peerAvatarUrl: String?, isVideo: Boolean) {
        val callId = "maxcall_${platformEpochMillis()}"
        _activeCall.value = MaxActiveCall(
            callId = callId,
            peerUserId = peerUserId,
            peerName = peerName,
            peerAvatarUrl = peerAvatarUrl,
            isOutgoing = true,
            isVideo = isVideo,
            phase = MaxCallPhase.OUTGOING_RINGING
        )
        scope.launch {
            val tokenRes = sendRequest(
                MaxOpcode.CALL_TOKEN,
                buildJsonObject {
                    put("userId", JsonPrimitive(peerUserId))
                    put("isVideo", JsonPrimitive(isVideo))
                }
            )
            tokenRes.onSuccess { p ->
                val token = p.str("token").orEmpty()
                val joinLink = p.str("joinLink") ?: p.str("url").orEmpty()
                val endpoint = p.str("endpoint").orEmpty()
                _activeCall.value = _activeCall.value?.copy(
                    callToken = token,
                    joinLink = joinLink,
                    endpointUrl = endpoint,
                    phase = MaxCallPhase.CONNECTING
                )
                sendRequest(
                    MaxOpcode.CALL_START,
                    buildJsonObject {
                        put("callId", JsonPrimitive(callId))
                        put("userId", JsonPrimitive(peerUserId))
                        put("isVideo", JsonPrimitive(isVideo))
                    }
                )
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось инициализировать звонок MAX")
                endCall()
            }
        }
    }

    fun acceptIncomingCall() {
        val current = _activeCall.value ?: return
        _activeCall.value = current.copy(
            phase = MaxCallPhase.ACTIVE,
            connectedAtMillis = platformEpochMillis()
        )
        scope.launch {
            sendRequest(
                MaxOpcode.CALL_ANSWER,
                buildJsonObject { put("callId", JsonPrimitive(current.callId)) }
            )
        }
    }

    fun endCall() {
        val current = _activeCall.value ?: return
        _activeCall.value = current.copy(phase = MaxCallPhase.ENDED)
        scope.launch {
            sendRequest(
                MaxOpcode.CALL_HANGUP,
                buildJsonObject { put("callId", JsonPrimitive(current.callId)) }
            )
            delay(800L)
            if (_activeCall.value?.callId == current.callId) {
                _activeCall.value = null
            }
        }
    }

    fun markCallActiveLocal() {
        _activeCall.value = _activeCall.value?.copy(
            phase = MaxCallPhase.ACTIVE,
            connectedAtMillis = platformEpochMillis()
        )
    }

    fun userById(userId: Long): MaxUser? = usersById[userId]

    // --- Swift / iOS Friendly Observers ---

    fun watchAuthStage(callback: (MaxAuthStage) -> Unit): SharedCancellable =
        watchFlow(_authStage, callback)

    fun watchConnectionStatus(callback: (MaxConnectionStatus) -> Unit): SharedCancellable =
        watchFlow(_connectionStatus, callback)

    fun watchCurrentUser(callback: (MaxUser?) -> Unit): SharedCancellable =
        watchFlow(_currentUser, callback)

    fun watchChats(callback: (List<MaxChat>) -> Unit): SharedCancellable =
        watchFlow(_chats, callback)

    fun watchFolders(callback: (List<MaxFolder>) -> Unit): SharedCancellable =
        watchFlow(_folders, callback)

    fun watchStories(callback: (List<MaxStory>) -> Unit): SharedCancellable =
        watchFlow(_stories, callback)

    fun watchContacts(callback: (List<MaxUser>) -> Unit): SharedCancellable =
        watchFlow(_contacts, callback)

    fun watchMessagesByChat(callback: (Map<Long, List<MaxMessage>>) -> Unit): SharedCancellable =
        watchFlow(_messagesByChat, callback)

    fun watchActiveCall(callback: (MaxActiveCall?) -> Unit): SharedCancellable =
        watchFlow(_activeCall, callback)

    fun watchErrors(callback: (String) -> Unit): SharedCancellable {
        val job = scope.launch { errors.collect { callback(it) } }
        return object : SharedCancellable {
            override fun cancel() { job.cancel() }
        }
    }

    fun watchIncomingAlerts(callback: (MaxMessage) -> Unit): SharedCancellable {
        val job = scope.launch { incomingMessageAlerts.collect { callback(it) } }
        return object : SharedCancellable {
            override fun cancel() { job.cancel() }
        }
    }

    private fun <T> watchFlow(flow: StateFlow<T>, callback: (T) -> Unit): SharedCancellable {
        val job = scope.launch { flow.collect { callback(it) } }
        return object : SharedCancellable {
            override fun cancel() { job.cancel() }
        }
    }

    // --- Internal List Helpers ---

    private fun upsertMessage(chatId: Long, message: MaxMessage) {
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().toMutableList()
        val idx = list.indexOfFirst { it.id == message.id }
        if (idx >= 0) {
            list[idx] = message
        } else {
            list.add(message)
        }
        list.sortBy { it.timestampSec }
        map[chatId] = list
        _messagesByChat.value = map
    }

    private fun replaceOptimisticMessage(chatId: Long, tempId: Long, replacement: MaxMessage) {
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().toMutableList()
        val idx = list.indexOfFirst { it.id == tempId }
        if (idx >= 0) list[idx] = replacement else list.add(replacement)
        list.sortBy { it.timestampSec }
        map[chatId] = list
        _messagesByChat.value = map
    }

    private fun updateChatFromIncomingMessage(chatId: Long, msg: MaxMessage) {
        val preview = MaxMappers.formatMessagePreview(msg)
        val existing = _chats.value.firstOrNull { it.id == chatId }
        val updated = if (existing != null) {
            existing.copy(
                lastMessagePreview = preview,
                lastMessageTimestampSec = msg.timestampSec,
                isLastOutgoing = msg.isOutgoing,
                isLastRead = msg.isRead,
                unreadCount = if (!msg.isOutgoing && openChatId != chatId) existing.unreadCount + 1 else existing.unreadCount,
                orderScore = msg.timestampSec
            )
        } else {
            MaxChat(
                id = chatId,
                title = msg.senderName,
                lastMessagePreview = preview,
                lastMessageTimestampSec = msg.timestampSec,
                unreadCount = if (msg.isOutgoing) 0 else 1,
                isLastOutgoing = msg.isOutgoing,
                orderScore = msg.timestampSec
            )
        }
        upsertChat(updated)
    }

    private fun upsertChat(chat: MaxChat) {
        val list = _chats.value.toMutableList()
        val idx = list.indexOfFirst { it.id == chat.id }
        if (idx >= 0) list[idx] = chat else list.add(chat)
        _chats.value = sortChats(list)
        saveCachedSnapshot()
    }

    private fun sortChats(list: List<MaxChat>): List<MaxChat> =
        list.sortedWith(
            compareByDescending<MaxChat> { it.isPinned }
                .thenByDescending { it.lastMessageTimestampSec }
        )
}
