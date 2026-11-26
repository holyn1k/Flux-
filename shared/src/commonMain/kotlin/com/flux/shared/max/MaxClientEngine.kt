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
import kotlinx.serialization.builtins.ListSerializer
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
    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_MT_INSTANCE_ID = "mt_instance_id"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_AUTH_TRANSPORT = "auth_transport"
        private const val KEY_SNAPSHOT = "cached_snapshot"
        private const val KEY_CONFIG_HASH = "config_hash"
        private const val KEY_CALL_HISTORY = "call_history"
        private const val KEY_BLOCKED_IDS = "blocked_user_ids"
        private const val KEY_DELETED_MESSAGES = "deleted_messages_v1"
        private const val KEY_EDIT_HISTORY = "edit_history_v1"
        private const val KEY_RECENT_MESSAGES = "recent_messages_v1"
        private const val KEY_LOCAL_STORIES = "local_stories_v1"
        private const val KEY_STICKER_SETS = "cached_sticker_sets_v1"
        private const val KEY_MUTED_CHATS = "muted_chats_v1"
        private const val FLUX_CALL_SIGNAL_PREFIX = "\u2063FLUX_CALL:"
        private const val CALLS_API_URL = "https://calls.okcdn.ru/fb.do"
        private const val DEFAULT_CALLS_APP_KEY = "CBAFJIICABABABABA"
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

    private val _callHistory = MutableStateFlow<List<MaxCallRecord>>(emptyList())
    val callHistory: StateFlow<List<MaxCallRecord>> = _callHistory.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _incomingMessageAlerts = MutableSharedFlow<MaxMessage>(extraBufferCapacity = 32)
    val incomingMessageAlerts: SharedFlow<MaxMessage> = _incomingMessageAlerts.asSharedFlow()

    private val _callSignals = MutableSharedFlow<MaxCallSignal>(extraBufferCapacity = 64)
    val callSignals: SharedFlow<MaxCallSignal> = _callSignals.asSharedFlow()

    private val _stickerSets = MutableStateFlow<List<MaxStickerSet>>(emptyList())
    val stickerSets: StateFlow<List<MaxStickerSet>> = _stickerSets.asStateFlow()

    private val _voiceTranscriptions = MutableStateFlow<Map<Long, String>>(emptyMap())
    val voiceTranscriptions: StateFlow<Map<Long, String>> = _voiceTranscriptions.asStateFlow()

    private val _transcribingMessageIds = MutableStateFlow<Set<Long>>(emptySet())
    val transcribingMessageIds: StateFlow<Set<Long>> = _transcribingMessageIds.asStateFlow()

    private val _draftsByChat = MutableStateFlow<Map<Long, String>>(emptyMap())
    val draftsByChat: StateFlow<Map<Long, String>> = _draftsByChat.asStateFlow()

    private val loginSyncedStickerSetIds = LinkedHashSet<Long>()
    private val loginSyncedFavStickerIds = LinkedHashSet<Long>()
    private val loginSyncedRecentStickerIds = LinkedHashSet<Long>()

    private val usersById = LinkedHashMap<Long, MaxUser>()
    private val chatParticipantIds = LinkedHashMap<Long, List<Long>>()
    private val chatParticipantReadMarks = LinkedHashMap<Long, LinkedHashMap<Long, Long>>()
    private val chatPeerReadMarks = LinkedHashMap<Long, Long>()
    private val localReadMarkByChat = LinkedHashMap<Long, Long>()
    private val localMutedOverrideByChat = LinkedHashMap<Long, Boolean>()
    private val deletedMessagesByChat = LinkedHashMap<Long, LinkedHashMap<Long, MaxMessage>>()
    private val editHistoryByChat = LinkedHashMap<Long, LinkedHashMap<Long, MutableList<MaxMessageEditVersion>>>()
    private val notifiedIncomingMsgIds = LinkedHashSet<Long>()
    private val lastSeenChatMsgId = LinkedHashMap<Long, Long>()
    private val pendingResponses = LinkedHashMap<Int, CompletableDeferred<Result<JsonObject>>>()
    private val pendingIncomingCallOffers = LinkedHashMap<String, MaxCallSignal>()

    private var callSignalingWs: PlatformWebSocket? = null
    private var isCallSignalingWsOpen = false
    private var callSignalingSeq = 0
    private var activeCallConversationId = ""
    private var activeCallSessionKey = ""
    private var activeCallSelfCallsUserId: Long = 0L
    private var activeCallPeerCallsUserId: Long = 0L
    private var activeCallPeerDeviceIdx: Int = 0
    private var serverCallsApiUrl: String = CALLS_API_URL
    private var serverCallsAppKey: String = DEFAULT_CALLS_APP_KEY
    private val pendingCallSignalingFrames = mutableListOf<String>()
    private val probedBotWebApps = HashSet<Long>()

    private var seqCounter = 0
    private var started = false
    private var isSocketOpen = false
    private var isConnecting = false
    private var handshakeCompleted = false
    private var callsSeed: Long? = null
    private var clientSessionId: Int = Random.nextInt(1, 71)
    private var activeSlotPrefix = "default"
    private var transportMode = MaxTransportKind.TCP_BINARY
    private var strategyIndex = 0
    private var qrStrategyIndex = 0
    private var activeProfileOverride: MaxDeviceProfile? = null
    private var activeBinaryVer: Int = MaxEndpoints.PROTOCOL_VERSION
    private var connectionGeneration = 0
    private var pendingQrAuthOnOpen = false
    private var lastConnectionError: String? = null
    private var pingJob: Job? = null
    private var realtimeSyncJob: Job? = null
    private var isRealtimeSyncInFlight: Boolean = false
    private var qrPollJob: Job? = null
    private var reconnectJob: Job? = null
    private var saveRecentMessagesJob: Job? = null
    private var reconnectAttempt = 0
    private var consecutiveHandshakeFailures = 0
    private var consecutiveLoginFailures = 0
    private var lastFrameReceivedMs = 0L
    private var lastStickerSyncMs = 0L
    private var stickerFetchInFlight = false
    private var lastOpenChatKnownMsgId: Long = 0L
    private var vpnBypassEnabledState: Boolean? = null
    private var privacyHideTyping: Boolean = false
    private var privacyGhostRead: Boolean = false
    private var privacyKeepDeletedMessages: Boolean = false
    private var privacyKeepEditHistory: Boolean = false
    private var openChatId: Long? = null
    private var isAppInForeground: Boolean = true
    private var serverStoriesApiUrl: String? = null
    private var storiesFeedUnsupported: Boolean = false

    fun setAppInForeground(inForeground: Boolean) {
        val wasForeground = isAppInForeground
        isAppInForeground = inForeground
        if (inForeground && !wasForeground) {
            ensureConnectedNow()
            if (isSocketOpen && handshakeCompleted && _authStage.value == MaxAuthStage.Ready &&
                realtimeSyncJob?.isActive != true
            ) {
                startRealtimeSyncLoop()
            }
            val cid = openChatId
            if (cid != null && !privacyGhostRead) {
                markChatRead(cid)
            }
        }
    }

    fun hasSavedAuthToken(): Boolean {
        val t = storage.getString(slotKey(KEY_AUTH_TOKEN))
        return !t.isNullOrBlank()
    }

    fun ensureConnectedNow() {
        if (!started) return
        scope.launch {
            val idleMs = if (lastFrameReceivedMs > 0L) platformEpochMillis() - lastFrameReceivedMs else 0L
            if (!isSocketOpen && !isConnecting) {
                reconnectAttempt = 0
                connectSocket()
            } else if (isSocketOpen && handshakeCompleted && idleMs > 40_000L) {
                val res = sendRequest(
                    MaxOpcode.PING,
                    buildJsonObject { put("interactive", JsonPrimitive(isAppInForeground)) }
                )
                if (res.isFailure) {
                    val afterIdleMs = if (lastFrameReceivedMs > 0L) platformEpochMillis() - lastFrameReceivedMs else 60_000L
                    if (afterIdleMs > 55_000L) {
                        closeActiveSockets()
                        handleDisconnect("background resume ping failed")
                    }
                }
            }
        }
    }

    fun keepAliveTick() {
        if (!started) return
        // Foreground heartbeat & sync loops already maintain the connection; avoid duplicate pings
        if (isAppInForeground && isSocketOpen && handshakeCompleted) return
        scope.launch {
            if (!isSocketOpen && !isConnecting) {
                reconnectAttempt = 0
                connectSocket()
            } else if (isSocketOpen && handshakeCompleted) {
                val res = sendRequest(
                    MaxOpcode.PING,
                    buildJsonObject { put("interactive", JsonPrimitive(false)) }
                )
                if (res.isFailure) {
                    val idleMs = if (lastFrameReceivedMs > 0L) platformEpochMillis() - lastFrameReceivedMs else 60_000L
                    if (idleMs > 55_000L) {
                        closeActiveSockets()
                        handleDisconnect("background watchdog ping failed")
                    }
                } else if (!isAppInForeground && _authStage.value == MaxAuthStage.Ready) {
                    runCatching { refreshChats() }
                }
            }
        }
    }

    fun setVpnBypassEnabled(enabled: Boolean) {
        val prev = vpnBypassEnabledState
        vpnBypassEnabledState = enabled
        platformSetVpnBypassEnabled(enabled)
        if (prev != null && prev != enabled && started) {
            retryConnectionNow()
        }
    }

    fun setPrivacyFlags(hideTyping: Boolean, ghostRead: Boolean) {
        privacyHideTyping = hideTyping
        privacyGhostRead = ghostRead
    }

    fun setKeepDeletedMessages(enabled: Boolean) {
        privacyKeepDeletedMessages = enabled
        if (enabled) {
            scheduleSaveRecentMessages()
        }
        if (enabled && deletedMessagesByChat.isNotEmpty()) {
            val map = _messagesByChat.value.toMutableMap()
            var changed = false
            for ((cid, bucket) in deletedMessagesByChat) {
                if (bucket.isEmpty()) continue
                val existing = map[cid].orEmpty().associateBy { it.id }.toMutableMap()
                for ((mid, delMsg) in bucket) {
                    if (!existing.containsKey(mid)) {
                        existing[mid] = delMsg.copy(isDeletedByPeer = true)
                        changed = true
                    }
                }
                map[cid] = existing.values.sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
            }
            if (changed) _messagesByChat.value = map
        }
    }

    fun setKeepEditHistory(enabled: Boolean) {
        privacyKeepEditHistory = enabled
        if (enabled) {
            scheduleSaveRecentMessages()
            if (editHistoryByChat.isNotEmpty()) {
                val map = _messagesByChat.value.toMutableMap()
                var changed = false
                for ((cid, bucket) in editHistoryByChat) {
                    val list = map[cid] ?: continue
                    val updated = list.map { m ->
                        val versions = bucket[m.id]
                        if (!versions.isNullOrEmpty() && m.editHistory != versions) {
                            changed = true
                            m.copy(editHistory = versions.toList(), isEdited = true)
                        } else m
                    }
                    map[cid] = updated
                }
                if (changed) _messagesByChat.value = map
            }
        }
    }

    fun updateServerPrivacy(
        lastSeenMode: Int,
        phoneMode: Int,
        callsMode: Int,
        groupsMode: Int,
        findByPhone: Boolean
    ) {
        if (!isSocketOpen || !handshakeCompleted) return
        val mapMode: (Int) -> String = { m ->
            when (m) {
                1 -> "CONTACTS"
                2 -> "NOBODY"
                else -> "ALL"
            }
        }
        scope.launch {
            runCatching {
                sendRequest(
                    MaxOpcode.CONFIG,
                    buildJsonObject {
                        put("settings", buildJsonObject {
                            put("user", buildJsonObject {
                                put("HIDDEN", JsonPrimitive(lastSeenMode == 2))
                                put("INCOMING_CALL", JsonPrimitive(mapMode(callsMode)))
                                put("CHATS_INVITE", JsonPrimitive(mapMode(groupsMode)))
                                put("SEARCH_BY_PHONE", JsonPrimitive(if (findByPhone) mapMode(phoneMode) else "NOBODY"))
                            })
                        })
                    }
                )
            }
        }
    }

    fun isVpnActive(): Boolean = platformIsVpnActive()

    fun networkRouteLabel(): String = platformNetworkRouteLabel()

    private fun negotiationMethods(): List<MaxConnectionMethod> =
        MaxPacketCodec.buildNegotiationMethods(platformDeviceProfile())

    private fun qrNegotiationMethods(): List<MaxConnectionMethod> =
        MaxPacketCodec.buildQrNegotiationMethods(platformDeviceProfile())

    private fun currentMethod(): MaxConnectionMethod {
        val methods = negotiationMethods()
        return methods[strategyIndex.coerceIn(0, methods.lastIndex)]
    }

    private fun slotKey(base: String): String =
        if (activeSlotPrefix == "default") base else "${activeSlotPrefix}_$base"

    private fun deviceId(): String {
        val existing = storage.getString(slotKey(KEY_DEVICE_ID))
        val hasToken = !storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
        if (!existing.isNullOrBlank() && (hasToken || !existing.contains('-'))) {
            return existing
        }
        val generated = MaxSha256.randomHex(8)
        storage.putString(slotKey(KEY_DEVICE_ID), generated)
        return generated
    }

    private fun mtInstanceId(): String {
        val existing = storage.getString(slotKey(KEY_MT_INSTANCE_ID))
        if (!existing.isNullOrBlank()) return existing
        val generated = MaxSha256.randomHex(8)
        storage.putString(slotKey(KEY_MT_INSTANCE_ID), generated)
        return generated
    }

    private fun activeProfileForCurrentMode(): MaxDeviceProfile {
        val nativeProfile = platformDeviceProfile()
        return activeProfileOverride ?: when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                if (nativeProfile.deviceType == "ANDROID") nativeProfile
                else MaxPacketCodec.buildNegotiationMethods(nativeProfile).first().profileOverride ?: nativeProfile
            }
            MaxTransportKind.WEBSOCKET_WEB -> MaxPacketCodec.webDeviceProfile(
                locale = nativeProfile.locale,
                timezone = nativeProfile.timezone
            )
        }
    }

    private fun computeModeFingerprint(profile: MaxDeviceProfile): ByteArray? {
        if (transportMode != MaxTransportKind.TCP_BINARY) return null
        if (profile.deviceType == "WEB" || profile.deviceType == "DESKTOP") return null
        val seed = callsSeed ?: return null
        val fp = ApkFingerprintCatalog.resolve(profile.appVersion)
        val arch = profile.arch.ifBlank { "arm64-v8a" }
        return fp.generateModeBytes(deviceId = deviceId(), callsSeed = seed, arch = arch)
    }

    fun start(accountSlotId: String = "default") {
        if (started && activeSlotPrefix == accountSlotId) return
        activeSlotPrefix = accountSlotId
        started = true
        strategyIndex = preferredInitialStrategyIndex()
        activeProfileOverride = null
        restoreCachedSnapshot()
        connectSocket()
    }

    private fun preferredInitialStrategyIndex(): Int {
        val methods = negotiationMethods()
        val hasToken = !storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
        val savedTransport = storage.getString(slotKey(KEY_AUTH_TRANSPORT))
        return if (hasToken && savedTransport == "WEB") {
            methods.indexOfLast { it.transportKind == MaxTransportKind.WEBSOCKET_WEB }.coerceAtLeast(0)
        } else {
            0
        }
    }

    fun shutdown() {
        started = false
        qrPollJob?.cancel()
        pingJob?.cancel()
        realtimeSyncJob?.cancel()
        reconnectJob?.cancel()
        pendingQrAuthOnOpen = false
        closeActiveSockets()
        isSocketOpen = false
        isConnecting = false
        handshakeCompleted = false
    }

    fun switchAccountSlot(accountSlotId: String) {
        if (activeSlotPrefix == accountSlotId && started) return
        qrPollJob?.cancel()
        pingJob?.cancel()
        realtimeSyncJob?.cancel()
        reconnectJob?.cancel()
        pendingQrAuthOnOpen = false
        activeSlotPrefix = accountSlotId
        strategyIndex = preferredInitialStrategyIndex()
        activeProfileOverride = null
        transportMode = negotiationMethods()[strategyIndex].transportKind
        closeActiveSockets()
        isSocketOpen = false
        handshakeCompleted = false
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
        restoreCallHistory()
        restoreDeletedMessages()
        restoreEditHistory()
        restoreRecentMessages()
        restoreLocalStories()
        restoreCachedStickerSets()
        restoreMutedChats()
        val raw = storage.getString(slotKey(KEY_SNAPSHOT)) ?: return
        runCatching {
            val snap = MaxPacketCodec.json.decodeFromString(MaxCachedSnapshot.serializer(), raw)
            if (snap.me != null) {
                _currentUser.value = snap.me
                usersById[snap.me.id] = snap.me
            }
            if (snap.chats.isNotEmpty()) _chats.value = sortChats(snap.chats.map { applyLocalMuteOverride(it) })
            if (snap.folders.isNotEmpty()) _folders.value = snap.folders
        }
    }

    private fun restoreMutedChats() {
        localMutedOverrideByChat.clear()
        val raw = storage.getString(slotKey(KEY_MUTED_CHATS)) ?: return
        raw.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val cid = parts[0].toLongOrNull()
                val muted = parts[1] == "1"
                if (cid != null) localMutedOverrideByChat[cid] = muted
            }
        }
    }

    private fun saveMutedChats() {
        val serialized = localMutedOverrideByChat.entries.joinToString(",") { (cid, muted) ->
            "$cid:${if (muted) 1 else 0}"
        }
        storage.putString(slotKey(KEY_MUTED_CHATS), serialized)
    }

    private fun applyLocalMuteOverride(chat: MaxChat): MaxChat {
        val override = localMutedOverrideByChat[chat.id] ?: return chat
        return if (chat.isMuted != override) chat.copy(isMuted = override) else chat
    }

    private fun restoreDeletedMessages() {
        deletedMessagesByChat.clear()
        val raw = storage.getString(slotKey(KEY_DELETED_MESSAGES)) ?: return
        runCatching {
            val list = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxMessage.serializer()),
                raw
            )
            list.forEach { msg ->
                val bucket = deletedMessagesByChat.getOrPut(msg.chatId) { LinkedHashMap() }
                bucket[msg.id] = msg.copy(isDeletedByPeer = true)
            }
        }
    }

    private fun restoreRecentMessages() {
        val raw = storage.getString(slotKey(KEY_RECENT_MESSAGES)) ?: return
        runCatching {
            val list = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxMessage.serializer()),
                raw
            )
            if (list.isEmpty()) return
            val map = _messagesByChat.value.toMutableMap()
            list.groupBy { it.chatId }.forEach { (cid, msgs) ->
                val existing = map[cid].orEmpty().associateBy { it.id }.toMutableMap()
                msgs.forEach { m ->
                    if (!existing.containsKey(m.id)) {
                        existing[m.id] = m
                    }
                }
                map[cid] = existing.values.sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
            }
            _messagesByChat.value = map
        }
    }

    private fun scheduleSaveRecentMessages() {
        if (!privacyKeepDeletedMessages && !privacyKeepEditHistory) return
        saveRecentMessagesJob?.cancel()
        saveRecentMessagesJob = scope.launch {
            delay(800L)
            runCatching {
                val activeStoryIds = _stories.value.map { it.id }.toSet()
                val recent = _messagesByChat.value.values
                    .flatMap { chatMsgs ->
                        chatMsgs
                            .filter {
                                it.id > 0L &&
                                    !it.isSending &&
                                    !it.isDeletedByPeer &&
                                    it.id !in activeStoryIds &&
                                    !it.text.startsWith(FLUX_CALL_SIGNAL_PREFIX)
                            }
                            .takeLast(15)
                    }
                    .sortedByDescending { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
                    .take(180)
                val encoded = MaxPacketCodec.json.encodeToString(
                    ListSerializer(MaxMessage.serializer()),
                    recent
                )
                storage.putString(slotKey(KEY_RECENT_MESSAGES), encoded)
            }
        }
    }

    private fun saveDeletedMessages() {
        runCatching {
            val all = deletedMessagesByChat.values
                .flatMap { it.values }
                .sortedByDescending { it.timestampSec }
                .take(250)
            val encoded = MaxPacketCodec.json.encodeToString(
                ListSerializer(MaxMessage.serializer()),
                all
            )
            storage.putString(slotKey(KEY_DELETED_MESSAGES), encoded)
        }
    }

    private fun restoreEditHistory() {
        editHistoryByChat.clear()
        val raw = storage.getString(slotKey(KEY_EDIT_HISTORY)) ?: return
        runCatching {
            val list = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxStoredEditHistory.serializer()),
                raw
            )
            list.forEach { entry ->
                if (entry.versions.isNotEmpty()) {
                    val bucket = editHistoryByChat.getOrPut(entry.chatId) { LinkedHashMap() }
                    bucket[entry.messageId] = entry.versions.toMutableList()
                }
            }
        }
    }

    private fun saveEditHistory() {
        runCatching {
            val all = editHistoryByChat.entries.flatMap { (cid, bucket) ->
                bucket.entries.map { (mid, versions) ->
                    MaxStoredEditHistory(chatId = cid, messageId = mid, versions = versions.toList())
                }
            }.sortedByDescending { it.versions.lastOrNull()?.timestampMs ?: 0L }.take(250)
            val encoded = MaxPacketCodec.json.encodeToString(
                ListSerializer(MaxStoredEditHistory.serializer()),
                all
            )
            storage.putString(slotKey(KEY_EDIT_HISTORY), encoded)
        }
    }

    private fun recordMessageEditIfNeeded(chatId: Long, prev: MaxMessage?, incoming: MaxMessage): MaxMessage {
        if (!privacyKeepEditHistory) {
            return if (incoming.editHistory.isNotEmpty()) incoming.copy(editHistory = emptyList()) else incoming
        }
        val bucket = editHistoryByChat.getOrPut(chatId) { LinkedHashMap() }
        val existingVersions = bucket[incoming.id]
        if (prev != null && prev.id > 0L && !prev.isSending && prev.text.isNotBlank() && prev.text != incoming.text) {
            val versions = existingVersions ?: mutableListOf<MaxMessageEditVersion>().also { bucket[incoming.id] = it }
            if (versions.lastOrNull()?.text != prev.text) {
                val versionTs = if (versions.isEmpty()) {
                    prev.timestampMs.takeIf { it > 0L } ?: (prev.timestampSec * 1000L)
                } else {
                    platformEpochMillis()
                }
                versions.add(MaxMessageEditVersion(text = prev.text, timestampMs = versionTs))
                saveEditHistory()
            }
            return incoming.copy(editHistory = versions.toList(), isEdited = true)
        }
        val stored = bucket[incoming.id]
        return if (!stored.isNullOrEmpty()) {
            incoming.copy(editHistory = stored.toList(), isEdited = true)
        } else {
            incoming
        }
    }

    private fun restoreLocalStories() {
        val raw = storage.getString(slotKey(KEY_LOCAL_STORIES)) ?: return
        runCatching {
            val nowSec = platformEpochMillis() / 1000L
            val list = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxStory.serializer()),
                raw
            ).filter { it.isPublishedToServer && (it.createdAtSec <= 0L || (nowSec - it.createdAtSec) < 86_400L) }
            if (list.isNotEmpty()) {
                mergeStories(list)
            }
        }
    }

    private fun saveLocalStories(list: List<MaxStory>) {
        runCatching {
            val nowSec = platformEpochMillis() / 1000L
            val fresh = list
                .filter { it.isPublishedToServer && (it.createdAtSec <= 0L || (nowSec - it.createdAtSec) < 86_400L) }
                .sortedByDescending { it.createdAtSec }
                .take(40)
            val encoded = MaxPacketCodec.json.encodeToString(
                ListSerializer(MaxStory.serializer()),
                fresh
            )
            storage.putString(slotKey(KEY_LOCAL_STORIES), encoded)
        }
    }

    private fun restoreCachedStickerSets() {
        val raw = storage.getString(slotKey(KEY_STICKER_SETS)) ?: return
        runCatching {
            val sets = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxStickerSet.serializer()),
                raw
            )
            if (sets.isNotEmpty()) {
                _stickerSets.value = sets
            }
        }
    }

    private fun saveCachedStickerSets(sets: List<MaxStickerSet>) {
        runCatching {
            val encoded = MaxPacketCodec.json.encodeToString(
                ListSerializer(MaxStickerSet.serializer()),
                sets.take(40)
            )
            storage.putString(slotKey(KEY_STICKER_SETS), encoded)
        }
    }

    private fun mergeStories(incoming: List<MaxStory>) {
        if (incoming.isEmpty()) return
        val nowSec = platformEpochMillis() / 1000L
        val combined = LinkedHashMap<Long, MaxStory>()
        (_stories.value + incoming)
            .filter { it.createdAtSec <= 0L || (nowSec - it.createdAtSec) < 86_400L }
            .sortedByDescending { it.createdAtSec }
            .forEach { st ->
                val prev = combined[st.id]
                combined[st.id] = if (prev != null) {
                    st.copy(isViewed = prev.isViewed || st.isViewed)
                } else {
                    st
                }
            }
        _stories.value = combined.values.toList()
    }

    private fun restoreCallHistory() {
        val raw = storage.getString(slotKey(KEY_CALL_HISTORY)) ?: run {
            _callHistory.value = emptyList()
            return
        }
        runCatching {
            _callHistory.value = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxCallRecord.serializer()),
                raw
            )
        }
    }

    private fun saveCallHistory() {
        runCatching {
            val encoded = MaxPacketCodec.json.encodeToString(
                ListSerializer(MaxCallRecord.serializer()),
                _callHistory.value.take(100)
            )
            storage.putString(slotKey(KEY_CALL_HISTORY), encoded)
        }
    }

    private fun recordCallToHistory(call: MaxActiveCall, missed: Boolean = false) {
        val nowMs = platformEpochMillis()
        val durationSec = if (call.connectedAtMillis > 0L) {
            ((nowMs - call.connectedAtMillis) / 1000L).toInt().coerceAtLeast(1)
        } else 0
        val record = MaxCallRecord(
            id = call.callId,
            peerUserId = call.peerUserId,
            peerName = call.peerName,
            peerAvatarUrl = call.peerAvatarUrl,
            isOutgoing = call.isOutgoing,
            isVideo = call.isVideo,
            durationSec = durationSec,
            timestampSec = nowMs / 1000L,
            isMissed = missed || (!call.isOutgoing && durationSec == 0)
        )
        val filtered = _callHistory.value.filterNot { it.id == record.id }
        _callHistory.value = listOf(record) + filtered
        saveCallHistory()
    }

    fun clearCallHistory() {
        _callHistory.value = emptyList()
        storage.remove(slotKey(KEY_CALL_HISTORY))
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
        callsSeed = null
        runCatching { binarySocket.close() }
        runCatching { webSocket.close() }
    }

    private fun connectSocket() {
        reconnectJob?.cancel()
        closeActiveSockets()
        clientSessionId = Random.nextInt(1, 71)
        val gen = connectionGeneration
        val method = if (pendingQrAuthOnOpen) {
            val qrMethods = qrNegotiationMethods()
            qrMethods[qrStrategyIndex.coerceIn(0, qrMethods.lastIndex)]
        } else {
            currentMethod()
        }
        transportMode = method.transportKind
        activeProfileOverride = method.profileOverride
        activeBinaryVer = method.binaryProtocolVersion

        isSocketOpen = false
        isConnecting = true
        handshakeCompleted = false
        _connectionStatus.value = if (reconnectAttempt == 0) {
            MaxConnectionStatus.CONNECTING
        } else {
            MaxConnectionStatus.RECONNECTING
        }

        when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                binarySocket.connect(
                    host = method.host,
                    port = MaxEndpoints.TCP_PORT,
                    listener = object : MaxBinarySocketListener {
                        override fun onOpen() {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                isSocketOpen = true
                                isConnecting = false
                                lastConnectionError = null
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
            MaxTransportKind.WEBSOCKET_WEB -> {
                val nativeProfile = platformDeviceProfile()
                val webProfile = activeProfileOverride ?: MaxPacketCodec.webDeviceProfile(
                    locale = nativeProfile.locale,
                    timezone = nativeProfile.timezone
                )
                activeProfileOverride = webProfile
                webSocket.connect(
                    url = method.wsUrl,
                    origin = MaxEndpoints.ORIGIN,
                    userAgent = webProfile.headerUserAgent,
                    listener = object : MaxWebSocketListener {
                        override fun onOpen() {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                isSocketOpen = true
                                isConnecting = false
                                lastConnectionError = null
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

    private fun advanceConnectionStrategy() {
        val methods = negotiationMethods()
        if (methods.isNotEmpty()) {
            strategyIndex = (strategyIndex + 1) % methods.size
        }
    }

    private fun isTransientSocketDrop(reason: String): Boolean {
        val lower = reason.lowercase()
        return lower.contains("eof") ||
            lower.contains("closed") ||
            lower.contains("reset") ||
            lower.contains("broken pipe") ||
            lower.contains("handshake") ||
            lower.contains("ssl") ||
            lower.contains("timeout") ||
            lower.contains("закрыто")
    }

    private fun handleDisconnect(reason: String) {
        val wasHandshaked = handshakeCompleted
        val wasAuthenticated = _authStage.value is MaxAuthStage.Ready
        val transient = isTransientSocketDrop(reason)
        isSocketOpen = false
        isConnecting = false
        handshakeCompleted = false
        lastConnectionError = if (transient) "переподключение к MAX" else reason
        pingJob?.cancel()
        realtimeSyncJob?.cancel()
        isRealtimeSyncInFlight = false
        failAllPending(
            if (transient) "Соединение с MAX переподключается"
            else "Соединение разорвано: $reason"
        )
        if (!wasHandshaked) {
            consecutiveHandshakeFailures++
            if (!pendingQrAuthOnOpen) {
                advanceConnectionStrategy()
            }
            if (consecutiveHandshakeFailures >= 4) {
                // Rotate mtInstanceId & clear stale config hash so a stuck session fingerprint recovers
                storage.remove(slotKey(KEY_CONFIG_HASH))
                storage.putString(slotKey(KEY_MT_INSTANCE_ID), MaxSha256.randomHex(8))
                consecutiveHandshakeFailures = 0
            }
        } else {
            // Keep the proven working transport/host on first drop,
            // but ALWAYS rotate strategy if reconnect fails 2+ times (even when authenticated!)
            // so a blocked/dead host or transport after ~5 minutes fails over automatically.
            consecutiveHandshakeFailures = 0
            if (!pendingQrAuthOnOpen && reconnectAttempt >= 2) {
                advanceConnectionStrategy()
            }
            if (reconnectAttempt >= 3) {
                storage.remove(slotKey(KEY_CONFIG_HASH))
            }
        }
        if (_authStage.value is MaxAuthStage.Loading &&
            !pendingQrAuthOnOpen &&
            storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
        ) {
            _authStage.value = MaxAuthStage.WaitPhoneNumber
        }
        _connectionStatus.value = MaxConnectionStatus.RECONNECTING
        scheduleReconnect(fastRetry = !wasHandshaked && strategyIndex != 0)
    }

    private fun scheduleReconnect(fastRetry: Boolean = false) {
        if (!started) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = if (fastRetry) {
                250L
            } else {
                when (reconnectAttempt) {
                    0 -> 1500L
                    1 -> 3000L
                    2 -> 5000L
                    else -> 8000L
                }
            }
            reconnectAttempt++
            delay(delayMs)
            if (started && !isSocketOpen && !isConnecting) {
                connectSocket()
            }
        }
    }

    private fun failAllPending(message: String) {
        val copy = pendingResponses.values.toList()
        pendingResponses.clear()
        copy.forEach { it.complete(Result.failure(IllegalStateException(message))) }
    }

    private suspend fun sendHandshakeForMode(): Result<JsonObject> {
        val activeProfile = activeProfileForCurrentMode()
        return if (transportMode == MaxTransportKind.TCP_BINARY &&
            activeProfile.deviceType != "WEB" &&
            activeProfile.deviceType != "DESKTOP"
        ) {
            val map = MaxPacketCodec.buildMobileHandshakeMap(
                deviceId = deviceId(),
                mtInstanceId = mtInstanceId(),
                clientSessionId = clientSessionId,
                profile = activeProfile
            )
            sendMapRequest(MaxOpcode.SESSION_INIT, map)
        } else if (transportMode == MaxTransportKind.WEBSOCKET_WEB) {
            val map = MaxPacketCodec.buildWebHandshakeMap(
                deviceId = deviceId(),
                profile = activeProfile
            )
            sendMapRequest(MaxOpcode.SESSION_INIT, map)
        } else {
            val helloPayload = MaxPacketCodec.buildClientHelloPayload(
                deviceId = deviceId(),
                profile = activeProfile
            )
            sendRequest(MaxOpcode.SESSION_INIT, helloPayload)
        }
    }

    private suspend fun performHandshakeAndAutoLogin(expectedGen: Int) {
        try {
            val helloRes = sendHandshakeForMode()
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
                    requestQrCodeWithFallback()
                    return
                } else {
                    advanceConnectionStrategy()
                    if (_authStage.value is MaxAuthStage.Loading &&
                        storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
                    ) {
                        _authStage.value = MaxAuthStage.WaitPhoneNumber
                    }
                }
                scheduleReconnect(fastRetry = strategyIndex != 0)
                return
            }
            callsSeed = helloRes.getOrNull()?.longOrNull("callsSeed")
            handshakeCompleted = true
            reconnectAttempt = 0
            consecutiveHandshakeFailures = 0
            lastFrameReceivedMs = platformEpochMillis()
            lastConnectionError = null
            startHeartbeat()

            if (pendingQrAuthOnOpen) {
                pendingQrAuthOnOpen = false
                requestQrCodeWithFallback()
                return
            }

            val savedToken = storage.getString(slotKey(KEY_AUTH_TOKEN))
            if (!savedToken.isNullOrBlank()) {
                _connectionStatus.value = MaxConnectionStatus.SYNCING
                val loginRes = performTokenLogin(savedToken)
                if (expectedGen != connectionGeneration) return
                if (loginRes.isFailure) {
                    val err = loginRes.exceptionOrNull()
                    val errMsg = err?.message.orEmpty()
                    if (isAuthInvalidError(err)) {
                        consecutiveLoginFailures = 0
                        forceLogoutForAuthError(
                            errMsg.ifBlank { "Ошибка авторизации. Войдите в аккаунт снова." }
                        )
                    } else {
                        // CRITICAL: Never stay stuck in SYNCING forever!
                        // Clear stale config hash, rotate transport/host strategy, close socket and reconnect.
                        consecutiveLoginFailures++
                        storage.remove(slotKey(KEY_CONFIG_HASH))
                        if (consecutiveLoginFailures >= 2) {
                            advanceConnectionStrategy()
                        }
                        if (consecutiveLoginFailures >= 3) {
                            storage.putString(slotKey(KEY_MT_INSTANCE_ID), MaxSha256.randomHex(8))
                            storage.remove(slotKey(KEY_AUTH_TRANSPORT))
                        }
                        closeActiveSockets()
                        handleDisconnect(errMsg.ifBlank { "Сбой обновления сессии MAX" })
                    }
                } else {
                    consecutiveLoginFailures = 0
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

    private fun isAuthInvalidError(err: Throwable?): Boolean {
        if (err == null) return false
        val code = (err as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
        val msg = err.message?.lowercase().orEmpty()
        val combined = "$code $msg"
        return combined.contains("login.token") ||
            combined.contains("auth.failed") ||
            combined.contains("auth.required") ||
            combined.contains("auth.error") ||
            combined.contains("token.expired") ||
            combined.contains("token.invalid") ||
            combined.contains("session.expired") ||
            combined.contains("session.invalid") ||
            combined.contains("unauthorized") ||
            combined.contains("not.authorized") ||
            combined.contains("ошибка авторизац") ||
            combined.contains("войдите в аккаунт") ||
            combined.contains("войти снова") ||
            combined.contains("сессия истек") ||
            combined.contains("сессия заверш") ||
            combined.contains("недействительный токен")
    }

    private var lastForcedLogoutAtMs: Long = 0L

    private fun forceLogoutForAuthError(reason: String) {
        val now = platformEpochMillis()
        if (now - lastForcedLogoutAtMs < 3_000L && _authStage.value == MaxAuthStage.WaitPhoneNumber) {
            return
        }
        lastForcedLogoutAtMs = now
        realtimeSyncJob?.cancel()
        isRealtimeSyncInFlight = false
        storage.remove(slotKey(KEY_AUTH_TOKEN))
        storage.remove(slotKey(KEY_AUTH_TRANSPORT))
        storage.remove(slotKey(KEY_SNAPSHOT))
        storage.remove(slotKey(KEY_RECENT_MESSAGES))
        _currentUser.value = null
        _chats.value = emptyList()
        _messagesByChat.value = emptyMap()
        _stories.value = emptyList()
        chatPeerReadMarks.clear()
        chatParticipantReadMarks.clear()
        chatParticipantIds.clear()
        _authStage.value = MaxAuthStage.WaitPhoneNumber
        _connectionStatus.value = MaxConnectionStatus.READY
        _errors.tryEmit(reason.ifBlank { "Ошибка авторизации. Войдите в аккаунт снова." })
    }

    private fun startHeartbeat() {
        pingJob?.cancel()
        pingJob = scope.launch {
            var failedPings = 0
            while (isSocketOpen && handshakeCompleted) {
                delay(25_000L)
                if (isSocketOpen && handshakeCompleted) {
                    val res = sendRequest(
                        MaxOpcode.PING,
                        buildJsonObject { put("interactive", JsonPrimitive(isAppInForeground)) }
                    )
                    if (res.isSuccess) {
                        failedPings = 0
                    } else if (isSocketOpen) {
                        failedPings++
                        val idleMs = platformEpochMillis() - lastFrameReceivedMs
                        if (failedPings >= 3 && idleMs > 70_000L) {
                            closeActiveSockets()
                            handleDisconnect("ping timeout")
                            break
                        }
                    }
                }
            }
        }
        startRealtimeSyncLoop()
    }

    private suspend fun refreshSingleChatReadMarks(chatId: Long) {
        if (!isSocketOpen || !handshakeCompleted || chatId == 0L) return
        val res = sendRequest(
            MaxOpcode.CHAT_INFO,
            buildJsonObject {
                put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) })
            }
        )
        res.onSuccess { p ->
            val myId = _currentUser.value?.id ?: 0L
            p.arr("chats")?.forEach { el ->
                val cObj = el.asObjOrNull() ?: return@forEach
                recordChatParticipants(cObj)
                val parsed = MaxMappers.parseChat(cObj, myId, usersById)
                if (parsed != null) {
                    val cur = _chats.value.toMutableList()
                    val idx = cur.indexOfFirst { it.id == parsed.id }
                    if (idx >= 0) {
                        val existing = cur[idx]
                        cur[idx] = parsed.copy(
                            title = if (parsed.title == "Чат" && existing.title != "Чат") existing.title else parsed.title,
                            avatarUrl = parsed.avatarUrl ?: existing.avatarUrl,
                            isMuted = localMutedOverrideByChat[parsed.id] ?: parsed.isMuted
                        )
                        _chats.value = cur
                    }
                }
            }
            p.obj("chat")?.let { cObj -> recordChatParticipants(cObj) }
        }
    }

    private fun startRealtimeSyncLoop() {
        realtimeSyncJob?.cancel()
        realtimeSyncJob = scope.launch {
            var tick = 0
            while (started && isSocketOpen && handshakeCompleted) {
                delay(6_000L)
                if (!started || !isSocketOpen || !handshakeCompleted) break
                if (!isAppInForeground || _authStage.value != MaxAuthStage.Ready) continue
                if (isRealtimeSyncInFlight) continue
                isRealtimeSyncInFlight = true
                try {
                    tick++
                    val activeCid = openChatId
                    if (activeCid != null) {
                        // Lightweight CHAT_INFO every 6s updates live read checkmarks without flooding MAX
                        runCatching { refreshSingleChatReadMarks(activeCid) }
                        val latestChatMsgId = _chats.value.firstOrNull { it.id == activeCid }?.lastMessageId ?: 0L
                        val msgChanged = latestChatMsgId != 0L && latestChatMsgId != lastOpenChatKnownMsgId
                        if (msgChanged) {
                            lastOpenChatKnownMsgId = latestChatMsgId
                        }
                        // Only fetch full CHAT_HISTORY when lastMessageId actually changed or every ~30s
                        if (msgChanged || tick % 5 == 0) {
                            runCatching { refreshChatHistory(activeCid) }
                        }
                        if (tick % 10 == 0) {
                            runCatching { refreshChats() }
                        }
                    } else if (tick % 8 == 0) {
                        // Refresh chat list every ~48s when browsing list (push NOTIF_MESSAGE handles live updates)
                        runCatching { refreshChats() }
                    }
                    if (tick % 50 == 0) {
                        runCatching { fetchStories() }
                    }
                } finally {
                    isRealtimeSyncInFlight = false
                }
            }
        }
    }

    private suspend fun waitUntilConnected(maxWaitMs: Long = 5_000L): Boolean {
        if (isSocketOpen && handshakeCompleted) return true
        if (started && !isSocketOpen && !isConnecting) {
            connectSocket()
        }
        val deadline = platformEpochMillis() + maxWaitMs
        while (platformEpochMillis() < deadline) {
            if (isSocketOpen && handshakeCompleted) return true
            delay(120L)
        }
        return isSocketOpen
    }

    private suspend fun sendRequest(opcode: Int, payload: JsonObject): Result<JsonObject> {
        if (!isSocketOpen) {
            if (opcode != MaxOpcode.SESSION_INIT && opcode != MaxOpcode.PING) {
                waitUntilConnected(4_000L)
            }
            if (!isSocketOpen) {
                return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
            }
        }
        val seq = ++seqCounter
        val deferred = CompletableDeferred<Result<JsonObject>>()
        pendingResponses[seq] = deferred
        val sent = when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                val frame = MaxPacketCodec.encodeBinaryFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = payload,
                    cmd = MaxCmd.REQUEST,
                    ver = activeBinaryVer
                )
                binarySocket.sendFrame(frame)
            }
            MaxTransportKind.WEBSOCKET_WEB -> {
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

    private suspend fun sendMapRequest(opcode: Int, payload: Map<String, Any?>): Result<JsonObject> {
        if (!isSocketOpen) {
            return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
        }
        val seq = ++seqCounter
        val deferred = CompletableDeferred<Result<JsonObject>>()
        pendingResponses[seq] = deferred
        val sent = when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                val frame = MaxPacketCodec.encodeBinaryMapFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = payload,
                    cmd = MaxCmd.REQUEST,
                    ver = activeBinaryVer
                )
                binarySocket.sendFrame(frame)
            }
            MaxTransportKind.WEBSOCKET_WEB -> {
                val raw = MaxPacketCodec.encodeFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = mapToJsonObject(payload),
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

    private fun mapToJsonObject(map: Map<*, *>): JsonObject = buildJsonObject {
        for ((k, v) in map) {
            val key = k?.toString() ?: continue
            val el = anyToJsonElement(v)
            if (el != null) put(key, el)
        }
    }

    private fun anyToJsonElement(value: Any?): kotlinx.serialization.json.JsonElement? = when (value) {
        null -> null
        is ByteArray -> null // Binary APK blobs are TCP MessagePack-only
        is kotlinx.serialization.json.JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> mapToJsonObject(value)
        is Iterable<*> -> buildJsonArray {
            value.forEach { item -> anyToJsonElement(item)?.let { add(it) } }
        }
        else -> JsonPrimitive(value.toString())
    }

    private fun sendAck(seq: Int, opcode: Int) {
        if (!isSocketOpen) return
        val emptyPayload = buildJsonObject { }
        when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                val frame = MaxPacketCodec.encodeBinaryFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = emptyPayload,
                    cmd = MaxCmd.RESPONSE,
                    ver = activeBinaryVer
                )
                binarySocket.sendFrame(frame)
            }
            MaxTransportKind.WEBSOCKET_WEB -> {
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
        lastFrameReceivedMs = platformEpochMillis()
        if (frame.cmd == MaxCmd.RESPONSE || frame.cmd == MaxCmd.ERROR) {
            val waiter = pendingResponses.remove(frame.seq)
            if (waiter != null) {
                if (frame.cmd == MaxCmd.ERROR) {
                    val errCode = frame.payload.str("error").orEmpty()
                    val localized = frame.payload.str("localizedMessage")
                        ?: frame.payload.str("message")
                        ?: errCode
                        ?: "Ошибка MAX (${frame.opcode})"
                    val ex = MaxProtocolException(
                        errorCode = errCode,
                        localizedText = localized,
                        opcode = frame.opcode
                    )
                    if (_authStage.value == MaxAuthStage.Ready &&
                        frame.opcode != MaxOpcode.AUTH_REQUEST &&
                        frame.opcode != MaxOpcode.AUTH &&
                        frame.opcode != MaxOpcode.AUTH_LOGIN_CHECK_PASSWORD &&
                        frame.opcode != MaxOpcode.AUTH_VALIDATE_PASSWORD &&
                        isAuthInvalidError(ex)
                    ) {
                        forceLogoutForAuthError(localized)
                    }
                    waiter.complete(Result.failure(ex))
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
            MaxOpcode.RECONNECT -> {
                closeActiveSockets()
                handleDisconnect("server reconnect")
            }
            MaxOpcode.NOTIF_MESSAGE -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val msgObj = payload.obj("message") ?: return
                val rawText = msgObj.str("text").orEmpty()
                // Passively hide any legacy FLUX_CALL chat packets left from older builds;
                // never use chat messages for call signaling.
                if (rawText.startsWith(FLUX_CALL_SIGNAL_PREFIX)) {
                    return
                }
                // Handle MAX peer deletion delivered as NOTIF_MESSAGE with status == REMOVED/DELETED
                val topRemoved = payload.str("status")?.uppercase().let { it == "REMOVED" || it == "DELETED" } ||
                    payload.str("type")?.uppercase().let { it == "REMOVED" || it == "DELETED" }
                if (topRemoved || MaxMappers.isMessageRemovedStatus(msgObj)) {
                    val removedId = msgObj.longOrNull("id")
                        ?: msgObj.str("id")?.toLongOrNull()
                        ?: payload.longOrNull("messageId")
                        ?: payload.str("messageId")?.toLongOrNull()
                        ?: return
                    val activeStoryIds = _stories.value.map { it.id }.toSet()
                    if (removedId in activeStoryIds) return
                    retainOrRemoveDeletedMessages(chatId, setOf(removedId))
                    return
                }
                val parsed = MaxMappers.parseMessage(msgObj, chatId, myId, usersById) ?: return
                val peerMark = chatPeerReadMarks[chatId] ?: 0L
                val enriched = if (parsed.isOutgoing && peerMark > 0L && parsed.timestampMs <= peerMark) {
                    parsed.copy(isRead = true)
                } else {
                    parsed
                }
                upsertMessage(chatId, enriched)
                scheduleSaveRecentMessages()
                updateChatFromIncomingMessage(chatId, enriched)
                if (!enriched.isOutgoing) {
                    lastSeenChatMsgId[chatId] = maxOf(lastSeenChatMsgId[chatId] ?: 0L, enriched.id)
                    if (isAppInForeground && openChatId == chatId) {
                        if (!privacyGhostRead) {
                            markChatRead(chatId)
                        }
                    } else {
                        val chatMuted = _chats.value.firstOrNull { it.id == chatId }?.isMuted == true ||
                            localMutedOverrideByChat[chatId] == true
                        if (!chatMuted && notifiedIncomingMsgIds.add(enriched.id)) {
                            if (notifiedIncomingMsgIds.size > 400) {
                                val iter = notifiedIncomingMsgIds.iterator()
                                if (iter.hasNext()) { iter.next(); iter.remove() }
                            }
                            _incomingMessageAlerts.tryEmit(enriched)
                        }
                    }
                }
            }
            MaxOpcode.NOTIF_MARK -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val rawMark = payload.longOrNull("mark") ?: 0L
                val markMs = if (rawMark in 1L..9_999_999_999L) rawMark * 1000L else rawMark
                val markUserId = payload.longOrNull("userId") ?: 0L
                val unread = payload.intOrNull("unread")
                val isPeerRead = markUserId != 0L && markUserId != myId
                if (markUserId > 0L && markMs > 0L) {
                    val perUser = chatParticipantReadMarks.getOrPut(chatId) { LinkedHashMap() }
                    val prevUserMark = perUser[markUserId] ?: 0L
                    if (markMs > prevUserMark) perUser[markUserId] = markMs
                }
                if (isPeerRead && markMs > 0L) {
                    val prevMark = chatPeerReadMarks[chatId] ?: 0L
                    if (markMs > prevMark) chatPeerReadMarks[chatId] = markMs
                    val map = _messagesByChat.value.toMutableMap()
                    val list = map[chatId]
                    if (!list.isNullOrEmpty()) {
                        map[chatId] = list.map { m ->
                            val ts = m.timestampMs.takeIf { it > 0L } ?: (m.timestampSec * 1000L)
                            if (m.isOutgoing && !m.isRead && ts <= markMs) m.copy(isRead = true) else m
                        }
                        _messagesByChat.value = map
                    }
                } else if (!isPeerRead && markMs > 0L) {
                    val prevLocal = localReadMarkByChat[chatId] ?: 0L
                    if (markMs > prevLocal) localReadMarkByChat[chatId] = markMs
                }
                _chats.value = _chats.value.map {
                    if (it.id == chatId) {
                        val chatLastMs = it.lastMessageTimestampMs.takeIf { ms -> ms > 0L }
                            ?: (it.lastMessageTimestampSec * 1000L)
                        val nextUnread = when {
                            chatId == openChatId && !privacyGhostRead -> 0
                            !isPeerRead && unread != null -> unread.coerceAtLeast(0)
                            !isPeerRead && markMs > 0L && chatLastMs <= markMs -> 0
                            else -> it.unreadCount
                        }
                        it.copy(
                            unreadCount = nextUnread,
                            isLastRead = if (isPeerRead || nextUnread == 0) true else it.isLastRead
                        )
                    } else it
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
                recordChatParticipants(chatObj)
                val rawChat = MaxMappers.parseChat(chatObj, myId, usersById) ?: return
                val chatId = rawChat.id
                // Capture lastMessage for deleted-message retention & detect rolled-back lastMessage
                val lastMsgObj = chatObj.obj("lastMessage")
                if (lastMsgObj != null) {
                    if (MaxMappers.isMessageRemovedStatus(lastMsgObj)) {
                        val remId = lastMsgObj.longOrNull("id") ?: lastMsgObj.str("id")?.toLongOrNull()
                        if (remId != null) retainOrRemoveDeletedMessages(chatId, setOf(remId))
                    } else {
                        val parsedLast = MaxMappers.parseMessage(lastMsgObj, chatId, myId, usersById)
                        if (parsedLast != null && !parsedLast.text.startsWith(FLUX_CALL_SIGNAL_PREFIX)) {
                            val prevMsgs = _messagesByChat.value[chatId].orEmpty()
                            val lastMs = parsedLast.timestampMs.takeIf { it > 0L } ?: (parsedLast.timestampSec * 1000L)
                            val newerThanLast = prevMsgs.filter { m ->
                                val ts = m.timestampMs.takeIf { it > 0L } ?: (m.timestampSec * 1000L)
                                m.id > 0L && !m.isSending && !m.isDeletedByPeer && m.id != parsedLast.id && ts > lastMs
                            }
                            if (newerThanLast.isNotEmpty()) {
                                retainOrRemoveDeletedMessages(chatId, newerThanLast.map { it.id }.toSet())
                            }
                            if (privacyKeepDeletedMessages && prevMsgs.none { it.id == parsedLast.id }) {
                                upsertMessage(chatId, parsedLast)
                                scheduleSaveRecentMessages()
                            }
                        }
                    }
                }
                val chat = adjustChatUnreadForLocalReadState(applyLocalMuteOverride(rawChat))
                upsertChat(chat)
                if (chatObj.containsKey("pinnedMessage") || chatObj.containsKey("pinnedMessageId") || chatObj.containsKey("pinnedMsgId")) {
                    syncPinnedMessageInChat(chatId, rawChat.pinnedMessageId)
                }
                if (chatId == openChatId && !privacyGhostRead && rawChat.unreadCount > 0) {
                    markChatRead(chatId)
                }
            }
            MaxOpcode.NOTIF_MSG_DELETE -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val deleteType = payload.str("type")?.uppercase().orEmpty()
                // Stories are strictly excluded from deleted-messages retention
                if (deleteType.contains("STORY") || payload.boolOrNull("isStory") == true) return
                val ids = buildSet {
                    payload.arr("messageIds")?.forEach { el ->
                        runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }
                            .getOrNull()?.let { add(it) }
                    }
                    payload.arr("ids")?.forEach { el ->
                        runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }
                            .getOrNull()?.let { add(it) }
                    }
                    payload.arr("messages")?.forEach { el ->
                        runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }
                            .getOrNull()?.let { add(it) }
                        el.asObjOrNull()?.let { o ->
                            (o.longOrNull("id") ?: o.str("id")?.toLongOrNull())?.let { add(it) }
                        }
                    }
                    (payload.longOrNull("messageId") ?: payload.str("messageId")?.toLongOrNull())?.let { add(it) }
                    (payload.longOrNull("id") ?: payload.str("id")?.toLongOrNull())?.let { add(it) }
                }
                if (ids.isNotEmpty()) {
                    retainOrRemoveDeletedMessages(chatId, ids)
                }
            }
            MaxOpcode.NOTIF_MSG_REACTIONS_CHANGED, MaxOpcode.NOTIF_REACTION -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val msgObj = payload.obj("message")
                val messagesReactionsObj = payload.obj("messagesReactions")
                when {
                    msgObj != null -> {
                        MaxMappers.parseMessage(msgObj, chatId, myId, usersById)?.let { upsertMessage(chatId, it) }
                    }
                    messagesReactionsObj != null && messagesReactionsObj.isNotEmpty() -> {
                        val currentList = _messagesByChat.value[chatId].orEmpty()
                        if (currentList.isNotEmpty()) {
                            val updatedByMsgId = HashMap<Long, List<MaxReaction>>()
                            for ((key, value) in messagesReactionsObj) {
                                val mid = key.toLongOrNull() ?: continue
                                val infoObj = value.asObjOrNull() ?: continue
                                val prevChosen = currentList.firstOrNull { it.id == mid }
                                    ?.reactions
                                    ?.filter { it.isChosen }
                                    ?.map { it.emoji }
                                    ?.toSet()
                                    .orEmpty()
                                updatedByMsgId[mid] = MaxMappers.parseReactions(infoObj, prevChosen)
                            }
                            if (updatedByMsgId.isNotEmpty()) {
                                val map = _messagesByChat.value.toMutableMap()
                                map[chatId] = currentList.map { m ->
                                    updatedByMsgId[m.id]?.let { m.copy(reactions = it) } ?: m
                                }
                                _messagesByChat.value = map
                            }
                        }
                    }
                    else -> {
                        val msgId = payload.longOrNull("messageId")
                            ?: payload.str("messageId")?.toLongOrNull()
                            ?: return
                        val reactionObj = payload.obj("reactionInfo") ?: payload.obj("reactions")
                        when {
                            reactionObj != null -> {
                                val prevChosen = _messagesByChat.value[chatId]
                                    .orEmpty()
                                    .firstOrNull { it.id == msgId }
                                    ?.reactions
                                    ?.filter { it.isChosen }
                                    ?.map { it.emoji }
                                    ?.toSet()
                                    .orEmpty()
                                val updatedReactions = MaxMappers.parseReactions(reactionObj, prevChosen)
                                updateMessageReactionsLocal(chatId, msgId, updatedReactions)
                            }
                            payload.containsKey("yourReaction") -> {
                                val yourEmoji = payload.obj("yourReaction")?.str("id") ?: payload.str("yourReaction")
                                val current = _messagesByChat.value[chatId].orEmpty().firstOrNull { it.id == msgId }
                                if (current != null) {
                                    val updated = current.reactions.map { r ->
                                        r.copy(isChosen = !yourEmoji.isNullOrBlank() && r.emoji == yourEmoji)
                                    }
                                    updateMessageReactionsLocal(chatId, msgId, updated)
                                }
                            }
                            else -> {
                                scope.launch { refreshChatHistory(chatId) }
                            }
                        }
                    }
                }
            }
            MaxOpcode.NOTIF_ASSETS_UPDATE -> {
                scope.launch { runCatching { fetchStickerSets() } }
            }
            MaxOpcode.NOTIF_TRANSCRIPTION_RESULT -> {
                val source = payload.obj("message") ?: payload
                val mid = source.longOrNull("messageId")
                    ?: source.longOrNull("msgId")
                    ?: source.str("messageId")?.toLongOrNull()
                    ?: source.str("msgId")?.toLongOrNull()
                    ?: return
                val status = source.intOrNull("transcriptionStatus") ?: 1
                if (status == 1) {
                    val raw = source.str("transcription").orEmpty().trim()
                    val text = raw.ifEmpty { "Не удалось распознать речь" }
                    _voiceTranscriptions.value = _voiceTranscriptions.value + (mid to text)
                }
                _transcribingMessageIds.value = _transcribingMessageIds.value - mid
            }
            MaxOpcode.NOTIF_DRAFT -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val draftText = payload.obj("draft")?.str("text") ?: payload.str("draft").orEmpty()
                if (draftText.isBlank()) {
                    _draftsByChat.value = _draftsByChat.value - chatId
                } else {
                    _draftsByChat.value = _draftsByChat.value + (chatId to draftText)
                }
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(draftText = draftText) else c
                }
            }
            MaxOpcode.NOTIF_DRAFT_DISCARD -> {
                val chatId = payload.longOrNull("chatId") ?: return
                _draftsByChat.value = _draftsByChat.value - chatId
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(draftText = "") else c
                }
            }
            MaxOpcode.NOTIF_STORIES_UPDATE, MaxOpcode.NOTIF_STORY -> {
                val preview = payload.obj("storiesPreview")
                val ownerObj = preview?.obj("owner")
                val ownerId = ownerObj?.longOrNull("ownerId") ?: payload.longOrNull("ownerId") ?: 0L
                val ownerType = ownerObj?.intOrNull("type") ?: 0
                val totalCount = preview?.intOrNull("totalCount")
                if (ownerId > 0L && totalCount == 0) {
                    _stories.value = _stories.value.filterNot { it.authorId == ownerId && it.ownerType == ownerType }
                    saveLocalStories(_stories.value)
                } else {
                    val collected = MaxMappers.extractStoriesFromContainer(payload, usersById)
                    if (collected.isNotEmpty()) {
                        mergeStories(collected)
                        saveLocalStories(_stories.value)
                    }
                    if (ownerId > 0L) {
                        scope.launch { fetchStoriesForOwners(listOf(ownerId to ownerType)) }
                    }
                }
            }
            MaxOpcode.NOTIF_CALL -> {
                val rawVcp = payload.str("vcp") ?: payload.str("vcap")
                val decodedVcp = decodeVcpPayload(rawVcp)
                val callId = payload.str("conversationId")
                    ?: payload.str("callId")
                    ?: payload.str("id")
                    ?: decodedVcp?.str("conversationId")
                    ?: decodedVcp?.str("conversation_id")
                    ?: "call_${platformEpochMillis()}"
                val callerId = payload.longOrNull("callerId")
                    ?: payload.longOrNull("userId")
                    ?: payload.longOrNull("fromId")
                    ?: decodedVcp?.longOrNull("callerId")
                    ?: 0L
                val caller = usersById[callerId]
                val event = (payload.str("event") ?: payload.str("type") ?: decodedVcp?.str("type"))
                    ?.uppercase().orEmpty()
                if (event == "HANGUP" || event == "ENDED" || event == "DECLINED" || event == "CANCELLED") {
                    closeCallSignalingSocket()
                    _activeCall.value?.let { recordCallToHistory(it, missed = event == "DECLINED" || event == "CANCELLED") }
                    _activeCall.value = _activeCall.value?.copy(phase = MaxCallPhase.ENDED)
                    scope.launch {
                        delay(1000L)
                        if (_activeCall.value?.callId == callId) {
                            _activeCall.value = null
                        }
                    }
                } else if (event == "ANSWERED" || event == "ACCEPTED") {
                    _activeCall.value = _activeCall.value?.copy(
                        phase = MaxCallPhase.CONNECTING
                    )
                } else {
                    val vcpToken = decodedVcp?.str("tkn") ?: decodedVcp?.str("token")
                    val vcpWsEndpoint = decodedVcp?.str("wse") ?: decodedVcp?.str("endpoint") ?: decodedVcp?.str("wss")
                    val vcpTurnUser = decodedVcp?.str("trnu")
                    val selfCallsUserId = vcpTurnUser
                        ?.substringAfterLast(':', "")
                        ?.toLongOrNull()
                        ?: 0L
                    val token = payload.str("token") ?: vcpToken ?: ""
                    val builtWs2Url = if (!vcpWsEndpoint.isNullOrBlank() && token.isNotBlank()) {
                        buildIncomingWs2Url(
                            wsEndpoint = vcpWsEndpoint,
                            callsUserId = selfCallsUserId,
                            conversationId = callId,
                            token = token
                        )
                    } else {
                        payload.str("endpoint")
                            ?: payload.str("wssUrl")
                            ?: vcpWsEndpoint
                            ?: ""
                    }
                    val joinLink = payload.str("joinLink")
                        ?: payload.str("join_link")
                        ?: decodedVcp?.str("joinLink")
                        ?: decodedVcp?.str("join_link")
                        ?: ""
                    val parsedIce = (extractIceServers(payload) + (decodedVcp?.let { extractIceServers(it) } ?: emptyList())).distinct()
                    val isVid = payload.boolOrNull("isVideo")
                        ?: payload.boolOrNull("video")
                        ?: decodedVcp?.boolOrNull("iv")
                        ?: decodedVcp?.boolOrNull("isVideo")
                        ?: false
                    activeCallConversationId = callId
                    activeCallSelfCallsUserId = selfCallsUserId
                    activeCallPeerCallsUserId = callerId
                    activeCallPeerDeviceIdx = 0
                    _activeCall.value = MaxActiveCall(
                        callId = callId,
                        peerUserId = callerId,
                        peerName = payload.str("callerName") ?: caller?.fullName ?: "Звонок MAX",
                        peerAvatarUrl = caller?.avatarUrl,
                        isOutgoing = false,
                        isVideo = isVid,
                        phase = MaxCallPhase.INCOMING_RINGING,
                        callToken = token,
                        joinLink = joinLink,
                        endpointUrl = builtWs2Url,
                        iceServers = parsedIce
                    )
                    if (callerId > 0L && caller == null) {
                        scope.launch {
                            hydrateUsersByIds(listOf(callerId))
                            val resolved = usersById[callerId]
                            val cur = _activeCall.value
                            if (resolved != null && cur != null && cur.callId == callId) {
                                _activeCall.value = cur.copy(
                                    peerName = resolved.fullName,
                                    peerAvatarUrl = resolved.avatarUrl
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                // Catch any story/moment push payload regardless of server opcode version
                if (payload.containsKey("story") || payload.containsKey("stories") ||
                    payload.containsKey("storyFeeds") || payload.containsKey("moments")
                ) {
                    val harvested = MaxMappers.extractStoriesFromContainer(payload, usersById)
                    if (harvested.isNotEmpty()) {
                        mergeStories(harvested)
                        saveLocalStories(_stories.value)
                    }
                }
            }
        }
    }

    // --- Authentication Flows (Phone + SMS, QR Web Auth, 2FA, Registration) ---

    fun retryConnectionNow() {
        reconnectAttempt = 0
        strategyIndex = 0
        lastConnectionError = null
        connectSocket()
    }

    private suspend fun ensureHandshakeReady(
        preferMobileTcp: Boolean = true,
        maxWaitMs: Long = 22_000L
    ): Boolean {
        if (preferMobileTcp && transportMode != MaxTransportKind.TCP_BINARY && !handshakeCompleted) {
            strategyIndex = 0
            reconnectAttempt = 0
            lastConnectionError = null
            connectSocket()
        } else if (preferMobileTcp && transportMode == MaxTransportKind.WEBSOCKET_WEB) {
            strategyIndex = 0
            reconnectAttempt = 0
            lastConnectionError = null
            connectSocket()
        } else if (!handshakeCompleted && !isConnecting && !isSocketOpen) {
            reconnectAttempt = 0
            lastConnectionError = null
            connectSocket()
        }

        val methodsCount = negotiationMethods().size
        var waitedMs = 0L
        var attempts = 0
        while (!handshakeCompleted && waitedMs < maxWaitMs) {
            if (!isConnecting && !isSocketOpen) {
                if (attempts < methodsCount) {
                    attempts++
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

    private fun shouldRetryWithAnotherMethod(errorMsg: String): Boolean {
        val lower = errorMsg.lowercase()
        if (lower.contains("phone") && (lower.contains("wrong") || lower.contains("invalid"))) return false
        if (lower.contains("limit") || lower.contains("too many") || lower.contains("слишком часто")) return false
        return lower.contains("разорвано") ||
            lower.contains("переподключается") ||
            lower.contains("отправки") ||
            lower.contains("нет подключения") ||
            lower.contains("вовремя") ||
            lower.contains("устарело") ||
            lower.contains("unsupported") ||
            lower.contains("version") ||
            lower.contains("captcha") ||
            lower.contains("капч") ||
            lower.contains("проверка") ||
            lower.contains("forbidden") ||
            lower.contains("eof") ||
            lower.contains("closed") ||
            lower.contains("reset") ||
            lower.contains("broken pipe") ||
            lower.contains("timeout") ||
            lower.contains("handshake") ||
            lower.contains("ssl") ||
            lower.contains("закрыто")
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
            if (!ensureHandshakeReady(preferMobileTcp = true, maxWaitMs = 22_000L)) {
                val detail = lastConnectionError?.takeIf { it.isNotBlank() }
                _errors.tryEmit(
                    if (detail != null) "Не удалось подключиться к серверу MAX ($detail)"
                    else "Не удалось установить соединение с сервером MAX"
                )
                return@launch
            }

            val methodsCount = negotiationMethods().size
            var lastRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось отправить код"))
            var tries = 0

            while (tries < methodsCount) {
                tries++
                if (!handshakeCompleted) {
                    if (!ensureHandshakeReady(preferMobileTcp = false, maxWaitMs = 9_000L)) {
                        break
                    }
                }
                val activeProfile = activeProfileForCurrentMode()
                val modeBytes = computeModeFingerprint(activeProfile)
                val authPayloadMap = MaxPacketCodec.buildRequestCodeMap(
                    phone = cleanPhone,
                    type = "START_AUTH",
                    mode = modeBytes
                )
                val res = sendMapRequest(MaxOpcode.AUTH_REQUEST, authPayloadMap)
                lastRes = res
                if (res.isSuccess) break

                val errMsg = res.exceptionOrNull()?.message.orEmpty()
                if (!shouldRetryWithAnotherMethod(errMsg)) break

                val nextIdx = (strategyIndex + 1) % methodsCount
                if (nextIdx == 0 && tries >= methodsCount) break

                strategyIndex = nextIdx
                handshakeCompleted = false
                isSocketOpen = false
                reconnectAttempt = 0
                connectSocket()

                var waitMs = 0L
                while (!handshakeCompleted && waitMs < 9_000L) {
                    if (!isConnecting && !isSocketOpen) break
                    delay(120L)
                    waitMs += 120L
                }
            }

            lastRes.onSuccess { p ->
                val verifyToken = p.str("token").orEmpty()
                if (verifyToken.isBlank()) {
                    _errors.tryEmit("Сервер не вернул токен подтверждения")
                    return@onSuccess
                }
                val codeLen = p.intOrNull("codeLength") ?: 6
                val rawDuration = p.intOrNull("requestMaxDuration")
                val retryAfter = when {
                    rawDuration != null && rawDuration >= 1000 -> (rawDuration / 1000).coerceAtLeast(15)
                    rawDuration != null && rawDuration > 0 -> rawDuration
                    else -> p.intOrNull("retryAfter") ?: 60
                }
                _authStage.value = MaxAuthStage.WaitSmsCode(
                    phone = cleanPhone,
                    verifyToken = verifyToken,
                    codeLength = codeLen,
                    timeoutSeconds = retryAfter,
                    attemptMillis = platformEpochMillis()
                )
            }.onFailure { err ->
                val rawMsg = err.message ?: "Не удалось отправить код"
                val msg = if (isTransientSocketDrop(rawMsg)) {
                    "Сервер MAX временно сбросил соединение. Проверьте обход VPN в настройках или попробуйте ещё раз."
                } else {
                    rawMsg
                }
                if (transportMode == MaxTransportKind.WEBSOCKET_WEB &&
                    (msg.contains("captcha", ignoreCase = true) ||
                        msg.contains("проверка", ignoreCase = true) ||
                        msg.contains("капч", ignoreCase = true))
                ) {
                    strategyIndex = 0
                    _errors.tryEmit(
                        "Мобильный шлюз api.oneme.ru:443 недоступен в этой сети, а веб-шлюз запросил капчу. Используйте вход по QR MAX или повторите позже."
                    )
                } else {
                    _errors.tryEmit(msg)
                }
            }
        }
    }

    fun resendSmsCode() {
        val stage = _authStage.value as? MaxAuthStage.WaitSmsCode ?: return
        scope.launch {
            if (!handshakeCompleted) {
                if (!ensureHandshakeReady(preferMobileTcp = true, maxWaitMs = 9_000L)) {
                    _errors.tryEmit("Нет подключения к серверу MAX")
                    return@launch
                }
            }
            val activeProfile = activeProfileForCurrentMode()
            val modeBytes = computeModeFingerprint(activeProfile)
            val res = sendMapRequest(
                MaxOpcode.AUTH_REQUEST,
                MaxPacketCodec.buildRequestCodeMap(
                    phone = stage.phone,
                    type = "RESEND",
                    token = stage.verifyToken,
                    mode = modeBytes
                )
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
            qrStrategyIndex = 0
            val desired = qrNegotiationMethods().first()
            if (transportMode == desired.transportKind &&
                activeProfileOverride?.deviceType == desired.profileOverride?.deviceType &&
                activeProfileOverride?.appVersion == desired.profileOverride?.appVersion &&
                handshakeCompleted
            ) {
                requestQrCodeWithFallback()
            } else {
                pendingQrAuthOnOpen = true
                reconnectAttempt = 0
                connectSocket()
            }
        }
    }

    private suspend fun requestQrCodeWithFallback() {
        val qrMethods = qrNegotiationMethods()
        var lastErr = "Ошибка запроса QR-кода"
        var tries = 0
        while (tries < qrMethods.size) {
            tries++
            if (handshakeCompleted) {
                val res = sendRequest(MaxOpcode.QR_AUTH_REQUEST, buildJsonObject { })
                if (res.isSuccess) {
                    val p = res.getOrThrow()
                    val qrLink = p.str("qrLink") ?: p.str("url").orEmpty()
                    val trackId = p.str("trackId").orEmpty()
                    val intervalMs = (p.longOrNull("pollingInterval") ?: 3000L).coerceAtLeast(1500L)
                    val expiresAt = p.longOrNull("expiresAt") ?: (platformEpochMillis() + 180_000L)
                    if (qrLink.isNotBlank() && trackId.isNotBlank()) {
                        _authStage.value = MaxAuthStage.WaitQrCode(
                            qrLink = qrLink,
                            trackId = trackId,
                            pollingIntervalMs = intervalMs,
                            expiresAtMillis = expiresAt
                        )
                        startQrPolling(trackId, intervalMs)
                        return
                    }
                    lastErr = "Не удалось получить QR-код от MAX"
                } else {
                    lastErr = res.exceptionOrNull()?.message ?: lastErr
                }
            }

            if (tries >= qrMethods.size) break
            qrStrategyIndex = (qrStrategyIndex + 1) % qrMethods.size
            pendingQrAuthOnOpen = false
            handshakeCompleted = false
            isSocketOpen = false
            reconnectAttempt = 0
            val nextMethod = qrMethods[qrStrategyIndex]
            transportMode = nextMethod.transportKind
            activeProfileOverride = nextMethod.profileOverride
            activeBinaryVer = nextMethod.binaryProtocolVersion
            closeActiveSockets()
            val gen = connectionGeneration
            isConnecting = true
            when (nextMethod.transportKind) {
                MaxTransportKind.TCP_BINARY -> {
                    binarySocket.connect(
                        host = nextMethod.host,
                        port = MaxEndpoints.TCP_PORT,
                        listener = object : MaxBinarySocketListener {
                            override fun onOpen() {
                                scope.launch {
                                    if (gen != connectionGeneration) return@launch
                                    isSocketOpen = true
                                    isConnecting = false
                                    lastConnectionError = null
                                    performHandshakeOnly(gen)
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
                MaxTransportKind.WEBSOCKET_WEB -> {
                    val profile = nextMethod.profileOverride ?: MaxPacketCodec.webDeviceProfile()
                    webSocket.connect(
                        url = nextMethod.wsUrl,
                        origin = MaxEndpoints.ORIGIN,
                        userAgent = profile.headerUserAgent,
                        listener = object : MaxWebSocketListener {
                            override fun onOpen() {
                                scope.launch {
                                    if (gen != connectionGeneration) return@launch
                                    isSocketOpen = true
                                    isConnecting = false
                                    lastConnectionError = null
                                    performHandshakeOnly(gen)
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
            var waitMs = 0L
            while (!handshakeCompleted && waitMs < 9_000L) {
                if (!isConnecting && !isSocketOpen) break
                delay(120L)
                waitMs += 120L
            }
        }
        _errors.tryEmit(lastErr)
    }

    private suspend fun performHandshakeOnly(expectedGen: Int) {
        val helloRes = sendHandshakeForMode()
        if (expectedGen != connectionGeneration) return
        if (helloRes.isSuccess) {
            callsSeed = helloRes.getOrNull()?.longOrNull("callsSeed")
            handshakeCompleted = true
            reconnectAttempt = 0
            lastConnectionError = null
            startHeartbeat()
        } else {
            lastConnectionError = helloRes.exceptionOrNull()?.message ?: "Handshake failed"
            closeActiveSockets()
            isSocketOpen = false
            isConnecting = false
            handshakeCompleted = false
        }
    }

    private fun startQrPolling(trackId: String, intervalMs: Long) {
        qrPollJob?.cancel()
        qrPollJob = scope.launch {
            while (_authStage.value is MaxAuthStage.WaitQrCode) {
                delay(intervalMs)
                val currentQr = _authStage.value as? MaxAuthStage.WaitQrCode ?: break
                if (currentQr.trackId != trackId) break
                if (currentQr.expiresAtMillis > 0L && platformEpochMillis() > currentQr.expiresAtMillis) {
                    if (handshakeCompleted) {
                        requestQrCodeWithFallback()
                    } else {
                        _errors.tryEmit("Срок действия QR-кода истёк, нажмите «Обновить QR»")
                    }
                    break
                }
                if (!isSocketOpen || !handshakeCompleted) continue

                val pollRes = sendRequest(
                    MaxOpcode.QR_AUTH_POLL,
                    buildJsonObject { put("trackId", JsonPrimitive(trackId)) }
                )
                if (pollRes.isFailure) {
                    val err = pollRes.exceptionOrNull()?.message.orEmpty().lowercase()
                    if (err.contains("expired") || err.contains("track") || err.contains("not found")) {
                        requestQrCodeWithFallback()
                        break
                    }
                    continue
                }

                val p = pollRes.getOrThrow()
                val statusObj = p.obj("status")
                val loginAvail = statusObj?.boolOrNull("loginAvailable") ?: false
                val tokenAttrs = p.obj("tokenAttrs")
                val directToken = tokenAttrs?.obj("LOGIN")?.str("token") ?: p.str("token")
                if (!directToken.isNullOrBlank()) {
                    val loginRes = performTokenLogin(directToken)
                    if (loginRes.isFailure) {
                        _errors.tryEmit(loginRes.exceptionOrNull()?.message ?: "Ошибка входа по QR")
                    }
                    return@launch
                } else if (loginAvail) {
                    val confirmRes = sendRequest(
                        MaxOpcode.LOGIN_BY_QR,
                        buildJsonObject { put("trackId", JsonPrimitive(trackId)) }
                    )
                    confirmRes.onSuccess { cp ->
                        handleAuthTokenResponse(cp)
                        return@launch
                    }.onFailure { err ->
                        _errors.tryEmit(err.message ?: "Не удалось завершить вход по QR")
                        return@launch
                    }
                }
            }
        }
    }

    fun switchToPhoneAuth() {
        qrPollJob?.cancel()
        pendingQrAuthOnOpen = false
        _authStage.value = MaxAuthStage.WaitPhoneNumber
        if (transportMode != MaxTransportKind.TCP_BINARY) {
            strategyIndex = 0
            transportMode = MaxTransportKind.TCP_BINARY
            reconnectAttempt = 0
            connectSocket()
        }
    }

    fun submitTwoFactorPassword(password: String) {
        val stage = _authStage.value as? MaxAuthStage.WaitTwoFactor ?: return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.AUTH_LOGIN_CHECK_PASSWORD,
                buildJsonObject {
                    put("trackId", JsonPrimitive(stage.trackId))
                    put("password", JsonPrimitive(password))
                }
            )
            res.onSuccess { p ->
                val errMsg = p.str("error")
                if (!errMsg.isNullOrBlank()) {
                    _errors.tryEmit(errMsg)
                } else {
                    handleAuthTokenResponse(p)
                }
            }.onFailure { _errors.tryEmit(it.message ?: "Неверный пароль") }
        }
    }

    fun submitRegistration(firstName: String, lastName: String) {
        val stage = _authStage.value as? MaxAuthStage.WaitRegistration ?: return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.AUTH_CONFIRM,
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
            val res = performTokenLogin(loginToken)
            if (res.isFailure) {
                _errors.tryEmit(res.exceptionOrNull()?.message ?: "Не удалось выполнить вход MAX")
            }
            return
        }
        val challenge = payload.obj("passwordChallenge")
        if (challenge != null) {
            _authStage.value = MaxAuthStage.WaitTwoFactor(
                hint = challenge.str("hint").orEmpty(),
                trackId = challenge.str("trackId").orEmpty()
            )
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
            val res = performTokenLogin(fallbackToken)
            if (res.isFailure) {
                _errors.tryEmit(res.exceptionOrNull()?.message ?: "Не удалось выполнить вход MAX")
            }
        } else {
            _errors.tryEmit("Неизвестный ответ авторизации MAX")
        }
    }

    private suspend fun performTokenLogin(token: String): Result<JsonObject> {
        qrPollJob?.cancel()
        val activeProfile = activeProfileForCurrentMode()
        val configHash = storage.getString(slotKey(KEY_CONFIG_HASH)) ?: MaxEndpoints.DEFAULT_CONFIG_HASH
        val res = if (transportMode == MaxTransportKind.TCP_BINARY &&
            activeProfile.deviceType != "WEB" &&
            activeProfile.deviceType != "DESKTOP"
        ) {
            val ccf = computeModeFingerprint(activeProfile)
            sendMapRequest(
                MaxOpcode.LOGIN,
                MaxPacketCodec.buildMobileSyncMap(
                    token = token,
                    profile = activeProfile,
                    chatCacheFingerprint = ccf,
                    interactive = true,
                    configHash = configHash
                )
            )
        } else {
            sendMapRequest(
                MaxOpcode.LOGIN,
                MaxPacketCodec.buildWebSyncMap(
                    token = token,
                    interactive = true
                )
            )
        }
        return res.onSuccess { payload ->
            storage.putString(slotKey(KEY_AUTH_TOKEN), token)
            storage.putString(
                slotKey(KEY_AUTH_TRANSPORT),
                if (transportMode == MaxTransportKind.WEBSOCKET_WEB) "WEB" else "TCP"
            )
            payload.obj("config")?.str("hash")?.takeIf { it.isNotBlank() }?.let {
                storage.putString(slotKey(KEY_CONFIG_HASH), it)
            }
            applyLoginOrSyncPayload(payload)

            val login2Flags = payload.obj("login2Flags")
            if (login2Flags != null) {
                val needProfile = login2Flags.boolOrNull("profileEnabled") ?: false
                val contactEnabled = login2Flags.boolOrNull("contactEnabled") ?: false
                val configEnabled = login2Flags.boolOrNull("configEnabled") ?: false
                if (needProfile || contactEnabled || configEnabled) {
                    val savedHash = storage.getString(slotKey(KEY_CONFIG_HASH)) ?: MaxEndpoints.DEFAULT_CONFIG_HASH
                    runCatching {
                        sendRequest(
                            MaxOpcode.LOGIN2,
                            buildJsonObject {
                                put("needProfile", JsonPrimitive(needProfile))
                                put("contactsSync", JsonPrimitive(if (contactEnabled) 0 else -1))
                                put("configHash", JsonPrimitive(savedHash))
                            }
                        ).onSuccess { l2 ->
                            l2.obj("config")?.str("hash")?.takeIf { it.isNotBlank() }?.let {
                                storage.putString(slotKey(KEY_CONFIG_HASH), it)
                            }
                            applyLoginOrSyncPayload(l2)
                        }
                    }
                }
            }

            consecutiveLoginFailures = 0
            _authStage.value = MaxAuthStage.Ready
            _connectionStatus.value = MaxConnectionStatus.READY
            startRealtimeSyncLoop()
            fetchStories()
            scope.launch {
                hydrateMissingChatPeers()
            }
            // Only warm stickers in background if cache is empty or stale (>15 min) — avoids flooding MAX on every reconnect
            val nowMs = platformEpochMillis()
            if (_stickerSets.value.isEmpty() || (nowMs - lastStickerSyncMs) > 15 * 60_000L) {
                scope.launch {
                    delay(3_000L)
                    runCatching { fetchStickerSets(forceRefresh = _stickerSets.value.isEmpty()) }
                }
            }
            if (_folders.value.isEmpty()) {
                fetchFolders()
            }
        }
    }

    private fun recordChatParticipants(chatObj: JsonObject) {
        val cid = chatObj.longOrNull("id") ?: return
        val myId = _currentUser.value?.id ?: 0L
        val participantsObj = chatObj.obj("participants") ?: return
        val ids = mutableListOf<Long>()
        val perUser = chatParticipantReadMarks.getOrPut(cid) { LinkedHashMap() }
        var bestPeerReadMark = chatPeerReadMarks[cid] ?: 0L
        for ((key, value) in participantsObj) {
            val uid = key.toLongOrNull() ?: continue
            ids.add(uid)
            val rawMark = runCatching { value.jsonPrimitive.longOrNull }.getOrNull() ?: 0L
            val markVal = if (rawMark in 1L..9_999_999_999L) rawMark * 1000L else rawMark
            if (markVal > 0L) {
                val prev = perUser[uid] ?: 0L
                if (markVal > prev) perUser[uid] = markVal
            } else if (!perUser.containsKey(uid)) {
                perUser[uid] = 0L
            }
            if (uid != myId && markVal > bestPeerReadMark) {
                bestPeerReadMark = markVal
            }
        }
        if (ids.isNotEmpty()) {
            chatParticipantIds[cid] = ids
        }
        if (bestPeerReadMark > 0L) {
            chatPeerReadMarks[cid] = bestPeerReadMark
            propagatePeerReadMarkToMessages(cid, bestPeerReadMark)
        }
    }

    private fun propagatePeerReadMarkToMessages(chatId: Long, peerReadMarkMs: Long) {
        if (peerReadMarkMs <= 0L) return
        val current = _messagesByChat.value[chatId] ?: return
        var changed = false
        val updated = current.map { msg ->
            val tsMs = msg.timestampMs.takeIf { it > 0L } ?: (msg.timestampSec * 1000L)
            if (msg.isOutgoing && !msg.isRead && tsMs > 0L && tsMs <= peerReadMarkMs) {
                changed = true
                msg.copy(isRead = true)
            } else {
                msg
            }
        }
        if (changed) {
            val nextMap = _messagesByChat.value.toMutableMap()
            nextMap[chatId] = updated
            _messagesByChat.value = nextMap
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
            el.asObjOrNull()?.let { cObj ->
                recordChatParticipants(cObj)
                MaxMappers.parseChat(cObj, myId, usersById)?.let {
                    adjustChatUnreadForLocalReadState(applyLocalMuteOverride(it))
                }
            }
        }.orEmpty()

        if (parsedChats.isNotEmpty()) {
            _chats.value = sortChats(parsedChats)
        }
        val parsedStories = MaxMappers.extractStoriesFromContainer(payload, usersById)
        if (parsedStories.isNotEmpty()) {
            mergeStories(parsedStories)
            saveLocalStories(_stories.value)
        }
        // Harvest calls endpoint/appKey, stories endpoint, and sticker set IDs included in LOGIN / LOGIN2 / SYNC payloads
        runCatching {
            collectAssetIdsFromJson(payload.arr("stickerSets"), loginSyncedStickerSetIds)
            collectAssetIdsFromJson(payload.arr("favoriteStickers"), loginSyncedFavStickerIds)
            collectAssetIdsFromJson(payload.arr("recentStickers"), loginSyncedRecentStickerIds)
            payload.obj("config")?.let { cfg ->
                collectAssetIdsFromJson(cfg.arr("stickerSets"), loginSyncedStickerSetIds)
                cfg.obj("server")?.let { sCfg ->
                    val ep = sCfg.str("calls-endpoint")
                        ?: sCfg.str("callsEndpoint")
                        ?: sCfg.str("callsApiUrl")
                        ?: sCfg.str("calls_endpoint")
                    if (!ep.isNullOrBlank() && ep.startsWith("http", ignoreCase = true)) {
                        serverCallsApiUrl = ep
                    }
                    val stEp = sCfg.str("stories-endpoint")
                        ?: sCfg.str("storiesEndpoint")
                        ?: sCfg.str("storiesApiUrl")
                        ?: sCfg.str("storiesUrl")
                        ?: sCfg.str("moments-endpoint")
                    if (!stEp.isNullOrBlank() && stEp.startsWith("http", ignoreCase = true)) {
                        serverStoriesApiUrl = stEp
                    }
                    val ak = sCfg.str("calls-app-key")
                        ?: sCfg.str("callsAppKey")
                        ?: sCfg.str("callsApplicationKey")
                        ?: sCfg.str("applicationKey")
                        ?: sCfg.str("calls_app_key")
                    if (!ak.isNullOrBlank()) {
                        serverCallsAppKey = ak
                    }
                }
                cfg.obj("user")?.let { uCfg ->
                    collectAssetIdsFromJson(uCfg.arr("STICKERS_SETS"), loginSyncedStickerSetIds)
                    collectAssetIdsFromJson(uCfg.arr("stickerSets"), loginSyncedStickerSetIds)
                    collectAssetIdsFromJson(uCfg.arr("FAVORITE_STICKERS"), loginSyncedFavStickerIds)
                    collectAssetIdsFromJson(uCfg.arr("FAVORITE_STICKER_SETS"), loginSyncedStickerSetIds)
                }
            }
            payload.obj("assets")?.let { aMap ->
                collectAssetIdsFromJson(aMap.arr("STICKER_SET"), loginSyncedStickerSetIds)
                collectAssetIdsFromJson(aMap.arr("FAVORITE_STICKER_SET"), loginSyncedStickerSetIds)
                collectAssetIdsFromJson(aMap.arr("ANIMOJI_SET"), loginSyncedStickerSetIds)
                collectAssetIdsFromJson(aMap.arr("FAVORITE_STICKER"), loginSyncedFavStickerIds)
                collectAssetIdsFromJson(aMap.arr("RECENT"), loginSyncedRecentStickerIds)
            }
        }
        saveCachedSnapshot()
    }

    private fun applyHydratedUsersToChats() {
        val myId = _currentUser.value?.id ?: 0L
        _contacts.value = usersById.values.filter { it.id != myId && it.isContact }
        var changed = false
        val updated = _chats.value.map { chat ->
            val peerId = chat.peerUserId
            val peer = peerId?.let { usersById[it] }
            if (peer != null) {
                val needsTitle = chat.title.isBlank() ||
                    chat.title.startsWith("Чат #") ||
                    chat.title == "Чат MAX"
                val newTitle = if (needsTitle) peer.fullName else chat.title
                val newAvatar = chat.avatarUrl ?: peer.avatarUrl
                val newKind = if (chat.kind == MaxChatKind.DIALOG && peer.isBot) MaxChatKind.BOT else chat.kind
                val newWebAppUrl = chat.webAppUrl ?: peer.webAppUrl
                if (newTitle != chat.title ||
                    newAvatar != chat.avatarUrl ||
                    newKind != chat.kind ||
                    newWebAppUrl != chat.webAppUrl ||
                    peer.isOnline != chat.isOnline ||
                    peer.isVerified != chat.isVerified
                ) {
                    changed = true
                    chat.copy(
                        title = newTitle,
                        avatarUrl = newAvatar,
                        kind = newKind,
                        isOnline = peer.isOnline,
                        isVerified = peer.isVerified,
                        webAppUrl = newWebAppUrl
                    )
                } else {
                    chat
                }
            } else {
                chat
            }
        }
        if (changed) {
            _chats.value = sortChats(updated)
            saveCachedSnapshot()
        }
    }

    suspend fun hydrateUsersByIds(userIds: Collection<Long>): Int {
        val uniqueIds = userIds.filter { it > 0L }.distinct()
        if (uniqueIds.isEmpty() || !isSocketOpen || !handshakeCompleted) return 0
        var resolvedCount = 0
        for (chunk in uniqueIds.chunked(50)) {
            if (!isSocketOpen || !handshakeCompleted) break
            val reqPayload = buildJsonObject {
                put("contactIds", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
            }
            var res = sendRequest(MaxOpcode.CONTACT_INFO_BATCH, reqPayload)
            if (res.isFailure) {
                res = sendRequest(MaxOpcode.CONTACT_INFO, reqPayload)
            }
            val body = res.getOrNull() ?: continue
            val contactsArr = body.arr("contacts") ?: body.arr("users")
            contactsArr?.forEach { el ->
                el.asObjOrNull()?.let { cObj ->
                    val existing = usersById[cObj.longOrNull("id") ?: -1L]
                    MaxMappers.parseUser(cObj, existing)?.let { u ->
                        usersById[u.id] = u
                        resolvedCount++
                    }
                }
            }
        }
        if (resolvedCount > 0) {
            applyHydratedUsersToChats()
        }
        return resolvedCount
    }

    suspend fun hydrateMissingChatPeers(extraUserIds: Collection<Long> = emptyList()) {
        val myId = _currentUser.value?.id ?: 0L
        val needed = LinkedHashSet<Long>()
        for (chat in _chats.value) {
            val peerId = chat.peerUserId
            if (peerId != null && peerId > 0L && peerId != myId) {
                val cached = usersById[peerId]
                if (cached == null || chat.title.startsWith("Чат #") || chat.title.isBlank()) {
                    needed.add(peerId)
                }
            }
        }
        extraUserIds.filter { it > 0L && usersById[it] == null }.forEach { needed.add(it) }
        if (needed.isNotEmpty()) {
            hydrateUsersByIds(needed)
        }
    }

    fun logout() {
        realtimeSyncJob?.cancel()
        isRealtimeSyncInFlight = false
        scope.launch {
            runCatching { sendRequest(MaxOpcode.LOGOUT, buildJsonObject { }) }
            storage.remove(slotKey(KEY_AUTH_TOKEN))
            storage.remove(slotKey(KEY_AUTH_TRANSPORT))
            storage.remove(slotKey(KEY_SNAPSHOT))
            storage.remove(slotKey(KEY_MUTED_CHATS))
            usersById.clear()
            chatParticipantIds.clear()
            chatParticipantReadMarks.clear()
            localMutedOverrideByChat.clear()
            _currentUser.value = null
            _chats.value = emptyList()
            _messagesByChat.value = emptyMap()
            _folders.value = emptyList()
            _stories.value = emptyList()
            _contacts.value = emptyList()
            _authStage.value = MaxAuthStage.WaitPhoneNumber
            if (transportMode != MaxTransportKind.TCP_BINARY) {
                strategyIndex = 0
                transportMode = MaxTransportKind.TCP_BINARY
                reconnectAttempt = 0
                connectSocket()
            }
        }
    }

    // --- Chats & Messages ---

    fun setOpenChat(chatId: Long?) {
        val prevOpen = openChatId
        if (prevOpen != null && prevOpen != chatId && !privacyGhostRead) {
            // Ensure messages read while inside the chat are committed to MAX on exit too
            markChatRead(prevOpen)
        }
        openChatId = chatId
        if (chatId != null) {
            if (!privacyGhostRead) {
                _chats.value = _chats.value.map {
                    if (it.id == chatId) it.copy(unreadCount = 0) else it
                }
            }
            scope.launch {
                refreshChatHistory(chatId)
                markChatRead(chatId)
                val openedChat = _chats.value.firstOrNull { it.id == chatId }
                val botUid = openedChat?.peerUserId ?: 0L
                if (openedChat != null && openedChat.kind == MaxChatKind.BOT && openedChat.webAppUrl.isNullOrBlank() && botUid > 0L) {
                    probeBotWebAppUrl(botUid, chatId)
                }
            }
        }
    }

    private fun adjustChatUnreadForLocalReadState(chat: MaxChat): MaxChat {
        if (privacyGhostRead) return chat
        if (chat.id == openChatId) {
            return chat.copy(unreadCount = 0)
        }
        val localMark = localReadMarkByChat[chat.id] ?: 0L
        val lastMsgMs = chat.lastMessageTimestampMs.takeIf { it > 0L }
            ?: (chat.lastMessageTimestampSec * 1000L)
        return if (localMark > 0L && lastMsgMs > 0L && lastMsgMs <= localMark + 999L && chat.unreadCount > 0) {
            chat.copy(unreadCount = 0)
        } else {
            chat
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
            p.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                }
            }
            val hadBaseline = lastSeenChatMsgId.isNotEmpty()
            val prevChatsById = _chats.value.associateBy { it.id }
            val parsed = p.arr("chats")?.mapNotNull { el ->
                el.asObjOrNull()?.let { cObj ->
                    recordChatParticipants(cObj)
                    val parsedChat = MaxMappers.parseChat(cObj, myId, usersById) ?: return@let null
                    val lastObj = cObj.obj("lastMessage")
                    val parsedLast = if (lastObj != null && !MaxMappers.isMessageRemovedStatus(lastObj)) {
                        MaxMappers.parseMessage(lastObj, parsedChat.id, myId, usersById)
                            ?.takeIf { !it.text.startsWith(FLUX_CALL_SIGNAL_PREFIX) }
                    } else null
                    if (privacyKeepDeletedMessages && parsedLast != null) {
                        if (_messagesByChat.value[parsedChat.id].orEmpty().none { it.id == parsedLast.id }) {
                            upsertMessage(parsedChat.id, parsedLast)
                        }
                    }
                    val localDraft = _draftsByChat.value[parsedChat.id].orEmpty()
                    val withDraft = if (parsedChat.draftText.isBlank() && localDraft.isNotBlank()) {
                        parsedChat.copy(draftText = localDraft)
                    } else parsedChat
                    val finalChat = adjustChatUnreadForLocalReadState(applyLocalMuteOverride(withDraft))
                    val prevSeen = lastSeenChatMsgId[finalChat.id] ?: prevChatsById[finalChat.id]?.lastMessageId ?: 0L
                    if (finalChat.lastMessageId > prevSeen) {
                        lastSeenChatMsgId[finalChat.id] = finalChat.lastMessageId
                        if (hadBaseline &&
                            parsedLast != null &&
                            !parsedLast.isOutgoing &&
                            !finalChat.isMuted &&
                            localMutedOverrideByChat[finalChat.id] != true &&
                            !(isAppInForeground && openChatId == finalChat.id) &&
                            notifiedIncomingMsgIds.add(parsedLast.id)
                        ) {
                            if (notifiedIncomingMsgIds.size > 400) {
                                val iter = notifiedIncomingMsgIds.iterator()
                                if (iter.hasNext()) { iter.next(); iter.remove() }
                            }
                            _incomingMessageAlerts.tryEmit(parsedLast)
                        }
                    } else if (finalChat.lastMessageId > 0L && finalChat.id !in lastSeenChatMsgId) {
                        lastSeenChatMsgId[finalChat.id] = finalChat.lastMessageId
                    }
                    finalChat
                }
            }.orEmpty()
            if (parsed.isNotEmpty()) {
                val sorted = sortChats(parsed)
                if (sorted != _chats.value) {
                    _chats.value = sorted
                    saveCachedSnapshot()
                    scheduleSaveRecentMessages()
                }
                scope.launch { hydrateMissingChatPeers() }
            }
        }
    }

    suspend fun refreshChatHistory(chatId: Long, fromMillis: Long = platformEpochMillis()) {
        val nowMs = platformEpochMillis()
        val isLatestPage = fromMillis >= nowMs - 60_000L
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
            val previousList = _messagesByChat.value[chatId].orEmpty()
            val previousById = previousList.associateBy { it.id }
            val peerMark = chatPeerReadMarks[chatId] ?: 0L
            val activeStoryIds = _stories.value.map { it.id }.toSet()
            val explicitRemovedMessages = mutableListOf<MaxMessage>()

            val parsed = p.arr("messages")?.mapNotNull { el ->
                val obj = el.asObjOrNull() ?: return@mapNotNull null
                if (obj.str("text").orEmpty().startsWith(FLUX_CALL_SIGNAL_PREFIX)) return@mapNotNull null
                if (MaxMappers.isMessageRemovedStatus(obj)) {
                    val remId = obj.longOrNull("id") ?: obj.str("id")?.toLongOrNull()
                    if (remId != null && remId !in activeStoryIds) {
                        val candidate = previousById[remId]
                            ?: MaxMappers.parseMessage(obj, chatId, myId, usersById)?.takeIf {
                                it.text.isNotBlank() || it.attachments.isNotEmpty()
                            }
                        if (candidate != null) {
                            explicitRemovedMessages.add(candidate.copy(isDeletedByPeer = true))
                        }
                    }
                    return@mapNotNull null
                }
                val msg = MaxMappers.parseMessage(obj, chatId, myId, usersById) ?: return@mapNotNull null
                val prev = previousById[msg.id]
                val mergedAttachments = if (prev != null && msg.attachments.isNotEmpty() && prev.attachments.size == msg.attachments.size) {
                    msg.attachments.mapIndexed { idx, att ->
                        val prevAtt = prev.attachments[idx]
                        when {
                            att is MaxAttachment.Video && prevAtt is MaxAttachment.Video -> att.copy(
                                url = att.url ?: prevAtt.url,
                                localPath = att.localPath ?: prevAtt.localPath,
                                isVideoNote = att.isVideoNote || prevAtt.isVideoNote
                            )
                            att is MaxAttachment.Audio && prevAtt is MaxAttachment.Audio -> att.copy(
                                url = att.url ?: prevAtt.url,
                                localPath = att.localPath ?: prevAtt.localPath
                            )
                            att is MaxAttachment.File && prevAtt is MaxAttachment.File -> att.copy(
                                url = att.url ?: prevAtt.url,
                                localPath = att.localPath ?: prevAtt.localPath
                            )
                            att is MaxAttachment.Photo && prevAtt is MaxAttachment.Photo -> att.copy(
                                url = att.url ?: prevAtt.url,
                                localPath = att.localPath ?: prevAtt.localPath
                            )
                            else -> att
                        }
                    }
                } else msg.attachments
                val tsMs = msg.timestampMs.takeIf { it > 0L } ?: (msg.timestampSec * 1000L)
                val readFlag = msg.isRead || (msg.isOutgoing && peerMark > 0L && tsMs <= peerMark)
                val chatPinnedId = _chats.value.firstOrNull { it.id == chatId }?.pinnedMessageId
                val pinnedFlag = msg.isPinned || (chatPinnedId != null && msg.id == chatPinnedId)
                recordMessageEditIfNeeded(
                    chatId = chatId,
                    prev = prev,
                    incoming = msg.copy(attachments = mergedAttachments, isRead = readFlag, isPinned = pinnedFlag)
                )
            }.orEmpty()

            val byId = LinkedHashMap<Long, MaxMessage>()
            // Preserve older already-loaded messages and in-flight optimistic messages when paging or refreshing
            previousList.forEach { prev ->
                if ((prev.id > 0L && !prev.isDeletedByPeer) || prev.isSending) {
                    byId[prev.id] = prev
                }
            }
            val parsedIds = parsed.map { it.id }.toSet()
            val minParsedMs = parsed.minOfOrNull { it.timestampMs.takeIf { t -> t > 0L } ?: (it.timestampSec * 1000L) } ?: 0L
            val maxParsedMs = parsed.maxOfOrNull { it.timestampMs.takeIf { t -> t > 0L } ?: (it.timestampSec * 1000L) } ?: 0L

            // Detect peer-deleted messages that vanished within the fetched server window
            // When fetching the latest page, ALSO catch messages newer than maxParsedMs (deleted newest message!).
            val vanished = previousList.filter { prev ->
                val ts = prev.timestampMs.takeIf { t -> t > 0L } ?: (prev.timestampSec * 1000L)
                val inWindow = when {
                    parsed.isEmpty() -> isLatestPage
                    isLatestPage -> ts >= minParsedMs
                    else -> ts in minParsedMs..maxParsedMs
                }
                prev.id > 0L &&
                    prev.id !in parsedIds &&
                    prev.id !in activeStoryIds &&
                    !prev.isSending &&
                    !prev.isDeletedByPeer &&
                    inWindow
            }
            val allDeleted = (vanished + explicitRemovedMessages).distinctBy { it.id }
            if (allDeleted.isNotEmpty()) {
                if (privacyKeepDeletedMessages) {
                    val bucket = deletedMessagesByChat.getOrPut(chatId) { LinkedHashMap() }
                    for (v in allDeleted) {
                        val marked = v.copy(isDeletedByPeer = true)
                        bucket[marked.id] = marked
                        byId[marked.id] = marked
                    }
                    saveDeletedMessages()
                } else {
                    for (v in allDeleted) {
                        byId.remove(v.id)
                    }
                }
            }

            parsed.forEach { byId[it.id] = it }
            if (privacyKeepDeletedMessages) {
                deletedMessagesByChat[chatId]?.values?.forEach { delMsg ->
                    if (!byId.containsKey(delMsg.id)) {
                        byId[delMsg.id] = delMsg.copy(isDeletedByPeer = true)
                    }
                }
            }

            val chatPinnedId = _chats.value.firstOrNull { it.id == chatId }?.pinnedMessageId
            val sortedMessages = byId.values
                .map { m ->
                    if (chatPinnedId != null) m.copy(isPinned = m.id == chatPinnedId) else m
                }
                .sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
            if (sortedMessages != previousList) {
                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = sortedMessages
                _messagesByChat.value = map
                scheduleSaveRecentMessages()
                if (chatId == openChatId && !privacyGhostRead && isLatestPage && sortedMessages.isNotEmpty()) {
                    markChatRead(chatId)
                }
            }

            val pollRefs = parsed.mapNotNull { m ->
                val poll = m.attachments.firstOrNull { it is MaxAttachment.Poll } as? MaxAttachment.Poll
                if (poll != null && poll.pollId > 0L && m.id > 0L) m.id to poll.pollId else null
            }
            if (pollRefs.isNotEmpty()) {
                scope.launch { fetchPollUpdates(chatId, pollRefs) }
            }
        }
    }

    private fun retainOrRemoveDeletedMessages(chatId: Long, ids: Set<Long>) {
        val activeStoryIds = _stories.value.map { it.id }.toSet()
        val safeIds = ids.filterNot { it in activeStoryIds }.toSet()
        if (safeIds.isEmpty()) return
        val map = _messagesByChat.value.toMutableMap()
        val existing = map[chatId].orEmpty()
        if (privacyKeepDeletedMessages) {
            val bucket = deletedMessagesByChat.getOrPut(chatId) { LinkedHashMap() }
            val updated = existing.map { msg ->
                if (msg.id in safeIds) {
                    val marked = msg.copy(isDeletedByPeer = true)
                    bucket[marked.id] = marked
                    marked
                } else {
                    msg
                }
            }
            map[chatId] = updated
            _messagesByChat.value = map
            saveDeletedMessages()
        } else {
            map[chatId] = existing.filterNot { it.id in safeIds }
            _messagesByChat.value = map
        }
    }

    fun sendTextMessage(
        chatId: Long,
        text: String,
        replyToMessageId: Long? = null,
        silent: Boolean = false,
        scheduledTimeMs: Long? = null
    ) {
        sendFormattedTextMessage(
            chatId = chatId,
            text = text,
            entities = emptyList(),
            replyToMessageId = replyToMessageId,
            silent = silent,
            scheduledTimeMs = scheduledTimeMs
        )
    }

    fun sendFormattedTextMessage(
        chatId: Long,
        text: String,
        entities: List<MaxTextEntity>,
        replyToMessageId: Long? = null,
        silent: Boolean = false,
        scheduledTimeMs: Long? = null
    ) {
        val rawTrimmed = text.trim()
        if (rawTrimmed.isEmpty()) return

        val (finalText, finalEntities) = if (entities.isNotEmpty()) {
            val leadingTrim = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            val shifted = entities.mapNotNull { e ->
                val newStart = (e.offset - leadingTrim).coerceIn(0, rawTrimmed.length)
                val newEnd = (e.offset + e.length - leadingTrim).coerceIn(newStart, rawTrimmed.length)
                val newLen = newEnd - newStart
                if (newLen > 0) e.copy(offset = newStart, length = newLen) else null
            }
            rawTrimmed to shifted
        } else {
            MaxMappers.parseMarkdownEntities(rawTrimmed)
        }

        // Clear any saved draft for this chat immediately when sending
        if (_draftsByChat.value.containsKey(chatId)) {
            saveChatDraft(chatId, "")
        }

        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val effectiveScheduledMs = scheduledTimeMs?.takeIf { it > platformEpochMillis() + 5_000L }
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = finalText,
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true,
            entities = finalEntities,
            isScheduled = effectiveScheduledMs != null,
            scheduledAtSec = effectiveScheduledMs?.div(1000L) ?: 0L
        )
        if (effectiveScheduledMs == null) {
            upsertMessage(chatId, optimistic)
        }

        scope.launch {
            val elementsJson = MaxMappers.encodeEntitiesToJson(finalEntities, finalText.length)
            val messageObj = buildJsonObject {
                put("text", JsonPrimitive(finalText))
                put("cid", JsonPrimitive(cid))
                put("elements", elementsJson)
                put("attaches", JsonArray(emptyList()))
                if (replyToMessageId != null && replyToMessageId > 0L) {
                    put("link", buildJsonObject {
                        put("type", JsonPrimitive("REPLY"))
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(replyToMessageId))
                    })
                }
                if (effectiveScheduledMs != null) {
                    put("delayedAttributes", buildJsonObject {
                        put("timeToFire", JsonPrimitive(effectiveScheduledMs))
                        put("notifySender", JsonPrimitive(true))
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
                if (effectiveScheduledMs != null) {
                    _errors.tryEmit("Отложенное сообщение запланировано")
                    return@onSuccess
                }
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                val finalMsg = when {
                    serverMsg != null && serverMsg.entities.isEmpty() && finalEntities.isNotEmpty() ->
                        serverMsg.copy(entities = finalEntities)
                    serverMsg != null -> serverMsg
                    else -> optimistic.copy(isSending = false)
                }
                replaceOptimisticMessage(chatId, cid, finalMsg)
                updateChatFromIncomingMessage(chatId, finalMsg)
            }.onFailure { err ->
                if (effectiveScheduledMs == null) {
                    replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                }
                _errors.tryEmit(err.message ?: "Ошибка отправки")
            }
        }
    }

    fun sendTextSimple(
        chatId: Long,
        text: String,
        replyToMessageId: Long,
        silent: Boolean
    ) {
        sendTextMessage(
            chatId = chatId,
            text = text,
            replyToMessageId = if (replyToMessageId > 0L) replyToMessageId else null,
            silent = silent
        )
    }

    fun sendTextScheduledOrSilent(
        chatId: Long,
        text: String,
        replyToMessageId: Long,
        silent: Boolean,
        scheduledTimeMs: Long
    ) {
        sendTextMessage(
            chatId = chatId,
            text = text,
            replyToMessageId = if (replyToMessageId > 0L) replyToMessageId else null,
            silent = silent,
            scheduledTimeMs = if (scheduledTimeMs > 0L) scheduledTimeMs else null
        )
    }

    fun sendAttachmentBytes(
        chatId: Long,
        kind: String, // "PHOTO", "VIDEO", "AUDIO", "FILE"
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String = ""
    ) {
        sendAttachmentBytesExt(
            chatId = chatId,
            kind = kind,
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            caption = caption,
            isVideoNote = false,
            replyToMessageId = null
        )
    }

    fun sendAttachmentBytesExt(
        chatId: Long,
        kind: String, // "PHOTO", "VIDEO", "AUDIO", "FILE"
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String = "",
        isVideoNote: Boolean = false,
        replyToMessageId: Long? = null
    ) {
        sendAttachmentBytesWithDuration(
            chatId = chatId,
            kind = kind,
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            caption = caption,
            isVideoNote = isVideoNote,
            replyToMessageId = replyToMessageId,
            durationSec = 0
        )
    }

    /**
     * Komet-verified retry wrapper: MAX transcodes newly uploaded voice, video-note, video, and photo
     * attachments asynchronously and rejects MSG_SEND / STORIES_SEND with "attach.not.ready" for 1-5s.
     */
    private suspend fun sendRequestWithNotReadyRetry(
        opcode: Int,
        payload: JsonObject,
        maxAttempts: Int = 25,
        retryDelayMs: Long = 1_000L
    ): Result<JsonObject> {
        var lastResult: Result<JsonObject> = Result.failure(IllegalStateException("Запрос не выполнен"))
        for (attempt in 0 until maxAttempts) {
            val res = sendRequest(opcode, payload)
            lastResult = res
            if (res.isSuccess) return res
            val ex = res.exceptionOrNull()
            val code = (ex as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
            val msg = ex?.message.orEmpty().lowercase()
            val combined = "$code $msg"
            val isNotReady = combined.contains("not.ready") ||
                combined.contains("not_ready") ||
                combined.contains("processing") ||
                combined.contains("attach.processing") ||
                combined.contains("attach.not.ready") ||
                combined.contains("обрабатыва") ||
                combined.contains("не готов") ||
                combined.contains("попробуйте позже")
            if (!isNotReady || attempt == maxAttempts - 1) {
                return res
            }
            val waitMs = if (attempt < 3) 700L else retryDelayMs
            delay(waitMs)
        }
        return lastResult
    }

    fun sendAttachmentBytesWithDuration(
        chatId: Long,
        kind: String, // "PHOTO", "VIDEO", "AUDIO", "FILE"
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String = "",
        isVideoNote: Boolean = false,
        replyToMessageId: Long? = null,
        durationSec: Int = 0,
        localPath: String? = null
    ) {
        if (bytes.isEmpty()) {
            _errors.tryEmit("Пустой файл — запись слишком короткая")
            return
        }
        val myId = _currentUser.value?.id ?: 0L
        val nowMs = platformEpochMillis()
        val cid = -nowMs
        val optimisticAttach = when (kind) {
            "PHOTO" -> MaxAttachment.Photo(localPath = localPath)
            "VIDEO" -> MaxAttachment.Video(localPath = localPath, durationSec = durationSec, isVideoNote = isVideoNote)
            "AUDIO" -> MaxAttachment.Audio(localPath = localPath, durationSec = durationSec, isVoice = true)
            else -> MaxAttachment.File(localPath = localPath, fileName = fileName, sizeBytes = bytes.size.toLong())
        }
        val optimisticMsg = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = caption,
            timestampSec = nowMs / 1000L,
            timestampMs = nowMs,
            isSending = true,
            attachments = listOf(optimisticAttach)
        )
        upsertMessage(chatId, optimisticMsg)

        scope.launch {
            if (!isSocketOpen || !handshakeCompleted) {
                waitUntilConnected(4_500L)
            }
            fun extractUploadUrl(payload: JsonObject?): String? {
                if (payload == null) return null
                return payload.str("url")
                    ?: payload.arr("info")?.firstOrNull()?.asObjOrNull()?.str("url")
            }

            fun buildSendMessagePayload(attach: JsonObject, msgCid: Long): JsonObject = buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("message", buildJsonObject {
                    put("isLive", JsonPrimitive(false))
                    put("detectShare", JsonPrimitive(false))
                    if (caption.isNotEmpty()) put("text", JsonPrimitive(caption))
                    put("cid", JsonPrimitive(msgCid))
                    put("elements", JsonArray(emptyList()))
                    put("attaches", buildJsonArray { add(attach) })
                    if (replyToMessageId != null && replyToMessageId > 0L) {
                        put("link", buildJsonObject {
                            put("type", JsonPrimitive("REPLY"))
                            put("messageId", JsonPrimitive(replyToMessageId.toString()))
                        })
                    }
                })
                put("notify", JsonPrimitive(true))
            }

            // Ordered upload pipeline candidates per media kind so voice & video notes succeed across all MAX servers
            data class UploadPlan(
                val label: String,
                val initOpcode: Int,
                val initPayload: JsonObject,
                val attachMode: String // "PHOTO", "VIDEO_NOTE", "VIDEO", "AUDIO", "FILE"
            )

            val plans: List<UploadPlan> = when (kind) {
                "PHOTO" -> listOf(
                    UploadPlan("photo", MaxOpcode.PHOTO_UPLOAD, buildJsonObject { put("count", JsonPrimitive(1)) }, "PHOTO")
                )
                "VIDEO" -> if (isVideoNote) {
                    listOf(
                        UploadPlan(
                            "vnote_komet",
                            MaxOpcode.VIDEO_UPLOAD,
                            buildJsonObject {
                                put("uploaderType", JsonPrimitive(1))
                                put("type", JsonPrimitive(1))
                                put("count", JsonPrimitive(1))
                            },
                            "VIDEO_NOTE"
                        ),
                        UploadPlan(
                            "vnote_vtype",
                            MaxOpcode.VIDEO_UPLOAD,
                            buildJsonObject {
                                put("count", JsonPrimitive(1))
                                put("videoType", JsonPrimitive(1))
                            },
                            "VIDEO_NOTE"
                        ),
                        UploadPlan(
                            "vnote_plain",
                            MaxOpcode.VIDEO_UPLOAD,
                            buildJsonObject { put("count", JsonPrimitive(1)) },
                            "VIDEO_NOTE"
                        )
                    )
                } else {
                    listOf(
                        UploadPlan(
                            "video_komet",
                            MaxOpcode.VIDEO_UPLOAD,
                            buildJsonObject {
                                put("uploaderType", JsonPrimitive(0))
                                put("type", JsonPrimitive(0))
                                put("count", JsonPrimitive(1))
                            },
                            "VIDEO"
                        ),
                        UploadPlan(
                            "video_plain",
                            MaxOpcode.VIDEO_UPLOAD,
                            buildJsonObject { put("count", JsonPrimitive(1)) },
                            "VIDEO"
                        )
                    )
                }
                "AUDIO" -> listOf(
                    UploadPlan(
                        "audio_81",
                        MaxOpcode.AUDIO_UPLOAD_ALT,
                        buildJsonObject { put("count", JsonPrimitive(1)) },
                        "AUDIO"
                    ),
                    UploadPlan(
                        "audio_82_komet",
                        MaxOpcode.VIDEO_UPLOAD,
                        buildJsonObject {
                            put("uploaderType", JsonPrimitive(1))
                            put("type", JsonPrimitive(2))
                            put("count", JsonPrimitive(1))
                        },
                        "AUDIO"
                    ),
                    UploadPlan(
                        "audio_82_flag",
                        MaxOpcode.VIDEO_UPLOAD,
                        buildJsonObject {
                            put("count", JsonPrimitive(1))
                            put("audio", JsonPrimitive(true))
                        },
                        "AUDIO"
                    ),
                    UploadPlan(
                        "audio_file_fallback",
                        MaxOpcode.FILE_UPLOAD,
                        buildJsonObject { put("count", JsonPrimitive(1)) },
                        "FILE"
                    )
                )
                else -> listOf(
                    UploadPlan("file", MaxOpcode.FILE_UPLOAD, buildJsonObject { put("count", JsonPrimitive(1)) }, "FILE")
                )
            }

            var finalSendRes: Result<JsonObject>? = null
            var lastErrorMsg: String? = null
            var attemptCid = cid

            for (plan in plans) {
                val initRes = sendRequest(plan.initOpcode, plan.initPayload)
                val initPayload = initRes.getOrNull()
                val uploadUrl = extractUploadUrl(initPayload)
                if (initPayload == null || uploadUrl.isNullOrBlank()) {
                    lastErrorMsg = initRes.exceptionOrNull()?.message ?: lastErrorMsg
                    continue
                }
                val infoObj = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()
                val uploadedBody = platformHttpUpload(
                    uploadUrl = uploadUrl,
                    fieldName = "file",
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes
                )
                if (uploadedBody == null) {
                    lastErrorMsg = "Не удалось загрузить файл на сервер MAX"
                    continue
                }
                val parsedUpload = runCatching {
                    val trimmed = uploadedBody.trim()
                    if (trimmed.startsWith("{")) {
                        MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), trimmed)
                    } else null
                }.getOrNull()

                val durMs = (if (durationSec > 0) durationSec else 1) * 1000L
                val candidateAttaches = mutableListOf<JsonObject>()
                when (plan.attachMode) {
                    "PHOTO" -> {
                        val token = parsedUpload?.obj("photos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                            ?: parsedUpload?.str("photoToken")
                            ?: parsedUpload?.str("token")
                            ?: infoObj?.str("token")
                            ?: initPayload.str("token").orEmpty()
                        if (token.isNotBlank()) {
                            candidateAttaches.add(
                                buildJsonObject {
                                    put("_type", JsonPrimitive("PHOTO"))
                                    put("photoToken", JsonPrimitive(token))
                                }
                            )
                        }
                    }
                    "VIDEO_NOTE", "VIDEO" -> {
                        val vidId = infoObj?.longOrNull("videoId")
                            ?: initPayload.longOrNull("videoId")
                            ?: parsedUpload?.longOrNull("videoId")
                            ?: infoObj?.longOrNull("id")
                            ?: initPayload.longOrNull("id")
                            ?: parsedUpload?.longOrNull("id")
                            ?: 0L
                        val token = infoObj?.str("token")
                            ?: initPayload.str("token")
                            ?: parsedUpload?.str("videoToken")
                            ?: parsedUpload?.str("token")
                            ?: parsedUpload?.obj("videos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                            ?: ""
                        if (plan.attachMode == "VIDEO_NOTE") {
                            candidateAttaches.add(
                                buildJsonObject {
                                    put("_type", JsonPrimitive("VIDEO"))
                                    put("videoType", JsonPrimitive(1))
                                    if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                    put("duration", JsonPrimitive(durMs))
                                }
                            )
                            candidateAttaches.add(
                                buildJsonObject {
                                    put("_type", JsonPrimitive("VIDEO"))
                                    put("videoType", JsonPrimitive(0))
                                    if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                    put("duration", JsonPrimitive(durMs))
                                }
                            )
                        } else {
                            candidateAttaches.add(
                                buildJsonObject {
                                    put("_type", JsonPrimitive("VIDEO"))
                                    put("videoType", JsonPrimitive(0))
                                    if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                    if (durationSec > 0) put("duration", JsonPrimitive(durMs))
                                }
                            )
                        }
                    }
                    "AUDIO" -> {
                        val audId = infoObj?.longOrNull("audioId")
                            ?: initPayload.longOrNull("audioId")
                            ?: parsedUpload?.longOrNull("audioId")
                            ?: infoObj?.longOrNull("videoId")
                            ?: initPayload.longOrNull("videoId")
                            ?: infoObj?.longOrNull("fileId")
                            ?: initPayload.longOrNull("fileId")
                            ?: parsedUpload?.longOrNull("fileId")
                            ?: infoObj?.longOrNull("id")
                            ?: initPayload.longOrNull("id")
                            ?: parsedUpload?.longOrNull("id")
                            ?: 0L
                        val token = infoObj?.str("token")
                            ?: initPayload.str("token")
                            ?: parsedUpload?.str("audioToken")
                            ?: parsedUpload?.str("token")
                            ?: parsedUpload?.obj("audios")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                            ?: ""
                        candidateAttaches.add(
                            buildJsonObject {
                                put("_type", JsonPrimitive("AUDIO"))
                                if (audId > 0L) put("audioId", JsonPrimitive(audId))
                                if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                put("duration", JsonPrimitive(durMs))
                            }
                        )
                        // Minimal AUDIO attach fallback without duration in case server strictly validates schema
                        candidateAttaches.add(
                            buildJsonObject {
                                put("_type", JsonPrimitive("AUDIO"))
                                if (audId > 0L) put("audioId", JsonPrimitive(audId))
                                if (token.isNotBlank()) put("token", JsonPrimitive(token))
                            }
                        )
                    }
                    else -> {
                        val fileId = infoObj?.longOrNull("fileId")
                            ?: initPayload.longOrNull("fileId")
                            ?: parsedUpload?.longOrNull("fileId")
                            ?: infoObj?.longOrNull("id")
                            ?: initPayload.longOrNull("id")
                            ?: 0L
                        val token = infoObj?.str("token")
                            ?: initPayload.str("token")
                            ?: parsedUpload?.str("token").orEmpty()
                        candidateAttaches.add(
                            buildJsonObject {
                                put("_type", JsonPrimitive("FILE"))
                                if (fileId > 0L) put("fileId", JsonPrimitive(fileId))
                                if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                put("name", JsonPrimitive(fileName))
                            }
                        )
                    }
                }

                for (attachCandidate in candidateAttaches) {
                    val res = sendRequestWithNotReadyRetry(
                        opcode = MaxOpcode.MSG_SEND,
                        payload = buildSendMessagePayload(attachCandidate, attemptCid),
                        maxAttempts = if (kind == "VIDEO" || kind == "AUDIO") 25 else 12,
                        retryDelayMs = 1_000L
                    )
                    if (res.isSuccess) {
                        finalSendRes = res
                        break
                    } else {
                        lastErrorMsg = res.exceptionOrNull()?.message ?: lastErrorMsg
                        attemptCid--
                    }
                }
                if (finalSendRes != null) break
            }

            val sendRes = finalSendRes ?: Result.failure(IllegalStateException(lastErrorMsg ?: "Ошибка отправки медиа"))
            sendRes.onSuccess { p ->
                val curMyId = _currentUser.value?.id ?: 0L
                val parsed = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, curMyId, usersById) }
                if (parsed != null) {
                    val patchedAttaches = parsed.attachments.map { att ->
                        when {
                            kind == "VIDEO" && att is MaxAttachment.Video -> att.copy(
                                isVideoNote = isVideoNote || att.isVideoNote,
                                durationSec = if (att.durationSec > 0) att.durationSec else durationSec,
                                localPath = localPath ?: att.localPath
                            )
                            kind == "AUDIO" && att is MaxAttachment.Audio -> att.copy(
                                durationSec = if (att.durationSec > 0) att.durationSec else durationSec,
                                localPath = localPath ?: att.localPath
                            )
                            kind == "PHOTO" && att is MaxAttachment.Photo -> att.copy(
                                localPath = localPath ?: att.localPath
                            )
                            kind == "FILE" && att is MaxAttachment.File -> att.copy(
                                localPath = localPath ?: att.localPath
                            )
                            else -> att
                        }
                    }
                    val finalMsg = parsed.copy(attachments = patchedAttaches.ifEmpty { listOf(optimisticAttach) })
                    replaceOptimisticMessage(chatId, cid, finalMsg)
                    updateChatFromIncomingMessage(chatId, finalMsg)
                } else {
                    replaceOptimisticMessage(chatId, cid, optimisticMsg.copy(isSending = false))
                }
            }.onFailure {
                markOptimisticFailed(chatId, cid)
                _errors.tryEmit(it.message ?: "Ошибка отправки медиа")
            }
        }
    }

    /**
     * Uploads and sends up to 10 photos/videos as a single MAX multi-attachment album message
     * (automatically splitting larger batches into chunks of 10).
     */
    fun sendMediaAlbumBytes(
        chatId: Long,
        items: List<MaxMediaUploadItem>,
        caption: String = "",
        replyToMessageId: Long? = null
    ) {
        val valid = items.filter { it.bytes.isNotEmpty() }
        if (valid.isEmpty()) {
            _errors.tryEmit("Не выбрано ни одного медиафайла")
            return
        }
        if (valid.size == 1) {
            val single = valid.first()
            sendAttachmentBytesWithDuration(
                chatId = chatId,
                kind = single.kind,
                fileName = single.fileName,
                mimeType = single.mimeType,
                bytes = single.bytes,
                caption = caption,
                isVideoNote = false,
                replyToMessageId = replyToMessageId,
                durationSec = single.durationSec,
                localPath = single.localPath
            )
            return
        }

        val chunks = valid.chunked(10)
        chunks.forEachIndexed { chunkIdx, batch ->
            val batchCaption = if (chunkIdx == 0) caption else ""
            val batchReplyId = if (chunkIdx == 0) replyToMessageId else null
            val myId = _currentUser.value?.id ?: 0L
            val nowMs = platformEpochMillis() + chunkIdx
            val cid = -Random.nextLong(100_000L, 9_999_999_999L)
            val optimisticAttaches = batch.map { item ->
                if (item.kind == "VIDEO") {
                    MaxAttachment.Video(localPath = item.localPath, durationSec = item.durationSec, isVideoNote = false)
                } else {
                    MaxAttachment.Photo(localPath = item.localPath)
                }
            }
            val optimisticMsg = MaxMessage(
                id = cid,
                chatId = chatId,
                senderId = myId,
                senderName = _currentUser.value?.fullName ?: "Вы",
                senderAvatarUrl = _currentUser.value?.avatarUrl,
                isOutgoing = true,
                text = batchCaption,
                timestampSec = nowMs / 1000L,
                timestampMs = nowMs,
                isSending = true,
                attachments = optimisticAttaches
            )
            upsertMessage(chatId, optimisticMsg)

            scope.launch {
                val uploadedAttaches = mutableListOf<JsonObject>()
                val uploadedLocals = mutableListOf<String?>()

                for (item in batch) {
                    val isVideo = item.kind == "VIDEO"
                    val initRes = if (isVideo) {
                        sendRequest(
                            MaxOpcode.VIDEO_UPLOAD,
                            buildJsonObject {
                                put("uploaderType", JsonPrimitive(0))
                                put("type", JsonPrimitive(0))
                                put("count", JsonPrimitive(1))
                            }
                        )
                    } else {
                        sendRequest(MaxOpcode.PHOTO_UPLOAD, buildJsonObject { put("count", JsonPrimitive(1)) })
                    }
                    val initPayload = initRes.getOrNull() ?: continue
                    val infoObj = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()
                    val uploadUrl = initPayload.str("url") ?: infoObj?.str("url") ?: continue
                    val uploadedBody = platformHttpUpload(
                        uploadUrl = uploadUrl,
                        fieldName = "file",
                        fileName = item.fileName,
                        mimeType = item.mimeType,
                        bytes = item.bytes
                    ) ?: continue
                    val parsedUpload = runCatching {
                        if (uploadedBody.trim().startsWith("{")) {
                            MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), uploadedBody)
                        } else null
                    }.getOrNull()

                    val attachJson = if (isVideo) {
                        buildJsonObject {
                            put("_type", JsonPrimitive("VIDEO"))
                            put("videoType", JsonPrimitive(0))
                            val vidId = infoObj?.longOrNull("videoId")
                                ?: parsedUpload?.longOrNull("videoId")
                                ?: infoObj?.longOrNull("id")
                                ?: 0L
                            if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                            val token = infoObj?.str("token") ?: parsedUpload?.str("token").orEmpty()
                            if (token.isNotBlank()) put("token", JsonPrimitive(token))
                            if (item.durationSec > 0) put("duration", JsonPrimitive(item.durationSec * 1000L))
                        }
                    } else {
                        val token = parsedUpload?.obj("photos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                            ?: parsedUpload?.str("token").orEmpty()
                        if (token.isBlank()) continue
                        buildJsonObject {
                            put("_type", JsonPrimitive("PHOTO"))
                            put("photoToken", JsonPrimitive(token))
                        }
                    }
                    uploadedAttaches.add(attachJson)
                    uploadedLocals.add(item.localPath)
                }

                if (uploadedAttaches.isEmpty()) {
                    markOptimisticFailed(chatId, cid)
                    _errors.tryEmit("Не удалось загрузить медиа на сервер MAX")
                    return@launch
                }

                val msgObj = buildJsonObject {
                    put("isLive", JsonPrimitive(false))
                    put("detectShare", JsonPrimitive(false))
                    if (batchCaption.isNotEmpty()) put("text", JsonPrimitive(batchCaption))
                    put("cid", JsonPrimitive(cid))
                    put("elements", JsonArray(emptyList()))
                    put("attaches", buildJsonArray { uploadedAttaches.forEach { add(it) } })
                    if (batchReplyId != null && batchReplyId > 0L) {
                        put("link", buildJsonObject {
                            put("type", JsonPrimitive("REPLY"))
                            put("messageId", JsonPrimitive(batchReplyId.toString()))
                        })
                    }
                }
                val sendRes = sendRequestWithNotReadyRetry(
                    opcode = MaxOpcode.MSG_SEND,
                    payload = buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("message", msgObj)
                        put("notify", JsonPrimitive(true))
                    },
                    maxAttempts = 20,
                    retryDelayMs = 1_000L
                )
                sendRes.onSuccess { p ->
                    val curMyId = _currentUser.value?.id ?: 0L
                    val parsed = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, curMyId, usersById) }
                    if (parsed != null) {
                        val patched = parsed.attachments.mapIndexed { idx, att ->
                            val lp = uploadedLocals.getOrNull(idx)
                            when (att) {
                                is MaxAttachment.Photo -> att.copy(localPath = lp ?: att.localPath)
                                is MaxAttachment.Video -> att.copy(localPath = lp ?: att.localPath)
                                else -> att
                            }
                        }
                        val finalMsg = parsed.copy(attachments = patched.ifEmpty { optimisticAttaches })
                        replaceOptimisticMessage(chatId, cid, finalMsg)
                        updateChatFromIncomingMessage(chatId, finalMsg)
                    } else {
                        replaceOptimisticMessage(chatId, cid, optimisticMsg.copy(isSending = false))
                    }
                }.onFailure { err ->
                    markOptimisticFailed(chatId, cid)
                    _errors.tryEmit(err.message ?: "Ошибка отправки альбома")
                }
            }
        }
    }

    /**
     * Resolves a fresh playable MP4/HLS URL for MAX videos & circular video notes via VIDEO_PLAY_URL (83),
     * and caches the resolved URL directly on the message in state.
     */
    suspend fun resolveVideoPlayUrl(
        chatId: Long,
        messageId: Long,
        videoId: Long,
        token: String = ""
    ): String? {
        if (videoId <= 0L || !isSocketOpen || !handshakeCompleted) return null
        val res = sendRequest(
            MaxOpcode.VIDEO_PLAY_URL,
            buildJsonObject {
                put("videoId", JsonPrimitive(videoId))
                put("chatId", JsonPrimitive(chatId))
                put("messageId", JsonPrimitive(messageId))
                if (token.isNotBlank()) put("token", JsonPrimitive(token))
            }
        ).getOrNull() ?: return null

        val resolved = res.str("MP4_720")
            ?: res.str("MP4_480")
            ?: res.str("MP4_360")
            ?: res.str("MP4_1080")
            ?: res.str("mp4_720")
            ?: res.str("mp4_480")
            ?: res.str("mp4_360")
            ?: res.str("url")
            ?: res.str("HLS")
            ?: res.str("hls")
            ?: res.str("external")
            ?: res.obj("urls")?.let { u ->
                u.str("MP4_720") ?: u.str("MP4_480") ?: u.str("MP4_360") ?: u.str("MP4_1080")
                    ?: u.values.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            }
            ?: res.values.firstOrNull { el ->
                runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.startsWith("http") == true
            }?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

        if (!resolved.isNullOrBlank()) {
            patchMessageAttachmentUrl(chatId, messageId, resolved)
        }
        return resolved
    }

    /**
     * Resolves a fresh download/stream URL for MAX files & voice/audio messages.
     * For audio/voice, tries Komet-verified AUDIO_PLAY (301) FIRST, then FILE_DOWNLOAD_URL (88), then VIDEO_PLAY_URL (83).
     */
    suspend fun resolveFileOrAudioUrl(
        chatId: Long,
        messageId: Long,
        mediaId: Long,
        token: String = "",
        isAudio: Boolean = false
    ): String? {
        if ((mediaId <= 0L && token.isBlank()) || !isSocketOpen || !handshakeCompleted) return null
        var resolved: String? = null
        if (isAudio) {
            val audioPlayRes = sendRequest(
                MaxOpcode.AUDIO_PLAY,
                buildJsonObject {
                    if (mediaId > 0L) put("audioId", JsonPrimitive(mediaId))
                    if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                    if (messageId != 0L) put("messageId", JsonPrimitive(messageId))
                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                }
            ).getOrNull()
            resolved = audioPlayRes?.str("url")
                ?: audioPlayRes?.str("audioUrl")
                ?: audioPlayRes?.str("mp3Url")
                ?: audioPlayRes?.str("downloadUrl")
                ?: audioPlayRes?.values?.firstOrNull { el ->
                    runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()?.startsWith("http") == true
                }?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        }
        if (resolved.isNullOrBlank() && mediaId > 0L) {
            val fileRes = sendRequest(
                MaxOpcode.FILE_DOWNLOAD_URL,
                buildJsonObject {
                    put("fileId", JsonPrimitive(mediaId))
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                }
            ).getOrNull()
            resolved = fileRes?.str("url") ?: fileRes?.str("downloadUrl")
        }
        if (resolved.isNullOrBlank() && isAudio && mediaId > 0L) {
            resolved = resolveVideoPlayUrl(chatId, messageId, mediaId, token)
        }
        if (!resolved.isNullOrBlank()) {
            patchMessageAttachmentUrl(chatId, messageId, resolved)
        }
        return resolved
    }

    fun resolveVideoPlayUrlAsync(
        chatId: Long,
        messageId: Long,
        videoId: Long,
        token: String,
        onComplete: (String?) -> Unit
    ) {
        scope.launch {
            val u = runCatching { resolveVideoPlayUrl(chatId, messageId, videoId, token) }.getOrNull()
            onComplete(u)
        }
    }

    fun resolveAudioPlayUrlAsync(
        chatId: Long,
        messageId: Long,
        audioId: Long,
        token: String,
        onComplete: (String?) -> Unit
    ) {
        scope.launch {
            val u = runCatching { resolveFileOrAudioUrl(chatId, messageId, audioId, token, isAudio = true) }.getOrNull()
            onComplete(u)
        }
    }

    private fun patchMessageAttachmentUrl(chatId: Long, messageId: Long, url: String) {
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId] ?: return
        map[chatId] = list.map { msg ->
            if (msg.id != messageId) msg
            else msg.copy(
                attachments = msg.attachments.map { att ->
                    when (att) {
                        is MaxAttachment.Video -> att.copy(url = url)
                        is MaxAttachment.Audio -> att.copy(url = url)
                        is MaxAttachment.File -> att.copy(url = url)
                        else -> att
                    }
                }
            )
        }
        _messagesByChat.value = map
    }

    private fun markOptimisticFailed(chatId: Long, cid: Long) {
        val map = _messagesByChat.value.toMutableMap()
        map[chatId] = map[chatId].orEmpty().map { m ->
            if (m.id == cid) m.copy(isSending = false, isFailed = true) else m
        }
        _messagesByChat.value = map
    }

    fun sendLocationAttachment(
        chatId: Long,
        latitude: Double,
        longitude: Double,
        accuracy: Double = 10.0,
        replyToMessageId: Long? = null
    ) {
        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = "",
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true,
            attachments = listOf(MaxAttachment.Location(latitude = latitude, longitude = longitude))
        )
        upsertMessage(chatId, optimistic)

        scope.launch {
            val attachJson = buildJsonObject {
                put("_type", JsonPrimitive("LOCATION"))
                put("latitude", JsonPrimitive(latitude))
                put("longitude", JsonPrimitive(longitude))
                put("altitude", JsonPrimitive(0.0))
                put("accuracy", JsonPrimitive(accuracy))
                put("livePeriod", JsonPrimitive(0))
            }
            val res = sendAttachmentMessageRaw(chatId, cid, attachJson, "", replyToMessageId)
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                val finalMsg = serverMsg ?: optimistic.copy(isSending = false)
                replaceOptimisticMessage(chatId, cid, finalMsg)
                updateChatFromIncomingMessage(chatId, finalMsg)
            }.onFailure { err ->
                replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit(err.message ?: "Не удалось отправить геолокацию")
            }
        }
    }

    fun sendContactAttachment(
        chatId: Long,
        userId: Long,
        firstName: String,
        lastName: String,
        phone: String,
        replyToMessageId: Long? = null
    ) {
        val fullName = listOf(firstName.trim(), lastName.trim()).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Контакт" }
        val cleanPhone = phone.trim()
        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = "",
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true,
            attachments = listOf(MaxAttachment.Contact(name = fullName, phone = cleanPhone, userId = userId))
        )
        upsertMessage(chatId, optimistic)

        scope.launch {
            val attachJson = buildJsonObject {
                put("_type", JsonPrimitive("CONTACT"))
                if (userId > 0L) put("contactId", JsonPrimitive(userId))
                put("name", JsonPrimitive(fullName))
                if (firstName.isNotBlank()) put("firstName", JsonPrimitive(firstName.trim()))
                if (lastName.isNotBlank()) put("lastName", JsonPrimitive(lastName.trim()))
                if (cleanPhone.isNotBlank()) put("phone", JsonPrimitive(cleanPhone))
            }
            val res = sendAttachmentMessageRaw(chatId, cid, attachJson, "", replyToMessageId)
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                val finalMsg = serverMsg ?: optimistic.copy(isSending = false)
                replaceOptimisticMessage(chatId, cid, finalMsg)
                updateChatFromIncomingMessage(chatId, finalMsg)
            }.onFailure { err ->
                replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit(err.message ?: "Не удалось отправить контакт")
            }
        }
    }

    fun sendPollAttachment(
        chatId: Long,
        question: String,
        options: List<String>,
        isAnonymous: Boolean = true,
        allowMultiple: Boolean = false,
        replyToMessageId: Long? = null
    ) {
        val cleanQ = question.trim()
        val cleanOpts = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanQ.isEmpty() || cleanOpts.size < 2) return
        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val pollOptions = cleanOpts.mapIndexed { idx, txt -> MaxPollOption(id = idx, text = txt) }
        val optimisticPoll = MaxAttachment.Poll(
            pollId = cid,
            question = cleanQ,
            options = pollOptions,
            totalVoters = 0,
            isAnonymous = isAnonymous,
            allowMultiple = allowMultiple
        )
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = "",
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true,
            attachments = listOf(optimisticPoll)
        )
        upsertMessage(chatId, optimistic)

        scope.launch {
            // MAX poll settings bitmask (verified against Komet):
            // bit 0 (1) = multiple choice, bit 2 (4) = anonymous
            var flags = 0
            if (allowMultiple) flags = flags or 1
            if (isAnonymous) flags = flags or 4
            val attachJson = buildJsonObject {
                put("_type", JsonPrimitive("POLL"))
                put("title", JsonPrimitive(cleanQ))
                put("answers", buildJsonArray {
                    cleanOpts.forEach { txt ->
                        add(buildJsonObject {
                            put("text", JsonPrimitive(txt))
                        })
                    }
                })
                put("settings", JsonPrimitive(flags))
            }
            val res = sendAttachmentMessageRaw(chatId, cid, attachJson, "", replyToMessageId)
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                val finalMsg = if (serverMsg != null) {
                    if (serverMsg.attachments.any { it is MaxAttachment.Poll }) serverMsg
                    else serverMsg.copy(attachments = listOf(optimisticPoll))
                } else {
                    optimistic.copy(isSending = false)
                }
                replaceOptimisticMessage(chatId, cid, finalMsg)
                updateChatFromIncomingMessage(chatId, finalMsg)
            }.onFailure { err ->
                replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit(err.message ?: "Не удалось создать опрос")
            }
        }
    }

    fun votePoll(chatId: Long, messageId: Long, optionIds: List<Int>) {
        if (optionIds.isEmpty()) return
        val tappedSet = optionIds.toSet()
        val previousList = _messagesByChat.value[chatId].orEmpty()
        var targetPollId = 0L
        var finalChosenIds: List<Int> = optionIds

        // Optimistic update so poll progress bars react instantly
        val updatedList = previousList.map { msg ->
            if (msg.id != messageId) msg
            else {
                msg.copy(
                    attachments = msg.attachments.map { att ->
                        if (att is MaxAttachment.Poll) {
                            targetPollId = att.pollId
                            val hadVoted = att.options.any { it.isChosen }
                            val updatedOpts = att.options.map { opt ->
                                val nowChosen = if (att.allowMultiple) {
                                    if (opt.id in tappedSet) !opt.isChosen else opt.isChosen
                                } else {
                                    if (opt.id in tappedSet) !opt.isChosen else false
                                }
                                val delta = when {
                                    nowChosen && !opt.isChosen -> 1
                                    !nowChosen && opt.isChosen -> -1
                                    else -> 0
                                }
                                opt.copy(votes = (opt.votes + delta).coerceAtLeast(0), isChosen = nowChosen)
                            }
                            finalChosenIds = updatedOpts.filter { it.isChosen }.map { it.id }
                            val nowHasVote = finalChosenIds.isNotEmpty()
                            val newTotal = when {
                                !hadVoted && nowHasVote -> att.totalVoters + 1
                                hadVoted && !nowHasVote -> (att.totalVoters - 1).coerceAtLeast(0)
                                else -> att.totalVoters.coerceAtLeast(if (att.allowMultiple) 1 else updatedOpts.sumOf { it.votes })
                            }
                            val finalOpts = updatedOpts.map { o ->
                                val pct = if (newTotal > 0) ((o.votes * 100) / newTotal).coerceIn(0, 100) else 0
                                o.copy(percent = pct)
                            }
                            att.copy(options = finalOpts, totalVoters = newTotal)
                        } else att
                    }
                )
            }
        }
        val map = _messagesByChat.value.toMutableMap()
        map[chatId] = updatedList
        _messagesByChat.value = map

        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                val rollback = _messagesByChat.value.toMutableMap()
                rollback[chatId] = previousList
                _messagesByChat.value = rollback
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val res = sendRequest(
                MaxOpcode.POLL_VOTE,
                buildJsonObject {
                    put("messageId", JsonPrimitive(messageId))
                    put("chatId", JsonPrimitive(chatId))
                    if (targetPollId > 0L) put("pollId", JsonPrimitive(targetPollId))
                    put("answersIds", buildJsonArray { finalChosenIds.forEach { add(JsonPrimitive(it)) } })
                }
            )
            res.onSuccess { p ->
                val stateObj = p.obj("state") ?: p.obj("poll")?.obj("state")
                if (stateObj != null) {
                    applyPollStateToMessage(chatId, messageId, targetPollId, stateObj)
                } else if (targetPollId > 0L) {
                    fetchPollUpdates(chatId, listOf(messageId to targetPollId))
                }
            }.onFailure { err ->
                val rollback = _messagesByChat.value.toMutableMap()
                rollback[chatId] = previousList
                _messagesByChat.value = rollback
                _errors.tryEmit(err.message ?: "Не удалось проголосовать в опросе")
            }
        }
    }

    /**
     * Retracts / cancels the user's vote on a poll (MAX POLL_VOTE = 304 with empty answersIds).
     */
    fun cancelPollVote(chatId: Long, messageId: Long) {
        val previousList = _messagesByChat.value[chatId].orEmpty()
        var targetPollId = 0L
        var hadAnyVote = false

        val updatedList = previousList.map { msg ->
            if (msg.id != messageId) msg
            else {
                msg.copy(
                    attachments = msg.attachments.map { att ->
                        if (att is MaxAttachment.Poll) {
                            targetPollId = att.pollId
                            if (att.options.any { it.isChosen }) {
                                hadAnyVote = true
                                val newTotal = (att.totalVoters - 1).coerceAtLeast(0)
                                val clearedOpts = att.options.map { opt ->
                                    val newVotes = if (opt.isChosen) (opt.votes - 1).coerceAtLeast(0) else opt.votes
                                    val pct = if (newTotal > 0) ((newVotes * 100) / newTotal).coerceIn(0, 100) else 0
                                    opt.copy(votes = newVotes, percent = pct, isChosen = false)
                                }
                                att.copy(options = clearedOpts, totalVoters = newTotal)
                            } else att
                        } else att
                    }
                )
            }
        }
        if (!hadAnyVote) return

        val map = _messagesByChat.value.toMutableMap()
        map[chatId] = updatedList
        _messagesByChat.value = map

        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                val rollback = _messagesByChat.value.toMutableMap()
                rollback[chatId] = previousList
                _messagesByChat.value = rollback
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val basePollPayload = buildJsonObject {
                put("messageId", JsonPrimitive(messageId))
                put("chatId", JsonPrimitive(chatId))
                if (targetPollId > 0L) put("pollId", JsonPrimitive(targetPollId))
            }
            val attempts: List<Pair<Int, JsonObject>> = listOf(
                MaxOpcode.POLL_RETRACT to basePollPayload,
                MaxOpcode.POLL_CANCEL_VOTE to basePollPayload,
                MaxOpcode.POLL_VOTE to buildJsonObject {
                    put("messageId", JsonPrimitive(messageId))
                    put("chatId", JsonPrimitive(chatId))
                    if (targetPollId > 0L) put("pollId", JsonPrimitive(targetPollId))
                    put("answersIds", JsonArray(emptyList()))
                },
                MaxOpcode.POLL_VOTE to buildJsonObject {
                    put("messageId", JsonPrimitive(messageId))
                    put("chatId", JsonPrimitive(chatId))
                    if (targetPollId > 0L) put("pollId", JsonPrimitive(targetPollId))
                    put("unvote", JsonPrimitive(true))
                }
            )
            var res: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось отменить голос в опросе"))
            for ((op, pl) in attempts) {
                if (!isSocketOpen) break
                res = sendRequest(op, pl)
                if (res.isSuccess) break
            }
            res.onSuccess { p ->
                val stateObj = p.obj("state") ?: p.obj("poll")?.obj("state")
                if (stateObj != null) {
                    applyPollStateToMessage(chatId, messageId, targetPollId, stateObj)
                } else if (targetPollId > 0L) {
                    fetchPollUpdates(chatId, listOf(messageId to targetPollId))
                }
            }.onFailure { err ->
                val rollback = _messagesByChat.value.toMutableMap()
                rollback[chatId] = previousList
                _messagesByChat.value = rollback
                _errors.tryEmit(err.message ?: "Не удалось отменить голос в опросе")
            }
        }
    }

    fun cancelPollVoteSimple(chatId: Long, messageId: Long) {
        cancelPollVote(chatId, messageId)
    }

    private fun applyPollStateToMessage(
        chatId: Long,
        messageId: Long,
        pollId: Long,
        stateObj: JsonObject
    ) {
        val current = _messagesByChat.value[chatId].orEmpty()
        if (current.isEmpty()) return
        var changed = false
        val updated = current.map { msg ->
            val matchesMsg = (messageId > 0L && msg.id == messageId) ||
                (pollId > 0L && msg.attachments.any { it is MaxAttachment.Poll && it.pollId == pollId })
            if (!matchesMsg) msg
            else {
                changed = true
                msg.copy(
                    attachments = msg.attachments.map { att ->
                        if (att is MaxAttachment.Poll && (pollId <= 0L || att.pollId == pollId)) {
                            MaxMappers.applyPollState(att, stateObj)
                        } else att
                    }
                )
            }
        }
        if (changed) {
            val map = _messagesByChat.value.toMutableMap()
            map[chatId] = updated
            _messagesByChat.value = map
        }
    }

    private suspend fun fetchPollUpdates(chatId: Long, polls: List<Pair<Long, Long>>) {
        if (polls.isEmpty()) return
        val res = sendRequest(
            MaxOpcode.POLL_GET_UPDATES,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("polls", buildJsonArray {
                    polls.forEach { (msgId, pollId) ->
                        add(buildJsonObject {
                            put("messageId", JsonPrimitive(msgId))
                            put("pollId", JsonPrimitive(pollId))
                        })
                    }
                })
            }
        )
        res.onSuccess { p ->
            val listArr = p.arr("polls") ?: p.arr("states") ?: p.arr("updates")
            listArr?.forEach { el ->
                val item = el.asObjOrNull() ?: return@forEach
                val mid = item.longOrNull("messageId") ?: item.str("messageId")?.toLongOrNull() ?: 0L
                val pid = item.longOrNull("pollId") ?: item.str("pollId")?.toLongOrNull() ?: 0L
                val st = item.obj("state") ?: item
                if (st.containsKey("result") || st.containsKey("total")) {
                    applyPollStateToMessage(chatId, mid, pid, st)
                }
            }
            val mapObj = p.obj("polls") ?: p.obj("states")
            mapObj?.forEach { (key, value) ->
                val obj = value.asObjOrNull() ?: return@forEach
                val idNum = key.toLongOrNull() ?: 0L
                val st = obj.obj("state") ?: obj
                val mid = obj.longOrNull("messageId") ?: idNum
                val pid = obj.longOrNull("pollId") ?: idNum
                if (st.containsKey("result") || st.containsKey("total")) {
                    applyPollStateToMessage(chatId, mid, pid, st)
                }
            }
        }
    }

    fun sendStickerAttachment(
        chatId: Long,
        stickerId: Long,
        emoji: String = "",
        url: String? = null,
        replyToMessageId: Long? = null
    ) {
        if (stickerId <= 0L) {
            if (emoji.isNotBlank()) sendTextMessage(chatId, emoji, replyToMessageId)
            return
        }
        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = "",
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true,
            attachments = listOf(MaxAttachment.Sticker(stickerId = stickerId, url = url, emoji = emoji))
        )
        upsertMessage(chatId, optimistic)

        scope.launch {
            val attachJson = buildJsonObject {
                put("_type", JsonPrimitive("STICKER"))
                put("stickerId", JsonPrimitive(stickerId))
            }
            val res = sendAttachmentMessageRaw(chatId, cid, attachJson, "", replyToMessageId)
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                val finalMsg = serverMsg ?: optimistic.copy(isSending = false)
                replaceOptimisticMessage(chatId, cid, finalMsg)
                updateChatFromIncomingMessage(chatId, finalMsg)
            }.onFailure { err ->
                replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit(err.message ?: "Не удалось отправить стикер")
            }
        }
    }

    private suspend fun sendAttachmentMessageRaw(
        chatId: Long,
        cid: Long,
        attachJson: JsonObject,
        caption: String,
        replyToMessageId: Long?
    ): Result<JsonObject> {
        val msgObj = buildJsonObject {
            put("text", JsonPrimitive(caption))
            put("cid", JsonPrimitive(cid))
            put("elements", JsonArray(emptyList()))
            put("attaches", buildJsonArray { add(attachJson) })
            if (replyToMessageId != null && replyToMessageId > 0L) {
                put("link", buildJsonObject {
                    put("type", JsonPrimitive("REPLY"))
                    put("messageId", JsonPrimitive(replyToMessageId.toString()))
                })
            }
        }
        return sendRequest(
            MaxOpcode.MSG_SEND,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("message", msgObj)
                put("notify", JsonPrimitive(true))
            }
        )
    }

    fun editMessage(chatId: Long, messageId: Long, newText: String) {
        editMessageFormatted(chatId, messageId, newText, emptyList())
    }

    fun editMessageFormatted(
        chatId: Long,
        messageId: Long,
        newText: String,
        entities: List<MaxTextEntity>
    ) {
        val rawTrimmed = newText.trim()
        if (rawTrimmed.isEmpty()) return
        val (finalText, finalEntities) = if (entities.isNotEmpty()) {
            val leadingTrim = newText.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            val shifted = entities.mapNotNull { e ->
                val newStart = (e.offset - leadingTrim).coerceIn(0, rawTrimmed.length)
                val newEnd = (e.offset + e.length - leadingTrim).coerceIn(newStart, rawTrimmed.length)
                val newLen = newEnd - newStart
                if (newLen > 0) e.copy(offset = newStart, length = newLen) else null
            }
            rawTrimmed to shifted
        } else {
            MaxMappers.parseMarkdownEntities(rawTrimmed)
        }
        scope.launch {
            val elementsJson = MaxMappers.encodeEntitiesToJson(finalEntities, finalText.length)
            val res = sendRequest(
                MaxOpcode.MSG_EDIT,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    put("text", JsonPrimitive(finalText))
                    put("elements", elementsJson)
                    put("attaches", JsonArray(emptyList()))
                }
            )
            res.onSuccess {
                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = map[chatId].orEmpty().map { prev ->
                    if (prev.id == messageId) {
                        recordMessageEditIfNeeded(
                            chatId = chatId,
                            prev = prev,
                            incoming = prev.copy(text = finalText, entities = finalEntities, isEdited = true)
                        )
                    } else prev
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
                deletedMessagesByChat[chatId]?.let { bucket ->
                    if (delSet.any { bucket.remove(it) != null }) {
                        saveDeletedMessages()
                    }
                }
            }
        }
    }

    fun deleteSingleMessage(chatId: Long, messageId: Long, forMe: Boolean) {
        deleteMessages(chatId = chatId, messageIds = listOf(messageId), forMe = forMe)
    }

    fun toggleReaction(chatId: Long, messageId: Long, emoji: String) {
        val current = _messagesByChat.value[chatId].orEmpty().firstOrNull { it.id == messageId }
        val previousReactions = current?.reactions.orEmpty()
        val alreadyChosen = previousReactions.any { it.emoji == emoji && it.isChosen }

        // Immediate optimistic reaction toggle so UI feels instant
        val optimisticReactions = buildList {
            var foundTarget = false
            for (r in previousReactions) {
                when {
                    r.emoji == emoji -> {
                        foundTarget = true
                        val newCount = if (alreadyChosen) r.count - 1 else r.count + 1
                        if (newCount > 0) add(r.copy(count = newCount, isChosen = !alreadyChosen))
                    }
                    !alreadyChosen && r.isChosen -> {
                        val newCount = r.count - 1
                        if (newCount > 0) add(r.copy(count = newCount, isChosen = false))
                    }
                    else -> add(r)
                }
            }
            if (!foundTarget && !alreadyChosen) {
                add(MaxReaction(emoji = emoji, count = 1, isChosen = true))
            }
        }
        updateMessageReactionsLocal(chatId, messageId, optimisticReactions)

        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                updateMessageReactionsLocal(chatId, messageId, previousReactions)
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val opcode = if (alreadyChosen) MaxOpcode.MSG_REACTION_REMOVE else MaxOpcode.MSG_REACTION_SET
            // MAX protocol expects numeric Long messageId (verified against Komet)
            val reqLongId = buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("messageId", JsonPrimitive(messageId))
                if (!alreadyChosen) {
                    put("reaction", buildJsonObject {
                        put("reactionType", JsonPrimitive("EMOJI"))
                        put("id", JsonPrimitive(emoji))
                    })
                }
            }
            var res = sendRequest(opcode, reqLongId)
            if (res.isFailure && isSocketOpen) {
                val reqStrId = buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    if (!alreadyChosen) {
                        put("reaction", buildJsonObject {
                            put("reactionType", JsonPrimitive("EMOJI"))
                            put("id", JsonPrimitive(emoji))
                        })
                    }
                }
                res = sendRequest(opcode, reqStrId)
            }
            res.onSuccess { p ->
                val info = p.obj("reactionInfo") ?: p.obj("reactions")
                if (info != null) {
                    val expectedChosen = if (alreadyChosen) emptySet() else setOf(emoji)
                    updateMessageReactionsLocal(chatId, messageId, MaxMappers.parseReactions(info, expectedChosen))
                }
            }.onFailure { err ->
                // Revert optimistic change if server rejected the reaction
                updateMessageReactionsLocal(chatId, messageId, previousReactions)
                _errors.tryEmit(err.message ?: "Не удалось обновить реакцию")
            }
        }
    }

    private fun updateMessageReactionsLocal(chatId: Long, messageId: Long, reactions: List<MaxReaction>) {
        val map = _messagesByChat.value.toMutableMap()
        map[chatId] = map[chatId].orEmpty().map { m ->
            if (m.id == messageId) m.copy(reactions = reactions) else m
        }
        _messagesByChat.value = map
    }

    fun forwardMessage(fromChatId: Long, toChatId: Long, message: MaxMessage) {
        forwardMessage(fromChatId, toChatId, message, hideAuthor = false)
    }

    fun forwardMessages(
        fromChatId: Long,
        toChatId: Long,
        messages: List<MaxMessage>,
        hideAuthor: Boolean = false
    ) {
        if (messages.isEmpty()) return
        val ordered = messages.sortedBy { it.timestampSec }
        scope.launch {
            ordered.forEachIndexed { idx, msg ->
                forwardMessage(fromChatId, toChatId, msg, hideAuthor = hideAuthor)
                if (idx < ordered.lastIndex) delay(120L)
            }
        }
    }

    private fun encodeAttachmentsForCopySend(attachments: List<MaxAttachment>): JsonArray {
        return buildJsonArray {
            for (att in attachments) {
                when (att) {
                    is MaxAttachment.Photo -> {
                        if (att.photoToken.isNotBlank()) {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("PHOTO"))
                                put("photoToken", JsonPrimitive(att.photoToken))
                                if (att.hasSpoiler) put("spoiler", JsonPrimitive(true))
                            })
                        }
                    }
                    is MaxAttachment.Video -> {
                        if (att.videoId > 0L) {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("VIDEO"))
                                put("videoId", JsonPrimitive(att.videoId))
                                if (att.token.isNotBlank()) put("token", JsonPrimitive(att.token))
                                if (att.isVideoNote) put("videoType", JsonPrimitive(1))
                                if (att.hasSpoiler) put("spoiler", JsonPrimitive(true))
                            })
                        }
                    }
                    is MaxAttachment.Audio -> {
                        if (att.audioId > 0L) {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("AUDIO"))
                                put("audioId", JsonPrimitive(att.audioId))
                                if (att.token.isNotBlank()) put("token", JsonPrimitive(att.token))
                            })
                        }
                    }
                    is MaxAttachment.File -> {
                        if (att.fileId > 0L) {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("FILE"))
                                put("fileId", JsonPrimitive(att.fileId))
                                if (att.token.isNotBlank()) put("token", JsonPrimitive(att.token))
                            })
                        }
                    }
                    is MaxAttachment.Sticker -> {
                        if (att.stickerId > 0L) {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("STICKER"))
                                put("stickerId", JsonPrimitive(att.stickerId))
                            })
                        }
                    }
                    is MaxAttachment.Location -> {
                        add(buildJsonObject {
                            put("_type", JsonPrimitive("LOCATION"))
                            put("latitude", JsonPrimitive(att.latitude))
                            put("longitude", JsonPrimitive(att.longitude))
                        })
                    }
                    is MaxAttachment.Contact -> {
                        add(buildJsonObject {
                            put("_type", JsonPrimitive("CONTACT"))
                            put("name", JsonPrimitive(att.name))
                            if (att.phone.isNotBlank()) put("phone", JsonPrimitive(att.phone))
                            if (att.userId > 0L) put("contactId", JsonPrimitive(att.userId))
                        })
                    }
                    else -> {}
                }
            }
        }
    }

    fun forwardMessage(fromChatId: Long, toChatId: Long, message: MaxMessage, hideAuthor: Boolean) {
        val myId = _currentUser.value?.id ?: 0L
        val cid = -platformEpochMillis()
        val optimistic = MaxMessage(
            id = cid,
            chatId = toChatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = message.text,
            timestampSec = platformEpochMillis() / 1000L,
            isSending = true,
            forwardedFrom = if (hideAuthor) null else (message.forwardedFrom ?: message.senderName),
            forwardedFromUserId = if (hideAuthor) null else (message.forwardedFromUserId ?: message.senderId.takeIf { it > 0L }),
            attachments = message.attachments,
            entities = message.entities
        )
        upsertMessage(toChatId, optimistic)

        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                replaceOptimisticMessage(toChatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            if (hideAuthor) {
                val attachesJson = encodeAttachmentsForCopySend(message.attachments)
                val elementsJson = MaxMappers.encodeEntitiesToJson(message.entities, message.text.length)
                val fallbackText = if (message.text.isBlank() && attachesJson.isEmpty()) {
                    MaxMappers.formatMessagePreview(message)
                } else {
                    message.text
                }
                val copyPayload = buildJsonObject {
                    put("chatId", JsonPrimitive(toChatId))
                    put("notify", JsonPrimitive(true))
                    put("message", buildJsonObject {
                        put("text", JsonPrimitive(fallbackText))
                        put("isLive", JsonPrimitive(false))
                        put("detectShare", JsonPrimitive(true))
                        put("elements", elementsJson)
                        put("attaches", attachesJson)
                        put("cid", JsonPrimitive(cid))
                    })
                }
                val res = sendRequest(MaxOpcode.MSG_SEND, copyPayload)
                res.onSuccess { p ->
                    val serverMsg = p.obj("message")?.let { mObj ->
                        MaxMappers.parseMessage(mObj, toChatId, myId, usersById)?.let { parsed ->
                            parsed.copy(
                                text = parsed.text.ifBlank { fallbackText },
                                entities = parsed.entities.ifEmpty { message.entities },
                                attachments = parsed.attachments.ifEmpty { message.attachments },
                                forwardedFrom = null,
                                forwardedFromUserId = null
                            )
                        }
                    } ?: optimistic.copy(isSending = false)
                    replaceOptimisticMessage(toChatId, cid, serverMsg)
                    updateChatFromIncomingMessage(toChatId, serverMsg)
                }.onFailure { err ->
                    replaceOptimisticMessage(toChatId, cid, optimistic.copy(isSending = false, isFailed = true))
                    _errors.tryEmit(err.message ?: "Не удалось отправить сообщение")
                }
                return@launch
            }
            // Exact MAX forward payload (verified against Komet):
            // numeric messageId, no empty text, isLive=false, detectShare=false
            val payloadLong = buildJsonObject {
                put("chatId", JsonPrimitive(toChatId))
                put("notify", JsonPrimitive(true))
                put("message", buildJsonObject {
                    put("isLive", JsonPrimitive(false))
                    put("detectShare", JsonPrimitive(false))
                    put("elements", JsonArray(emptyList()))
                    put("attaches", JsonArray(emptyList()))
                    put("cid", JsonPrimitive(cid))
                    put("link", buildJsonObject {
                        put("type", JsonPrimitive("FORWARD"))
                        put("chatId", JsonPrimitive(fromChatId))
                        put("messageId", JsonPrimitive(message.id))
                    })
                })
            }
            var res = sendRequest(MaxOpcode.MSG_SEND, payloadLong)
            if (res.isFailure && isSocketOpen) {
                val payloadStr = buildJsonObject {
                    put("chatId", JsonPrimitive(toChatId))
                    put("notify", JsonPrimitive(true))
                    put("message", buildJsonObject {
                        put("isLive", JsonPrimitive(false))
                        put("detectShare", JsonPrimitive(false))
                        put("elements", JsonArray(emptyList()))
                        put("attaches", JsonArray(emptyList()))
                        put("cid", JsonPrimitive(cid - 1L))
                        put("link", buildJsonObject {
                            put("type", JsonPrimitive("FORWARD"))
                            put("chatId", JsonPrimitive(fromChatId))
                            put("messageId", JsonPrimitive(message.id.toString()))
                        })
                    })
                }
                res = sendRequest(MaxOpcode.MSG_SEND, payloadStr)
            }
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { mObj ->
                    MaxMappers.parseMessage(mObj, toChatId, myId, usersById)?.let { parsed ->
                        parsed.copy(
                            text = parsed.text.ifBlank { message.text },
                            entities = parsed.entities.ifEmpty { message.entities },
                            attachments = parsed.attachments.ifEmpty { message.attachments },
                            forwardedFrom = parsed.forwardedFrom ?: message.forwardedFrom ?: message.senderName,
                            forwardedFromUserId = parsed.forwardedFromUserId ?: message.forwardedFromUserId ?: message.senderId.takeIf { it > 0L }
                        )
                    }
                } ?: optimistic.copy(isSending = false)
                replaceOptimisticMessage(toChatId, cid, serverMsg)
                updateChatFromIncomingMessage(toChatId, serverMsg)
            }.onFailure { err ->
                replaceOptimisticMessage(toChatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _errors.tryEmit(err.message ?: "Не удалось переслать сообщение")
            }
        }
    }

    fun sendTyping(chatId: Long) {
        if (privacyHideTyping) return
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
        if (privacyGhostRead) {
            _chats.value = _chats.value.map {
                if (it.id == chatId) it.copy(unreadCount = 0) else it
            }
            return
        }
        val chatObj = _chats.value.firstOrNull { it.id == chatId }
        val messages = _messagesByChat.value[chatId].orEmpty()
        val lastServerMsg = messages.lastOrNull { it.id > 0L && !it.isDeletedByPeer }
            ?: messages.lastOrNull { it.id > 0L }
            ?: messages.lastOrNull()
        val lastId = lastServerMsg?.id?.takeIf { it > 0L }
            ?: chatObj?.lastMessageId?.takeIf { it > 0L }
            ?: 0L
        val chatLastMs = chatObj?.lastMessageTimestampMs?.takeIf { it > 0L }
            ?: chatObj?.lastMessageTimestampSec?.takeIf { it > 0L }?.let { (it + 1L) * 1000L - 1L }
            ?: 0L
        val lastMsgMs = lastServerMsg?.let { m ->
            m.timestampMs.takeIf { it > 0L } ?: ((m.timestampSec + 1L) * 1000L - 1L)
        } ?: 0L
        // Use the EXACT server message millisecond timestamp (never truncated seconds which fall behind the message!)
        val readMarkMs = when {
            lastMsgMs > 0L && chatLastMs > 0L -> maxOf(lastMsgMs, chatLastMs)
            lastMsgMs > 0L -> lastMsgMs
            chatLastMs > 0L -> chatLastMs
            else -> platformEpochMillis()
        }
        val prevLocal = localReadMarkByChat[chatId] ?: 0L
        if (readMarkMs > prevLocal) localReadMarkByChat[chatId] = readMarkMs

        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(unreadCount = 0) else it
        }
        scope.launch {
            if (!waitUntilConnected(4_500L)) return@launch
            val payload = buildJsonObject {
                put("type", JsonPrimitive("READ_MESSAGE"))
                put("chatId", JsonPrimitive(chatId))
                put("mark", JsonPrimitive(readMarkMs))
                if (lastId > 0L) put("messageId", JsonPrimitive(lastId.toString()))
            }
            var res = sendRequest(MaxOpcode.CHAT_MARK_READ, payload)
            if (res.isFailure && isSocketOpen && lastId > 0L) {
                // Retry with numeric messageId (used by some MAX mobile gateway builds)
                res = sendRequest(
                    MaxOpcode.CHAT_MARK_READ,
                    buildJsonObject {
                        put("type", JsonPrimitive("READ_MESSAGE"))
                        put("chatId", JsonPrimitive(chatId))
                        put("mark", JsonPrimitive(readMarkMs))
                        put("messageId", JsonPrimitive(lastId))
                    }
                )
            }
            if (res.isFailure && isSocketOpen) {
                // Retry with chatId + mark only
                res = sendRequest(
                    MaxOpcode.CHAT_MARK_READ,
                    buildJsonObject {
                        put("type", JsonPrimitive("READ_MESSAGE"))
                        put("chatId", JsonPrimitive(chatId))
                        put("mark", JsonPrimitive(readMarkMs))
                    }
                )
            }
            res.onSuccess { p ->
                val serverMark = p.longOrNull("mark") ?: readMarkMs
                val curLocal = localReadMarkByChat[chatId] ?: 0L
                if (serverMark > curLocal) localReadMarkByChat[chatId] = serverMark
                val serverUnread = p.intOrNull("unread")
                _chats.value = _chats.value.map {
                    if (it.id == chatId) {
                        it.copy(unreadCount = if (chatId == openChatId) 0 else (serverUnread ?: 0).coerceAtLeast(0))
                    } else it
                }
            }
        }
    }

    suspend fun fetchMessageReadStatus(
        chatId: Long,
        messageTimestampMs: Long,
        senderId: Long
    ): MaxMessageReadStatus {
        val myId = _currentUser.value?.id ?: 0L
        val targetTsMs = if (messageTimestampMs in 1L..9_999_999_999L) messageTimestampMs * 1000L else messageTimestampMs
        val chat = _chats.value.firstOrNull { it.id == chatId }

        // 1. Refresh CHAT_INFO to obtain fresh per-participant read marks
        if (isSocketOpen && handshakeCompleted) {
            runCatching {
                val infoRes = sendRequest(
                    MaxOpcode.CHAT_INFO,
                    buildJsonObject {
                        put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) })
                    }
                )
                infoRes.getOrNull()?.let { p ->
                    p.arr("chats")?.forEach { el ->
                        el.asObjOrNull()?.let { recordChatParticipants(it) }
                    }
                    p.obj("chat")?.let { recordChatParticipants(it) }
                }
            }
            // 2. For groups/channels, also refresh member list so we know everyone who hasn't read it yet
            if (chat == null || chat.kind == MaxChatKind.GROUP || chat.kind == MaxChatKind.CHANNEL) {
                runCatching {
                    val members = fetchChatMembers(chatId)
                    val perUser = chatParticipantReadMarks.getOrPut(chatId) { LinkedHashMap() }
                    members.forEach { m ->
                        usersById[m.user.id] = m.user
                        if (!perUser.containsKey(m.user.id)) {
                            perUser[m.user.id] = 0L
                        }
                    }
                }
            }
        }

        val perUserMarks = LinkedHashMap<Long, Long>()
        chatParticipantReadMarks[chatId]?.let { perUserMarks.putAll(it) }
        chatParticipantIds[chatId]?.forEach { uid ->
            if (!perUserMarks.containsKey(uid)) perUserMarks[uid] = 0L
        }
        val peerId = chat?.peerUserId
        if (peerId != null && peerId > 0L) {
            val bestPeerMark = chatPeerReadMarks[chatId] ?: 0L
            val currentPeerMark = perUserMarks[peerId] ?: 0L
            perUserMarks[peerId] = maxOf(currentPeerMark, bestPeerMark)
        }

        val candidateIds = perUserMarks.keys.filter { it > 0L && it != senderId && it != myId }.distinct()
        val missingIds = candidateIds.filter { usersById[it] == null }
        if (missingIds.isNotEmpty() && isSocketOpen && handshakeCompleted) {
            runCatching { hydrateUsersByIds(missingIds) }
        }

        val readBy = mutableListOf<MaxUser>()
        val unreadBy = mutableListOf<MaxUser>()
        for (uid in candidateIds) {
            val user = usersById[uid] ?: MaxUser(id = uid, firstName = "Пользователь #$uid")
            val rawMark = perUserMarks[uid] ?: 0L
            val normMark = if (rawMark in 1L..9_999_999_999L) rawMark * 1000L else rawMark
            if (normMark > 0L && (targetTsMs <= 0L || normMark >= targetTsMs - 1_500L)) {
                readBy.add(user)
            } else {
                unreadBy.add(user)
            }
        }
        return MaxMessageReadStatus(
            readBy = readBy.sortedBy { it.fullName.lowercase() },
            unreadBy = unreadBy.sortedBy { it.fullName.lowercase() }
        )
    }

    fun fetchMessageReadStatusAsync(
        chatId: Long,
        messageTimestampMs: Long,
        senderId: Long,
        onResult: (MaxMessageReadStatus) -> Unit
    ) {
        scope.launch {
            val status = runCatching {
                fetchMessageReadStatus(chatId, messageTimestampMs, senderId)
            }.getOrElse { MaxMessageReadStatus() }
            onResult(status)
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
        localMutedOverrideByChat[chatId] = muted
        saveMutedChats()
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(isMuted = muted) else it
        }
        saveCachedSnapshot()
        scope.launch {
            val untilValue = if (muted) -1L else 0L
            val res = sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("dontDisturbUntil", JsonPrimitive(untilValue))
                }
            )
            if (res.isFailure) {
                sendRequest(
                    MaxOpcode.CHAT_UPDATE,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("notifications", buildJsonObject {
                            put("dontDisturbUntil", JsonPrimitive(untilValue))
                        })
                    }
                )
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
        val myId = _currentUser.value?.id ?: 0L
        val cleanHandle = q.removePrefix("@").removePrefix("https://max.ru/").removePrefix("http://max.ru/").removePrefix("max.ru/").trim()

        // 1. Always match local chats and known contacts immediately (case-insensitive)
        val localChats = _chats.value.filter { chat ->
            chat.title.contains(q, ignoreCase = true) ||
                chat.title.contains(cleanHandle, ignoreCase = true) ||
                chat.peerUserId?.let { uid ->
                    val u = usersById[uid]
                    u != null && (
                        u.fullName.contains(q, ignoreCase = true) ||
                            u.username.contains(cleanHandle, ignoreCase = true) ||
                            u.phone.contains(q, ignoreCase = true)
                        )
                } == true
        }
        val localChatPeerIds = localChats.mapNotNull { it.peerUserId }.toSet()
        val localUsers = usersById.values.filter { u ->
            u.id != myId &&
                u.id !in localChatPeerIds &&
                (
                    u.fullName.contains(q, ignoreCase = true) ||
                        u.username.contains(cleanHandle, ignoreCase = true) ||
                        u.phone.contains(q, ignoreCase = true)
                    )
        }.map { u ->
            MaxChat(
                id = u.id,
                title = u.fullName,
                kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                avatarUrl = u.avatarUrl,
                peerUserId = u.id,
                isOnline = u.isOnline,
                isVerified = u.isVerified
            )
        }

        val remoteResults = mutableListOf<MaxChat>()

        fun parseRemoteSearchPayload(payload: JsonObject?) {
            if (payload == null) return
            // Parse contacts / users first so chat titles resolve properly
            val userArrays = listOfNotNull(
                payload.arr("contacts"),
                payload.arr("users")
            )
            userArrays.forEach { arr ->
                arr.forEach { el ->
                    el.asObjOrNull()?.let { uObj ->
                        val u = MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])
                        if (u != null && u.id != myId) {
                            usersById[u.id] = u
                            remoteResults.add(
                                MaxChat(
                                    id = u.id,
                                    title = u.fullName,
                                    kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                                    avatarUrl = u.avatarUrl,
                                    peerUserId = u.id,
                                    isOnline = u.isOnline,
                                    isVerified = u.isVerified,
                                    lastMessagePreview = u.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: u.phone
                                )
                            )
                        }
                    }
                }
            }
            // Parse chats / channels / groups / result / items
            val chatArrays = listOfNotNull(
                payload.arr("chats"),
                payload.arr("channels"),
                payload.arr("groups"),
                payload.arr("result"),
                payload.arr("items")
            )
            chatArrays.forEach { arr ->
                arr.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val nestedChat = obj.obj("chat")
                    val nestedContact = obj.obj("contact") ?: obj.obj("user")
                    if (nestedChat != null) {
                        MaxMappers.parseChat(nestedChat, myId, usersById)?.let { remoteResults.add(it) }
                    } else if (nestedContact != null) {
                        val u = MaxMappers.parseUser(nestedContact)
                        if (u != null && u.id != myId) {
                            usersById[u.id] = u
                            remoteResults.add(
                                MaxChat(
                                    id = u.id,
                                    title = u.fullName,
                                    kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                                    avatarUrl = u.avatarUrl,
                                    peerUserId = u.id,
                                    isOnline = u.isOnline,
                                    isVerified = u.isVerified,
                                    lastMessagePreview = u.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: u.phone
                                )
                            )
                        }
                    } else if (obj.str("type") != null || obj.str("title") != null || obj.obj("participants") != null) {
                        MaxMappers.parseChat(obj, myId, usersById)?.let { remoteResults.add(it) }
                    } else if (obj.str("firstName") != null || obj.arr("names") != null || obj.str("phone") != null) {
                        val u = MaxMappers.parseUser(obj)
                        if (u != null && u.id != myId) {
                            usersById[u.id] = u
                            remoteResults.add(
                                MaxChat(
                                    id = u.id,
                                    title = u.fullName,
                                    kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                                    avatarUrl = u.avatarUrl,
                                    peerUserId = u.id,
                                    isOnline = u.isOnline,
                                    isVerified = u.isVerified
                                )
                            )
                        }
                    }
                }
            }
            payload.obj("chat")?.let { cObj ->
                MaxMappers.parseChat(cObj, myId, usersById)?.let { remoteResults.add(it) }
            }
            payload.obj("contact")?.let { uObj ->
                val u = MaxMappers.parseUser(uObj)
                if (u != null && u.id != myId) {
                    usersById[u.id] = u
                    remoteResults.add(
                        MaxChat(
                            id = u.id,
                            title = u.fullName,
                            kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                            avatarUrl = u.avatarUrl,
                            peerUserId = u.id,
                            isOnline = u.isOnline,
                            isVerified = u.isVerified
                        )
                    )
                }
            }
        }

        // 2. Remote MAX PUBLIC_SEARCH (60) across all users, channels, groups, bots
        if (q.length >= 2) {
            val res = runCatching {
                sendRequest(
                    MaxOpcode.PUBLIC_SEARCH,
                    buildJsonObject {
                        put("query", JsonPrimitive(cleanHandle.ifBlank { q }))
                        put("count", JsonPrimitive(30))
                    }
                )
            }.getOrNull()
            parseRemoteSearchPayload(res?.getOrNull())
            if (remoteResults.isEmpty() && cleanHandle != q) {
                val res2 = runCatching {
                    sendRequest(
                        MaxOpcode.PUBLIC_SEARCH,
                        buildJsonObject {
                            put("query", JsonPrimitive(q))
                            put("count", JsonPrimitive(30))
                        }
                    )
                }.getOrNull()
                parseRemoteSearchPayload(res2?.getOrNull())
            }
        }

        // 3. Phone number global lookup via CONTACT_INFO_BY_PHONE (46)
        val digits = SharedFormatting.sanitizePhoneDigits(q)
        if (digits.length >= 7) {
            val byPhone = runCatching { findUserByPhone(digits) }.getOrNull()
            if (byPhone != null && byPhone.id != myId) {
                remoteResults.add(
                    MaxChat(
                        id = byPhone.id,
                        title = byPhone.fullName,
                        kind = if (byPhone.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                        avatarUrl = byPhone.avatarUrl,
                        peerUserId = byPhone.id,
                        isOnline = byPhone.isOnline,
                        isVerified = byPhone.isVerified,
                        lastMessagePreview = byPhone.phone
                    )
                )
            }
        }

        // 4. Direct @username / max.ru/ link lookup via LINK_INFO (89)
        if (q.startsWith("@") || q.contains("max.ru/", ignoreCase = true) || (cleanHandle.length >= 3 && !cleanHandle.contains(' '))) {
            val linkCandidate = if (q.startsWith("http", ignoreCase = true)) q else "https://max.ru/$cleanHandle"
            val linkRes = runCatching {
                sendRequest(
                    MaxOpcode.LINK_INFO,
                    buildJsonObject { put("link", JsonPrimitive(linkCandidate)) }
                )
            }.getOrNull()
            parseRemoteSearchPayload(linkRes?.getOrNull())
        }

        // Deduplicate: prefer existing local chat over synthetic user card for the same peerUserId
        val seenChatIds = HashSet<Long>()
        val seenPeerIds = HashSet<Long>()
        val merged = mutableListOf<MaxChat>()
        for (c in localChats + localUsers + remoteResults) {
            if (c.peerUserId != null && c.peerUserId in seenPeerIds) continue
            if (!seenChatIds.add(c.id)) continue
            c.peerUserId?.let { seenPeerIds.add(it) }
            merged.add(c)
        }
        return merged
    }

    suspend fun searchMessagesGlobal(query: String): List<MaxMessage> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val myId = _currentUser.value?.id ?: 0L
        val deletedIds = com.flux.shared.badges.FluxBadgesService.deletedMessageIds()

        // 1. Local cached messages across all chats
        val local = buildList {
            _messagesByChat.value.forEach { (_, list) ->
                list.forEach { m ->
                    if (m.id.toString() !in deletedIds &&
                        !m.text.startsWith(FLUX_CALL_SIGNAL_PREFIX) &&
                        m.text.contains(q, ignoreCase = true)
                    ) {
                        add(m)
                    }
                }
            }
        }

        // 2. Remote global message search via MSG_SEARCH (73) without chatId
        val remote = mutableListOf<MaxMessage>()
        val res = runCatching {
            sendRequest(
                MaxOpcode.MSG_SEARCH,
                buildJsonObject {
                    put("query", JsonPrimitive(q))
                    put("count", JsonPrimitive(40))
                }
            )
        }.getOrNull()
        val p = res?.getOrNull()
        if (p != null) {
            p.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                }
            }
            val msgArrays = listOfNotNull(p.arr("messages"), p.arr("result"), p.arr("items"))
            msgArrays.forEach { arr ->
                arr.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val msgObj = obj.obj("message") ?: obj
                    val cid = obj.longOrNull("chatId") ?: msgObj.longOrNull("chatId") ?: 0L
                    if (cid != 0L) {
                        MaxMappers.parseMessage(msgObj, cid, myId, usersById)?.let { m ->
                            if (m.id.toString() !in deletedIds && !m.text.startsWith(FLUX_CALL_SIGNAL_PREFIX)) {
                                remote.add(m)
                            }
                        }
                    }
                }
            }
        }
        return (remote + local).distinctBy { it.id }.sortedByDescending { it.timestampSec }
    }

    fun searchMessagesGlobalAsync(query: String, completion: (List<MaxMessage>) -> Unit) {
        scope.launch { completion(searchMessagesGlobal(query)) }
    }

    // --- Contacts, Profile, Folders, Stories, Sessions ---

    fun fetchContacts() {
        scope.launch {
            hydrateMissingChatPeers()
            val myId = _currentUser.value?.id ?: 0L
            val allKnown = usersById.values.filter { it.id != myId }
            val onlyContacts = allKnown.filter { it.isContact }
            _contacts.value = if (onlyContacts.isNotEmpty()) onlyContacts else allKnown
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
            runCatching {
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
        restoreLocalStories()
        scope.launch {
            refreshStoriesFromServer()
        }
    }

    fun refreshStoriesAsync(onDone: (() -> Unit)? = null) {
        scope.launch {
            restoreLocalStories()
            refreshStoriesFromServer()
            onDone?.invoke()
        }
    }

    private suspend fun fetchStoriesForOwners(owners: List<Pair<Long, Int>>) {
        val uniqueOwners = owners
            .filter { it.first > 0L }
            .distinct()
        if (uniqueOwners.isEmpty() || !isSocketOpen || !handshakeCompleted) return
        val harvestedAll = mutableListOf<MaxStory>()
        for (chunk in uniqueOwners.chunked(30)) {
            runCatching {
                val res = sendRequest(
                    MaxOpcode.STORIES_GET_BY_OWNER,
                    buildJsonObject {
                        put("owners", buildJsonArray {
                            chunk.forEach { (ownerId, ownerType) ->
                                add(
                                    buildJsonObject {
                                        put("ownerId", JsonPrimitive(ownerId))
                                        put("type", JsonPrimitive(ownerType))
                                    }
                                )
                            }
                        })
                    }
                ).getOrNull() ?: return@runCatching
                harvestedAll.addAll(MaxMappers.extractStoriesFromContainer(res, usersById))
            }
        }
        if (harvestedAll.isNotEmpty()) {
            val missingUserIds = harvestedAll
                .filter { it.ownerType == 0 && it.authorId > 0L && usersById[it.authorId] == null }
                .map { it.authorId }
                .distinct()
            if (missingUserIds.isNotEmpty()) {
                hydrateUsersByIds(missingUserIds)
            }
            val enriched = harvestedAll.map { st ->
                val user = if (st.ownerType == 0) usersById[st.authorId] else null
                val chat = if (st.ownerType != 0) _chats.value.firstOrNull { it.id == st.authorId } else null
                st.copy(
                    authorName = user?.fullName ?: chat?.title ?: st.authorName,
                    authorAvatarUrl = user?.avatarUrl ?: chat?.avatarUrl ?: st.authorAvatarUrl
                )
            }
            mergeStories(enriched)
            saveLocalStories(_stories.value)
        }
    }

    private suspend fun refreshStoriesFromServer() {
        if (!isSocketOpen || !handshakeCompleted) {
            if (!waitUntilConnected(4_500L)) return
        }
        if (!isSocketOpen || !handshakeCompleted) return

        val ownersToFetch = LinkedHashSet<Pair<Long, Int>>()
        val readProgressByOwner = LinkedHashMap<Long, Pair<Int, Int>>()

        // 1. Official MAX STORIES_LIST (opcode 208) — returns all active story rings (own + contacts + channels)
        if (!storiesFeedUnsupported) {
            runCatching {
                val feedRes = sendRequest(
                    MaxOpcode.STORIES_LIST,
                    buildJsonObject {
                        put("cursor", JsonPrimitive(""))
                        put("count", JsonPrimitive(50))
                    }
                )
                feedRes.onSuccess { res ->
                    res.arr("storiesPreviews")?.forEach { el ->
                        val prev = el.asObjOrNull() ?: return@forEach
                        val ownerObj = prev.obj("owner")
                        val ownerId = ownerObj?.longOrNull("ownerId") ?: prev.longOrNull("ownerId") ?: 0L
                        val ownerType = ownerObj?.intOrNull("type") ?: 0
                        val totalCount = prev.intOrNull("totalCount") ?: 1
                        val readCount = prev.intOrNull("readCount") ?: 0
                        if (ownerId > 0L && totalCount > 0) {
                            ownersToFetch.add(ownerId to ownerType)
                            readProgressByOwner[ownerId] = readCount to totalCount
                        }
                    }
                    val directStories = MaxMappers.extractStoriesFromContainer(res, usersById)
                    if (directStories.isNotEmpty()) {
                        mergeStories(directStories)
                        saveLocalStories(_stories.value)
                    }
                }.onFailure { err ->
                    val msg = err.message.orEmpty().lowercase()
                    if (msg.contains("not.found") || msg.contains("unsupported") || msg.contains("disabled")) {
                        storiesFeedUnsupported = true
                    }
                }
            }
        }

        // 2. Always include self + top active dialog peers so own & recent friends' stories always sync
        _currentUser.value?.id?.takeIf { it > 0L }?.let { ownersToFetch.add(it to 0) }
        _chats.value
            .mapNotNull { it.peerUserId }
            .filter { it > 0L }
            .distinct()
            .take(40)
            .forEach { ownersToFetch.add(it to 0) }

        // 3. Official MAX STORIES_GET_BY_OWNER (opcode 210) — fetches full photo/video story payloads
        if (ownersToFetch.isNotEmpty()) {
            fetchStoriesForOwners(ownersToFetch.toList())
        }

        // Apply read-ring status from storiesPreviews
        if (readProgressByOwner.isNotEmpty()) {
            _stories.value = _stories.value.map { st ->
                val prog = readProgressByOwner[st.authorId]
                if (prog != null && prog.second > 0 && prog.first >= prog.second && !st.isViewed) {
                    st.copy(isViewed = true)
                } else st
            }
            saveLocalStories(_stories.value)
        }
    }

    fun markStoryViewed(storyId: Long) {
        val target = _stories.value.firstOrNull { it.id == storyId }
        _stories.value = _stories.value.map {
            if (it.id == storyId) it.copy(isViewed = true) else it
        }
        saveLocalStories(_stories.value)
        if (target != null && target.authorId > 0L && isSocketOpen && handshakeCompleted) {
            scope.launch {
                runCatching {
                    sendRequest(
                        MaxOpcode.STORIES_MARK,
                        buildJsonObject {
                            put("owner", buildJsonObject {
                                put("ownerId", JsonPrimitive(target.authorId))
                                put("type", JsonPrimitive(target.ownerType))
                            })
                            put("storyId", JsonPrimitive(storyId))
                        }
                    )
                }
            }
        }
    }

    fun deleteStory(storyId: Long) {
        // Strictly remove only from stories — never touch deleted-messages retention
        val target = _stories.value.firstOrNull { it.id == storyId }
        _stories.value = _stories.value.filterNot { it.id == storyId }
        saveLocalStories(_stories.value)
        if (target?.isPublishedToServer == true && isSocketOpen && handshakeCompleted) {
            scope.launch {
                runCatching {
                    sendRequest(
                        MaxOpcode.STORIES_DELETE,
                        buildJsonObject {
                            put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                            put("storyId", JsonPrimitive(storyId))
                        }
                    )
                }
            }
        }
    }

    suspend fun postStoryBytes(
        isVideo: Boolean,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String = "",
        localPath: String? = null,
        durationSec: Int = 0
    ): MaxStory? {
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_500L)
        }
        if (!isSocketOpen || !handshakeCompleted) {
            _errors.tryEmit("Нет подключения к серверу MAX для публикации истории")
            return null
        }
        val me = _currentUser.value
        val myOwnerId = me?.id ?: 0L
        var uploadedUrl: String? = null
        var photoToken = ""
        var photoId = 0L
        var videoId = 0L
        var videoToken = ""
        var uploadErrorDetail: String? = null

        data class StoryUploadPlan(
            val label: String,
            val initOpcode: Int,
            val initPayload: JsonObject
        )

        val uploadPlans = if (isVideo) {
            listOf(
                StoryUploadPlan(
                    "video_story_0",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("uploaderType", JsonPrimitive(0))
                        put("type", JsonPrimitive(0))
                    }
                ),
                StoryUploadPlan(
                    "video_story_2",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("uploaderType", JsonPrimitive(0))
                        put("type", JsonPrimitive(2))
                    }
                ),
                StoryUploadPlan(
                    "video_story_flag",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("story", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "video_plain",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject { put("count", JsonPrimitive(1)) }
                )
            )
        } else {
            listOf(
                StoryUploadPlan(
                    "photo_plain",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject { put("count", JsonPrimitive(1)) }
                ),
                StoryUploadPlan(
                    "photo_story_flag",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("story", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "photo_profile_false",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("profile", JsonPrimitive(false))
                    }
                )
            )
        }

        suspend fun uploadWithPlan(plan: StoryUploadPlan): Boolean {
            photoToken = ""
            photoId = 0L
            videoId = 0L
            videoToken = ""
            val initRes = sendRequest(plan.initOpcode, plan.initPayload)
            val initPayload = initRes.getOrElse {
                uploadErrorDetail = it.message ?: "Ошибка инициализации загрузки"
                return false
            }
            val infoObj = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()
            val uploadUrl = initPayload.str("url")
                ?: infoObj?.str("url")
                ?: initPayload.arr("urls")?.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            if (uploadUrl.isNullOrBlank()) {
                uploadErrorDetail = "Сервер MAX не вернул URL загрузки истории"
                return false
            }
            val uploadedBody = platformHttpUpload(
                uploadUrl = uploadUrl,
                fieldName = "file",
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes
            )
            if (uploadedBody == null) {
                uploadErrorDetail = "Сбой HTTP-загрузки медиафайла истории"
                return false
            }
            val parsed = runCatching {
                val t = uploadedBody.trim()
                if (t.startsWith("{")) {
                    MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), t)
                } else null
            }.getOrNull()
            if (isVideo) {
                videoId = infoObj?.longOrNull("videoId")
                    ?: initPayload.longOrNull("videoId")
                    ?: parsed?.longOrNull("videoId")
                    ?: infoObj?.longOrNull("id")
                    ?: initPayload.longOrNull("id")
                    ?: parsed?.longOrNull("id")
                    ?: 0L
                videoToken = infoObj?.str("token")
                    ?: initPayload.str("token")
                    ?: parsed?.str("videoToken")
                    ?: parsed?.str("token").orEmpty()
                uploadedUrl = parsed?.str("mp4Url") ?: parsed?.str("url")
                if (uploadedUrl.isNullOrBlank() && videoId > 0L) {
                    runCatching {
                        val playRes = sendRequest(
                            MaxOpcode.VIDEO_PLAY_URL,
                            buildJsonObject {
                                put("videoId", JsonPrimitive(videoId))
                                if (videoToken.isNotBlank()) put("token", JsonPrimitive(videoToken))
                            }
                        ).getOrNull()
                        uploadedUrl = playRes?.str("MP4_1080")
                            ?: playRes?.str("MP4_720")
                            ?: playRes?.str("MP4_480")
                            ?: playRes?.str("MP4_360")
                            ?: playRes?.str("mp4Url")
                            ?: playRes?.str("url")
                            ?: playRes?.str("HLS")
                    }
                }
                return videoId > 0L || videoToken.isNotBlank()
            } else {
                val photosMap = parsed?.obj("photos")
                val firstPhotoEntry = photosMap?.entries?.firstOrNull()
                val photoEntry = firstPhotoEntry?.value?.asObjOrNull()
                photoId = photoEntry?.longOrNull("photoId")
                    ?: photoEntry?.longOrNull("id")
                    ?: firstPhotoEntry?.key?.toLongOrNull()
                    ?: parsed?.longOrNull("photoId")
                    ?: parsed?.longOrNull("id")
                    ?: 0L
                photoToken = photoEntry?.str("token")
                    ?: parsed?.str("photoToken")
                    ?: parsed?.str("token")
                    ?: infoObj?.str("token")
                    ?: initPayload.str("token").orEmpty()
                uploadedUrl = photoEntry?.str("baseUrl")
                    ?: photoEntry?.str("url")
                    ?: parsed?.str("baseUrl")
                    ?: parsed?.str("url")
                return photoToken.isNotBlank() || photoId > 0L
            }
        }

        fun buildMediaPayload(videoTypeValue: Int, includeTypeField: Boolean = false): JsonObject = if (isVideo) {
            buildJsonObject {
                put("_type", JsonPrimitive("VIDEO"))
                if (includeTypeField) put("type", JsonPrimitive("VIDEO"))
                put("videoType", JsonPrimitive(videoTypeValue))
                if (videoToken.isNotBlank()) put("token", JsonPrimitive(videoToken))
                if (videoId > 0L) put("videoId", JsonPrimitive(videoId))
                if (durationSec > 0) put("duration", JsonPrimitive(durationSec * 1000L))
            }
        } else {
            buildJsonObject {
                put("_type", JsonPrimitive("PHOTO"))
                if (includeTypeField) put("type", JsonPrimitive("PHOTO"))
                if (photoToken.isNotBlank()) put("photoToken", JsonPrimitive(photoToken))
                if (photoId > 0L) put("photoId", JsonPrimitive(photoId))
            }
        }

        fun buildOwnerObj(): JsonObject = buildJsonObject {
            put("ownerId", JsonPrimitive(myOwnerId))
            put("type", JsonPrimitive(0))
        }

        val cid = platformEpochMillis()
        var postRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось опубликовать историю"))

        for ((planIdx, plan) in uploadPlans.withIndex()) {
            val uploaded = runCatching { uploadWithPlan(plan) }.getOrDefault(false)
            if (!uploaded) continue

            val media0 = buildMediaPayload(0, includeTypeField = false)
            val mediaWithType = buildMediaPayload(0, includeTypeField = true)
            val storyPayloads = mutableListOf<JsonObject>()
            val baseCid = cid + planIdx * 20L

            // Variant 1: Official MAX stories array with owner + media + settings object
            storyPayloads.add(
                buildJsonObject {
                    if (myOwnerId > 0L) put("owner", buildOwnerObj())
                    put("stories", buildJsonArray {
                        add(
                            buildJsonObject {
                                put("cid", JsonPrimitive(baseCid))
                                if (myOwnerId > 0L) put("owner", buildOwnerObj())
                                put("media", media0)
                                put("settings", buildJsonObject { put("type", JsonPrimitive("ALL")) })
                                if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                                put("expiration", JsonPrimitive(86_400_000L))
                            }
                        )
                    })
                }
            )
            // Variant 2: MAX stories array with integer settings + expiration
            storyPayloads.add(
                buildJsonObject {
                    put("stories", buildJsonArray {
                        add(
                            buildJsonObject {
                                put("cid", JsonPrimitive(baseCid + 1L))
                                put("settings", JsonPrimitive(1))
                                put("media", media0)
                                if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                                put("expiration", JsonPrimitive(86_400_000L))
                            }
                        )
                    })
                }
            )
            // Variant 3: Minimal stories array with owner & media (no optional settings/expiration)
            storyPayloads.add(
                buildJsonObject {
                    if (myOwnerId > 0L) put("owner", buildOwnerObj())
                    put("stories", buildJsonArray {
                        add(
                            buildJsonObject {
                                put("cid", JsonPrimitive(baseCid + 2L))
                                put("media", mediaWithType)
                                if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                            }
                        )
                    })
                }
            )
            // Variant 4: Singular "story" wrapper with owner & attach/media
            storyPayloads.add(
                buildJsonObject {
                    if (myOwnerId > 0L) put("owner", buildOwnerObj())
                    put("story", buildJsonObject {
                        put("cid", JsonPrimitive(baseCid + 3L))
                        if (myOwnerId > 0L) put("owner", buildOwnerObj())
                        put("media", media0)
                        if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                    })
                }
            )
            // Variant 5: Stories array with "attach" key instead of "media"
            storyPayloads.add(
                buildJsonObject {
                    if (myOwnerId > 0L) put("owner", buildOwnerObj())
                    put("stories", buildJsonArray {
                        add(
                            buildJsonObject {
                                put("cid", JsonPrimitive(baseCid + 4L))
                                put("attach", media0)
                                if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                            }
                        )
                    })
                }
            )
            // Variant 6: Flat story object (cid + owner + media)
            storyPayloads.add(
                buildJsonObject {
                    put("cid", JsonPrimitive(baseCid + 5L))
                    if (myOwnerId > 0L) put("owner", buildOwnerObj())
                    put("media", media0)
                    if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                }
            )
            // Variant 7: Stories array with "attaches" list (OneMe message-style)
            storyPayloads.add(
                buildJsonObject {
                    if (myOwnerId > 0L) put("owner", buildOwnerObj())
                    put("stories", buildJsonArray {
                        add(
                            buildJsonObject {
                                put("cid", JsonPrimitive(baseCid + 6L))
                                put("attaches", buildJsonArray { add(media0) })
                                if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                            }
                        )
                    })
                }
            )
            // Variant 8: Flat photoToken / videoId + duration + text (compact OneMe story schema)
            storyPayloads.add(
                buildJsonObject {
                    put("cid", JsonPrimitive(baseCid + 8L))
                    if (isVideo) {
                        if (videoId > 0L) put("videoId", JsonPrimitive(videoId))
                        if (videoToken.isNotBlank()) put("token", JsonPrimitive(videoToken))
                        if (durationSec > 0) put("duration", JsonPrimitive(durationSec * 1000L))
                    } else {
                        if (photoToken.isNotBlank()) put("photoToken", JsonPrimitive(photoToken))
                        if (photoId > 0L) put("photoId", JsonPrimitive(photoId))
                    }
                    if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                    put("privacy", JsonPrimitive("ALL"))
                }
            )
            // Variant 9: Stories array with privacy & top-level mediaType/photoToken/videoId
            storyPayloads.add(
                buildJsonObject {
                    put("stories", buildJsonArray {
                        add(
                            buildJsonObject {
                                put("cid", JsonPrimitive(baseCid + 9L))
                                put("type", JsonPrimitive(if (isVideo) "VIDEO" else "PHOTO"))
                                if (isVideo) {
                                    if (videoId > 0L) put("videoId", JsonPrimitive(videoId))
                                    if (videoToken.isNotBlank()) put("videoToken", JsonPrimitive(videoToken))
                                } else {
                                    if (photoToken.isNotBlank()) put("photoToken", JsonPrimitive(photoToken))
                                    if (photoId > 0L) put("photoId", JsonPrimitive(photoId))
                                }
                                if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                            }
                        )
                    })
                }
            )
            if (isVideo) {
                val media2 = buildMediaPayload(2, includeTypeField = true)
                storyPayloads.add(
                    buildJsonObject {
                        if (myOwnerId > 0L) put("owner", buildOwnerObj())
                        put("stories", buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("cid", JsonPrimitive(baseCid + 7L))
                                    put("media", media2)
                                    if (caption.isNotBlank()) put("text", JsonPrimitive(caption.trim()))
                                    put("expiration", JsonPrimitive(86_400_000L))
                                }
                            )
                        })
                    }
                )
            }

            for ((idx, payload) in storyPayloads.withIndex()) {
                postRes = sendRequestWithNotReadyRetry(
                    opcode = MaxOpcode.STORIES_SEND,
                    payload = payload,
                    maxAttempts = if (idx == 0) 8 else 3,
                    retryDelayMs = 600L
                )
                if (postRes.isSuccess) break
            }
            if (postRes.isSuccess) break
            // Only retry alternate upload plan if we haven't already got a hard permission/feature-disabled error
            val errLow = postRes.exceptionOrNull()?.message.orEmpty().lowercase()
            if (errLow.contains("disabled") || errLow.contains("forbidden") || errLow.contains("denied")) {
                break
            }
        }

        if (photoToken.isBlank() && photoId <= 0L && videoToken.isBlank() && videoId <= 0L) {
            _errors.tryEmit(uploadErrorDetail ?: "Не удалось загрузить медиафайл истории на сервер MAX")
            return null
        }

        val responsePayload = postRes.getOrElse { err ->
            val detail = err.message.orEmpty().ifBlank { uploadErrorDetail.orEmpty() }
            _errors.tryEmit("Не удалось опубликовать историю: ${detail.ifBlank { "сервер MAX отклонил запрос" }}")
            return null
        }

        val returnedList = MaxMappers.extractStoriesFromContainer(responsePayload, usersById)
        val serverParsedStory = returnedList.firstOrNull()
        val serverStoryId = serverParsedStory?.id
            ?: responsePayload.arr("stories")?.firstOrNull()?.asObjOrNull()?.longOrNull("id")
            ?: responsePayload.longOrNull("id")
            ?: responsePayload.longOrNull("storyId")
            ?: cid
        if (!serverParsedStory?.mediaUrl.isNullOrBlank()) {
            uploadedUrl = serverParsedStory?.mediaUrl
        }

        val nowSec = platformEpochMillis() / 1000L
        val story = MaxStory(
            id = serverStoryId,
            chatId = me?.id ?: 0L,
            authorId = me?.id ?: 0L,
            authorName = me?.fullName ?: "Вы",
            authorAvatarUrl = me?.avatarUrl,
            mediaUrl = uploadedUrl,
            localPath = localPath,
            isVideo = isVideo,
            caption = caption.trim(),
            createdAtSec = serverParsedStory?.createdAtSec ?: nowSec,
            isViewed = false,
            isPublishedToServer = true,
            ownerType = 0
        )
        mergeStories(listOf(story))
        saveLocalStories(_stories.value)
        scope.launch { refreshStoriesFromServer() }
        return story
    }

    fun postStoryBytesAsync(
        isVideo: Boolean,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String,
        localPath: String?,
        durationSec: Int,
        onComplete: (MaxStory?) -> Unit
    ) {
        scope.launch {
            val posted = runCatching {
                postStoryBytes(
                    isVideo = isVideo,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes,
                    caption = caption,
                    localPath = localPath,
                    durationSec = durationSec
                )
            }.getOrNull()
            onComplete(posted)
        }
    }

    private fun collectAssetIdsFromJson(arr: JsonArray?, target: MutableSet<Long>) {
        arr?.forEach { el ->
            runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }
                .getOrNull()?.takeIf { it > 0L }?.let { target.add(it) }
            el.asObjOrNull()?.let { o ->
                val direct = o.longOrNull("setId")
                    ?: o.longOrNull("stickerSetId")
                    ?: o.longOrNull("stickerId")
                    ?: o.longOrNull("id")
                    ?: o.obj("sticker")?.longOrNull("id")
                    ?: o.obj("sticker")?.longOrNull("stickerId")
                if (direct != null && direct > 0L) target.add(direct)
            }
        }
    }

    suspend fun fetchStickerSets(forceRefresh: Boolean = false): List<MaxStickerSet> {
        val cached = _stickerSets.value
        val now = platformEpochMillis()
        if (!forceRefresh && cached.isNotEmpty()) {
            // Instant return from local cache; silently refresh in background only if older than 15 minutes
            if (!stickerFetchInFlight && (now - lastStickerSyncMs) > 15 * 60_000L && isSocketOpen && handshakeCompleted) {
                scope.launch { runCatching { fetchStickerSets(forceRefresh = true) } }
            }
            return cached
        }
        if (stickerFetchInFlight) return cached
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_500L)
        }
        if (!isSocketOpen || !handshakeCompleted) return _stickerSets.value
        stickerFetchInFlight = true
        val resultSets = mutableListOf<MaxStickerSet>()

        try {
        runCatching {
            val collectedSetIds = LinkedHashSet<Long>()
            val collectedAnimojiSetIds = LinkedHashSet<Long>()
            val collectedFavIds = LinkedHashSet<Long>()
            val collectedRecentIds = LinkedHashSet<Long>()
            val resolvedStickers = LinkedHashMap<Long, MaxSticker>()
            val rawSetInfosById = LinkedHashMap<Long, Pair<String, MutableList<Any>>>()

            // Seed from LOGIN / SYNC payload if present
            collectedSetIds.addAll(loginSyncedStickerSetIds)
            collectedFavIds.addAll(loginSyncedFavStickerIds)
            collectedRecentIds.addAll(loginSyncedRecentStickerIds)

            fun ingestInlineSticker(obj: JsonObject): MaxSticker? {
                val st = parseStickerObj(obj) ?: return null
                resolvedStickers[st.id] = st
                obj.longOrNull("setId")?.takeIf { it > 0L }?.let { collectedSetIds.add(it) }
                obj.longOrNull("stickerSetId")?.takeIf { it > 0L }?.let { collectedSetIds.add(it) }
                return st
            }

            fun ingestInlineSet(sObj: JsonObject, pendingStickerIds: MutableSet<Long>) {
                val sid = sObj.longOrNull("id") ?: sObj.longOrNull("setId") ?: return
                val title = sObj.str("name") ?: sObj.str("title") ?: "Набор #$sid"
                val stickersArr = sObj.arr("stickers")
                    ?: sObj.arr("stickerIds")
                    ?: sObj.arr("animojiIds")
                    ?: sObj.arr("animojis")
                    ?: sObj.arr("items")
                    ?: JsonArray(emptyList())
                val entries = mutableListOf<Any>()
                stickersArr.forEach { stEl ->
                    val stObj = stEl.asObjOrNull()
                    if (stObj != null) {
                        ingestInlineSticker(stObj)?.let { entries.add(it) }
                    } else {
                        runCatching { stEl.jsonPrimitive.longOrNull ?: stEl.jsonPrimitive.contentOrNull?.toLongOrNull() }
                            .getOrNull()?.takeIf { it > 0L }?.let { stId ->
                                pendingStickerIds.add(stId)
                                entries.add(stId)
                            }
                    }
                }
                if (entries.isNotEmpty() || !rawSetInfosById.containsKey(sid)) {
                    rawSetInfosById[sid] = title to entries
                }
            }

            fun extractIdsAndInlineFromArray(
                arr: JsonArray?,
                targetIds: MutableSet<Long>,
                pendingStickerIds: MutableSet<Long>,
                expectSets: Boolean
            ) {
                arr?.forEach { el ->
                    val primId = runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull()
                    if (primId != null && primId > 0L) {
                        targetIds.add(primId)
                        return@forEach
                    }
                    val o = el.asObjOrNull() ?: return@forEach
                    val nestedSticker = o.obj("sticker") ?: o.obj("animoji")
                    if (nestedSticker != null) {
                        val st = ingestInlineSticker(nestedSticker)
                        if (st != null) targetIds.add(st.id)
                    }
                    val nestedSet = o.obj("stickerSet") ?: o.obj("set") ?: o.obj("animojiSet")
                    if (nestedSet != null) {
                        ingestInlineSet(nestedSet, pendingStickerIds)
                        (nestedSet.longOrNull("id") ?: nestedSet.longOrNull("setId"))?.takeIf { it > 0L }?.let { targetIds.add(it) }
                    }
                    if (expectSets && (o.arr("stickers") != null || o.arr("stickerIds") != null || o.arr("animojiIds") != null || o.str("name") != null || o.str("title") != null)) {
                        ingestInlineSet(o, pendingStickerIds)
                        (o.longOrNull("id") ?: o.longOrNull("setId"))?.takeIf { it > 0L }?.let { targetIds.add(it) }
                    } else if (!expectSets && (o.str("url") != null || o.str("baseUrl") != null || o.str("lottieUrl") != null || o.str("previewUrl") != null)) {
                        ingestInlineSticker(o)?.let { targetIds.add(it.id) }
                    } else {
                        val id = if (expectSets) {
                            o.longOrNull("setId") ?: o.longOrNull("stickerSetId") ?: o.longOrNull("id")
                        } else {
                            o.longOrNull("stickerId") ?: o.longOrNull("id") ?: o.longOrNull("setId")
                        }
                        if (id != null && id > 0L) targetIds.add(id)
                    }
                }
            }

            val pendingStickerIds = LinkedHashSet<Long>()

            fun ingestAssetResponse(resp: JsonObject, targetIds: MutableSet<Long>, expectSets: Boolean) {
                extractIdsAndInlineFromArray(resp.arr("assets"), targetIds, pendingStickerIds, expectSets)
                extractIdsAndInlineFromArray(resp.arr("assetsIds"), targetIds, pendingStickerIds, expectSets)
                extractIdsAndInlineFromArray(resp.arr("setIds"), collectedSetIds, pendingStickerIds, expectSets = true)
                extractIdsAndInlineFromArray(resp.arr("stickerSets"), if (expectSets) targetIds else collectedSetIds, pendingStickerIds, expectSets = true)
                extractIdsAndInlineFromArray(resp.arr("sets"), if (expectSets) targetIds else collectedSetIds, pendingStickerIds, expectSets = true)
                extractIdsAndInlineFromArray(resp.arr("favoriteStickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                extractIdsAndInlineFromArray(resp.arr("animojiSets"), collectedAnimojiSetIds, pendingStickerIds, expectSets = true)
                extractIdsAndInlineFromArray(resp.arr("animojis"), collectedFavIds, pendingStickerIds, expectSets = false)
                extractIdsAndInlineFromArray(resp.arr("favoriteStickers"), collectedFavIds, pendingStickerIds, expectSets = false)
                extractIdsAndInlineFromArray(resp.arr("recentStickers"), collectedRecentIds, pendingStickerIds, expectSets = false)
                extractIdsAndInlineFromArray(resp.arr("stickers"), if (expectSets) collectedFavIds else targetIds, pendingStickerIds, expectSets = false)
                extractIdsAndInlineFromArray(resp.arr("ids"), targetIds, pendingStickerIds, expectSets)
                extractIdsAndInlineFromArray(resp.arr("recent"), collectedRecentIds, pendingStickerIds, expectSets = false)
                resp.obj("assets")?.let { assetsMap ->
                    extractIdsAndInlineFromArray(assetsMap.arr("STICKER_SET"), collectedSetIds, pendingStickerIds, expectSets = true)
                    extractIdsAndInlineFromArray(assetsMap.arr("FAVORITE_STICKER_SET"), collectedSetIds, pendingStickerIds, expectSets = true)
                    extractIdsAndInlineFromArray(assetsMap.arr("ANIMOJI_SET"), collectedAnimojiSetIds, pendingStickerIds, expectSets = true)
                    extractIdsAndInlineFromArray(assetsMap.arr("FAVORITE_STICKER"), collectedFavIds, pendingStickerIds, expectSets = false)
                    extractIdsAndInlineFromArray(assetsMap.arr("STICKER"), collectedFavIds, pendingStickerIds, expectSets = false)
                    extractIdsAndInlineFromArray(assetsMap.arr("ANIMOJI"), collectedFavIds, pendingStickerIds, expectSets = false)
                    extractIdsAndInlineFromArray(assetsMap.arr("RECENT"), collectedRecentIds, pendingStickerIds, expectSets = false)
                }
            }

            // 0. Komet-verified MAX sticker discovery: ASSETS_UPDATE (27) with sections + NEW_STICKER_SETS pagination
            runCatching {
                val favUpdate = sendRequest(
                    MaxOpcode.ASSETS_UPDATE,
                    buildJsonObject {
                        put("type", JsonPrimitive("FAVORITE_STICKER"))
                        put("sync", JsonPrimitive(0))
                    }
                ).getOrNull()
                favUpdate?.let { resp ->
                    ingestAssetResponse(resp, collectedSetIds, expectSets = true)
                    resp.arr("sections")?.forEach { secEl ->
                        val sec = secEl.asObjOrNull() ?: return@forEach
                        val secId = sec.str("id").orEmpty()
                        extractIdsAndInlineFromArray(sec.arr("stickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                        extractIdsAndInlineFromArray(sec.arr("stickers"), collectedFavIds, pendingStickerIds, expectSets = false)
                        if (secId == "FAVORITE_STICKER_SETS") {
                            extractIdsAndInlineFromArray(sec.arr("stickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                        }
                    }
                }
            }

            runCatching {
                val stickerUpdate = sendRequest(
                    MaxOpcode.ASSETS_UPDATE,
                    buildJsonObject {
                        put("type", JsonPrimitive("STICKER"))
                        put("sync", JsonPrimitive(0))
                    }
                ).getOrNull()
                var newSetsMarker = 0L
                stickerUpdate?.let { resp ->
                    ingestAssetResponse(resp, collectedSetIds, expectSets = true)
                    resp.arr("sections")?.forEach { secEl ->
                        val sec = secEl.asObjOrNull() ?: return@forEach
                        val secId = sec.str("id").orEmpty()
                        val secType = sec.str("type").orEmpty().uppercase()
                        extractIdsAndInlineFromArray(sec.arr("stickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                        extractIdsAndInlineFromArray(sec.arr("stickers"), collectedFavIds, pendingStickerIds, expectSets = false)
                        if (secId == "NEW_STICKER_SETS") {
                            newSetsMarker = sec.longOrNull("marker") ?: 0L
                        }
                        if (secType == "RECENTS" || sec.arr("recentsList") != null) {
                            extractIdsAndInlineFromArray(sec.arr("recentsList"), collectedRecentIds, pendingStickerIds, expectSets = false)
                        }
                    }
                }
                // Paginate NEW_STICKER_SETS via ASSETS_GET (26) with sectionId="NEW_STICKER_SETS"
                val seenSectionMarkers = HashSet<Long>()
                var pages = 0
                while (newSetsMarker != 0L && seenSectionMarkers.add(newSetsMarker) && pages < 50) {
                    pages++
                    val pageResp = sendRequest(
                        MaxOpcode.ASSETS_GET,
                        buildJsonObject {
                            put("sectionId", JsonPrimitive("NEW_STICKER_SETS"))
                            put("from", JsonPrimitive(newSetsMarker))
                            put("count", JsonPrimitive(100))
                        }
                    ).getOrNull() ?: break
                    extractIdsAndInlineFromArray(pageResp.arr("stickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                    ingestAssetResponse(pageResp, collectedSetIds, expectSets = true)
                    newSetsMarker = pageResp.longOrNull("marker") ?: 0L
                }
            }

            // 1. Official MAX ASSETS_GET (opcode 26) with clean {"type": ..., "sync": cursor} full cursor sweep
            suspend fun fetchCleanSyncedAssets(assetType: String, targetIds: MutableSet<Long>, expectSets: Boolean) {
                var syncCursor = 0L
                val seenCursors = HashSet<Long>()
                for (page in 0 until 24) {
                    val req = buildJsonObject {
                        put("type", JsonPrimitive(assetType))
                        put("sync", JsonPrimitive(syncCursor))
                    }
                    val resp = sendRequest(MaxOpcode.ASSETS_GET, req).getOrNull() ?: break
                    val beforeTotal = targetIds.size + rawSetInfosById.size + resolvedStickers.size
                    ingestAssetResponse(resp, targetIds, expectSets)
                    val afterTotal = targetIds.size + rawSetInfosById.size + resolvedStickers.size
                    val nextMarker = resp.longOrNull("marker") ?: resp.longOrNull("sync") ?: 0L
                    if (nextMarker > 0L && nextMarker != syncCursor && seenCursors.add(nextMarker) && (afterTotal > beforeTotal || page == 0)) {
                        syncCursor = nextMarker
                    } else {
                        break
                    }
                }
            }

            // 2. Official MAX ASSETS_SYNC (opcode 27) across all sticker asset categories
            val syncRes = sendRequest(
                MaxOpcode.ASSETS_SYNC,
                buildJsonObject {
                    put("sync", JsonPrimitive(0))
                    put("types", buildJsonArray {
                        add(JsonPrimitive("STICKER_SET"))
                        add(JsonPrimitive("FAVORITE_STICKER_SET"))
                        add(JsonPrimitive("FAVORITE_STICKER"))
                        add(JsonPrimitive("STICKER"))
                        add(JsonPrimitive("RECENT"))
                        add(JsonPrimitive("ANIMOJI_SET"))
                    })
                }
            ).getOrNull()
            if (syncRes != null) {
                ingestAssetResponse(syncRes, collectedSetIds, expectSets = true)
                syncRes.arr("assets")?.forEach { el ->
                    val o = el.asObjOrNull()
                    val t = o?.str("type")?.uppercase().orEmpty()
                    val id = o?.longOrNull("id") ?: o?.longOrNull("setId") ?: o?.longOrNull("stickerId")
                        ?: runCatching { el.jsonPrimitive.longOrNull }.getOrNull()
                    if (id != null && id > 0L) {
                        when {
                            t.contains("ANIMOJI") -> collectedAnimojiSetIds.add(id)
                            t.contains("SET") -> collectedSetIds.add(id)
                            t.contains("FAV") -> collectedFavIds.add(id)
                            t.contains("RECENT") -> collectedRecentIds.add(id)
                            t.contains("STICKER") -> collectedFavIds.add(id)
                            else -> collectedSetIds.add(id)
                        }
                    }
                    if (o != null && t.contains("SET") && (o.arr("stickers") != null || o.arr("stickerIds") != null)) {
                        ingestInlineSet(o, pendingStickerIds)
                    } else if (o != null && t.contains("STICKER") && !t.contains("SET")) {
                        ingestInlineSticker(o)
                    }
                }
            }

            // 3. Paginated ASSETS_GET (opcode 26) — clean sync=0 first, then marker/offset cursors so NO packs are missed!
            suspend fun fetchPaginatedAssets(
                assetType: String,
                targetIds: MutableSet<Long>,
                expectSets: Boolean,
                includeFromOffset: Boolean
            ) {
                var marker = 0L
                var offset = 0
                val seenMarkers = HashSet<Long>()
                for (page in 0 until 12) {
                    val beforeCount = targetIds.size
                    val req = buildJsonObject {
                        put("type", JsonPrimitive(assetType))
                        if (includeFromOffset) {
                            put("from", JsonPrimitive(offset))
                            put("count", JsonPrimitive(100))
                        } else {
                            put("count", JsonPrimitive(100))
                            if (marker > 0L) {
                                put("marker", JsonPrimitive(marker))
                            }
                        }
                    }
                    val resp = sendRequest(MaxOpcode.ASSETS_GET, req).getOrNull() ?: break
                    ingestAssetResponse(resp, targetIds, expectSets)

                    val nextMarker = resp.longOrNull("marker") ?: resp.longOrNull("sync") ?: 0L
                    val added = targetIds.size - beforeCount
                    if (nextMarker > 0L && nextMarker != marker && seenMarkers.add(nextMarker)) {
                        marker = nextMarker
                        offset += 100
                    } else if (includeFromOffset && added >= 40) {
                        offset += added
                    } else {
                        break
                    }
                }
            }

            // Clean sync=0 queries (primary OneMe/MAX protocol for user's installed & legacy sticker sets)
            fetchCleanSyncedAssets("STICKER_SET", collectedSetIds, expectSets = true)
            fetchCleanSyncedAssets("FAVORITE_STICKER_SET", collectedSetIds, expectSets = true)
            fetchCleanSyncedAssets("FAVORITE_STICKER", collectedFavIds, expectSets = false)
            fetchCleanSyncedAssets("STICKER", collectedFavIds, expectSets = false)
            fetchCleanSyncedAssets("RECENT", collectedRecentIds, expectSets = false)
            fetchCleanSyncedAssets("ANIMOJI_SET", collectedAnimojiSetIds, expectSets = true)

            // Marker & legacy offset pagination sweeps to catch any remaining pages
            fetchPaginatedAssets("STICKER_SET", collectedSetIds, expectSets = true, includeFromOffset = false)
            fetchPaginatedAssets("STICKER_SET", collectedSetIds, expectSets = true, includeFromOffset = true)
            fetchPaginatedAssets("FAVORITE_STICKER_SET", collectedSetIds, expectSets = true, includeFromOffset = false)
            fetchPaginatedAssets("FAVORITE_STICKER", collectedFavIds, expectSets = false, includeFromOffset = false)
            fetchPaginatedAssets("RECENT", collectedRecentIds, expectSets = false, includeFromOffset = false)
            fetchPaginatedAssets("ANIMOJI_SET", collectedAnimojiSetIds, expectSets = true, includeFromOffset = false)

            // 4. Also discover any sticker set IDs from the user's own recently sent stickers in synced chats
            for (msgs in _messagesByChat.value.values) {
                for (msg in msgs) {
                    if (!msg.isOutgoing) continue
                    for (att in msg.attachments) {
                        if (att is MaxAttachment.Sticker) {
                            if (att.setId > 0L) collectedSetIds.add(att.setId)
                            if (att.stickerId > 0L) {
                                collectedRecentIds.add(att.stickerId)
                                if (!att.url.isNullOrBlank() && !resolvedStickers.containsKey(att.stickerId)) {
                                    resolvedStickers[att.stickerId] = MaxSticker(
                                        id = att.stickerId,
                                        emoji = att.emoji,
                                        url = att.url
                                    )
                                }
                            }
                        }
                    }
                }
            }

            pendingStickerIds.addAll(collectedFavIds)
            pendingStickerIds.addAll(collectedRecentIds)

            // 4. Resiliently resolve sticker sets in chunks (with smaller sub-chunk fallback so 1 deleted ID never drops a whole chunk)
            suspend fun resolveSetIds(ids: Collection<Long>, assetType: String) {
                val missing = ids.filter { !rawSetInfosById.containsKey(it) }
                if (missing.isEmpty()) return

                suspend fun fetchSetChunk(chunk: List<Long>): Int {
                    val detailsRes = sendRequest(
                        MaxOpcode.ASSETS_GET_BY_IDS,
                        buildJsonObject {
                            put("type", JsonPrimitive(assetType))
                            put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                        }
                    ).getOrNull() ?: return 0

                    var parsedCount = 0
                    val arrayCandidates = listOfNotNull(
                        detailsRes.arr("stickerSets"),
                        detailsRes.arr("sets"),
                        detailsRes.arr("animojiSets"),
                        detailsRes.arr("assets"),
                        detailsRes.arr("items")
                    )
                    for (arr in arrayCandidates) {
                        arr.forEach { el ->
                            el.asObjOrNull()?.let { sObj ->
                                ingestInlineSet(sObj, pendingStickerIds)
                                parsedCount++
                            }
                        }
                    }
                    // Some MAX endpoints return sets as a JSON map keyed by setId
                    val mapCandidates = listOfNotNull(
                        detailsRes.obj("stickerSets"),
                        detailsRes.obj("sets"),
                        detailsRes.obj("assets")
                    )
                    for (objMap in mapCandidates) {
                        objMap.values.forEach { el ->
                            el.asObjOrNull()?.let { sObj ->
                                ingestInlineSet(sObj, pendingStickerIds)
                                parsedCount++
                            }
                        }
                    }
                    return parsedCount
                }

                for (chunk in missing.chunked(15)) {
                    fetchSetChunk(chunk)
                    val stillMissingInChunk = chunk.filter { !rawSetInfosById.containsKey(it) }
                    if (stillMissingInChunk.isNotEmpty() && chunk.size > 1) {
                        for (sub in stillMissingInChunk.chunked(3)) {
                            fetchSetChunk(sub)
                        }
                        val lastMissing = stillMissingInChunk.filter { !rawSetInfosById.containsKey(it) }
                        if (lastMissing.size <= 12) {
                            for (singleId in lastMissing) {
                                fetchSetChunk(listOf(singleId))
                            }
                        }
                    }
                }
            }

            resolveSetIds(collectedSetIds, "STICKER_SET")
            val stillMissingSets = collectedSetIds.filter { !rawSetInfosById.containsKey(it) }
            if (stillMissingSets.isNotEmpty()) {
                resolveSetIds(stillMissingSets, "FAVORITE_STICKER_SET")
            }
            if (collectedAnimojiSetIds.isNotEmpty()) {
                resolveSetIds(collectedAnimojiSetIds, "ANIMOJI_SET")
                val unresolvedAnimoji = collectedAnimojiSetIds.filter { !rawSetInfosById.containsKey(it) }
                if (unresolvedAnimoji.isNotEmpty()) {
                    resolveSetIds(unresolvedAnimoji, "STICKER_SET")
                }
            }

            // 5. Resiliently resolve individual stickers & animoji in chunks (with partial-miss retry!)
            suspend fun fetchStickerChunk(chunk: List<Long>, assetType: String = "STICKER"): Int {
                val stRes = sendRequest(
                    MaxOpcode.ASSETS_GET_BY_IDS,
                    buildJsonObject {
                        put("type", JsonPrimitive(assetType))
                        put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                    }
                ).getOrNull() ?: return 0

                var parsedCount = 0
                val stArrays = listOfNotNull(
                    stRes.arr("stickers"),
                    stRes.arr("animojis"),
                    stRes.arr("assets"),
                    stRes.arr("items")
                )
                for (stArr in stArrays) {
                    stArr.forEach { el ->
                        el.asObjOrNull()?.let { ingestInlineSticker(it) }?.let { parsedCount++ }
                    }
                }
                val stMaps = listOfNotNull(
                    stRes.obj("stickers"),
                    stRes.obj("animojis"),
                    stRes.obj("assets")
                )
                for (stMap in stMaps) {
                    stMap.values.forEach { el ->
                        el.asObjOrNull()?.let { ingestInlineSticker(it) }?.let { parsedCount++ }
                    }
                }
                return parsedCount
            }

            val unresolvedStickerIds = pendingStickerIds.filter { !resolvedStickers.containsKey(it) }
            if (unresolvedStickerIds.isNotEmpty()) {
                for (chunk in unresolvedStickerIds.chunked(30)) {
                    fetchStickerChunk(chunk, "STICKER")
                    val stillMissing = chunk.filter { !resolvedStickers.containsKey(it) }
                    if (stillMissing.isNotEmpty() && chunk.size > 5) {
                        for (sub in stillMissing.chunked(8)) {
                            fetchStickerChunk(sub, "STICKER")
                        }
                    }
                }
                // Second pass: resolve any remaining animated/animoji stickers via ANIMOJI type
                val stillUnresolvedForAnimoji = pendingStickerIds.filter { !resolvedStickers.containsKey(it) }
                if (stillUnresolvedForAnimoji.isNotEmpty()) {
                    for (chunk in stillUnresolvedForAnimoji.chunked(25)) {
                        fetchStickerChunk(chunk, "ANIMOJI")
                    }
                }
            }

            val favStickers = collectedFavIds.mapNotNull { resolvedStickers[it] }.distinctBy { it.id }
            if (favStickers.isNotEmpty()) {
                resultSets.add(MaxStickerSet(id = -1L, title = "Избранные", stickers = favStickers))
            }
            val recentStickers = collectedRecentIds.mapNotNull { resolvedStickers[it] }.distinctBy { it.id }
            if (recentStickers.isNotEmpty()) {
                resultSets.add(MaxStickerSet(id = -2L, title = "Недавние", stickers = recentStickers))
            }

            // Preserve user's set order first, then any extra discovered sets
            val orderedSetIds = LinkedHashSet<Long>().apply {
                addAll(collectedSetIds)
                addAll(collectedAnimojiSetIds)
                addAll(rawSetInfosById.keys)
            }
            for (sid in orderedSetIds) {
                val info = rawSetInfosById[sid] ?: continue
                val (title, entries) = info
                val stickers = entries.mapNotNull { entry ->
                    when (entry) {
                        is MaxSticker -> entry
                        is Long -> resolvedStickers[entry]
                        else -> null
                    }
                }.distinctBy { it.id }
                if (stickers.isNotEmpty()) {
                    resultSets.add(MaxStickerSet(id = sid, title = title, stickers = stickers))
                }
            }
        }

        if (resultSets.isNotEmpty()) {
            _stickerSets.value = resultSets
            saveCachedStickerSets(resultSets)
            lastStickerSyncMs = platformEpochMillis()
        }
        return _stickerSets.value
        } finally {
            stickerFetchInFlight = false
        }
    }

    suspend fun fetchStickerSetById(setId: Long, fallbackStickerId: Long = 0L): MaxStickerSet? {
        if (setId > 0L) {
            _stickerSets.value.firstOrNull { it.id == setId && it.stickers.isNotEmpty() }?.let { return it }
        }
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_000L)
        }
        if (!isSocketOpen || !handshakeCompleted) return null

        var targetSetId = setId
        // If message attachment omitted setId, query the sticker itself first to discover its setId
        if (targetSetId <= 0L && fallbackStickerId > 0L) {
            val stRes = sendRequest(
                MaxOpcode.ASSETS_GET_BY_IDS,
                buildJsonObject {
                    put("type", JsonPrimitive("STICKER"))
                    put("ids", buildJsonArray { add(JsonPrimitive(fallbackStickerId)) })
                }
            ).getOrNull()
            val stObj = stRes?.arr("stickers")?.firstOrNull()?.asObjOrNull()
                ?: stRes?.arr("assets")?.firstOrNull()?.asObjOrNull()
                ?: stRes?.obj("stickers")?.values?.firstOrNull()?.asObjOrNull()
            targetSetId = stObj?.longOrNull("setId") ?: stObj?.longOrNull("stickerSetId") ?: 0L
            if (targetSetId <= 0L && stObj != null) {
                parseStickerObj(stObj)?.let { single ->
                    return MaxStickerSet(id = -fallbackStickerId, title = "Стикер", stickers = listOf(single))
                }
            }
        }
        if (targetSetId <= 0L) return null

        _stickerSets.value.firstOrNull { it.id == targetSetId && it.stickers.isNotEmpty() }?.let { return it }

        val typesToTry = listOf("STICKER_SET", "FAVORITE_STICKER_SET", "ANIMOJI_SET")
        var setObj: JsonObject? = null
        for (assetType in typesToTry) {
            val resp = sendRequest(
                MaxOpcode.ASSETS_GET_BY_IDS,
                buildJsonObject {
                    put("type", JsonPrimitive(assetType))
                    put("ids", buildJsonArray { add(JsonPrimitive(targetSetId)) })
                }
            ).getOrNull() ?: continue
            setObj = resp.arr("stickerSets")?.firstOrNull()?.asObjOrNull()
                ?: resp.arr("sets")?.firstOrNull()?.asObjOrNull()
                ?: resp.arr("animojiSets")?.firstOrNull()?.asObjOrNull()
                ?: resp.arr("assets")?.firstOrNull()?.asObjOrNull()
                ?: resp.obj("stickerSets")?.values?.firstOrNull()?.asObjOrNull()
                ?: resp.obj("sets")?.values?.firstOrNull()?.asObjOrNull()
            if (setObj != null) break
        }
        if (setObj == null) return null

        val title = setObj.str("name") ?: setObj.str("title") ?: "Набор стикеров"
        val stickersArr = setObj.arr("stickers")
            ?: setObj.arr("stickerIds")
            ?: setObj.arr("animojiIds")
            ?: setObj.arr("animojis")
            ?: setObj.arr("items")
            ?: JsonArray(emptyList())
        val resolved = LinkedHashMap<Long, MaxSticker>()
        val pendingIds = mutableListOf<Long>()
        val orderedIds = mutableListOf<Long>()

        stickersArr.forEach { el ->
            val o = el.asObjOrNull()
            if (o != null) {
                parseStickerObj(o)?.let { st ->
                    resolved[st.id] = st
                    orderedIds.add(st.id)
                }
            } else {
                val id = runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull()
                if (id != null && id > 0L) {
                    orderedIds.add(id)
                    pendingIds.add(id)
                }
            }
        }

        if (pendingIds.isNotEmpty()) {
            for (chunk in pendingIds.chunked(30)) {
                val stRes = sendRequest(
                    MaxOpcode.ASSETS_GET_BY_IDS,
                    buildJsonObject {
                        put("type", JsonPrimitive("STICKER"))
                        put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                    }
                ).getOrNull() ?: continue
                val arrays = listOfNotNull(
                    stRes.arr("stickers"),
                    stRes.arr("animojis"),
                    stRes.arr("assets"),
                    stRes.arr("items")
                )
                for (arr in arrays) {
                    arr.forEach { el -> el.asObjOrNull()?.let { parseStickerObj(it) }?.let { resolved[it.id] = it } }
                }
                val maps = listOfNotNull(stRes.obj("stickers"), stRes.obj("animojis"), stRes.obj("assets"))
                for (m in maps) {
                    m.values.forEach { el -> el.asObjOrNull()?.let { parseStickerObj(it) }?.let { resolved[it.id] = it } }
                }
            }
        }

        val finalStickers = orderedIds.mapNotNull { resolved[it] }.distinctBy { it.id }
            .ifEmpty { resolved.values.toList() }
        return if (finalStickers.isNotEmpty()) {
            MaxStickerSet(id = targetSetId, title = title, stickers = finalStickers)
        } else null
    }

    suspend fun addStickerSet(set: MaxStickerSet): Boolean {
        if (set.id <= 0L) return false
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)
        val payloads = listOf(
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("id", JsonPrimitive(set.id))
            },
            buildJsonObject {
                put("type", JsonPrimitive("FAVORITE_STICKER_SET"))
                put("id", JsonPrimitive(set.id))
            },
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("ids", buildJsonArray { add(JsonPrimitive(set.id)) })
            }
        )
        var ok = false
        for (p in payloads) {
            if (sendRequest(MaxOpcode.ASSETS_ADD, p).isSuccess) {
                ok = true
                break
            }
        }
        // Update local cached sets immediately so UI reflects saved state without waiting
        val cur = _stickerSets.value.toMutableList()
        if (cur.none { it.id == set.id }) {
            cur.add(set)
            _stickerSets.value = cur
            saveCachedStickerSets(cur)
        }
        return ok || cur.any { it.id == set.id }
    }

    suspend fun removeStickerSet(setId: Long): Boolean {
        if (setId <= 0L) return false
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)
        val payloads = listOf(
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("ids", buildJsonArray { add(JsonPrimitive(setId)) })
            },
            buildJsonObject {
                put("type", JsonPrimitive("FAVORITE_STICKER_SET"))
                put("ids", buildJsonArray { add(JsonPrimitive(setId)) })
            },
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("id", JsonPrimitive(setId))
            }
        )
        var ok = false
        for (p in payloads) {
            if (sendRequest(MaxOpcode.ASSETS_REMOVE, p).isSuccess) {
                ok = true
                break
            }
        }
        val updated = _stickerSets.value.filterNot { it.id == setId }
        _stickerSets.value = updated
        saveCachedStickerSets(updated)
        return ok || true
    }

    suspend fun fetchChannelPostComments(
        channelChatId: Long,
        postMessageId: Long
    ): Pair<Long, List<MaxMessage>>? {
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_000L)
        }
        if (!isSocketOpen || !handshakeCompleted) return null

        val myId = _currentUser.value?.id ?: 0L
        val postMsg = _messagesByChat.value[channelChatId].orEmpty().firstOrNull { it.id == postMessageId }
        var discussionChatId = postMsg?.commentChatId
            ?: _chats.value.firstOrNull { it.id == channelChatId }?.linkedChatId

        // Discover linked discussion chat from fresh CHAT_INFO if not already cached
        if (discussionChatId == null || discussionChatId == 0L) {
            val infoRes = sendRequest(
                MaxOpcode.CHAT_INFO,
                buildJsonObject {
                    put("chatIds", buildJsonArray { add(JsonPrimitive(channelChatId)) })
                }
            ).getOrNull()
            val cObj = infoRes?.arr("chats")?.firstOrNull()?.asObjOrNull() ?: infoRes?.obj("chat")
            if (cObj != null) {
                val parsed = MaxMappers.parseChat(cObj, myId, usersById)
                if (parsed != null) {
                    discussionChatId = parsed.linkedChatId
                    val cur = _chats.value.toMutableList()
                    val idx = cur.indexOfFirst { it.id == parsed.id }
                    if (idx >= 0) {
                        cur[idx] = cur[idx].copy(
                            linkedChatId = parsed.linkedChatId ?: cur[idx].linkedChatId,
                            commentsEnabled = parsed.commentsEnabled || cur[idx].commentsEnabled
                        )
                        _chats.value = cur
                    }
                }
            }
        }

        val threadId = postMsg?.commentThreadId ?: postMessageId
        val targetChatId = discussionChatId ?: channelChatId

        // 1. Try MAX thread-aware CHAT_HISTORY (with threadId / commentChatId)
        val rawMessages = mutableListOf<MaxMessage>()
        suspend fun queryHistory(payload: JsonObject): List<MaxMessage> {
            val res = sendRequest(MaxOpcode.CHAT_HISTORY, payload).getOrNull() ?: return emptyList()
            val list = res.arr("messages")?.mapNotNull { el ->
                el.asObjOrNull()?.let { MaxMappers.parseMessage(it, targetChatId, myId, usersById) }
            }.orEmpty()
            return list
        }

        val channelMessageIds = _messagesByChat.value[channelChatId].orEmpty().map { it.id }.toSet()

        if (discussionChatId != null && discussionChatId != 0L) {
            // Try querying by threadId first
            val byThread = queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(discussionChatId))
                    put("threadId", JsonPrimitive(threadId))
                    put("from", JsonPrimitive(platformEpochMillis()))
                    put("forward", JsonPrimitive(0))
                    put("backward", JsonPrimitive(50))
                    put("getMessages", JsonPrimitive(true))
                }
            )
            // Verify the server didn't ignore threadId and return the whole discussion group
            val postTextPrefix = postMsg?.text?.trim()?.take(40).orEmpty()
            val matchedRootFromThread = byThread.firstOrNull { m ->
                m.id == threadId ||
                    m.id == postMessageId ||
                    m.commentThreadId == threadId ||
                    (postTextPrefix.length >= 6 && m.text.trim().startsWith(postTextPrefix))
            }
            val rootId = matchedRootFromThread?.id ?: threadId
            val strictThreadReplies = byThread.filter { m ->
                m.id != rootId &&
                    m.id != postMessageId &&
                    (m.replyTo?.messageId == rootId ||
                        m.replyTo?.messageId == postMessageId ||
                        m.commentThreadId == threadId ||
                        m.commentThreadId == rootId)
            }
            if (strictThreadReplies.isNotEmpty()) {
                rawMessages.addAll(strictThreadReplies)
            } else {
                // Fallback: load discussion chat history and strictly filter replies to this specific post
                val allDiscussion = if (byThread.isNotEmpty()) byThread else queryHistory(
                    buildJsonObject {
                        put("chatId", JsonPrimitive(discussionChatId))
                        put("from", JsonPrimitive(platformEpochMillis()))
                        put("forward", JsonPrimitive(0))
                        put("backward", JsonPrimitive(100))
                        put("getMessages", JsonPrimitive(true))
                    }
                )
                val matchedRoot = matchedRootFromThread ?: allDiscussion.firstOrNull { m ->
                    m.id == threadId ||
                        m.id == postMessageId ||
                        m.commentThreadId == threadId ||
                        (postTextPrefix.length >= 6 && m.text.trim().startsWith(postTextPrefix))
                }
                val resolvedRootId = matchedRoot?.id ?: threadId
                // Collect direct replies AND transitive replies inside this post's thread
                val threadIds = HashSet<Long>().apply {
                    add(resolvedRootId)
                    add(threadId)
                    add(postMessageId)
                }
                var expanded = true
                while (expanded) {
                    expanded = false
                    for (m in allDiscussion) {
                        val repId = m.replyTo?.messageId ?: 0L
                        val ctId = m.commentThreadId ?: 0L
                        if (m.id !in threadIds && ((repId != 0L && repId in threadIds) || (ctId != 0L && ctId in threadIds))) {
                            threadIds.add(m.id)
                            expanded = true
                        }
                    }
                }
                val threadReplies = allDiscussion.filter { m ->
                    m.id != resolvedRootId && m.id != postMessageId && m.id in threadIds
                }
                // NEVER dump unrelated discussion/channel messages when this post has 0 comments
                rawMessages.addAll(threadReplies)
            }
        } else {
            // Channel has no separate linked discussion chat ID yet: ONLY show explicit replies to this post
            val inlineThread = queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(channelChatId))
                    put("threadId", JsonPrimitive(threadId))
                    put("from", JsonPrimitive(platformEpochMillis()))
                    put("forward", JsonPrimitive(0))
                    put("backward", JsonPrimitive(50))
                    put("getMessages", JsonPrimitive(true))
                }
            ).filter { m ->
                m.id != postMessageId &&
                    m.id !in channelMessageIds &&
                    (m.replyTo?.messageId == postMessageId ||
                        m.replyTo?.messageId == threadId ||
                        m.commentThreadId == postMessageId ||
                        m.commentThreadId == threadId)
            }
            rawMessages.addAll(inlineThread)
        }

        val sorted = rawMessages.distinctBy { it.id }.sortedBy { it.timestampMs }
        return targetChatId to sorted
    }

    suspend fun sendChannelPostComment(
        channelChatId: Long,
        postMessageId: Long,
        threadChatId: Long,
        text: String
    ): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return false
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(4_000L)
        if (!isSocketOpen || !handshakeCompleted) return false

        val cid = platformEpochMillis()
        val postMsg = _messagesByChat.value[channelChatId].orEmpty().firstOrNull { it.id == postMessageId }
        val replyTargetId = postMsg?.commentThreadId ?: postMessageId

        val messageObj = buildJsonObject {
            put("text", JsonPrimitive(trimmed))
            put("cid", JsonPrimitive(cid))
            put("attaches", JsonArray(emptyList()))
            if (replyTargetId > 0L) {
                put("link", buildJsonObject {
                    put("type", JsonPrimitive("REPLY"))
                    put("messageId", JsonPrimitive(replyTargetId))
                })
            }
        }
        val res = sendRequest(
            MaxOpcode.MSG_SEND,
            buildJsonObject {
                put("chatId", JsonPrimitive(threadChatId))
                put("message", messageObj)
                put("notify", JsonPrimitive(true))
            }
        )
        if (res.isSuccess) return true

        // Fallback without reply link if replyTargetId belongs to channel instead of discussion chat
        val fallbackRes = sendRequest(
            MaxOpcode.MSG_SEND,
            buildJsonObject {
                put("chatId", JsonPrimitive(threadChatId))
                put("message", buildJsonObject {
                    put("text", JsonPrimitive(trimmed))
                    put("cid", JsonPrimitive(cid + 1L))
                    put("attaches", JsonArray(emptyList()))
                })
                put("notify", JsonPrimitive(true))
            }
        )
        return fallbackRes.isSuccess
    }

    private fun parseStickerObj(obj: JsonObject): MaxSticker? {
        val id = obj.longOrNull("id") ?: obj.longOrNull("stickerId") ?: return null
        val candidates = listOfNotNull(
            obj.str("staticUrl"),
            obj.str("webpUrl"),
            obj.str("imageUrl"),
            obj.str("previewUrl"),
            obj.str("thumbnailUrl"),
            obj.str("preview"),
            obj.str("thumbnail"),
            obj.str("iconUrl"),
            obj.str("baseUrl"),
            obj.str("url"),
            obj.obj("photo")?.str("baseUrl"),
            obj.obj("photo")?.str("url"),
            obj.obj("image")?.str("url"),
            obj.str("mp4Url"),
            obj.str("webmUrl"),
            obj.str("lottieUrl")
        ).filter { it.isNotBlank() }
        val rasterUrl = candidates.firstOrNull { cand ->
            val low = cand.substringBefore("?").lowercase()
            !low.endsWith(".json") && !low.endsWith(".tgs") && !low.endsWith(".lottie") && !low.endsWith(".mp4") && !low.endsWith(".webm")
        }
        val url = rasterUrl ?: candidates.firstOrNull()
        val emoji = obj.str("emoji")
            ?: obj.arr("tags")?.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            ?: ""
        return MaxSticker(
            id = id,
            emoji = emoji,
            url = url,
            width = obj.intOrNull("width") ?: 512,
            height = obj.intOrNull("height") ?: 512
        )
    }

    fun trimMemoryCaches() {
        val activeId = openChatId
        val trimmed = LinkedHashMap<Long, List<MaxMessage>>()
        for ((cid, list) in _messagesByChat.value) {
            if (cid == activeId) {
                trimmed[cid] = list
            } else if (list.isNotEmpty()) {
                trimmed[cid] = list.takeLast(20)
            }
        }
        _messagesByChat.value = trimmed
    }

    suspend fun fetchSessions(): List<MaxSession> {
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(5_500L)
        }
        val res = sendRequest(MaxOpcode.SESSIONS_INFO, buildJsonObject { })
        val p = res.getOrNull()
        val sessionsArr = p?.arr("sessions")
            ?: p?.arr("devices")
            ?: p?.arr("tokens")
            ?: p?.arr("items")
            ?: p?.arr("clients")
            ?: p?.obj("result")?.arr("sessions")
            ?: p?.obj("result")?.arr("devices")

        val parsed = sessionsArr?.mapIndexedNotNull { idx, el ->
            el.asObjOrNull()?.let { MaxMappers.parseSession(it, idx) }
        }.orEmpty()

        if (parsed.isNotEmpty()) {
            // Ensure stable distinct IDs even if two sessions share a timestamp
            val usedIds = HashSet<Long>()
            val unique = parsed.mapIndexed { idx, s ->
                var uid = s.id
                while (uid == 0L || !usedIds.add(uid)) {
                    uid = uid + 31L + idx.toLong()
                }
                if (uid == s.id) s else s.copy(id = uid)
            }
            return unique.sortedWith(
                compareByDescending<MaxSession> { it.isCurrent }
                    .thenByDescending { it.lastActiveSec }
            )
        }

        if (_authStage.value is MaxAuthStage.Ready || !storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()) {
            val profile = activeProfileForCurrentMode()
            val route = networkRouteLabel()
            return listOf(
                MaxSession(
                    id = deviceId().hashCode().toLong().let { if (it == 0L) 1L else it },
                    clientName = "${profile.deviceName} (flux)",
                    info = "${profile.osVersion} · MAX ${profile.appVersion}",
                    location = route,
                    ip = "",
                    lastActiveSec = platformEpochMillis() / 1000L,
                    isCurrent = true
                )
            )
        }
        return emptyList()
    }

    fun loadSessionsAsync(completion: (List<MaxSession>) -> Unit) {
        scope.launch { completion(fetchSessions()) }
    }

    fun closeSession(sessionId: Long) {
        scope.launch {
            sendRequest(
                MaxOpcode.SESSION_CLOSE,
                buildJsonObject {
                    put("sessionId", JsonPrimitive(sessionId))
                    put("tokenId", JsonPrimitive(sessionId))
                }
            )
        }
    }

    suspend fun closeAllOtherSessions(currentSessionId: Long? = null): Boolean {
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_500L)
        }
        // MAX opcode 97 (SESSION_CLOSE) with empty payload closes all non-current sessions natively.
        val nativeAllRes = sendRequest(MaxOpcode.SESSION_CLOSE, buildJsonObject { })
        if (nativeAllRes.isSuccess) return true

        val sessions = fetchSessions()
        val others = sessions.filter { !it.isCurrent && (currentSessionId == null || it.id != currentSessionId) }
        var allOk = true
        for (session in others) {
            val res = sendRequest(
                MaxOpcode.SESSION_CLOSE,
                buildJsonObject {
                    put("sessionId", JsonPrimitive(session.id))
                    put("tokenId", JsonPrimitive(session.id))
                }
            )
            if (res.isFailure) allOk = false
        }
        return allOk
    }

    fun closeAllOtherSessionsAsync(completion: (Boolean) -> Unit) {
        scope.launch { completion(closeAllOtherSessions()) }
    }

    // --- Bot Inline Callbacks & Bot-Only WebApps ---

    fun sendBotCallback(chatId: Long, messageId: Long, callbackPayload: String) {
        scope.launch {
            val res = sendRequest(
                MaxOpcode.BOT_CALLBACK,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("callbackId", JsonPrimitive("${platformEpochMillis()}"))
                }
            )
            res.onSuccess { p ->
                val alertText = p.str("text") ?: p.str("message") ?: p.str("toast")
                if (!alertText.isNullOrBlank()) {
                    _errors.tryEmit(alertText)
                }
                refreshChatHistory(chatId)
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Бот не ответил на действие")
            }
        }
    }

    fun normalizeSafeWebAppUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        return when {
            lower.startsWith("https://") -> trimmed
            lower.startsWith("http://") -> "https://" + trimmed.substring(7)
            lower.startsWith("javascript:") || lower.startsWith("file:") ||
                lower.startsWith("data:") || lower.startsWith("content:") ||
                lower.startsWith("intent:") -> ""
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> ""
        }
    }

    fun isGenericMaxProfileUrl(url: String): Boolean {
        val trimmed = url.trim().lowercase()
        if (trimmed.isEmpty()) return true
        // Signed Mini App launch URLs with WebAppData are genuine Mini Apps
        if (trimmed.contains("webappdata=")) return false
        val withoutScheme = trimmed.removePrefix("https://").removePrefix("http://")
        val host = withoutScheme.substringBefore("/").substringBefore("?").substringBefore("#")
        return host == "max.ru" || host == "www.max.ru" || host == "web.max.ru"
    }

    private fun updateBotVerifiedWebAppUrl(botUserId: Long, chatId: Long, verifiedUrl: String) {
        if (verifiedUrl.isBlank() || isGenericMaxProfileUrl(verifiedUrl)) return
        if (botUserId > 0L) {
            val existing = usersById[botUserId]
            if (existing != null && existing.webAppUrl != verifiedUrl) {
                usersById[botUserId] = existing.copy(webAppUrl = verifiedUrl)
            }
        }
        var changed = false
        val updated = _chats.value.map { c ->
            if ((chatId != 0L && c.id == chatId) || (botUserId > 0L && c.peerUserId == botUserId)) {
                if (c.webAppUrl != verifiedUrl) {
                    changed = true
                    c.copy(webAppUrl = verifiedUrl)
                } else c
            } else c
        }
        if (changed) {
            _chats.value = updated
            saveCachedSnapshot()
        }
    }

    suspend fun probeBotWebAppUrl(botUserId: Long, chatId: Long) {
        if (botUserId <= 0L || !probedBotWebApps.add(botUserId)) return
        if (!isSocketOpen || !handshakeCompleted) return
        runCatching {
            // 1. Refresh bot profile via CONTACT_INFO in case botInfo/menuButton contains webAppUrl
            hydrateUsersByIds(listOf(botUserId))
            val fromProfile = normalizeSafeWebAppUrl(usersById[botUserId]?.webAppUrl.orEmpty())
            if (fromProfile.isNotBlank() && !isGenericMaxProfileUrl(fromProfile)) {
                updateBotVerifiedWebAppUrl(botUserId, chatId, fromProfile)
                return
            }
            // 2. Ask MAX WEB_APP_INFO (opcode 160) if this bot actually exposes a Mini App
            val resp = sendRequest(
                MaxOpcode.WEB_APP_INFO,
                buildJsonObject {
                    put("botId", JsonPrimitive(botUserId))
                    if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                }
            ).getOrNull() ?: return
            val signedUrl = resp.str("url")
                ?: resp.str("webAppUrl")
                ?: resp.obj("webApp")?.str("url")
            val safeSigned = normalizeSafeWebAppUrl(signedUrl.orEmpty())
            if (safeSigned.isNotBlank() && !isGenericMaxProfileUrl(safeSigned)) {
                updateBotVerifiedWebAppUrl(botUserId, chatId, safeSigned)
            }
        }
    }

    suspend fun requestBotMiniAppUrl(
        botUserId: Long,
        chatId: Long,
        rawUrl: String,
        startParam: String = "",
        platform: String = "android"
    ): String {
        val safeDirect = normalizeSafeWebAppUrl(rawUrl).takeUnless { isGenericMaxProfileUrl(it) }.orEmpty()
        val targetBotId = if (botUserId > 0L) botUserId else {
            _chats.value.firstOrNull { it.id == chatId }?.peerUserId ?: 0L
        }

        // 1. Ask MAX server for a signed Mini App launch URL (#WebAppData=...) via WEB_APP_INFO (opcode 160)
        if (targetBotId > 0L && isSocketOpen && handshakeCompleted) {
            val requestVariants = listOf(
                buildJsonObject {
                    put("botId", JsonPrimitive(targetBotId))
                    if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                    if (startParam.isNotBlank()) put("startParam", JsonPrimitive(startParam))
                    if (safeDirect.isNotBlank()) put("url", JsonPrimitive(safeDirect))
                    put("platform", JsonPrimitive(platform))
                },
                buildJsonObject {
                    put("botId", JsonPrimitive(targetBotId))
                    if (startParam.isNotBlank()) put("startParam", JsonPrimitive(startParam))
                }
            )
            for (req in requestVariants) {
                val resp = sendRequest(MaxOpcode.WEB_APP_INFO, req).getOrNull() ?: continue
                val signedUrl = resp.str("url")
                    ?: resp.str("webAppUrl")
                    ?: resp.obj("webApp")?.str("url")
                val safeSigned = normalizeSafeWebAppUrl(signedUrl.orEmpty())
                val initDataFromResp = resp.str("initData")
                    ?: resp.str("webAppData")
                    ?: resp.str("query")
                    ?: resp.obj("webApp")?.str("initData")
                if (safeSigned.isNotBlank() && !isGenericMaxProfileUrl(safeSigned)) {
                    val finalSigned = if (!initDataFromResp.isNullOrBlank() && !safeSigned.contains("WebAppData=", ignoreCase = true)) {
                        val base = safeSigned.substringBefore("#")
                        "$base#WebAppData=${percentEncodeUrl(initDataFromResp)}&WebAppPlatform=$platform&WebAppVersion=26.37.1"
                    } else {
                        safeSigned
                    }
                    updateBotVerifiedWebAppUrl(targetBotId, chatId, finalSigned)
                    return finalSigned
                }
                if (!initDataFromResp.isNullOrBlank() && safeDirect.isNotBlank()) {
                    val base = safeDirect.substringBefore("#")
                    return "$base#WebAppData=${percentEncodeUrl(initDataFromResp)}&WebAppPlatform=$platform&WebAppVersion=26.37.1"
                }
            }
        }

        // 2. Only return a verified direct Mini App URL — NEVER fabricate https://max.ru/<bot> as a browser!
        if (safeDirect.isNotBlank()) {
            return safeDirect
        }
        val knownBotWebApp = normalizeSafeWebAppUrl(
            usersById[targetBotId]?.webAppUrl
                ?: _chats.value.firstOrNull { it.id == chatId }?.webAppUrl
                ?: ""
        )
        if (knownBotWebApp.isNotBlank() && !isGenericMaxProfileUrl(knownBotWebApp)) {
            return knownBotWebApp
        }
        return ""
    }

    fun requestBotMiniAppUrlAsync(
        botUserId: Long,
        chatId: Long,
        rawUrl: String,
        startParam: String = "",
        platform: String = "ios",
        onComplete: (String) -> Unit
    ) {
        scope.launch {
            val res = runCatching {
                requestBotMiniAppUrl(
                    botUserId = botUserId,
                    chatId = chatId,
                    rawUrl = rawUrl,
                    startParam = startParam,
                    platform = platform
                )
            }.getOrDefault("")
            onComplete(res)
        }
    }

    fun buildBotMiniAppUrl(botUserId: Long, chatId: Long, rawUrl: String): String {
        val safeDirect = normalizeSafeWebAppUrl(rawUrl)
        if (safeDirect.isNotBlank() && !isGenericMaxProfileUrl(safeDirect)) return safeDirect
        val known = normalizeSafeWebAppUrl(
            usersById[botUserId]?.webAppUrl
                ?: _chats.value.firstOrNull { it.id == chatId }?.webAppUrl
                ?: ""
        )
        if (known.isNotBlank() && !isGenericMaxProfileUrl(known)) return known
        return ""
    }

    private fun percentDecodeUrl(encoded: String): String {
        if (!encoded.contains('%') && !encoded.contains('+')) return encoded
        val out = ArrayList<Byte>(encoded.length)
        var i = 0
        while (i < encoded.length) {
            val ch = encoded[i]
            if (ch == '%' && i + 2 < encoded.length) {
                val hi = encoded[i + 1].digitToIntOrNull(16)
                val lo = encoded[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    out.add(((hi shl 4) or lo).toByte())
                    i += 3
                    continue
                }
            }
            val bytes = ch.toString().encodeToByteArray()
            for (b in bytes) out.add(b)
            i++
        }
        return out.toByteArray().decodeToString()
    }

    fun buildMiniAppBridgeConfigJson(
        botUserId: Long,
        chatId: Long,
        url: String,
        isDark: Boolean,
        platform: String = "android",
        primaryHex: String = "#6750A4",
        bgHex: String = if (isDark) "#121318" else "#FFFFFF",
        secondaryBgHex: String = if (isDark) "#1C1E26" else "#F4F5F8",
        textHex: String = if (isDark) "#F3F4F8" else "#121318"
    ): String {
        val me = _currentUser.value
        val chat = _chats.value.firstOrNull { it.id == chatId }
        val hashPart = url.substringAfter("#", "")
        val queryPart = url.substringBefore("#").substringAfter("?", "")
        val rawWebAppDataEncoded = (hashPart.split("&") + queryPart.split("&"))
            .firstOrNull {
                it.startsWith("WebAppData=", ignoreCase = true) ||
                    it.startsWith("tgWebAppData=", ignoreCase = true)
            }
            ?.substringAfter("=")
            .orEmpty()
        val decodedWebAppData = percentDecodeUrl(rawWebAppDataEncoded)
        val startParam = (queryPart.split("&") + hashPart.split("&"))
            .firstOrNull { it.startsWith("startapp=", ignoreCase = true) || it.startsWith("start_param=", ignoreCase = true) }
            ?.substringAfter("=")
            ?.let { percentDecodeUrl(it) }
            .orEmpty()
        val chatTypeStr = when (chat?.kind) {
            MaxChatKind.CHANNEL -> "CHANNEL"
            MaxChatKind.GROUP -> "CHAT"
            else -> "DIALOG"
        }
        val obj = buildJsonObject {
            put("initData", JsonPrimitive(decodedWebAppData))
            put("platform", JsonPrimitive(platform))
            put("version", JsonPrimitive("26.37.1"))
            put("colorScheme", JsonPrimitive(if (isDark) "dark" else "light"))
            put("auth_date", JsonPrimitive(platformEpochMillis() / 1000L))
            put("start_param", JsonPrimitive(startParam))
            put("bot_id", JsonPrimitive(botUserId))
            put("themeParams", buildJsonObject {
                put("bg_color", JsonPrimitive(bgHex))
                put("secondary_bg_color", JsonPrimitive(secondaryBgHex))
                put("text_color", JsonPrimitive(textHex))
                put("button_color", JsonPrimitive(primaryHex))
                put("button_text_color", JsonPrimitive("#FFFFFF"))
                put("link_color", JsonPrimitive(primaryHex))
                put("accent_text_color", JsonPrimitive(primaryHex))
            })
            if (me != null) {
                put("user", buildJsonObject {
                    put("id", JsonPrimitive(me.id))
                    put("first_name", JsonPrimitive(me.firstName))
                    put("last_name", JsonPrimitive(me.lastName))
                    put("username", JsonPrimitive(me.username))
                    put("language_code", JsonPrimitive("ru"))
                    put("photo_url", JsonPrimitive(me.avatarUrl.orEmpty()))
                })
            }
            if (chatId != 0L) {
                put("chat", buildJsonObject {
                    put("id", JsonPrimitive(chatId))
                    put("type", JsonPrimitive(chatTypeStr))
                })
            }
        }
        return obj.toString()
    }

    // --- Direct max.ru / max:// / flux:// Deep Links ---

    suspend fun resolveMaxDeepLink(rawUrl: String): MaxResolvedLink? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()

        if (lower.contains("max.ru/qr") || lower.startsWith("max://qr") || lower.startsWith("flux://qr")) {
            return MaxResolvedLink(kind = "QR", url = trimmed)
        }

        val normalizedPath = when {
            lower.startsWith("https://max.ru/") -> trimmed.substringAfter("max.ru/")
            lower.startsWith("http://max.ru/") -> trimmed.substringAfter("max.ru/")
            lower.startsWith("https://www.max.ru/") -> trimmed.substringAfter("www.max.ru/")
            lower.startsWith("http://www.max.ru/") -> trimmed.substringAfter("www.max.ru/")
            lower.startsWith("https://web.max.ru/") -> trimmed.substringAfter("web.max.ru/")
            lower.startsWith("http://web.max.ru/") -> trimmed.substringAfter("web.max.ru/")
            lower.startsWith("max://") -> trimmed.substringAfter("max://")
            lower.startsWith("flux://") -> trimmed.substringAfter("flux://")
            else -> return MaxResolvedLink(kind = "EXTERNAL", url = trimmed)
        }.trimStart('/').substringBefore("#")

        if (normalizedPath.isEmpty()) return null
        val pathOnly = normalizedPath.substringBefore("?").trimEnd('/')
        val queryPart = normalizedPath.substringAfter("?", "")
        val hasStartApp = queryPart.split("&").any { it.startsWith("startapp", ignoreCase = true) }
        val startAppParam = queryPart.split("&")
            .firstOrNull { it.startsWith("startapp=", ignoreCase = true) }
            ?.substringAfter("=")
            .orEmpty()

        // Join link: max.ru/join/<hash> or max.ru/+<hash>
        if (pathOnly.startsWith("join/", ignoreCase = true) || pathOnly.startsWith("+")) {
            val joinRes = sendRequest(
                MaxOpcode.CHAT_JOIN,
                buildJsonObject { put("link", JsonPrimitive(trimmed)) }
            )
            val myId = _currentUser.value?.id ?: 0L
            val chat = joinRes.getOrNull()?.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }
            if (chat != null) {
                upsertChat(chat)
                return MaxResolvedLink(kind = "CHAT", chatId = chat.id, title = chat.title, url = trimmed)
            }
        }

        // Direct user id: max.ru/u/<id> or max.ru/id<id> or max.ru/chat/<id>
        val directId = when {
            pathOnly.startsWith("u/", ignoreCase = true) -> pathOnly.substringAfter("u/").substringBefore("/").toLongOrNull()
            pathOnly.startsWith("id", ignoreCase = true) -> pathOnly.drop(2).substringBefore("/").toLongOrNull()
            pathOnly.startsWith("chat/", ignoreCase = true) -> pathOnly.substringAfter("chat/").substringBefore("/").toLongOrNull()
            else -> null
        }
        if (directId != null && directId != 0L) {
            val existingChat = _chats.value.firstOrNull { it.id == directId || it.peerUserId == directId }
            val openedId = existingChat?.id ?: openOrCreateDialog(directId)
            return MaxResolvedLink(kind = "CHAT", chatId = openedId, userId = directId, title = existingChat?.title ?: "", url = trimmed)
        }

        // Username / channel / bot slug: max.ru/<slug> — ALWAYS resolve to native Flux chat!
        // Only launch Mini App if ?startapp is present AND the bot actually has a verified real Mini App URL.
        val slug = pathOnly.substringBefore("/").removePrefix("@")
        if (slug.isNotEmpty() && !slug.equals("app", ignoreCase = true)) {
            val localMatch = _chats.value.firstOrNull { chat ->
                val peerUsername = chat.peerUserId?.let { usersById[it]?.username }
                peerUsername.equals(slug, ignoreCase = true) ||
                    chat.inviteLink.contains(slug, ignoreCase = true) ||
                    chat.title.equals(slug, ignoreCase = true)
            }
            if (localMatch != null) {
                if (hasStartApp && localMatch.kind == MaxChatKind.BOT) {
                    val realAppUrl = requestBotMiniAppUrl(localMatch.peerUserId ?: 0L, localMatch.id, "", startAppParam)
                    if (realAppUrl.isNotBlank()) {
                        return MaxResolvedLink(kind = "WEB_APP", chatId = localMatch.id, userId = localMatch.peerUserId, title = localMatch.title, url = realAppUrl)
                    }
                }
                return MaxResolvedLink(kind = "CHAT", chatId = localMatch.id, title = localMatch.title, url = trimmed)
            }
            val found = searchChatsAndUsers(slug).firstOrNull()
            if (found != null) {
                val targetChatId = if (found.kind == MaxChatKind.DIALOG || found.kind == MaxChatKind.BOT) {
                    openOrCreateDialog(found.peerUserId ?: found.id) ?: found.id
                } else {
                    upsertChat(found)
                    found.id
                }
                if (hasStartApp && found.kind == MaxChatKind.BOT) {
                    val realAppUrl = requestBotMiniAppUrl(found.peerUserId ?: 0L, targetChatId, "", startAppParam)
                    if (realAppUrl.isNotBlank()) {
                        return MaxResolvedLink(kind = "WEB_APP", chatId = targetChatId, userId = found.peerUserId, title = found.title, url = realAppUrl)
                    }
                }
                return MaxResolvedLink(kind = "CHAT", chatId = targetChatId, title = found.title, url = trimmed)
            }
        }

        return MaxResolvedLink(kind = "EXTERNAL", url = trimmed)
    }

    fun resolveMaxDeepLinkAsync(rawUrl: String, completion: (MaxResolvedLink?) -> Unit) {
        scope.launch { completion(resolveMaxDeepLink(rawUrl)) }
    }

    // --- Background Worker One-Shot Sync ---

    suspend fun syncNowOnce(): Boolean {
        if (!started) {
            start(activeSlotPrefix)
        }
        if (!handshakeCompleted) {
            ensureHandshakeReady(preferMobileTcp = true, maxWaitMs = 10_000L)
        }
        if (!handshakeCompleted) return false
        val savedToken = storage.getString(slotKey(KEY_AUTH_TOKEN))
        if (savedToken.isNullOrBlank()) return false
        if (_authStage.value !is MaxAuthStage.Ready) {
            performTokenLogin(savedToken)
        } else {
            refreshChats()
        }
        return handshakeCompleted
    }

    // --- Calls (Native MAX Opcode 158/137 + Calls API + Signaling WebSocket — NEVER uses chat messages) ---

    private fun buildWs2InternalParamsJson(): String = buildJsonObject {
        put("platform", JsonPrimitive("ANDROID"))
        put("sdkVersion", JsonPrimitive("0.2.1.3"))
        put("clientAppKey", JsonPrimitive("CGPGAGLGDIHBABABA"))
        put("deviceId", JsonPrimitive(deviceId()))
        put("protocolVersion", JsonPrimitive(5))
        put("onlyAdminCanRecord", JsonPrimitive(false))
        put("isWaitForAdminEnabled", JsonPrimitive(false))
        put("hexCapability", JsonPrimitive("3c03f"))
    }.toString()

    private fun appendQueryParams(baseUrl: String, params: List<Pair<String, String>>): String {
        val sb = StringBuilder(baseUrl)
        var hasQuery = baseUrl.contains('?')
        for ((k, v) in params) {
            if (baseUrl.contains("?$k=") || baseUrl.contains("&$k=")) continue
            sb.append(if (hasQuery) '&' else '?')
            hasQuery = true
            sb.append(percentEncodeUrl(k))
            sb.append('=')
            sb.append(percentEncodeUrl(v))
        }
        return sb.toString()
    }

    private fun buildOutgoingWs2Url(endpoint: String): String = appendQueryParams(
        endpoint,
        listOf(
            "version" to "5",
            "capabilities" to "3c03f",
            "device" to "Flux",
            "platform" to "ANDROID",
            "clientType" to "ONE_ME",
            "appVersion" to "sdk-0.1.16.4",
            "osVersion" to "36",
            "tgt" to "start"
        )
    )

    private fun buildIncomingWs2Url(
        wsEndpoint: String,
        callsUserId: Long,
        conversationId: String,
        token: String
    ): String = appendQueryParams(
        wsEndpoint,
        listOf(
            "userId" to callsUserId.toString(),
            "entityType" to "USER",
            "conversationId" to conversationId,
            "token" to token,
            "version" to "5",
            "capabilities" to "3c03f",
            "device" to "Flux",
            "platform" to "ANDROID",
            "clientType" to "ONE_ME",
            "appVersion" to "sdk-0.1.16.4",
            "osVersion" to "36"
        )
    )

    private fun parseCallerParamsObject(payload: JsonObject): JsonObject? {
        for (key in listOf("internalCallerParams", "internalParams")) {
            payload.obj(key)?.let { return it }
            val raw = payload.str(key)
            if (!raw.isNullOrBlank() && raw.trimStart().startsWith("{")) {
                runCatching { MaxPacketCodec.json.parseToJsonElement(raw).asObjOrNull() }.getOrNull()?.let { return it }
            }
        }
        return null
    }

    fun startCall(peerUserId: Long, peerName: String, peerAvatarUrl: String?, isVideo: Boolean) {
        closeCallSignalingSocket()
        pendingCallSignalingFrames.clear()
        val callId = platformRandomUuid()
        activeCallConversationId = callId
        activeCallSessionKey = ""
        activeCallSelfCallsUserId = 0L
        activeCallPeerCallsUserId = peerUserId
        activeCallPeerDeviceIdx = 0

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
            if (!isSocketOpen || !handshakeCompleted) {
                waitUntilConnected(5_500L)
            }
            if (!isSocketOpen) {
                failActiveCall(callId, "Нет соединения с сервером MAX")
                return@launch
            }

            var tokenErrorDetail = ""
            var callToken = ""
            var signalingWsUrl = ""
            var joinLink = ""
            var iceServers = emptyList<MaxIceServerConfig>()

            // 1. Primary (Komet/kolibri verified!): VIDEO_CHAT_START_ACTIVE (opcode 78)
            val vchatRes = sendRequest(
                MaxOpcode.VIDEO_CHAT_START_ACTIVE,
                buildJsonObject {
                    put("conversationId", JsonPrimitive(callId))
                    put("calleeIds", buildJsonArray { add(JsonPrimitive(peerUserId)) })
                    put("internalParams", JsonPrimitive(buildWs2InternalParamsJson()))
                    put("isVideo", JsonPrimitive(isVideo))
                }
            )
            val vchatPayload = vchatRes.getOrNull()
            if (vchatPayload != null) {
                vchatPayload.str("conversationId")?.takeIf { it.isNotBlank() }?.let { activeCallConversationId = it }
                joinLink = vchatPayload.str("joinLink") ?: vchatPayload.str("url").orEmpty()
                val callerParams = parseCallerParamsObject(vchatPayload)
                val rawEndpoint = callerParams?.str("endpoint")
                    ?: vchatPayload.str("endpoint")
                    ?: vchatPayload.str("wssUrl")
                    ?: ""
                if (rawEndpoint.startsWith("ws", ignoreCase = true)) {
                    signalingWsUrl = buildOutgoingWs2Url(rawEndpoint)
                }
                val idObj = callerParams?.obj("id")
                val internalId = idObj?.longOrNull("internal") ?: 0L
                val externalId = idObj?.longOrNull("external") ?: 0L
                if (internalId > 0L) activeCallSelfCallsUserId = internalId
                if (externalId > 0L) activeCallPeerCallsUserId = externalId
                val vcpObj = decodeVcpPayload(vchatPayload.str("vcp") ?: callerParams?.str("vcp"))
                iceServers = (extractIceServers(vchatPayload) +
                    (callerParams?.let { extractIceServers(it) } ?: emptyList()) +
                    (vcpObj?.let { extractIceServers(it) } ?: emptyList())).distinct()
            } else {
                tokenErrorDetail = vchatRes.exceptionOrNull()?.message.orEmpty()
            }

            // 2. Fallback: Legacy CALL_TOKEN (opcode 158) + Calls API if opcode 78 returned no ws2 endpoint
            if (signalingWsUrl.isBlank()) {
                val tokenRes1 = sendRequest(MaxOpcode.CALL_TOKEN, buildJsonObject { })
                var tokenPayload = tokenRes1.getOrNull()
                if (tokenPayload == null || (tokenPayload.str("token").isNullOrBlank() && tokenPayload.str("endpoint").isNullOrBlank())) {
                    val tokenRes2 = sendRequest(
                        MaxOpcode.CALL_TOKEN,
                        buildJsonObject {
                            put("userId", JsonPrimitive(peerUserId))
                            put("isVideo", JsonPrimitive(isVideo))
                        }
                    )
                    tokenPayload = tokenRes2.getOrNull() ?: tokenPayload
                    if (tokenPayload == null && tokenErrorDetail.isBlank()) {
                        tokenErrorDetail = tokenRes2.exceptionOrNull()?.message
                            ?: tokenRes1.exceptionOrNull()?.message
                            ?: ""
                    }
                }
                callToken = tokenPayload?.str("token")
                    ?: tokenPayload?.str("callToken")
                    ?: tokenPayload?.str("accessToken")
                    ?: ""
                val callsApiBase = tokenPayload?.str("apiEndpoint")
                    ?.takeIf { it.startsWith("http", ignoreCase = true) }
                    ?: tokenPayload?.str("endpoint")
                        ?.takeIf { it.startsWith("http", ignoreCase = true) }
                    ?: serverCallsApiUrl
                val callsAppKey = tokenPayload?.str("applicationKey")
                    ?: tokenPayload?.str("appKey")
                    ?: tokenPayload?.str("apiKey")
                    ?: serverCallsAppKey
                val wsDirect = tokenPayload?.str("endpoint")
                    ?.takeIf { it.startsWith("ws", ignoreCase = true) }
                    ?: tokenPayload?.str("wssUrl")
                    ?: ""
                if (wsDirect.isNotBlank()) {
                    signalingWsUrl = buildOutgoingWs2Url(wsDirect)
                }
                if (joinLink.isBlank()) {
                    joinLink = tokenPayload?.str("joinLink") ?: tokenPayload?.str("url").orEmpty()
                }
                if (iceServers.isEmpty() && tokenPayload != null) {
                    iceServers = extractIceServers(tokenPayload)
                }
                if (signalingWsUrl.isBlank() && callToken.isNotBlank()) {
                    val callsResult = startNativeCallsApiConversation(
                        apiBaseUrl = callsApiBase,
                        applicationKey = callsAppKey,
                        callToken = callToken,
                        conversationId = activeCallConversationId,
                        peerUserId = peerUserId,
                        isVideo = isVideo
                    )
                    if (callsResult != null) {
                        if (callsResult.endpointUrl.isNotBlank()) signalingWsUrl = buildOutgoingWs2Url(callsResult.endpointUrl)
                        if (callsResult.joinLink.isNotBlank()) joinLink = callsResult.joinLink
                        if (callsResult.conversationId.isNotBlank()) activeCallConversationId = callsResult.conversationId
                        if (callsResult.sessionKey.isNotBlank()) activeCallSessionKey = callsResult.sessionKey
                        if (callsResult.iceServers.isNotEmpty()) iceServers = callsResult.iceServers
                        if (!callsResult.errorMessage.isNullOrBlank() && signalingWsUrl.isBlank()) {
                            tokenErrorDetail = callsResult.errorMessage
                        }
                    }
                }
            }

            val cur = _activeCall.value
            if (cur == null || cur.callId != callId || cur.phase == MaxCallPhase.ENDED) return@launch

            if (signalingWsUrl.isBlank()) {
                val reason = if (tokenErrorDetail.isNotBlank()) {
                    "Не удалось начать звонок MAX: $tokenErrorDetail"
                } else {
                    "Сервер звонков MAX недоступен. Проверьте сеть."
                }
                failActiveCall(callId, reason)
                return@launch
            }

            _activeCall.value = cur.copy(
                callToken = callToken,
                joinLink = joinLink,
                endpointUrl = signalingWsUrl,
                iceServers = iceServers
            )
            connectCallSignalingSocket(
                wsUrl = signalingWsUrl,
                callId = callId,
                peerUserId = peerUserId,
                isVideo = isVideo,
                isOutgoing = true
            )
        }
    }

    private data class NativeCallsStartResult(
        val conversationId: String = "",
        val endpointUrl: String = "",
        val joinLink: String = "",
        val sessionKey: String = "",
        val iceServers: List<MaxIceServerConfig> = emptyList(),
        val errorMessage: String? = null
    )

    private fun computeOkApiSignature(
        params: List<Pair<String, String>>,
        secretKey: String,
        includeSessionKey: Boolean = false
    ): String {
        val base = params
            .filter { (k, _) ->
                k != "sig" && k != "access_token" && (includeSessionKey || k != "session_key")
            }
            .sortedBy { it.first }
            .joinToString("") { (k, v) -> "$k=$v" } + secretKey
        return pureMd5Hex(base)
    }

    /** Pure-Kotlin RFC 1321 MD5 for KMP (Android + iOS) without JVM java.security dependencies. */
    private fun pureMd5Hex(input: String): String {
        val msg = input.encodeToByteArray()
        val msgLen = msg.size
        val numBlocks = ((msgLen + 8) ushr 6) + 1
        val totalLen = numBlocks shl 6
        val padded = ByteArray(totalLen)
        msg.copyInto(padded)
        padded[msgLen] = 0x80.toByte()
        val bitLen = msgLen.toLong() * 8L
        for (i in 0 until 8) {
            padded[totalLen - 8 + i] = ((bitLen ushr (8 * i)) and 0xFFL).toByte()
        }

        var a0 = 0x67452301
        var b0 = -0x10325477
        var c0 = -0x67452302
        var d0 = 0x10325476

        val shifts = intArrayOf(
            7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
            5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
            4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
            6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21
        )
        val table = intArrayOf(
            -0x28955b88, -0x173848aa, 0x242070db, -0x3e423112, -0xa83f051, 0x4787c62a, -0x57cfb9ed, -0x2b96aff,
            0x698098d8, -0x74bb0851, -0xa44f, -0x76a32842, 0x6b901122, -0x2678e6d, -0x5986bc72, 0x49b40821,
            -0x9e1da9e, -0x3fbf4cc0, 0x265e5a51, -0x16493856, -0x29d0efa3, 0x02441453, -0x275e197f, -0x182c0438,
            0x21e1cde6, -0x3cc8f82a, -0xb2af279, 0x455a14ed, -0x561c16fb, -0x3105c08, 0x676f02d9, -0x72d5b376,
            -0x5c6be, -0x788e097f, 0x6d9d6122, -0x21ac7f4, -0x5b4115bc, 0x4bdecfa9, -0x944b4a0, -0x41404390,
            0x289b7ec6, -0x155ed806, -0x2b10cf7b, 0x04881d05, -0x262b2fc7, -0x1924661b, 0x1fa27cf8, -0x3b53a99b,
            -0xbd6ddbc, 0x432aff97, -0x546bdc59, -0x36c5fc7, 0x655b59c3, -0x70f3336e, -0x100b83, -0x7a7ba22f,
            0x6fa87e4f, -0x1d31920, -0x5cfebcec, 0x4e0811a1, -0x8ac817e, -0x42c50dcb, 0x2ad7d2bb, -0x14792c6f
        )

        val chunk = IntArray(16)
        for (block in 0 until numBlocks) {
            val baseOff = block shl 6
            for (j in 0 until 16) {
                val idx = baseOff + (j shl 2)
                chunk[j] = (padded[idx].toInt() and 0xFF) or
                    ((padded[idx + 1].toInt() and 0xFF) shl 8) or
                    ((padded[idx + 2].toInt() and 0xFF) shl 16) or
                    ((padded[idx + 3].toInt() and 0xFF) shl 24)
            }
            var a = a0
            var b = b0
            var c = c0
            var d = d0
            for (i in 0 until 64) {
                val f: Int
                val g: Int
                when {
                    i < 16 -> {
                        f = (b and c) or (b.inv() and d)
                        g = i
                    }
                    i < 32 -> {
                        f = (d and b) or (d.inv() and c)
                        g = (5 * i + 1) and 15
                    }
                    i < 48 -> {
                        f = b xor c xor d
                        g = (3 * i + 5) and 15
                    }
                    else -> {
                        f = c xor (b or d.inv())
                        g = (7 * i) and 15
                    }
                }
                val temp = d
                d = c
                c = b
                val sum = a + f + table[i] + chunk[g]
                val s = shifts[i]
                b = b + ((sum shl s) or (sum ushr (32 - s)))
                a = temp
            }
            a0 += a
            b0 += b
            c0 += c
            d0 += d
        }

        val hex = "0123456789abcdef"
        val out = CharArray(32)
        val state = intArrayOf(a0, b0, c0, d0)
        var pos = 0
        for (word in state) {
            for (byteIdx in 0 until 4) {
                val byteVal = (word ushr (byteIdx * 8)) and 0xFF
                out[pos++] = hex[byteVal ushr 4]
                out[pos++] = hex[byteVal and 0x0F]
            }
        }
        return out.concatToString()
    }

    private suspend fun startNativeCallsApiConversation(
        apiBaseUrl: String,
        applicationKey: String,
        callToken: String,
        conversationId: String,
        peerUserId: Long,
        isVideo: Boolean
    ): NativeCallsStartResult? {
        val headers = mapOf(
            "Content-Type" to "application/x-www-form-urlencoded; charset=utf-8",
            "Origin" to MaxEndpoints.ORIGIN,
            "User-Agent" to activeProfileForCurrentMode().headerUserAgent
        )
        val fbUrl = if (apiBaseUrl.contains("/fb.do")) apiBaseUrl else "${apiBaseUrl.trimEnd('/')}/fb.do"
        val devId = deviceId()
        val sessionDataJson = buildJsonObject {
            put("device_id", JsonPrimitive(devId))
            put("client_type", JsonPrimitive("SDK_ANDROID"))
            put("client_version", JsonPrimitive("1.1"))
            put("version", JsonPrimitive(2))
            put("auth_token", JsonPrimitive(callToken))
            put("token", JsonPrimitive(callToken))
        }.toString()

        // Step A: Prefer authenticated auth.loginByToken (required to ring a callee_id), fallback to auth.anonymLogin
        suspend fun tryCallsAuth(methodName: String, targetUrl: String): JsonObject? {
            val params = listOf(
                "application_key" to applicationKey,
                "method" to methodName,
                "format" to "JSON",
                "session_data" to sessionDataJson,
                "token" to callToken,
                "device_id" to devId
            )
            val raw = platformHttpPostJson(targetUrl, buildFormUrlEncoded(params), headers) ?: return null
            return runCatching { MaxPacketCodec.json.parseToJsonElement(raw).asObjOrNull() }.getOrNull()
        }

        var activeFbUrl = fbUrl
        var loginObj = tryCallsAuth("auth.loginByToken", activeFbUrl)
        if (loginObj?.str("session_key").isNullOrBlank() && loginObj?.str("sessionKey").isNullOrBlank()) {
            val anonObj = tryCallsAuth("auth.anonymLogin", activeFbUrl)
            if (anonObj != null && (!anonObj.str("session_key").isNullOrBlank() || !anonObj.str("sessionKey").isNullOrBlank())) {
                loginObj = anonObj
            } else if (activeFbUrl != "https://calls.okcdn.ru/fb.do") {
                activeFbUrl = "https://calls.okcdn.ru/fb.do"
                loginObj = tryCallsAuth("auth.loginByToken", activeFbUrl) ?: tryCallsAuth("auth.anonymLogin", activeFbUrl) ?: loginObj
            }
        }
        val sessionKey = loginObj?.str("session_key")
            ?: loginObj?.str("sessionKey")
            ?: loginObj?.str("token")
            ?: ""
        val sessionSecretKey = loginObj?.str("session_secret_key")
            ?: loginObj?.str("sessionSecretKey")
            ?: ""
        if (sessionKey.isBlank()) {
            val errMsg = loginObj?.str("error_msg") ?: loginObj?.str("error_data") ?: "Нет ответа от сервера звонков MAX"
            return NativeCallsStartResult(errorMessage = errMsg)
        }

        // Step B: signed vchat.startConversation to initiate real MAX call & obtain WSS endpoint + STUN/TURN
        val chatId = _chats.value.firstOrNull { it.peerUserId == peerUserId }?.id
        val startPayloadJson = buildJsonObject {
            put("isVideo", JsonPrimitive(isVideo))
            if (chatId != null) put("chatId", JsonPrimitive(chatId))
        }.toString()

        suspend fun invokeStartConversation(includeSessionKeyInSig: Boolean, includeCalleeVariants: Boolean): JsonObject? {
            val baseParams = mutableListOf(
                "application_key" to applicationKey,
                "format" to "JSON",
                "method" to "vchat.startConversation",
                "session_key" to sessionKey,
                "conversation_id" to conversationId,
                "is_video" to if (isVideo) "true" else "false",
                "payload" to startPayloadJson
            )
            if (includeCalleeVariants) {
                baseParams.add("callee_id" to peerUserId.toString())
                baseParams.add("opponent_id" to peerUserId.toString())
                if (chatId != null) baseParams.add("chat_id" to chatId.toString())
            } else {
                baseParams.add("callee_id" to peerUserId.toString())
            }
            if (sessionSecretKey.isNotBlank()) {
                val sig = computeOkApiSignature(baseParams, sessionSecretKey, includeSessionKey = includeSessionKeyInSig)
                baseParams.add("sig" to sig)
            }
            val raw = platformHttpPostJson(activeFbUrl, buildFormUrlEncoded(baseParams), headers) ?: return null
            return runCatching { MaxPacketCodec.json.parseToJsonElement(raw).asObjOrNull() }.getOrNull()
        }

        var startObj = invokeStartConversation(includeSessionKeyInSig = false, includeCalleeVariants = false)
            ?: return NativeCallsStartResult(errorMessage = "Нет ответа vchat.startConversation")
        if (startObj.intOrNull("error_code") == 104 && sessionSecretKey.isNotBlank()) {
            startObj = invokeStartConversation(includeSessionKeyInSig = true, includeCalleeVariants = false) ?: startObj
        }
        if (startObj.str("endpoint").isNullOrBlank() && startObj.str("wssUrl").isNullOrBlank() && startObj.obj("conversation")?.str("endpoint").isNullOrBlank()) {
            val altObj = invokeStartConversation(includeSessionKeyInSig = false, includeCalleeVariants = true)
            if (altObj != null && (!altObj.str("endpoint").isNullOrBlank() || !altObj.str("wssUrl").isNullOrBlank())) {
                startObj = altObj
            }
        }

        val endpoint = startObj.str("endpoint")
            ?: startObj.str("wssUrl")
            ?: startObj.obj("conversation")?.str("endpoint")
            ?: ""
        val joinLink = startObj.str("join_link")
            ?: startObj.str("joinLink")
            ?: startObj.obj("conversation")?.str("join_link")
            ?: ""
        val resolvedConvId = startObj.str("conversation_id")
            ?: startObj.str("conversationId")
            ?: conversationId
        val iceServers = extractIceServers(startObj)
        val apiErr = if (endpoint.isBlank()) {
            startObj.str("error_msg") ?: startObj.str("error_data")
        } else null

        return NativeCallsStartResult(
            conversationId = resolvedConvId,
            endpointUrl = endpoint,
            joinLink = joinLink,
            sessionKey = sessionKey,
            iceServers = iceServers,
            errorMessage = apiErr
        )
    }

    private fun connectCallSignalingSocket(
        wsUrl: String,
        callId: String,
        peerUserId: Long,
        isVideo: Boolean,
        isOutgoing: Boolean
    ) {
        closeCallSignalingSocket()
        if (wsUrl.isBlank()) return
        val ws = PlatformWebSocket()
        callSignalingWs = ws
        isCallSignalingWsOpen = false
        callSignalingSeq = 0

        ws.connect(
            url = wsUrl,
            origin = MaxEndpoints.ORIGIN,
            userAgent = "okhttp/4.12.0",
            listener = object : MaxWebSocketListener {
                override fun onOpen() {
                    scope.launch {
                        if (callSignalingWs !== ws) return@launch
                        isCallSignalingWsOpen = true
                        if (!isOutgoing) {
                            sendSignalingCommand(
                                buildJsonObject {
                                    put("command", JsonPrimitive("accept-call"))
                                    put("sequence", JsonPrimitive(++callSignalingSeq))
                                    put("mediaSettings", buildJsonObject {
                                        put("isVideoEnabled", JsonPrimitive(isVideo))
                                        put("isAudioEnabled", JsonPrimitive(true))
                                        put("isScreenSharingEnabled", JsonPrimitive(false))
                                        put("isAnimojiEnabled", JsonPrimitive(false))
                                    })
                                }.toString()
                            )
                        }
                        val queued = pendingCallSignalingFrames.toList()
                        pendingCallSignalingFrames.clear()
                        queued.forEach { frame -> ws.send(frame) }
                    }
                }

                override fun onMessage(text: String) {
                    scope.launch {
                        if (callSignalingWs !== ws) return@launch
                        // Komet/kolibri ws2 keepalive: server sends plain text "ping", expects plain text "pong"
                        if (text.trim() == "ping") {
                            ws.send("pong")
                            return@launch
                        }
                        handleCallSignalingWsMessage(text, callId, peerUserId, isVideo)
                    }
                }

                override fun onClosed(reason: String?) {
                    scope.launch {
                        if (callSignalingWs !== ws) return@launch
                        isCallSignalingWsOpen = false
                    }
                }

                override fun onFailure(error: String) {
                    scope.launch {
                        if (callSignalingWs !== ws) return@launch
                        isCallSignalingWsOpen = false
                        val cur = _activeCall.value
                        if (cur != null && cur.callId == callId && cur.phase != MaxCallPhase.ACTIVE && cur.phase != MaxCallPhase.ENDED) {
                            failActiveCall(callId, "Сбой канала звонка MAX")
                        }
                    }
                }
            }
        )
    }

    private fun sendSignalingCommand(jsonText: String) {
        val ws = callSignalingWs
        if (ws != null && isCallSignalingWsOpen) {
            ws.send(jsonText)
        } else {
            if (pendingCallSignalingFrames.size < 32) {
                pendingCallSignalingFrames.add(jsonText)
            }
        }
    }

    private fun captureRemoteParticipantFromWs2(obj: JsonObject, callId: String) {
        val selfId = activeCallSelfCallsUserId
        fun inspectParticipant(p: JsonObject) {
            val pid = p.longOrNull("id") ?: p.longOrNull("participantId") ?: 0L
            if (pid > 0L && pid != selfId) {
                activeCallPeerCallsUserId = pid
                val devIdxs = p.arr("responderDeviceIdxs")
                val firstIdx = devIdxs?.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull?.toIntOrNull() }.getOrNull() }
                    ?: p.intOrNull("deviceIdx")
                if (firstIdx != null) {
                    activeCallPeerDeviceIdx = firstIdx
                }
                val ms = p.obj("mediaSettings") ?: p.obj("mediaOptions")
                val remoteVid = ms?.boolOrNull("isVideoEnabled") ?: ms?.boolOrNull("video")
                if (remoteVid != null) {
                    val cur = _activeCall.value
                    if (cur != null && cur.callId == callId && cur.remoteVideoEnabled != remoteVid) {
                        _activeCall.value = cur.copy(remoteVideoEnabled = remoteVid)
                    }
                }
            }
        }
        val directPid = obj.longOrNull("participantId") ?: 0L
        if (directPid > 0L && directPid != selfId) {
            activeCallPeerCallsUserId = directPid
            obj.intOrNull("deviceIdx")?.let { activeCallPeerDeviceIdx = it }
            val ms = obj.obj("mediaSettings") ?: obj.obj("mediaOptions")
            val remoteVid = ms?.boolOrNull("isVideoEnabled") ?: ms?.boolOrNull("video")
            if (remoteVid != null) {
                val cur = _activeCall.value
                if (cur != null && cur.callId == callId && cur.remoteVideoEnabled != remoteVid) {
                    _activeCall.value = cur.copy(remoteVideoEnabled = remoteVid)
                }
            }
        }
        obj.obj("participant")?.let { inspectParticipant(it) }
        obj.arr("participants")?.forEach { el -> el.asObjOrNull()?.let { inspectParticipant(it) } }
        obj.obj("conversation")?.arr("participants")?.forEach { el -> el.asObjOrNull()?.let { inspectParticipant(it) } }
    }

    fun sendCallMediaSettings(isVideoEnabled: Boolean, isAudioEnabled: Boolean) {
        val frameJson = buildJsonObject {
            put("command", JsonPrimitive("change-media-settings"))
            put("sequence", JsonPrimitive(++callSignalingSeq))
            put("mediaSettings", buildJsonObject {
                put("isVideoEnabled", JsonPrimitive(isVideoEnabled))
                put("isAudioEnabled", JsonPrimitive(isAudioEnabled))
                put("isScreenSharingEnabled", JsonPrimitive(false))
                put("isAnimojiEnabled", JsonPrimitive(false))
            })
        }.toString()
        sendSignalingCommand(frameJson)
    }

    private fun handleCallSignalingWsMessage(
        rawText: String,
        callId: String,
        peerUserId: Long,
        isVideo: Boolean
    ) {
        val obj = runCatching { MaxPacketCodec.json.parseToJsonElement(rawText).asObjOrNull() }.getOrNull()
            ?: return
        val notif = (obj.str("notification") ?: obj.str("type") ?: "").lowercase()
        val data = obj.obj("data") ?: obj

        when (notif) {
            "ping" -> {
                callSignalingWs?.send("pong")
            }
            "connection", "registered", "registered-peer" -> {
                captureRemoteParticipantFromWs2(obj, callId)
                val conv = obj.obj("conversation")
                val convParams = conv?.obj("params") ?: obj.obj("conversationParams")
                val extraIce = (extractIceServers(obj) +
                    (conv?.let { extractIceServers(it) } ?: emptyList()) +
                    (convParams?.let { extractIceServers(it) } ?: emptyList())).distinct()
                val cur = _activeCall.value
                if (cur != null && cur.callId == callId && extraIce.isNotEmpty()) {
                    _activeCall.value = cur.copy(iceServers = (cur.iceServers + extraIce).distinct())
                }
            }
            "accepted-call", "participant-joined", "participant-added" -> {
                captureRemoteParticipantFromWs2(obj, callId)
                val cur = _activeCall.value
                if (cur != null && cur.callId == callId && cur.phase == MaxCallPhase.OUTGOING_RINGING) {
                    _activeCall.value = cur.copy(phase = MaxCallPhase.CONNECTING)
                }
            }
            "media-settings-changed", "participant-updated", "change-media-settings", "media-options-changed" -> {
                captureRemoteParticipantFromWs2(obj, callId)
            }
            "hungup", "hangup", "closed-conversation", "call-ended" -> {
                val cur = _activeCall.value
                if (cur != null && cur.callId == callId) {
                    closeCallSignalingSocket()
                    recordCallToHistory(cur, missed = cur.phase == MaxCallPhase.INCOMING_RINGING)
                    _activeCall.value = cur.copy(phase = MaxCallPhase.ENDED)
                    _callSignals.tryEmit(
                        MaxCallSignal(callId = callId, fromUserId = peerUserId, kind = "HANGUP", isVideo = isVideo)
                    )
                    scope.launch {
                        delay(900L)
                        if (_activeCall.value?.callId == callId) {
                            _activeCall.value = null
                        }
                    }
                }
            }
            "transmitted-data", "custom-data", "offer", "answer", "ice-candidate" -> {
                captureRemoteParticipantFromWs2(obj, callId)
                val sdpObj = data.obj("sdp")
                val innerType = (sdpObj?.str("type") ?: data.str("type") ?: notif).lowercase()
                val sdp = sdpObj?.str("sdp") ?: data.str("sdp") ?: ""
                val candObj = data.obj("candidate") ?: data
                val candStr = candObj.str("candidate") ?: data.str("iceCandidate") ?: ""
                val sdpMid = candObj.str("sdpMid") ?: data.str("sdpMid") ?: "0"
                val sdpMLineIdx = candObj.intOrNull("sdpMLineIndex") ?: data.intOrNull("sdpMLineIndex") ?: 0

                when {
                    innerType == "offer" && sdp.isNotBlank() -> {
                        val sig = MaxCallSignal(
                            callId = callId,
                            fromUserId = peerUserId,
                            kind = "OFFER",
                            isVideo = isVideo,
                            sdp = sdp
                        )
                        pendingIncomingCallOffers[callId] = sig
                        _callSignals.tryEmit(sig)
                    }
                    innerType == "answer" && sdp.isNotBlank() -> {
                        val cur = _activeCall.value
                        if (cur != null && cur.callId == callId && cur.phase != MaxCallPhase.ACTIVE) {
                            _activeCall.value = cur.copy(phase = MaxCallPhase.CONNECTING)
                        }
                        _callSignals.tryEmit(
                            MaxCallSignal(
                                callId = callId,
                                fromUserId = peerUserId,
                                kind = "ANSWER",
                                isVideo = isVideo,
                                sdp = sdp
                            )
                        )
                    }
                    candStr.isNotBlank() -> {
                        _callSignals.tryEmit(
                            MaxCallSignal(
                                callId = callId,
                                fromUserId = peerUserId,
                                kind = "ICE",
                                isVideo = isVideo,
                                iceCandidate = candStr,
                                iceSdpMid = sdpMid,
                                iceSdpMLineIndex = sdpMLineIdx
                            )
                        )
                    }
                }
            }
        }
    }

    private fun closeCallSignalingSocket() {
        isCallSignalingWsOpen = false
        pendingCallSignalingFrames.clear()
        runCatching { callSignalingWs?.close() }
        callSignalingWs = null
    }

    private fun failActiveCall(callId: String, message: String) {
        closeCallSignalingSocket()
        _errors.tryEmit(message)
        val cur = _activeCall.value
        if (cur != null && cur.callId == callId) {
            _activeCall.value = cur.copy(phase = MaxCallPhase.ENDED, errorMessage = message)
            scope.launch {
                delay(2_200L)
                if (_activeCall.value?.callId == callId) {
                    _activeCall.value = null
                }
            }
        }
    }

    /**
     * Sends WebRTC SDP/ICE/Hangup strictly over the dedicated MAX ws2 Signaling WebSocket
     * using exact Komet/kolibri command formats. NEVER sends hidden or visible messages into any chat!
     */
    fun sendCallSignal(peerUserId: Long, signal: MaxCallSignal) {
        if (signal.callId.isBlank()) return
        val targetParticipantId = if (activeCallPeerCallsUserId > 0L) activeCallPeerCallsUserId else peerUserId
        val frameJson = when (signal.kind.uppercase()) {
            "OFFER" -> buildJsonObject {
                put("command", JsonPrimitive("transmit-data"))
                put("sequence", JsonPrimitive(++callSignalingSeq))
                put("participantId", JsonPrimitive(targetParticipantId))
                put("participantType", JsonPrimitive("USER"))
                put("deviceIdx", JsonPrimitive(activeCallPeerDeviceIdx))
                put("capabilities", JsonPrimitive("3c03f"))
                put("data", buildJsonObject {
                    put("sdp", buildJsonObject {
                        put("type", JsonPrimitive("offer"))
                        put("sdp", JsonPrimitive(signal.sdp))
                    })
                })
            }.toString()
            "ANSWER" -> buildJsonObject {
                put("command", JsonPrimitive("transmit-data"))
                put("sequence", JsonPrimitive(++callSignalingSeq))
                put("participantId", JsonPrimitive(targetParticipantId))
                put("participantType", JsonPrimitive("USER"))
                put("deviceIdx", JsonPrimitive(activeCallPeerDeviceIdx))
                put("capabilities", JsonPrimitive("3c03f"))
                put("data", buildJsonObject {
                    put("sdp", buildJsonObject {
                        put("type", JsonPrimitive("answer"))
                        put("sdp", JsonPrimitive(signal.sdp))
                    })
                })
            }.toString()
            "ICE" -> buildJsonObject {
                put("command", JsonPrimitive("transmit-data"))
                put("sequence", JsonPrimitive(++callSignalingSeq))
                put("participantId", JsonPrimitive(targetParticipantId))
                put("participantType", JsonPrimitive("USER"))
                put("deviceIdx", JsonPrimitive(activeCallPeerDeviceIdx))
                put("data", buildJsonObject {
                    put("candidate", buildJsonObject {
                        put("candidate", JsonPrimitive(signal.iceCandidate))
                        put("sdpMid", JsonPrimitive(signal.iceSdpMid.ifBlank { "0" }))
                        put("sdpMLineIndex", JsonPrimitive(signal.iceSdpMLineIndex))
                    })
                })
            }.toString()
            "ICE_BATCH" -> {
                signal.iceBatch.forEach { ice ->
                    if (ice.candidate.isNotBlank()) {
                        sendSignalingCommand(
                            buildJsonObject {
                                put("command", JsonPrimitive("transmit-data"))
                                put("sequence", JsonPrimitive(++callSignalingSeq))
                                put("participantId", JsonPrimitive(targetParticipantId))
                                put("participantType", JsonPrimitive("USER"))
                                put("deviceIdx", JsonPrimitive(activeCallPeerDeviceIdx))
                                put("data", buildJsonObject {
                                    put("candidate", buildJsonObject {
                                        put("candidate", JsonPrimitive(ice.candidate))
                                        put("sdpMid", JsonPrimitive(ice.sdpMid.ifBlank { "0" }))
                                        put("sdpMLineIndex", JsonPrimitive(ice.sdpMLineIndex))
                                    })
                                })
                            }.toString()
                        )
                    }
                }
                return
            }
            "HANGUP" -> buildJsonObject {
                put("command", JsonPrimitive("hangup"))
                put("sequence", JsonPrimitive(++callSignalingSeq))
                put("reason", JsonPrimitive("HUNGUP"))
            }.toString()
            else -> return
        }
        sendSignalingCommand(frameJson)
    }

    fun consumePendingOffer(callId: String): MaxCallSignal? = pendingIncomingCallOffers.remove(callId)

    fun acceptIncomingCall() {
        val current = _activeCall.value ?: return
        _activeCall.value = current.copy(
            phase = MaxCallPhase.CONNECTING
        )
        if (current.endpointUrl.isNotBlank()) {
            connectCallSignalingSocket(
                wsUrl = current.endpointUrl,
                callId = current.callId,
                peerUserId = current.peerUserId,
                isVideo = current.isVideo,
                isOutgoing = false
            )
        }
    }

    fun endCall() {
        val current = _activeCall.value ?: return
        recordCallToHistory(current, missed = false)
        _activeCall.value = current.copy(phase = MaxCallPhase.ENDED)
        if (isCallSignalingWsOpen) {
            sendSignalingCommand(
                buildJsonObject {
                    put("command", JsonPrimitive("hangup"))
                    put("sequence", JsonPrimitive(++callSignalingSeq))
                    put("reason", JsonPrimitive("HUNGUP"))
                }.toString()
            )
        }
        closeCallSignalingSocket()
        scope.launch {
            delay(800L)
            if (_activeCall.value?.callId == current.callId) {
                _activeCall.value = null
            }
        }
    }

    fun markCallActiveLocal() {
        val cur = _activeCall.value ?: return
        val connectedAt = if (cur.connectedAtMillis > 0L) cur.connectedAtMillis else platformEpochMillis()
        if (cur.phase != MaxCallPhase.ACTIVE || cur.connectedAtMillis == 0L) {
            _activeCall.value = cur.copy(
                phase = MaxCallPhase.ACTIVE,
                connectedAtMillis = connectedAt
            )
        }
    }

    private fun extractIceServers(obj: JsonObject): List<MaxIceServerConfig> {
        val out = mutableListOf<MaxIceServerConfig>()
        fun addServerBlock(block: JsonObject?) {
            if (block == null) return
            val urls = buildList {
                block.arr("urls")?.forEach { el ->
                    (el as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
                block.str("url")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (urls.isNotEmpty()) {
                out.add(
                    MaxIceServerConfig(
                        urls = urls.distinct(),
                        username = block.str("username") ?: block.str("login").orEmpty(),
                        credential = block.str("credential") ?: block.str("password").orEmpty()
                    )
                )
            }
        }
        // Standard & ws2 keys
        addServerBlock(obj.obj("turn_server"))
        addServerBlock(obj.obj("turnServer"))
        addServerBlock(obj.obj("stun_server"))
        addServerBlock(obj.obj("stunServer"))
        obj.arr("iceServers")?.forEach { addServerBlock(it.asObjOrNull()) }
        obj.arr("turn_servers")?.forEach { addServerBlock(it.asObjOrNull()) }
        obj.arr("stun_servers")?.forEach { addServerBlock(it.asObjOrNull()) }
        // Komet/kolibri compact VCP keys: stne, trne (CSV), trnu, trnp
        obj.str("stne")?.trim()?.takeIf { it.isNotEmpty() }?.let { stunUrl ->
            out.add(MaxIceServerConfig(urls = listOf(stunUrl)))
        }
        val trneCsv = obj.str("trne")
        if (!trneCsv.isNullOrBlank()) {
            val turnUrls = trneCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (turnUrls.isNotEmpty()) {
                out.add(
                    MaxIceServerConfig(
                        urls = turnUrls,
                        username = obj.str("trnu").orEmpty(),
                        credential = obj.str("trnp").orEmpty()
                    )
                )
            }
        }
        return out
    }

    /**
     * Decodes MAX `vcp` call connection params.
     * Supports Komet/kolibri wire format `<rawLen>:<base64(LZ4-block(JSON))>` as well as plain JSON / raw base64.
     */
    private fun decodeVcpPayload(raw: String?): JsonObject? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("{")) {
            return runCatching { MaxPacketCodec.json.parseToJsonElement(trimmed).asObjOrNull() }.getOrNull()
        }
        // Komet/kolibri format: "<rawLen>:<base64(lz4_block(json))>"
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx > 0) {
            val rawLen = trimmed.substring(0, colonIdx).toIntOrNull()
            if (rawLen != null && rawLen > 0) {
                val compressed = decodeBase64Bytes(trimmed.substring(colonIdx + 1))
                if (compressed != null && compressed.isNotEmpty()) {
                    val decompressed = MaxLz4Decompressor.decompressRawBlock(
                        src = compressed,
                        startOffset = 0,
                        initialCapacity = rawLen
                    )
                    if (decompressed != null) {
                        val sliced = if (decompressed.size > rawLen) decompressed.copyOf(rawLen) else decompressed
                        val jsonStr = runCatching { sliced.decodeToString() }.getOrNull()
                        if (!jsonStr.isNullOrBlank() && jsonStr.trimStart().startsWith("{")) {
                            return runCatching {
                                MaxPacketCodec.json.parseToJsonElement(jsonStr).asObjOrNull()
                            }.getOrNull()
                        }
                    }
                }
            }
        }
        val decoded = decodeBase64Utf8(trimmed) ?: return null
        if (!decoded.trimStart().startsWith("{")) return null
        return runCatching { MaxPacketCodec.json.parseToJsonElement(decoded).asObjOrNull() }.getOrNull()
    }

    private fun decodeBase64Bytes(input: String): ByteArray? {
        val clean = input.replace('-', '+').replace('_', '/').filter { !it.isWhitespace() }
        if (clean.isEmpty()) return null
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val bytes = mutableListOf<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (ch in clean) {
            if (ch == '=') break
            val v = table.indexOf(ch)
            if (v < 0) return null
            buffer = (buffer shl 6) or v
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                bytes.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }
        return bytes.toByteArray()
    }

    private fun decodeBase64Utf8(input: String): String? {
        val bytes = decodeBase64Bytes(input) ?: return null
        return runCatching { bytes.decodeToString() }.getOrNull()
    }

    private fun buildFormUrlEncoded(params: List<Pair<String, String>>): String {
        val sb = StringBuilder()
        for (i in params.indices) {
            if (i > 0) sb.append('&')
            sb.append(percentEncodeUrl(params[i].first))
            sb.append('=')
            sb.append(percentEncodeUrl(params[i].second))
        }
        return sb.toString()
    }

    private fun percentEncodeUrl(value: String): String {
        val hex = "0123456789ABCDEF"
        val utf8 = value.encodeToByteArray()
        val sb = StringBuilder(utf8.size)
        for (b in utf8) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'A'.code..'Z'.code) ||
                (c in 'a'.code..'z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (isUnreserved) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                sb.append(hex[(c ushr 4) and 0x0F])
                sb.append(hex[c and 0x0F])
            }
        }
        return sb.toString()
    }

    // --- Extended MAX Protocol Features (Pin, Clear, Auto-delete, Members, Media, Phone Lookup, Contacts, Block, QR Approve, Avatar) ---

    private fun syncPinnedMessageInChat(chatId: Long, pinnedMessageId: Long?) {
        val existing = _messagesByChat.value[chatId] ?: return
        val map = _messagesByChat.value.toMutableMap()
        map[chatId] = existing.map { msg ->
            msg.copy(isPinned = pinnedMessageId != null && msg.id == pinnedMessageId)
        }
        _messagesByChat.value = map
    }

    fun pinMessage(chatId: Long, messageId: Long, pin: Boolean = true) {
        val prevPinnedId = _chats.value.firstOrNull { it.id == chatId }?.pinnedMessageId
        val nextPinnedId = if (pin) messageId else null
        // Immediate optimistic update for both chat metadata and message list
        _chats.value = _chats.value.map { c ->
            if (c.id == chatId) c.copy(pinnedMessageId = nextPinnedId) else c
        }
        syncPinnedMessageInChat(chatId, nextPinnedId)

        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(pinnedMessageId = prevPinnedId) else c
                }
                syncPinnedMessageInChat(chatId, prevPinnedId)
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            // MAX pins/unpins via CHAT_UPDATE (opcode 55) with pinMessageId (0 to unpin)
            val res = sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("notifyPin", JsonPrimitive(true))
                    put("pinMessageId", JsonPrimitive(if (pin) messageId else 0L))
                }
            )
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                val serverChat = p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }
                if (serverChat != null) {
                    upsertChat(adjustChatUnreadForLocalReadState(serverChat))
                    syncPinnedMessageInChat(chatId, serverChat.pinnedMessageId)
                }
            }.onFailure { err ->
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(pinnedMessageId = prevPinnedId) else c
                }
                syncPinnedMessageInChat(chatId, prevPinnedId)
                _errors.tryEmit(err.message ?: "Не удалось закрепить сообщение")
            }
        }
    }

    fun clearChatHistory(chatId: Long, forAll: Boolean = false) {
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_CLEAR,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("lastEventTime", JsonPrimitive(platformEpochMillis()))
                    put("forAll", JsonPrimitive(forAll))
                }
            )
            res.onSuccess {
                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = emptyList()
                _messagesByChat.value = map
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(lastMessagePreview = "", unreadCount = 0) else c
                }
                saveCachedSnapshot()
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось очистить историю")
            }
        }
    }

    fun setChatAutoDelete(chatId: Long, ttlSeconds: Int) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("options", buildJsonObject {
                        put("MESSAGES_TTL_SEC", JsonPrimitive(ttlSeconds.coerceAtLeast(0)))
                    })
                }
            ).onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось изменить таймер автоудаления")
            }
        }
    }

    suspend fun fetchChatMembers(chatId: Long): List<MaxChatMember> {
        val res = sendRequest(
            MaxOpcode.CHAT_MEMBERS,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("type", JsonPrimitive("MEMBER"))
                put("marker", JsonPrimitive(0))
                put("count", JsonPrimitive(100))
            }
        )
        val payload = res.getOrNull()
        payload?.arr("contacts")?.forEach { el ->
            el.asObjOrNull()?.let { uObj ->
                MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
            }
        }
        val parsed = payload?.arr("members")?.mapNotNull { el ->
            val obj = el.asObjOrNull() ?: return@mapNotNull null
            val contactObj = obj.obj("contact") ?: obj
            val user = MaxMappers.parseUser(contactObj, usersById[contactObj.longOrNull("id") ?: -1L])
                ?: obj.longOrNull("userId")?.let { usersById[it] }
                ?: obj.longOrNull("id")?.let { usersById[it] }
                ?: return@mapNotNull null
            usersById[user.id] = user
            val typeStr = obj.str("type")?.uppercase() ?: obj.str("role")?.uppercase() ?: "MEMBER"
            val admin = typeStr == "OWNER" || typeStr == "ADMIN" || (obj.intOrNull("permissions") ?: 0) > 0
            MaxChatMember(user = user, role = typeStr, isAdmin = admin)
        }.orEmpty()
        if (parsed.isNotEmpty()) {
            return parsed.sortedByDescending { it.isAdmin }
        }

        // Fallback to participants returned in CHAT_INFO + cached participant IDs + CONTACT_INFO hydration
        val infoRes = sendRequest(
            MaxOpcode.CHAT_INFO,
            buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) }) }
        ).getOrNull()
        infoRes?.arr("contacts")?.forEach { el ->
            el.asObjOrNull()?.let { uObj ->
                MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
            }
        }
        val chatObj = infoRes?.arr("chats")?.firstOrNull()?.asObjOrNull()
        if (chatObj != null) {
            recordChatParticipants(chatObj)
        }
        val ownerId = chatObj?.longOrNull("owner") ?: 0L
        val adminIds = buildSet {
            if (ownerId > 0L) add(ownerId)
            chatObj?.obj("admins")?.keys?.mapNotNull { it.toLongOrNull() }?.let { addAll(it) }
            chatObj?.arr("admins")?.mapNotNull {
                runCatching { it.jsonPrimitive.longOrNull }.getOrNull()
            }?.let { addAll(it) }
        }
        val participantIds = LinkedHashSet<Long>().apply {
            chatObj?.obj("participants")?.keys?.mapNotNull { it.toLongOrNull() }?.let { addAll(it) }
            chatParticipantIds[chatId]?.let { addAll(it) }
            addAll(adminIds)
        }.toList()

        if (participantIds.isEmpty()) return emptyList()

        val missingIds = participantIds.filter { usersById[it] == null }
        if (missingIds.isNotEmpty()) {
            hydrateUsersByIds(missingIds)
        }

        return participantIds.map { uid ->
            val user = usersById[uid] ?: MaxUser(id = uid, firstName = "Участник #$uid")
            val role = when {
                uid == ownerId && ownerId > 0L -> "OWNER"
                uid in adminIds -> "ADMIN"
                else -> "MEMBER"
            }
            MaxChatMember(user = user, role = role, isAdmin = role != "MEMBER")
        }.sortedByDescending { it.isAdmin }
    }

    fun loadChatMembers(chatId: Long, completion: (List<MaxChatMember>) -> Unit) {
        scope.launch { completion(fetchChatMembers(chatId)) }
    }

    suspend fun fetchChatMedia(chatId: Long, attachType: String = "PHOTO"): List<MaxChatMediaItem> {
        val res = sendRequest(
            MaxOpcode.CHAT_MEDIA,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("attachTypes", buildJsonArray { add(JsonPrimitive(attachType)) })
                put("from", JsonPrimitive(platformEpochMillis()))
                put("backward", JsonPrimitive(60))
                put("forward", JsonPrimitive(0))
            }
        )
        val myId = _currentUser.value?.id ?: 0L
        val remoteMsgs = res.getOrNull()?.arr("messages")?.mapNotNull { el ->
            el.asObjOrNull()?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
        }.orEmpty()
        val source = if (remoteMsgs.isNotEmpty()) remoteMsgs else _messagesByChat.value[chatId].orEmpty()
        val items = mutableListOf<MaxChatMediaItem>()
        for (msg in source.sortedByDescending { it.timestampSec }) {
            for (att in msg.attachments) {
                val matches = when (attachType) {
                    "PHOTO" -> att is MaxAttachment.Photo || att is MaxAttachment.Video
                    "VIDEO" -> att is MaxAttachment.Video
                    "FILE" -> att is MaxAttachment.File
                    "AUDIO" -> att is MaxAttachment.Audio
                    else -> true
                }
                if (matches) {
                    items.add(
                        MaxChatMediaItem(
                            messageId = msg.id,
                            chatId = chatId,
                            senderName = msg.senderName,
                            timestampSec = msg.timestampSec,
                            text = msg.text,
                            attachment = att
                        )
                    )
                }
            }
        }
        return items
    }

    suspend fun searchChatMessagesRemote(chatId: Long, query: String): List<MaxMessage> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val local = _messagesByChat.value[chatId].orEmpty().filter {
            it.text.contains(q, ignoreCase = true)
        }
        val res = sendRequest(
            MaxOpcode.MSG_SEARCH,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("query", JsonPrimitive(q))
                put("count", JsonPrimitive(30))
            }
        )
        val myId = _currentUser.value?.id ?: 0L
        val remote = res.getOrNull()?.arr("messages")?.mapNotNull { el ->
            el.asObjOrNull()?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
        }.orEmpty()
        return (remote + local).distinctBy { it.id }.sortedByDescending { it.timestampSec }
    }

    suspend fun findUserByPhone(phone: String): MaxUser? {
        val clean = SharedFormatting.sanitizePhoneDigits(phone)
        if (clean.length < 5) return null
        val res = sendRequest(
            MaxOpcode.CONTACT_INFO_BY_PHONE,
            buildJsonObject { put("phone", JsonPrimitive(clean)) }
        )
        val p = res.getOrNull() ?: return null
        val uObj = p.obj("contact") ?: p.arr("contacts")?.firstOrNull()?.asObjOrNull() ?: return null
        val user = MaxMappers.parseUser(uObj) ?: return null
        usersById[user.id] = user
        return user
    }

    fun findUserByPhoneAsync(phone: String, completion: (MaxUser?) -> Unit) {
        scope.launch { completion(findUserByPhone(phone)) }
    }

    /**
     * Refreshes full user info via CONTACT_INFO_BATCH (32) and collects all distinct profile photos
     * (from photos/avatars/profilePhotos/baseUrl/baseRawUrl/photoIds and cached history).
     */
    suspend fun fetchUserProfilePhotos(userId: Long): List<String> {
        if (userId <= 0L) return emptyList()
        val collected = LinkedHashSet<String>()
        usersById[userId]?.allPhotoUrls?.forEach { collected.add(it) }
        if (_currentUser.value?.id == userId) {
            _currentUser.value?.allPhotoUrls?.forEach { collected.add(it) }
        }

        fun ingestPhotoObj(o: JsonObject) {
            listOfNotNull(
                o.str("baseUrl"),
                o.str("baseRawUrl"),
                o.str("photoUrl"),
                o.str("avatarUrl"),
                o.str("originalUrl"),
                o.str("url")
            ).forEach { u ->
                if (u.startsWith("http", ignoreCase = true)) collected.add(u.trim())
            }
            listOfNotNull(
                o.arr("photos"),
                o.arr("avatars"),
                o.arr("profilePhotos"),
                o.arr("photoUrls")
            ).forEach { arr ->
                arr.forEach { el ->
                    val prim = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                    if (!prim.isNullOrBlank() && prim.startsWith("http", ignoreCase = true)) {
                        collected.add(prim.trim())
                    } else {
                        el.asObjOrNull()?.let { p ->
                            val u = p.str("baseUrl") ?: p.str("baseRawUrl") ?: p.str("url") ?: p.str("photoUrl")
                            if (!u.isNullOrBlank() && u.startsWith("http", ignoreCase = true)) {
                                collected.add(u.trim())
                            }
                        }
                    }
                }
            }
        }

        if (isSocketOpen && handshakeCompleted) {
            // 1. Primary (Komet-verified!): Official MAX CONTACT_PHOTOS (opcode 39) with pagination
            runCatching {
                var from = 0
                val pageSize = 50
                for (page in 0 until 6) {
                    val photosRes = sendRequest(
                        MaxOpcode.CONTACT_PHOTOS,
                        buildJsonObject {
                            put("contactId", JsonPrimitive(userId))
                            put("from", JsonPrimitive(from))
                            put("count", JsonPrimitive(pageSize))
                        }
                    ).getOrNull() ?: break
                    val urlsArr = photosRes.arr("urls")
                    var addedInPage = 0
                    urlsArr?.forEach { el ->
                        val u = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                        if (!u.isNullOrBlank() && u.startsWith("http", ignoreCase = true)) {
                            collected.add(u.trim())
                            addedInPage++
                        }
                    }
                    ingestPhotoObj(photosRes)
                    val total = photosRes.intOrNull("total") ?: addedInPage
                    if (addedInPage == 0) break
                    from += addedInPage
                    if (from >= total) break
                }
            }

            // 2. Also refresh CONTACT_INFO_BATCH (32) to ensure latest baseUrl / profile fields
            val batchRes = sendRequest(
                MaxOpcode.CONTACT_INFO_BATCH,
                buildJsonObject {
                    put("contactIds", buildJsonArray { add(JsonPrimitive(userId)) })
                }
            ).getOrNull()
            batchRes?.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { cObj ->
                    val cid = cObj.longOrNull("id") ?: -1L
                    if (cid == userId || batchRes.arr("contacts")?.size == 1) {
                        ingestPhotoObj(cObj)
                        MaxMappers.parseUser(cObj, usersById[userId])?.let { parsed ->
                            parsed.allPhotoUrls.forEach { collected.add(it) }
                            usersById[userId] = parsed
                        }
                    }
                }
            }
            batchRes?.obj("contact")?.let { cObj ->
                ingestPhotoObj(cObj)
                MaxMappers.parseUser(cObj, usersById[userId])?.let { parsed ->
                    parsed.allPhotoUrls.forEach { collected.add(it) }
                    usersById[userId] = parsed
                }
            }
        }

        // Deduplicate by canonical image key (ignoring resize query params)
        val dedup = mutableListOf<String>()
        val seenKeys = HashSet<String>()
        for (url in collected) {
            val key = url.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=")
            if (seenKeys.add(key)) dedup.add(url)
        }
        usersById[userId]?.let { existing ->
            val merged = existing.copy(
                avatarUrl = dedup.firstOrNull() ?: existing.avatarUrl,
                photoUrls = dedup
            )
            usersById[userId] = merged
            if (_currentUser.value?.id == userId) {
                _currentUser.value = merged
            }
        }
        return dedup
    }

    fun fetchUserProfilePhotosAsync(userId: Long, completion: (List<String>) -> Unit) {
        scope.launch { completion(fetchUserProfilePhotos(userId)) }
    }

    /**
     * Resolves user details via CONTACT_INFO_BATCH (32) WITHOUT creating any dialog/chat.
     * Prevents ghost chats when simply viewing a user's profile.
     */
    suspend fun resolveUserInfo(userId: Long): MaxUser? {
        if (userId <= 0L) return null
        if (_currentUser.value?.id == userId) return _currentUser.value
        val existing = usersById[userId]
        val res = runCatching {
            sendRequest(
                MaxOpcode.CONTACT_INFO_BATCH,
                buildJsonObject {
                    put("contactIds", buildJsonArray { add(JsonPrimitive(userId)) })
                }
            )
        }.getOrNull()
        val fetched = res?.getOrNull()?.arr("contacts")?.firstOrNull()?.asObjOrNull()?.let { uObj ->
            MaxMappers.parseUser(uObj, existing)
        }
        if (fetched != null) {
            usersById[fetched.id] = fetched
            return fetched
        }
        return existing
    }

    fun resolveUserInfoAsync(userId: Long, completion: (MaxUser?) -> Unit) {
        scope.launch { completion(resolveUserInfo(userId)) }
    }

    suspend fun openOrCreateDialog(userId: Long): Long? {
        if (userId <= 0L) return null
        val myId = _currentUser.value?.id ?: 0L
        if (userId == myId) {
            val existingSaved = _chats.value.firstOrNull { it.kind == MaxChatKind.SAVED || it.peerUserId == myId }
            if (existingSaved != null) return existingSaved.id
        }
        val existing = _chats.value.firstOrNull {
            (it.kind == MaxChatKind.DIALOG || it.kind == MaxChatKind.BOT) && it.peerUserId == userId
        }
        if (existing != null) return existing.id

        // Ensure we have real user info before attempting dialog creation
        val resolvedUser = usersById[userId] ?: resolveUserInfo(userId)

        val res = sendRequest(
            MaxOpcode.CHAT_CREATE,
            buildJsonObject {
                put("type", JsonPrimitive("DIALOG"))
                put("participants", buildJsonArray { add(JsonPrimitive(userId)) })
            }
        )
        val p = res.getOrNull()
        val parsed = p?.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }
        if (parsed != null) {
            upsertChat(parsed)
            return parsed.id
        }
        val serverChatId = p?.longOrNull("chatId")
        if (serverChatId != null && serverChatId != 0L) {
            val infoRes = runCatching {
                sendRequest(
                    MaxOpcode.CHAT_INFO,
                    buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(serverChatId)) }) }
                )
            }.getOrNull()
            val infoChat = infoRes?.getOrNull()?.arr("chats")?.firstOrNull()?.asObjOrNull()?.let {
                MaxMappers.parseChat(it, myId, usersById)
            }
            if (infoChat != null) {
                upsertChat(infoChat)
                return infoChat.id
            }
            if (resolvedUser != null) {
                val realChat = MaxChat(
                    id = serverChatId,
                    title = resolvedUser.fullName,
                    kind = if (resolvedUser.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                    avatarUrl = resolvedUser.avatarUrl,
                    peerUserId = userId,
                    isOnline = resolvedUser.isOnline,
                    isVerified = resolvedUser.isVerified
                )
                upsertChat(realChat)
                return serverChatId
            }
        }
        // Fallback: check MAX XOR dialogId = userId xor myId via CHAT_INFO (48) before giving up
        if (myId != 0L && userId != myId) {
            val xorChatId = userId xor myId
            val xorInfo = runCatching {
                sendRequest(
                    MaxOpcode.CHAT_INFO,
                    buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(xorChatId)) }) }
                )
            }.getOrNull()?.getOrNull()?.arr("chats")?.firstOrNull()?.asObjOrNull()?.let {
                MaxMappers.parseChat(it, myId, usersById)
            }
            if (xorInfo != null) {
                upsertChat(xorInfo)
                return xorInfo.id
            }
        }
        // NEVER pollute _chats with a broken synthetic ghost chat when user/dialog doesn't exist
        return null
    }

    suspend fun openSupportChat(supportUserId: String, supportPhone: String): Long? {
        val explicitId = supportUserId.trim().toLongOrNull()
        if (explicitId != null && explicitId > 0L) {
            val cid = openOrCreateDialog(explicitId)
            if (cid != null) return cid
        }
        val cleanPhone = supportPhone.trim()
        if (cleanPhone.isNotBlank()) {
            val byPhone = runCatching { findUserByPhone(cleanPhone) }.getOrNull()
            if (byPhone != null && byPhone.id > 0L) {
                val cid = openOrCreateDialog(byPhone.id)
                if (cid != null) return cid
            }
        }
        return null
    }

    fun openSupportChatAsync(supportUserId: String, supportPhone: String, completion: (Long?) -> Unit) {
        scope.launch { completion(openSupportChat(supportUserId, supportPhone)) }
    }

    fun openOrCreateDialogAsync(userId: Long, completion: (Long?) -> Unit) {
        scope.launch { completion(openOrCreateDialog(userId)) }
    }

    fun addOrUpdateContact(userId: Long, firstName: String, lastName: String, phone: String = "") {
        scope.launch {
            sendRequest(
                MaxOpcode.CONTACT_UPDATE,
                buildJsonObject {
                    put("contactId", JsonPrimitive(userId))
                    put("firstName", JsonPrimitive(firstName.trim()))
                    if (lastName.isNotBlank()) put("lastName", JsonPrimitive(lastName.trim()))
                    if (phone.isNotBlank()) put("phone", JsonPrimitive(SharedFormatting.sanitizePhoneDigits(phone)))
                    put("action", JsonPrimitive("ADD"))
                }
            ).onSuccess { p ->
                val parsed = p.obj("contact")?.let { MaxMappers.parseUser(it, usersById[userId]) }
                    ?: usersById[userId]?.copy(firstName = firstName.trim(), lastName = lastName.trim(), isContact = true)
                if (parsed != null) {
                    usersById[parsed.id] = parsed
                    _contacts.value = (_contacts.value.filterNot { it.id == parsed.id } + parsed)
                }
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось обновить контакт")
            }
        }
    }

    fun setUserBlocked(userId: Long, blocked: Boolean) {
        scope.launch {
            val opcode = if (blocked) MaxOpcode.CONTACT_BLOCK else MaxOpcode.CONTACT_UNBLOCK
            sendRequest(
                opcode,
                buildJsonObject {
                    put("contactId", JsonPrimitive(userId))
                    put("userId", JsonPrimitive(userId))
                }
            ).onSuccess {
                val ids = storage.getString(slotKey(KEY_BLOCKED_IDS))
                    ?.split(",")
                    ?.mapNotNull { it.toLongOrNull() }
                    ?.toMutableSet()
                    ?: mutableSetOf()
                if (blocked) ids.add(userId) else ids.remove(userId)
                storage.putString(slotKey(KEY_BLOCKED_IDS), ids.joinToString(","))
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось изменить блокировку")
            }
        }
    }

    fun blockedUsers(): List<MaxUser> {
        val ids = storage.getString(slotKey(KEY_BLOCKED_IDS))
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?: emptyList()
        return ids.map { uid ->
            usersById[uid] ?: MaxUser(id = uid, firstName = "Пользователь $uid")
        }
    }

    suspend fun approveQrLogin(qrLinkOrToken: String): String? {
        val raw = qrLinkOrToken.trim()
        if (raw.isEmpty()) return "Пустой QR-код"
        val extracted = when {
            raw.contains("max.ru/qr", ignoreCase = true) -> {
                raw.substringAfter("?").split("&")
                    .firstOrNull { it.startsWith("t=") || it.startsWith("trackId=") || it.startsWith("token=") }
                    ?.substringAfter("=")
                    ?: raw.substringAfterLast("/").substringBefore("?")
            }
            raw.contains("://") -> raw.substringAfterLast("/").substringBefore("?")
            else -> raw
        }.trim()
        if (extracted.isEmpty()) return "Некорректная QR-ссылка"
        val res = sendRequest(
            MaxOpcode.AUTH_QR_APPROVE,
            buildJsonObject {
                put("qrLink", JsonPrimitive(raw))
                put("trackId", JsonPrimitive(extracted))
            }
        )
        return res.exceptionOrNull()?.message
    }

    fun approveQrLoginAsync(qrLinkOrToken: String, completion: (String?) -> Unit) {
        scope.launch { completion(approveQrLogin(qrLinkOrToken)) }
    }

    fun updateProfilePhotoBytes(fileName: String, mimeType: String, bytes: ByteArray) {
        scope.launch {
            val initRes = sendRequest(
                MaxOpcode.PHOTO_UPLOAD,
                buildJsonObject {
                    put("count", JsonPrimitive(1))
                    put("profile", JsonPrimitive(true))
                }
            )
            val initPayload = initRes.getOrElse {
                _errors.tryEmit(it.message ?: "Ошибка подготовки загрузки фото")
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
            ) ?: run {
                _errors.tryEmit("Не удалось загрузить фото профиля")
                return@launch
            }
            val parsedUpload = runCatching {
                MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), uploadedBody)
            }.getOrNull()
            val token = parsedUpload?.obj("photos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                ?: parsedUpload?.str("token")
                .orEmpty()
            if (token.isBlank()) {
                _errors.tryEmit("Токен фотографии не получен")
                return@launch
            }
            sendRequest(
                MaxOpcode.PROFILE_UPDATE,
                buildJsonObject {
                    put("photoToken", JsonPrimitive(token))
                }
            ).onSuccess { p ->
                val updated = p.obj("profile")?.let { MaxMappers.parseUser(it, _currentUser.value) }
                if (updated != null) {
                    _currentUser.value = updated
                    usersById[updated.id] = updated
                    saveCachedSnapshot()
                }
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось обновить фото профиля")
            }
        }
    }

    fun userById(userId: Long): MaxUser? = usersById[userId]

    fun openChatSession(chatId: Long) = setOpenChat(chatId)

    fun closeChatSession() = setOpenChat(null)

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

    fun watchStickerSets(callback: (List<MaxStickerSet>) -> Unit): SharedCancellable =
        watchFlow(_stickerSets, callback)

    fun watchStories(callback: (List<MaxStory>) -> Unit): SharedCancellable =
        watchFlow(_stories, callback)

    fun watchContacts(callback: (List<MaxUser>) -> Unit): SharedCancellable =
        watchFlow(_contacts, callback)

    fun watchMessagesByChat(callback: (Map<Long, List<MaxMessage>>) -> Unit): SharedCancellable =
        watchFlow(_messagesByChat, callback)

    fun watchActiveCall(callback: (MaxActiveCall?) -> Unit): SharedCancellable =
        watchFlow(_activeCall, callback)

    fun watchCallSignals(callback: (MaxCallSignal) -> Unit): SharedCancellable {
        val job = scope.launch {
            _callSignals.collect { sig -> callback(sig) }
        }
        return object : SharedCancellable {
            override fun cancel() {
                job.cancel()
            }
        }
    }

    fun watchCallHistory(callback: (List<MaxCallRecord>) -> Unit): SharedCancellable =
        watchFlow(_callHistory, callback)

    fun watchVoiceTranscriptions(callback: (Map<Long, String>) -> Unit): SharedCancellable =
        watchFlow(_voiceTranscriptions, callback)

    fun watchTranscribingIds(callback: (Set<Long>) -> Unit): SharedCancellable =
        watchFlow(_transcribingMessageIds, callback)

    fun watchDraftsByChat(callback: (Map<Long, String>) -> Unit): SharedCancellable =
        watchFlow(_draftsByChat, callback)

    // --- Original MAX Parity Features: Voice Transcription, Synced Drafts, Group Admin, Story Reactions, Poll Voters ---

    fun requestVoiceTranscription(chatId: Long, messageId: Long, mediaId: Long) {
        if (messageId <= 0L || mediaId <= 0L) return
        if (_voiceTranscriptions.value.containsKey(messageId)) return
        if (messageId in _transcribingMessageIds.value) return
        _transcribingMessageIds.value = _transcribingMessageIds.value + messageId
        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val res = sendRequest(
                MaxOpcode.AUDIO_TRANSCRIPTION,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    put("mediaId", JsonPrimitive(mediaId))
                }
            )
            res.onSuccess { p ->
                val status = p.intOrNull("transcriptionStatus") ?: -1
                if (status == 1) {
                    val raw = p.str("transcription").orEmpty().trim()
                    val text = raw.ifEmpty { "Не удалось распознать речь" }
                    _voiceTranscriptions.value = _voiceTranscriptions.value + (messageId to text)
                    _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                } else if (status < 0) {
                    _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                    _errors.tryEmit("Расшифровка недоступна для этого голосового")
                }
                // status == 0 means server is still processing and will push NOTIF_TRANSCRIPTION_RESULT (293)
            }.onFailure { err ->
                _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                _errors.tryEmit(err.message ?: "Не удалось расшифровать голосовое")
            }
        }
    }

    fun saveChatDraft(chatId: Long, text: String) {
        val clean = text.trim()
        val prev = _draftsByChat.value[chatId].orEmpty()
        if (clean == prev) return
        if (clean.isEmpty()) {
            _draftsByChat.value = _draftsByChat.value - chatId
        } else {
            _draftsByChat.value = _draftsByChat.value + (chatId to clean)
        }
        _chats.value = _chats.value.map { c ->
            if (c.id == chatId) c.copy(draftText = clean) else c
        }
        scope.launch {
            if (!isSocketOpen) return@launch
            val nowMs = platformEpochMillis()
            if (clean.isEmpty()) {
                sendRequest(
                    MaxOpcode.DRAFT_DISCARD,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("time", JsonPrimitive(nowMs))
                    }
                )
            } else {
                sendRequest(
                    MaxOpcode.DRAFT_SAVE,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("time", JsonPrimitive(nowMs))
                        put("draft", buildJsonObject {
                            put("text", JsonPrimitive(clean))
                            put("elements", JsonArray(emptyList()))
                        })
                    }
                )
            }
        }
    }

    fun updateChatDetails(chatId: Long, title: String, description: String) {
        val cleanTitle = title.trim()
        val cleanDesc = description.trim()
        if (cleanTitle.isEmpty()) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("theme", JsonPrimitive(cleanTitle))
                    put("description", JsonPrimitive(cleanDesc))
                }
            )
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                val parsed = p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }
                if (parsed != null) {
                    upsertChat(adjustChatUnreadForLocalReadState(parsed))
                } else {
                    _chats.value = _chats.value.map { c ->
                        if (c.id == chatId) c.copy(title = cleanTitle, description = cleanDesc) else c
                    }
                }
                saveCachedSnapshot()
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось обновить чат")
            }
        }
    }

    fun addChatMembers(chatId: Long, userIds: List<Long>, showHistory: Boolean = true) {
        val valid = userIds.filter { it > 0L }.distinct()
        if (valid.isEmpty()) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("userIds", buildJsonArray { valid.forEach { add(JsonPrimitive(it)) } })
                    put("showHistory", JsonPrimitive(showHistory))
                    put("operation", JsonPrimitive("add"))
                }
            )
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                    upsertChat(adjustChatUnreadForLocalReadState(it))
                }
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось добавить участников")
            }
        }
    }

    fun addChatMemberSimple(chatId: Long, userId: Long) {
        addChatMembers(chatId, listOf(userId), showHistory = true)
    }

    fun removeChatMember(chatId: Long, userId: Long) {
        if (userId <= 0L) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                    put("operation", JsonPrimitive("remove"))
                }
            )
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                    upsertChat(adjustChatUnreadForLocalReadState(it))
                }
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось удалить участника")
            }
        }
    }

    fun leaveChat(chatId: Long) {
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_LEAVE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                }
            )
            res.onSuccess {
                _chats.value = _chats.value.filterNot { it.id == chatId }
                val map = _messagesByChat.value.toMutableMap()
                map.remove(chatId)
                _messagesByChat.value = map
                saveCachedSnapshot()
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось покинуть чат")
            }
        }
    }

    fun reactToStory(storyId: Long, ownerId: Long, ownerType: Int = 0, emoji: String) {
        if (storyId <= 0L || emoji.isBlank()) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.STORIES_REACT,
                buildJsonObject {
                    if (ownerId > 0L) {
                        put("owner", buildJsonObject {
                            put("ownerId", JsonPrimitive(ownerId))
                            put("type", JsonPrimitive(ownerType))
                        })
                    }
                    put("storyId", JsonPrimitive(storyId))
                    put("reaction", buildJsonObject {
                        put("reactionType", JsonPrimitive("EMOJI"))
                        put("id", JsonPrimitive(emoji))
                    })
                }
            )
            res.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось отправить реакцию на историю")
            }
        }
    }

    suspend fun fetchPollVoters(
        chatId: Long,
        messageId: Long,
        pollId: Long,
        answerId: Int
    ): List<MaxUser> {
        if (pollId <= 0L) return emptyList()
        val res = sendRequest(
            MaxOpcode.POLL_VOTERS_LIST,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("messageId", JsonPrimitive(messageId))
                put("pollId", JsonPrimitive(pollId))
                put("answerId", JsonPrimitive(answerId))
                put("count", JsonPrimitive(50))
            }
        )
        val p = res.getOrNull() ?: return emptyList()
        val parsedUsers = mutableListOf<MaxUser>()
        val contactsArr = p.arr("contacts") ?: p.arr("users") ?: p.arr("voters")
        contactsArr?.forEach { el ->
            val obj = el.asObjOrNull()
            if (obj != null) {
                val uObj = obj.obj("contact") ?: obj.obj("user") ?: obj
                MaxMappers.parseUser(uObj)?.let { u ->
                    usersById[u.id] = u
                    parsedUsers.add(u)
                }
            } else {
                val uid = runCatching { el.jsonPrimitive.longOrNull }.getOrNull()
                if (uid != null && uid > 0L) {
                    usersById[uid]?.let { parsedUsers.add(it) }
                }
            }
        }
        val voterIds = p.arr("voterIds")?.mapNotNull { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }.orEmpty()
        if (voterIds.isNotEmpty() && parsedUsers.isEmpty()) {
            val missing = voterIds.filterNot { usersById.containsKey(it) }
            if (missing.isNotEmpty()) hydrateUsersByIds(missing)
            voterIds.forEach { uid -> usersById[uid]?.let { parsedUsers.add(it) } }
        }
        return parsedUsers.distinctBy { it.id }
    }

    fun fetchPollVotersAsync(
        chatId: Long,
        messageId: Long,
        pollId: Long,
        answerId: Int,
        completion: (List<MaxUser>) -> Unit
    ) {
        scope.launch {
            val users = runCatching { fetchPollVoters(chatId, messageId, pollId, answerId) }.getOrDefault(emptyList())
            completion(users)
        }
    }

    fun fetchStickerSetsAsync(onComplete: (List<MaxStickerSet>) -> Unit) {
        scope.launch {
            val sets = runCatching { fetchStickerSets() }.getOrDefault(emptyList())
            onComplete(sets)
        }
    }

    fun fetchStickerSetByIdAsync(setId: Long, onComplete: (MaxStickerSet?) -> Unit) {
        scope.launch {
            val set = runCatching { fetchStickerSetById(setId) }.getOrNull()
            onComplete(set)
        }
    }

    fun addStickerSetAsync(setId: Long, onComplete: (Boolean) -> Unit) {
        scope.launch {
            val ok = runCatching {
                val target = _stickerSets.value.firstOrNull { it.id == setId }
                    ?: fetchStickerSetById(setId)
                    ?: MaxStickerSet(id = setId, title = "")
                addStickerSet(target)
            }.getOrDefault(false)
            onComplete(ok)
        }
    }

    fun removeStickerSetAsync(setId: Long, onComplete: (Boolean) -> Unit) {
        scope.launch {
            val ok = runCatching { removeStickerSet(setId) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    fun fetchChannelPostCommentsAsync(
        channelChatId: Long,
        postMessageId: Long,
        onComplete: (Long, List<MaxMessage>) -> Unit
    ) {
        scope.launch {
            val pair = runCatching { fetchChannelPostComments(channelChatId, postMessageId) }.getOrNull()
            onComplete(pair?.first ?: channelChatId, pair?.second.orEmpty())
        }
    }

    fun sendChannelPostCommentAsync(
        channelChatId: Long,
        postMessageId: Long,
        threadChatId: Long,
        text: String,
        onComplete: (Boolean) -> Unit
    ) {
        scope.launch {
            val ok = runCatching {
                sendChannelPostComment(channelChatId, postMessageId, threadChatId, text)
            }.getOrDefault(false)
            onComplete(ok)
        }
    }

    fun setChatMemberAdmin(chatId: Long, userId: Long, makeAdmin: Boolean, permissions: Int = 255) {
        if (chatId == 0L || userId <= 0L) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                    put("type", JsonPrimitive("ADMIN"))
                    put("operation", JsonPrimitive(if (makeAdmin) "add" else "remove"))
                    if (makeAdmin) put("permissions", JsonPrimitive(permissions))
                }
            )
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                    upsertChat(adjustChatUnreadForLocalReadState(it))
                }
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось изменить права администратора")
            }
        }
    }

    fun revokeChatInviteLink(chatId: Long) {
        if (chatId == 0L) return
        scope.launch {
            val res = sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("revokePrivateLink", JsonPrimitive(true))
                }
            )
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                    upsertChat(adjustChatUnreadForLocalReadState(it))
                    saveCachedSnapshot()
                }
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось обновить ссылку приглашения")
            }
        }
    }

    fun refreshChatInfo(chatId: Long) {
        if (chatId == 0L) return
        scope.launch {
            val infoRes = sendRequest(
                MaxOpcode.CHAT_INFO,
                buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) }) }
            ).getOrNull() ?: return@launch
            val cObj = infoRes.arr("chats")?.firstOrNull()?.asObjOrNull() ?: infoRes.obj("chat") ?: return@launch
            val myId = _currentUser.value?.id ?: 0L
            MaxMappers.parseChat(cObj, myId, usersById)?.let { parsed ->
                upsertChat(adjustChatUnreadForLocalReadState(parsed))
                saveCachedSnapshot()
            }
        }
    }

    fun sendStickerSimple(chatId: Long, stickerId: Long, emoji: String, url: String?, setId: Long) {
        sendStickerAttachment(
            chatId = chatId,
            stickerId = stickerId,
            emoji = emoji,
            url = url,
            replyToMessageId = null
        )
    }

    fun fetchChatMediaAsync(chatId: Long, attachType: String, onComplete: (List<MaxChatMediaItem>) -> Unit) {
        scope.launch {
            val items = runCatching { fetchChatMedia(chatId, attachType) }.getOrDefault(emptyList())
            onComplete(items)
        }
    }

    fun forwardMessageById(fromChatId: Long, toChatId: Long, messageId: Long) {
        val msg = _messagesByChat.value[fromChatId]?.firstOrNull { it.id == messageId } ?: return
        forwardMessage(fromChatId, toChatId, msg)
    }

    fun forwardMessagesByIds(
        fromChatId: Long,
        toChatId: Long,
        messageIds: List<Long>,
        hideAuthor: Boolean
    ) {
        val map = _messagesByChat.value[fromChatId]?.associateBy { it.id } ?: emptyMap()
        val list = messageIds.mapNotNull { map[it] }
        if (list.isNotEmpty()) {
            forwardMessages(fromChatId, toChatId, list, hideAuthor)
        }
    }

    fun deleteFolderById(folderId: String) {
        scope.launch {
            sendRequest(
                MaxOpcode.FOLDER_DELETE,
                buildJsonObject {
                    put("folderIds", buildJsonArray { add(JsonPrimitive(folderId)) })
                }
            )
            _folders.value = _folders.value.filterNot { it.id == folderId }
            saveCachedSnapshot()
        }
    }

    fun blockUserById(userId: Long, block: Boolean) {
        if (userId <= 0L) return
        scope.launch {
            val op = if (block) MaxOpcode.CONTACT_BLOCK else MaxOpcode.CONTACT_UNBLOCK
            sendRequest(op, buildJsonObject { put("contactId", JsonPrimitive(userId)) })
        }
    }

    fun sendVoiceNoteBytes(
        chatId: Long,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        durationSec: Int,
        localPath: String?
    ) {
        sendAttachmentBytesWithDuration(
            chatId = chatId,
            kind = "AUDIO",
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            caption = "",
            isVideoNote = false,
            replyToMessageId = null,
            durationSec = durationSec,
            localPath = localPath
        )
    }

    fun sendVideoNoteBytes(
        chatId: Long,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        durationSec: Int,
        localPath: String?
    ) {
        sendAttachmentBytesWithDuration(
            chatId = chatId,
            kind = "VIDEO",
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            caption = "",
            isVideoNote = true,
            replyToMessageId = null,
            durationSec = durationSec,
            localPath = localPath
        )
    }

    fun votePollSimple(chatId: Long, messageId: Long, optionIndex: Int) {
        votePoll(chatId, messageId, listOf(optionIndex))
    }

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
        val prev = if (idx >= 0) list[idx] else null
        val enriched = recordMessageEditIfNeeded(chatId, prev, message)
        if (idx >= 0) {
            list[idx] = enriched
        } else {
            list.add(enriched)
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
