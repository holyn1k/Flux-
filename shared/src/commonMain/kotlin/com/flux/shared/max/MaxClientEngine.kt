package com.flux.shared.max

import com.flux.shared.SharedCancellable
import com.flux.shared.SharedFormatting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
        private const val KEY_KEEP_DELETED_MESSAGES = "keep_deleted_messages_v1"
        private const val KEY_KEEP_EDIT_HISTORY = "keep_edit_history_v1"
        private const val KEY_LOCAL_STORIES = "local_stories_v1"
        private const val KEY_STICKER_SETS = "cached_sticker_sets_v1"
        private const val KEY_MUTED_CHATS = "muted_chats_v1"
        private const val KEY_ARCHIVED_CHATS = "archived_chats_v1"
        private const val KEY_PINNED_CHATS = "pinned_chats_v1"
        private const val KEY_LAST_SEEN_CHAT_MSG_IDS = "last_seen_chat_msg_ids_v1"
        private const val KEY_NOTIFIED_MSG_IDS = "notified_msg_ids_v1"
        private const val KEY_SCHEDULED_MESSAGES = "scheduled_messages_v1"
        private const val KEY_VIDEO_NOTE_IDS = "known_video_note_ids_v1"
        private const val KEY_PENDING_READ_MARKS = "pending_read_marks_v1"
        private const val KEY_STABLE_STRATEGY_ID = "stable_strategy_id_v1"
        private const val KEY_CONNECTION_PROTOCOL_MODE = "connection_protocol_mode_v1"
        private const val KEY_APK_HASHES_JSON = "cached_apk_hashes_json_v1"
        private const val KEY_APK_HASHES_FETCHED_MS = "cached_apk_hashes_fetched_ms_v1"
        private const val KEY_2FA_ENABLED = "twofa_enabled_v1"
        private const val KEY_2FA_HINT = "twofa_hint_v1"
        private const val KEY_PMS_CONFIG_JSON = "pms_config_json_v1"
        private const val KEY_PMS_CONFIG_UPDATED_MS = "pms_config_updated_ms_v1"
        private const val KEY_OBSERVED_ONLINE = "observed_online_v1"
        private const val KEY_PROTECTED_CHATS = "protected_chats_v1"
        private const val KEY_PINNED_MESSAGES_BY_CHAT = "pinned_messages_by_chat_v1"
        private const val FLUX_CALL_SIGNAL_PREFIX = "\u2063FLUX_CALL:"
        private const val CALLS_API_URL = "https://calls.okcdn.ru/fb.do"
        private const val DEFAULT_CALLS_APP_KEY = "CBAFJIICABABABABA"
        private const val RESPONSE_TIMEOUT_MS = 22_000L
    }

    private val scopeExceptionHandler = CoroutineExceptionHandler { _, _ ->
        // Guard Main dispatcher scope from crashing on transient async exceptions
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + scopeExceptionHandler)
    private val storage = PlatformStorage()
    private val binarySocket = PlatformBinarySocket()
    private val webSocket = PlatformWebSocket()

    private val _authStage = MutableStateFlow<MaxAuthStage>(MaxAuthStage.Loading)
    val authStage: StateFlow<MaxAuthStage> = _authStage.asStateFlow()

    private val _connectionStatus = MutableStateFlow(MaxConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<MaxConnectionStatus> = _connectionStatus.asStateFlow()

    private val _connectionProtocolMode = MutableStateFlow(
        MaxConnectionProtocolMode.fromId(storage.getString(KEY_CONNECTION_PROTOCOL_MODE))
    )
    val connectionProtocolMode: StateFlow<MaxConnectionProtocolMode> = _connectionProtocolMode.asStateFlow()

    private val _connectionDiagnostics = MutableStateFlow("")
    val connectionDiagnostics: StateFlow<String> = _connectionDiagnostics.asStateFlow()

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

    private val _activeGroupCall = MutableStateFlow<MaxGroupCall?>(null)
    val activeGroupCall: StateFlow<MaxGroupCall?> = _activeGroupCall.asStateFlow()

    private val _callHistory = MutableStateFlow<List<MaxCallRecord>>(emptyList())
    val callHistory: StateFlow<List<MaxCallRecord>> = _callHistory.asStateFlow()

    private val _uploadProgressByMsgId = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val uploadProgressByMsgId: StateFlow<Map<Long, Float>> = _uploadProgressByMsgId.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _incomingMessageAlerts = MutableSharedFlow<MaxMessage>(extraBufferCapacity = 32)
    val incomingMessageAlerts: SharedFlow<MaxMessage> = _incomingMessageAlerts.asSharedFlow()

    private val _callSignals = MutableSharedFlow<MaxCallSignal>(extraBufferCapacity = 64)
    val callSignals: SharedFlow<MaxCallSignal> = _callSignals.asSharedFlow()

    private val _stickerSets = MutableStateFlow<List<MaxStickerSet>>(emptyList())
    val stickerSets: StateFlow<List<MaxStickerSet>> = _stickerSets.asStateFlow()

    private val _animojiSets = MutableStateFlow<List<MaxStickerSet>>(emptyList())
    val animojiSets: StateFlow<List<MaxStickerSet>> = _animojiSets.asStateFlow()
    private var animojiFetchInFlight = false
    private var lastAnimojiSyncMs = 0L

    private val _voiceTranscriptions = MutableStateFlow<Map<Long, String>>(emptyMap())
    val voiceTranscriptions: StateFlow<Map<Long, String>> = _voiceTranscriptions.asStateFlow()

    private val _transcribingMessageIds = MutableStateFlow<Set<Long>>(emptySet())
    val transcribingMessageIds: StateFlow<Set<Long>> = _transcribingMessageIds.asStateFlow()

    private val _draftsByChat = MutableStateFlow<Map<Long, String>>(emptyMap())
    val draftsByChat: StateFlow<Map<Long, String>> = _draftsByChat.asStateFlow()

    private val _serverPrivacy = MutableStateFlow(MaxServerPrivacy())
    val serverPrivacy: StateFlow<MaxServerPrivacy> = _serverPrivacy.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<MaxUser>>(emptyList())
    val blockedUsersFlow: StateFlow<List<MaxUser>> = _blockedUsers.asStateFlow()

    private val _twoFactorStatus = MutableStateFlow(MaxTwoFactorStatus())
    val twoFactorStatus: StateFlow<MaxTwoFactorStatus> = _twoFactorStatus.asStateFlow()

    private val _scheduledMessagesByChat = MutableStateFlow<Map<Long, List<MaxMessage>>>(emptyMap())
    val scheduledMessagesByChat: StateFlow<Map<Long, List<MaxMessage>>> = _scheduledMessagesByChat.asStateFlow()

    private val _activeLiveLocations = MutableStateFlow<Map<Long, MaxLiveLocationSession>>(emptyMap())
    val activeLiveLocations: StateFlow<Map<Long, MaxLiveLocationSession>> = _activeLiveLocations.asStateFlow()

    private val _botCommandsByChat = MutableStateFlow<Map<Long, List<MaxBotCommand>>>(emptyMap())
    val botCommandsByChat: StateFlow<Map<Long, List<MaxBotCommand>>> = _botCommandsByChat.asStateFlow()

    private val _catalogStickerSets = MutableStateFlow<List<MaxStickerSet>>(emptyList())
    val catalogStickerSets: StateFlow<List<MaxStickerSet>> = _catalogStickerSets.asStateFlow()

    private val _groupMembersRevision = MutableStateFlow(0L)
    val groupMembersRevision: StateFlow<Long> = _groupMembersRevision.asStateFlow()

    private val _pmsConfig = MutableStateFlow(MaxPmsConfigSnapshot())
    val pmsConfig: StateFlow<MaxPmsConfigSnapshot> = _pmsConfig.asStateFlow()

    private val _realtimeSyncState = MutableStateFlow(MaxRealtimeSyncState())
    val realtimeSyncState: StateFlow<MaxRealtimeSyncState> = _realtimeSyncState.asStateFlow()

    private val scheduledDispatchJobs = LinkedHashMap<Long, Job>()
    private val liveLocationExpiryJobs = LinkedHashMap<Long, Job>()
    private val typingClearJobs = LinkedHashMap<Long, Job>()
    private val opcodeBackoffUntilMs = LinkedHashMap<Int, Long>()

    private val loginSyncedStickerSetIds = LinkedHashSet<Long>()
    private val loginSyncedFavStickerIds = LinkedHashSet<Long>()
    private val loginSyncedRecentStickerIds = LinkedHashSet<Long>()

    private val usersById = LinkedHashMap<Long, MaxUser>()
    private val presenceByUserId = LinkedHashMap<Long, Pair<Boolean, Long>>() // userId -> (isOnline, lastSeenSec)
    private val observedLastOnlineByUserId = LinkedHashMap<Long, Long>() // persisted locally when privacyTrackOnline = true
    private val localProtectedChatIds = LinkedHashMap<Long, Boolean>()
    private val pinnedMessageIdsByChat = LinkedHashMap<Long, MutableList<Long>>()
    private val pinnedMessagesCacheByChat = LinkedHashMap<Long, LinkedHashMap<Long, MaxMessage>>()
    private val hydratedPinnedChats = LinkedHashSet<Long>()
    private val _pinnedMessagesByChat = MutableStateFlow<Map<Long, List<MaxMessage>>>(emptyMap())
    val pinnedMessagesByChat: StateFlow<Map<Long, List<MaxMessage>>> = _pinnedMessagesByChat.asStateFlow()
    private var consecutiveStoryPublishFailures: Int = 0
    private val _storyFullErrorDialog = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val storyFullErrorDialog: SharedFlow<String> = _storyFullErrorDialog.asSharedFlow()
    private val pollActionMutexes = LinkedHashMap<String, Mutex>()
    private val chatParticipantIds = LinkedHashMap<Long, List<Long>>()
    private val chatParticipantReadMarks = LinkedHashMap<Long, LinkedHashMap<Long, Long>>()
    private val chatPeerReadMarks = LinkedHashMap<Long, Long>()
    private val localReadMarkByChat = LinkedHashMap<Long, Long>()
    private val pendingServerReadMarks = LinkedHashMap<Long, Pair<Long, Long>>() // chatId -> (markMs, messageId)
    private val lastServerReadResyncMs = LinkedHashMap<Long, Long>()
    private val localMutedOverrideByChat = LinkedHashMap<Long, Boolean>()
    private val localArchivedOverrideByChat = LinkedHashMap<Long, Boolean>()
    private val localPinnedOverrideByChat = LinkedHashMap<Long, Boolean>()
    private val serverPinnedOrderByChat = LinkedHashMap<Long, Int>()
    private var serverAllChatsFolderObj: JsonObject? = null
    private val deletedMessagesByChat = LinkedHashMap<Long, LinkedHashMap<Long, MaxMessage>>()
    private val editHistoryByChat = LinkedHashMap<Long, LinkedHashMap<Long, MutableList<MaxMessageEditVersion>>>()
    private val notifiedIncomingMsgIds = LinkedHashSet<Long>()
    private val lastSeenChatMsgId = LinkedHashMap<Long, Long>()
    private val pendingResponses = LinkedHashMap<Int, CompletableDeferred<Result<JsonObject>>>()
    private val pendingIncomingCallOffers = LinkedHashMap<String, MaxCallSignal>()
    private val localAdminPermsByChat = LinkedHashMap<Long, LinkedHashMap<Long, MaxAdminPermissions>>()
    private val localBannedByChat = LinkedHashMap<Long, LinkedHashSet<Long>>()
    private val localHandledJoinRequestsByChat = LinkedHashMap<Long, LinkedHashSet<Long>>()
    private val subscribedServerChatIds = LinkedHashSet<Long>()
    private val discussionRootMsgIdByChannelPost = LinkedHashMap<Pair<Long, Long>, Long>()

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
    private var incomingCallTimeoutJob: Job? = null
    private val endedOrSeenCallIds = LinkedHashSet<String>()
    private var endedCallIdsLoaded: Boolean = false

    private fun ensureEndedCallIdsLoaded() {
        if (endedCallIdsLoaded) return
        endedCallIdsLoaded = true
        val saved = storage.getString(slotKey("ended_call_ids")).orEmpty()
        if (saved.isNotBlank()) {
            saved.split('|').filter { it.isNotBlank() }.forEach { endedOrSeenCallIds.add(it) }
        }
    }

    private fun rememberEndedCallId(callId: String) {
        if (callId.isBlank()) return
        ensureEndedCallIdsLoaded()
        endedOrSeenCallIds.add(callId)
        while (endedOrSeenCallIds.size > 60) {
            val iter = endedOrSeenCallIds.iterator()
            if (iter.hasNext()) {
                iter.next()
                iter.remove()
            } else break
        }
        storage.putString(slotKey("ended_call_ids"), endedOrSeenCallIds.joinToString("|"))
    }

    private data class PendingTextOutboxItem(
        val cid: Long,
        val chatId: Long,
        val text: String,
        val entities: List<MaxTextEntity>,
        val replyToMessageId: Long?,
        val silent: Boolean,
        val optimistic: MaxMessage,
        val createdAtMs: Long,
        var attempts: Int = 0
    )

    private val pendingTextOutbox = LinkedHashMap<Long, PendingTextOutboxItem>()
    private var outboxFlushInFlight: Boolean = false

    private sealed interface RetryableOutgoingPayload {
        val chatId: Long

        data class SingleAttachment(
            override val chatId: Long,
            val kind: String,
            val fileName: String,
            val mimeType: String,
            val bytes: ByteArray,
            val caption: String,
            val isVideoNote: Boolean,
            val replyToMessageId: Long?,
            val durationSec: Int,
            val localPath: String?
        ) : RetryableOutgoingPayload

        data class MediaAlbum(
            override val chatId: Long,
            val items: List<MaxMediaUploadItem>,
            val caption: String,
            val replyToMessageId: Long?
        ) : RetryableOutgoingPayload

        data class TextMessage(
            override val chatId: Long,
            val text: String,
            val entities: List<MaxTextEntity>,
            val replyToMessageId: Long?,
            val silent: Boolean
        ) : RetryableOutgoingPayload
    }

    private val retryablePayloads = LinkedHashMap<Long, RetryableOutgoingPayload>()
    private val activeUploadJobs = LinkedHashMap<Long, Job>()

    private var seqCounter = 0
    private var started = false
    private var isSocketOpen = false
    private var isConnecting = false
    private var handshakeCompleted = false
    private var sessionAuthenticated = false
    private var callsSeed: Long? = null
    private var clientSessionId: Long = platformEpochMillis()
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
    private var connectWatchdogJob: Job? = null
    private var saveRecentMessagesJob: Job? = null
    private var saveCachedSnapshotJob: Job? = null
    private var reconnectAttempt = 0
    private var consecutiveHandshakeFailures = 0
    private var consecutiveLoginFailures = 0
    private var lastFrameReceivedMs = 0L
    private var lastClientSendMs = 0L
    private var zombieProbeInFlight = false
    private var lastStickerSyncMs = 0L
    private var stickerFetchInFlight = false
    private var lastOpenChatKnownMsgId: Long = 0L
    private var vpnBypassEnabledState: Boolean? = null
    private var privacyHideTyping: Boolean = false
    private var privacyGhostRead: Boolean = false
    private var privacyAntiStoryView: Boolean = false
    private var privacyTrackOnline: Boolean = false
    private var privacyKeepDeletedMessages: Boolean = false
    private var privacyKeepEditHistory: Boolean = false
    private var nextChatsMarker: Long = 0L
    private var hasMoreChatsOnServer: Boolean = true
    private var loadingMoreChats: Boolean = false
    private var openChatId: Long? = null
    private val sessionOpenedChatIds = LinkedHashSet<Long>()
    private var subscribedChatId: Long? = null
    private var isAppInForeground: Boolean = true
    private var serverStoriesApiUrl: String? = null
    private var serverDigitalIdUrl: String? = null
    private var serverDigitalIdBotId: Long = 0L
    private var storiesFeedUnsupported: Boolean = false
    private var storiesMarkUnsupported: Boolean = false
    private var lastStoriesRefreshMs: Long = 0L
    private var storiesRefreshInFlight: Boolean = false
    private var lastLoginSuccessAtMs: Long = 0L
    private var lastChatsSyncedAtMs: Long = 0L
    private var lastChatListBgSyncMs: Long = 0L
    private var lastOpenChatPushMs: Long = 0L
    private var lastOpenChatHistoryPollMs: Long = 0L
    private var lastDeltaSyncMs: Long = 0L
    private var lastConfigSyncMs: Long = 0L
    private var lastPresencePollMs: Long = 0L
    private var lastPushEventMs: Long = 0L
    private var pushEventsCount: Long = 0L
    private var lastChatsSyncMarker: Long = 0L
    private var lastContactsSyncMarker: Long = 0L
    private var lastPresenceSyncMarker: Long = 0L
    private var lastDraftsSyncMarker: Long = 0L
    private var deltaSyncInFlight: Boolean = false
    private var configSyncInFlight: Boolean = false
    private var disconnectedSinceMs: Long = 0L
    private var connectStartedAtMs: Long = 0L
    private var lastNetworkChangeHandledMs: Long = 0L
    private var rapidDisconnectStreak: Int = 0
    private var useSimpleTcpHandshake: Boolean = false
    private var skipLogin2ForSession: Boolean = false
    private var pendingAuthMethodOverride: MaxConnectionMethod? = null
    private var pendingAuthUseSignedHandshake: Boolean? = null
    private var initialFoldersFetched: Boolean = false
    private var serverRedirectHost: String? = null
    private var serverRedirectPort: Int = MaxEndpoints.TCP_PORT
    private var activeRouteSummary: String = ""
    private var lastDisconnectSummary: String? = null
    private var apkHashesRefreshInFlight: Boolean = false

    fun pmsBool(key: String, default: Boolean = false): Boolean = _pmsConfig.value.getBoolean(key, default)
    fun pmsInt(key: String, default: Int = 0): Int = _pmsConfig.value.getInt(key, default)
    fun pmsLong(key: String, default: Long = 0L): Long = _pmsConfig.value.getLong(key, default)
    fun pmsString(key: String, default: String = ""): String = _pmsConfig.value.getString(key, default)

    private fun isOpcodeBackedOff(opcode: Int): Boolean {
        val until = opcodeBackoffUntilMs[opcode] ?: return false
        return platformEpochMillis() < until
    }

    private fun recordOpcodeBackoff(opcode: Int, durationMs: Long = 60_000L) {
        opcodeBackoffUntilMs[opcode] = platformEpochMillis() + durationMs.coerceIn(5_000L, 300_000L)
    }

    private fun updateRealtimeSyncState(source: String = _realtimeSyncState.value.lastSyncSource) {
        val pms = _pmsConfig.value
        _realtimeSyncState.value = MaxRealtimeSyncState(
            isLive = isSocketOpen && handshakeCompleted && sessionAuthenticated,
            pushEventsCount = pushEventsCount,
            lastPushEventMs = lastPushEventMs,
            lastDeltaSyncMs = lastDeltaSyncMs,
            lastConfigSyncMs = lastConfigSyncMs,
            configHash = pms.configHash.ifBlank { storage.getString(slotKey(KEY_CONFIG_HASH)).orEmpty() },
            serverPmsKeysCount = pms.totalServerKeys,
            registeredPmsKeysCount = pms.totalEffectiveKeys,
            activeSubscribedChatId = subscribedChatId,
            lastSyncSource = source
        )
    }

    private fun restorePmsConfig() {
        val raw = storage.getString(slotKey(KEY_PMS_CONFIG_JSON))
        val hash = storage.getString(slotKey(KEY_CONFIG_HASH)).orEmpty()
        val updatedAt = storage.getString(slotKey(KEY_PMS_CONFIG_UPDATED_MS))?.toLongOrNull() ?: 0L
        _pmsConfig.value = MaxPmsConfigSnapshot.fromPersistedJson(raw, hash, updatedAt)
        lastConfigSyncMs = updatedAt
        applyDerivedEndpointsFromPms(_pmsConfig.value)
        updateRealtimeSyncState("cache")
    }

    private fun applyDerivedEndpointsFromPms(snapshot: MaxPmsConfigSnapshot) {
        val callsEp = snapshot.getString(MaxPmsKeys.CALLS_ENDPOINT)
        if (callsEp.startsWith("http", ignoreCase = true)) {
            serverCallsApiUrl = callsEp
        }
        val callsAk = snapshot.getString(MaxPmsKeys.CALLS_APP_KEY)
        if (callsAk.isNotBlank()) {
            serverCallsAppKey = callsAk
        }
        val storiesEp = snapshot.getString(MaxPmsKeys.STORIES_ENDPOINT)
        if (storiesEp.startsWith("http", ignoreCase = true)) {
            serverStoriesApiUrl = storiesEp
        }
        val digUrl = snapshot.getString(MaxPmsKeys.DIGITAL_ID_URL)
        if (digUrl.startsWith("http", ignoreCase = true)) {
            serverDigitalIdUrl = digUrl
        }
        val digBot = snapshot.getLong(MaxPmsKeys.DIGITAL_ID_BOT_ID, 0L)
        if (digBot > 0L) {
            serverDigitalIdBotId = digBot
        }
    }

    private fun applyServerConfigContainer(root: JsonObject, source: String): Boolean {
        val cfgObj = root.obj("config") ?: root.obj("settings") ?: root
        val hash = cfgObj.str("hash")
            ?: root.str("configHash")
            ?: root.str("hash")
            ?: _pmsConfig.value.configHash
        if (hash.isNotBlank() && hash != MaxEndpoints.DEFAULT_CONFIG_HASH) {
            storage.putString(slotKey(KEY_CONFIG_HASH), hash)
        }
        val serverObj = cfgObj.obj("server")
            ?: cfgObj.obj("pms")
            ?: root.obj("server")
            ?: root.obj("pms")
        val userObj = cfgObj.obj("user") ?: root.obj("user")
        if (userObj != null) {
            collectAssetIdsFromJson(userObj.arr("STICKERS_SETS"), loginSyncedStickerSetIds)
            collectAssetIdsFromJson(userObj.arr("stickerSets"), loginSyncedStickerSetIds)
            collectAssetIdsFromJson(userObj.arr("FAVORITE_STICKERS"), loginSyncedFavStickerIds)
            collectAssetIdsFromJson(userObj.arr("FAVORITE_STICKER_SETS"), loginSyncedStickerSetIds)
            applyServerPrivacyFromUserConfig(userObj)
            extractTwoFactorHintFromJson(userObj)
        }
        collectAssetIdsFromJson(cfgObj.arr("stickerSets"), loginSyncedStickerSetIds)

        var updatedAny = false
        if (serverObj != null && serverObj.isNotEmpty()) {
            val merged = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>(_pmsConfig.value.serverValues)
            for ((k, v) in serverObj) {
                if (k.isNotBlank()) {
                    merged[k] = v
                }
            }
            val nowMs = platformEpochMillis()
            val nextSnapshot = MaxPmsConfigSnapshot(
                serverValues = merged,
                configHash = hash,
                updatedAtMs = nowMs
            )
            _pmsConfig.value = nextSnapshot
            lastConfigSyncMs = nowMs
            storage.putString(slotKey(KEY_PMS_CONFIG_JSON), nextSnapshot.serializeServerValuesJson())
            storage.putString(slotKey(KEY_PMS_CONFIG_UPDATED_MS), nowMs.toString())
            applyDerivedEndpointsFromPms(nextSnapshot)

            // Also scan legacy/alternate endpoint key aliases in serverObj
            val ep = serverObj.str("calls-endpoint")
                ?: serverObj.str("callsEndpoint")
                ?: serverObj.str("callsApiUrl")
                ?: serverObj.str("calls_endpoint")
            if (!ep.isNullOrBlank() && ep.startsWith("http", ignoreCase = true)) {
                serverCallsApiUrl = ep
            }
            val stEp = serverObj.str("stories-endpoint")
                ?: serverObj.str("storiesEndpoint")
                ?: serverObj.str("storiesApiUrl")
                ?: serverObj.str("storiesUrl")
                ?: serverObj.str("moments-endpoint")
            if (!stEp.isNullOrBlank() && stEp.startsWith("http", ignoreCase = true)) {
                serverStoriesApiUrl = stEp
            }
            val ak = serverObj.str("calls-app-key")
                ?: serverObj.str("callsAppKey")
                ?: serverObj.str("callsApplicationKey")
                ?: serverObj.str("applicationKey")
                ?: serverObj.str("calls_app_key")
            if (!ak.isNullOrBlank()) {
                serverCallsAppKey = ak
            }
            var digIdEp = serverObj.str("digital-id-url")
                ?: serverObj.str("digitalIdUrl")
                ?: serverObj.str("digital_id_url")
                ?: serverObj.str("digitalIdMiniAppUrl")
            var digBotId = serverObj.longOrNull("digital-id-bot-id")
                ?: serverObj.longOrNull("digitalIdBotId")
                ?: serverObj.longOrNull("gosuslugi-bot-id")
                ?: serverObj.longOrNull("gosuslugiBotId")
                ?: serverObj.longOrNull("esia-bot-id")
                ?: 0L
            for ((k, v) in serverObj.entries) {
                val kl = k.lowercase()
                if (!(kl.contains("digital") || kl.contains("esia") || kl.contains("gosuslug"))) continue
                val primStr = runCatching { v.jsonPrimitive.contentOrNull }.getOrNull()?.trim()
                val nestedObj = v.asObjOrNull() ?: primStr?.takeIf { it.startsWith("{") }?.let { raw ->
                    runCatching { MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), raw) }.getOrNull()
                }
                if (nestedObj != null) {
                    if (digIdEp.isNullOrBlank()) {
                        digIdEp = nestedObj.str("url")
                            ?: nestedObj.str("webAppUrl")
                            ?: nestedObj.str("miniAppUrl")
                            ?: nestedObj.str("link")
                    }
                    if (digBotId <= 0L) {
                        digBotId = nestedObj.longOrNull("botId")
                            ?: nestedObj.longOrNull("bot_id")
                            ?: nestedObj.longOrNull("id")
                            ?: nestedObj.longOrNull("userId")
                            ?: 0L
                    }
                } else if (!primStr.isNullOrBlank()) {
                    if (digIdEp.isNullOrBlank() && primStr.startsWith("https://", ignoreCase = true)) {
                        digIdEp = primStr
                    }
                    if (digBotId <= 0L && kl.contains("bot")) {
                        val parsedId = primStr.toLongOrNull() ?: 0L
                        if (parsedId > 0L) digBotId = parsedId
                    }
                }
            }
            if (!digIdEp.isNullOrBlank() && digIdEp.startsWith("http", ignoreCase = true)) {
                serverDigitalIdUrl = digIdEp
            }
            if (digBotId > 0L) {
                serverDigitalIdBotId = digBotId
            }
            updatedAny = true
        } else if (hash.isNotBlank() && hash != _pmsConfig.value.configHash) {
            _pmsConfig.value = _pmsConfig.value.copy(configHash = hash)
            updatedAny = true
        }
        if (updatedAny || userObj != null) {
            updateRealtimeSyncState(source)
            refreshConnectionDiagnostics(connected = isSocketOpen && handshakeCompleted && sessionAuthenticated)
        }
        return updatedAny
    }

    private fun effectiveUseLegacyWire(): Boolean =
        pendingAuthUseSignedHandshake?.let { !it } ?: useSimpleTcpHandshake

    private fun clearAuthMethodOverride() {
        pendingAuthMethodOverride = null
        pendingAuthUseSignedHandshake = null
    }

    private fun isPostLoginQuietWindow(windowMs: Long = 12_000L): Boolean =
        lastLoginSuccessAtMs > 0L && (platformEpochMillis() - lastLoginSuccessAtMs) < windowMs

    private fun refreshConnectionDiagnostics(connected: Boolean) {
        val route = activeRouteSummary.ifBlank { currentMethod().label }
        val tail = lastDisconnectSummary?.takeIf { it.isNotBlank() }
        val pmsSummary = _pmsConfig.value.let { snap ->
            if (snap.totalServerKeys > 0) " • PMS ${snap.totalServerKeys}/${snap.totalEffectiveKeys}"
            else " • PMS ${snap.totalRegisteredKeys}"
        }
        _connectionDiagnostics.value = when {
            connected && tail != null -> "Live: $route$pmsSummary • прошлый сбой: $tail"
            connected -> "Live: $route$pmsSummary"
            tail != null -> "$route • $tail"
            else -> "Подключение: $route"
        }
        updateRealtimeSyncState()
    }

    private fun nextSeq(): Int {
        val current = seqCounter
        seqCounter = (seqCounter + 1) and 0x7FFF
        return current
    }

    private fun restoreKnownVideoNoteIds() {
        val raw = storage.getString(slotKey(KEY_VIDEO_NOTE_IDS)) ?: return
        raw.split(',').forEach { token ->
            token.trim().toLongOrNull()?.takeIf { it > 0L }?.let { MaxMappers.knownVideoNoteIds.add(it) }
        }
    }

    private fun rememberKnownVideoNoteId(videoId: Long) {
        if (videoId <= 0L) return
        if (MaxMappers.knownVideoNoteIds.add(videoId)) {
            val serialized = MaxMappers.knownVideoNoteIds.toList().takeLast(400).joinToString(",")
            storage.putString(slotKey(KEY_VIDEO_NOTE_IDS), serialized)
        }
    }

    private fun restoreObservedOnlineTimestamps() {
        observedLastOnlineByUserId.clear()
        val raw = storage.getString(slotKey(KEY_OBSERVED_ONLINE)) ?: return
        raw.split(';').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size >= 2) {
                val uid = parts[0].toLongOrNull() ?: return@forEach
                val ts = parts[1].toLongOrNull() ?: return@forEach
                if (uid > 0L && ts > 0L) observedLastOnlineByUserId[uid] = ts
            }
        }
    }

    private fun saveObservedOnlineTimestamps() {
        val serialized = observedLastOnlineByUserId.entries
            .sortedByDescending { it.value }
            .take(500)
            .joinToString(";") { "${it.key}:${it.value}" }
        storage.putString(slotKey(KEY_OBSERVED_ONLINE), serialized)
    }

    private fun restoreLocalProtectedChats() {
        localProtectedChatIds.clear()
        val raw = storage.getString(slotKey(KEY_PROTECTED_CHATS)) ?: return
        raw.split(';').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size >= 2) {
                val cid = parts[0].toLongOrNull() ?: return@forEach
                localProtectedChatIds[cid] = (parts[1] == "1")
            }
        }
    }

    private fun saveLocalProtectedChats() {
        val serialized = localProtectedChatIds.entries.joinToString(";") {
            "${it.key}:${if (it.value) "1" else "0"}"
        }
        storage.putString(slotKey(KEY_PROTECTED_CHATS), serialized)
    }

    private fun applyLocalProtectionOverride(chat: MaxChat): MaxChat {
        val override = localProtectedChatIds[chat.id] ?: return chat
        return if (chat.noForwards == override) chat else chat.copy(noForwards = override)
    }

    private fun restorePinnedMessagesByChat() {
        pinnedMessageIdsByChat.clear()
        val raw = storage.getString(slotKey(KEY_PINNED_MESSAGES_BY_CHAT)) ?: return
        raw.split(';').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size >= 2) {
                val cid = parts[0].toLongOrNull() ?: return@forEach
                val ids = parts[1].split(',')
                    .mapNotNull { it.trim().toLongOrNull()?.takeIf { id -> id > 0L } }
                    .distinct()
                    .toMutableList()
                if (ids.isNotEmpty()) {
                    pinnedMessageIdsByChat[cid] = ids
                }
            }
        }
    }

    private fun savePinnedMessagesByChat() {
        val serialized = pinnedMessageIdsByChat.entries
            .filter { it.value.isNotEmpty() }
            .joinToString(";") { (cid, ids) ->
                "$cid:${ids.distinct().joinToString(",")}"
            }
        storage.putString(slotKey(KEY_PINNED_MESSAGES_BY_CHAT), serialized)
    }

    private fun effectivePinnedIdsForChat(
        chatId: Long,
        fallbackPinnedId: Long? = null,
        fallbackPinnedIds: List<Long> = emptyList()
    ): List<Long> {
        val out = LinkedHashSet<Long>()
        pinnedMessageIdsByChat[chatId]?.forEach { if (it > 0L) out.add(it) }
        val chat = _chats.value.firstOrNull { it.id == chatId }
        chat?.pinnedMessageIds?.forEach { if (it > 0L) out.add(it) }
        chat?.pinnedMessageId?.takeIf { it > 0L }?.let { out.add(it) }
        chat?.pinnedMessage?.id?.takeIf { it > 0L }?.let { out.add(it) }
        fallbackPinnedIds.forEach { if (it > 0L) out.add(it) }
        fallbackPinnedId?.takeIf { it > 0L }?.let { out.add(it) }
        return out.toList()
    }

    private fun cachePinnedMessageForChat(chatId: Long, msg: MaxMessage) {
        if (msg.id <= 0L) return
        val bucket = pinnedMessagesCacheByChat.getOrPut(chatId) { LinkedHashMap() }
        bucket[msg.id] = msg.copy(isPinned = true)
        rebuildPinnedMessagesFlowForChat(chatId)
    }

    private fun recordDiscoveredServerPinIds(chatId: Long, ids: List<Long>) {
        if (ids.isEmpty()) return
        val bucket = pinnedMessageIdsByChat.getOrPut(chatId) { mutableListOf() }
        var changed = false
        ids.forEach { pid ->
            if (pid > 0L && pid !in bucket) {
                bucket.add(pid)
                changed = true
            }
        }
        if (changed) savePinnedMessagesByChat()
    }

    private fun rebuildPinnedMessagesFlowForChat(chatId: Long) {
        val pinnedIds = effectivePinnedIdsForChat(chatId)
        if (pinnedIds.isEmpty()) {
            if (_pinnedMessagesByChat.value.containsKey(chatId)) {
                _pinnedMessagesByChat.value = _pinnedMessagesByChat.value - chatId
            }
            return
        }
        val liveById = _messagesByChat.value[chatId].orEmpty().associateBy { it.id }
        val cachedById = pinnedMessagesCacheByChat[chatId].orEmpty()
        val chatEmbedded = _chats.value.firstOrNull { it.id == chatId }?.pinnedMessage
        val resolved = pinnedIds.mapNotNull { pid ->
            val m = liveById[pid]
                ?: cachedById[pid]
                ?: chatEmbedded?.takeIf { it.id == pid }
            m?.copy(isPinned = true)
        }.distinctBy { it.id }
        if (resolved.isNotEmpty()) {
            _pinnedMessagesByChat.value = _pinnedMessagesByChat.value + (chatId to resolved)
        }
    }

    private suspend fun hydrateMissingPinnedMessages(chatId: Long) {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return
        val myId = _currentUser.value?.id ?: 0L
        val chat = _chats.value.firstOrNull { it.id == chatId }
        // Cache embedded pinnedMessage immediately if present
        chat?.pinnedMessage?.let { cachePinnedMessageForChat(chatId, it) }

        var pinnedIds = effectivePinnedIdsForChat(chatId)
        val hasMissingPinnedId = pinnedIds.any { pid ->
            pinnedMessagesCacheByChat[chatId]?.containsKey(pid) != true &&
                _messagesByChat.value[chatId].orEmpty().none { it.id == pid }
        }
        val alreadyHydrated = hydratedPinnedChats.contains(chatId)
        if (alreadyHydrated && !hasMissingPinnedId) {
            rebuildPinnedMessagesFlowForChat(chatId)
            return
        }
        hydratedPinnedChats.add(chatId)

        // Query CHAT_INFO once per session for EVERY opened chat (including Saved Messages, dialogs, groups & channels)
        // so server-side pinnedMessages / pinnedMessageIds / pinnedMessage are always discovered.
        if (!alreadyHydrated || hasMissingPinnedId) {
            val infoRes = runCatching {
                sendRequest(
                    MaxOpcode.CHAT_INFO,
                    buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) }) }
                ).getOrNull()
            }.getOrNull()
            val cObj = infoRes?.arr("chats")?.firstOrNull()?.asObjOrNull() ?: infoRes?.obj("chat")
            if (cObj != null) {
                val embeddedPins = MaxMappers.extractPinnedMessagesFromChatObject(cObj, chatId, myId, usersById)
                embeddedPins.forEach { pm -> cachePinnedMessageForChat(chatId, pm) }
                val parsedChat = MaxMappers.parseChat(cObj, myId, usersById)
                if (parsedChat != null) {
                    val discoveredIds = buildList {
                        parsedChat.pinnedMessageIds.forEach { if (it > 0L && it !in this) add(it) }
                        embeddedPins.forEach { if (it.id > 0L && it.id !in this) add(it.id) }
                        parsedChat.pinnedMessageId?.takeIf { it > 0L && it !in this }?.let { add(it) }
                    }
                    if (discoveredIds.isNotEmpty()) {
                        recordDiscoveredServerPinIds(chatId, discoveredIds)
                        upsertChat(adjustChatUnreadForLocalReadState(parsedChat))
                    }
                }
            }
            pinnedIds = effectivePinnedIdsForChat(chatId)
        }

        val liveIds = _messagesByChat.value[chatId].orEmpty().map { it.id }.toSet()
        val cachedIds = pinnedMessagesCacheByChat[chatId]?.keys.orEmpty()
        val stillMissing = pinnedIds.filter { it > 0L && it !in liveIds && it !in cachedIds }
        if (stillMissing.isNotEmpty()) {
            var fetched = 0
            val resLong = runCatching {
                sendRequest(
                    MaxOpcode.MSG_GET,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageIds", buildJsonArray { stillMissing.forEach { add(JsonPrimitive(it)) } })
                    }
                ).getOrNull()
            }.getOrNull()
            resLong?.arr("messages")?.forEach { el ->
                el.asObjOrNull()?.let { mObj ->
                    MaxMappers.parseMessage(mObj, chatId, myId, usersById)?.let { pm ->
                        cachePinnedMessageForChat(chatId, pm)
                        fetched++
                    }
                }
            }
            // Retry with stringified messageIds if MAX server expected string IDs
            if (fetched == 0) {
                val resStr = runCatching {
                    sendRequest(
                        MaxOpcode.MSG_GET,
                        buildJsonObject {
                            put("chatId", JsonPrimitive(chatId))
                            put("messageIds", buildJsonArray { stillMissing.forEach { add(JsonPrimitive(it.toString())) } })
                        }
                    ).getOrNull()
                }.getOrNull()
                resStr?.arr("messages")?.forEach { el ->
                    el.asObjOrNull()?.let { mObj ->
                        MaxMappers.parseMessage(mObj, chatId, myId, usersById)?.let { pm ->
                            cachePinnedMessageForChat(chatId, pm)
                        }
                    }
                }
            }
        }
        rebuildPinnedMessagesFlowForChat(chatId)
    }

    suspend fun loadMessagesAround(chatId: Long, targetMessageId: Long, targetTimestampMs: Long = 0L): Boolean {
        if (targetMessageId <= 0L) return false
        val currentList = _messagesByChat.value[chatId].orEmpty()
        if (currentList.any { it.id == targetMessageId }) return true
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return false

        val myId = _currentUser.value?.id ?: 0L
        var anchorMs = targetTimestampMs.takeIf { it > 0L }
            ?: pinnedMessagesCacheByChat[chatId]?.get(targetMessageId)?.let {
                it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L)
            }
            ?: 0L

        var directMsg: MaxMessage? = pinnedMessagesCacheByChat[chatId]?.get(targetMessageId)
        if (anchorMs <= 0L) {
            val msgRes = runCatching {
                sendRequest(
                    MaxOpcode.MSG_GET,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageIds", buildJsonArray { add(JsonPrimitive(targetMessageId)) })
                    }
                ).getOrNull()
            }.getOrNull()
            val parsedDirect = msgRes?.arr("messages")?.firstOrNull()?.asObjOrNull()?.let {
                MaxMappers.parseMessage(it, chatId, myId, usersById)
            }
            if (parsedDirect != null) {
                directMsg = parsedDirect
                anchorMs = parsedDirect.timestampMs.takeIf { ts -> ts > 0L } ?: (parsedDirect.timestampSec * 1000L)
            }
        }

        if (anchorMs > 0L) {
            val histRes = runCatching {
                sendRequest(
                    MaxOpcode.CHAT_HISTORY,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("from", JsonPrimitive(anchorMs))
                        put("forward", JsonPrimitive(25))
                        put("backward", JsonPrimitive(25))
                        put("getMessages", JsonPrimitive(true))
                    }
                ).getOrNull()
            }.getOrNull()
            val fetchedMsgs = histRes?.arr("messages")?.mapNotNull { el ->
                val mObj = el.asObjOrNull() ?: return@mapNotNull null
                if (MaxMappers.isMessageRemovedStatus(mObj)) return@mapNotNull null
                MaxMappers.parseMessage(mObj, chatId, myId, usersById)
            }.orEmpty()
            val byId = LinkedHashMap<Long, MaxMessage>()
            _messagesByChat.value[chatId].orEmpty().forEach { byId[it.id] = it }
            fetchedMsgs.forEach { byId[it.id] = it }
            if (directMsg != null && !byId.containsKey(directMsg.id)) {
                byId[directMsg.id] = directMsg
            }
            val pinnedSet = effectivePinnedIdsForChat(chatId).toSet()
            val merged = byId.values
                .map { m ->
                    val isP = m.isPinned || (m.id in pinnedSet)
                    if (isP) {
                        pinnedMessagesCacheByChat.getOrPut(chatId) { LinkedHashMap() }[m.id] = m.copy(isPinned = true)
                    }
                    m.copy(isPinned = isP)
                }
                .sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
            val map = _messagesByChat.value.toMutableMap()
            map[chatId] = merged
            _messagesByChat.value = map
            rebuildPinnedMessagesFlowForChat(chatId)
            return merged.any { it.id == targetMessageId }
        }
        return false
    }

    private fun effectiveLastSeenSec(userId: Long, serverSeenSec: Long): Long {
        val cachedSeen = presenceByUserId[userId]?.second ?: 0L
        val trackedSeen = if (privacyTrackOnline) (observedLastOnlineByUserId[userId] ?: 0L) else 0L
        return maxOf(serverSeenSec, cachedSeen, trackedSeen)
    }

    private fun restorePendingReadMarks() {
        val raw = storage.getString(slotKey(KEY_PENDING_READ_MARKS)) ?: return
        raw.split(';').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size >= 3) {
                val cid = parts[0].toLongOrNull() ?: return@forEach
                val markMs = parts[1].toLongOrNull() ?: 0L
                val msgId = parts[2].toLongOrNull() ?: 0L
                if (markMs > 0L) {
                    pendingServerReadMarks[cid] = markMs to msgId
                    val prev = localReadMarkByChat[cid] ?: 0L
                    if (markMs > prev) localReadMarkByChat[cid] = markMs
                }
            }
        }
    }

    private fun savePendingReadMarks() {
        val serialized = pendingServerReadMarks.entries.take(120)
            .joinToString(";") { (cid, pair) -> "$cid:${pair.first}:${pair.second}" }
        storage.putString(slotKey(KEY_PENDING_READ_MARKS), serialized)
    }

    private fun flushPendingServerReadMarks() {
        if (privacyGhostRead || pendingServerReadMarks.isEmpty()) return
        val snapshot = pendingServerReadMarks.entries.take(3).toList()
        scope.launch {
            if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 5_000L)) return@launch
            for ((cid, pair) in snapshot) {
                if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) break
                sendServerChatMarkRead(cid, pair.first, pair.second)
                delay(600L)
            }
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        val wasForeground = isAppInForeground
        isAppInForeground = inForeground
        if (inForeground && !wasForeground) {
            ensureConnectedNow()
            if (isSocketOpen && handshakeCompleted && sessionAuthenticated && _authStage.value == MaxAuthStage.Ready) {
                if (realtimeSyncJob?.isActive != true) {
                    startRealtimeSyncLoop()
                }
                val cid = openChatId
                if (cid != null) {
                    subscribedChatId = cid
                    subscribeToChatRealtime(cid, true)
                    if (!privacyGhostRead) {
                        markChatRead(cid)
                    }
                }
                scope.launch {
                    runCatching { performRealtimeDeltaSync(reason = "foreground_resume") }
                    if (cid != null) {
                        runCatching { refreshChatHistory(cid, backward = 25) }
                    }
                    runCatching { refreshVisiblePeersPresence(force = true) }
                }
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
            val nowMs = platformEpochMillis()
            val idleMs = if (lastFrameReceivedMs > 0L) nowMs - lastFrameReceivedMs else 0L
            if (!isSocketOpen && !isConnecting) {
                reconnectAttempt = 0
                connectSocket()
            } else if (!isSocketOpen && isConnecting && connectStartedAtMs > 0L && (nowMs - connectStartedAtMs) > 30_000L) {
                reconnectAttempt = 0
                connectSocket()
            } else if (isSocketOpen && handshakeCompleted && idleMs > 45_000L) {
                val res = sendRequest(
                    MaxOpcode.PING,
                    buildJsonObject { put("interactive", JsonPrimitive(true)) }
                )
                if (res.isFailure) {
                    val afterIdleMs = if (lastFrameReceivedMs > 0L) platformEpochMillis() - lastFrameReceivedMs else 100_000L
                    if (afterIdleMs > 50_000L && isSocketOpen) {
                        closeActiveSockets()
                        handleDisconnect("background resume ping failed")
                    }
                }
            }
        }
    }

    /**
     * Gentle wakeup when Android reports network availability.
     * NEVER kills an open or actively handshaking socket; only nudges a disconnected engine to connect right away.
     */
    fun onNetworkInterfaceChanged() {
        if (!started) return
        val nowMs = platformEpochMillis()
        if (nowMs - lastNetworkChangeHandledMs < 3_000L) return
        lastNetworkChangeHandledMs = nowMs
        scope.launch {
            if (!isSocketOpen && !isConnecting) {
                reconnectJob?.cancel()
                reconnectAttempt = 0
                connectSocket()
            }
        }
    }

    fun keepAliveTick() {
        if (!started) return
        // Foreground heartbeat & sync loops already maintain the connection; avoid duplicate pings
        if (isAppInForeground && isSocketOpen && handshakeCompleted) return
        scope.launch {
            val nowMs = platformEpochMillis()
            if (!isSocketOpen && !isConnecting) {
                reconnectAttempt = 0
                connectSocket()
            } else if (!isSocketOpen && isConnecting && connectStartedAtMs > 0L && (nowMs - connectStartedAtMs) > 20_000L) {
                closeActiveSockets()
                reconnectAttempt = 0
                connectSocket()
            } else if (isSocketOpen && handshakeCompleted) {
                val idleMs = if (lastFrameReceivedMs > 0L) nowMs - lastFrameReceivedMs else 0L
                if (idleMs >= 18_000L) {
                    // CRITICAL: Always keep interactive=true on background PING!
                    // Flux does not hold MAX's private FCM/APNs/HMS keys, so sending interactive=false
                    // causes MAX servers to stop pushing real-time NOTIF_MESSAGE frames over the socket.
                    val res = sendRequest(
                        MaxOpcode.PING,
                        buildJsonObject { put("interactive", JsonPrimitive(true)) }
                    )
                    if (res.isFailure) {
                        if (isSocketOpen) {
                            closeActiveSockets()
                            handleDisconnect("background watchdog ping failed")
                        }
                        return@launch
                    }
                }
                if (!isAppInForeground && _authStage.value == MaxAuthStage.Ready && (nowMs - lastChatListBgSyncMs) >= 25_000L) {
                    lastChatListBgSyncMs = nowMs
                    runCatching { performRealtimeDeltaSync(reason = "bg_keepalive") }
                }
            }
        }
    }

    fun setVpnBypassEnabled(enabled: Boolean) {
        vpnBypassEnabledState = enabled
        platformSetVpnBypassEnabled(enabled)
    }

    fun setVpnBypassEnabledByUser(enabled: Boolean) {
        val prev = vpnBypassEnabledState
        vpnBypassEnabledState = enabled
        platformSetVpnBypassEnabled(enabled)
        if (prev != null && prev != enabled && started) {
            retryConnectionNow()
        }
    }

    fun setConnectionProtocolMode(
        mode: MaxConnectionProtocolMode,
        reconnectIfChanged: Boolean = true
    ) {
        val prev = _connectionProtocolMode.value
        storage.putString(KEY_CONNECTION_PROTOCOL_MODE, mode.id)
        _connectionProtocolMode.value = mode
        platformSetLegacyConnectionMode(mode == MaxConnectionProtocolMode.LEGACY_V12)
        storage.remove(slotKey(KEY_STABLE_STRATEGY_ID))
        if (started && (reconnectIfChanged || prev != mode)) {
            reconnectJob?.cancel()
            connectWatchdogJob?.cancel()
            reconnectAttempt = 0
            rapidDisconnectStreak = 0
            consecutiveHandshakeFailures = 0
            consecutiveLoginFailures = 0
            zombieProbeInFlight = false
            clearAuthMethodOverride()
            useSimpleTcpHandshake = mode == MaxConnectionProtocolMode.LEGACY_V12
            skipLogin2ForSession = mode == MaxConnectionProtocolMode.LEGACY_V12
            initialFoldersFetched = false
            serverRedirectHost = null
            serverRedirectPort = MaxEndpoints.TCP_PORT
            lastConnectionError = null
            lastDisconnectSummary = null
            platformResetNetworkCooldowns()
            strategyIndex = preferredInitialStrategyIndex()
            _connectionStatus.value = MaxConnectionStatus.CONNECTING
            connectSocket(forceConnectingStatus = true)
        }
    }

    fun setPrivacyFlags(hideTyping: Boolean, ghostRead: Boolean, antiStoryView: Boolean = false) {
        privacyHideTyping = hideTyping
        privacyGhostRead = ghostRead
        privacyAntiStoryView = antiStoryView
    }

    fun setPrivacyTrackOnline(enabled: Boolean) {
        privacyTrackOnline = enabled
        if (enabled) {
            scope.launch { refreshVisiblePeersPresence(force = true) }
        }
        // Refresh displayed lastSeenSeconds on chats immediately
        val myId = _currentUser.value?.id ?: 0L
        _chats.value = _chats.value.map { c ->
            val pid = c.peerUserId
            if ((c.kind == MaxChatKind.DIALOG || c.kind == MaxChatKind.BOT) && pid != null && pid > 0L && pid != myId) {
                val bestSeen = effectiveLastSeenSec(pid, usersById[pid]?.lastSeenSeconds ?: c.lastSeenSeconds)
                if (bestSeen != c.lastSeenSeconds) c.copy(lastSeenSeconds = bestSeen) else c
            } else c
        }
    }

    fun observedLastOnlineSec(userId: Long): Long =
        if (privacyTrackOnline) (observedLastOnlineByUserId[userId] ?: 0L) else 0L

    fun setKeepDeletedMessages(enabled: Boolean) {
        privacyKeepDeletedMessages = enabled
        storage.putString(slotKey(KEY_KEEP_DELETED_MESSAGES), if (enabled) "1" else "0")
        if (enabled) {
            scheduleSaveRecentMessages()
            mergeDeletedMessagesIntoState()
        }
    }

    private fun mergeDeletedMessagesIntoState() {
        if (!privacyKeepDeletedMessages || deletedMessagesByChat.isEmpty()) return
        val map = _messagesByChat.value.toMutableMap()
        var changed = false
        for ((cid, bucket) in deletedMessagesByChat) {
            if (bucket.isEmpty()) continue
            val existing = map[cid].orEmpty().associateBy { it.id }.toMutableMap()
            for ((mid, delMsg) in bucket) {
                val cur = existing[mid]
                if (cur == null) {
                    existing[mid] = delMsg.copy(isDeletedByPeer = true)
                    changed = true
                } else if (!cur.isDeletedByPeer) {
                    existing[mid] = cur.copy(isDeletedByPeer = true)
                    changed = true
                }
            }
            map[cid] = existing.values.sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
        }
        if (changed) _messagesByChat.value = map
    }

    fun setKeepEditHistory(enabled: Boolean) {
        privacyKeepEditHistory = enabled
        storage.putString(slotKey(KEY_KEEP_EDIT_HISTORY), if (enabled) "1" else "0")
        if (enabled) {
            scheduleSaveRecentMessages()
            mergeEditHistoryIntoState()
        }
    }

    private fun mergeEditHistoryIntoState() {
        if (!privacyKeepEditHistory || editHistoryByChat.isEmpty()) return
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

    private fun parsePrivacyModeString(raw: String?, fallback: Int): Int =
        when (raw?.uppercase()) {
            "ALL", "EVERYBODY", "ANY", "PUBLIC" -> 0
            "CONTACTS", "FRIENDS", "MY_CONTACTS" -> 1
            "NOBODY", "NONE", "OFF", "HIDDEN" -> 2
            else -> fallback
        }

    private fun applyServerPrivacyFromUserConfig(uCfg: JsonObject) {
        val prev = _serverPrivacy.value
        val hiddenBool = uCfg.boolOrNull("HIDDEN")
        val onlineStr = uCfg.str("ONLINE_STATUS") ?: uCfg.str("LAST_SEEN")
        val lastSeenMode = when {
            hiddenBool == true -> 2
            hiddenBool == false -> parsePrivacyModeString(onlineStr, 0)
            !onlineStr.isNullOrBlank() -> parsePrivacyModeString(onlineStr, prev.lastSeenMode)
            else -> prev.lastSeenMode
        }
        val callsMode = parsePrivacyModeString(
            uCfg.str("INCOMING_CALL") ?: uCfg.str("CALLS"),
            prev.callsMode
        )
        val groupsMode = parsePrivacyModeString(
            uCfg.str("CHATS_INVITE") ?: uCfg.str("GROUPS_INVITE"),
            prev.groupsMode
        )
        val searchByPhoneRaw = uCfg.str("SEARCH_BY_PHONE") ?: uCfg.str("FIND_BY_PHONE")
        val phoneVisibilityRaw = uCfg.str("PHONE_NUMBER") ?: uCfg.str("SHOW_PHONE") ?: searchByPhoneRaw
        val phoneMode = parsePrivacyModeString(phoneVisibilityRaw, prev.phoneMode)
        val findByPhone = when {
            searchByPhoneRaw != null -> !searchByPhoneRaw.equals("NOBODY", ignoreCase = true) &&
                !searchByPhoneRaw.equals("NONE", ignoreCase = true) &&
                !searchByPhoneRaw.equals("OFF", ignoreCase = true)
            else -> prev.findByPhone
        }
        _serverPrivacy.value = MaxServerPrivacy(
            lastSeenMode = lastSeenMode,
            phoneMode = phoneMode,
            callsMode = callsMode,
            groupsMode = groupsMode,
            findByPhone = findByPhone,
            syncedFromServer = true
        )
    }

    suspend fun fetchServerPrivacy(): MaxServerPrivacy {
        if (isSocketOpen && handshakeCompleted) {
            runCatching {
                val res = sendRequest(
                    MaxOpcode.CONFIG,
                    buildJsonObject {
                        put("settings", buildJsonObject {})
                    }
                ).getOrNull()
                if (res != null) {
                    applyServerConfigContainer(res, "config_fetch")
                    val userCfg = res.obj("config")?.obj("user")
                        ?: res.obj("settings")?.obj("user")
                        ?: res.obj("user")
                    if (userCfg != null) {
                        applyServerPrivacyFromUserConfig(userCfg)
                    }
                }
            }
        }
        return _serverPrivacy.value
    }

    fun fetchServerPrivacyAsync(completion: (MaxServerPrivacy) -> Unit) {
        scope.launch { completion(fetchServerPrivacy()) }
    }

    fun updateServerPrivacy(
        lastSeenMode: Int,
        phoneMode: Int,
        callsMode: Int,
        groupsMode: Int,
        findByPhone: Boolean
    ) {
        _serverPrivacy.value = MaxServerPrivacy(
            lastSeenMode = lastSeenMode.coerceIn(0, 2),
            phoneMode = phoneMode.coerceIn(0, 2),
            callsMode = callsMode.coerceIn(0, 2),
            groupsMode = groupsMode.coerceIn(0, 2),
            findByPhone = findByPhone,
            syncedFromServer = _serverPrivacy.value.syncedFromServer
        )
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
                ).onSuccess { res ->
                    val userCfg = res.obj("config")?.obj("user")
                        ?: res.obj("settings")?.obj("user")
                        ?: res.obj("user")
                    if (userCfg != null) {
                        applyServerPrivacyFromUserConfig(userCfg)
                    } else {
                        _serverPrivacy.value = _serverPrivacy.value.copy(syncedFromServer = true)
                    }
                }.onFailure { err ->
                    _errors.tryEmit(err.message ?: "Не удалось синхронизировать приватность MAX")
                }
            }
        }
    }

    fun isVpnActive(): Boolean = platformIsVpnActive()

    fun networkRouteLabel(): String = platformNetworkRouteLabel()

    private fun negotiationMethods(): List<MaxConnectionMethod> {
        val profile = platformDeviceProfile()
        return when (_connectionProtocolMode.value) {
            MaxConnectionProtocolMode.LEGACY_V12 -> MaxPacketCodec.buildLegacyNegotiationMethods(profile)
            MaxConnectionProtocolMode.MODERN_V13 -> MaxPacketCodec.buildNegotiationMethods(profile)
        }
    }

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
        if (!existing.isNullOrBlank() && existing.contains('-')) return existing
        val generated = platformRandomUuid()
        storage.putString(slotKey(KEY_MT_INSTANCE_ID), generated)
        return generated
    }

    fun currentDeviceId(): String = deviceId()

    fun currentSpoofedAppVersion(): String = activeProfileForCurrentMode().appVersion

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
        // Only emit cryptographic `mode` bytes when we have the exact APK hash entry for `profile.appVersion`.
        // Sending hashes from a different version triggers server rejection.
        val fp = ApkFingerprintCatalog.resolveExact(profile.appVersion) ?: return null
        val arch = profile.arch.ifBlank { "arm64-v8a" }
        return fp.generateModeBytes(deviceId = deviceId(), callsSeed = seed, arch = arch)
    }

    fun start(accountSlotId: String = "default") {
        // Never tear down an already-started engine when background services/workers call start("default");
        // explicit account switches always go through switchAccountSlot().
        if (started) return
        activeSlotPrefix = accountSlotId
        started = true
        storage.getString(KEY_APK_HASHES_JSON)?.let { cachedJson ->
            ApkFingerprintCatalog.mergeFromVersionsJson(cachedJson)
        }
        val savedProtocolMode = MaxConnectionProtocolMode.fromId(storage.getString(KEY_CONNECTION_PROTOCOL_MODE))
        _connectionProtocolMode.value = savedProtocolMode
        useSimpleTcpHandshake = savedProtocolMode == MaxConnectionProtocolMode.LEGACY_V12
        skipLogin2ForSession = savedProtocolMode == MaxConnectionProtocolMode.LEGACY_V12
        clearAuthMethodOverride()
        platformSetLegacyConnectionMode(savedProtocolMode == MaxConnectionProtocolMode.LEGACY_V12)
        strategyIndex = preferredInitialStrategyIndex()
        activeProfileOverride = null
        restoreKnownVideoNoteIds()
        restoreObservedOnlineTimestamps()
        restoreLocalProtectedChats()
        restorePinnedMessagesByChat()
        restorePendingReadMarks()
        restoreCachedSnapshot()
        platformSetNetworkChangeListener { onNetworkInterfaceChanged() }
        connectSocket()
        maybeRefreshRemoteApkFingerprints(force = false)
    }

    private suspend fun refreshRemoteApkFingerprintsSync(
        force: Boolean = false,
        timeoutMs: Long = 4_000L
    ): Boolean {
        val nowMs = platformEpochMillis()
        val lastFetched = storage.getString(KEY_APK_HASHES_FETCHED_MS)?.toLongOrNull() ?: 0L
        if (!force &&
            ApkFingerprintCatalog.hasRemoteCatalogLoaded &&
            lastFetched > 0L &&
            (nowMs - lastFetched) < 6L * 60L * 60L * 1000L
        ) {
            return false
        }
        if (apkHashesRefreshInFlight) {
            var waited = 0L
            while (apkHashesRefreshInFlight && waited < timeoutMs) {
                delay(100L)
                waited += 100L
            }
            return false
        }
        apkHashesRefreshInFlight = true
        val prevBuild = ApkFingerprintCatalog.latestEntry().buildNumber
        return try {
            val upgraded = withTimeoutOrNull(timeoutMs) {
                for (url in MaxEndpoints.PYMAX_HASHES_URLS) {
                    val raw = runCatching {
                        platformHttpGetText(
                            url = url,
                            headers = mapOf("Accept" to "application/json")
                        )
                    }.getOrNull()
                    if (!raw.isNullOrBlank()) {
                        val count = ApkFingerprintCatalog.mergeFromVersionsJson(raw)
                        if (count > 0) {
                            storage.putString(KEY_APK_HASHES_JSON, raw)
                            storage.putString(KEY_APK_HASHES_FETCHED_MS, platformEpochMillis().toString())
                            return@withTimeoutOrNull ApkFingerprintCatalog.latestEntry().buildNumber > prevBuild
                        }
                    }
                }
                false
            } ?: false
            upgraded
        } finally {
            apkHashesRefreshInFlight = false
        }
    }

    private fun maybeRefreshRemoteApkFingerprints(force: Boolean = false) {
        if (apkHashesRefreshInFlight) return
        val nowMs = platformEpochMillis()
        val lastFetched = storage.getString(KEY_APK_HASHES_FETCHED_MS)?.toLongOrNull() ?: 0L
        if (!force &&
            ApkFingerprintCatalog.hasRemoteCatalogLoaded &&
            lastFetched > 0L &&
            (nowMs - lastFetched) < 6L * 60L * 60L * 1000L
        ) {
            return
        }
        scope.launch {
            val upgraded = refreshRemoteApkFingerprintsSync(force = force, timeoutMs = 6_000L)
            if (upgraded &&
                started &&
                !sessionAuthenticated &&
                !hasSavedAuthToken() &&
                !isConnecting &&
                pendingAuthMethodOverride == null &&
                !pendingQrAuthOnOpen &&
                _authStage.value == MaxAuthStage.WaitPhoneNumber
            ) {
                val activeBuild = activeProfileOverride?.buildNumber ?: 0
                if (ApkFingerprintCatalog.latestEntry().buildNumber > activeBuild) {
                    connectSocket()
                }
            }
        }
    }

    private fun preferredInitialStrategyIndex(): Int {
        val methods = negotiationMethods()
        val stableId = storage.getString(slotKey(KEY_STABLE_STRATEGY_ID))
        if (!stableId.isNullOrBlank()) {
            val idx = methods.indexOfFirst { it.id == stableId }
            if (idx >= 0) return idx
        }
        return 0
    }

    fun shutdown() {
        started = false
        qrPollJob?.cancel()
        pingJob?.cancel()
        realtimeSyncJob?.cancel()
        reconnectJob?.cancel()
        connectWatchdogJob?.cancel()
        pendingQrAuthOnOpen = false
        clearAuthMethodOverride()
        closeActiveSockets()
        isSocketOpen = false
        isConnecting = false
        handshakeCompleted = false
        sessionAuthenticated = false
    }

    fun switchAccountSlot(accountSlotId: String) {
        if (activeSlotPrefix == accountSlotId && started) return
        qrPollJob?.cancel()
        pingJob?.cancel()
        realtimeSyncJob?.cancel()
        reconnectJob?.cancel()
        pendingQrAuthOnOpen = false
        clearAuthMethodOverride()
        activeSlotPrefix = accountSlotId
        strategyIndex = preferredInitialStrategyIndex()
        activeProfileOverride = null
        transportMode = negotiationMethods()[strategyIndex].transportKind
        closeActiveSockets()
        isSocketOpen = false
        isConnecting = false
        handshakeCompleted = false
        sessionAuthenticated = false
        pendingTextOutbox.clear()
        clearAllRetryableUploads()
        typingClearJobs.values.forEach { it.cancel() }
        typingClearJobs.clear()
        opcodeBackoffUntilMs.clear()
        lastChatsSyncMarker = 0L
        lastContactsSyncMarker = 0L
        lastPresenceSyncMarker = 0L
        lastDraftsSyncMarker = 0L
        lastDeltaSyncMs = 0L
        lastConfigSyncMs = 0L
        lastPushEventMs = 0L
        pushEventsCount = 0L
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
        if (storage.getString(slotKey(KEY_KEEP_DELETED_MESSAGES)) == "1") {
            privacyKeepDeletedMessages = true
        }
        if (storage.getString(slotKey(KEY_KEEP_EDIT_HISTORY)) == "1") {
            privacyKeepEditHistory = true
        }
        restorePmsConfig()
        restoreCallHistory()
        restoreDeletedMessages()
        restoreEditHistory()
        restoreRecentMessages()
        mergeDeletedMessagesIntoState()
        mergeEditHistoryIntoState()
        restoreLocalStories()
        restoreCachedStickerSets()
        restoreMutedChats()
        restoreArchivedChats()
        restorePinnedChats()
        restoreNotificationBaselines()
        restoreScheduledMessages()
        val cachedTwoFa = storage.getString(slotKey(KEY_2FA_ENABLED)) == "1"
        val cachedHint = storage.getString(slotKey(KEY_2FA_HINT)).orEmpty()
        if (cachedTwoFa) {
            _twoFactorStatus.value = _twoFactorStatus.value.copy(
                isEnabled = true,
                hint = cachedHint.ifBlank { _twoFactorStatus.value.hint }
            )
        }
        val raw = storage.getString(slotKey(KEY_SNAPSHOT)) ?: return
        runCatching {
            val snap = MaxPacketCodec.json.decodeFromString(MaxCachedSnapshot.serializer(), raw)
            if (snap.me != null) {
                _currentUser.value = snap.me
                usersById[snap.me.id] = snap.me
            }
            if (snap.chats.isNotEmpty()) {
                val restoredChats = sortChats(snap.chats.map { applyLocalPinOverride(applyLocalArchiveOverride(applyLocalMuteOverride(it))) })
                _chats.value = restoredChats
                // Seed lastSeenChatMsgId baseline from cached snapshot so cold background wakes
                // (MaxSyncWorker / AlarmManager / iOS BGAppRefreshTask) immediately detect newly arrived messages.
                restoredChats.forEach { c ->
                    if (c.lastMessageId > 0L) {
                        val cur = lastSeenChatMsgId[c.id] ?: 0L
                        if (c.lastMessageId > cur) lastSeenChatMsgId[c.id] = c.lastMessageId
                    }
                }
            }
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

    private fun restoreArchivedChats() {
        localArchivedOverrideByChat.clear()
        val raw = storage.getString(slotKey(KEY_ARCHIVED_CHATS)) ?: return
        raw.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val cid = parts[0].toLongOrNull()
                val archived = parts[1] == "1"
                if (cid != null) localArchivedOverrideByChat[cid] = archived
            }
        }
    }

    private fun saveArchivedChats() {
        val serialized = localArchivedOverrideByChat.entries.joinToString(",") { (cid, archived) ->
            "$cid:${if (archived) 1 else 0}"
        }
        storage.putString(slotKey(KEY_ARCHIVED_CHATS), serialized)
    }

    private fun applyLocalArchiveOverride(chat: MaxChat): MaxChat {
        val override = localArchivedOverrideByChat[chat.id] ?: return chat
        return if (chat.isArchived != override) chat.copy(isArchived = override) else chat
    }

    private fun restorePinnedChats() {
        localPinnedOverrideByChat.clear()
        val raw = storage.getString(slotKey(KEY_PINNED_CHATS)) ?: return
        raw.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val cid = parts[0].toLongOrNull()
                val pinned = parts[1] == "1"
                if (cid != null) localPinnedOverrideByChat[cid] = pinned
            }
        }
    }

    private fun savePinnedChats() {
        val serialized = localPinnedOverrideByChat.entries.joinToString(",") { (cid, pinned) ->
            "$cid:${if (pinned) 1 else 0}"
        }
        storage.putString(slotKey(KEY_PINNED_CHATS), serialized)
    }

    private fun applyLocalPinOverride(chat: MaxChat): MaxChat {
        val localOverride = localPinnedOverrideByChat[chat.id]
        val desiredPinned = when {
            localOverride != null -> localOverride
            serverPinnedOrderByChat.isNotEmpty() -> chat.id in serverPinnedOrderByChat
            else -> chat.isPinned
        }
        return if (chat.isPinned != desiredPinned) chat.copy(isPinned = desiredPinned) else chat
    }

    private fun extractFoldersArrayFromContainer(root: JsonObject): JsonArray? {
        return root.arr("folders")
            ?: root.arr("chatFolders")
            ?: root.obj("config")?.obj("chatFolders")?.arr("FOLDERS")
            ?: root.obj("config")?.arr("folders")
            ?: root.obj("settings")?.obj("chatFolders")?.arr("FOLDERS")
            ?: root.obj("chatFolders")?.arr("FOLDERS")
    }

    private fun applyFoldersAndFavorites(rawFolders: JsonArray?) {
        if (rawFolders == null) return
        val visibleFolders = mutableListOf<MaxFolder>()
        var allFolderObj: JsonObject? = null
        var discoveredFavorites: List<Long>? = null
        for (el in rawFolders) {
            val obj = el.asObjOrNull() ?: continue
            val fid = obj.str("id").orEmpty()
            if (fid == "all.chat.folder") {
                allFolderObj = obj
                obj.arr("favorites")?.let { favArr ->
                    discoveredFavorites = favArr.mapNotNull { fEl ->
                        runCatching { fEl.jsonPrimitive.longOrNull ?: fEl.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull()
                    }
                }
                continue
            }
            if (fid == "chat.archive.folder") continue
            MaxMappers.parseFolder(obj)?.takeIf { it.title.isNotBlank() }?.let { visibleFolders.add(it) }
        }
        if (allFolderObj != null) {
            serverAllChatsFolderObj = allFolderObj
        }
        if (discoveredFavorites != null) {
            val favs = discoveredFavorites!!
            serverPinnedOrderByChat.clear()
            favs.forEachIndexed { idx, cid ->
                serverPinnedOrderByChat[cid] = idx + 1
            }
            // Server favorites from official MAX are the source of truth
            localPinnedOverrideByChat.clear()
            savePinnedChats()
            val cur = _chats.value
            if (cur.isNotEmpty()) {
                val updated = sortChats(cur.map { chat ->
                    val shouldPin = chat.id in serverPinnedOrderByChat
                    if (chat.isPinned != shouldPin) chat.copy(isPinned = shouldPin) else chat
                })
                if (updated != cur) {
                    _chats.value = updated
                }
            }
        }
        if (visibleFolders.isNotEmpty() || rawFolders.isNotEmpty()) {
            _folders.value = visibleFolders
        }
    }

    private fun restoreNotificationBaselines() {
        lastSeenChatMsgId.clear()
        notifiedIncomingMsgIds.clear()
        storage.getString(slotKey(KEY_LAST_SEEN_CHAT_MSG_IDS))?.split(',')?.forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 2) {
                val cid = parts[0].toLongOrNull()
                val mid = parts[1].toLongOrNull()
                if (cid != null && mid != null && mid > 0L) {
                    lastSeenChatMsgId[cid] = mid
                }
            }
        }
        storage.getString(slotKey(KEY_NOTIFIED_MSG_IDS))?.split(',')?.forEach { rawId ->
            rawId.toLongOrNull()?.takeIf { it > 0L }?.let { notifiedIncomingMsgIds.add(it) }
        }
    }

    fun resolveAlertDisplayTitle(chatId: Long, senderId: Long, fallbackSenderName: String): String {
        val chat = _chats.value.firstOrNull { it.id == chatId }
        val cleanChatTitle = chat?.title?.takeIf { it.isNotBlank() && !it.startsWith("Чат #") }
        if (cleanChatTitle != null) return cleanChatTitle
        val peerId = chat?.peerUserId ?: senderId.takeIf { it > 0L }
        val user = peerId?.let { usersById[it] } ?: _contacts.value.firstOrNull { it.id == peerId }
        val userName = user?.fullName?.takeIf { it.isNotBlank() }
        if (userName != null) return userName
        return fallbackSenderName.takeIf { it.isNotBlank() && it != "Пользователь" } ?: "Новое сообщение"
    }

    private fun saveNotificationBaselines() {
        val seenEntries = lastSeenChatMsgId.entries.toList().takeLast(250)
        storage.putString(
            slotKey(KEY_LAST_SEEN_CHAT_MSG_IDS),
            seenEntries.joinToString(",") { (cid, mid) -> "$cid:$mid" }
        )
        val notifiedList = notifiedIncomingMsgIds.toList().takeLast(250)
        storage.putString(
            slotKey(KEY_NOTIFIED_MSG_IDS),
            notifiedList.joinToString(",")
        )
    }

    private fun emitIncomingAlertIfEligible(
        chat: MaxChat?,
        chatId: Long,
        msg: MaxMessage,
        isLivePush: Boolean,
        hadBaseline: Boolean,
        prevSeenId: Long
    ) {
        if (msg.isOutgoing || msg.id <= 0L) return
        val prev = maxOf(prevSeenId, lastSeenChatMsgId[chatId] ?: 0L)
        if (msg.id > (lastSeenChatMsgId[chatId] ?: 0L)) {
            lastSeenChatMsgId[chatId] = msg.id
        }
        val isNewMessage = isLivePush || (hadBaseline && msg.id > prev)
        if (!isNewMessage) return

        // For non-live sync/LOGIN catch-up, only alert unread messages from the last 24h
        // so initial/historical syncs never spam ancient messages while missed messages always notify.
        if (!isLivePush) {
            if (chat != null && chat.unreadCount <= 0) return
            val nowSec = platformEpochMillis() / 1000L
            val msgSec = msg.timestampSec.takeIf { it > 0L } ?: (msg.timestampMs / 1000L)
            if (msgSec > 0L && nowSec > msgSec && (nowSec - msgSec) > 86_400L) return
        }

        if (isAppInForeground && openChatId == chatId) return
        val chatMuted = chat?.isMuted == true ||
            _chats.value.firstOrNull { it.id == chatId }?.isMuted == true ||
            localMutedOverrideByChat[chatId] == true
        if (chatMuted) return

        if (notifiedIncomingMsgIds.add(msg.id)) {
            while (notifiedIncomingMsgIds.size > 400) {
                val iter = notifiedIncomingMsgIds.iterator()
                if (iter.hasNext()) { iter.next(); iter.remove() } else break
            }
            saveNotificationBaselines()
            _incomingMessageAlerts.tryEmit(msg)
        }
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

    private val deletedStoryIds = LinkedHashSet<Long>()
    private var deletedStoryIdsLoaded = false

    private fun ensureDeletedStoryIdsLoaded() {
        if (deletedStoryIdsLoaded) return
        deletedStoryIdsLoaded = true
        val raw = storage.getString(slotKey("deleted_story_ids")).orEmpty()
        if (raw.isNotBlank()) {
            raw.split(',').forEach { token ->
                token.trim().toLongOrNull()?.takeIf { it > 0L }?.let { deletedStoryIds.add(it) }
            }
        }
    }

    private fun saveDeletedStoryIds() {
        runCatching {
            val trimmed = deletedStoryIds.toList().takeLast(64)
            deletedStoryIds.clear()
            deletedStoryIds.addAll(trimmed)
            storage.putString(slotKey("deleted_story_ids"), trimmed.joinToString(","))
        }
    }

    private fun restoreLocalStories() {
        ensureDeletedStoryIdsLoaded()
        val raw = storage.getString(slotKey(KEY_LOCAL_STORIES)) ?: return
        runCatching {
            val nowSec = platformEpochMillis() / 1000L
            val list = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxStory.serializer()),
                raw
            ).filter {
                it.isPublishedToServer &&
                    it.id !in deletedStoryIds &&
                    (it.createdAtSec <= 0L || (nowSec - it.createdAtSec) < 86_400L)
            }
            if (list.isNotEmpty()) {
                mergeStories(list)
            }
        }
    }

    private fun saveLocalStories(list: List<MaxStory>) {
        ensureDeletedStoryIdsLoaded()
        runCatching {
            val nowSec = platformEpochMillis() / 1000L
            val fresh = list
                .filter {
                    it.isPublishedToServer &&
                        it.id !in deletedStoryIds &&
                        (it.createdAtSec <= 0L || (nowSec - it.createdAtSec) < 86_400L)
                }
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
        loadCachedAnimojiSets()
    }

    private fun loadCachedAnimojiSets() {
        runCatching {
            val raw = storage.getString(slotKey("cached_animoji_sets_v1")) ?: return
            val sets = MaxPacketCodec.json.decodeFromString(
                ListSerializer(MaxStickerSet.serializer()),
                raw
            )
            if (sets.isNotEmpty()) {
                _animojiSets.value = sets
            }
        }
    }

    private fun saveCachedAnimojiSets(sets: List<MaxStickerSet>) {
        runCatching {
            val encoded = MaxPacketCodec.json.encodeToString(
                ListSerializer(MaxStickerSet.serializer()),
                sets.take(20)
            )
            storage.putString(slotKey("cached_animoji_sets_v1"), encoded)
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
        ensureDeletedStoryIdsLoaded()
        if (incoming.isEmpty()) return
        val nowSec = platformEpochMillis() / 1000L
        val combined = LinkedHashMap<Long, MaxStory>()
        (_stories.value + incoming)
            .filter { it.id !in deletedStoryIds && (it.createdAtSec <= 0L || (nowSec - it.createdAtSec) < 86_400L) }
            .sortedByDescending { it.createdAtSec }
            .forEach { st ->
                val prev = combined[st.id]
                combined[st.id] = if (prev != null) {
                    st.copy(
                        isViewed = prev.isViewed || st.isViewed,
                        mediaUrl = st.mediaUrl?.takeIf { it.isNotBlank() } ?: prev.mediaUrl,
                        localPath = st.localPath?.takeIf { it.isNotBlank() } ?: prev.localPath,
                        caption = st.caption.ifBlank { prev.caption },
                        authorAvatarUrl = st.authorAvatarUrl?.takeIf { it.isNotBlank() } ?: prev.authorAvatarUrl,
                        authorName = if (st.authorName == "История" && prev.authorName != "История") prev.authorName else st.authorName,
                        viewsCount = maxOf(prev.viewsCount, st.viewsCount),
                        reactionsCount = maxOf(prev.reactionsCount, st.reactionsCount),
                        myReaction = st.myReaction.ifBlank { prev.myReaction }
                    )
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
        scope.launch {
            if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                runCatching {
                    sendRequest(MaxOpcode.VIDEO_CHAT_DELETE_HISTORY, buildJsonObject { put("all", JsonPrimitive(true)) })
                }
            }
        }
    }

    fun refreshCallHistory() {
        scope.launch {
            fetchCallHistoryFromServer()
        }
    }

    private suspend fun fetchCallHistoryFromServer() {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 6_000L)) return
        }
        val myId = _currentUser.value?.id ?: 0L
        val parsed = LinkedHashMap<String, MaxCallRecord>()

        fun parseCallPayload(resp: JsonObject) {
            // Format A: VIDEO_CHAT_HISTORY (79) messages with CALL attachment
            resp.arr("messages")?.forEach { el ->
                val msg = el.asObjOrNull() ?: return@forEach
                val attaches = msg.arr("attaches") ?: return@forEach
                val callAttach = attaches.firstOrNull { att ->
                    att.asObjOrNull()?.str("_type")?.equals("CALL", ignoreCase = true) == true ||
                        att.asObjOrNull()?.str("type")?.equals("CALL", ignoreCase = true) == true
                }?.asObjOrNull() ?: return@forEach
                val id = msg.str("id") ?: msg.longOrNull("id")?.toString() ?: return@forEach
                val sender = msg.longOrNull("sender") ?: 0L
                val outgoing = myId > 0L && sender == myId
                val contactIds = callAttach.arr("contactIds")?.mapNotNull { c ->
                    runCatching { c.jsonPrimitive.longOrNull }.getOrNull()
                }.orEmpty()
                val peerId = if (outgoing) {
                    contactIds.firstOrNull { it > 0L && it != myId } ?: 0L
                } else {
                    sender.takeIf { it > 0L } ?: contactIds.firstOrNull { it > 0L && it != myId } ?: 0L
                }
                val rawTime = msg.longOrNull("time") ?: 0L
                val tsSec = if (rawTime > 10_000_000_000L) rawTime / 1000L else rawTime
                val hangup = callAttach.str("hangupType")?.uppercase().orEmpty()
                val durRaw = callAttach.longOrNull("duration") ?: 0L
                val durSec = if (durRaw > 86_400L) (durRaw / 1000L).toInt() else durRaw.toInt()
                val callType = callAttach.str("callType")?.uppercase().orEmpty()
                val isVideo = callType == "VIDEO" || callAttach.boolOrNull("video") == true || callAttach.boolOrNull("isVideo") == true
                val hasJoinLink = !callAttach.str("joinLink").isNullOrBlank()
                val isMissed = !outgoing && (durSec <= 0 || hangup in setOf("MISSED", "CANCELED", "REJECTED"))
                val peerUser = if (peerId > 0L) usersById[peerId] else null
                val peerChat = if (peerId > 0L) _chats.value.firstOrNull { it.peerUserId == peerId } else null
                val peerName = when {
                    peerUser != null && peerUser.fullName.isNotBlank() -> peerUser.fullName
                    peerChat != null && peerChat.title.isNotBlank() -> peerChat.title
                    hasJoinLink -> "Групповой звонок MAX"
                    peerId > 0L -> "Пользователь #$peerId"
                    else -> "Звонок MAX"
                }
                parsed[id] = MaxCallRecord(
                    id = id,
                    peerUserId = peerId,
                    peerName = peerName,
                    peerAvatarUrl = peerUser?.avatarUrl ?: peerChat?.avatarUrl,
                    isOutgoing = outgoing,
                    isVideo = isVideo,
                    durationSec = durSec.coerceAtLeast(0),
                    timestampSec = tsSec,
                    isMissed = isMissed
                )
            }

            // Format B: Opcode 163 / items / calls / history rows
            val rows = resp.arr("items") ?: resp.arr("calls") ?: resp.arr("history") ?: resp.arr("callHistory")
            rows?.forEach { el ->
                val item = el.asObjOrNull() ?: return@forEach
                val id = item.str("historyId")
                    ?: item.longOrNull("historyId")?.toString()
                    ?: item.str("id")
                    ?: item.longOrNull("id")?.toString()
                    ?: return@forEach
                val caller = item.longOrNull("callerId") ?: item.longOrNull("sender") ?: 0L
                val chatId = item.longOrNull("chatId") ?: 0L
                val outgoing = myId > 0L && caller == myId
                val peerId = when {
                    !outgoing && caller > 0L -> caller
                    outgoing && chatId > 0L && myId > 0L -> chatId xor myId
                    else -> item.longOrNull("peerId") ?: item.longOrNull("userId") ?: 0L
                }
                val rawTime = item.longOrNull("time") ?: item.longOrNull("timestamp") ?: item.longOrNull("createdAt") ?: 0L
                val tsSec = if (rawTime > 10_000_000_000L) rawTime / 1000L else rawTime
                val durMs = item.longOrNull("durationMs") ?: item.longOrNull("duration") ?: 0L
                val durSec = if (durMs > 86_400L) (durMs / 1000L).toInt() else durMs.toInt()
                val hangup = item.str("hangupType")?.uppercase().orEmpty()
                val callType = item.str("callType")?.uppercase().orEmpty()
                val isVideo = callType == "VIDEO" || item.boolOrNull("video") == true || item.boolOrNull("isVideo") == true
                val hasJoinLink = !item.str("joinLink").isNullOrBlank()
                val isMissed = !outgoing && (durSec <= 0 || hangup in setOf("MISSED", "CANCELED", "REJECTED"))
                val peerUser = if (peerId > 0L) usersById[peerId] else null
                val peerChat = _chats.value.firstOrNull { (chatId != 0L && it.id == chatId) || (peerId > 0L && it.peerUserId == peerId) }
                val peerName = when {
                    peerUser != null && peerUser.fullName.isNotBlank() -> peerUser.fullName
                    peerChat != null && peerChat.title.isNotBlank() -> peerChat.title
                    hasJoinLink -> "Групповой звонок MAX"
                    peerId > 0L -> "Пользователь #$peerId"
                    else -> "Звонок MAX"
                }
                parsed[id] = MaxCallRecord(
                    id = id,
                    peerUserId = peerId,
                    peerName = peerName,
                    peerAvatarUrl = peerUser?.avatarUrl ?: peerChat?.avatarUrl,
                    isOutgoing = outgoing,
                    isVideo = isVideo,
                    durationSec = durSec.coerceAtLeast(0),
                    timestampSec = tsSec,
                    isMissed = isMissed
                )
            }
        }

        val probes = listOf(
            MaxOpcode.VIDEO_CHAT_HISTORY to buildJsonObject {
                put("fromTime", JsonPrimitive(0L))
                put("count", JsonPrimitive(50))
            },
            MaxOpcode.VIDEO_CHAT_HISTORY to buildJsonObject {
                put("forward", JsonPrimitive(false))
                put("count", JsonPrimitive(50))
            },
            MaxOpcode.VIDEO_CHAT_HISTORY_ALT to buildJsonObject {
                put("fromTime", JsonPrimitive(0L))
                put("count", JsonPrimitive(50))
            },
            MaxOpcode.VIDEO_CHAT_HISTORY_ALT to buildJsonObject {
                put("marker", JsonPrimitive(0L))
            }
        )

        for ((op, payload) in probes) {
            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) break
            val resp = runCatching { sendRequest(op, payload).getOrNull() }.getOrNull()
            if (resp != null) {
                val before = parsed.size
                parseCallPayload(resp)
                if (parsed.size > before) break
            }
        }

        if (parsed.isEmpty()) return

        val unknownPeers = parsed.values
            .map { it.peerUserId }
            .filter { it > 0L && usersById[it] == null }
            .distinct()
        if (unknownPeers.isNotEmpty()) {
            runCatching { hydrateUsersByIds(unknownPeers) }
        }

        val hydratedServer = parsed.values.map { rec ->
            val u = if (rec.peerUserId > 0L) usersById[rec.peerUserId] else null
            val c = if (rec.peerUserId > 0L) _chats.value.firstOrNull { it.peerUserId == rec.peerUserId } else null
            val resolvedName = u?.fullName?.takeIf { it.isNotBlank() }
                ?: c?.title?.takeIf { it.isNotBlank() }
                ?: rec.peerName
            val resolvedAvatar = u?.avatarUrl ?: c?.avatarUrl ?: rec.peerAvatarUrl
            rec.copy(peerName = resolvedName, peerAvatarUrl = resolvedAvatar)
        }

        val mergedById = LinkedHashMap<String, MaxCallRecord>()
        hydratedServer.forEach { mergedById[it.id] = it }
        _callHistory.value.forEach { localRec ->
            if (!mergedById.containsKey(localRec.id)) {
                mergedById[localRec.id] = localRec
            }
        }
        _callHistory.value = mergedById.values
            .sortedByDescending { it.timestampSec }
            .take(100)
        saveCallHistory()
    }

    private fun saveCachedSnapshot() {
        val snap = MaxCachedSnapshot(
            me = _currentUser.value,
            chats = _chats.value.filter { it.isSubscribed || it.kind == MaxChatKind.SAVED }.take(400),
            folders = _folders.value
        )
        runCatching {
            val encoded = MaxPacketCodec.json.encodeToString(MaxCachedSnapshot.serializer(), snap)
            storage.putString(slotKey(KEY_SNAPSHOT), encoded)
        }
    }

    private fun scheduleSaveCachedSnapshot(delayMs: Long = 600L) {
        saveCachedSnapshotJob?.cancel()
        saveCachedSnapshotJob = scope.launch {
            delay(delayMs)
            saveCachedSnapshot()
        }
    }

    private fun closeActiveSockets() {
        connectWatchdogJob?.cancel()
        connectionGeneration++
        callsSeed = null
        runCatching { binarySocket.close() }
        runCatching { webSocket.close() }
    }

    private fun connectSocket(forceConnectingStatus: Boolean = false) {
        reconnectJob?.cancel()
        connectWatchdogJob?.cancel()
        closeActiveSockets()
        seqCounter = 0
        clientSessionId = platformEpochMillis()
        val gen = connectionGeneration
        val method = when {
            pendingQrAuthOnOpen -> {
                val qrMethods = qrNegotiationMethods()
                qrMethods[qrStrategyIndex.coerceIn(0, qrMethods.lastIndex)]
            }
            pendingAuthMethodOverride != null -> pendingAuthMethodOverride!!
            else -> currentMethod()
        }
        transportMode = method.transportKind
        val isLegacyWire = effectiveUseLegacyWire()
        activeProfileOverride = if (pendingAuthMethodOverride == null &&
            transportMode == MaxTransportKind.TCP_BINARY &&
            isLegacyWire &&
            _connectionProtocolMode.value != MaxConnectionProtocolMode.LEGACY_V12
        ) {
            // When MODERN_V13 falls back to simplified handshake after rapid drops, keep an
            // up-to-date MAX version so the server does not reject it as outdated.
            MaxPacketCodec.legacyDeviceProfile(platformDeviceProfile())
        } else {
            method.profileOverride
        }
        activeBinaryVer = method.binaryProtocolVersion

        val effectiveTcpHost = if (transportMode == MaxTransportKind.TCP_BINARY && !serverRedirectHost.isNullOrBlank()) {
            serverRedirectHost!!
        } else {
            method.host
        }
        val effectiveTcpPort = if (transportMode == MaxTransportKind.TCP_BINARY && !serverRedirectHost.isNullOrBlank()) {
            serverRedirectPort
        } else {
            MaxEndpoints.TCP_PORT
        }
        serverRedirectHost = null
        serverRedirectPort = MaxEndpoints.TCP_PORT

        val appVerTag = activeProfileOverride?.appVersion ?: platformDeviceProfile().appVersion
        activeRouteSummary = when (transportMode) {
            MaxTransportKind.TCP_BINARY ->
                "TCP v$activeBinaryVer • $effectiveTcpHost • $appVerTag (${if (isLegacyWire) "1.2" else "подпись MAX"})"
            MaxTransportKind.WEBSOCKET_WEB ->
                "WebSocket • ${method.wsUrl.removePrefix("wss://").substringBefore('/')}"
        }
        refreshConnectionDiagnostics(connected = false)

        isSocketOpen = false
        isConnecting = true
        connectStartedAtMs = platformEpochMillis()
        handshakeCompleted = false
        sessionAuthenticated = false
        val hasCachedReadyUi = _authStage.value == MaxAuthStage.Ready && _chats.value.isNotEmpty()
        val nowForStatus = platformEpochMillis()
        val downTooLong = disconnectedSinceMs > 0L && (nowForStatus - disconnectedSinceMs) >= 6_000L
        if (forceConnectingStatus) {
            _connectionStatus.value = MaxConnectionStatus.CONNECTING
        } else if (!hasCachedReadyUi || downTooLong || reconnectAttempt >= 4) {
            _connectionStatus.value = if (reconnectAttempt == 0) {
                MaxConnectionStatus.CONNECTING
            } else {
                MaxConnectionStatus.RECONNECTING
            }
        }

        // Guard against silently hung TCP/TLS handshakes on flaky 4G towers; must exceed
        // the full worst-case TCP + TLS connect budget so healthy slow handshakes are never killed.
        val watchdogMs = 22_000L
        connectWatchdogJob = scope.launch {
            delay(watchdogMs)
            if (started && gen == connectionGeneration && isConnecting && !isSocketOpen) {
                closeActiveSockets()
                handleDisconnect("connect timeout")
            }
        }

        when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                binarySocket.connect(
                    host = effectiveTcpHost,
                    port = effectiveTcpPort,
                    listener = object : MaxBinarySocketListener {
                        override fun onOpen() {
                            scope.launch {
                                if (gen != connectionGeneration) return@launch
                                connectWatchdogJob?.cancel()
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
                                connectWatchdogJob?.cancel()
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
        if (methods.isEmpty()) return
        strategyIndex = (strategyIndex + 1) % methods.size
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
        if (!started) return
        if (!isSocketOpen && !isConnecting && reconnectJob?.isActive == true) {
            return
        }
        // Invalidate the dead connection generation immediately so any in-flight
        // performHandshakeAndAutoLogin coroutine woken up by failAllPending() exits cleanly
        // instead of calling closeActiveSockets() or double-rotating strategyIndex.
        connectWatchdogJob?.cancel()
        connectionGeneration++

        val wasHandshaked = handshakeCompleted
        val wasAuthenticated = sessionAuthenticated || _authStage.value is MaxAuthStage.Ready
        val wasTcpBinary = transportMode == MaxTransportKind.TCP_BINARY
        val transient = isTransientSocketDrop(reason)
        val nowMs = platformEpochMillis()
        val aliveMs = if (wasAuthenticated && lastLoginSuccessAtMs > 0L) {
            (nowMs - lastLoginSuccessAtMs).coerceAtLeast(0L)
        } else {
            -1L
        }
        lastDisconnectSummary = if (aliveMs >= 0L) {
            "Обрыв через ${(aliveMs / 1000L).coerceAtLeast(1L)}с: $reason"
        } else {
            "Сбой: $reason"
        }

        isSocketOpen = false
        isConnecting = false
        handshakeCompleted = false
        sessionAuthenticated = false
        lastConnectionError = if (transient) "переподключение к MAX" else reason
        pingJob?.cancel()
        realtimeSyncJob?.cancel()
        typingClearJobs.values.forEach { it.cancel() }
        typingClearJobs.clear()
        isRealtimeSyncInFlight = false
        deltaSyncInFlight = false
        configSyncInFlight = false
        failAllPending(
            if (transient) "Соединение с MAX переподключается"
            else "Соединение разорвано: $reason"
        )
        // Do NOT cancel in-flight media/file uploads on transient socket drops!
        // Upload coroutines wait for reconnect automatically and retry until delivered.

        val droppedDuringLogin = wasHandshaked && !sessionAuthenticated && hasSavedAuthToken()
        val isRapidDrop = (wasAuthenticated && aliveMs in 0L..15_000L) || droppedDuringLogin
        if (isRapidDrop) {
            rapidDisconnectStreak++
            if (wasTcpBinary) {
                if (_connectionProtocolMode.value == MaxConnectionProtocolMode.LEGACY_V12) {
                    // Keep LEGACY_V12 strictly authentic classic v1.1/v1.2 wire format; never morph into MODERN_V13.
                    useSimpleTcpHandshake = true
                    skipLogin2ForSession = true
                } else {
                    // If signed MODERN_V13 handshake/LOGIN drops immediately, switch cleanly to the
                    // minimal TCP v10 handshake on the very next reconnect so the session stabilizes.
                    useSimpleTcpHandshake = true
                    skipLogin2ForSession = true
                }
            }
        } else if (aliveMs >= 18_000L) {
            rapidDisconnectStreak = 0
        }

        if (!wasHandshaked) {
            consecutiveHandshakeFailures++
            val recentlyHealthyOnThisRoute = wasAuthenticated && aliveMs >= 18_000L
            val rotateThreshold = if (recentlyHealthyOnThisRoute) 2 else 1
            if (!pendingQrAuthOnOpen && consecutiveHandshakeFailures >= rotateThreshold) {
                advanceConnectionStrategy()
            }
            if (consecutiveHandshakeFailures >= 6) {
                storage.remove(slotKey(KEY_CONFIG_HASH))
                storage.remove(slotKey(KEY_STABLE_STRATEGY_ID))
                storage.putString(slotKey(KEY_MT_INSTANCE_ID), platformRandomUuid())
                consecutiveHandshakeFailures = 0
            }
        } else {
            consecutiveHandshakeFailures = 0
            val serverForcedReconnect = reason.startsWith("server reconnect", ignoreCase = true)
            val hasRedirect = !serverRedirectHost.isNullOrBlank()
            if (!pendingQrAuthOnOpen && !hasRedirect) {
                if (reconnectAttempt >= 2 || rapidDisconnectStreak >= 2 || (serverForcedReconnect && rapidDisconnectStreak >= 1)) {
                    advanceConnectionStrategy()
                }
            }
            if (reconnectAttempt >= 4 || rapidDisconnectStreak >= 4) {
                storage.remove(slotKey(KEY_CONFIG_HASH))
                storage.remove(slotKey(KEY_STABLE_STRATEGY_ID))
            }
        }
        refreshConnectionDiagnostics(connected = false)
        if (_authStage.value is MaxAuthStage.Loading &&
            !pendingQrAuthOnOpen &&
            storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
        ) {
            _authStage.value = MaxAuthStage.WaitPhoneNumber
        }
        if (disconnectedSinceMs == 0L) {
            disconnectedSinceMs = nowMs
        }
        val hasCachedReadyUi = wasAuthenticated && _chats.value.isNotEmpty()
        val downTooLong = (nowMs - disconnectedSinceMs) >= 6_000L
        if (!hasCachedReadyUi || downTooLong || reconnectAttempt >= 4) {
            _connectionStatus.value = MaxConnectionStatus.RECONNECTING
        }
        scheduleReconnect(fastRetry = !wasHandshaked && consecutiveHandshakeFailures <= 2 && rapidDisconnectStreak == 0)
    }

    private fun scheduleReconnect(fastRetry: Boolean = false) {
        if (!started) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val effectiveStep = maxOf(reconnectAttempt, rapidDisconnectStreak)
            val delayMs = if (fastRetry) {
                600L
            } else if (isAppInForeground) {
                when (effectiveStep) {
                    0 -> 900L
                    1 -> 1500L
                    2 -> 2500L
                    3 -> 4000L
                    else -> 6000L
                }
            } else {
                when (effectiveStep) {
                    0 -> 2000L
                    1 -> 4000L
                    2 -> 8000L
                    else -> 15000L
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
        val useLegacyWire = effectiveUseLegacyWire()
        return if (transportMode == MaxTransportKind.TCP_BINARY &&
            !useLegacyWire &&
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
                val err = helloRes.exceptionOrNull()
                if (isOutdatedVersionError(err)) {
                    maybeRefreshRemoteApkFingerprints(force = true)
                }
                val errCode = (err as? MaxProtocolException)?.errorCode?.takeIf { it.isNotBlank() }
                val reason = if (errCode != null) "SESSION_INIT: $errCode" else (err?.message ?: "Handshake failed")
                lastConnectionError = reason
                lastDisconnectSummary = "Сбой: $reason"
                closeActiveSockets()
                isSocketOpen = false
                isConnecting = false
                handshakeCompleted = false
                val hasCachedReadyUi = _authStage.value == MaxAuthStage.Ready && _chats.value.isNotEmpty()
                val nowHelloFail = platformEpochMillis()
                if (disconnectedSinceMs == 0L) disconnectedSinceMs = nowHelloFail
                if (!hasCachedReadyUi || (nowHelloFail - disconnectedSinceMs) >= 6_000L || reconnectAttempt >= 4) {
                    _connectionStatus.value = MaxConnectionStatus.RECONNECTING
                }
                refreshConnectionDiagnostics(connected = false)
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
                if (_authStage.value !is MaxAuthStage.Ready || _chats.value.isEmpty()) {
                    _connectionStatus.value = MaxConnectionStatus.SYNCING
                }
                val loginRes = performTokenLogin(savedToken)
                if (expectedGen != connectionGeneration) return
                if (loginRes.isFailure) {
                    val err = loginRes.exceptionOrNull()
                    if (isOutdatedVersionError(err)) {
                        maybeRefreshRemoteApkFingerprints(force = true)
                    }
                    val errCode = (err as? MaxProtocolException)?.errorCode?.takeIf { it.isNotBlank() }
                    val errMsg = err?.message.orEmpty()
                    if (isAuthInvalidError(err)) {
                        consecutiveLoginFailures = 0
                        forceLogoutForAuthError(
                            errMsg.ifBlank { "Ошибка авторизации. Войдите в аккаунт снова." }
                        )
                    } else {
                        // CRITICAL: Never stay stuck in SYNCING forever!
                        // Clear stale config hash, switch to clean handshake on first login failure,
                        // rotate transport/host strategy, close socket and reconnect.
                        consecutiveLoginFailures++
                        storage.remove(slotKey(KEY_CONFIG_HASH))
                        if (transportMode == MaxTransportKind.TCP_BINARY) {
                            useSimpleTcpHandshake = true
                            skipLogin2ForSession = true
                        }
                        if (consecutiveLoginFailures >= 2) {
                            advanceConnectionStrategy()
                        }
                        if (consecutiveLoginFailures >= 3) {
                            storage.putString(slotKey(KEY_MT_INSTANCE_ID), platformRandomUuid())
                            storage.remove(slotKey(KEY_AUTH_TRANSPORT))
                        }
                        closeActiveSockets()
                        val diagReason = when {
                            errCode != null -> "LOGIN: $errCode"
                            errMsg.isNotBlank() -> errMsg
                            else -> "Сбой обновления сессии MAX"
                        }
                        handleDisconnect(diagReason)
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
        sessionAuthenticated = false
        pendingTextOutbox.clear()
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
            val myGen = connectionGeneration
            var failedPings = 0
            var markedStable = false
            while (isSocketOpen && handshakeCompleted && myGen == connectionGeneration) {
                val isLegacy = _connectionProtocolMode.value == MaxConnectionProtocolMode.LEGACY_V12
                // Send the first clean PING at t=15s, then steady using PMS ping-interval-ms (default 25s)
                // so both MAX server idle timers and mobile carrier NAT bindings stay alive reliably.
                val steadyPingMs = _pmsConfig.value.pingIntervalMs
                delay(if (!markedStable) 15_000L else steadyPingMs)
                if (!isSocketOpen || !handshakeCompleted || myGen != connectionGeneration) break
                if (!markedStable && sessionAuthenticated) {
                    markedStable = true
                    rapidDisconnectStreak = 0
                    reconnectAttempt = 0
                    storage.putString(slotKey(KEY_STABLE_STRATEGY_ID), currentMethod().id)
                    refreshConnectionDiagnostics(connected = true)
                    maybeRefreshRemoteApkFingerprints()
                }
                val res = sendRequest(
                    MaxOpcode.PING,
                    buildJsonObject { put("interactive", JsonPrimitive(true)) }
                )
                if (res.isSuccess) {
                    failedPings = 0
                    rapidDisconnectStreak = 0
                    reconnectAttempt = 0
                    if (sessionAuthenticated && _connectionStatus.value != MaxConnectionStatus.READY) {
                        _connectionStatus.value = MaxConnectionStatus.READY
                    }
                    storage.putString(slotKey(KEY_STABLE_STRATEGY_ID), currentMethod().id)
                    refreshConnectionDiagnostics(connected = true)
                } else if (isSocketOpen) {
                    failedPings++
                    val idleMs = platformEpochMillis() - lastFrameReceivedMs
                    val maxFails = 3
                    val maxIdleMs = 90_000L
                    if (failedPings >= maxFails && idleMs > maxIdleMs) {
                        closeActiveSockets()
                        handleDisconnect("ping timeout")
                        break
                    }
                }
            }
        }
    }

    private suspend fun refreshSingleChatReadMarks(chatId: Long) {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return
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
                        cur[idx] = mergePreservingChatMetadata(
                            applyLocalPinOverride(applyLocalArchiveOverride(parsed)),
                            existing
                        ).copy(
                            isMuted = localMutedOverrideByChat[parsed.id] ?: parsed.isMuted
                        )
                        _chats.value = sortChats(cur)
                    } else if (parsed.id == openChatId || parsed.id in sessionOpenedChatIds) {
                        cur.add(
                            applyLocalPinOverride(applyLocalArchiveOverride(parsed)).copy(
                                isMuted = localMutedOverrideByChat[parsed.id] ?: parsed.isMuted
                            )
                        )
                        _chats.value = sortChats(cur)
                    }
                }
            }
            p.obj("chat")?.let { cObj -> recordChatParticipants(cObj) }
        }
    }

    private fun subscribeToChatRealtime(chatId: Long, subscribe: Boolean) {
        if (chatId == 0L || !isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return
        if (subscribe) {
            subscribedChatId = chatId
        } else if (subscribedChatId == chatId) {
            subscribedChatId = null
        }
        updateRealtimeSyncState()
        scope.launch {
            runCatching {
                sendRequest(
                    MaxOpcode.CHAT_SUBSCRIBE,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("subscribe", JsonPrimitive(subscribe))
                    }
                )
            }
        }
    }

    fun forceRealtimeSync() {
        scope.launch {
            runCatching { performRealtimeDeltaSync(reason = "manual", includeConfig = true) }
            openChatId?.let { cid ->
                subscribeToChatRealtime(cid, true)
                runCatching { refreshChatHistory(cid, backward = 30) }
                runCatching { refreshSingleChatReadMarks(cid) }
            }
            runCatching { refreshVisiblePeersPresence(force = true) }
        }
    }

    suspend fun refreshServerConfigNow(force: Boolean = false): Boolean {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return false
        val nowMs = platformEpochMillis()
        val ttlMs = _pmsConfig.value.configCmdTokenTtlSec * 1000L
        if (!force && lastConfigSyncMs > 0L && (nowMs - lastConfigSyncMs) < ttlMs && _pmsConfig.value.totalServerKeys > 0) {
            return false
        }
        if (configSyncInFlight || (!force && isOpcodeBackedOff(MaxOpcode.CONFIG))) return false
        configSyncInFlight = true
        return try {
            val savedHash = _pmsConfig.value.configHash
                .ifBlank { storage.getString(slotKey(KEY_CONFIG_HASH)).orEmpty() }
            val payload = buildJsonObject {
                put("settings", buildJsonObject {})
                if (savedHash.isNotBlank() && savedHash != MaxEndpoints.DEFAULT_CONFIG_HASH) {
                    put("hash", JsonPrimitive(savedHash))
                }
            }
            val res = sendRequest(MaxOpcode.CONFIG, payload)
            val body = res.getOrNull()
            if (body != null) {
                lastConfigSyncMs = platformEpochMillis()
                applyServerConfigContainer(body, "config_rpc")
                true
            } else {
                val err = res.exceptionOrNull() as? MaxProtocolException
                val code = err?.errorCode?.lowercase().orEmpty()
                if (code.contains("rate") || code.contains("limit") || code.contains("proto") || code.contains("unsupported")) {
                    recordOpcodeBackoff(MaxOpcode.CONFIG, 120_000L)
                }
                false
            }
        } finally {
            configSyncInFlight = false
        }
    }

    suspend fun performRealtimeDeltaSync(
        reason: String = "loop",
        includeConfig: Boolean = false
    ): Boolean {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return false
        if (deltaSyncInFlight && _pmsConfig.value.syncLoopFix) return false
        if (isOpcodeBackedOff(MaxOpcode.SYNC)) {
            refreshChats(force = true)
            if (includeConfig) refreshServerConfigNow(force = false)
            return false
        }
        deltaSyncInFlight = true
        return try {
            val pms = _pmsConfig.value
            val savedHash = pms.configHash.ifBlank { storage.getString(slotKey(KEY_CONFIG_HASH)).orEmpty() }
            val req = buildJsonObject {
                put("interactive", JsonPrimitive(true))
                put("chatsSync", JsonPrimitive(lastChatsSyncMarker))
                put("contactsSync", JsonPrimitive(if (pms.getBoolean(MaxPmsKeys.CONTACTS_SYNC_ENABLED, true)) lastContactsSyncMarker else -1L))
                put("presenceSync", JsonPrimitive(if (pms.getBoolean(MaxPmsKeys.PRESENCE_SYNC_ENABLED, true)) lastPresenceSyncMarker else -1L))
                put("draftsSync", JsonPrimitive(if (pms.getBoolean(MaxPmsKeys.DRAFTS_SYNC_ENABLED, true)) lastDraftsSyncMarker else -1L))
                put("chatsCount", JsonPrimitive(pms.syncChatsCount))
                if (includeConfig && savedHash.isNotBlank() && savedHash != MaxEndpoints.DEFAULT_CONFIG_HASH) {
                    put("configHash", JsonPrimitive(savedHash))
                }
            }
            val res = sendRequest(MaxOpcode.SYNC, req)
            val body = res.getOrNull()
            if (body != null) {
                lastDeltaSyncMs = platformEpochMillis()
                lastChatsSyncedAtMs = lastDeltaSyncMs
                lastChatListBgSyncMs = lastDeltaSyncMs
                applyLoginOrSyncPayload(body, incremental = true, source = "sync_$reason")
                if (includeConfig && body.obj("config") == null && body.obj("server") == null) {
                    refreshServerConfigNow(force = false)
                }
                true
            } else {
                val err = res.exceptionOrNull() as? MaxProtocolException
                val code = err?.errorCode?.lowercase().orEmpty()
                if (code.contains("proto") || code.contains("error") || code.contains("limit") || code.contains("denied") || code.contains("unsupported")) {
                    // Back off SYNC opcode gracefully and rely on live pushes + GET_CHATS safety net
                    recordOpcodeBackoff(MaxOpcode.SYNC, 90_000L)
                }
                refreshChats(force = true)
                if (includeConfig) refreshServerConfigNow(force = false)
                false
            }
        } finally {
            deltaSyncInFlight = false
        }
    }

    private suspend fun refreshVisiblePeersPresence(force: Boolean = false) {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return
        if (!_pmsConfig.value.getBoolean(MaxPmsKeys.PRESENCE_SYNC_ENABLED, true)) return
        if (!force && isOpcodeBackedOff(MaxOpcode.CONTACTS_PRESENCE)) return
        val nowMs = platformEpochMillis()
        val minIntervalMs = if (privacyTrackOnline) 8_000L else 12_000L
        if (!force && lastPresencePollMs > 0L && (nowMs - lastPresencePollMs) < minIntervalMs) return
        val myId = _currentUser.value?.id ?: 0L
        val targetIds = LinkedHashSet<Long>()
        openChatId?.let { cid ->
            _chats.value.firstOrNull { it.id == cid }?.peerUserId?.takeIf { it > 0L && it != myId }?.let { targetIds.add(it) }
        }
        val maxBatch = if (privacyTrackOnline) 45 else 25
        _chats.value.asSequence()
            .filter { it.kind == MaxChatKind.DIALOG }
            .mapNotNull { it.peerUserId }
            .filter { it > 0L && it != myId }
            .take(maxBatch)
            .forEach { targetIds.add(it) }
        if (targetIds.isEmpty()) return
        lastPresencePollMs = nowMs
        val res = sendRequest(
            MaxOpcode.CONTACTS_PRESENCE,
            buildJsonObject {
                put("contactIds", buildJsonArray { targetIds.forEach { add(JsonPrimitive(it)) } })
            }
        )
        val body = res.getOrNull()
        if (body != null) {
            applyPresenceContainer(body, myId)
        } else {
            val err = res.exceptionOrNull() as? MaxProtocolException
            val code = err?.errorCode?.lowercase().orEmpty()
            if (code.contains("proto") || code.contains("limit") || code.contains("unsupported")) {
                recordOpcodeBackoff(MaxOpcode.CONTACTS_PRESENCE, 60_000L)
            }
        }
    }

    private fun startRealtimeSyncLoop() {
        realtimeSyncJob?.cancel()
        realtimeSyncJob = scope.launch {
            val myGen = connectionGeneration
            var tick = 0
            while (started && isSocketOpen && handshakeCompleted && sessionAuthenticated && myGen == connectionGeneration) {
                delay(3_000L)
                if (!started || !isSocketOpen || !handshakeCompleted || !sessionAuthenticated || myGen != connectionGeneration) break
                if (_authStage.value != MaxAuthStage.Ready) continue
                if (isRealtimeSyncInFlight && _pmsConfig.value.syncLoopFix) continue
                isRealtimeSyncInFlight = true
                try {
                    tick++
                    val nowMs = platformEpochMillis()
                    val pms = _pmsConfig.value
                    if (!isAppInForeground) {
                        // Keep background socket synced via gentle delta SYNC every 30s as a safety net
                        // alongside live NOTIF_MESSAGE pushes.
                        if (nowMs - lastChatListBgSyncMs >= 30_000L) {
                            lastChatListBgSyncMs = nowMs
                            runCatching { performRealtimeDeltaSync(reason = "bg_loop") }
                        }
                        continue
                    }
                    val activeCid = openChatId
                    if (activeCid != null) {
                        if (subscribedChatId != activeCid) {
                            subscribeToChatRealtime(activeCid, true)
                        }
                        // Instant messages arrive via CHAT_SUBSCRIBE + NOTIF_MESSAGE (<100ms).
                        // Only run quiet safety-net CHAT_HISTORY poll if neither push nor poll happened for >= 30s
                        // (prevents 1Hz CHAT_HISTORY flooding that triggered MAX anti-flood disconnects).
                        val sincePushMs = nowMs - lastOpenChatPushMs
                        val sincePollMs = nowMs - lastOpenChatHistoryPollMs
                        if (sincePushMs >= 25_000L && sincePollMs >= 30_000L) {
                            lastOpenChatHistoryPollMs = nowMs
                            runCatching { refreshChatHistory(activeCid, backward = 20) }
                        }
                        if (tick % 15 == 0) {
                            runCatching { refreshSingleChatReadMarks(activeCid) }
                        }
                        if (nowMs - lastChatListBgSyncMs >= 45_000L) {
                            lastChatListBgSyncMs = nowMs
                            runCatching { performRealtimeDeltaSync(reason = "open_chat_bg") }
                        }
                    } else {
                        // On chat list: pushes deliver new messages immediately; gentle delta SYNC every 35s.
                        if (nowMs - lastChatListBgSyncMs >= 35_000L) {
                            lastChatListBgSyncMs = nowMs
                            runCatching { performRealtimeDeltaSync(reason = "chat_list") }
                        }
                    }

                    // Refresh live online/last-seen presence gently every ~45s
                    if (tick % 15 == 0) {
                        runCatching { refreshVisiblePeersPresence(force = false) }
                    }

                    // Renew server config only after TTL actually expires (LOGIN already delivers initial config)
                    val configTtlMs = pms.configCmdTokenTtlSec * 1000L
                    val configExpired = lastConfigSyncMs > 0L && (nowMs - lastConfigSyncMs) >= configTtlMs
                    if (configExpired) {
                        runCatching { refreshServerConfigNow(force = false) }
                    }
                } finally {
                    isRealtimeSyncInFlight = false
                }
            }
        }
    }

    private fun isPreAuthOpcode(opcode: Int): Boolean = when (opcode) {
        MaxOpcode.SESSION_INIT,
        MaxOpcode.PING,
        MaxOpcode.LOGIN,
        MaxOpcode.AUTH_REQUEST,
        MaxOpcode.AUTH,
        MaxOpcode.AUTH_CONFIRM,
        MaxOpcode.AUTH_LOGIN_CHECK_PASSWORD,
        MaxOpcode.AUTH_VALIDATE_PASSWORD,
        MaxOpcode.QR_AUTH_REQUEST,
        MaxOpcode.QR_AUTH_POLL,
        MaxOpcode.LOGIN_BY_QR,
        MaxOpcode.LOGOUT -> true
        else -> false
    }

    private suspend fun waitUntilReadyForRpc(
        requireLogin: Boolean,
        maxWaitMs: Long = 8_000L
    ): Boolean {
        fun isReadyNow(): Boolean = isSocketOpen && handshakeCompleted && (!requireLogin || sessionAuthenticated)
        if (isReadyNow()) return true
        if (started && !isSocketOpen && !isConnecting) {
            reconnectJob?.cancel()
            connectSocket()
        }
        val deadline = platformEpochMillis() + maxWaitMs
        while (platformEpochMillis() < deadline) {
            if (isReadyNow()) return true
            if (started && !isSocketOpen && !isConnecting && reconnectJob?.isActive != true) {
                connectSocket()
            }
            delay(30L)
        }
        return isReadyNow()
    }

    private suspend fun waitUntilConnected(maxWaitMs: Long = 5_000L): Boolean =
        waitUntilReadyForRpc(requireLogin = false, maxWaitMs = maxWaitMs)

    private suspend fun sendRequest(opcode: Int, payload: JsonObject): Result<JsonObject> {
        val needsHandshake = opcode != MaxOpcode.SESSION_INIT
        val needsLogin = !isPreAuthOpcode(opcode) && !storage.getString(slotKey(KEY_AUTH_TOKEN)).isNullOrBlank()
        if (needsHandshake) {
            val ready = isSocketOpen && handshakeCompleted && (!needsLogin || sessionAuthenticated)
            if (!ready) {
                val waitBudget = if (opcode == MaxOpcode.MSG_SEND) 10_000L else 6_000L
                val ok = if (opcode == MaxOpcode.PING) {
                    false
                } else {
                    waitUntilReadyForRpc(requireLogin = needsLogin, maxWaitMs = waitBudget)
                }
                if (!ok) {
                    return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
                }
            }
        } else if (!isSocketOpen) {
            return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
        }
        val seq = nextSeq()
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
        lastClientSendMs = platformEpochMillis()
        val result = withTimeoutOrNull(RESPONSE_TIMEOUT_MS) { deferred.await() }
        pendingResponses.remove(seq)
        if (result == null &&
            opcode != MaxOpcode.PING &&
            _connectionProtocolMode.value != MaxConnectionProtocolMode.LEGACY_V12 &&
            isSocketOpen &&
            handshakeCompleted &&
            !zombieProbeInFlight
        ) {
            val silentMs = platformEpochMillis() - lastFrameReceivedMs
            if (silentMs >= 45_000L) {
                zombieProbeInFlight = true
                scope.launch {
                    try {
                        val probe = sendRequest(
                            MaxOpcode.PING,
                            buildJsonObject { put("interactive", JsonPrimitive(true)) }
                        )
                        if (probe.isFailure && isSocketOpen && (platformEpochMillis() - lastFrameReceivedMs) >= 45_000L) {
                            closeActiveSockets()
                            handleDisconnect("zombie socket probe timeout")
                        }
                    } finally {
                        zombieProbeInFlight = false
                    }
                }
            }
        }
        return result ?: Result.failure(IllegalStateException("Сервер MAX не ответил вовремя"))
    }

    private suspend fun sendMapRequest(opcode: Int, payload: Map<String, Any?>): Result<JsonObject> {
        if (!isSocketOpen) {
            return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
        }
        val seq = nextSeq()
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
        lastClientSendMs = platformEpochMillis()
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

    private fun sendAck(seq: Int, opcode: Int, frameVer: Int = activeBinaryVer) {
        if (!isSocketOpen) return
        val emptyPayload = buildJsonObject { }
        val ackVer = if (frameVer in 10..11) frameVer else activeBinaryVer
        val sent = when (transportMode) {
            MaxTransportKind.TCP_BINARY -> {
                val frame = MaxPacketCodec.encodeBinaryFrame(
                    seq = seq,
                    opcode = opcode,
                    payload = emptyPayload,
                    cmd = MaxCmd.RESPONSE,
                    ver = ackVer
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
        if (sent) {
            lastClientSendMs = platformEpochMillis()
        }
    }

    private fun handleIncomingMaxFrame(frame: MaxFrame) {
        lastFrameReceivedMs = platformEpochMillis()
        if (isSocketOpen && handshakeCompleted && sessionAuthenticated && _connectionStatus.value != MaxConnectionStatus.READY) {
            _connectionStatus.value = MaxConnectionStatus.READY
        }
        if (frame.cmd == MaxCmd.RESPONSE || frame.cmd == MaxCmd.ERROR) {
            val waiter = pendingResponses.remove(frame.seq)
            if (waiter != null) {
                if (frame.cmd == MaxCmd.ERROR) {
                    val errCode = frame.payload.str("error").orEmpty()
                    val serverMsg = frame.payload.str("message").orEmpty()
                    val localized = frame.payload.str("localizedMessage")
                        ?: serverMsg.takeIf { it.isNotBlank() }
                        ?: errCode
                        ?: "Ошибка MAX (${frame.opcode})"
                    val ex = MaxProtocolException(
                        errorCode = errCode,
                        localizedText = localized,
                        opcode = frame.opcode,
                        serverMessage = serverMsg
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
            if (frame.opcode != MaxOpcode.RECONNECT && _pmsConfig.value.getBoolean(MaxPmsKeys.PUSH_DELIVERY_ACK_ENABLED, true)) {
                sendAck(frame.seq, frame.opcode, frame.ver)
            }
            if (_pmsConfig.value.useSuspendServerNotifs && frame.opcode != MaxOpcode.RECONNECT) {
                scope.launch {
                    runCatching { handleServerPush(frame.opcode, frame.payload) }
                }
            } else {
                handleServerPush(frame.opcode, frame.payload)
            }
        }
    }

    private fun clearTypingIndicator(chatId: Long) {
        typingClearJobs.remove(chatId)?.cancel()
        if (_chats.value.any { it.id == chatId && it.typingText != null }) {
            _chats.value = _chats.value.map { c ->
                if (c.id == chatId) c.copy(typingText = null) else c
            }
        }
    }

    private fun isKnownBotUser(userId: Long): Boolean {
        if (userId <= 0L) return false
        if (usersById[userId]?.isBot == true) return true
        return _chats.value.any { it.peerUserId == userId && it.kind == MaxChatKind.BOT }
    }

    private fun markUserOnlineLocally(userId: Long) {
        if (userId <= 0L || isKnownBotUser(userId)) return
        val nowSec = platformEpochMillis() / 1000L
        presenceByUserId[userId] = true to nowSec
        if (privacyTrackOnline) {
            val prevTracked = observedLastOnlineByUserId[userId] ?: 0L
            if (nowSec - prevTracked >= 15L) {
                observedLastOnlineByUserId[userId] = nowSec
                saveObservedOnlineTimestamps()
            }
        }
        val existing = usersById[userId]
        if (existing != null && !existing.isBot && (!existing.isOnline || nowSec - existing.lastSeenSeconds > 30L)) {
            usersById[userId] = existing.copy(isOnline = true, lastSeenSeconds = nowSec)
        }
        if (_chats.value.any { it.kind == MaxChatKind.DIALOG && it.peerUserId == userId && (!it.isOnline || nowSec - it.lastSeenSeconds > 30L) }) {
            _chats.value = _chats.value.map { c ->
                if (c.kind == MaxChatKind.DIALOG && c.peerUserId == userId) {
                    c.copy(isOnline = true, lastSeenSeconds = maxOf(c.lastSeenSeconds, nowSec))
                } else c
            }
        }
    }

    private fun applyPresenceEntry(uid: Long, presenceObj: JsonObject, myId: Long) {
        if (uid <= 0L) return
        if (isKnownBotUser(uid)) {
            presenceByUserId.remove(uid)
            usersById[uid]?.let { existingBot ->
                if (existingBot.isOnline || existingBot.lastSeenSeconds != 0L) {
                    usersById[uid] = existingBot.copy(isOnline = false, lastSeenSeconds = 0L)
                }
            }
            if (_chats.value.any { it.peerUserId == uid && (it.isOnline || it.lastSeenSeconds != 0L) }) {
                _chats.value = _chats.value.map { c ->
                    if (c.peerUserId == uid) c.copy(isOnline = false, lastSeenSeconds = 0L) else c
                }
            }
            return
        }
        val rawSeen = presenceObj.longOrNull("seen")
            ?: presenceObj.longOrNull("lastSeen")
            ?: presenceObj.longOrNull("time")
            ?: 0L
        val seen = MaxMappers.normalizeTimestampSec(rawSeen)
        val statusStr = presenceObj.str("status")?.uppercase()
        val nowSec = platformEpochMillis() / 1000L
        val statusOnline = when {
            statusStr == "ONLINE" || statusStr == "ACTIVE" -> true
            statusStr == "OFFLINE" || statusStr == "INACTIVE" -> false
            presenceObj.boolOrNull("online") != null -> presenceObj.boolOrNull("online") == true
            seen > 0L -> (nowSec - seen) in -60L..120L
            else -> false
        }
        val prevCached = presenceByUserId[uid]
        if (privacyTrackOnline && (statusOnline || (prevCached?.first == true && !statusOnline))) {
            observedLastOnlineByUserId[uid] = nowSec
            saveObservedOnlineTimestamps()
        } else if (privacyTrackOnline && seen > 0L) {
            val prevTracked = observedLastOnlineByUserId[uid] ?: 0L
            if (seen > prevTracked) {
                observedLastOnlineByUserId[uid] = seen
                saveObservedOnlineTimestamps()
            }
        }
        val resolvedSeen = effectiveLastSeenSec(
            uid,
            if (seen > 0L) seen else if (statusOnline) nowSec else (usersById[uid]?.lastSeenSeconds ?: 0L)
        )
        presenceByUserId[uid] = statusOnline to resolvedSeen
        val existing = usersById[uid]
        if (existing != null) {
            val updated = existing.copy(
                isOnline = statusOnline,
                lastSeenSeconds = if (resolvedSeen > 0L) resolvedSeen else existing.lastSeenSeconds
            )
            usersById[uid] = updated
            if (uid == myId) _currentUser.value = updated
        }
        if (_chats.value.any { it.kind == MaxChatKind.DIALOG && it.peerUserId == uid && (it.isOnline != statusOnline || it.lastSeenSeconds != resolvedSeen) }) {
            _chats.value = _chats.value.map { c ->
                if (c.kind == MaxChatKind.DIALOG && c.peerUserId == uid) {
                    c.copy(
                        isOnline = statusOnline,
                        lastSeenSeconds = if (resolvedSeen > 0L) resolvedSeen else c.lastSeenSeconds
                    )
                } else c
            }
        }
    }

    private fun applyPresenceContainer(payload: JsonObject, myId: Long) {
        val singleUid = payload.longOrNull("userId")
            ?: payload.longOrNull("contactId")
            ?: payload.longOrNull("id")
        val presenceObj = payload.obj("presence")
        if (singleUid != null && singleUid > 0L) {
            applyPresenceEntry(singleUid, presenceObj ?: payload, myId)
            return
        }
        val mapContainer = presenceObj ?: payload.obj("presences") ?: payload.obj("contactsPresence")
        if (mapContainer != null) {
            for ((key, value) in mapContainer) {
                val uid = key.toLongOrNull() ?: continue
                val entryObj = value.asObjOrNull()
                if (entryObj != null) {
                    applyPresenceEntry(uid, entryObj, myId)
                } else {
                    val seenRaw = runCatching { value.jsonPrimitive.longOrNull }.getOrNull()
                    if (seenRaw != null) {
                        applyPresenceEntry(
                            uid,
                            buildJsonObject { put("seen", JsonPrimitive(seenRaw)) },
                            myId
                        )
                    }
                }
            }
        }
        payload.arr("presences")?.forEach { el ->
            el.asObjOrNull()?.let { item ->
                val uid = item.longOrNull("userId") ?: item.longOrNull("contactId") ?: item.longOrNull("id") ?: return@let
                applyPresenceEntry(uid, item.obj("presence") ?: item, myId)
            }
        }
    }

    private fun handleRealtimeMarkPush(payload: JsonObject, myId: Long) {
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
            if (chatId == openChatId) {
                lastOpenChatPushMs = platformEpochMillis()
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
                    isAppInForeground && chatId == openChatId && !privacyGhostRead -> 0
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

    private fun handleRealtimeTypingPush(payload: JsonObject, myId: Long) {
        val chatId = payload.longOrNull("chatId") ?: return
        val userId = payload.longOrNull("userId") ?: 0L
        if (userId == myId) return
        if (userId > 0L) markUserOnlineLocally(userId)
        val rawType = (payload.str("type") ?: payload.str("action") ?: "").uppercase()
        val actionVerb = when {
            rawType.contains("AUDIO") || rawType.contains("VOICE") -> "записывает голосовое…"
            rawType.contains("VIDEO_MSG") || rawType.contains("VIDEO_NOTE") || rawType.contains("ROUND") -> "записывает кружок…"
            rawType.contains("VIDEO") -> "отправляет видео…"
            rawType.contains("PHOTO") || rawType.contains("IMAGE") -> "выбирает фото…"
            rawType.contains("FILE") -> "отправляет файл…"
            rawType.contains("STICKER") -> "выбирает стикер…"
            else -> "печатает…"
        }
        val chat = _chats.value.firstOrNull { it.id == chatId }
        val isGroupOrChannel = chat?.kind == MaxChatKind.GROUP || chat?.kind == MaxChatKind.CHANNEL
        val who = usersById[userId]?.firstName?.takeIf { it.isNotBlank() }
        val label = if (isGroupOrChannel && who != null) "$who $actionVerb" else actionVerb
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(typingText = label) else it
        }
        val timeoutMs = _pmsConfig.value.typingTimeoutMs
        typingClearJobs[chatId]?.cancel()
        typingClearJobs[chatId] = scope.launch {
            delay(timeoutMs)
            typingClearJobs.remove(chatId)
            _chats.value = _chats.value.map {
                if (it.id == chatId && it.typingText == label) it.copy(typingText = null) else it
            }
        }
    }

    private fun handleServerPush(opcode: Int, payload: JsonObject) {
        val myId = _currentUser.value?.id ?: 0L
        val nowMs = platformEpochMillis()
        if (opcode != MaxOpcode.RECONNECT) {
            lastPushEventMs = nowMs
            pushEventsCount++
            updateRealtimeSyncState("push_$opcode")
        }
        when (opcode) {
            MaxOpcode.RECONNECT -> {
                val redirectHost = payload.str("host")?.trim()?.takeIf {
                    it.isNotBlank() && (it.endsWith("oneme.ru", ignoreCase = true) || it.endsWith("max.ru", ignoreCase = true))
                }
                val redirectPort = payload.intOrNull("port")?.takeIf { it in 80..65535 } ?: MaxEndpoints.TCP_PORT
                if (redirectHost != null && transportMode == MaxTransportKind.TCP_BINARY) {
                    serverRedirectHost = redirectHost
                    serverRedirectPort = redirectPort
                }
                closeActiveSockets()
                handleDisconnect(
                    if (redirectHost != null) "server reconnect -> $redirectHost" else "server reconnect"
                )
            }
            MaxOpcode.NOTIF_MESSAGE -> {
                val chatId = payload.longOrNull("chatId") ?: return
                val msgObj = payload.obj("message") ?: return
                val commentPostId = payload.longOrNull("postId") ?: 0L
                if (commentPostId > 0L) {
                    // Built-in MAX channel comment push: never insert into main channel message feed,
                    // just increment the parent post's comment counter.
                    val existing = _messagesByChat.value[chatId].orEmpty()
                    if (existing.any { it.id == commentPostId }) {
                        _messagesByChat.value = _messagesByChat.value + (
                            chatId to existing.map { m ->
                                if (m.id == commentPostId) m.copy(replyCount = m.replyCount + 1) else m
                            }
                        )
                    }
                    return
                }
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
                    if (chatId == openChatId) {
                        lastOpenChatPushMs = nowMs
                    }
                    return
                }
                val parsed = MaxMappers.parseMessage(msgObj, chatId, myId, usersById) ?: return
                val pushCid = msgObj.longOrNull("cid")
                clearTypingIndicator(chatId)
                if (!parsed.isOutgoing && parsed.senderId > 0L) {
                    markUserOnlineLocally(parsed.senderId)
                }
                val peerMark = chatPeerReadMarks[chatId] ?: 0L
                val enriched = if (parsed.isOutgoing && peerMark > 0L && parsed.timestampMs <= peerMark) {
                    parsed.copy(isRead = true)
                } else {
                    parsed
                }
                if (pushCid != null && pushCid < 0L) {
                    val outboxMatch = pendingTextOutbox.remove(pushCid)
                    val mergedPush = if (outboxMatch != null && enriched.entities.isEmpty() && outboxMatch.entities.isNotEmpty()) {
                        enriched.copy(entities = outboxMatch.entities)
                    } else enriched
                    replaceOptimisticMessage(chatId, pushCid, mergedPush)
                } else {
                    upsertMessage(chatId, enriched)
                }
                scheduleSaveRecentMessages()
                updateChatFromIncomingMessage(chatId, enriched)
                if (chatId == openChatId) {
                    lastOpenChatPushMs = nowMs
                }
                if (!enriched.isOutgoing) {
                    if (isAppInForeground && openChatId == chatId) {
                        lastSeenChatMsgId[chatId] = maxOf(lastSeenChatMsgId[chatId] ?: 0L, enriched.id)
                        if (!privacyGhostRead) {
                            markChatRead(chatId)
                        }
                    } else {
                        emitIncomingAlertIfEligible(
                            chat = _chats.value.firstOrNull { it.id == chatId },
                            chatId = chatId,
                            msg = enriched,
                            isLivePush = true,
                            hadBaseline = true,
                            prevSeenId = lastSeenChatMsgId[chatId] ?: 0L
                        )
                    }
                }
            }
            MaxOpcode.NOTIF_TYPING, MaxOpcode.NOTIF_MARK -> {
                // MAX wire uses 129 = NOTIF_TYPING, 130 = NOTIF_MARK; inspect payload keys too
                // so both revisions work with 100% accuracy.
                val looksLikeReadMark = payload.containsKey("mark") ||
                    payload.containsKey("unread") ||
                    payload.containsKey("markAsUnread") ||
                    (opcode == MaxOpcode.NOTIF_MARK && !payload.containsKey("type"))
                if (looksLikeReadMark) {
                    handleRealtimeMarkPush(payload, myId)
                } else {
                    handleRealtimeTypingPush(payload, myId)
                }
            }
            MaxOpcode.NOTIF_CONTACT -> {
                var changed = false
                payload.obj("contact")?.let { cObj ->
                    val cid = cObj.longOrNull("id") ?: -1L
                    MaxMappers.parseUser(cObj, usersById[cid])?.let { u ->
                        usersById[u.id] = u
                        if (u.id == myId) _currentUser.value = u
                        changed = true
                    }
                }
                payload.arr("contacts")?.forEach { el ->
                    el.asObjOrNull()?.let { cObj ->
                        val cid = cObj.longOrNull("id") ?: -1L
                        MaxMappers.parseUser(cObj, usersById[cid])?.let { u ->
                            usersById[u.id] = u
                            if (u.id == myId) _currentUser.value = u
                            changed = true
                        }
                    }
                }
                if (changed) {
                    _contacts.value = usersById.values.filter {
                        it.id != myId && !it.isBlocked && (it.isContact || (!it.isBot && it.phone.isNotBlank()))
                    }
                    rebuildBlockedUsersState()
                    applyHydratedUsersToChats()
                }
            }
            MaxOpcode.NOTIF_PRESENCE -> {
                applyPresenceContainer(payload, myId)
            }
            MaxOpcode.NOTIF_CONFIG -> {
                applyServerConfigContainer(payload, "notif_config")
            }
            MaxOpcode.NOTIF_CHAT -> {
                val chatObj = payload.obj("chat") ?: return
                val statusUpper = chatObj.str("status")?.uppercase().orEmpty()
                val chatIdRaw = chatObj.longOrNull("id") ?: 0L
                if (chatIdRaw != 0L && (statusUpper == "REMOVED" || statusUpper == "DELETED")) {
                    _chats.value = _chats.value.filterNot { it.id == chatIdRaw }
                    saveCachedSnapshot()
                    return
                }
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
                            clearTypingIndicator(chatId)
                            val prevMsgs = _messagesByChat.value[chatId].orEmpty()
                            val lastMs = parsedLast.timestampMs.takeIf { it > 0L } ?: (parsedLast.timestampSec * 1000L)
                            // Heal any false-positive deleted flag if server confirms this message is live
                            if (parsedLast.id > 0L && deletedMessagesByChat[chatId]?.remove(parsedLast.id) != null) {
                                saveDeletedMessages()
                            }
                            // Only treat older incoming messages as rolled-back deleted; never flag own freshly sent
                            // outgoing messages or messages within a 25s grace window due to stale NOTIF_CHAT pushes.
                            val newerThanLast = prevMsgs.filter { m ->
                                val ts = m.timestampMs.takeIf { it > 0L } ?: (m.timestampSec * 1000L)
                                m.id > 0L &&
                                    !m.isOutgoing &&
                                    !m.isSending &&
                                    !m.isFailed &&
                                    !m.isDeletedByPeer &&
                                    m.id != parsedLast.id &&
                                    (ts - lastMs) > 3_000L &&
                                    (nowMs - ts) > 25_000L
                            }
                            if (newerThanLast.isNotEmpty()) {
                                retainOrRemoveDeletedMessages(chatId, newerThanLast.map { it.id }.toSet())
                            }
                            val prevSeenId = lastSeenChatMsgId[chatId] ?: _chats.value.firstOrNull { it.id == chatId }?.lastMessageId ?: 0L
                            if (prevMsgs.none { it.id == parsedLast.id }) {
                                upsertMessage(chatId, parsedLast)
                                scheduleSaveRecentMessages()
                                if (chatId == openChatId) {
                                    lastOpenChatPushMs = nowMs
                                }
                            }
                            if (!parsedLast.isOutgoing && parsedLast.id > prevSeenId) {
                                emitIncomingAlertIfEligible(
                                    chat = rawChat,
                                    chatId = chatId,
                                    msg = parsedLast,
                                    isLivePush = true,
                                    hadBaseline = true,
                                    prevSeenId = prevSeenId
                                )
                            }
                        }
                    }
                }
                val prevChat = _chats.value.firstOrNull { it.id == chatId }
                val chat = mergePreservingChatMetadata(
                    adjustChatUnreadForLocalReadState(applyLocalPinOverride(applyLocalArchiveOverride(applyLocalMuteOverride(rawChat)))),
                    prevChat
                )
                upsertChat(chat)
                if (chatObj.containsKey("pinnedMessage") || chatObj.containsKey("pinnedMessageId") || chatObj.containsKey("pinnedMsgId") || chatObj.containsKey("pinnedMessageIds") || chatObj.containsKey("pinnedMessages") || chatObj.containsKey("pins")) {
                    val embeddedPins = MaxMappers.extractPinnedMessagesFromChatObject(chatObj, chatId, myId, usersById)
                    embeddedPins.forEach { pm -> cachePinnedMessageForChat(chatId, pm) }
                    val serverPins = buildList {
                        rawChat.pinnedMessageIds.forEach { if (it > 0L && it !in this) add(it) }
                        embeddedPins.forEach { if (it.id > 0L && it.id !in this) add(it.id) }
                        rawChat.pinnedMessageId?.takeIf { it > 0L && it !in this }?.let { add(it) }
                    }
                    if (serverPins.isNotEmpty()) {
                        recordDiscoveredServerPinIds(chatId, serverPins)
                    } else if ((pinnedMessageIdsByChat[chatId]?.size ?: 0) <= 1) {
                        if (pinnedMessageIdsByChat.remove(chatId) != null) savePinnedMessagesByChat()
                    }
                    syncPinnedMessageInChat(chatId)
                }
                if (isAppInForeground && chatId == openChatId && !privacyGhostRead && rawChat.unreadCount > 0) {
                    markChatRead(chatId)
                }
            }
            MaxOpcode.NOTIF_ATTACH -> {
                // Media attachment processing finished on MAX servers; refresh open chat to hydrate processed URLs
                val targetCid = payload.longOrNull("chatId") ?: openChatId
                if (targetCid != null && targetCid == openChatId) {
                    scope.launch { runCatching { refreshChatHistory(targetCid, backward = 15) } }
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
                    if (chatId == openChatId) {
                        lastOpenChatPushMs = nowMs
                    }
                }
            }
            MaxOpcode.NOTIF_MSG_REACTIONS_CHANGED, MaxOpcode.NOTIF_REACTION -> {
                val chatId = payload.longOrNull("chatId") ?: return
                if (chatId == openChatId) {
                    lastOpenChatPushMs = nowMs
                }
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
                // Never burst 15-40 sticker RPCs automatically right after LOGIN; just mark cache stale
                // so stickers refresh on demand when the user actually opens the sticker picker.
                lastStickerSyncMs = 0L
            }
            MaxOpcode.NOTIF_TRANSCRIPTION_RESULT -> {
                val source = payload.obj("message") ?: payload
                val mid = source.longOrNull("messageId")
                    ?: source.longOrNull("msgId")
                    ?: source.str("messageId")?.toLongOrNull()
                    ?: source.str("msgId")?.toLongOrNull()
                    ?: payload.longOrNull("messageId")
                    ?: payload.str("messageId")?.toLongOrNull()
                    ?: return
                val raw = (source.str("transcription") ?: source.str("text") ?: payload.str("transcription") ?: payload.str("text")).orEmpty().trim()
                val status = source.intOrNull("transcriptionStatus")
                    ?: payload.intOrNull("transcriptionStatus")
                    ?: if (raw.isNotEmpty()) 1 else 0
                if (status == 1 || raw.isNotEmpty()) {
                    val text = raw.ifEmpty { "Не удалось распознать речь" }
                    _voiceTranscriptions.value = _voiceTranscriptions.value + (mid to text)
                    _transcribingMessageIds.value = _transcribingMessageIds.value - mid
                } else if (status < 0) {
                    _transcribingMessageIds.value = _transcribingMessageIds.value - mid
                }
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
            MaxOpcode.NOTIF_CALLBACK_ANSWER -> {
                val chatId = payload.longOrNull("chatId")
                val answerText = payload.str("text")
                    ?: payload.str("message")
                    ?: payload.str("notification")
                    ?: payload.str("toast")
                if (!answerText.isNullOrBlank()) {
                    _errors.tryEmit(answerText)
                }
                if (chatId != null && chatId != 0L) {
                    scope.launch { refreshChatHistory(chatId) }
                }
            }
            MaxOpcode.NOTIF_FOLDERS -> {
                val rawFolders = extractFoldersArrayFromContainer(payload)
                if (rawFolders != null) {
                    applyFoldersAndFavorites(rawFolders)
                    saveCachedSnapshot()
                } else {
                    fetchFolders()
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
                    if (ownerId > 0L && !isPostLoginQuietWindow()) {
                        scope.launch { fetchStoriesForOwners(listOf(ownerId to ownerType)) }
                    }
                }
            }
            MaxOpcode.NOTIF_CALL -> {
                ensureEndedCallIdsLoaded()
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
                val isEndEvent = event in setOf(
                    "HANGUP", "ENDED", "DECLINED", "CANCELLED", "CANCELED",
                    "MISSED", "TIMEOUT", "BUSY", "REJECTED", "FINISHED", "ABORTED", "STOP"
                )
                if (isEndEvent) {
                    incomingCallTimeoutJob?.cancel()
                    incomingCallTimeoutJob = null
                    rememberEndedCallId(callId)
                    closeCallSignalingSocket()
                    val active = _activeCall.value
                    if (active != null && (active.callId == callId || callId.startsWith("call_"))) {
                        val wasMissed = event in setOf("DECLINED", "CANCELLED", "CANCELED", "MISSED", "TIMEOUT")
                        recordCallToHistory(active, missed = wasMissed)
                        _activeCall.value = active.copy(phase = MaxCallPhase.ENDED)
                        scope.launch {
                            delay(900L)
                            if (_activeCall.value?.callId == active.callId) {
                                _activeCall.value = null
                            }
                        }
                    }
                } else if (event == "ANSWERED" || event == "ACCEPTED") {
                    incomingCallTimeoutJob?.cancel()
                    incomingCallTimeoutJob = null
                    _activeCall.value = _activeCall.value?.copy(
                        phase = MaxCallPhase.CONNECTING
                    )
                } else {
                    // Guard against replayed / yesterday's stale incoming call pushes!
                    if (callId in endedOrSeenCallIds) {
                        return
                    }
                    if (_activeCall.value?.callId == callId) {
                        return
                    }
                    val nowMs = platformEpochMillis()
                    val rawTs = payload.longOrNull("time")
                        ?: payload.longOrNull("timestamp")
                        ?: payload.longOrNull("createdAt")
                        ?: payload.longOrNull("sentAt")
                        ?: payload.longOrNull("date")
                        ?: payload.longOrNull("serverTime")
                        ?: decodedVcp?.longOrNull("ts")
                        ?: decodedVcp?.longOrNull("t")
                        ?: decodedVcp?.longOrNull("iat")
                        ?: decodedVcp?.longOrNull("createdAt")
                        ?: decodedVcp?.longOrNull("time")
                    val callTsMs = rawTs?.let { if (it in 1L..99_999_999_999L) it * 1000L else it }
                    val rawExp = payload.longOrNull("exp")
                        ?: payload.longOrNull("expiresAt")
                        ?: decodedVcp?.longOrNull("exp")
                        ?: decodedVcp?.longOrNull("expiresAt")
                    val expMs = rawExp?.let { if (it in 1L..99_999_999_999L) it * 1000L else it }
                    val isTooOld = callTsMs != null && callTsMs > 0L && (nowMs - callTsMs) > 45_000L
                    val isExpired = expMs != null && expMs > 0L && nowMs > expMs
                    if (isTooOld || isExpired) {
                        rememberEndedCallId(callId)
                        return
                    }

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
                    val incomingCall = MaxActiveCall(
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
                    _activeCall.value = incomingCall

                    // Auto-timeout ringing after 45s so missed calls never ring forever
                    incomingCallTimeoutJob?.cancel()
                    incomingCallTimeoutJob = scope.launch {
                        delay(45_000L)
                        val cur = _activeCall.value
                        if (cur != null && cur.callId == callId && cur.phase == MaxCallPhase.INCOMING_RINGING) {
                            rememberEndedCallId(callId)
                            recordCallToHistory(cur, missed = true)
                            closeCallSignalingSocket()
                            _activeCall.value = null
                        }
                    }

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
                // Forward-compatible real-time push fallback for newer server opcodes
                if (payload.containsKey("config") || payload.containsKey("server") || payload.containsKey("pms")) {
                    applyServerConfigContainer(payload, "push_$opcode")
                }
                if (payload.containsKey("presence") || payload.containsKey("presences")) {
                    applyPresenceContainer(payload, myId)
                }
                if (payload.containsKey("folders") || payload.containsKey("chatFolders")) {
                    (payload.arr("folders") ?: payload.arr("chatFolders"))?.mapNotNull { el ->
                        el.asObjOrNull()?.let { MaxMappers.parseFolder(it) }
                    }?.let {
                        _folders.value = it
                        saveCachedSnapshot()
                    }
                }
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
        reconnectJob?.cancel()
        connectWatchdogJob?.cancel()
        reconnectAttempt = 0
        rapidDisconnectStreak = 0
        consecutiveHandshakeFailures = 0
        consecutiveLoginFailures = 0
        zombieProbeInFlight = false
        clearAuthMethodOverride()
        useSimpleTcpHandshake = _connectionProtocolMode.value == MaxConnectionProtocolMode.LEGACY_V12
        skipLogin2ForSession = _connectionProtocolMode.value == MaxConnectionProtocolMode.LEGACY_V12
        serverRedirectHost = null
        serverRedirectPort = MaxEndpoints.TCP_PORT
        lastConnectionError = null
        storage.remove(slotKey(KEY_STABLE_STRATEGY_ID))
        platformResetNetworkCooldowns()
        val methods = negotiationMethods()
        if (methods.isNotEmpty()) {
            strategyIndex = if (!sessionAuthenticated || !isSocketOpen) {
                (strategyIndex + 1) % methods.size
            } else {
                preferredInitialStrategyIndex()
            }
        }
        _connectionStatus.value = MaxConnectionStatus.CONNECTING
        connectSocket(forceConnectingStatus = true)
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

    private fun isOutdatedVersionError(err: Throwable?): Boolean {
        if (err == null) return false
        val code = (err as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
        val msg = err.message?.lowercase().orEmpty()
        val combined = "$code $msg"
        return combined.contains("устарел") ||
            combined.contains("обнов") ||
            combined.contains("outdated") ||
            combined.contains("app.update") ||
            combined.contains("min_version") ||
            combined.contains("old.version") ||
            combined.contains("version.unsupported") ||
            combined.contains("unsupported") ||
            combined.contains("version")
    }

    private fun shouldRetryWithAnotherMethod(err: Throwable?): Boolean {
        if (err == null) return false
        if (isOutdatedVersionError(err)) return true
        val code = (err as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
        val msg = err.message?.lowercase().orEmpty()
        val lower = "$code $msg"
        if (lower.contains("phone") && (lower.contains("wrong") || lower.contains("invalid"))) return false
        if (lower.contains("limit") || lower.contains("too many") || lower.contains("слишком часто")) return false
        return lower.contains("разорвано") ||
            lower.contains("переподключается") ||
            lower.contains("отправки") ||
            lower.contains("нет подключения") ||
            lower.contains("вовремя") ||
            lower.contains("captcha") ||
            lower.contains("капч") ||
            lower.contains("проверка") ||
            lower.contains("forbidden") ||
            lower.contains("proto") ||
            lower.contains("eof") ||
            lower.contains("closed") ||
            lower.contains("reset") ||
            lower.contains("broken pipe") ||
            lower.contains("timeout") ||
            lower.contains("handshake") ||
            lower.contains("ssl") ||
            lower.contains("закрыто")
    }

    private suspend fun connectForAuthMethod(
        method: MaxConnectionMethod,
        useSignedHandshake: Boolean,
        maxWaitMs: Long = 10_000L
    ): Boolean {
        val targetProfile = method.profileOverride
        val alreadyMatching = handshakeCompleted &&
            isSocketOpen &&
            transportMode == method.transportKind &&
            activeBinaryVer == method.binaryProtocolVersion &&
            effectiveUseLegacyWire() == !useSignedHandshake &&
            activeProfileOverride?.deviceType == targetProfile?.deviceType &&
            activeProfileOverride?.appVersion == targetProfile?.appVersion &&
            activeProfileOverride?.buildNumber == targetProfile?.buildNumber
        if (alreadyMatching) {
            pendingAuthMethodOverride = method
            pendingAuthUseSignedHandshake = useSignedHandshake
            return true
        }
        pendingAuthMethodOverride = method
        pendingAuthUseSignedHandshake = useSignedHandshake
        handshakeCompleted = false
        isSocketOpen = false
        reconnectAttempt = 0
        lastConnectionError = null
        connectSocket()

        var waitMs = 0L
        while (!handshakeCompleted && waitMs < maxWaitMs) {
            if (!isConnecting && !isSocketOpen) break
            delay(120L)
            waitMs += 120L
        }
        return handshakeCompleted && isSocketOpen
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
            // Pull fresh MAX APK hashes/versions from hashes.pymax.org BEFORE SMS auth so
            // AUTH_REQUEST always uses an accepted up-to-date build rather than an outdated one.
            if (!ApkFingerprintCatalog.hasRemoteCatalogLoaded) {
                refreshRemoteApkFingerprintsSync(force = false, timeoutMs = 4_000L)
            }

            var authMethods = MaxPacketCodec.buildAuthNegotiationMethods(platformDeviceProfile())
            var forcedRemoteRefresh = false
            var lastRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось отправить код"))
            var idx = 0

            while (idx < authMethods.size) {
                val method = authMethods[idx]
                val profile = method.profileOverride
                val hasExactFingerprint = profile != null &&
                    profile.deviceType == "ANDROID" &&
                    ApkFingerprintCatalog.resolveExact(profile.appVersion) != null
                val useSigned = profile?.deviceType == "ANDROID" && hasExactFingerprint

                val ready = connectForAuthMethod(
                    method = method,
                    useSignedHandshake = useSigned,
                    maxWaitMs = 10_000L
                )
                if (!ready) {
                    val detail = lastConnectionError?.takeIf { it.isNotBlank() }
                    lastRes = Result.failure(
                        IllegalStateException(
                            if (detail != null) "Не удалось подключиться к серверу MAX ($detail)"
                            else "Не удалось установить соединение с сервером MAX"
                        )
                    )
                    idx++
                    continue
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

                val err = res.exceptionOrNull()
                if (!shouldRetryWithAnotherMethod(err)) break

                // If MAX still reports an outdated app version, force-refresh the live remote
                // catalog once (bypassing cache) and restart with the newly discovered build.
                if (isOutdatedVersionError(err) && !forcedRemoteRefresh) {
                    forcedRemoteRefresh = true
                    val upgraded = refreshRemoteApkFingerprintsSync(force = true, timeoutMs = 4_500L)
                    if (upgraded) {
                        authMethods = MaxPacketCodec.buildAuthNegotiationMethods(platformDeviceProfile())
                        idx = 0
                        continue
                    }
                }
                idx++
            }

            lastRes.onSuccess { p ->
                val verifyToken = p.str("token").orEmpty()
                if (verifyToken.isBlank()) {
                    clearAuthMethodOverride()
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
                clearAuthMethodOverride()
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
        clearAuthMethodOverride()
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
        clearAuthMethodOverride()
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
                    storage.putString(slotKey(KEY_2FA_ENABLED), "1")
                    if (stage.hint.isNotBlank()) storage.putString(slotKey(KEY_2FA_HINT), stage.hint)
                    _twoFactorStatus.value = _twoFactorStatus.value.copy(
                        isEnabled = true,
                        hint = stage.hint.ifBlank { _twoFactorStatus.value.hint },
                        trackId = stage.trackId.ifBlank { _twoFactorStatus.value.trackId },
                        isLoaded = true
                    )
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
        val savedConfigHash = storage.getString(slotKey(KEY_CONFIG_HASH))
            ?.takeIf { it.isNotBlank() && it != MaxEndpoints.DEFAULT_CONFIG_HASH }
        val useLegacyWire = effectiveUseLegacyWire()
        var res = if (transportMode == MaxTransportKind.TCP_BINARY &&
            !useLegacyWire &&
            activeProfile.deviceType != "WEB" &&
            activeProfile.deviceType != "DESKTOP"
        ) {
            val ccf = if (rapidDisconnectStreak == 0 && consecutiveLoginFailures == 0) {
                computeModeFingerprint(activeProfile)
            } else {
                null
            }
            sendMapRequest(
                MaxOpcode.LOGIN,
                MaxPacketCodec.buildMobileSyncMap(
                    token = token,
                    profile = activeProfile,
                    chatCacheFingerprint = ccf,
                    interactive = true,
                    configHash = savedConfigHash
                )
            )
        } else if (transportMode == MaxTransportKind.TCP_BINARY) {
            // Classic v1.1 / v1.2 clean LOGIN payload: no synthetic APK fingerprint, exp blob, or configHash.
            sendRequest(
                MaxOpcode.LOGIN,
                MaxPacketCodec.buildLoginPayload(
                    token = token,
                    interactive = true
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
        // If mobile sync map failed with a non-auth protocol payload error while socket is still open,
        // retry cleanly with minimal standard sync map on the same socket before reconnecting.
        if (res.isFailure && isSocketOpen && transportMode == MaxTransportKind.TCP_BINARY) {
            val err = res.exceptionOrNull()
            val code = (err as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
            if (!isAuthInvalidError(err) && (code.contains("proto") || code.contains("payload") || code.contains("error"))) {
                useSimpleTcpHandshake = true
                skipLogin2ForSession = true
                res = sendRequest(
                    MaxOpcode.LOGIN,
                    MaxPacketCodec.buildLoginPayload(
                        token = token,
                        interactive = true
                    )
                )
            }
        }
        return res.onSuccess { payload ->
            val prevToken = storage.getString(slotKey(KEY_AUTH_TOKEN))
            storage.putString(slotKey(KEY_AUTH_TOKEN), token)
            if (prevToken != token || storage.getString(slotKey(KEY_AUTH_TRANSPORT)).isNullOrBlank()) {
                storage.putString(
                    slotKey(KEY_AUTH_TRANSPORT),
                    if (transportMode == MaxTransportKind.WEBSOCKET_WEB) "WEB" else "TCP"
                )
            }
            payload.obj("config")?.str("hash")?.takeIf { it.isNotBlank() }?.let {
                storage.putString(slotKey(KEY_CONFIG_HASH), it)
            }
            applyLoginOrSyncPayload(payload)

            val nowMs = platformEpochMillis()
            reconnectAttempt = 0
            disconnectedSinceMs = 0L
            lastLoginSuccessAtMs = nowMs
            lastChatsSyncedAtMs = nowMs
            lastChatListBgSyncMs = nowMs
            consecutiveLoginFailures = 0
            sessionAuthenticated = true
            clearAuthMethodOverride()
            _authStage.value = MaxAuthStage.Ready
            _connectionStatus.value = MaxConnectionStatus.READY
            refreshConnectionDiagnostics(connected = true)
            startRealtimeSyncLoop()

            // Auto-paginate remaining historical chats beyond the initial LOGIN page (~40 chats)
            // so the user always sees their entire chat history and Saved Messages.
            val paginateGen = connectionGeneration
            scope.launch {
                delay(650L)
                if (paginateGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                    runCatching { loadRemainingChatsPagesAfterLogin(paginateGen) }
                }
            }

            // Auto-sync stories after initial chat sync settles so startup connection stays fast
            scope.launch {
                delay(2_000L)
                if (sessionAuthenticated) {
                    runCatching { refreshStoriesFromServer(force = true) }
                }
            }

            // Re-subscribe immediately to active chat/group after reconnect so live pushes resume
            openChatId?.let { activeCid ->
                subscribedChatId = activeCid
                subscribeToChatRealtime(activeCid, true)
                scope.launch { runCatching { refreshChatHistory(activeCid, backward = 25) } }
            }

            // Deliver any messages queued while the connection was recovering
            if (pendingTextOutbox.isNotEmpty()) {
                scope.launch { flushPendingTextOutbox() }
            }

            // Ensure current user profile is ALWAYS populated after LOGIN (even on legacy wire when LOGIN omits `profile`).
            val login2Flags = payload.obj("login2Flags")
            val missingProfileFromLogin = payload.obj("profile") == null
            val profileStillMissing = _currentUser.value == null ||
                (_currentUser.value?.id ?: 0L) == 0L ||
                _currentUser.value?.firstName.isNullOrBlank()
            val expectedGen = connectionGeneration
            if (transportMode == MaxTransportKind.TCP_BINARY &&
                !skipLogin2ForSession &&
                (profileStillMissing || (missingProfileFromLogin && login2Flags != null))
            ) {
                val needProfile = profileStillMissing || (login2Flags?.boolOrNull("profileEnabled") ?: true)
                val contactEnabled = login2Flags?.boolOrNull("contactEnabled") ?: false
                val configEnabled = login2Flags?.boolOrNull("configEnabled") ?: false
                if (needProfile || contactEnabled || configEnabled) {
                    scope.launch {
                        delay(250L)
                        if (expectedGen != connectionGeneration || !isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return@launch
                        val savedHash = storage.getString(slotKey(KEY_CONFIG_HASH)) ?: MaxEndpoints.DEFAULT_CONFIG_HASH
                        val l2Res = runCatching {
                            sendRequest(
                                MaxOpcode.LOGIN2,
                                buildJsonObject {
                                    put("needProfile", JsonPrimitive(needProfile))
                                    put("contactsSync", JsonPrimitive(if (contactEnabled) 0 else -1))
                                    put("configHash", JsonPrimitive(savedHash))
                                }
                            )
                        }.getOrNull()
                        if (l2Res != null && l2Res.isSuccess) {
                            val l2 = l2Res.getOrNull()
                            l2?.obj("config")?.str("hash")?.takeIf { it.isNotBlank() }?.let {
                                storage.putString(slotKey(KEY_CONFIG_HASH), it)
                            }
                            if (l2 != null) applyLoginOrSyncPayload(l2)
                        }
                        // If LOGIN2 still didn't populate our name/avatar, hydrate self via CONTACT_INFO_BATCH.
                        val curMe = _currentUser.value
                        if (curMe != null && curMe.id > 0L && curMe.firstName.isBlank()) {
                            runCatching { hydrateUsersByIds(listOf(curMe.id)) }
                        }
                    }
                }
            } else if (profileStillMissing) {
                val mySelfId = _currentUser.value?.id ?: 0L
                if (mySelfId > 0L) {
                    scope.launch {
                        delay(300L)
                        if (expectedGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                            runCatching { hydrateUsersByIds(listOf(mySelfId)) }
                        }
                    }
                }
            }

            // Hydrate missing dialog/bot peers promptly (single batched RPC) so chats never show blank or placeholder names.
            val postLoginGen = connectionGeneration
            if (rapidDisconnectStreak == 0) {
                scope.launch {
                    delay(1_200L)
                    if (postLoginGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        val meNow = _currentUser.value
                        val extra = if (meNow != null && meNow.id > 0L && meNow.firstName.isBlank()) listOf(meNow.id) else emptyList()
                        hydrateMissingChatPeers(extra)
                    }
                }
            }
            if (!initialFoldersFetched && rapidDisconnectStreak == 0) {
                scope.launch {
                    delay(1_200L)
                    if (postLoginGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        initialFoldersFetched = true
                        fetchFolders()
                    }
                }
            }
            if (rapidDisconnectStreak == 0) {
                scope.launch {
                    delay(1_800L)
                    if (postLoginGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        runCatching { fetchAnimojiCatalog(forceRefresh = _animojiSets.value.isEmpty()) }
                    }
                }
                scope.launch {
                    delay(2_400L)
                    if (postLoginGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        runCatching { fetchCallHistoryFromServer() }
                    }
                }
            }
            if (_stickerSets.value.isEmpty() && rapidDisconnectStreak == 0) {
                scope.launch {
                    delay(13_000L)
                    if (postLoginGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        runCatching { fetchStickerSets(forceRefresh = false) }
                    }
                }
            }
            if (pendingServerReadMarks.isNotEmpty() && rapidDisconnectStreak == 0) {
                scope.launch {
                    delay(15_000L)
                    if (postLoginGen == connectionGeneration && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        flushPendingServerReadMarks()
                    }
                }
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
            val prev = chatParticipantIds[cid]
            val merged = LinkedHashSet<Long>().apply {
                prev?.let { addAll(it) }
                addAll(ids)
            }.toList()
            chatParticipantIds[cid] = merged
            if (prev == null || prev.size != merged.size || prev != merged) {
                _groupMembersRevision.value = _groupMembersRevision.value + 1L
            }
        }
        if (bestPeerReadMark > 0L) {
            chatPeerReadMarks[cid] = bestPeerReadMark
            propagatePeerReadMarkToMessages(cid, bestPeerReadMark)
        }
    }

    private fun propagatePeerReadMarkToMessages(chatId: Long, peerReadMarkMs: Long) {
        if (peerReadMarkMs <= 0L) return
        val current = _messagesByChat.value[chatId]
        if (current != null) {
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
        // Keep chat list double-checkmarks (isLastRead) in sync with peer read marks immediately
        val currentChats = _chats.value
        var chatChanged = false
        val updatedChats = currentChats.map { c ->
            if (c.id == chatId && c.isLastOutgoing && !c.isLastRead) {
                val chatLastMs = c.lastMessageTimestampMs.takeIf { it > 0L } ?: (c.lastMessageTimestampSec * 1000L)
                if (chatLastMs > 0L && chatLastMs <= peerReadMarkMs) {
                    chatChanged = true
                    c.copy(isLastRead = true)
                } else c
            } else c
        }
        if (chatChanged) {
            _chats.value = updatedChats
        }
    }

    private fun inferSelfUserIdFromPayload(payload: JsonObject): Long {
        val explicit = payload.longOrNull("userId")
            ?: payload.longOrNull("profileId")
            ?: payload.obj("profile")?.longOrNull("id")
            ?: payload.obj("profile")?.longOrNull("contactId")
            ?: payload.obj("profile")?.obj("contact")?.longOrNull("id")
            ?: 0L
        if (explicit > 0L) return explicit

        val chatsArr = payload.arr("chats") ?: return 0L
        val dialogFreq = LinkedHashMap<Long, Int>()
        for (el in chatsArr) {
            val cObj = el.asObjOrNull() ?: continue
            val cid = cObj.longOrNull("id") ?: continue
            val typeStr = cObj.str("type")?.uppercase().orEmpty()
            val pIds = cObj.obj("participants")?.keys?.mapNotNull { it.toLongOrNull() }.orEmpty()
            if ((cid == 0L || typeStr == "SAVED") && pIds.size == 1 && pIds[0] > 0L) {
                return pIds[0]
            }
            if ((typeStr == "DIALOG" || typeStr.isBlank()) && pIds.size == 2) {
                pIds.forEach { uid ->
                    if (uid > 0L) dialogFreq[uid] = (dialogFreq[uid] ?: 0) + 1
                }
            }
        }
        val sorted = dialogFreq.entries.sortedByDescending { it.value }
        val top = sorted.firstOrNull()
        val second = sorted.getOrNull(1)
        if (top != null && top.value >= 2 && (second == null || top.value > second.value)) {
            return top.key
        }
        return 0L
    }

    private fun inferSelfUserIdFromLocalChats(): Long {
        val currentId = _currentUser.value?.id ?: 0L
        if (currentId > 0L) return currentId
        val savedIds = chatParticipantIds[0L]
        if (savedIds != null && savedIds.size == 1 && savedIds[0] > 0L) {
            return savedIds[0]
        }
        val freq = LinkedHashMap<Long, Int>()
        for (chat in _chats.value) {
            if (chat.kind == MaxChatKind.DIALOG || chat.kind == MaxChatKind.BOT) {
                val pIds = chatParticipantIds[chat.id].orEmpty()
                if (pIds.size == 2) {
                    pIds.forEach { uid -> if (uid > 0L) freq[uid] = (freq[uid] ?: 0) + 1 }
                }
            }
        }
        val sorted = freq.entries.sortedByDescending { it.value }
        val top = sorted.firstOrNull()
        val second = sorted.getOrNull(1)
        return if (top != null && top.value >= 2 && (second == null || top.value > second.value)) top.key else 0L
    }

    private fun reconcileIdentityAcrossChatsAndMessages(myId: Long) {
        if (myId <= 0L) return
        val myUser = usersById[myId] ?: _currentUser.value
        val myFullName = myUser?.fullName?.trim().orEmpty()
        val myAvatar = myUser?.avatarUrl?.takeIf { it.isNotBlank() }

        var chatsChanged = false
        val fixedChats = _chats.value.map { chat ->
            if (chat.kind != MaxChatKind.DIALOG && chat.kind != MaxChatKind.BOT) return@map chat
            val participants = chatParticipantIds[chat.id].orEmpty()
            val resolvedPeerId = when {
                chat.peerUserId != null && chat.peerUserId > 0L && chat.peerUserId != myId -> chat.peerUserId
                else -> participants.firstOrNull { it != myId && it > 0L }
            }
            if (resolvedPeerId == null) return@map chat

            val peer = usersById[resolvedPeerId]
            val wasPoisonedBySelf = chat.peerUserId == myId ||
                chat.peerUserId == null ||
                (myFullName.isNotBlank() && chat.title == myFullName && peer?.fullName != myFullName) ||
                (myAvatar != null && chat.avatarUrl == myAvatar && peer?.avatarUrl != myAvatar)
            val needsTitle = wasPoisonedBySelf || chat.title.isBlank() || chat.title.startsWith("Чат #") || chat.title == "Чат MAX"
            val newTitle = if (needsTitle) {
                peer?.fullName?.takeIf { it.isNotBlank() } ?: "Чат #${chat.id}"
            } else {
                chat.title
            }
            val newAvatar = if (wasPoisonedBySelf) {
                peer?.avatarUrl
            } else {
                chat.avatarUrl ?: peer?.avatarUrl
            }
            val newKind = if (chat.kind == MaxChatKind.DIALOG && peer?.isBot == true) MaxChatKind.BOT else chat.kind
            val newWebAppUrl = chat.webAppUrl ?: peer?.webAppUrl
            if (resolvedPeerId != chat.peerUserId ||
                newTitle != chat.title ||
                newAvatar != chat.avatarUrl ||
                newKind != chat.kind ||
                newWebAppUrl != chat.webAppUrl ||
                (peer != null && (peer.isOnline != chat.isOnline || peer.isVerified != chat.isVerified))
            ) {
                chatsChanged = true
                chat.copy(
                    peerUserId = resolvedPeerId,
                    title = newTitle,
                    avatarUrl = newAvatar,
                    kind = newKind,
                    isOnline = peer?.isOnline ?: chat.isOnline,
                    isVerified = peer?.isVerified ?: chat.isVerified,
                    webAppUrl = newWebAppUrl
                )
            } else {
                chat
            }
        }
        if (chatsChanged) {
            _chats.value = sortChats(fixedChats)
        }

        // Also fix any already-loaded messages whose senderId == myId that were parsed before myId was known
        val curMsgs = _messagesByChat.value
        if (curMsgs.isNotEmpty()) {
            var msgsChanged = false
            val nextMap = LinkedHashMap<Long, List<MaxMessage>>(curMsgs.size)
            for ((cid, list) in curMsgs) {
                var listChanged = false
                val updatedList = list.map { msg ->
                    val shouldBeOutgoing = msg.senderId == myId
                    if (shouldBeOutgoing && !msg.isOutgoing) {
                        listChanged = true
                        msg.copy(
                            isOutgoing = true,
                            senderName = myFullName.ifBlank { msg.senderName },
                            senderAvatarUrl = myAvatar ?: msg.senderAvatarUrl
                        )
                    } else {
                        msg
                    }
                }
                if (listChanged) msgsChanged = true
                nextMap[cid] = updatedList
            }
            if (msgsChanged) {
                _messagesByChat.value = nextMap
            }
        }
    }

    private fun applyLoginOrSyncPayload(
        payload: JsonObject,
        incremental: Boolean = false,
        source: String = "login"
    ) {
        // Track server sync markers for subsequent real-time delta SYNC (opcode 21) calls
        val serverTime = payload.longOrNull("time") ?: 0L
        payload.longOrNull("chatsSync")?.takeIf { it > 0L }?.let { lastChatsSyncMarker = maxOf(lastChatsSyncMarker, it) }
            ?: if (serverTime > 0L && payload.arr("chats") != null) {
                lastChatsSyncMarker = maxOf(lastChatsSyncMarker, serverTime)
            } else Unit
        payload.longOrNull("contactsSync")?.takeIf { it > 0L }?.let { lastContactsSyncMarker = maxOf(lastContactsSyncMarker, it) }
            ?: if (serverTime > 0L && payload.arr("contacts") != null) {
                lastContactsSyncMarker = maxOf(lastContactsSyncMarker, serverTime)
            } else Unit
        payload.longOrNull("presenceSync")?.takeIf { it > 0L }?.let { lastPresenceSyncMarker = maxOf(lastPresenceSyncMarker, it) }
        payload.longOrNull("draftsSync")?.takeIf { it > 0L }?.let { lastDraftsSyncMarker = maxOf(lastDraftsSyncMarker, it) }

        // 1. Parse contacts FIRST so usersById is populated before resolving self & chats.
        payload.arr("contacts")?.forEach { el ->
            el.asObjOrNull()?.let { cObj ->
                MaxMappers.parseUser(cObj, usersById[cObj.longOrNull("id") ?: -1L])?.let { u ->
                    usersById[u.id] = u
                }
            }
        }

        // 2. Resolve current user from profile/contact/user/me OR infer immediately from SAVED/DIALOG chats.
        val profileObj = payload.obj("profile")
        val contactInProfile = profileObj?.obj("contact")
            ?: profileObj
            ?: payload.obj("contact")
            ?: payload.obj("user")
            ?: payload.obj("me")
        val parsedMe = contactInProfile?.let { MaxMappers.parseUser(it, _currentUser.value) }
        if (parsedMe != null && parsedMe.id > 0L) {
            usersById[parsedMe.id] = parsedMe
            _currentUser.value = parsedMe
        } else {
            val inferredId = inferSelfUserIdFromPayload(payload)
            if (inferredId > 0L) {
                val existingMe = usersById[inferredId]
                    ?: _currentUser.value?.takeIf { it.id == inferredId }
                    ?: MaxUser(id = inferredId, firstName = "")
                usersById[inferredId] = existingMe
                _currentUser.value = existingMe
            }
        }
        val myId = _currentUser.value?.id ?: 0L
        _contacts.value = usersById.values.filter {
            it.id != myId && !it.isBlocked && (it.isContact || (!it.isBot && it.phone.isNotBlank()))
        }

        // 3. Apply live presence & drafts included in LOGIN / SYNC payloads
        if (payload.containsKey("presence") || payload.containsKey("presences")) {
            applyPresenceContainer(payload, myId)
        }
        payload.obj("drafts")?.let { draftsObj ->
            val nextDrafts = _draftsByChat.value.toMutableMap()
            for ((k, v) in draftsObj) {
                val cid = k.toLongOrNull() ?: continue
                val txt = v.asObjOrNull()?.str("text") ?: runCatching { v.jsonPrimitive.contentOrNull }.getOrNull().orEmpty()
                if (txt.isBlank()) nextDrafts.remove(cid) else nextDrafts[cid] = txt
            }
            _draftsByChat.value = nextDrafts
        }

        // 4. Parse chats — preserve metadata and merge cleanly on incremental SYNC deltas
        val prevChatsById = _chats.value.associateBy { it.id }
        val hadBaseline = lastSeenChatMsgId.isNotEmpty()
        val parsedChats = payload.arr("chats")?.mapNotNull { el ->
            el.asObjOrNull()?.let { cObj ->
                recordChatParticipants(cObj)
                val parsedChat = MaxMappers.parseChat(cObj, myId, usersById) ?: return@let null
                MaxMappers.extractPinnedMessagesFromChatObject(cObj, parsedChat.id, myId, usersById).forEach { pm ->
                    cachePinnedMessageForChat(parsedChat.id, pm)
                }
                if (parsedChat.pinnedMessageIds.isNotEmpty()) {
                    recordDiscoveredServerPinIds(parsedChat.id, parsedChat.pinnedMessageIds)
                }
                if (parsedChat.isSubscribed) subscribedServerChatIds.add(parsedChat.id)
                val lastObj = cObj.obj("lastMessage")
                val parsedLast = if (lastObj != null && !MaxMappers.isMessageRemovedStatus(lastObj)) {
                    MaxMappers.parseMessage(lastObj, parsedChat.id, myId, usersById)
                        ?.takeIf { !it.text.startsWith(FLUX_CALL_SIGNAL_PREFIX) }
                } else null
                if (incremental && parsedLast != null) {
                    val prevMsgs = _messagesByChat.value[parsedChat.id].orEmpty()
                    if (prevMsgs.none { it.id == parsedLast.id }) {
                        upsertMessage(parsedChat.id, parsedLast)
                    }
                }
                val finalChat = mergePreservingChatMetadata(
                    adjustChatUnreadForLocalReadState(applyLocalPinOverride(applyLocalArchiveOverride(applyLocalMuteOverride(parsedChat)))),
                    prevChatsById[parsedChat.id]
                )
                val prevSeen = lastSeenChatMsgId[finalChat.id] ?: prevChatsById[finalChat.id]?.lastMessageId ?: 0L
                if (finalChat.lastMessageId > prevSeen) {
                    if (parsedLast != null) {
                        emitIncomingAlertIfEligible(
                            chat = finalChat,
                            chatId = finalChat.id,
                            msg = parsedLast,
                            isLivePush = false,
                            hadBaseline = hadBaseline,
                            prevSeenId = prevSeen
                        )
                    } else {
                        lastSeenChatMsgId[finalChat.id] = finalChat.lastMessageId
                    }
                } else if (finalChat.lastMessageId > 0L && finalChat.id !in lastSeenChatMsgId) {
                    lastSeenChatMsgId[finalChat.id] = finalChat.lastMessageId
                }
                finalChat
            }
        }.orEmpty()
        if (parsedChats.isNotEmpty()) {
            saveNotificationBaselines()
        }

        val loginChatMarker = payload.longOrNull("chatMarker")
            ?: payload.longOrNull("marker")
            ?: payload.longOrNull("nextMarker")
            ?: 0L

        if (parsedChats.isNotEmpty()) {
            if (incremental && prevChatsById.isNotEmpty()) {
                val mergedMap = LinkedHashMap<Long, MaxChat>(prevChatsById)
                parsedChats.forEach { mergedMap[it.id] = it }
                val sorted = sortChats(mergedMap.values.toList())
                if (sorted != _chats.value) {
                    _chats.value = sorted
                }
            } else {
                // Keep previously paginated/cached older chats on LOGIN instead of discarding everything
                // beyond the first ~40 chats returned by LOGIN.
                val parsedIds = parsedChats.map { it.id }.toHashSet()
                val retained = prevChatsById.values.filter { prev ->
                    prev.id !in parsedIds && (prev.isSubscribed || prev.kind == MaxChatKind.SAVED || prev.id == openChatId || prev.id in sessionOpenedChatIds)
                }
                _chats.value = sortChats(parsedChats + retained)
                val oldestParsedMs = parsedChats
                    .filter { !it.isPinned }
                    .minOfOrNull { it.lastMessageTimestampMs.takeIf { ts -> ts > 0L } ?: (it.lastMessageTimestampSec * 1000L) }
                    ?.takeIf { it > 0L }
                    ?: 0L
                if (loginChatMarker > 0L) {
                    nextChatsMarker = loginChatMarker
                    hasMoreChatsOnServer = true
                } else if (parsedChats.size >= 15 && oldestParsedMs > 0L) {
                    nextChatsMarker = oldestParsedMs
                    hasMoreChatsOnServer = true
                }
            }
        }
        if (myId > 0L) {
            reconcileIdentityAcrossChatsAndMessages(myId)
        }
        val parsedStories = MaxMappers.extractStoriesFromContainer(payload, usersById)
        if (parsedStories.isNotEmpty()) {
            mergeStories(parsedStories)
            saveLocalStories(_stories.value)
        }
        extractFoldersArrayFromContainer(payload)?.let { rawFolders ->
            applyFoldersAndFavorites(rawFolders)
        }

        // 5. Harvest ALL MAX PmsKeys, calls/stories/digital-id endpoints, user privacy & sticker set IDs
        runCatching {
            collectAssetIdsFromJson(payload.arr("stickerSets"), loginSyncedStickerSetIds)
            collectAssetIdsFromJson(payload.arr("favoriteStickers"), loginSyncedFavStickerIds)
            collectAssetIdsFromJson(payload.arr("recentStickers"), loginSyncedRecentStickerIds)
            if (payload.obj("config") != null || payload.obj("server") != null || payload.obj("pms") != null) {
                applyServerConfigContainer(payload, source)
            }
            extractTwoFactorHintFromJson(payload)
            payload.obj("profile")?.let { extractTwoFactorHintFromJson(it) }
            payload.obj("assets")?.let { aMap ->
                collectAssetIdsFromJson(aMap.arr("STICKER_SET"), loginSyncedStickerSetIds)
                collectAssetIdsFromJson(aMap.arr("FAVORITE_STICKER_SET"), loginSyncedStickerSetIds)
                collectAssetIdsFromJson(aMap.arr("ANIMOJI_SET"), loginSyncedStickerSetIds)
                collectAssetIdsFromJson(aMap.arr("FAVORITE_STICKER"), loginSyncedFavStickerIds)
                collectAssetIdsFromJson(aMap.arr("RECENT"), loginSyncedRecentStickerIds)
            }
        }
        rebuildBlockedUsersState()
        saveCachedSnapshot()
        updateRealtimeSyncState(source)
    }

    private fun resolveCandidateDialogPeerId(chat: MaxChat, myId: Long): Long? {
        if (chat.kind != MaxChatKind.DIALOG && chat.kind != MaxChatKind.BOT) return null
        chat.peerUserId?.takeIf { it > 0L && (myId == 0L || it != myId) }?.let { return it }
        chatParticipantIds[chat.id]?.firstOrNull { it > 0L && (myId == 0L || it != myId) }?.let { return it }
        _messagesByChat.value[chat.id]?.lastOrNull { it.senderId > 0L && (myId == 0L || it.senderId != myId) }?.senderId?.let { return it }
        if (myId > 0L && chat.id > 0L) {
            val xorPeer = chat.id xor myId
            if (xorPeer > 0L && xorPeer != myId) return xorPeer
        }
        return null
    }

    private fun applyHydratedUsersToChats() {
        val myId = _currentUser.value?.id ?: inferSelfUserIdFromLocalChats()
        if (myId > 0L) {
            usersById[myId]?.let { hydratedMe ->
                val curMe = _currentUser.value
                if (curMe == null || curMe.id != hydratedMe.id || (curMe.firstName.isBlank() && hydratedMe.firstName.isNotBlank()) || (curMe.avatarUrl.isNullOrBlank() && !hydratedMe.avatarUrl.isNullOrBlank())) {
                    _currentUser.value = hydratedMe
                }
            }
            reconcileIdentityAcrossChatsAndMessages(myId)
        }
        _contacts.value = usersById.values.filter { it.id != myId && it.isContact }
        var changed = false
        val updated = _chats.value.map { chat ->
            if (chat.kind != MaxChatKind.DIALOG && chat.kind != MaxChatKind.BOT) {
                return@map if (chat.peerUserId != null) {
                    changed = true
                    chat.copy(peerUserId = null, isOnline = false, lastSeenSeconds = 0L)
                } else chat
            }
            val peerId = resolveCandidateDialogPeerId(chat, myId)
                ?: chat.id.takeIf { it > 0L && usersById[it] != null }
            val peer = peerId?.let { usersById[it] }
            if (peer != null) {
                val cachedPresence = presenceByUserId[peerId]
                val effectiveOnline = cachedPresence?.first ?: peer.isOnline
                val effectiveSeen = effectiveLastSeenSec(peerId, maxOf(peer.lastSeenSeconds, chat.lastSeenSeconds))
                val needsTitle = chat.title.isBlank() ||
                    chat.title.startsWith("Чат #") ||
                    chat.title == "Чат MAX" ||
                    chat.peerUserId == myId ||
                    chat.peerUserId == null
                val newTitle = if (needsTitle) peer.fullName else chat.title
                val newAvatar = if (chat.peerUserId == myId || chat.peerUserId == null || chat.avatarUrl.isNullOrBlank()) {
                    peer.avatarUrl ?: chat.avatarUrl
                } else {
                    chat.avatarUrl
                }
                val newKind = if (chat.kind == MaxChatKind.DIALOG && peer.isBot) MaxChatKind.BOT else chat.kind
                val newWebAppUrl = chat.webAppUrl ?: peer.webAppUrl
                if (peerId != chat.peerUserId ||
                    newTitle != chat.title ||
                    newAvatar != chat.avatarUrl ||
                    newKind != chat.kind ||
                    newWebAppUrl != chat.webAppUrl ||
                    effectiveOnline != chat.isOnline ||
                    effectiveSeen != chat.lastSeenSeconds ||
                    peer.isVerified != chat.isVerified
                ) {
                    changed = true
                    chat.copy(
                        peerUserId = peerId,
                        title = newTitle,
                        avatarUrl = newAvatar,
                        kind = newKind,
                        isOnline = effectiveOnline,
                        lastSeenSeconds = effectiveSeen,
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
        val currentSelfId = _currentUser.value?.id ?: inferSelfUserIdFromLocalChats()
        for (chunk in uniqueIds.chunked(50)) {
            if (!isSocketOpen || !handshakeCompleted) break
            val reqPayload = buildJsonObject {
                put("contactIds", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
            }
            val res = sendRequest(MaxOpcode.CONTACT_INFO_BATCH, reqPayload)
            val body = res.getOrNull() ?: continue
            val contactsArr = body.arr("contacts") ?: body.arr("users")
            contactsArr?.forEach { el ->
                el.asObjOrNull()?.let { cObj ->
                    val existing = usersById[cObj.longOrNull("id") ?: -1L]
                    MaxMappers.parseUser(cObj, existing)?.let { u ->
                        usersById[u.id] = u
                        if (currentSelfId > 0L && u.id == currentSelfId) {
                            _currentUser.value = u
                        }
                        resolvedCount++
                    }
                }
            }
        }
        if (resolvedCount > 0) {
            applyHydratedUsersToChats()
            saveCachedSnapshot()
        }
        return resolvedCount
    }

    suspend fun hydrateMissingChatPeers(extraUserIds: Collection<Long> = emptyList()) {
        val myId = _currentUser.value?.id ?: inferSelfUserIdFromLocalChats()
        val needed = LinkedHashSet<Long>()
        val missingInfoChatIds = LinkedHashSet<Long>()
        if (myId > 0L && (_currentUser.value == null || _currentUser.value?.firstName.isNullOrBlank())) {
            needed.add(myId)
        }
        for (chat in _chats.value) {
            val isPlaceholderTitle = chat.title.startsWith("Чат #") || chat.title.isBlank() || chat.title == "Чат MAX"
            val peerId = resolveCandidateDialogPeerId(chat, myId)
            if (peerId != null && peerId > 0L && peerId != myId) {
                val cached = usersById[peerId]
                if (cached == null || isPlaceholderTitle || chat.peerUserId == myId || chat.peerUserId == null) {
                    needed.add(peerId)
                }
            }
            if (isPlaceholderTitle) {
                missingInfoChatIds.add(chat.id)
                if (chat.id > 0L && chat.id != myId) {
                    if (usersById[chat.id] == null) needed.add(chat.id)
                    if (myId > 0L) {
                        val xorPeer = chat.id xor myId
                        if (xorPeer > 0L && xorPeer != myId && usersById[xorPeer] == null) {
                            needed.add(xorPeer)
                        }
                    }
                }
            }
        }
        if (missingInfoChatIds.isNotEmpty() && isSocketOpen && handshakeCompleted) {
            for (chunk in missingInfoChatIds.chunked(25)) {
                val infoRes = runCatching {
                    sendRequest(
                        MaxOpcode.CHAT_INFO,
                        buildJsonObject { put("chatIds", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } }) }
                    ).getOrNull()
                }.getOrNull() ?: continue
                infoRes.arr("chats")?.forEach { el ->
                    val cObj = el.asObjOrNull() ?: return@forEach
                    val cid = cObj.longOrNull("id") ?: return@forEach
                    val parts = cObj.obj("participants")?.keys?.mapNotNull { it.toLongOrNull() }.orEmpty()
                    if (parts.isNotEmpty()) {
                        chatParticipantIds[cid] = parts
                        parts.filter { it > 0L && it != myId }.forEach { needed.add(it) }
                    }
                    MaxMappers.parseChat(cObj, myId, usersById)?.let { parsedChat ->
                        if (!parsedChat.title.startsWith("Чат #") && parsedChat.title.isNotBlank()) {
                            upsertChat(parsedChat)
                        }
                    }
                }
            }
        }
        extraUserIds.filter { it > 0L && (usersById[it] == null || usersById[it]?.firstName.isNullOrBlank()) }.forEach { needed.add(it) }
        if (needed.isNotEmpty()) {
            hydrateUsersByIds(needed)
        } else if (missingInfoChatIds.isNotEmpty()) {
            applyHydratedUsersToChats()
        }
    }

    fun logout() {
        realtimeSyncJob?.cancel()
        isRealtimeSyncInFlight = false
        sessionAuthenticated = false
        pendingTextOutbox.clear()
        clearAllRetryableUploads()
        scope.launch {
            runCatching { sendRequest(MaxOpcode.LOGOUT, buildJsonObject { }) }
            storage.remove(slotKey(KEY_AUTH_TOKEN))
            storage.remove(slotKey(KEY_AUTH_TRANSPORT))
            storage.remove(slotKey(KEY_SNAPSHOT))
            storage.remove(slotKey(KEY_MUTED_CHATS))
            storage.remove(slotKey(KEY_ARCHIVED_CHATS))
            storage.remove(slotKey(KEY_PINNED_CHATS))
            storage.remove(slotKey(KEY_LAST_SEEN_CHAT_MSG_IDS))
            storage.remove(slotKey(KEY_NOTIFIED_MSG_IDS))
            usersById.clear()
            chatParticipantIds.clear()
            chatParticipantReadMarks.clear()
            localMutedOverrideByChat.clear()
            localArchivedOverrideByChat.clear()
            localPinnedOverrideByChat.clear()
            lastSeenChatMsgId.clear()
            notifiedIncomingMsgIds.clear()
            sessionOpenedChatIds.clear()
            hydratedPinnedChats.clear()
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
        if (prevOpen != null && prevOpen != chatId) {
            if (subscribedChatId == prevOpen) {
                subscribeToChatRealtime(prevOpen, false)
                subscribedChatId = null
            }
            if (!privacyGhostRead) {
                // Ensure messages read while inside the chat are committed to MAX on exit
                markChatRead(prevOpen)
            }
        }
        openChatId = chatId
        lastOpenChatPushMs = 0L
        lastOpenChatHistoryPollMs = platformEpochMillis()
        if (chatId != null) {
            sessionOpenedChatIds.add(chatId)
            subscribedChatId = chatId
            subscribeToChatRealtime(chatId, true)
            if (!privacyGhostRead) {
                _chats.value = _chats.value.map {
                    if (it.id == chatId) it.copy(unreadCount = 0) else it
                }
            }
            scope.launch {
                runCatching {
                    var openedChat = _chats.value.firstOrNull { it.id == chatId }
                    if (openedChat == null || isPlaceholderChatTitle(openedChat.title)) {
                        openedChat = fetchOrRefreshChat(chatId) ?: openedChat
                    }
                    refreshChatHistory(chatId)
                    markChatRead(chatId)
                    openedChat = _chats.value.firstOrNull { it.id == chatId } ?: openedChat
                    val botUid = openedChat?.peerUserId ?: 0L
                    if (openedChat != null && openedChat.kind == MaxChatKind.BOT && openedChat.webAppUrl.isNullOrBlank() && botUid > 0L) {
                        probeBotWebAppUrl(botUid, chatId)
                    }
                    if (openedChat != null && openedChat.kind == MaxChatKind.CHANNEL && openedChat.linkedChatId == null) {
                        refreshChatInfo(chatId)
                    }
                }
            }
        }
    }

    private fun adjustChatUnreadForLocalReadState(chat: MaxChat): MaxChat {
        val lastMsgMs = chat.lastMessageTimestampMs.takeIf { it > 0L }
            ?: (chat.lastMessageTimestampSec * 1000L)
        val peerMark = chatPeerReadMarks[chat.id] ?: 0L
        val resolvedLastRead = chat.isLastRead ||
            (chat.isLastOutgoing && peerMark > 0L && lastMsgMs > 0L && lastMsgMs <= peerMark)
        val withRead = if (resolvedLastRead != chat.isLastRead) chat.copy(isLastRead = resolvedLastRead) else chat
        if (privacyGhostRead) return withRead
        if (isAppInForeground && withRead.id == openChatId) {
            if (withRead.unreadCount > 0 && !isPostLoginQuietWindow()) {
                val now = platformEpochMillis()
                val lastTry = lastServerReadResyncMs[withRead.id] ?: 0L
                if (now - lastTry > 8_000L) {
                    lastServerReadResyncMs[withRead.id] = now
                    markChatRead(withRead.id)
                }
            }
            return withRead.copy(unreadCount = 0)
        }
        val localMark = localReadMarkByChat[withRead.id] ?: 0L
        return if (localMark > 0L && lastMsgMs > 0L && lastMsgMs <= localMark + 999L && withRead.unreadCount > 0) {
            // Queue for staggered post-login flush instead of blasting CHAT_MARK_READ during LOGIN parsing.
            if (!pendingServerReadMarks.containsKey(withRead.id)) {
                pendingServerReadMarks[withRead.id] = maxOf(localMark, lastMsgMs) to withRead.lastMessageId
            }
            withRead.copy(unreadCount = 0)
        } else {
            withRead
        }
    }

    private fun ingestChatsPagePayload(
        p: JsonObject,
        myId: Long,
        hadBaseline: Boolean,
        prevChatsById: Map<Long, MaxChat>
    ): Pair<List<MaxChat>, Long> {
        p.arr("contacts")?.forEach { el ->
            el.asObjOrNull()?.let { uObj ->
                MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
            }
        }
        applyPresenceContainer(p, myId)
        val parsed = p.arr("chats")?.mapNotNull { el ->
            el.asObjOrNull()?.let { cObj ->
                recordChatParticipants(cObj)
                val parsedChat = MaxMappers.parseChat(cObj, myId, usersById) ?: return@let null
                MaxMappers.extractPinnedMessagesFromChatObject(cObj, parsedChat.id, myId, usersById).forEach { pm ->
                    cachePinnedMessageForChat(parsedChat.id, pm)
                }
                if (parsedChat.pinnedMessageIds.isNotEmpty()) {
                    recordDiscoveredServerPinIds(parsedChat.id, parsedChat.pinnedMessageIds)
                }
                if (parsedChat.isSubscribed) subscribedServerChatIds.add(parsedChat.id)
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
                val finalChat = mergePreservingChatMetadata(
                    applyLocalProtectionOverride(
                        adjustChatUnreadForLocalReadState(
                            applyLocalPinOverride(applyLocalArchiveOverride(applyLocalMuteOverride(withDraft)))
                        )
                    ),
                    prevChatsById[parsedChat.id]
                )
                val prevSeen = lastSeenChatMsgId[finalChat.id] ?: prevChatsById[finalChat.id]?.lastMessageId ?: 0L
                if (finalChat.lastMessageId > prevSeen) {
                    if (parsedLast != null) {
                        emitIncomingAlertIfEligible(
                            chat = finalChat,
                            chatId = finalChat.id,
                            msg = parsedLast,
                            isLivePush = false,
                            hadBaseline = hadBaseline,
                            prevSeenId = prevSeen
                        )
                    } else {
                        lastSeenChatMsgId[finalChat.id] = finalChat.lastMessageId
                    }
                } else if (finalChat.lastMessageId > 0L && finalChat.id !in lastSeenChatMsgId) {
                    lastSeenChatMsgId[finalChat.id] = finalChat.lastMessageId
                }
                finalChat
            }
        }.orEmpty()
        if (parsed.isNotEmpty()) {
            saveNotificationBaselines()
        }
        val serverMarker = p.longOrNull("marker")
            ?: p.longOrNull("chatMarker")
            ?: p.longOrNull("nextMarker")
            ?: 0L
        return parsed to serverMarker
    }

    private fun computeNextChatsCursor(
        returnedMarker: Long,
        currentCursor: Long,
        pageChats: List<MaxChat>
    ): Long {
        if (returnedMarker > 0L && returnedMarker != currentCursor) return returnedMarker
        if (pageChats.size < 10) return 0L
        val oldestMs = pageChats
            .mapNotNull { c ->
                val ts = c.lastMessageTimestampMs.takeIf { it > 0L } ?: (c.lastMessageTimestampSec * 1000L)
                ts.takeIf { it > 0L }
            }
            .minOrNull() ?: return 0L
        return if (currentCursor <= 0L || oldestMs < currentCursor) oldestMs else (oldestMs - 1L).takeIf { it > 0L && it != currentCursor } ?: 0L
    }

    private suspend fun loadRemainingChatsPagesAfterLogin(expectedGen: Int) {
        if (loadingMoreChats) return
        loadingMoreChats = true
        try {
            val myId = _currentUser.value?.id ?: 0L
            var cursorMarker = nextChatsMarker
            val seenCursors = HashSet<Long>()
            val merged = LinkedHashMap<Long, MaxChat>()
            _chats.value.forEach { merged[it.id] = it }
            var totalNewlyAdded = 0

            for (page in 0 until 25) {
                if (expectedGen != connectionGeneration || !isSocketOpen || !handshakeCompleted || !sessionAuthenticated) break
                if (cursorMarker > 0L && !seenCursors.add(cursorMarker)) break
                val p = runCatching {
                    sendRequest(
                        MaxOpcode.GET_CHATS,
                        buildJsonObject {
                            put("marker", JsonPrimitive(cursorMarker))
                            put("count", JsonPrimitive(40))
                        }
                    ).getOrNull()
                }.getOrNull() ?: break
                val prevChatsById = merged.toMap()
                val (pageChats, returnedMarker) = ingestChatsPagePayload(p, myId, hadBaseline = true, prevChatsById = prevChatsById)
                var newlyAdded = 0
                for (c in pageChats) {
                    val prev = merged[c.id]
                    merged[c.id] = mergePreservingChatMetadata(c, prev)
                    if (prev == null) newlyAdded++
                }
                if (pageChats.isNotEmpty()) {
                    totalNewlyAdded += newlyAdded
                    _chats.value = sortChats(merged.values.toList())
                }
                val nextCursor = computeNextChatsCursor(returnedMarker, cursorMarker, pageChats)
                nextChatsMarker = nextCursor
                if (pageChats.isEmpty() || nextCursor <= 0L || nextCursor == cursorMarker || (page > 0 && newlyAdded == 0)) {
                    hasMoreChatsOnServer = nextCursor > 0L && nextCursor != cursorMarker && newlyAdded > 0
                    break
                }
                cursorMarker = nextCursor
                hasMoreChatsOnServer = true
                delay(120L)
            }
            if (totalNewlyAdded > 0) {
                saveCachedSnapshot()
                scope.launch { hydrateMissingChatPeers() }
            }
        } finally {
            loadingMoreChats = false
        }
    }

    suspend fun refreshChats(force: Boolean = false) {
        val nowMs = platformEpochMillis()
        // Prevent ChatsScreen LaunchedEffect(displayedChats.size) from blasting GET_CHATS +
        // CONTACT_INFO_BATCH right inside the quiet window immediately after LOGIN.
        if (!force && lastChatsSyncedAtMs > 0L && (nowMs - lastChatsSyncedAtMs) < 15_000L && _chats.value.isNotEmpty()) {
            return
        }
        val myId = _currentUser.value?.id ?: 0L
        val hadBaseline = lastSeenChatMsgId.isNotEmpty()
        val prevChatsById = _chats.value.associateBy { it.id }
        val accumulated = LinkedHashMap<Long, MaxChat>()
        var cursorMarker = 0L
        val seenCursors = HashSet<Long>()
        var anyPageSucceeded = false

        // Paginate through GET_CHATS (count=40) using the server marker cursor so ALL historical chats load!
        for (page in 0 until 25) {
            if (cursorMarker > 0L && !seenCursors.add(cursorMarker)) break
            val res = sendRequest(
                MaxOpcode.GET_CHATS,
                buildJsonObject {
                    put("marker", JsonPrimitive(cursorMarker))
                    put("count", JsonPrimitive(40))
                }
            )
            val p = res.getOrNull() ?: break
            anyPageSucceeded = true
            val (pageChats, returnedMarker) = ingestChatsPagePayload(p, myId, hadBaseline, prevChatsById)
            var newlyAdded = 0
            for (c in pageChats) {
                if (accumulated.put(c.id, c) == null) newlyAdded++
            }
            val nextCursor = computeNextChatsCursor(returnedMarker, cursorMarker, pageChats)
            nextChatsMarker = nextCursor
            if (pageChats.isEmpty() || nextCursor <= 0L || nextCursor == cursorMarker || (page > 0 && newlyAdded == 0)) {
                hasMoreChatsOnServer = nextCursor > 0L && nextCursor != cursorMarker && newlyAdded > 0
                break
            }
            cursorMarker = nextCursor
            hasMoreChatsOnServer = true
        }

        if (anyPageSucceeded) {
            lastChatsSyncedAtMs = platformEpochMillis()
            val parsed = accumulated.values.toList()
            if (parsed.isNotEmpty()) {
                val parsedIds = accumulated.keys
                val retained = prevChatsById.values.filter { prev ->
                    prev.id !in parsedIds && (
                        prev.kind == MaxChatKind.SAVED ||
                            prev.id == openChatId ||
                            prev.id in sessionOpenedChatIds
                        )
                }
                val sorted = sortChats(parsed + retained)
                if (sorted != _chats.value) {
                    _chats.value = sorted
                    saveCachedSnapshot()
                    scheduleSaveRecentMessages()
                }
                scope.launch { hydrateMissingChatPeers() }
            }
        }
    }

    fun loadMoreChats() {
        if (loadingMoreChats || !hasMoreChatsOnServer) return
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return
        val fallbackCursor = _chats.value
            .filter { !it.isPinned }
            .mapNotNull { c ->
                val ts = c.lastMessageTimestampMs.takeIf { it > 0L } ?: (c.lastMessageTimestampSec * 1000L)
                ts.takeIf { it > 0L }
            }
            .minOrNull() ?: 0L
        val cursor = nextChatsMarker.takeIf { it > 0L } ?: fallbackCursor
        if (cursor <= 0L) return
        loadingMoreChats = true
        scope.launch {
            try {
                val myId = _currentUser.value?.id ?: 0L
                val prevChatsById = _chats.value.associateBy { it.id }
                val p = sendRequest(
                    MaxOpcode.GET_CHATS,
                    buildJsonObject {
                        put("marker", JsonPrimitive(cursor))
                        put("count", JsonPrimitive(40))
                    }
                ).getOrNull() ?: return@launch
                val (pageChats, returnedMarker) = ingestChatsPagePayload(p, myId, hadBaseline = true, prevChatsById = prevChatsById)
                val merged = LinkedHashMap<Long, MaxChat>()
                _chats.value.forEach { merged[it.id] = it }
                var newlyAdded = 0
                pageChats.forEach { c ->
                    val prev = merged[c.id]
                    merged[c.id] = mergePreservingChatMetadata(c, prev)
                    if (prev == null) newlyAdded++
                }
                val nextCursor = computeNextChatsCursor(returnedMarker, cursor, pageChats)
                nextChatsMarker = nextCursor
                if (pageChats.isEmpty() || nextCursor <= 0L || nextCursor == cursor || newlyAdded == 0) {
                    hasMoreChatsOnServer = false
                }
                if (pageChats.isNotEmpty()) {
                    _chats.value = sortChats(merged.values.toList())
                    saveCachedSnapshot()
                    hydrateMissingChatPeers()
                }
            } finally {
                loadingMoreChats = false
            }
        }
    }

    suspend fun refreshChatHistory(
        chatId: Long,
        fromMillis: Long = platformEpochMillis(),
        backward: Int = 50
    ) {
        val nowMs = platformEpochMillis()
        if (chatId == openChatId) {
            lastOpenChatHistoryPollMs = nowMs
        }
        val isLatestPage = fromMillis >= nowMs - 60_000L
        val res = sendRequest(
            MaxOpcode.CHAT_HISTORY,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("from", JsonPrimitive(fromMillis))
                put("forward", JsonPrimitive(0))
                put("backward", JsonPrimitive(backward))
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
                                url = preferStableMediaUrl(prevAtt.url, att.url),
                                thumbUrl = preferStableMediaUrl(prevAtt.thumbUrl, att.thumbUrl),
                                localPath = att.localPath ?: prevAtt.localPath,
                                isVideoNote = att.isVideoNote || prevAtt.isVideoNote
                            )
                            att is MaxAttachment.Audio && prevAtt is MaxAttachment.Audio -> att.copy(
                                url = preferStableMediaUrl(prevAtt.url, att.url),
                                localPath = att.localPath ?: prevAtt.localPath
                            )
                            att is MaxAttachment.File && prevAtt is MaxAttachment.File -> att.copy(
                                url = preferStableMediaUrl(prevAtt.url, att.url),
                                localPath = att.localPath ?: prevAtt.localPath
                            )
                            att is MaxAttachment.Photo && prevAtt is MaxAttachment.Photo -> {
                                val samePhotoToken = att.photoToken.isNotBlank() && att.photoToken == prevAtt.photoToken
                                val stableUrl = if (samePhotoToken && !prevAtt.url.isNullOrBlank()) {
                                    prevAtt.url
                                } else {
                                    preferStableMediaUrl(prevAtt.url, att.url)
                                }
                                att.copy(
                                    url = stableUrl,
                                    localPath = att.localPath ?: prevAtt.localPath
                                )
                            }
                            att is MaxAttachment.Sticker && prevAtt is MaxAttachment.Sticker -> att.copy(
                                url = preferStableMediaUrl(prevAtt.url, att.url),
                                lottieUrl = preferStableMediaUrl(prevAtt.lottieUrl, att.lottieUrl),
                                isAnimated = att.isAnimated || prevAtt.isAnimated
                            )
                            else -> att
                        }
                    }
                } else msg.attachments
                val tsMs = msg.timestampMs.takeIf { it > 0L } ?: (msg.timestampSec * 1000L)
                val readFlag = msg.isRead || (msg.isOutgoing && peerMark > 0L && tsMs <= peerMark)
                val pinnedSet = effectivePinnedIdsForChat(chatId).toSet()
                val pinnedFlag = msg.isPinned || (msg.id in pinnedSet)
                val mergedEntities = if (msg.entities.isEmpty() && prev != null && prev.entities.isNotEmpty() && prev.text == msg.text) {
                    prev.entities
                } else {
                    msg.entities
                }
                recordMessageEditIfNeeded(
                    chatId = chatId,
                    prev = prev,
                    incoming = msg.copy(
                        attachments = mergedAttachments,
                        entities = mergedEntities,
                        isRead = readFlag,
                        isPinned = pinnedFlag
                    )
                )
            }.orEmpty()

            val byId = LinkedHashMap<Long, MaxMessage>()
            // Preserve older already-loaded messages, in-flight optimistic messages, and failed retryable uploads
            previousList.forEach { prev ->
                if ((prev.id > 0L && !prev.isDeletedByPeer) || prev.isSending || prev.isFailed) {
                    byId[prev.id] = prev
                }
            }
            val parsedIds = parsed.map { it.id }.toSet()
            val minParsedMs = parsed.minOfOrNull { it.timestampMs.takeIf { t -> t > 0L } ?: (it.timestampSec * 1000L) } ?: 0L
            val maxParsedMs = parsed.maxOfOrNull { it.timestampMs.takeIf { t -> t > 0L } ?: (it.timestampSec * 1000L) } ?: 0L

            // Heal false-positive anti-delete records whenever live server history confirms a message exists
            val chatDeletedBucket = deletedMessagesByChat[chatId]
            if (chatDeletedBucket != null && parsedIds.isNotEmpty()) {
                var healed = false
                for (liveId in parsedIds) {
                    if (chatDeletedBucket.remove(liveId) != null) healed = true
                }
                if (healed) saveDeletedMessages()
            }

            // Detect peer-deleted messages that vanished within the fetched server window.
            // Never mark our own outgoing messages or recently sent/received messages (within 25s of request start)
            // as deleted-by-peer, preventing stale overlapping CHAT_HISTORY responses from flagging live outgoing messages.
            val vanished = previousList.filter { prev ->
                val ts = prev.timestampMs.takeIf { t -> t > 0L } ?: (prev.timestampSec * 1000L)
                val inWindow = when {
                    parsed.isEmpty() -> isLatestPage
                    isLatestPage -> ts >= minParsedMs
                    else -> ts in minParsedMs..maxParsedMs
                }
                prev.id > 0L &&
                    !prev.isOutgoing &&
                    prev.id !in parsedIds &&
                    prev.id !in activeStoryIds &&
                    !prev.isSending &&
                    !prev.isFailed &&
                    !prev.isDeletedByPeer &&
                    ts < (nowMs - 25_000L) &&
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

            parsed.forEach { byId[it.id] = it.copy(isDeletedByPeer = false) }
            if (privacyKeepDeletedMessages) {
                deletedMessagesByChat[chatId]?.values?.forEach { delMsg ->
                    if (!byId.containsKey(delMsg.id) && !delMsg.isOutgoing) {
                        byId[delMsg.id] = delMsg.copy(isDeletedByPeer = true)
                    }
                }
            }

            val discoveredPinEvents = mutableListOf<Triple<Long, Long, Boolean>>()
            p.arr("messages")?.forEach { el ->
                val obj = el.asObjOrNull() ?: return@forEach
                val pinEv = MaxMappers.extractPinEventFromMessageObject(obj)
                if (pinEv != null) {
                    val evTs = obj.longOrNull("time") ?: 0L
                    discoveredPinEvents.add(Triple(evTs, pinEv.first, pinEv.second))
                }
            }
            if (discoveredPinEvents.isNotEmpty()) {
                val bucket = pinnedMessageIdsByChat.getOrPut(chatId) { mutableListOf() }
                var pinChanged = false
                discoveredPinEvents.sortedBy { it.first }.forEach { (_, targetId, isPinEv) ->
                    if (isPinEv) {
                        if (targetId !in bucket) {
                            bucket.add(targetId)
                            pinChanged = true
                        }
                    } else {
                        if (bucket.remove(targetId)) pinChanged = true
                    }
                }
                if (pinChanged) savePinnedMessagesByChat()
            }

            val discoveredDirectPinnedIds = byId.values.filter { it.isPinned && it.id > 0L }.map { it.id }
            if (discoveredDirectPinnedIds.isNotEmpty()) {
                recordDiscoveredServerPinIds(chatId, discoveredDirectPinnedIds)
            }

            val pinnedSet = effectivePinnedIdsForChat(chatId).toSet()
            val sortedMessages = byId.values
                .map { m ->
                    val isP = m.isPinned || (m.id in pinnedSet)
                    if (isP) {
                        pinnedMessagesCacheByChat.getOrPut(chatId) { LinkedHashMap() }[m.id] = m.copy(isPinned = true)
                    }
                    m.copy(isPinned = isP)
                }
                .sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestampSec * 1000L) }
            rebuildPinnedMessagesFlowForChat(chatId)
            if (isLatestPage) {
                scope.launch { hydrateMissingPinnedMessages(chatId) }
            }
            if (sortedMessages != previousList) {
                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = sortedMessages
                _messagesByChat.value = map
                scheduleSaveRecentMessages()
                if (chatId == openChatId && !privacyGhostRead && isLatestPage && sortedMessages.isNotEmpty()) {
                    markChatRead(chatId)
                }
            } else if (chatId == openChatId && !privacyGhostRead && isLatestPage && sortedMessages.isNotEmpty() && pendingServerReadMarks.containsKey(chatId)) {
                markChatRead(chatId)
            }
            // Mirror latest outgoing message's read checkmark back to the chat list item
            val latestLoaded = sortedMessages.lastOrNull()
            if (latestLoaded != null && latestLoaded.isOutgoing && latestLoaded.isRead) {
                val curChats = _chats.value
                val idx = curChats.indexOfFirst { it.id == chatId }
                if (idx >= 0 && curChats[idx].isLastOutgoing && !curChats[idx].isLastRead) {
                    val mutable = curChats.toMutableList()
                    mutable[idx] = curChats[idx].copy(isLastRead = true)
                    _chats.value = mutable
                }
            }

            val pollRefs = parsed.mapNotNull { m ->
                val poll = m.attachments.firstOrNull { it is MaxAttachment.Poll } as? MaxAttachment.Poll
                if (poll != null && poll.pollId > 0L && m.id > 0L) m.id to poll.pollId else null
            }
            if (pollRefs.isNotEmpty()) {
                scope.launch { fetchPollUpdates(chatId, pollRefs) }
            }

            val unknownSenders = sortedMessages
                .map { it.senderId }
                .filter { it > 0L && it != myId && (usersById[it] == null || usersById[it]?.firstName.isNullOrBlank()) }
                .distinct()
            val chatNeedsIdentity = _chats.value.firstOrNull { it.id == chatId }?.let { c ->
                c.title.startsWith("Чат #") || c.title.isBlank() || c.title == "Чат MAX"
            } == true
            if (unknownSenders.isNotEmpty() || chatNeedsIdentity) {
                scope.launch { hydrateMissingChatPeers(unknownSenders) }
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
                if (msg.id in safeIds && !msg.isSending && !msg.isFailed) {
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

        // Clear any saved draft locally immediately without blocking MSG_SEND behind DRAFT_DISCARD
        val hadDraft = _draftsByChat.value.containsKey(chatId)
        if (hadDraft) {
            _draftsByChat.value = _draftsByChat.value - chatId
            _chats.value = _chats.value.map { c ->
                if (c.id == chatId && c.draftText.isNotEmpty()) c.copy(draftText = "") else c
            }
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
            val item = PendingTextOutboxItem(
                cid = cid,
                chatId = chatId,
                text = finalText,
                entities = finalEntities,
                replyToMessageId = replyToMessageId,
                silent = silent,
                optimistic = optimistic,
                createdAtMs = platformEpochMillis()
            )
            // Fast path: when socket is already connected & authenticated, dispatch MSG_SEND immediately
            // without waiting behind prior messages' ACKs in the serial retry queue.
            if (isSocketOpen && handshakeCompleted && sessionAuthenticated && pendingTextOutbox.isEmpty()) {
                scope.launch {
                    val sentOk = dispatchTextOutboxItemNow(item)
                    if (!sentOk) {
                        pendingTextOutbox[item.cid] = item
                        flushPendingTextOutbox()
                    } else if (hadDraft) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.DRAFT_DISCARD,
                                buildJsonObject {
                                    put("chatId", JsonPrimitive(chatId))
                                    put("time", JsonPrimitive(platformEpochMillis()))
                                }
                            )
                        }
                    }
                }
            } else {
                pendingTextOutbox[cid] = item
                scope.launch {
                    flushPendingTextOutbox()
                    if (hadDraft && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.DRAFT_DISCARD,
                                buildJsonObject {
                                    put("chatId", JsonPrimitive(chatId))
                                    put("time", JsonPrimitive(platformEpochMillis()))
                                }
                            )
                        }
                    }
                }
            }
            return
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
                put("delayedAttributes", buildJsonObject {
                    put("timeToFire", JsonPrimitive(effectiveScheduledMs))
                    put("notifySender", JsonPrimitive(true))
                })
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
                val scheduledMsg = (serverMsg ?: optimistic).copy(
                    isSending = false,
                    isScheduled = true,
                    scheduledAtSec = effectiveScheduledMs / 1000L,
                    entities = if (serverMsg != null && serverMsg.entities.isNotEmpty()) serverMsg.entities else finalEntities
                )
                upsertScheduledMessage(chatId, scheduledMsg)
                _errors.tryEmit("Отложенное сообщение запланировано")
            }.onFailure {
                val localScheduled = optimistic.copy(
                    isSending = false,
                    isScheduled = true,
                    scheduledAtSec = effectiveScheduledMs / 1000L
                )
                upsertScheduledMessage(chatId, localScheduled)
                armLocalScheduledDispatch(localScheduled)
                _errors.tryEmit("Отложенное сообщение сохранено в очередь")
            }
        }
    }

    private fun isRetryableSendError(err: Throwable?): Boolean {
        if (err is MaxProtocolException) {
            val code = err.errorCode.lowercase()
            return code.contains("timeout") || code.contains("proto.state") || code.contains("service.unavailable")
        }
        val msg = err?.message.orEmpty().lowercase()
        return isTransientSocketDrop(msg) ||
            msg.contains("нет подключения") ||
            msg.contains("переподключается") ||
            msg.contains("разорвано") ||
            msg.contains("вовремя") ||
            msg.contains("отправки пакета")
    }

    private suspend fun dispatchTextOutboxItemNow(item: PendingTextOutboxItem): Boolean {
        val myId = _currentUser.value?.id ?: 0L
        val elementsJson = MaxMappers.encodeEntitiesToJson(item.entities, item.text.length)
        val messageObj = buildJsonObject {
            put("text", JsonPrimitive(item.text))
            put("cid", JsonPrimitive(item.cid))
            put("elements", elementsJson)
            put("attaches", JsonArray(emptyList()))
            if (item.replyToMessageId != null && item.replyToMessageId > 0L) {
                put("link", buildJsonObject {
                    put("type", JsonPrimitive("REPLY"))
                    put("chatId", JsonPrimitive(item.chatId))
                    put("messageId", JsonPrimitive(item.replyToMessageId))
                })
            }
        }
        val res = sendRequest(
            MaxOpcode.MSG_SEND,
            buildJsonObject {
                put("chatId", JsonPrimitive(item.chatId))
                put("message", messageObj)
                put("notify", JsonPrimitive(!item.silent))
            }
        )
        if (res.isSuccess) {
            pendingTextOutbox.remove(item.cid)
            val p = res.getOrNull()
            val serverMsg = p?.obj("message")?.let { MaxMappers.parseMessage(it, item.chatId, myId, usersById) }
            val finalMsg = when {
                serverMsg != null && serverMsg.entities.isEmpty() && item.entities.isNotEmpty() ->
                    serverMsg.copy(entities = item.entities)
                serverMsg != null -> serverMsg
                else -> item.optimistic.copy(isSending = false)
            }
            replaceOptimisticMessage(item.chatId, item.cid, finalMsg)
            updateChatFromIncomingMessage(item.chatId, finalMsg)
            return true
        }
        val err = res.exceptionOrNull()
        item.attempts++
        if (isRetryableSendError(err) && item.attempts < 3) {
            return false
        }
        pendingTextOutbox.remove(item.cid)
        retryablePayloads[item.cid] = RetryableOutgoingPayload.TextMessage(
            chatId = item.chatId,
            text = item.text,
            entities = item.entities,
            replyToMessageId = item.replyToMessageId,
            silent = item.silent
        )
        replaceOptimisticMessage(item.chatId, item.cid, item.optimistic.copy(isSending = false, isFailed = true))
        _errors.tryEmit(err?.message ?: "Ошибка отправки")
        return true
    }

    private suspend fun flushPendingTextOutbox() {
        if (outboxFlushInFlight) return
        outboxFlushInFlight = true
        try {
            while (pendingTextOutbox.isNotEmpty()) {
                val item = pendingTextOutbox.values.firstOrNull() ?: break
                val ready = waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 12_000L)
                if (!ready) {
                    item.attempts++
                    if (item.attempts >= 3) {
                        pendingTextOutbox.remove(item.cid)
                        retryablePayloads[item.cid] = RetryableOutgoingPayload.TextMessage(
                            chatId = item.chatId,
                            text = item.text,
                            entities = item.entities,
                            replyToMessageId = item.replyToMessageId,
                            silent = item.silent
                        )
                        replaceOptimisticMessage(item.chatId, item.cid, item.optimistic.copy(isSending = false, isFailed = true))
                        _errors.tryEmit("Не удалось отправить сообщение: нет соединения с MAX")
                    } else {
                        // Leave queued in pendingTextOutbox — will auto-flush on next LOGIN success
                        break
                    }
                    continue
                }
                val done = dispatchTextOutboxItemNow(item)
                if (!done) {
                    if (!isSocketOpen && !isConnecting && started) {
                        reconnectJob?.cancel()
                        connectSocket()
                    }
                    val backoffMs = if (_pmsConfig.value.opcodeBackoffEnabled) {
                        (350L * item.attempts.coerceIn(1, 5)).coerceAtMost(2_000L)
                    } else {
                        350L
                    }
                    delay(backoffMs)
                }
            }
        } finally {
            outboxFlushInFlight = false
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

    fun sendTextWithEntitiesSimple(
        chatId: Long,
        text: String,
        entities: List<MaxTextEntity>,
        replyToMessageId: Long,
        silent: Boolean,
        scheduledTimeMs: Long = 0L
    ) {
        sendFormattedTextMessage(
            chatId = chatId,
            text = text,
            entities = entities,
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
     * Retry wrapper: MAX transcodes newly uploaded voice, video-note, video, and photo
     * attachments asynchronously and rejects MSG_SEND / STORIES_SEND with "attach.not.ready" for 1-5s.
     */
    private suspend fun sendRequestWithNotReadyRetry(
        opcode: Int,
        payload: JsonObject,
        maxAttempts: Int = 25,
        retryDelayMs: Long = 1_000L
    ): Result<JsonObject> {
        var lastResult: Result<JsonObject> = Result.failure(IllegalStateException("Запрос не выполнен"))
        var transientReconnects = 0
        for (attempt in 0 until maxAttempts) {
            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
            }
            val res = sendRequest(opcode, payload)
            lastResult = res
            if (res.isSuccess) return res
            val ex = res.exceptionOrNull()
            val code = (ex as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
            val msg = ex?.message.orEmpty().lowercase()
            val combined = "$code $msg"
            val isNotReady = combined.contains("not.ready") ||
                combined.contains("not_ready") ||
                combined.contains("not ready") ||
                combined.contains("file.not.ready") ||
                combined.contains("processing") ||
                combined.contains("upload.in.progress") ||
                combined.contains("attach.processing") ||
                combined.contains("attach.not.ready") ||
                combined.contains("обрабатыва") ||
                combined.contains("не готов") ||
                combined.contains("попробуйте позже") ||
                combined.contains("try.again") ||
                combined.contains("temporarily")
            val isTransientDrop = ex !is MaxProtocolException && (
                combined.contains("переподключается") ||
                    combined.contains("разорвано") ||
                    combined.contains("нет подключения") ||
                    combined.contains("не ответил вовремя") ||
                    combined.contains("ошибка отправки пакета")
                )
            if (isTransientDrop && transientReconnects < 4 && attempt < maxAttempts - 1) {
                transientReconnects++
                delay(900L)
                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
                continue
            }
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
        val payload = RetryableOutgoingPayload.SingleAttachment(
            chatId = chatId,
            kind = kind,
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            caption = caption,
            isVideoNote = isVideoNote,
            replyToMessageId = replyToMessageId,
            durationSec = durationSec,
            localPath = localPath
        )
        retryablePayloads[cid] = payload
        upsertMessage(chatId, optimisticMsg)
        launchSingleAttachmentUpload(cid, optimisticMsg, optimisticAttach, payload)
    }

    private fun launchSingleAttachmentUpload(
        cid: Long,
        optimisticMsg: MaxMessage,
        optimisticAttach: MaxAttachment,
        payload: RetryableOutgoingPayload.SingleAttachment
    ) {
        val chatId = payload.chatId
        val kind = payload.kind
        val fileName = payload.fileName
        val mimeType = payload.mimeType
        val bytes = payload.bytes
        val caption = payload.caption
        val isVideoNote = payload.isVideoNote
        val replyToMessageId = payload.replyToMessageId
        val durationSec = payload.durationSec
        val localPath = payload.localPath

        activeUploadJobs.remove(cid)?.cancel()
        updateUploadProgress(cid, 0.02f)

        val job = scope.launch {
            try {
                fun extractUploadUrl(p: JsonObject?): String? {
                    if (p == null) return null
                    return p.str("url")
                        ?: p.arr("info")?.firstOrNull()?.asObjOrNull()?.str("url")
                        ?: p.obj("info")?.str("url")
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

                fun isPermanentNonRetryableError(err: Throwable?): Boolean {
                    val code = (err as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
                    val msg = err?.message.orEmpty().lowercase()
                    val combined = "$code $msg"
                    return combined.contains("file.too.large") ||
                        combined.contains("too.large") ||
                        combined.contains("forbidden") ||
                        combined.contains("chat.denied") ||
                        combined.contains("access.denied") ||
                        combined.contains("user.blocked")
                }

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
                                "vnote_plain",
                                MaxOpcode.VIDEO_UPLOAD,
                                buildJsonObject {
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
                            )
                        )
                    } else {
                        listOf(
                            UploadPlan(
                                "video_plain",
                                MaxOpcode.VIDEO_UPLOAD,
                                buildJsonObject { put("count", JsonPrimitive(1)) },
                                "VIDEO"
                            ),
                            UploadPlan(
                                "video_type0",
                                MaxOpcode.VIDEO_UPLOAD,
                                buildJsonObject {
                                    put("count", JsonPrimitive(1))
                                    put("type", JsonPrimitive(0))
                                },
                                "VIDEO"
                            )
                        )
                    }
                    "AUDIO" -> listOf(
                        UploadPlan(
                            "audio_82_flag",
                            MaxOpcode.AUDIO_UPLOAD,
                            buildJsonObject {
                                put("count", JsonPrimitive(1))
                                put("audio", JsonPrimitive(true))
                            },
                            "AUDIO"
                        ),
                        UploadPlan(
                            "audio_81_legacy",
                            MaxOpcode.AUDIO_UPLOAD_ALT,
                            buildJsonObject { put("count", JsonPrimitive(1)) },
                            "AUDIO"
                        ),
                        UploadPlan(
                            "audio_82_type2",
                            MaxOpcode.AUDIO_UPLOAD,
                            buildJsonObject {
                                put("count", JsonPrimitive(1))
                                put("type", JsonPrimitive(2))
                            },
                            "AUDIO"
                        ),
                        UploadPlan(
                            "audio_82_plain",
                            MaxOpcode.AUDIO_UPLOAD,
                            buildJsonObject { put("count", JsonPrimitive(1)) },
                            "AUDIO"
                        )
                    )
                    else -> listOf(
                        UploadPlan("file", MaxOpcode.FILE_UPLOAD, buildJsonObject { put("count", JsonPrimitive(1)) }, "FILE")
                    )
                }

                var finalSendRes: Result<JsonObject>? = null
                var lastErrorMsg: String? = null
                var permanentFailure = false
                var attemptCid = cid
                var cachedAttaches: List<JsonObject>? = null

                // Resilient automatic retry loop: keep trying across transient drops / CDN glitches
                // and only show the red error indicator after all automatic rounds are exhausted.
                val maxUploadRounds = 5
                for (round in 0 until maxUploadRounds) {
                    if (finalSendRes != null || permanentFailure) break
                    if (round > 0) {
                        val backoffMs = when (round) {
                            1 -> 1_200L
                            2 -> 2_000L
                            3 -> 3_000L
                            else -> 4_000L
                        }
                        delay(backoffMs)
                    }
                    if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                        val ready = waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
                        if (!ready) {
                            lastErrorMsg = "Нет соединения с MAX — повторная попытка..."
                            continue
                        }
                    }

                    // If bytes were ALREADY uploaded to MAX CDN in a previous round and only MSG_SEND
                    // hit a transient disconnect, resend directly without wasting bandwidth re-uploading!
                    val readyCached = cachedAttaches
                    if (!readyCached.isNullOrEmpty()) {
                        var allProtoPayload = true
                        for (attachCandidate in readyCached) {
                            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
                            }
                            updateUploadProgress(cid, 0.96f)
                            val res = sendRequestWithNotReadyRetry(
                                opcode = MaxOpcode.MSG_SEND,
                                payload = buildSendMessagePayload(attachCandidate, attemptCid),
                                maxAttempts = when (kind) {
                                    "VIDEO" -> 25
                                    "FILE" -> 20
                                    "AUDIO" -> 15
                                    else -> 12
                                },
                                retryDelayMs = if (kind == "AUDIO") 800L else 1_000L
                            )
                            if (res.isSuccess) {
                                finalSendRes = res
                                break
                            } else {
                                val ex = res.exceptionOrNull()
                                lastErrorMsg = ex?.message ?: lastErrorMsg
                                if (isPermanentNonRetryableError(ex)) {
                                    permanentFailure = true
                                    break
                                }
                                val code = (ex as? MaxProtocolException)?.errorCode?.lowercase().orEmpty()
                                if (!code.contains("proto.payload")) allProtoPayload = false
                                attemptCid--
                            }
                        }
                        if (finalSendRes != null || permanentFailure) break
                        if (allProtoPayload) {
                            // Cached token may have expired or been bound to a rejected plan; request fresh upload
                            cachedAttaches = null
                        } else {
                            continue
                        }
                    }

                    for (plan in plans) {
                        if (finalSendRes != null || permanentFailure) break
                        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                            if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)) {
                                lastErrorMsg = "Соединение с MAX переподключается"
                                break
                            }
                        }
                        val initRes = sendRequest(plan.initOpcode, plan.initPayload)
                        val resolvedInit = initRes.getOrNull()
                        val resolvedUrl = extractUploadUrl(resolvedInit)
                        if (resolvedInit == null || resolvedUrl.isNullOrBlank()) {
                            val ex = initRes.exceptionOrNull()
                            lastErrorMsg = ex?.message ?: lastErrorMsg
                            if (isPermanentNonRetryableError(ex)) {
                                permanentFailure = true
                                break
                            }
                            continue
                        }
                        // Never send audio/voice bytes to image/sticker hosts (iu.*/iusmile.*), but allow both au.* and vu.* hosts!
                        if (plan.attachMode == "AUDIO") {
                            val lowUrl = resolvedUrl.lowercase()
                            val isImageHost = lowUrl.contains("iusmile.") || lowUrl.contains("://iu.") || lowUrl.contains("uploadimage")
                            if (isImageHost) continue
                        }
                        var initPayload = resolvedInit
                        val uploadUrl = resolvedUrl
                        var infoObj = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()
                            ?: initPayload.obj("info")
                        updateUploadProgress(cid, 0.05f)
                        var uploadedBody = platformHttpUpload(
                            uploadUrl = uploadUrl,
                            fieldName = "file",
                            fileName = fileName,
                            mimeType = mimeType,
                            bytes = bytes,
                            onProgress = { frac ->
                                val mapped = (0.05f + frac * 0.88f).coerceIn(0.05f, 0.93f)
                                updateUploadProgress(cid, mapped)
                            }
                        )
                        // On HTTP upload failure, request a fresh upload URL once and retry immediately.
                        if (uploadedBody == null && _pmsConfig.value.uploadRetryWithNewUrl) {
                            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 10_000L)
                            }
                            val retryInitPayload = sendRequest(plan.initOpcode, plan.initPayload).getOrNull()
                            val retryUploadUrl = extractUploadUrl(retryInitPayload)
                            val retryLow = retryUploadUrl?.lowercase().orEmpty()
                            val isBadAudioUrl = plan.attachMode == "AUDIO" && retryUploadUrl != null && (
                                retryLow.contains("iusmile.") ||
                                    retryLow.contains("://iu.") ||
                                    retryLow.contains("uploadimage")
                                )
                            if (retryInitPayload != null && !retryUploadUrl.isNullOrBlank() && !isBadAudioUrl) {
                                initPayload = retryInitPayload
                                infoObj = retryInitPayload.arr("info")?.firstOrNull()?.asObjOrNull()
                                    ?: retryInitPayload.obj("info")
                                updateUploadProgress(cid, 0.08f)
                                uploadedBody = platformHttpUpload(
                                    uploadUrl = retryUploadUrl,
                                    fieldName = "file",
                                    fileName = fileName,
                                    mimeType = mimeType,
                                    bytes = bytes,
                                    onProgress = { frac ->
                                        val mapped = (0.08f + frac * 0.85f).coerceIn(0.08f, 0.93f)
                                        updateUploadProgress(cid, mapped)
                                    }
                                )
                            }
                        }
                        if (uploadedBody == null) {
                            lastErrorMsg = "Не удалось загрузить файл на сервер MAX"
                            continue
                        }
                        updateUploadProgress(cid, 0.95f)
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
                                if (vidId > 0L || token.isNotBlank()) {
                                    if (plan.attachMode == "VIDEO_NOTE") {
                                        if (vidId > 0L) rememberKnownVideoNoteId(vidId)
                                        // 80 zero bytes in Base64 -> encoded as native MsgPack binary by MaxMessagePackCodec
                                        val zeroWaveB64 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
                                        // 1. Exact official MAX round video-note attach: _type=VIDEO, token, videoType=1, duration, wave(80 zeros)
                                        if (token.isNotBlank()) {
                                            candidateAttaches.add(
                                                buildJsonObject {
                                                    put("_type", JsonPrimitive("VIDEO"))
                                                    put("token", JsonPrimitive(token))
                                                    put("videoType", JsonPrimitive(1))
                                                    put("duration", JsonPrimitive(durMs))
                                                    put("wave", buildJsonObject { put("\$bin", JsonPrimitive(zeroWaveB64)) })
                                                }
                                            )
                                        }
                                        // 2. Variant with videoId + wave + duration
                                        if (vidId > 0L) {
                                            candidateAttaches.add(
                                                buildJsonObject {
                                                    put("_type", JsonPrimitive("VIDEO"))
                                                    put("videoType", JsonPrimitive(1))
                                                    put("videoId", JsonPrimitive(vidId))
                                                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                                    put("duration", JsonPrimitive(durMs))
                                                    put("wave", buildJsonObject { put("\$bin", JsonPrimitive(zeroWaveB64)) })
                                                }
                                            )
                                        }
                                        // 3. Variant with videoType=1 + duration without wave
                                        candidateAttaches.add(
                                            buildJsonObject {
                                                put("_type", JsonPrimitive("VIDEO"))
                                                put("videoType", JsonPrimitive(1))
                                                if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                                if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                                put("duration", JsonPrimitive(durMs))
                                            }
                                        )
                                        // 4. Minimal videoType=1 (never downgrade circle to videoType=0 square video!)
                                        candidateAttaches.add(
                                            buildJsonObject {
                                                put("_type", JsonPrimitive("VIDEO"))
                                                put("videoType", JsonPrimitive(1))
                                                if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                                if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                            }
                                        )
                                    } else {
                                        candidateAttaches.add(
                                            buildJsonObject {
                                                put("_type", JsonPrimitive("VIDEO"))
                                                put("videoType", JsonPrimitive(0))
                                                if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                                if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                            }
                                        )
                                        if (durationSec > 0) {
                                            candidateAttaches.add(
                                                buildJsonObject {
                                                    put("_type", JsonPrimitive("VIDEO"))
                                                    put("videoType", JsonPrimitive(0))
                                                    if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                                    put("duration", JsonPrimitive(durMs))
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            "AUDIO" -> {
                                val firstAudioEntry = parsedUpload?.obj("audios")?.entries?.firstOrNull()
                                val firstAudioObj = firstAudioEntry?.value?.asObjOrNull() ?: parsedUpload?.obj("audio")
                                val rawTokenFallback = uploadedBody.trim().takeIf { raw ->
                                    raw.length in 16..512 && !raw.startsWith("{") && !raw.startsWith("<") && !raw.any { it.isWhitespace() }
                                }
                                val audId = infoObj?.longOrNull("audioId")
                                    ?: initPayload.longOrNull("audioId")
                                    ?: parsedUpload?.longOrNull("audioId")
                                    ?: firstAudioObj?.longOrNull("audioId")
                                    ?: firstAudioObj?.longOrNull("id")
                                    ?: firstAudioEntry?.key?.toLongOrNull()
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
                                    ?: firstAudioObj?.str("token")
                                    ?: firstAudioObj?.str("audioToken")
                                    ?: rawTokenFallback
                                    ?: ""
                                if (audId > 0L || token.isNotBlank()) {
                                    // 1. Clean canonical MAX AUDIO attach (no spurious extra fields)
                                    candidateAttaches.add(
                                        buildJsonObject {
                                            put("_type", JsonPrimitive("AUDIO"))
                                            if (audId > 0L) put("audioId", JsonPrimitive(audId))
                                            if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                        }
                                    )
                                    // 2. With duration
                                    candidateAttaches.add(
                                        buildJsonObject {
                                            put("_type", JsonPrimitive("AUDIO"))
                                            if (audId > 0L) put("audioId", JsonPrimitive(audId))
                                            if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                            put("duration", JsonPrimitive(durMs))
                                        }
                                    )
                                    // 3. audioId-only canonical form
                                    if (audId > 0L && token.isNotBlank()) {
                                        candidateAttaches.add(
                                            buildJsonObject {
                                                put("_type", JsonPrimitive("AUDIO"))
                                                put("audioId", JsonPrimitive(audId))
                                            }
                                        )
                                    }
                                    // 4. audioToken fallback
                                    if (token.isNotBlank()) {
                                        candidateAttaches.add(
                                            buildJsonObject {
                                                put("_type", JsonPrimitive("AUDIO"))
                                                put("audioToken", JsonPrimitive(token))
                                            }
                                        )
                                    }
                                } else {
                                    lastErrorMsg = "Сервер MAX не вернул идентификатор голосового сообщения"
                                }
                            }
                            else -> {
                                val firstFileEntry = parsedUpload?.obj("files")?.entries?.firstOrNull()
                                val firstFileObj = firstFileEntry?.value?.asObjOrNull() ?: parsedUpload?.obj("file")
                                val fileId = infoObj?.longOrNull("fileId")
                                    ?: initPayload.longOrNull("fileId")
                                    ?: parsedUpload?.longOrNull("fileId")
                                    ?: firstFileObj?.longOrNull("fileId")
                                    ?: firstFileObj?.longOrNull("id")
                                    ?: firstFileEntry?.key?.toLongOrNull()
                                    ?: infoObj?.longOrNull("id")
                                    ?: initPayload.longOrNull("id")
                                    ?: parsedUpload?.longOrNull("id")
                                    ?: 0L
                                val token = infoObj?.str("token")
                                    ?: initPayload.str("token")
                                    ?: parsedUpload?.str("token")
                                    ?: firstFileObj?.str("token")
                                    ?: ""
                                // 1. Exact canonical MAX / PyMax FILE attach: ONLY _type + fileId (no extra size/name!)
                                if (fileId > 0L) {
                                    candidateAttaches.add(
                                        buildJsonObject {
                                            put("_type", JsonPrimitive("FILE"))
                                            put("fileId", JsonPrimitive(fileId))
                                        }
                                    )
                                }
                                // 2. fileId + token
                                if (fileId > 0L && token.isNotBlank()) {
                                    candidateAttaches.add(
                                        buildJsonObject {
                                            put("_type", JsonPrimitive("FILE"))
                                            put("fileId", JsonPrimitive(fileId))
                                            put("token", JsonPrimitive(token))
                                        }
                                    )
                                }
                                // 3. fileId + name (without size)
                                if (fileId > 0L) {
                                    candidateAttaches.add(
                                        buildJsonObject {
                                            put("_type", JsonPrimitive("FILE"))
                                            put("fileId", JsonPrimitive(fileId))
                                            put("name", JsonPrimitive(fileName))
                                        }
                                    )
                                }
                                // 4. token-only or full legacy fallback
                                if (token.isNotBlank()) {
                                    candidateAttaches.add(
                                        buildJsonObject {
                                            put("_type", JsonPrimitive("FILE"))
                                            if (fileId > 0L) put("fileId", JsonPrimitive(fileId))
                                            put("token", JsonPrimitive(token))
                                            put("name", JsonPrimitive(fileName))
                                        }
                                    )
                                }
                            }
                        }

                        if (candidateAttaches.isEmpty()) {
                            lastErrorMsg = lastErrorMsg ?: "Сервер MAX не вернул данные загруженного файла"
                            continue
                        }

                        // Cache uploaded candidates so a transient reconnect during MSG_SEND never wastes upload bytes
                        cachedAttaches = candidateAttaches.toList()

                        // Give MAX CDN a brief moment to commit uploaded file/voice/circle before first MSG_SEND
                        if (kind == "FILE" || kind == "AUDIO" || isVideoNote) {
                            delay(350L)
                        }

                        for (attachCandidate in candidateAttaches) {
                            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                                if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)) {
                                    lastErrorMsg = "Соединение с MAX переподключается"
                                    break
                                }
                            }
                            updateUploadProgress(cid, 0.97f)
                            val res = sendRequestWithNotReadyRetry(
                                opcode = MaxOpcode.MSG_SEND,
                                payload = buildSendMessagePayload(attachCandidate, attemptCid),
                                maxAttempts = when (kind) {
                                    "VIDEO" -> 25
                                    "FILE" -> 20
                                    "AUDIO" -> 15
                                    else -> 12
                                },
                                retryDelayMs = if (kind == "AUDIO") 800L else 1_000L
                            )
                            if (res.isSuccess) {
                                finalSendRes = res
                                break
                            } else {
                                val ex = res.exceptionOrNull()
                                lastErrorMsg = ex?.message ?: lastErrorMsg
                                attemptCid--
                                if (isPermanentNonRetryableError(ex)) {
                                    permanentFailure = true
                                    break
                                }
                            }
                        }
                        if (finalSendRes != null || permanentFailure) break
                    }
                }

                val sendRes = finalSendRes ?: Result.failure(IllegalStateException(lastErrorMsg ?: "Ошибка отправки медиа"))
                clearUploadProgress(cid)
                sendRes.onSuccess { p ->
                    retryablePayloads.remove(cid)
                    val curMyId = _currentUser.value?.id ?: 0L
                    val parsed = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, curMyId, usersById) }
                    if (parsed != null) {
                        val patchedAttaches = parsed.attachments.map { att ->
                            when {
                                kind == "VIDEO" && att is MaxAttachment.Video -> {
                                    val circleFlag = isVideoNote || att.isVideoNote
                                    if (circleFlag && att.videoId > 0L) rememberKnownVideoNoteId(att.videoId)
                                    att.copy(
                                        isVideoNote = circleFlag,
                                        durationSec = if (att.durationSec > 0) att.durationSec else durationSec,
                                        localPath = localPath ?: att.localPath
                                    )
                                }
                                kind == "AUDIO" && att is MaxAttachment.Audio -> att.copy(
                                    durationSec = if (att.durationSec > 0) att.durationSec else durationSec,
                                    localPath = localPath ?: att.localPath
                                )
                                kind == "PHOTO" && att is MaxAttachment.Photo -> att.copy(
                                    localPath = localPath ?: att.localPath
                                )
                                kind == "FILE" && att is MaxAttachment.File -> att.copy(
                                    fileName = fileName.ifBlank { att.fileName },
                                    sizeBytes = if (att.sizeBytes > 0L) att.sizeBytes else bytes.size.toLong(),
                                    localPath = localPath ?: att.localPath
                                )
                                else -> att
                            }
                        }
                        val finalMsg = parsed.copy(attachments = patchedAttaches.ifEmpty { listOf(optimisticAttach) })
                        replaceOptimisticMessage(chatId, cid, finalMsg)
                        updateChatFromIncomingMessage(chatId, finalMsg)
                    } else {
                        replaceOptimisticMessage(chatId, cid, optimisticMsg.copy(isSending = false, isFailed = false))
                    }
                }.onFailure {
                    markOptimisticFailed(chatId, cid)
                    _errors.tryEmit(it.message ?: "Ошибка отправки медиа")
                }
            } catch (ce: CancellationException) {
                clearUploadProgress(cid)
                throw ce
            } catch (t: Throwable) {
                clearUploadProgress(cid)
                markOptimisticFailed(chatId, cid)
                _errors.tryEmit(t.message ?: "Ошибка отправки медиа")
            } finally {
                if (activeUploadJobs[cid] === coroutineContext[Job]) {
                    activeUploadJobs.remove(cid)
                }
            }
        }
        activeUploadJobs[cid] = job
    }

    private fun updateUploadProgress(msgId: Long, progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        val cur = _uploadProgressByMsgId.value
        val prev = cur[msgId]
        if (prev != null && kotlin.math.abs(prev - clamped) < 0.015f && clamped < 0.99f) return
        val next = cur.toMutableMap()
        next[msgId] = clamped
        _uploadProgressByMsgId.value = next
    }

    private fun clearUploadProgress(msgId: Long) {
        val cur = _uploadProgressByMsgId.value
        if (!cur.containsKey(msgId)) return
        val next = cur.toMutableMap()
        next.remove(msgId)
        _uploadProgressByMsgId.value = next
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
            val albumPayload = RetryableOutgoingPayload.MediaAlbum(
                chatId = chatId,
                items = batch,
                caption = batchCaption,
                replyToMessageId = batchReplyId
            )
            retryablePayloads[cid] = albumPayload
            upsertMessage(chatId, optimisticMsg)
            launchMediaAlbumUpload(cid, optimisticMsg, optimisticAttaches, albumPayload)
        }
    }

    private fun launchMediaAlbumUpload(
        cid: Long,
        optimisticMsg: MaxMessage,
        optimisticAttaches: List<MaxAttachment>,
        payload: RetryableOutgoingPayload.MediaAlbum
    ) {
        val chatId = payload.chatId
        val batch = payload.items
        val batchCaption = payload.caption
        val batchReplyId = payload.replyToMessageId
        val myId = _currentUser.value?.id ?: 0L

        activeUploadJobs.remove(cid)?.cancel()
        updateUploadProgress(cid, 0.02f)

        val job = scope.launch {
            try {
                if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                    waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
                }
                if (!isSocketOpen || !handshakeCompleted) {
                    clearUploadProgress(cid)
                    markOptimisticFailed(chatId, cid)
                    _errors.tryEmit("Нет соединения с MAX — нажмите на значок ошибки для повтора")
                    return@launch
                }

                val uploadedAttaches = mutableListOf<JsonObject>()
                val uploadedLocals = mutableListOf<String?>()
                val uploadedKinds = mutableListOf<String>()
                val uploadedDurations = mutableListOf<Int>()

                for ((itemIdx, item) in batch.withIndex()) {
                    val isVideo = item.kind == "VIDEO"
                    var itemAttach: JsonObject? = null
                    for (uploadAttempt in 0 until 4) {
                        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
                        }
                        if (uploadAttempt > 0) delay(900L * uploadAttempt)
                        val initRes = if (isVideo) {
                            sendRequest(
                                MaxOpcode.VIDEO_UPLOAD,
                                buildJsonObject {
                                    put("count", JsonPrimitive(1))
                                }
                            )
                        } else {
                            sendRequest(MaxOpcode.PHOTO_UPLOAD, buildJsonObject { put("count", JsonPrimitive(1)) })
                        }
                        val initPayload = initRes.getOrNull() ?: continue
                        val infoObj = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()
                            ?: initPayload.obj("info")
                        val uploadUrl = initPayload.str("url") ?: infoObj?.str("url") ?: continue
                        val baseFrac = itemIdx.toFloat() / batch.size.coerceAtLeast(1).toFloat()
                        val sliceFrac = 0.88f / batch.size.coerceAtLeast(1).toFloat()
                        val uploadedBody = platformHttpUpload(
                            uploadUrl = uploadUrl,
                            fieldName = "file",
                            fileName = item.fileName,
                            mimeType = item.mimeType,
                            bytes = item.bytes,
                            onProgress = { frac ->
                                updateUploadProgress(cid, (0.04f + baseFrac * 0.88f + frac * sliceFrac).coerceIn(0.04f, 0.93f))
                            }
                        ) ?: continue
                        val parsedUpload = runCatching {
                            val trimmed = uploadedBody.trim()
                            if (trimmed.startsWith("{")) {
                                MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), trimmed)
                            } else null
                        }.getOrNull()

                        if (isVideo) {
                            val vidId = infoObj?.longOrNull("videoId")
                                ?: parsedUpload?.longOrNull("videoId")
                                ?: infoObj?.longOrNull("id")
                                ?: 0L
                            val token = infoObj?.str("token")
                                ?: initPayload.str("token")
                                ?: parsedUpload?.str("token")
                                ?: ""
                            if (vidId > 0L || token.isNotBlank()) {
                                itemAttach = buildJsonObject {
                                    put("_type", JsonPrimitive("VIDEO"))
                                    put("videoType", JsonPrimitive(0))
                                    if (vidId > 0L) put("videoId", JsonPrimitive(vidId))
                                    if (token.isNotBlank()) put("token", JsonPrimitive(token))
                                }
                                break
                            }
                        } else {
                            val photoEntry = parsedUpload?.obj("photos")?.values?.firstOrNull()?.asObjOrNull()
                            val token = photoEntry?.str("token")
                                ?: parsedUpload?.str("photoToken")
                                ?: parsedUpload?.str("token")
                                ?: infoObj?.str("token")
                                ?: initPayload.str("token")
                                ?: ""
                            if (token.isNotBlank()) {
                                itemAttach = buildJsonObject {
                                    put("_type", JsonPrimitive("PHOTO"))
                                    put("photoToken", JsonPrimitive(token))
                                }
                                break
                            }
                        }
                    }
                    if (itemAttach != null) {
                        uploadedAttaches.add(itemAttach)
                        uploadedLocals.add(item.localPath)
                        uploadedKinds.add(item.kind)
                        uploadedDurations.add(item.durationSec)
                    }
                }

                if (uploadedAttaches.isEmpty()) {
                    clearUploadProgress(cid)
                    markOptimisticFailed(chatId, cid)
                    _errors.tryEmit("Не удалось загрузить медиа на сервер MAX")
                    return@launch
                }
                if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                    waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 15_000L)
                }

                suspend fun sendSingleUploadedAttach(
                    attach: JsonObject,
                    localPath: String?,
                    kind: String,
                    durationSec: Int,
                    singleCaption: String,
                    singleReplyId: Long?,
                    idxOffset: Int
                ): Result<JsonObject> {
                    val singleCid = -(Random.nextLong(100_000L, 9_999_999_999L) + idxOffset)
                    val singleTsMs = platformEpochMillis() + idxOffset
                    val singleOptAttach = if (kind == "VIDEO") {
                        MaxAttachment.Video(localPath = localPath, durationSec = durationSec, isVideoNote = false)
                    } else {
                        MaxAttachment.Photo(localPath = localPath)
                    }
                    val singleOptMsg = MaxMessage(
                        id = singleCid,
                        chatId = chatId,
                        senderId = myId,
                        senderName = _currentUser.value?.fullName ?: "Вы",
                        senderAvatarUrl = _currentUser.value?.avatarUrl,
                        isOutgoing = true,
                        text = singleCaption,
                        timestampSec = singleTsMs / 1000L,
                        timestampMs = singleTsMs,
                        isSending = true,
                        attachments = listOf(singleOptAttach)
                    )
                    upsertMessage(chatId, singleOptMsg)
                    val singlePayload = buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("message", buildJsonObject {
                            put("isLive", JsonPrimitive(false))
                            put("detectShare", JsonPrimitive(false))
                            if (singleCaption.isNotEmpty()) put("text", JsonPrimitive(singleCaption))
                            put("cid", JsonPrimitive(singleCid))
                            put("elements", JsonArray(emptyList()))
                            put("attaches", buildJsonArray { add(attach) })
                            if (singleReplyId != null && singleReplyId > 0L) {
                                put("link", buildJsonObject {
                                    put("type", JsonPrimitive("REPLY"))
                                    put("messageId", JsonPrimitive(singleReplyId.toString()))
                                })
                            }
                        })
                        put("notify", JsonPrimitive(true))
                    }
                    val singleRes = sendRequestWithNotReadyRetry(
                        opcode = MaxOpcode.MSG_SEND,
                        payload = singlePayload,
                        maxAttempts = 15,
                        retryDelayMs = 1_000L
                    )
                    singleRes.onSuccess { p ->
                        val curMyId = _currentUser.value?.id ?: 0L
                        val parsed = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, curMyId, usersById) }
                        if (parsed != null) {
                            val patched = parsed.attachments.map { att ->
                                when (att) {
                                    is MaxAttachment.Photo -> att.copy(localPath = localPath ?: att.localPath)
                                    is MaxAttachment.Video -> att.copy(localPath = localPath ?: att.localPath)
                                    else -> att
                                }
                            }
                            val finalMsg = parsed.copy(attachments = patched.ifEmpty { listOf(singleOptAttach) })
                            replaceOptimisticMessage(chatId, singleCid, finalMsg)
                            updateChatFromIncomingMessage(chatId, finalMsg)
                        } else {
                            replaceOptimisticMessage(chatId, singleCid, singleOptMsg.copy(isSending = false))
                        }
                    }.onFailure {
                        markOptimisticFailed(chatId, singleCid)
                    }
                    return singleRes
                }

                updateUploadProgress(cid, 0.96f)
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
                clearUploadProgress(cid)
                if (sendRes.isSuccess) {
                    retryablePayloads.remove(cid)
                    val p = sendRes.getOrThrow()
                    val curMyId = _currentUser.value?.id ?: 0L
                    val parsed = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, curMyId, usersById) }
                    if (parsed != null) {
                        val keptCount = parsed.attachments.size.coerceAtMost(uploadedAttaches.size)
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

                        if (keptCount in 1 until uploadedAttaches.size) {
                            for (idx in keptCount until uploadedAttaches.size) {
                                delay(140L)
                                sendSingleUploadedAttach(
                                    attach = uploadedAttaches[idx],
                                    localPath = uploadedLocals.getOrNull(idx),
                                    kind = uploadedKinds.getOrElse(idx) { "PHOTO" },
                                    durationSec = uploadedDurations.getOrElse(idx) { 0 },
                                    singleCaption = "",
                                    singleReplyId = null,
                                    idxOffset = idx + 1
                                )
                            }
                        }
                    } else {
                        replaceOptimisticMessage(chatId, cid, optimisticMsg.copy(isSending = false, isFailed = false))
                    }
                } else {
                    val sendErr = sendRes.exceptionOrNull()
                    if (!isSocketOpen || !handshakeCompleted || isRetryableSendError(sendErr)) {
                        // Connection dropped during send: keep the album bubble intact in failed state so user can retry or cancel!
                        markOptimisticFailed(chatId, cid)
                        _errors.tryEmit(sendErr?.message ?: "Ошибка отправки альбома")
                    } else {
                        // Server explicitly rejected multi-attach schema: remove multi-bubble & send each uploaded item individually
                        retryablePayloads.remove(cid)
                        val curMap = _messagesByChat.value.toMutableMap()
                        curMap[chatId] = curMap[chatId].orEmpty().filterNot { it.id == cid }
                        _messagesByChat.value = curMap

                        var anySent = false
                        var lastErr: Throwable? = sendErr
                        for (idx in uploadedAttaches.indices) {
                            if (idx > 0) delay(140L)
                            val sRes = sendSingleUploadedAttach(
                                attach = uploadedAttaches[idx],
                                localPath = uploadedLocals.getOrNull(idx),
                                kind = uploadedKinds.getOrElse(idx) { "PHOTO" },
                                durationSec = uploadedDurations.getOrElse(idx) { 0 },
                                singleCaption = if (idx == 0) batchCaption else "",
                                singleReplyId = if (idx == 0) batchReplyId else null,
                                idxOffset = idx + 1
                            )
                            if (sRes.isSuccess) {
                                anySent = true
                            } else {
                                lastErr = sRes.exceptionOrNull()
                            }
                        }
                        if (!anySent) {
                            _errors.tryEmit(lastErr?.message ?: "Ошибка отправки альбома")
                        }
                    }
                }
            } catch (ce: CancellationException) {
                clearUploadProgress(cid)
                throw ce
            } catch (t: Throwable) {
                clearUploadProgress(cid)
                markOptimisticFailed(chatId, cid)
                _errors.tryEmit(t.message ?: "Ошибка отправки альбома")
            } finally {
                if (activeUploadJobs[cid] === coroutineContext[Job]) {
                    activeUploadJobs.remove(cid)
                }
            }
        }
        activeUploadJobs[cid] = job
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
     * For audio/voice, tries AUDIO_PLAY (301) FIRST, then FILE_DOWNLOAD_URL (88), then VIDEO_PLAY_URL (83).
     */
    suspend fun resolveFileOrAudioUrl(
        chatId: Long,
        messageId: Long,
        mediaId: Long,
        token: String = "",
        isAudio: Boolean = false
    ): String? {
        if (mediaId <= 0L && token.isBlank()) return null
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(3_500L)
        }
        if (!isSocketOpen || !handshakeCompleted) return null

        fun extractAnyHttpUrl(obj: JsonObject?): String? {
            if (obj == null) return null
            val direct = obj.str("url")
                ?: obj.str("downloadUrl")
                ?: obj.str("fileUrl")
                ?: obj.str("audioUrl")
                ?: obj.str("mp3Url")
                ?: obj.str("baseUrl")
                ?: obj.str("link")
                ?: obj.obj("file")?.let { it.str("url") ?: it.str("downloadUrl") ?: it.str("fileUrl") }
            if (!direct.isNullOrBlank() && direct.startsWith("http", ignoreCase = true)) return direct
            return obj.values.firstNotNullOfOrNull { el ->
                runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                    ?.takeIf { it.startsWith("http", ignoreCase = true) }
            }
        }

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
            resolved = extractAnyHttpUrl(audioPlayRes)
        }
        if (resolved.isNullOrBlank() && (mediaId > 0L || token.isNotBlank())) {
            val filePayloads = buildList {
                add(
                    buildJsonObject {
                        if (mediaId > 0L) put("fileId", JsonPrimitive(mediaId))
                        if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                        if (messageId != 0L) put("messageId", JsonPrimitive(messageId))
                        if (token.isNotBlank()) put("token", JsonPrimitive(token))
                    }
                )
                if (messageId > 0L) {
                    add(
                        buildJsonObject {
                            if (mediaId > 0L) put("fileId", JsonPrimitive(mediaId))
                            if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                            put("messageId", JsonPrimitive(messageId.toString()))
                            if (token.isNotBlank()) put("token", JsonPrimitive(token))
                        }
                    )
                }
                if (mediaId > 0L) {
                    add(
                        buildJsonObject {
                            put("fileId", JsonPrimitive(mediaId))
                            if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                            if (messageId != 0L) put("messageId", JsonPrimitive(messageId))
                        }
                    )
                }
            }
            for (payload in filePayloads) {
                val fileRes = sendRequest(MaxOpcode.FILE_DOWNLOAD_URL, payload).getOrNull()
                resolved = extractAnyHttpUrl(fileRes)
                if (!resolved.isNullOrBlank()) break
            }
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

    fun resolveFileDownloadUrlAsync(
        chatId: Long,
        messageId: Long,
        fileId: Long,
        token: String,
        onComplete: (String?) -> Unit
    ) {
        scope.launch {
            val u = runCatching { resolveFileOrAudioUrl(chatId, messageId, fileId, token, isAudio = false) }.getOrNull()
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

    private fun clearAllRetryableUploads() {
        activeUploadJobs.values.forEach { it.cancel() }
        activeUploadJobs.clear()
        retryablePayloads.clear()
        _uploadProgressByMsgId.value = emptyMap()
    }

    private fun failActiveUploadsOnDisconnect() {
        if (activeUploadJobs.isEmpty()) return
        val activeSnapshot = activeUploadJobs.entries.toList()
        activeUploadJobs.clear()
        for ((cid, job) in activeSnapshot) {
            job.cancel()
            clearUploadProgress(cid)
            val chatId = retryablePayloads[cid]?.chatId
                ?: _messagesByChat.value.entries.firstOrNull { (_, msgs) -> msgs.any { it.id == cid } }?.key
            if (chatId != null) {
                markOptimisticFailed(chatId, cid)
            }
        }
    }

    fun retryFailedMessage(chatId: Long, messageId: Long) {
        val existingMsg = _messagesByChat.value[chatId]?.firstOrNull { it.id == messageId } ?: return
        val payload = retryablePayloads[messageId]
        when (payload) {
            is RetryableOutgoingPayload.SingleAttachment -> {
                val refreshed = existingMsg.copy(isSending = true, isFailed = false)
                replaceOptimisticMessage(chatId, messageId, refreshed)
                val optAttach = existingMsg.attachments.firstOrNull() ?: when (payload.kind) {
                    "PHOTO" -> MaxAttachment.Photo(localPath = payload.localPath)
                    "VIDEO" -> MaxAttachment.Video(localPath = payload.localPath, durationSec = payload.durationSec, isVideoNote = payload.isVideoNote)
                    "AUDIO" -> MaxAttachment.Audio(localPath = payload.localPath, durationSec = payload.durationSec, isVoice = true)
                    else -> MaxAttachment.File(localPath = payload.localPath, fileName = payload.fileName, sizeBytes = payload.bytes.size.toLong())
                }
                launchSingleAttachmentUpload(messageId, refreshed, optAttach, payload)
            }
            is RetryableOutgoingPayload.MediaAlbum -> {
                val refreshed = existingMsg.copy(isSending = true, isFailed = false)
                replaceOptimisticMessage(chatId, messageId, refreshed)
                val optAttaches = existingMsg.attachments.ifEmpty {
                    payload.items.map { item ->
                        if (item.kind == "VIDEO") {
                            MaxAttachment.Video(localPath = item.localPath, durationSec = item.durationSec, isVideoNote = false)
                        } else {
                            MaxAttachment.Photo(localPath = item.localPath)
                        }
                    }
                }
                launchMediaAlbumUpload(messageId, refreshed, optAttaches, payload)
            }
            is RetryableOutgoingPayload.TextMessage -> {
                retryablePayloads.remove(messageId)
                val refreshed = existingMsg.copy(isSending = true, isFailed = false)
                replaceOptimisticMessage(chatId, messageId, refreshed)
                val item = PendingTextOutboxItem(
                    cid = messageId,
                    chatId = chatId,
                    text = payload.text,
                    entities = payload.entities,
                    replyToMessageId = payload.replyToMessageId,
                    silent = payload.silent,
                    optimistic = refreshed,
                    createdAtMs = platformEpochMillis()
                )
                if (isSocketOpen && handshakeCompleted && sessionAuthenticated && pendingTextOutbox.isEmpty()) {
                    scope.launch {
                        val sentOk = dispatchTextOutboxItemNow(item)
                        if (!sentOk) {
                            pendingTextOutbox[item.cid] = item
                            flushPendingTextOutbox()
                        }
                    }
                } else {
                    pendingTextOutbox[messageId] = item
                    scope.launch { flushPendingTextOutbox() }
                }
            }
            null -> {
                // Fallback for text-only failed messages without a cached payload
                if (existingMsg.text.isNotBlank() && existingMsg.attachments.isEmpty()) {
                    val refreshed = existingMsg.copy(isSending = true, isFailed = false)
                    replaceOptimisticMessage(chatId, messageId, refreshed)
                    val item = PendingTextOutboxItem(
                        cid = messageId,
                        chatId = chatId,
                        text = existingMsg.text,
                        entities = existingMsg.entities,
                        replyToMessageId = existingMsg.replyTo?.messageId,
                        silent = false,
                        optimistic = refreshed,
                        createdAtMs = platformEpochMillis()
                    )
                    pendingTextOutbox[messageId] = item
                    scope.launch { flushPendingTextOutbox() }
                } else {
                    _errors.tryEmit("Данные файла недоступны для повтора — отправьте файл заново")
                }
            }
        }
    }

    fun cancelFailedMessage(chatId: Long, messageId: Long) {
        activeUploadJobs.remove(messageId)?.cancel()
        retryablePayloads.remove(messageId)
        pendingTextOutbox.remove(messageId)
        clearUploadProgress(messageId)
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId] ?: return
        val filtered = list.filterNot { it.id == messageId }
        if (filtered.size != list.size) {
            map[chatId] = filtered
            _messagesByChat.value = map
            scheduleSaveRecentMessages()
        }
    }

    private fun markOptimisticFailed(chatId: Long, cid: Long) {
        clearUploadProgress(cid)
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
            // MAX poll settings bitmask:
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

    private fun pollMutexFor(chatId: Long, messageId: Long): Mutex =
        pollActionMutexes.getOrPut("$chatId:$messageId") { Mutex() }

    private suspend fun sendPollRetractRpc(chatId: Long, messageId: Long, pollId: Long): Result<JsonObject> {
        val basePollPayload = buildJsonObject {
            put("messageId", JsonPrimitive(messageId))
            put("chatId", JsonPrimitive(chatId))
            if (pollId > 0L) put("pollId", JsonPrimitive(pollId))
        }
        // Standard MAX protocol retracts votes via POLL_VOTE (304) with empty answersIds first;
        // fall back to POLL_RETRACT (307) / POLL_CANCEL_VOTE (308) / unvote flag only if needed.
        val attempts: List<Pair<Int, JsonObject>> = listOf(
            MaxOpcode.POLL_VOTE to buildJsonObject {
                put("messageId", JsonPrimitive(messageId))
                put("chatId", JsonPrimitive(chatId))
                if (pollId > 0L) put("pollId", JsonPrimitive(pollId))
                put("answersIds", JsonArray(emptyList()))
            },
            MaxOpcode.POLL_RETRACT to basePollPayload,
            MaxOpcode.POLL_CANCEL_VOTE to basePollPayload,
            MaxOpcode.POLL_VOTE to buildJsonObject {
                put("messageId", JsonPrimitive(messageId))
                put("chatId", JsonPrimitive(chatId))
                if (pollId > 0L) put("pollId", JsonPrimitive(pollId))
                put("unvote", JsonPrimitive(true))
            }
        )
        var lastRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось отменить голос в опросе"))
        for ((op, pl) in attempts) {
            if (!isSocketOpen) break
            lastRes = sendRequest(op, pl)
            if (lastRes.isSuccess) return lastRes
        }
        return lastRes
    }

    fun votePoll(chatId: Long, messageId: Long, optionIds: List<Int>) {
        if (optionIds.isEmpty()) return
        val tappedSet = optionIds.toSet()

        scope.launch {
            pollMutexFor(chatId, messageId).withLock {
                val previousList = _messagesByChat.value[chatId].orEmpty()
                var targetPollId = 0L
                var finalChosenIds: List<Int> = optionIds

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
                                    att.copy(options = finalOpts, totalVoters = newTotal, isClosed = false)
                                } else att
                            }
                        )
                    }
                }
                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = updatedList
                _messagesByChat.value = map

                if (!waitUntilConnected(5_000L)) {
                    val rollback = _messagesByChat.value.toMutableMap()
                    rollback[chatId] = previousList
                    _messagesByChat.value = rollback
                    _errors.tryEmit("Нет подключения к серверу MAX")
                    return@withLock
                }

                var res = if (finalChosenIds.isEmpty()) {
                    sendPollRetractRpc(chatId, messageId, targetPollId)
                } else {
                    sendRequest(
                        MaxOpcode.POLL_VOTE,
                        buildJsonObject {
                            put("messageId", JsonPrimitive(messageId))
                            put("chatId", JsonPrimitive(chatId))
                            if (targetPollId > 0L) put("pollId", JsonPrimitive(targetPollId))
                            put("answersIds", buildJsonArray { finalChosenIds.forEach { add(JsonPrimitive(it)) } })
                        }
                    )
                }

                // If re-voting fails because server still considers an earlier vote active, retract first and re-submit cleanly
                if (res.isFailure && finalChosenIds.isNotEmpty()) {
                    val errMsg = res.exceptionOrNull()?.message?.lowercase().orEmpty()
                    if (errMsg.contains("already") || errMsg.contains("voted") || errMsg.contains("retract") || errMsg.contains("exists")) {
                        sendPollRetractRpc(chatId, messageId, targetPollId)
                        res = sendRequest(
                            MaxOpcode.POLL_VOTE,
                            buildJsonObject {
                                put("messageId", JsonPrimitive(messageId))
                                put("chatId", JsonPrimitive(chatId))
                                if (targetPollId > 0L) put("pollId", JsonPrimitive(targetPollId))
                                put("answersIds", buildJsonArray { finalChosenIds.forEach { add(JsonPrimitive(it)) } })
                            }
                        )
                    }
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
                    _errors.tryEmit(err.message ?: "Не удалось проголосовать в опросе")
                }
            }
        }
    }

    /**
     * Retracts / cancels the user's vote on a poll reliably so the user can immediately re-vote.
     */
    fun cancelPollVote(chatId: Long, messageId: Long) {
        scope.launch {
            pollMutexFor(chatId, messageId).withLock {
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
                                        att.copy(options = clearedOpts, totalVoters = newTotal, isClosed = false)
                                    } else att
                                } else att
                            }
                        )
                    }
                }
                if (!hadAnyVote) return@withLock

                val map = _messagesByChat.value.toMutableMap()
                map[chatId] = updatedList
                _messagesByChat.value = map

                if (!waitUntilConnected(5_000L)) {
                    val rollback = _messagesByChat.value.toMutableMap()
                    rollback[chatId] = previousList
                    _messagesByChat.value = rollback
                    _errors.tryEmit("Нет подключения к серверу MAX")
                    return@withLock
                }
                val res = sendPollRetractRpc(chatId, messageId, targetPollId)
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
            // MAX protocol expects numeric Long messageId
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

    /**
     * Fetches the detailed list of users who reacted to a message via MAX opcode 181
     * (MSG_GET_DETAILED_REACTIONS), with user profile hydration.
     */
    suspend fun fetchMessageDetailedReactions(
        chatId: Long,
        messageId: Long
    ): List<MaxMessageReactionUser> {
        if (chatId == 0L || messageId <= 0L) return emptyList()
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_000L)) return emptyList()
        }
        val startGen = connectionGeneration
        var resp = sendRequest(
            MaxOpcode.MSG_GET_DETAILED_REACTIONS,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("messageId", JsonPrimitive(messageId))
                put("count", JsonPrimitive(100))
            }
        ).getOrNull()

        if (resp == null && isSocketOpen && connectionGeneration == startGen) {
            resp = sendRequest(
                MaxOpcode.MSG_GET_DETAILED_REACTIONS,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("msgId", JsonPrimitive(messageId))
                    put("count", JsonPrimitive(100))
                }
            ).getOrNull()
        }

        val entriesByKey = LinkedHashMap<String, MaxMessageReactionUser>()
        val missingUserIds = LinkedHashSet<Long>()

        fun ingestUsers(p: JsonObject?) {
            p?.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                }
            }
            p?.arr("users")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                }
            }
        }
        ingestUsers(resp)

        fun ingestReactionList(arr: JsonArray?) {
            arr?.forEach { el ->
                val obj = el.asObjOrNull() ?: return@forEach
                val contactObj = obj.obj("contact") ?: obj.obj("user")
                val parsedUser = contactObj?.let { MaxMappers.parseUser(it, usersById[it.longOrNull("id") ?: -1L]) }
                if (parsedUser != null) usersById[parsedUser.id] = parsedUser
                val uid = parsedUser?.id
                    ?: obj.longOrNull("userId")
                    ?: obj.longOrNull("contactId")
                    ?: obj.longOrNull("id")
                    ?: return@forEach
                if (uid <= 0L) return@forEach
                val emoji = obj.obj("reaction")?.str("id")
                    ?: obj.obj("reaction")?.str("emoji")
                    ?: obj.str("reaction")
                    ?: obj.str("emoji")
                    ?: obj.str("reactionId")
                    ?: ""
                if (emoji.isBlank()) return@forEach
                val u = parsedUser ?: usersById[uid]
                if (u == null) missingUserIds.add(uid)
                val key = "${uid}_$emoji"
                entriesByKey[key] = MaxMessageReactionUser(
                    userId = uid,
                    displayName = u?.fullName ?: "Пользователь #$uid",
                    avatarUrl = u?.avatarUrl,
                    emoji = emoji
                )
            }
        }

        if (resp != null) {
            listOfNotNull(
                resp.arr("reactions"),
                resp.arr("items"),
                resp.arr("usersReactions"),
                resp.obj("reactionInfo")?.arr("reactions"),
                resp.obj("reactionInfo")?.arr("detailedReactions")
            ).forEach { ingestReactionList(it) }
        }

        // Fallback: if 181 returned nothing but yourReaction is locally set, include self + peer for 1-to-1 chats
        if (entriesByKey.isEmpty()) {
            val msg = _messagesByChat.value[chatId]?.firstOrNull { it.id == messageId }
            val myUser = _currentUser.value
            val chat = _chats.value.firstOrNull { it.id == chatId }
            if (msg != null && msg.reactions.isNotEmpty()) {
                msg.reactions.forEach { r ->
                    if (r.isChosen && myUser != null) {
                        entriesByKey["${myUser.id}_${r.emoji}"] = MaxMessageReactionUser(
                            userId = myUser.id,
                            displayName = myUser.fullName,
                            avatarUrl = myUser.avatarUrl,
                            emoji = r.emoji
                        )
                    }
                    val otherCount = if (r.isChosen) r.count - 1 else r.count
                    if (otherCount > 0 && chat != null && chat.kind == MaxChatKind.DIALOG && chat.peerUserId != null && chat.peerUserId > 0L) {
                        val peer = usersById[chat.peerUserId]
                        entriesByKey["${chat.peerUserId}_${r.emoji}"] = MaxMessageReactionUser(
                            userId = chat.peerUserId,
                            displayName = peer?.fullName ?: chat.title,
                            avatarUrl = peer?.avatarUrl ?: chat.avatarUrl,
                            emoji = r.emoji
                        )
                    }
                }
            }
        }

        if (missingUserIds.isNotEmpty() && isSocketOpen && handshakeCompleted) {
            hydrateUsersByIds(missingUserIds.toList())
            for ((key, item) in entriesByKey.toMap()) {
                val hydrated = usersById[item.userId] ?: continue
                entriesByKey[key] = item.copy(
                    displayName = hydrated.fullName,
                    avatarUrl = hydrated.avatarUrl
                )
            }
        }

        return entriesByKey.values.toList()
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
            // Exact MAX forward payload:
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
        sendTypingAction(chatId, "TEXT")
    }

    fun sendTypingAction(chatId: Long, actionType: String) {
        if (privacyHideTyping) return
        val normalizedType = actionType.uppercase().ifBlank { "TEXT" }
        scope.launch {
            sendRequest(
                MaxOpcode.MSG_TYPING,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("type", JsonPrimitive(normalizedType))
                }
            )
        }
    }

    private suspend fun sendServerChatMarkRead(chatId: Long, readMarkMs: Long, lastId: Long): Boolean {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_500L)) return false
        }
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return false

        // Official MAX CHAT_MARK (opcode 50) expects:
        // { type: "READ_MESSAGE", chatId: Long, mark: Long, messageId: Long } (without setAsUnread).
        val variants = buildList {
            add(buildJsonObject {
                put("type", JsonPrimitive("READ_MESSAGE"))
                put("chatId", JsonPrimitive(chatId))
                put("mark", JsonPrimitive(readMarkMs))
                if (lastId > 0L) put("messageId", JsonPrimitive(lastId))
            })
            if (lastId > 0L) {
                add(buildJsonObject {
                    put("type", JsonPrimitive("READ_MESSAGE"))
                    put("chatId", JsonPrimitive(chatId))
                    put("mark", JsonPrimitive(readMarkMs))
                    put("messageId", JsonPrimitive(lastId.toString()))
                })
            }
            add(buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("mark", JsonPrimitive(readMarkMs))
                if (lastId > 0L) put("messageId", JsonPrimitive(lastId))
            })
        }

        var res: Result<JsonObject> = Result.failure(IllegalStateException("CHAT_MARK_READ failed"))
        for ((idx, payload) in variants.withIndex()) {
            if (idx > 0 && (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated)) break
            res = sendRequest(MaxOpcode.CHAT_MARK_READ, payload)
            if (res.isSuccess) break
        }

        var p = res.getOrNull() ?: return false
        var srvUnread = p.intOrNull("unread")
        // If server still reports unread > 0 (e.g. our mark was behind a newer server timestamp),
        // advance the read cursor to current server/epoch time once so the chat is fully read on server.
        if (srvUnread != null && srvUnread > 0 && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            val catchUpMark = maxOf(readMarkMs + 1000L, platformEpochMillis())
            val retryRes = sendRequest(
                MaxOpcode.CHAT_MARK_READ,
                buildJsonObject {
                    put("type", JsonPrimitive("READ_MESSAGE"))
                    put("chatId", JsonPrimitive(chatId))
                    put("mark", JsonPrimitive(catchUpMark))
                    if (lastId > 0L) put("messageId", JsonPrimitive(lastId))
                }
            )
            retryRes.getOrNull()?.let { p2 ->
                p = p2
                srvUnread = p2.intOrNull("unread")
            }
        }

        val srvMark = p.longOrNull("mark")?.let { if (it in 1L..9_999_999_999L) it * 1000L else it } ?: readMarkMs
        val bestServerMark = maxOf(readMarkMs, srvMark)
        val confirmedZero = srvUnread == null || srvUnread <= 0

        if (confirmedZero) {
            pendingServerReadMarks.remove(chatId)
            savePendingReadMarks()
            val curLocal = localReadMarkByChat[chatId] ?: 0L
            if (bestServerMark > curLocal) localReadMarkByChat[chatId] = bestServerMark
            _chats.value = _chats.value.map {
                if (it.id == chatId) it.copy(unreadCount = 0) else it
            }
            return true
        }
        if (srvUnread != null && srvUnread > 0) {
            _chats.value = _chats.value.map {
                if (it.id == chatId) {
                    it.copy(unreadCount = if (chatId == openChatId) 0 else srvUnread)
                } else it
            }
        }
        return false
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
        val lastServerMsg = messages
            .filter { it.id > 0L && !it.isDeletedByPeer }
            .maxWithOrNull(compareBy<MaxMessage>({ it.timestampMs.takeIf { ms -> ms > 0L } ?: (it.timestampSec * 1000L) }, { it.id }))
            ?: messages.filter { it.id > 0L }
                .maxWithOrNull(compareBy<MaxMessage>({ it.timestampMs.takeIf { ms -> ms > 0L } ?: (it.timestampSec * 1000L) }, { it.id }))
            ?: messages.lastOrNull()
        val lastId = maxOf(
            lastServerMsg?.id?.takeIf { it > 0L } ?: 0L,
            chatObj?.lastMessageId?.takeIf { it > 0L } ?: 0L
        )
        val chatLastMs = chatObj?.lastMessageTimestampMs?.takeIf { it > 0L }
            ?: chatObj?.lastMessageTimestampSec?.takeIf { it > 0L }?.let { it * 1000L }
            ?: 0L
        val lastMsgMs = lastServerMsg?.let { m ->
            m.timestampMs.takeIf { it > 0L } ?: (m.timestampSec * 1000L)
        } ?: 0L
        val readMarkMs = maxOf(lastMsgMs, chatLastMs).takeIf { it > 0L } ?: platformEpochMillis()

        val prevLocal = localReadMarkByChat[chatId] ?: 0L
        if (readMarkMs > prevLocal) localReadMarkByChat[chatId] = readMarkMs
        pendingServerReadMarks[chatId] = readMarkMs to lastId
        savePendingReadMarks()

        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(unreadCount = 0) else it
        }
        scope.launch {
            sendServerChatMarkRead(chatId, readMarkMs, lastId)
        }
    }

    fun markAllChatsRead(): Int {
        val unreadChats = _chats.value.filter { it.unreadCount > 0 }
        if (unreadChats.isEmpty()) return 0
        val nowMs = platformEpochMillis()
        val tasks = mutableListOf<Triple<Long, Long, Long>>()
        for (chat in unreadChats) {
            val msgs = _messagesByChat.value[chat.id].orEmpty()
            val lastServerMsg = msgs
                .filter { it.id > 0L && !it.isDeletedByPeer }
                .maxWithOrNull(compareBy<MaxMessage>({ it.timestampMs.takeIf { ms -> ms > 0L } ?: (it.timestampSec * 1000L) }, { it.id }))
                ?: msgs.lastOrNull()
            val lastId = maxOf(
                lastServerMsg?.id?.takeIf { it > 0L } ?: 0L,
                chat.lastMessageId.takeIf { it > 0L } ?: 0L
            )
            val chatLastMs = chat.lastMessageTimestampMs.takeIf { it > 0L }
                ?: chat.lastMessageTimestampSec.takeIf { it > 0L }?.let { it * 1000L }
                ?: 0L
            val lastMsgMs = lastServerMsg?.let { m ->
                m.timestampMs.takeIf { it > 0L } ?: (m.timestampSec * 1000L)
            } ?: 0L
            val readMarkMs = maxOf(lastMsgMs, chatLastMs).takeIf { it > 0L } ?: nowMs
            val prevLocal = localReadMarkByChat[chat.id] ?: 0L
            if (readMarkMs > prevLocal) localReadMarkByChat[chat.id] = readMarkMs
            if (!privacyGhostRead) {
                pendingServerReadMarks[chat.id] = readMarkMs to lastId
                tasks.add(Triple(chat.id, readMarkMs, lastId))
            }
        }
        _chats.value = _chats.value.map {
            if (it.unreadCount > 0) it.copy(unreadCount = 0) else it
        }
        if (!privacyGhostRead) {
            savePendingReadMarks()
            scope.launch {
                for ((cid, markMs, msgId) in tasks) {
                    if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                        if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 6_000L)) break
                    }
                    runCatching { sendServerChatMarkRead(cid, markMs, msgId) }
                    delay(45L)
                }
            }
        }
        return unreadChats.size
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
        val nextPinnedIds = serverPinnedOrderByChat.entries
            .sortedBy { it.value }
            .map { it.key }
            .toMutableList()
        if (pinned) {
            if (chatId !in nextPinnedIds) nextPinnedIds.add(chatId)
        } else {
            nextPinnedIds.remove(chatId)
        }
        serverPinnedOrderByChat.clear()
        nextPinnedIds.forEachIndexed { idx, id -> serverPinnedOrderByChat[id] = idx + 1 }
        localPinnedOverrideByChat[chatId] = pinned
        savePinnedChats()
        _chats.value = sortChats(_chats.value.map {
            if (it.id == chatId) it.copy(isPinned = pinned) else it
        })
        saveCachedSnapshot()
        scope.launch {
            val baseFolder = serverAllChatsFolderObj
            val folderUpdatePayload = buildJsonObject {
                put("id", JsonPrimitive("all.chat.folder"))
                baseFolder?.str("title")?.let { put("title", JsonPrimitive(it)) }
                baseFolder?.str("emoji")?.let { put("emoji", JsonPrimitive(it)) }
                baseFolder?.arr("include")?.let { put("include", it) }
                baseFolder?.arr("exclude")?.let { put("exclude", it) }
                baseFolder?.arr("filters")?.let { put("filters", it) }
                baseFolder?.arr("options")?.let { put("options", it) }
                put("favorites", buildJsonArray {
                    nextPinnedIds.forEach { add(JsonPrimitive(it)) }
                })
            }
            val folderRes = sendRequest(MaxOpcode.FOLDER_UPDATE, folderUpdatePayload)
            if (folderRes.isSuccess) {
                folderRes.getOrNull()?.let { resp ->
                    extractFoldersArrayFromContainer(resp)?.let { applyFoldersAndFavorites(it) }
                }
            } else {
                val favIndex = if (pinned) platformEpochMillis() else 0L
                val res = sendRequest(
                    MaxOpcode.CHAT_UPDATE,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("favoriteIndex", JsonPrimitive(favIndex))
                    }
                )
                if (res.isFailure) {
                    sendRequest(
                        MaxOpcode.CHAT_UPDATE,
                        buildJsonObject {
                            put("chatId", JsonPrimitive(chatId))
                            put("pinned", JsonPrimitive(pinned))
                        }
                    )
                }
            }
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
        localArchivedOverrideByChat[chatId] = archived
        saveArchivedChats()
        _chats.value = _chats.value.map {
            if (it.id == chatId) it.copy(isArchived = archived) else it
        }
        saveCachedSnapshot()
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("archived", JsonPrimitive(archived))
                    put("status", JsonPrimitive(if (archived) "ARCHIVED" else "ACTIVE"))
                }
            )
        }
    }

    fun deleteChat(chatId: Long) {
        scope.launch {
            sendRequest(
                MaxOpcode.CHAT_DELETE,
                buildJsonObject { put("chatId", JsonPrimitive(chatId)) }
            ).onSuccess {
                sessionOpenedChatIds.remove(chatId)
                _chats.value = _chats.value.filterNot { it.id == chatId }
            }
        }
    }

    fun createGroupOrChannel(title: String, isChannel: Boolean, memberIds: List<Long> = emptyList()) {
        scope.launch {
            val cleanTitle = title.trim()
            if (cleanTitle.isEmpty()) return@launch
            if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(4_500L)
            val validMembers = memberIds.filter { it > 0L }.distinct()
            val controlChatType = if (isChannel) "CHANNEL" else "CHAT"
            val cidBase = platformEpochMillis()
            val createPayloads = listOf(
                MaxOpcode.MSG_SEND to buildJsonObject {
                    put("message", buildJsonObject {
                        put("cid", JsonPrimitive(cidBase))
                        put("attaches", buildJsonArray {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("CONTROL"))
                                put("event", JsonPrimitive("new"))
                                put("chatType", JsonPrimitive(controlChatType))
                                put("title", JsonPrimitive(cleanTitle))
                                if (validMembers.isNotEmpty()) {
                                    put("userIds", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
                                }
                            })
                        })
                    })
                },
                MaxOpcode.MSG_SEND to buildJsonObject {
                    put("message", buildJsonObject {
                        put("cid", JsonPrimitive(cidBase + 1L))
                        put("attaches", buildJsonArray {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("CONTROL"))
                                put("event", JsonPrimitive("new"))
                                put("type", JsonPrimitive(controlChatType))
                                put("title", JsonPrimitive(cleanTitle))
                                if (validMembers.isNotEmpty()) {
                                    put("userIds", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
                                }
                            })
                        })
                    })
                },
                MaxOpcode.CHAT_CREATE to buildJsonObject {
                    put("title", JsonPrimitive(cleanTitle))
                    put("type", JsonPrimitive(controlChatType))
                    put("participants", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
                }
            )
            var res: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось создать чат"))
            for ((opcode, body) in createPayloads) {
                res = sendRequest(opcode, body)
                if (res.isSuccess) break
            }
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                val chatObj = p.obj("chat") ?: p.obj("message")?.obj("chat")
                chatObj?.let { cObj ->
                    MaxMappers.parseChat(cObj, myId, usersById)?.let { upsertChat(it) }
                }
            }.onFailure { _errors.tryEmit(it.message ?: "Не удалось создать чат") }
        }
    }

    suspend fun searchChatsAndUsers(query: String): List<MaxChat> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val myId = _currentUser.value?.id ?: 0L
        val extractedSlug = MaxMappers.extractExactLinkSlug(q)
        val cleanHandle = when {
            extractedSlug.isNotBlank() && (
                q.contains("max.ru/", ignoreCase = true) ||
                    q.contains("oneme.ru/", ignoreCase = true) ||
                    q.startsWith("@")
                ) -> extractedSlug
            else -> q
                .removePrefix("@")
                .substringBefore("?")
                .substringBefore("#")
                .trim('/')
                .trim()
        }
        val phoneDigits = q.filter { it.isDigit() }
        val looksLikePhoneQuery = phoneDigits.length >= 7 &&
            q.all { it.isDigit() || it == '+' || it == '-' || it == '(' || it == ')' || it == ' ' }

        val qLow = q.lowercase()
        val savedAliases = listOf("избранное", "избр", "изб", "saved", "saved messages", "заметки", "favorites", "сохраненные", "себе")
        val matchesSavedQuery = savedAliases.any { alias ->
            alias.startsWith(qLow) || qLow.startsWith(alias) || alias.contains(qLow)
        } || (_currentUser.value?.fullName?.contains(q, ignoreCase = true) == true && q.length >= 2)

        val savedCandidate: MaxChat? = if (matchesSavedQuery) {
            _chats.value.firstOrNull {
                it.kind == MaxChatKind.SAVED || it.id == 0L || (myId > 0L && it.peerUserId == myId)
            }?.copy(
                title = "Избранное",
                kind = MaxChatKind.SAVED
            ) ?: MaxChat(
                id = myId.takeIf { it > 0L } ?: 0L,
                title = "Избранное",
                kind = MaxChatKind.SAVED,
                peerUserId = myId.takeIf { it > 0L },
                lastMessagePreview = "Личные заметки и сохранённые сообщения"
            )
        } else {
            null
        }

        // 1. Always match local chats and known contacts immediately (case-insensitive + digit-normalized phones)
        val localChats = buildList {
            if (savedCandidate != null) add(savedCandidate)
            _chats.value.filter { chat ->
                if (savedCandidate != null && (chat.id == savedCandidate.id || chat.kind == MaxChatKind.SAVED)) return@filter false
                val chatSlug = MaxMappers.extractExactLinkSlug(chat.inviteLink)
                chat.title.contains(q, ignoreCase = true) ||
                    (cleanHandle.isNotBlank() && chat.title.contains(cleanHandle, ignoreCase = true)) ||
                    (cleanHandle.length >= 2 && chatSlug.isNotBlank() && chatSlug.contains(cleanHandle, ignoreCase = true)) ||
                    chat.peerUserId?.let { uid ->
                        val u = usersById[uid]
                        u != null && (
                            u.fullName.contains(q, ignoreCase = true) ||
                                (cleanHandle.isNotBlank() && u.username.contains(cleanHandle, ignoreCase = true)) ||
                                MaxMappers.phoneMatchesQuery(u.phone, q)
                            )
                    } == true
            }.forEach { add(it) }
        }
        val localChatPeerIds = localChats.mapNotNull { it.peerUserId }.toSet()
        val localUsers = usersById.values.filter { u ->
            u.id != myId &&
                u.id !in localChatPeerIds &&
                (
                    u.fullName.contains(q, ignoreCase = true) ||
                        (cleanHandle.isNotBlank() && u.username.contains(cleanHandle, ignoreCase = true)) ||
                        MaxMappers.phoneMatchesQuery(u.phone, q)
                    )
        }.map { u ->
            MaxChat(
                id = u.id,
                title = u.fullName,
                kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                avatarUrl = u.avatarUrl,
                peerUserId = u.id,
                isOnline = u.isOnline,
                isVerified = u.isVerified,
                webAppUrl = u.webAppUrl,
                lastMessagePreview = u.username.takeIf { it.isNotBlank() }?.let { "@$it" }
                    ?: u.phone.takeIf { it.isNotBlank() }
                    ?: if (u.isBot) "Бот MAX" else ""
            )
        }

        val remoteResults = mutableListOf<MaxChat>()
        val remoteMutex = Mutex()

        suspend fun addParsedUser(uObj: JsonObject, prioritizeTop: Boolean = false): Long? {
            val u = MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L]) ?: return null
            if (u.id > 0L && u.id != myId) {
                usersById[u.id] = u
                val card = MaxChat(
                    id = u.id,
                    title = u.fullName.ifBlank {
                        u.username.takeIf { it.isNotBlank() }?.let { "@$it" }
                            ?: u.phone.ifBlank { "Пользователь #${u.id}" }
                    },
                    kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                    avatarUrl = u.avatarUrl,
                    peerUserId = u.id,
                    isOnline = u.isOnline,
                    lastSeenSeconds = u.lastSeenSeconds,
                    isVerified = u.isVerified,
                    webAppUrl = u.webAppUrl,
                    lastMessagePreview = u.username.takeIf { it.isNotBlank() }?.let { "@$it" }
                        ?: u.phone.takeIf { it.isNotBlank() }
                        ?: if (u.isBot) "Бот MAX" else ""
                )
                remoteMutex.withLock {
                    if (prioritizeTop) remoteResults.add(0, card) else remoteResults.add(card)
                }
                return u.id
            }
            return null
        }

        suspend fun addParsedChat(cObj: JsonObject, prioritizeTop: Boolean = false) {
            recordChatParticipants(cObj)
            val parsedRaw = MaxMappers.parseChat(cObj, myId, usersById) ?: return
            val alreadySub = parsedRaw.id in subscribedServerChatIds ||
                _chats.value.any { it.id == parsedRaw.id && it.isSubscribed }
            val parsed = if (parsedRaw.kind == MaxChatKind.CHANNEL) {
                parsedRaw.copy(isSubscribed = alreadySub || parsedRaw.isAdmin)
            } else {
                parsedRaw
            }
            remoteMutex.withLock {
                if (prioritizeTop) remoteResults.add(0, parsed) else remoteResults.add(parsed)
            }
        }

        suspend fun parseRemoteSearchPayload(payload: JsonObject?, depth: Int = 0) {
            if (payload == null || depth > 3) return
            payload.obj("result")?.let { parseRemoteSearchPayload(it, depth + 1) }
            payload.obj("data")?.let { parseRemoteSearchPayload(it, depth + 1) }

            // Parse contacts / users / bots (both JsonArray and JsonObject map shapes!)
            val userArrays = listOfNotNull(
                payload.arr("contacts"),
                payload.arr("users"),
                payload.arr("globalContacts"),
                payload.arr("publicContacts"),
                payload.arr("bots")
            )
            userArrays.forEach { arr ->
                arr.forEach { el ->
                    el.asObjOrNull()?.let { uObj ->
                        val innerContact = uObj.obj("contact") ?: uObj.obj("user") ?: uObj.obj("bot") ?: uObj.obj("contactInfo")
                        addParsedUser(innerContact ?: uObj)
                    }
                }
            }
            listOfNotNull(
                payload.obj("contacts"),
                payload.obj("users"),
                payload.obj("bots")
            ).forEach { mapObj ->
                mapObj.values.forEach { el ->
                    el.asObjOrNull()?.let { uObj ->
                        val innerContact = uObj.obj("contact") ?: uObj.obj("user") ?: uObj.obj("bot") ?: uObj.obj("contactInfo")
                        addParsedUser(innerContact ?: uObj)
                    }
                }
            }

            // Parse chats / channels / groups / result / items
            val chatArrays = listOfNotNull(
                payload.arr("chats"),
                payload.arr("channels"),
                payload.arr("groups"),
                payload.arr("dialogs"),
                payload.arr("publicChats"),
                payload.arr("publicChannels"),
                payload.arr("globalChats"),
                payload.arr("result"),
                payload.arr("results"),
                payload.arr("items"),
                payload.arr("searchResults"),
                payload.arr("hits"),
                payload.arr("found")
            )
            chatArrays.forEach { arr ->
                arr.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val nestedChat = obj.obj("chat") ?: obj.obj("chatInfo") ?: obj.obj("channel") ?: obj.obj("group")
                    val nestedContact = obj.obj("contact") ?: obj.obj("user") ?: obj.obj("bot") ?: obj.obj("contactInfo") ?: obj.obj("botInfo")
                    if (nestedContact != null) {
                        addParsedUser(nestedContact)
                    }
                    if (nestedChat != null) {
                        addParsedChat(nestedChat)
                    } else if (nestedContact == null) {
                        // CRITICAL: Check flat User/Bot/Contact BEFORE MaxMappers.parseChat so bots & contacts
                        // with "type": "BOT"/"CONTACT" are never misrouted as empty chats and dropped!
                        if (MaxMappers.isSearchItemUserOrBot(obj)) {
                            addParsedUser(obj)
                        } else if (obj.str("type") != null || obj.str("title") != null || obj.obj("participants") != null) {
                            addParsedChat(obj)
                        } else if (obj.str("link") != null) {
                            addParsedUser(obj)
                        }
                    }
                }
            }
            listOfNotNull(
                payload.obj("chats"),
                payload.obj("channels")
            ).forEach { mapObj ->
                mapObj.values.forEach { el ->
                    el.asObjOrNull()?.let { cObj -> addParsedChat(cObj) }
                }
            }
            (payload.obj("contact") ?: payload.obj("user") ?: payload.obj("bot") ?: payload.obj("contactInfo") ?: payload.obj("botInfo"))?.let { uObj ->
                addParsedUser(uObj)
            }
            (payload.obj("chat") ?: payload.obj("channel") ?: payload.obj("group") ?: payload.obj("chatInfo"))?.let { cObj ->
                addParsedChat(cObj)
            }
        }

        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_000L)
        }

        val parsedTargetId = if (looksLikePhoneQuery) null else parseSearchUserId(q)
        val looksLikeAsciiHandle = !looksLikePhoneQuery &&
            cleanHandle.length >= 2 &&
            cleanHandle.all { (it.isLetterOrDigit() && it.code < 128) || it == '_' || it == '-' || it == '.' || it == '/' }
        val shouldLookupLink = !looksLikePhoneQuery && (
            q.startsWith("@") ||
                q.contains("max.ru/", ignoreCase = true) ||
                q.contains("oneme.ru/", ignoreCase = true) ||
                looksLikeAsciiHandle
            )

        // 2. Run lean, non-flooding PUBLIC_SEARCH (both "search" and "query" keys),
        //    ID lookup, Phone lookup, and focused LINK_INFO so MAX never rate-limits search.
        if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            val normalizedPhonePrimary = if (looksLikePhoneQuery) {
                MaxMappers.normalizePhoneLookupCandidates(q).firstOrNull() ?: q
            } else null
            val primaryTerm = normalizedPhonePrimary ?: cleanHandle.ifBlank { q }
            val startGen = connectionGeneration
            val searchCount = _pmsConfig.value.let { pms ->
                if (pms.searchLimitsResultsEnabled) pms.globalExpandedLimit.coerceIn(15, 30) else 25
            }

            coroutineScope {
                val publicJob = if (q.length >= 2) async {
                    // Wave 1: 2 clean unfiltered requests using both MAX parameter names ("search" and "query")
                    val firstWavePayloads = buildList {
                        add(buildJsonObject {
                            put("search", JsonPrimitive(primaryTerm))
                            put("count", JsonPrimitive(searchCount))
                        })
                        add(buildJsonObject {
                            put("query", JsonPrimitive(primaryTerm))
                            put("count", JsonPrimitive(searchCount))
                        })
                    }
                    val firstWave = firstWavePayloads.map { body ->
                        async {
                            withTimeoutOrNull(4_000L) {
                                runCatching { sendRequest(MaxOpcode.PUBLIC_SEARCH, body) }.getOrNull()
                            }?.getOrNull()
                        }
                    }.awaitAll()
                    firstWave.forEach { parseRemoteSearchPayload(it) }

                    // Wave 2: focused scope queries only if Wave 1 returned fewer than 5 results
                    if (remoteMutex.withLock { remoteResults.size } < 5 && isSocketOpen && connectionGeneration == startGen) {
                        val altPayloads = buildList {
                            add(buildJsonObject {
                                put("search", JsonPrimitive(primaryTerm))
                                put("count", JsonPrimitive(searchCount))
                                put("type", JsonPrimitive("ALL"))
                            })
                            add(buildJsonObject {
                                put("query", JsonPrimitive(primaryTerm))
                                put("count", JsonPrimitive(searchCount))
                                put("type", JsonPrimitive("CHANNELS"))
                            })
                            add(buildJsonObject {
                                put("query", JsonPrimitive(primaryTerm))
                                put("count", JsonPrimitive(searchCount))
                                put("type", JsonPrimitive("CONTACTS"))
                            })
                            if (!primaryTerm.equals(q, ignoreCase = true)) {
                                add(buildJsonObject {
                                    put("search", JsonPrimitive(q))
                                    put("count", JsonPrimitive(searchCount))
                                })
                            }
                        }
                        altPayloads.map { body ->
                            async {
                                withTimeoutOrNull(3_200L) {
                                    runCatching { sendRequest(MaxOpcode.PUBLIC_SEARCH, body) }.getOrNull()
                                }?.getOrNull()
                            }
                        }.awaitAll().forEach { parseRemoteSearchPayload(it) }
                    }
                } else null

                val idJob = if (parsedTargetId != null && parsedTargetId > 0L) async {
                    val byId = withTimeoutOrNull(3_000L) {
                        runCatching { findUserById(parsedTargetId) }.getOrNull()
                    }
                    if (byId != null && byId.id != myId) {
                        remoteMutex.withLock {
                            remoteResults.add(
                                0,
                                MaxChat(
                                    id = byId.id,
                                    title = byId.fullName,
                                    kind = if (byId.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                                    avatarUrl = byId.avatarUrl,
                                    peerUserId = byId.id,
                                    isOnline = byId.isOnline,
                                    lastSeenSeconds = byId.lastSeenSeconds,
                                    isVerified = byId.isVerified,
                                    webAppUrl = byId.webAppUrl,
                                    lastMessagePreview = "ID: ${byId.id}" + (byId.username.takeIf { it.isNotBlank() }?.let { " • @$it" } ?: "")
                                )
                            )
                        }
                    }
                } else null

                val phoneJob = if (phoneDigits.length >= 7) async {
                    val byPhone = withTimeoutOrNull(5_500L) {
                        runCatching { findUserByPhone(q) }.getOrNull()
                    }
                    if (byPhone != null && byPhone.id != myId) {
                        remoteMutex.withLock {
                            remoteResults.add(
                                0,
                                MaxChat(
                                    id = byPhone.id,
                                    title = byPhone.fullName.ifBlank { byPhone.phone.ifBlank { q } },
                                    kind = if (byPhone.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                                    avatarUrl = byPhone.avatarUrl,
                                    peerUserId = byPhone.id,
                                    isOnline = byPhone.isOnline,
                                    lastSeenSeconds = byPhone.lastSeenSeconds,
                                    isVerified = byPhone.isVerified,
                                    webAppUrl = byPhone.webAppUrl,
                                    lastMessagePreview = byPhone.phone.ifBlank { normalizedPhonePrimary ?: q }
                                )
                            )
                        }
                    }
                } else null

                val linkJob = if (shouldLookupLink && cleanHandle.isNotBlank()) async {
                    // Send at most 2 exact LINK_INFO candidates instead of flooding 7 parallel variants
                    val linkCandidates = buildList {
                        if (q.startsWith("http://", ignoreCase = true) || q.startsWith("https://", ignoreCase = true)) {
                            add(q)
                        } else {
                            add("https://max.ru/$cleanHandle")
                            add(cleanHandle)
                        }
                    }.distinct()
                    val linkResponses = linkCandidates.map { linkCandidate ->
                        async {
                            withTimeoutOrNull(3_000L) {
                                runCatching {
                                    sendRequest(
                                        MaxOpcode.LINK_INFO,
                                        buildJsonObject { put("link", JsonPrimitive(linkCandidate)) }
                                    )
                                }.getOrNull()?.getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()

                    for (linkBody in linkResponses) {
                        val beforeSize = remoteMutex.withLock { remoteResults.size }
                        parseRemoteSearchPayload(linkBody)
                        val afterSize = remoteMutex.withLock { remoteResults.size }
                        if (afterSize == beforeSize) {
                            val unwrapped = linkBody.obj("result") ?: linkBody.obj("data") ?: linkBody
                            val fallbackUid = unwrapped.longOrNull("botId")
                                ?: unwrapped.longOrNull("contactId")
                                ?: unwrapped.longOrNull("userId")
                                ?: 0L
                            if (fallbackUid > 0L && fallbackUid != myId) {
                                val u = withTimeoutOrNull(2_500L) { runCatching { findUserById(fallbackUid) }.getOrNull() }
                                if (u != null) {
                                    remoteMutex.withLock {
                                        remoteResults.add(
                                            MaxChat(
                                                id = u.id,
                                                title = u.fullName,
                                                kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                                                avatarUrl = u.avatarUrl,
                                                peerUserId = u.id,
                                                isOnline = u.isOnline,
                                                lastSeenSeconds = u.lastSeenSeconds,
                                                isVerified = u.isVerified,
                                                webAppUrl = u.webAppUrl,
                                                lastMessagePreview = u.username.takeIf { it.isNotBlank() }?.let { "@$it" }
                                                    ?: if (u.isBot) "Бот MAX" else ""
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else null

                publicJob?.await()
                idJob?.await()
                phoneJob?.await()
                linkJob?.await()
            }

            // Hydrate any placeholder titles on returned dialog/bot search hits
            val missingPeerIds = remoteMutex.withLock {
                remoteResults.mapNotNull { c ->
                    val pid = c.peerUserId
                    if (pid != null && pid > 0L && (usersById[pid] == null || c.title.isBlank() || c.title.startsWith("Чат #"))) pid else null
                }.distinct()
            }
            if (missingPeerIds.isNotEmpty()) {
                withTimeoutOrNull(2_500L) { runCatching { hydrateUsersByIds(missingPeerIds) } }
                remoteMutex.withLock {
                    for (i in remoteResults.indices) {
                        val c = remoteResults[i]
                        val u = c.peerUserId?.let { usersById[it] } ?: continue
                        if (c.title.isBlank() || c.title.startsWith("Чат #") || c.avatarUrl.isNullOrBlank()) {
                            remoteResults[i] = c.copy(
                                title = u.fullName.ifBlank { c.title },
                                avatarUrl = c.avatarUrl ?: u.avatarUrl,
                                isOnline = u.isOnline,
                                lastSeenSeconds = u.lastSeenSeconds,
                                isVerified = c.isVerified || u.isVerified,
                                webAppUrl = c.webAppUrl ?: u.webAppUrl
                            )
                        }
                    }
                }
            }
        }

        // Deduplicate: prefer existing local chat over synthetic user card for the same peerUserId
        val seenChatIds = HashSet<Long>()
        val seenPeerIds = HashSet<Long>()
        val merged = mutableListOf<MaxChat>()
        val orderedSource = if (looksLikePhoneQuery) {
            localChats + localUsers + remoteResults
        } else {
            localChats + localUsers + remoteResults
        }
        for (c in orderedSource) {
            if (c.peerUserId != null && c.peerUserId in seenPeerIds) continue
            if (!seenChatIds.add(c.id)) continue
            c.peerUserId?.let { seenPeerIds.add(it) }
            merged.add(c)
        }
        return merged
    }

    suspend fun openGlobalSearchChat(
        chatId: Long,
        title: String,
        kind: MaxChatKind,
        avatarUrl: String?,
        peerUserId: Long?,
        inviteLink: String = "",
        isVerified: Boolean = false
    ): Long? {
        return openGlobalSearchChat(
            MaxChat(
                id = chatId,
                title = title,
                kind = kind,
                avatarUrl = avatarUrl,
                peerUserId = peerUserId,
                inviteLink = inviteLink,
                isVerified = isVerified
            )
        )
    }

    suspend fun openSavedMessages(): Long {
        val myId = _currentUser.value?.id ?: 0L
        val existingSaved = _chats.value.firstOrNull {
            it.kind == MaxChatKind.SAVED || it.id == 0L || (myId > 0L && it.peerUserId == myId)
        }
        if (existingSaved != null) {
            sessionOpenedChatIds.add(existingSaved.id)
            return existingSaved.id
        }
        // On MAX/OneMe, Saved Messages ("Избранное") is chat ID 0L. Hydrate it via CHAT_INFO([0]) first.
        if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            val infoRes = runCatching {
                sendRequest(
                    MaxOpcode.CHAT_INFO,
                    buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(0L)) }) }
                ).getOrNull()
            }.getOrNull()
            val cObj = infoRes?.arr("chats")?.firstOrNull()?.asObjOrNull() ?: infoRes?.obj("chat")
            if (cObj != null) {
                val parsed = MaxMappers.parseChat(cObj, myId, usersById)?.copy(
                    title = "Избранное",
                    kind = MaxChatKind.SAVED,
                    isSubscribed = true
                )
                if (parsed != null) {
                    MaxMappers.extractPinnedMessagesFromChatObject(cObj, parsed.id, myId, usersById).forEach { pm ->
                        cachePinnedMessageForChat(parsed.id, pm)
                    }
                    if (parsed.pinnedMessageIds.isNotEmpty()) {
                        recordDiscoveredServerPinIds(parsed.id, parsed.pinnedMessageIds)
                    }
                    sessionOpenedChatIds.add(parsed.id)
                    upsertChat(parsed)
                    return parsed.id
                }
            }
            if (myId > 0L) {
                val opened = runCatching { openOrCreateDialog(myId) }.getOrNull()
                if (opened != null) {
                    sessionOpenedChatIds.add(opened)
                    return opened
                }
            }
        }
        val syntheticSaved = MaxChat(
            id = 0L,
            title = "Избранное",
            kind = MaxChatKind.SAVED,
            peerUserId = myId.takeIf { it > 0L },
            isSubscribed = true
        )
        upsertChat(syntheticSaved)
        sessionOpenedChatIds.add(0L)
        if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            scope.launch {
                runCatching { refreshChatHistory(0L) }
                runCatching { hydrateMissingPinnedMessages(0L) }
            }
        }
        return 0L
    }

    suspend fun openGlobalSearchChat(chat: MaxChat): Long? {
        val myId = _currentUser.value?.id ?: 0L
        if (chat.kind == MaxChatKind.SAVED || chat.id == 0L || (myId > 0L && chat.peerUserId == myId)) {
            return openSavedMessages()
        }

        val existing = _chats.value.firstOrNull {
            it.id == chat.id || (chat.peerUserId != null && chat.peerUserId > 0L && it.peerUserId == chat.peerUserId)
        }
        if (existing != null) {
            sessionOpenedChatIds.add(existing.id)
            return existing.id
        }

        val peerUid = chat.peerUserId
        if ((chat.kind == MaxChatKind.DIALOG || chat.kind == MaxChatKind.BOT) && peerUid != null && peerUid > 0L) {
            val opened = openOrCreateDialog(peerUid)
            if (opened != null && opened != 0L) {
                sessionOpenedChatIds.add(opened)
                return opened
            }
        }

        // Public channel or group from global search: upsert into local cache & fetch metadata/history
        if (chat.id != 0L) {
            sessionOpenedChatIds.add(chat.id)
            upsertChat(chat)
            if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                runCatching {
                    val infoRes = sendRequest(
                        MaxOpcode.CHAT_INFO,
                        buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chat.id)) }) }
                    ).getOrNull()
                    val curMyId = _currentUser.value?.id ?: 0L
                    infoRes?.arr("chats")?.firstOrNull()?.asObjOrNull()?.let { cObj ->
                        recordChatParticipants(cObj)
                        MaxMappers.parseChat(cObj, curMyId, usersById)?.let { upsertChat(it) }
                    }
                }
                scope.launch { refreshChatHistory(chat.id) }
            }
            return chat.id
        }
        return null
    }

    suspend fun searchMessagesGlobal(query: String): List<MaxMessage> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val myId = _currentUser.value?.id ?: 0L
        val deletedIds = com.flux.shared.badges.FluxBadgesService.deletedMessageIds()

        // 1. Local cached messages across all chats (including Saved Messages chatId=0L)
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

        // 2. Remote global message search via MSG_SEARCH (73) without chatId (try "query", fallback "search")
        val remote = mutableListOf<MaxMessage>()
        val pms = _pmsConfig.value
        val searchCount = if (pms.searchLimitsResultsEnabled) pms.globalExpandedLimit.coerceIn(15, 30) else 25
        fun parseMsgSearchPayload(p: JsonObject?) {
            if (p == null) return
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
                    val cid = obj.longOrNull("chatId") ?: msgObj.longOrNull("chatId") ?: return@forEach
                    MaxMappers.parseMessage(msgObj, cid, myId, usersById)?.let { m ->
                        if (m.id.toString() !in deletedIds && !m.text.startsWith(FLUX_CALL_SIGNAL_PREFIX)) {
                            remote.add(m)
                        }
                    }
                }
            }
        }

        val resQuery = runCatching {
            withTimeoutOrNull(4_000L) {
                sendRequest(
                    MaxOpcode.MSG_SEARCH,
                    buildJsonObject {
                        put("query", JsonPrimitive(q))
                        put("count", JsonPrimitive(searchCount))
                    }
                )
            }
        }.getOrNull()
        parseMsgSearchPayload(resQuery?.getOrNull())

        if (remote.isEmpty()) {
            val resSearch = runCatching {
                withTimeoutOrNull(3_500L) {
                    sendRequest(
                        MaxOpcode.MSG_SEARCH,
                        buildJsonObject {
                            put("search", JsonPrimitive(q))
                            put("count", JsonPrimitive(searchCount))
                        }
                    )
                }
            }.getOrNull()
            parseMsgSearchPayload(resSearch?.getOrNull())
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
            val allKnown = usersById.values.filter { it.id != myId && !it.isBlocked }
            val withContacts = allKnown.filter { it.isContact || (!it.isBot && it.phone.isNotBlank()) }
            _contacts.value = if (withContacts.isNotEmpty()) withContacts else allKnown
        }
    }

    private fun canonicalLast10Digits(raw: String): String {
        val d = raw.filter { it.isDigit() }
        return if (d.length >= 10) d.takeLast(10) else d
    }

    suspend fun syncPhoneBookContacts(phones: List<String>): Set<String> {
        if (phones.isEmpty()) return emptySet()
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_500L)
        }
        val myId = _currentUser.value?.id ?: 0L
        val normalizedPhones = phones
            .map { raw -> normalizePhoneLookupCandidates(raw).firstOrNull().orEmpty() }
            .filter { it.filter(Char::isDigit).length >= 10 }
            .distinct()
            .take(400)

        val matchedCanonicalPhones = LinkedHashSet<String>()
        val matchedTails = HashSet<String>()

        // 1. Immediately match any phone already known locally in usersById by 10-digit tail
        val knownUsersByTail = HashMap<String, MaxUser>()
        usersById.values.forEach { u ->
            if (u.id != myId && !u.isBlocked && u.phone.isNotBlank()) {
                val tail = canonicalLast10Digits(u.phone)
                if (tail.length >= 10) knownUsersByTail[tail] = u
            }
        }
        val phonesToLookup = mutableListOf<String>()
        for (canonical in normalizedPhones) {
            val tail = canonicalLast10Digits(canonical)
            val existing = knownUsersByTail[tail]
            if (existing != null) {
                usersById[existing.id] = existing.copy(isContact = true)
                matchedTails.add(tail)
                matchedCanonicalPhones.add(canonical)
                normalizePhoneLookupCandidates(existing.phone).forEach { matchedCanonicalPhones.add(it) }
            } else {
                phonesToLookup.add(canonical)
            }
        }

        // 2. Try batch CONTACT_INFO_BY_PHONE ("phones": [...]) in chunks of 25 before single-phone lookups
        val stillMissing = mutableListOf<String>()
        for (batch in phonesToLookup.chunked(25)) {
            if (!isSocketOpen || !handshakeCompleted) {
                stillMissing.addAll(batch)
                continue
            }
            val batchVariants = listOf(
                batch,
                batch.map { it.removePrefix("+") }
            )
            var parsedAnyFromBatch = false
            for (variantPhones in batchVariants) {
                val batchRes = withTimeoutOrNull(3_200L) {
                    runCatching {
                        sendRequest(
                            MaxOpcode.CONTACT_INFO_BY_PHONE,
                            buildJsonObject {
                                put("phones", buildJsonArray { variantPhones.forEach { add(JsonPrimitive(it)) } })
                            }
                        )
                    }.getOrNull()
                }?.getOrNull() ?: continue
                val usersFound = mutableListOf<MaxUser>()
                listOfNotNull(
                    batchRes.arr("contacts"),
                    batchRes.arr("users"),
                    batchRes.arr("found"),
                    batchRes.arr("result")
                ).forEach { arr ->
                    arr.forEach { el ->
                        el.asObjOrNull()?.let { obj ->
                            val uObj = obj.obj("contact") ?: obj.obj("user") ?: obj
                            MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersFound.add(it) }
                        }
                    }
                }
                listOfNotNull(
                    batchRes.obj("contacts"),
                    batchRes.obj("users"),
                    batchRes.obj("found")
                ).forEach { mapObj ->
                    mapObj.entries.forEach { (kPhone, el) ->
                        el.asObjOrNull()?.let { obj ->
                            val uObj = obj.obj("contact") ?: obj.obj("user") ?: obj
                            MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { u ->
                                val withPhone = if (u.phone.isBlank()) u.copy(phone = kPhone) else u
                                usersFound.add(withPhone)
                            }
                        }
                    }
                }
                if (usersFound.isNotEmpty()) {
                    parsedAnyFromBatch = true
                    usersFound.forEach { u ->
                        if (u.id != myId) {
                            usersById[u.id] = u.copy(isContact = true)
                            if (u.phone.isNotBlank()) {
                                matchedTails.add(canonicalLast10Digits(u.phone))
                                normalizePhoneLookupCandidates(u.phone).forEach { matchedCanonicalPhones.add(it) }
                            }
                        }
                    }
                    break
                }
            }
            for (p in batch) {
                val tail = canonicalLast10Digits(p)
                if (tail in matchedTails) {
                    matchedCanonicalPhones.add(p)
                } else if (!parsedAnyFromBatch) {
                    stillMissing.add(p)
                } else {
                    stillMissing.add(p)
                }
            }
        }

        // 3. Per-phone lookup for remaining numbers in gentle chunks of 4 to avoid server rate limits
        for (chunk in stillMissing.distinct().take(200).chunked(4)) {
            if (!isSocketOpen || !handshakeCompleted) break
            coroutineScope {
                chunk.map { canonical ->
                    async {
                        val found = withTimeoutOrNull(4_500L) {
                            runCatching { findUserByPhone(canonical) }.getOrNull()
                        }
                        if (found != null && found.id != myId) {
                            val marked = found.copy(isContact = true)
                            usersById[marked.id] = marked
                            matchedCanonicalPhones.add(canonical)
                            if (found.phone.isNotBlank()) {
                                normalizePhoneLookupCandidates(found.phone).forEach { matchedCanonicalPhones.add(it) }
                            }
                            runCatching {
                                sendRequest(
                                    MaxOpcode.CONTACT_UPDATE,
                                    buildJsonObject {
                                        put("contactId", JsonPrimitive(found.id))
                                        put("action", JsonPrimitive("ADD"))
                                        put("firstName", JsonPrimitive(found.firstName.ifBlank { "Пользователь MAX" }))
                                        if (found.lastName.isNotBlank()) put("lastName", JsonPrimitive(found.lastName))
                                    }
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            delay(40L)
        }
        val allKnown = usersById.values.filter { it.id != myId && !it.isBlocked }
        val withContacts = allKnown.filter { it.isContact || (!it.isBot && it.phone.isNotBlank()) }
        _contacts.value = if (withContacts.isNotEmpty()) withContacts else allKnown
        saveCachedSnapshot()
        return matchedCanonicalPhones
    }

    fun updateProfile(firstName: String, lastName: String, bio: String) {
        scope.launch {
            updateProfileFull(firstName, lastName, bio, username = null)
        }
    }

    private fun sanitizeMaxUsername(raw: String): String {
        var clean = raw.trim()
        clean = clean.removePrefix("https://").removePrefix("http://")
        clean = clean.removePrefix("max.ru/").removePrefix("web.max.ru/")
        clean = clean.removePrefix("@").trim()
        return clean.filter { it.isLetterOrDigit() || it == '_' }
    }

    suspend fun updateProfileFull(
        firstName: String,
        lastName: String,
        bio: String,
        username: String? = null
    ): String? {
        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        val cleanBio = bio.trim()
        val cleanUser = username?.let { sanitizeMaxUsername(it) }
        val res = sendRequest(
            MaxOpcode.PROFILE_UPDATE,
            buildJsonObject {
                put("firstName", JsonPrimitive(cleanFirst))
                put("lastName", JsonPrimitive(cleanLast))
                put("description", JsonPrimitive(cleanBio))
                if (cleanUser != null) {
                    put("link", JsonPrimitive(cleanUser))
                    if (cleanUser.isNotEmpty()) {
                        put("username", JsonPrimitive(cleanUser))
                    }
                }
            }
        )
        return res.fold(
            onSuccess = { payload ->
                val contactObj = payload.obj("profile")?.obj("contact")
                    ?: payload.obj("profile")
                    ?: payload.obj("contact")
                val parsed = contactObj?.let { MaxMappers.parseUser(it, _currentUser.value) }
                val updated = (parsed ?: _currentUser.value)?.copy(
                    firstName = cleanFirst.ifBlank { parsed?.firstName ?: _currentUser.value?.firstName.orEmpty() },
                    lastName = cleanLast,
                    bio = cleanBio,
                    username = cleanUser ?: parsed?.username ?: _currentUser.value?.username.orEmpty()
                )
                if (updated != null) {
                    usersById[updated.id] = updated
                    _currentUser.value = updated
                }
                saveCachedSnapshot()
                null
            },
            onFailure = { err ->
                val msg = err.message ?: "Не удалось обновить профиль"
                _errors.tryEmit(msg)
                msg
            }
        )
    }

    fun updateProfileFullAsync(
        firstName: String,
        lastName: String,
        bio: String,
        username: String?,
        completion: (String?) -> Unit
    ) {
        scope.launch { completion(updateProfileFull(firstName, lastName, bio, username)) }
    }

    fun updateProfileUsernameAsync(username: String, completion: (String?) -> Unit) {
        val me = _currentUser.value
        scope.launch {
            completion(
                updateProfileFull(
                    firstName = me?.firstName.orEmpty(),
                    lastName = me?.lastName.orEmpty(),
                    bio = me?.bio.orEmpty(),
                    username = username
                )
            )
        }
    }

    fun fetchFolders() {
        scope.launch {
            runCatching {
                sendRequest(
                    MaxOpcode.FOLDERS_GET,
                    buildJsonObject { put("folderSync", JsonPrimitive(0)) }
                ).onSuccess { p ->
                    extractFoldersArrayFromContainer(p)?.let { rawFolders ->
                        applyFoldersAndFavorites(rawFolders)
                        saveCachedSnapshot()
                    }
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

    fun fetchStories(force: Boolean = false) {
        restoreLocalStories()
        scope.launch {
            refreshStoriesFromServer(force = force)
        }
    }

    fun refreshStoriesAsync(onDone: (() -> Unit)? = null) {
        scope.launch {
            restoreLocalStories()
            refreshStoriesFromServer(force = true)
            onDone?.invoke()
        }
    }

    private suspend fun fetchStoriesForOwners(owners: List<Pair<Long, Int>>) {
        val uniqueOwners = owners
            .filter { it.first > 0L }
            .distinct()
            .take(20)
        if (uniqueOwners.isEmpty() || !isSocketOpen || !handshakeCompleted) return
        val harvestedAll = mutableListOf<MaxStory>()
        runCatching {
            val res = sendRequest(
                MaxOpcode.STORIES_GET_BY_OWNER,
                buildJsonObject {
                    put("owners", buildJsonArray {
                        uniqueOwners.forEach { (ownerId, ownerType) ->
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

    private suspend fun refreshStoriesFromServer(force: Boolean = false) {
        val nowMs = platformEpochMillis()
        if (storiesRefreshInFlight) return
        if (!force && lastStoriesRefreshMs > 0L && (nowMs - lastStoriesRefreshMs) < 90_000L) return
        if (force) {
            storiesFeedUnsupported = false
        }
        if (!isSocketOpen || !handshakeCompleted) {
            if (!force || !waitUntilConnected(4_500L)) return
        }
        if (!isSocketOpen || !handshakeCompleted) return

        storiesRefreshInFlight = true
        lastStoriesRefreshMs = nowMs
        try {
            val ownersToFetch = LinkedHashSet<Pair<Long, Int>>()
            val readProgressByOwner = LinkedHashMap<Long, Pair<Int, Int>>()

            // 1. Clean STORIES_LIST (opcode 208) request
            if (!storiesFeedUnsupported) {
                runCatching {
                    val feedRes = sendRequest(
                        MaxOpcode.STORIES_LIST,
                        buildJsonObject { put("count", JsonPrimitive(50)) }
                    )
                    feedRes.onSuccess { res ->
                        val previewArrays = listOfNotNull(
                            res.arr("storiesPreviews"),
                            res.arr("previews"),
                            res.arr("owners")
                        )
                        previewArrays.forEach { arr ->
                            arr.forEach { el ->
                                val prev = el.asObjOrNull() ?: return@forEach
                                val ownerObj = prev.obj("owner")
                                val ownerId = ownerObj?.longOrNull("ownerId")
                                    ?: ownerObj?.longOrNull("id")
                                    ?: prev.longOrNull("ownerId")
                                    ?: prev.longOrNull("userId")
                                    ?: 0L
                                val ownerType = ownerObj?.intOrNull("type") ?: prev.intOrNull("ownerType") ?: 0
                                val totalCount = prev.intOrNull("totalCount") ?: prev.intOrNull("count") ?: 1
                                val readCount = prev.intOrNull("readCount") ?: 0
                                if (ownerId > 0L && totalCount > 0) {
                                    ownersToFetch.add(ownerId to ownerType)
                                    readProgressByOwner[ownerId] = readCount to totalCount
                                }
                            }
                        }
                        val directStories = MaxMappers.extractStoriesFromContainer(res, usersById)
                        if (directStories.isNotEmpty()) {
                            mergeStories(directStories)
                            saveLocalStories(_stories.value)
                        }
                    }.onFailure { err ->
                        val msg = err.message.orEmpty().lowercase()
                        if (msg.contains("method.not.found") || msg.contains("feature.disabled")) {
                            storiesFeedUnsupported = true
                        }
                    }
                }
            }

            // 2. Include self + returned preview owners (or recent peers if feed returned no previews)
            val selfId = _currentUser.value?.id?.takeIf { it > 0L } ?: inferSelfUserIdFromLocalChats()
            if (selfId > 0L) ownersToFetch.add(selfId to 0)
            if (ownersToFetch.size <= 1) {
                _chats.value
                    .mapNotNull { it.peerUserId }
                    .filter { it > 0L }
                    .distinct()
                    .take(15)
                    .forEach { ownersToFetch.add(it to 0) }
            }

            // 3. Batched STORIES_GET_BY_OWNER (opcode 210) + fallback STORIES_LIST_BY_OWNER (opcode 209) for self
            val countBefore = _stories.value.size
            if (ownersToFetch.isNotEmpty() && isSocketOpen && handshakeCompleted) {
                fetchStoriesForOwners(ownersToFetch.toList())
            }
            if (_stories.value.size == countBefore && selfId > 0L && isSocketOpen && handshakeCompleted) {
                runCatching {
                    val selfRes = sendRequest(
                        MaxOpcode.STORIES_LIST_BY_OWNER,
                        buildJsonObject {
                            put("owner", buildJsonObject {
                                put("ownerId", JsonPrimitive(selfId))
                                put("type", JsonPrimitive(0))
                            })
                            put("count", JsonPrimitive(30))
                        }
                    ).getOrNull()
                    if (selfRes != null) {
                        val parsed = MaxMappers.extractStoriesFromContainer(selfRes, usersById)
                        if (parsed.isNotEmpty()) {
                            mergeStories(parsed)
                            saveLocalStories(_stories.value)
                        }
                    }
                }
            }

            if (readProgressByOwner.isNotEmpty()) {
                _stories.value = _stories.value.map { st ->
                    val prog = readProgressByOwner[st.authorId]
                    if (prog != null && prog.second > 0 && prog.first >= prog.second && !st.isViewed) {
                        st.copy(isViewed = true)
                    } else st
                }
                saveLocalStories(_stories.value)
            }
        } finally {
            storiesRefreshInFlight = false
        }
    }

    fun markStoryViewed(storyId: Long) {
        val target = _stories.value.firstOrNull { it.id == storyId }
        _stories.value = _stories.value.map {
            if (it.id == storyId) it.copy(isViewed = true) else it
        }
        saveLocalStories(_stories.value)
        // Anti Story View: never send STORIES_MARK (214) when Anti Story View or Ghost Read is enabled
        if (privacyAntiStoryView || privacyGhostRead) {
            return
        }
        if (storiesMarkUnsupported || storyId <= 0L || target == null || target.authorId <= 0L || !isSocketOpen || !handshakeCompleted) {
            return
        }
        scope.launch {
            val startGen = connectionGeneration
            val res = runCatching {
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
            }.getOrNull()
            if (connectionGeneration != startGen) {
                // Never allow STORIES_MARK to trigger socket disconnects while viewing stories
                storiesMarkUnsupported = true
            } else {
                val errMsg = res?.exceptionOrNull()?.message.orEmpty().lowercase()
                if (errMsg.contains("unsupported") || errMsg.contains("method.not.found") || errMsg.contains("proto.payload")) {
                    storiesMarkUnsupported = true
                }
            }
        }
    }

    fun deleteStory(storyId: Long) {
        if (storyId <= 0L) return
        ensureDeletedStoryIdsLoaded()
        // Strictly remove only from stories — never touch deleted-messages retention
        val target = _stories.value.firstOrNull { it.id == storyId }
        deletedStoryIds.add(storyId)
        saveDeletedStoryIds()
        _stories.value = _stories.value.filterNot { it.id == storyId }
        saveLocalStories(_stories.value)

        scope.launch {
            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 8_000L)
            }
            if (!isSocketOpen || !handshakeCompleted) return@launch

            val ownerId = target?.authorId?.takeIf { it > 0L }
                ?: _currentUser.value?.id?.takeIf { it > 0L }
                ?: inferSelfUserIdFromLocalChats()
            val ownerType = target?.ownerType ?: 0
            val ownerObj = if (ownerId > 0L) {
                buildJsonObject {
                    put("ownerId", JsonPrimitive(ownerId))
                    put("type", JsonPrimitive(ownerType))
                }
            } else null

            val deletePayloads = buildList<JsonObject> {
                if (ownerObj != null) {
                    add(buildJsonObject {
                        put("owner", ownerObj)
                        put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                    })
                    add(buildJsonObject {
                        put("owner", ownerObj)
                        put("storyId", JsonPrimitive(storyId))
                    })
                    add(buildJsonObject {
                        put("owner", ownerObj)
                        put("ids", buildJsonArray { add(JsonPrimitive(storyId)) })
                    })
                    add(buildJsonObject {
                        put("owner", ownerObj)
                        put("id", JsonPrimitive(storyId))
                    })
                }
                add(buildJsonObject {
                    put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                })
                add(buildJsonObject {
                    put("storyId", JsonPrimitive(storyId))
                })
            }

            var deletedOnServer = false
            var lastError: String? = null
            for (payload in deletePayloads) {
                val res = runCatching { sendRequest(MaxOpcode.STORIES_DELETE, payload) }.getOrNull()
                if (res != null && res.isSuccess) {
                    deletedOnServer = true
                    break
                }
                val errMsg = res?.exceptionOrNull()?.message.orEmpty()
                val lower = errMsg.lowercase()
                if (lower.contains("not.found") || lower.contains("already.deleted")) {
                    deletedOnServer = true
                    break
                }
                if (errMsg.isNotBlank()) lastError = errMsg
            }

            if (deletedOnServer) {
                // Keep locally removed and re-sync server state so other devices stay consistent
                _stories.value = _stories.value.filterNot { it.id == storyId }
                saveLocalStories(_stories.value)
            } else if (!lastError.isNullOrBlank()) {
                _errors.tryEmit("Не удалось удалить историю на сервере MAX: $lastError")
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
        durationSec: Int = 0,
        width: Int = 0,
        height: Int = 0,
        audienceSettings: Int = 1,
        lifetimeHours: Int = 24
    ): MaxStory? {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 12_000L)
        }
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            _errors.tryEmit("Нет подключения к серверу MAX для публикации истории")
            return null
        }
        val me = _currentUser.value
        val myOwnerId = (me?.id ?: 0L).takeIf { it > 0L } ?: inferSelfUserIdFromLocalChats()
        var uploadedUrl: String? = null
        var photoToken = ""
        var photoId = 0L
        var videoId = 0L
        var videoToken = ""
        var uploadErrorDetail: String? = null
        var lastUploadUrlDiag = ""
        var lastUploadRespKeys = ""

        data class StoryUploadPlan(
            val label: String,
            val initOpcode: Int,
            val initPayload: JsonObject
        )

        val uploadPlans = if (isVideo) {
            listOf(
                StoryUploadPlan(
                    "video_plain",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                    }
                ),
                StoryUploadPlan(
                    "video_stories",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("stories", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "video_story",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("story", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "video_type_story",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive("STORY"))
                    }
                ),
                StoryUploadPlan(
                    "video_type3",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive(3))
                    }
                ),
                StoryUploadPlan(
                    "video_type2",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive(2))
                    }
                ),
                StoryUploadPlan(
                    "video_uploadType_story",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("uploadType", JsonPrimitive("STORY"))
                    }
                ),
                StoryUploadPlan(
                    "video_plain",
                    MaxOpcode.VIDEO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                    }
                )
            )
        } else {
            listOf(
                StoryUploadPlan(
                    "photo_stories",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("stories", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "photo_story",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("story", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "photo_type_story",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive("STORY"))
                    }
                ),
                StoryUploadPlan(
                    "photo_type_stories",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive("STORIES"))
                    }
                ),
                StoryUploadPlan(
                    "photo_type3",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive(3))
                    }
                ),
                StoryUploadPlan(
                    "photo_type2",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("type", JsonPrimitive(2))
                    }
                ),
                StoryUploadPlan(
                    "photo_uploadType_story",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("uploadType", JsonPrimitive("STORY"))
                    }
                ),
                StoryUploadPlan(
                    "photo_isStory",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("isStory", JsonPrimitive(true))
                    }
                ),
                StoryUploadPlan(
                    "photo_plain",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                    }
                ),
                StoryUploadPlan(
                    "photo_profile",
                    MaxOpcode.PHOTO_UPLOAD,
                    buildJsonObject {
                        put("count", JsonPrimitive(1))
                        put("profile", JsonPrimitive(true))
                    }
                )
            )
        }

        val safeStoryFileName = if (isVideo) "story_video.mp4" else "story_photo.jpg"
        val safeStoryMime = if (isVideo) "video/mp4" else (mimeType.takeIf { it.startsWith("image/", ignoreCase = true) } ?: "image/jpeg")

        fun summarizeUploadUrl(rawUrl: String): String {
            val noScheme = rawUrl.substringAfter("://", rawUrl)
            val hostAndPath = noScheme.substringBefore("?")
            val query = noScheme.substringAfter("?", "")
            if (query.isBlank()) return hostAndPath
            val safeParams = query.split("&")
                .mapNotNull { part ->
                    val k = part.substringBefore("=").trim()
                    if (k.isBlank()) return@mapNotNull null
                    val v = part.substringAfter("=", "")
                    val lowK = k.lowercase()
                    val isSafeVal = v.length <= 16 &&
                        !lowK.contains("sig") &&
                        !lowK.contains("token") &&
                        !lowK.contains("auth") &&
                        !lowK.contains("key") &&
                        !lowK.contains("sec")
                    if (isSafeVal && v.isNotBlank()) "$k=$v" else k
                }
                .take(8)
                .joinToString(",")
            return "$hostAndPath[$safeParams]"
        }

        suspend fun ensureLiveSession(): Boolean {
            if (isSocketOpen && handshakeCompleted && sessionAuthenticated) return true
            if (started && !isSocketOpen && !isConnecting) {
                reconnectJob?.cancel()
                connectSocket()
            }
            return waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 12_000L)
        }

        val seenUploadFingerprints = HashSet<String>()

        suspend fun uploadWithPlan(plan: StoryUploadPlan): Boolean {
            if (!ensureLiveSession()) {
                uploadErrorDetail = "Нет подключения к серверу MAX"
                return false
            }
            photoToken = ""
            photoId = 0L
            videoId = 0L
            videoToken = ""
            lastUploadUrlDiag = ""
            lastUploadRespKeys = ""
            val initRes = sendRequest(plan.initOpcode, plan.initPayload)
            var initPayload = initRes.getOrElse { ex ->
                val pEx = ex as? MaxProtocolException
                uploadErrorDetail = if (pEx != null) {
                    "${pEx.errorCode}:${pEx.serverMessage.ifBlank { pEx.localizedText }}"
                } else {
                    ex.message ?: "Ошибка инициализации загрузки"
                }
                return false
            }
            var infoObj = initPayload.arr("info")?.firstOrNull()?.asObjOrNull()
                ?: initPayload.obj("info")
            var uploadUrl = initPayload.str("url")
                ?: infoObj?.str("url")
                ?: initPayload.str("uploadUrl")
                ?: infoObj?.str("uploadUrl")
            if (uploadUrl.isNullOrBlank()) {
                uploadErrorDetail = "Сервер MAX не вернул URL загрузки истории"
                return false
            }
            val urlFp = summarizeUploadUrl(uploadUrl)
            lastUploadUrlDiag = urlFp
            // Skip duplicate upload buckets whose upload URL shape is identical to an already-rejected bucket
            if (!seenUploadFingerprints.add(urlFp)) {
                uploadErrorDetail = "duplicate bucket ($urlFp)"
                return false
            }
            var uploadedBody = platformHttpUpload(
                uploadUrl = uploadUrl,
                fieldName = "file",
                fileName = safeStoryFileName,
                mimeType = safeStoryMime,
                bytes = bytes
            )
            // PMS `upload-retry-with-new-url`: retry once with a freshly issued upload URL
            if (uploadedBody == null && _pmsConfig.value.uploadRetryWithNewUrl && ensureLiveSession()) {
                val retryInit = sendRequest(plan.initOpcode, plan.initPayload).getOrNull()
                val retryInfo = retryInit?.arr("info")?.firstOrNull()?.asObjOrNull() ?: retryInit?.obj("info")
                val retryUrl = retryInit?.str("url") ?: retryInfo?.str("url")
                if (retryInit != null && !retryUrl.isNullOrBlank()) {
                    initPayload = retryInit
                    infoObj = retryInfo
                    uploadUrl = retryUrl
                    lastUploadUrlDiag = summarizeUploadUrl(retryUrl)
                    uploadedBody = platformHttpUpload(
                        uploadUrl = retryUrl,
                        fieldName = "file",
                        fileName = safeStoryFileName,
                        mimeType = safeStoryMime,
                        bytes = bytes
                    )
                }
            }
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
            lastUploadRespKeys = parsed?.keys?.joinToString(",").orEmpty()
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
                    ?: parsed?.str("token")
                    ?: parsed?.obj("videos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
                    ?: ""
                uploadedUrl = parsed?.str("mp4Url") ?: parsed?.str("url")
                return videoId > 0L || videoToken.isNotBlank()
            } else {
                val photosMap = parsed?.obj("photos")
                val firstPhotoEntry = photosMap?.entries?.firstOrNull()
                val photoEntry = firstPhotoEntry?.value?.asObjOrNull()
                if (photoEntry != null) {
                    lastUploadRespKeys = "${lastUploadRespKeys}(photoKeys=${photoEntry.keys.joinToString(",")})"
                }
                photoId = photoEntry?.longOrNull("photoId")
                    ?: photoEntry?.longOrNull("id")
                    ?: firstPhotoEntry?.key?.toLongOrNull()
                    ?: parsed?.longOrNull("photoId")
                    ?: parsed?.longOrNull("id")
                    ?: infoObj?.longOrNull("photoId")
                    ?: initPayload.longOrNull("photoId")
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

        val resolvedW = width.takeIf { it > 0 } ?: 1080
        val resolvedH = height.takeIf { it > 0 } ?: 1920

        fun buildAttachObj(
            useUnderscoreType: Boolean = true,
            useTypeKey: Boolean = false,
            numericType: Int? = null,
            useGenericTokenKey: Boolean = false,
            includePhotoId: Boolean = false,
            photoIdOnly: Boolean = false,
            includeVideoTokenKey: Boolean = false,
            includeVideoTypeZero: Boolean = true,
            includeVideoDuration: Boolean = true,
            includeDims: Boolean = false
        ): JsonObject = if (isVideo) {
            buildJsonObject {
                if (useUnderscoreType) put("_type", JsonPrimitive("VIDEO"))
                if (useTypeKey) put("type", JsonPrimitive("VIDEO"))
                if (numericType != null) put("type", JsonPrimitive(numericType))
                if (includeVideoTypeZero) put("videoType", JsonPrimitive(0))
                if (videoId > 0L) put("videoId", JsonPrimitive(videoId))
                if (videoToken.isNotBlank()) {
                    put("token", JsonPrimitive(videoToken))
                    if (includeVideoTokenKey) put("videoToken", JsonPrimitive(videoToken))
                }
                if (includeVideoDuration) {
                    val durMs = (durationSec.takeIf { it > 0 } ?: 5) * 1000L
                    put("duration", JsonPrimitive(durMs))
                }
                if (includeDims) {
                    put("width", JsonPrimitive(resolvedW))
                    put("height", JsonPrimitive(resolvedH))
                }
            }
        } else {
            buildJsonObject {
                if (useUnderscoreType) put("_type", JsonPrimitive("PHOTO"))
                if (useTypeKey) put("type", JsonPrimitive("PHOTO"))
                if (numericType != null) put("type", JsonPrimitive(numericType))
                if (!photoIdOnly && photoToken.isNotBlank()) {
                    if (useGenericTokenKey) {
                        put("token", JsonPrimitive(photoToken))
                    } else {
                        put("photoToken", JsonPrimitive(photoToken))
                    }
                }
                if (photoId > 0L && (photoIdOnly || includePhotoId || photoToken.isBlank())) {
                    put("photoId", JsonPrimitive(photoId))
                }
                if (includeDims) {
                    put("width", JsonPrimitive(resolvedW))
                    put("height", JsonPrimitive(resolvedH))
                }
            }
        }

        fun buildOwnerObj(idKey: String = "ownerId", stringType: Boolean = false): JsonObject = buildJsonObject {
            put(idKey, JsonPrimitive(myOwnerId))
            if (stringType) put("type", JsonPrimitive("USER")) else put("type", JsonPrimitive(0))
        }

        val validLifetimeHours = when (lifetimeHours) {
            6, 12, 24, 48 -> lifetimeHours
            else -> 24
        }
        val resolvedSettings = if (audienceSettings == 2) 2 else 1
        val storyTtlMsInt = validLifetimeHours * 3_600_000

        val cid = platformEpochMillis()
        val trimmedCaption = caption.trim()

        fun buildStoryPayloads(planOffset: Long): List<JsonObject> {
            val baseCid = cid + planOffset * 100L
            // Exact MAX STORIES_SEND (op=215) wire schema:
            // {"stories":[{"cid":7,"settings":1,"expiration":86400000,"media":{"_type":"PHOTO","photoToken":"..."}}]}
            // (and for video: {"_type":"VIDEO","videoId":...,"token":"..."})
            val attachMinimal = if (isVideo) {
                buildJsonObject {
                    put("_type", JsonPrimitive("VIDEO"))
                    if (videoId > 0L) put("videoId", JsonPrimitive(videoId))
                    if (videoToken.isNotBlank()) put("token", JsonPrimitive(videoToken))
                }
            } else {
                buildJsonObject {
                    put("_type", JsonPrimitive("PHOTO"))
                    if (photoToken.isNotBlank()) {
                        put("photoToken", JsonPrimitive(photoToken))
                    } else if (photoId > 0L) {
                        put("photoId", JsonPrimitive(photoId))
                    }
                }
            }
            val attachWithMeta = buildAttachObj(
                useUnderscoreType = true,
                includePhotoId = !isVideo && photoId > 0L,
                includeVideoTypeZero = isVideo,
                includeVideoDuration = isVideo,
                includeDims = isVideo
            )

            val rawList = buildList {
                // 1. Exact canonical MAX STORIES_SEND payload
                add(buildJsonObject {
                    put("stories", buildJsonArray {
                        add(buildJsonObject {
                            put("cid", JsonPrimitive(baseCid))
                            put("settings", JsonPrimitive(resolvedSettings))
                            put("expiration", JsonPrimitive(storyTtlMsInt))
                            put("media", attachMinimal)
                        })
                    })
                })
                // 2. Fallback with extended media metadata (videoType / duration / dims / photoId)
                add(buildJsonObject {
                    put("stories", buildJsonArray {
                        add(buildJsonObject {
                            put("cid", JsonPrimitive(baseCid + 1L))
                            put("settings", JsonPrimitive(resolvedSettings))
                            put("expiration", JsonPrimitive(storyTtlMsInt))
                            put("media", attachWithMeta)
                        })
                    })
                })
                // 3. Fallback using generic `token` key if photo server expects `token`
                if (!isVideo && photoToken.isNotBlank()) {
                    val attachGenericTok = buildAttachObj(
                        useUnderscoreType = true,
                        useGenericTokenKey = true
                    )
                    add(buildJsonObject {
                        put("stories", buildJsonArray {
                            add(buildJsonObject {
                                put("cid", JsonPrimitive(baseCid + 2L))
                                put("settings", JsonPrimitive(resolvedSettings))
                                put("expiration", JsonPrimitive(storyTtlMsInt))
                                put("media", attachGenericTok)
                            })
                        })
                    })
                }
            }
            val seen = LinkedHashSet<String>()
            return rawList.filter { seen.add(it.toString()) }
        }

        var postRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось опубликовать историю"))
        var anyMediaUploaded = false
        var lastRealProtocolError: Throwable? = null
        var firstNonProtoPayloadError: Throwable? = null
        val attemptDiagnostics = mutableListOf<String>()

        for ((planIdx, plan) in uploadPlans.withIndex()) {
            if (!ensureLiveSession()) {
                attemptDiagnostics.add("Plan #$planIdx (${plan.label}): session offline before upload")
                break
            }
            val planUploaded = runCatching { uploadWithPlan(plan) }.getOrDefault(false)
            if (!planUploaded) {
                attemptDiagnostics.add("Plan #$planIdx (${plan.label}) upload skipped/failed: ${uploadErrorDetail ?: "unknown"}")
                continue
            }
            anyMediaUploaded = true
            attemptDiagnostics.add(
                "Plan #$planIdx (${plan.label}) uploaded ok | url=$lastUploadUrlDiag | keys=$lastUploadRespKeys | photoId=$photoId, photoTokLen=${photoToken.length}, photoTok=${photoToken.take(12)}, videoId=$videoId, videoTokLen=${videoToken.length}"
            )

            // Give MAX CDN brief time to index/transcode the uploaded media before STORIES_SEND
            delay(if (isVideo) 1_200L else 350L)

            if (!ensureLiveSession()) {
                postRes = Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
                attemptDiagnostics.add("Plan #$planIdx (${plan.label}): session offline after upload")
                break
            }

            val storyPayloads = buildStoryPayloads(planIdx.toLong())
            var hardOffline = false
            var permBlocked = false
            var reconnectRecoveries = 0
            for ((idx, payload) in storyPayloads.withIndex()) {
                if (idx > 0) {
                    if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                        if (reconnectRecoveries < 2 && ensureLiveSession()) {
                            reconnectRecoveries++
                        } else {
                            hardOffline = true
                            break
                        }
                    }
                    delay(80L)
                }
                val attemptRes = sendRequestWithNotReadyRetry(
                    opcode = MaxOpcode.STORIES_SEND,
                    payload = payload,
                    maxAttempts = if (isVideo) 4 else 2,
                    retryDelayMs = if (isVideo) 800L else 400L
                )
                postRes = attemptRes
                if (attemptRes.isSuccess) break
                val ex = attemptRes.exceptionOrNull()
                val protoEx = ex as? MaxProtocolException
                val errCode = protoEx?.errorCode?.lowercase().orEmpty()
                val serverMsg = protoEx?.serverMessage.orEmpty()
                val errLow = "$errCode ${serverMsg.lowercase()} ${ex?.message.orEmpty().lowercase()}"
                val innerKeys = payload.arr("stories")?.firstOrNull()?.asObjOrNull()?.keys?.joinToString(",").orEmpty()
                val expDiag = payload["expiration"]?.toString()
                    ?: payload.arr("stories")?.firstOrNull()?.asObjOrNull()?.get("expiration")?.toString().orEmpty()
                attemptDiagnostics.add(
                    "Plan #$planIdx/${plan.label} V${idx + 1} (op=${MaxOpcode.STORIES_SEND}): code=${protoEx?.errorCode ?: "-"} | serverMsg=${serverMsg.ifBlank { ex?.message ?: "-" }} | exp=$expDiag | keys=${payload.keys.joinToString(",")} | storyKeys=$innerKeys"
                )
                if (ex is MaxProtocolException) {
                    lastRealProtocolError = ex
                    if (!errCode.contains("proto.payload") && firstNonProtoPayloadError == null) {
                        firstNonProtoPayloadError = ex
                    }
                }
                val isDisconnect = errLow.contains("переподключается") ||
                    errLow.contains("разорвано") ||
                    errLow.contains("нет подключения") ||
                    errLow.contains("не ответил вовремя")
                if (isDisconnect) {
                    if (reconnectRecoveries < 2 && ensureLiveSession()) {
                        reconnectRecoveries++
                        continue
                    }
                    hardOffline = true
                    break
                }
                if (errLow.contains("feature.disabled") || errLow.contains("forbidden") || errLow.contains("denied")) {
                    permBlocked = true
                    break
                }
                // If MAX specifically rejected the uploaded token (e.g. "Invalid photoToken" / "Invalid videoToken"),
                // move immediately to the NEXT upload plan so we try the next PHOTO_UPLOAD/VIDEO_UPLOAD bucket!
                val isTokenRejected = errLow.contains("invalid phototoken") ||
                    errLow.contains("invalid videotoken") ||
                    errLow.contains("invalid token")
                if (isTokenRejected && idx == 0) {
                    break
                }
            }
            if (postRes.isSuccess || hardOffline || permBlocked) break
        }

        // Secondary fallback: if MAX server provided a dedicated `stories-endpoint` HTTP URL in PMS, try publishing there
        val storiesHttpEndpoint = serverStoriesApiUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
        if (postRes.isFailure && anyMediaUploaded && !storiesHttpEndpoint.isNullOrBlank()) {
            val authTok = storage.getString(slotKey(KEY_AUTH_TOKEN))
            val tokenHeader = if (!authTok.isNullOrBlank()) mapOf("Authorization" to "Bearer $authTok") else emptyMap()
            val restBody = buildJsonObject {
                if (myOwnerId > 0L) put("owner", buildOwnerObj())
                put("media", buildAttachObj(useUnderscoreType = true))
                put("expiration", JsonPrimitive(storyTtlMsInt))
                if (trimmedCaption.isNotEmpty()) put("text", JsonPrimitive(trimmedCaption))
            }.toString()
            val restResp = runCatching {
                platformHttpPostJson(storiesHttpEndpoint, restBody, tokenHeader)
            }.getOrNull()
            attemptDiagnostics.add("REST $storiesHttpEndpoint -> ${restResp?.take(260) ?: "null"}")
            if (!restResp.isNullOrBlank() && restResp.trim().startsWith("{")) {
                val parsedRest = runCatching {
                    MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), restResp.trim())
                }.getOrNull()
                if (parsedRest != null && parsedRest.str("error").isNullOrBlank() && parsedRest.str("error_code").isNullOrBlank()) {
                    postRes = Result.success(parsedRest)
                }
            }
        }

        fun emitStoryFailureWithDiagnostic(shortError: String, rawDetail: String) {
            consecutiveStoryPublishFailures++
            _errors.tryEmit(shortError)
            if (consecutiveStoryPublishFailures >= 3) {
                val fullReport = buildString {
                    appendLine("Попытка #$consecutiveStoryPublishFailures публикации истории завершилась ошибкой MAX.")
                    appendLine()
                    appendLine("Полный ответ сервера:")
                    appendLine(rawDetail.ifBlank { shortError })
                    appendLine()
                    appendLine("Параметры: isVideo=$isVideo, size=${bytes.size} B, mime=$mimeType, ownerId=$myOwnerId, expMs=$storyTtlMsInt")
                    appendLine("Upload state: uploaded=$anyMediaUploaded, photoId=$photoId, photoTokLen=${photoToken.length}, photoToken=${photoToken.take(20)}, videoId=$videoId, videoTokLen=${videoToken.length}")
                    if (attemptDiagnostics.isNotEmpty()) {
                        appendLine()
                        appendLine("Журнал попыток (${attemptDiagnostics.size}):")
                        attemptDiagnostics.forEach { appendLine("• $it") }
                    }
                }
                _storyFullErrorDialog.tryEmit(fullReport)
            }
        }

        if (!anyMediaUploaded && photoToken.isBlank() && photoId <= 0L && videoToken.isBlank() && videoId <= 0L) {
            val shortErr = uploadErrorDetail ?: "Не удалось загрузить медиафайл истории на сервер MAX"
            emitStoryFailureWithDiagnostic(shortErr, uploadErrorDetail ?: shortErr)
            return null
        }

        val responsePayload = postRes.getOrElse { err ->
            val effectiveErr = firstNonProtoPayloadError
                ?: (if (err !is MaxProtocolException && lastRealProtocolError != null) lastRealProtocolError else err)
            val protoErr = effectiveErr as? MaxProtocolException
            val code = protoErr?.errorCode.orEmpty()
            val techMsg = protoErr?.serverMessage.orEmpty()
            val detail = listOf(code, techMsg, effectiveErr.message.orEmpty())
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(": ")
            val friendly = when {
                detail.contains("feature.disabled", ignoreCase = true) ||
                    detail.contains("forbidden", ignoreCase = true) ||
                    detail.contains("denied", ignoreCase = true) ->
                    "MAX временно ограничил публикацию историй для этого аккаунта ($code)"
                detail.contains("proto.payload", ignoreCase = true) ->
                    "Сервер MAX отклонил формат публикации истории ($detail)"
                else ->
                    "Не удалось опубликовать историю: ${detail.ifBlank { uploadErrorDetail ?: "сервер MAX отклонил запрос" }}"
            }
            emitStoryFailureWithDiagnostic(friendly, detail.ifBlank { friendly })
            return null
        }

        consecutiveStoryPublishFailures = 0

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
        postStoryBytesWithSizeAsync(
            isVideo = isVideo,
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            caption = caption,
            localPath = localPath,
            durationSec = durationSec,
            width = 0,
            height = 0,
            onComplete = onComplete
        )
    }

    fun postStoryBytesWithSizeAsync(
        isVideo: Boolean,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        caption: String,
        localPath: String?,
        durationSec: Int,
        width: Int,
        height: Int,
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
                    durationSec = durationSec,
                    width = width,
                    height = height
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
            val collectedAnimojiIds = LinkedHashSet<Long>()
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
                extractIdsAndInlineFromArray(resp.arr("animojis"), collectedAnimojiIds, pendingStickerIds, expectSets = false)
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
                    extractIdsAndInlineFromArray(assetsMap.arr("ANIMOJI"), collectedAnimojiIds, pendingStickerIds, expectSets = false)
                    extractIdsAndInlineFromArray(assetsMap.arr("RECENT"), collectedRecentIds, pendingStickerIds, expectSets = false)
                }
            }

            // 1. Fast parallel discovery of user's own sticker sets, favorites, recents & animoji sets
            // (Eliminates the old 50-page public catalog crawl and 12 sequential pagination loops!)
            val discoveryResponses = coroutineScope {
                val favUpdateJob = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_UPDATE,
                            buildJsonObject {
                                put("type", JsonPrimitive("FAVORITE_STICKER"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val stickerUpdateJob = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_UPDATE,
                            buildJsonObject {
                                put("type", JsonPrimitive("STICKER"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val syncAllJob = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_SYNC,
                            buildJsonObject {
                                put("sync", JsonPrimitive(0))
                                put("types", buildJsonArray {
                                    add(JsonPrimitive("STICKER_SET"))
                                    add(JsonPrimitive("FAVORITE_STICKER_SET"))
                                    add(JsonPrimitive("FAVORITE_STICKER"))
                                    add(JsonPrimitive("RECENT"))
                                })
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val getSetsJob = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_GET,
                            buildJsonObject {
                                put("type", JsonPrimitive("STICKER_SET"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val getFavJob = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_GET,
                            buildJsonObject {
                                put("type", JsonPrimitive("FAVORITE_STICKER"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val getRecentJob = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_GET,
                            buildJsonObject {
                                put("type", JsonPrimitive("RECENT"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                listOf(
                    "favUpdate" to favUpdateJob.await(),
                    "stickerUpdate" to stickerUpdateJob.await(),
                    "syncAll" to syncAllJob.await(),
                    "getSets" to getSetsJob.await(),
                    "getFav" to getFavJob.await(),
                    "getRecent" to getRecentJob.await()
                )
            }

            for ((tag, resp) in discoveryResponses) {
                if (resp == null) continue
                when (tag) {
                    "favUpdate" -> {
                        ingestAssetResponse(resp, collectedSetIds, expectSets = true)
                        resp.arr("sections")?.forEach { secEl ->
                            val sec = secEl.asObjOrNull() ?: return@forEach
                            extractIdsAndInlineFromArray(sec.arr("stickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                            extractIdsAndInlineFromArray(sec.arr("stickers"), collectedFavIds, pendingStickerIds, expectSets = false)
                        }
                    }
                    "stickerUpdate" -> {
                        ingestAssetResponse(resp, collectedSetIds, expectSets = true)
                        resp.arr("sections")?.forEach { secEl ->
                            val sec = secEl.asObjOrNull() ?: return@forEach
                            val secId = sec.str("id").orEmpty()
                            val secType = sec.str("type").orEmpty().uppercase()
                            // Skip public NEW_STICKER_SETS catalog section during personal sync so it stays instant
                            if (secId != "NEW_STICKER_SETS") {
                                extractIdsAndInlineFromArray(sec.arr("stickerSets"), collectedSetIds, pendingStickerIds, expectSets = true)
                                extractIdsAndInlineFromArray(sec.arr("stickers"), collectedFavIds, pendingStickerIds, expectSets = false)
                            }
                            if (secType == "RECENTS" || sec.arr("recentsList") != null) {
                                extractIdsAndInlineFromArray(sec.arr("recentsList"), collectedRecentIds, pendingStickerIds, expectSets = false)
                            }
                        }
                    }
                    "syncAll" -> {
                        ingestAssetResponse(resp, collectedSetIds, expectSets = true)
                        resp.arr("assets")?.forEach { el ->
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
                    "getSets" -> ingestAssetResponse(resp, collectedSetIds, expectSets = true)
                    "getFav" -> ingestAssetResponse(resp, collectedFavIds, expectSets = false)
                    "getRecent" -> ingestAssetResponse(resp, collectedRecentIds, expectSets = false)
                    "getAnimojiSets" -> ingestAssetResponse(resp, collectedAnimojiSetIds, expectSets = true)
                    "getAnimojis" -> ingestAssetResponse(resp, collectedAnimojiIds, expectSets = false)
                }
            }

            // 2. Also include sticker set IDs from the user's own recently sent stickers in synced chats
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

            fun buildCurrentStickerSetsSnapshot(): List<MaxStickerSet> {
                val out = mutableListOf<MaxStickerSet>()
                val favStickers = collectedFavIds.mapNotNull { resolvedStickers[it] }.distinctBy { it.id }
                if (favStickers.isNotEmpty()) {
                    out.add(MaxStickerSet(id = -1L, title = "Избранные", stickers = favStickers))
                }
                val recentStickers = collectedRecentIds.mapNotNull { resolvedStickers[it] }.distinctBy { it.id }
                if (recentStickers.isNotEmpty()) {
                    out.add(MaxStickerSet(id = -2L, title = "Недавние", stickers = recentStickers))
                }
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
                        out.add(
                            MaxStickerSet(
                                id = sid,
                                title = title,
                                stickers = stickers,
                                isAnimated = stickers.any { it.isAnimated },
                                isInstalled = true
                            )
                        )
                    }
                }
                return out
            }

            // 3. Parallel batched resolution of sticker sets (chunks of 40, up to 4 concurrent)
            suspend fun resolveSetIdsFast(ids: Collection<Long>, assetType: String) {
                val missing = ids.filter { !rawSetInfosById.containsKey(it) }
                if (missing.isEmpty()) return
                val batches = missing.chunked(40)
                for (wave in batches.chunked(4)) {
                    val responses = coroutineScope {
                        wave.map { chunk ->
                            async {
                                runCatching {
                                    sendRequest(
                                        MaxOpcode.ASSETS_GET_BY_IDS,
                                        buildJsonObject {
                                            put("type", JsonPrimitive(assetType))
                                            put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                                        }
                                    ).getOrNull()
                                }.getOrNull()
                            }
                        }.awaitAll()
                    }
                    for (detailsRes in responses) {
                        if (detailsRes == null) continue
                        listOfNotNull(
                            detailsRes.arr("stickerSets"),
                            detailsRes.arr("sets"),
                            detailsRes.arr("animojiSets"),
                            detailsRes.arr("assets"),
                            detailsRes.arr("items")
                        ).forEach { arr ->
                            arr.forEach { el ->
                                el.asObjOrNull()?.let { ingestInlineSet(it, pendingStickerIds) }
                            }
                        }
                        listOfNotNull(
                            detailsRes.obj("stickerSets"),
                            detailsRes.obj("sets"),
                            detailsRes.obj("assets")
                        ).forEach { objMap ->
                            objMap.values.forEach { el ->
                                el.asObjOrNull()?.let { ingestInlineSet(it, pendingStickerIds) }
                            }
                        }
                    }
                }
            }

            resolveSetIdsFast(collectedSetIds, "STICKER_SET")
            if (collectedAnimojiSetIds.isNotEmpty()) {
                resolveSetIdsFast(collectedAnimojiSetIds, "ANIMOJI_SET")
            }

            // Progressive emit: show already-inline sets immediately before fetching remaining individual stickers!
            val intermediate = buildCurrentStickerSetsSnapshot()
            if (intermediate.isNotEmpty()) {
                _stickerSets.value = intermediate
            }

            // 4. Parallel batched resolution of individual stickers (chunks of 60, up to 4 concurrent)
            suspend fun resolveStickersFast(ids: List<Long>, assetType: String) {
                if (ids.isEmpty()) return
                for (wave in ids.chunked(60).chunked(4)) {
                    val responses = coroutineScope {
                        wave.map { chunk ->
                            async {
                                runCatching {
                                    sendRequest(
                                        MaxOpcode.ASSETS_GET_BY_IDS,
                                        buildJsonObject {
                                            put("type", JsonPrimitive(assetType))
                                            put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                                        }
                                    ).getOrNull()
                                }.getOrNull()
                            }
                        }.awaitAll()
                    }
                    for (stRes in responses) {
                        if (stRes == null) continue
                        listOfNotNull(
                            stRes.arr("stickers"),
                            stRes.arr("animojis"),
                            stRes.arr("assets"),
                            stRes.arr("items")
                        ).forEach { stArr ->
                            stArr.forEach { el -> el.asObjOrNull()?.let { ingestInlineSticker(it) } }
                        }
                        listOfNotNull(
                            stRes.obj("stickers"),
                            stRes.obj("animojis"),
                            stRes.obj("assets")
                        ).forEach { stMap ->
                            stMap.values.forEach { el -> el.asObjOrNull()?.let { ingestInlineSticker(it) } }
                        }
                    }
                    // Progressive UI update after each wave so sets appear smoothly in <1s
                    val waveSnap = buildCurrentStickerSetsSnapshot()
                    if (waveSnap.isNotEmpty()) {
                        _stickerSets.value = waveSnap
                    }
                }
            }

            val unresolvedStickerIds = pendingStickerIds.filter { !resolvedStickers.containsKey(it) }
            if (unresolvedStickerIds.isNotEmpty()) {
                resolveStickersFast(unresolvedStickerIds, "STICKER")
            }

            resultSets.addAll(buildCurrentStickerSetsSnapshot())
        }

        if (resultSets.isNotEmpty()) {
            _stickerSets.value = resultSets
            saveCachedStickerSets(resultSets)
            lastStickerSyncMs = platformEpochMillis()
        }
        if (_animojiSets.value.isEmpty() || forceRefresh) {
            scope.launch { runCatching { fetchAnimojiCatalog(forceRefresh = forceRefresh) } }
        }
        return _stickerSets.value
        } finally {
            stickerFetchInFlight = false
        }
    }

    /**
     * Fetches the account's real MAX server animoji catalog via ASSETS_UPDATE (27),
     * ASSETS_GET (26), ASSETS_SYNC (27), and ASSETS_GET_BY_IDS (28) with type="ANIMOJI" / "ANIMOJI_SET".
     */
    suspend fun fetchAnimojiCatalog(forceRefresh: Boolean = false): List<MaxStickerSet> {
        val cached = _animojiSets.value
        val now = platformEpochMillis()
        if (!forceRefresh && cached.isNotEmpty() && cached.any { it.stickers.isNotEmpty() }) {
            if (!animojiFetchInFlight && (now - lastAnimojiSyncMs) > 30 * 60_000L && isSocketOpen && handshakeCompleted) {
                scope.launch { runCatching { fetchAnimojiCatalog(forceRefresh = true) } }
            }
            return cached
        }
        if (animojiFetchInFlight) return cached
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_500L)
        }
        if (!isSocketOpen || !handshakeCompleted) return _animojiSets.value
        animojiFetchInFlight = true
        try {
            val orderedAnimojiIds = LinkedHashSet<Long>()
            val collectedSetIds = LinkedHashSet<Long>()
            val resolvedAnimojis = LinkedHashMap<Long, MaxSticker>()
            val namedSets = LinkedHashMap<Long, Pair<String, MutableList<Long>>>()

            fun ingestAnimojiObj(obj: JsonObject) {
                val parsed = parseStickerObj(obj) ?: return
                val animated = parsed.copy(isAnimated = true)
                resolvedAnimojis[animated.id] = animated
                orderedAnimojiIds.add(animated.id)
            }

            fun ingestAnimojiSetObj(obj: JsonObject) {
                val sid = obj.longOrNull("id") ?: obj.longOrNull("setId") ?: return
                val title = obj.str("name") ?: obj.str("title") ?: "Анимированные эмодзи"
                val ids = mutableListOf<Long>()
                val arr = obj.arr("animojis")
                    ?: obj.arr("animojiIds")
                    ?: obj.arr("stickers")
                    ?: obj.arr("stickerIds")
                    ?: obj.arr("items")
                arr?.forEach { el ->
                    val prim = runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull()
                    if (prim != null && prim > 0L) {
                        orderedAnimojiIds.add(prim)
                        ids.add(prim)
                    } else {
                        el.asObjOrNull()?.let { itemObj ->
                            ingestAnimojiObj(itemObj)
                            val itemId = itemObj.longOrNull("id") ?: itemObj.longOrNull("animojiId") ?: itemObj.longOrNull("stickerId")
                            if (itemId != null && itemId > 0L) ids.add(itemId)
                        }
                    }
                }
                if (ids.isNotEmpty()) {
                    namedSets[sid] = title to ids
                }
            }

            fun ingestArray(arr: JsonArray?, expectSets: Boolean) {
                arr?.forEach { el ->
                    val prim = runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull()
                    if (prim != null && prim > 0L) {
                        if (expectSets) collectedSetIds.add(prim) else orderedAnimojiIds.add(prim)
                        return@forEach
                    }
                    val o = el.asObjOrNull() ?: return@forEach
                    val nestedAnimoji = o.obj("animoji") ?: o.obj("sticker")
                    if (nestedAnimoji != null) ingestAnimojiObj(nestedAnimoji)
                    val nestedSet = o.obj("animojiSet") ?: o.obj("set") ?: o.obj("stickerSet")
                    if (nestedSet != null) ingestAnimojiSetObj(nestedSet)
                    if (expectSets || o.arr("animojiIds") != null || o.arr("animojis") != null) {
                        ingestAnimojiSetObj(o)
                        (o.longOrNull("id") ?: o.longOrNull("setId"))?.takeIf { it > 0L }?.let { collectedSetIds.add(it) }
                    } else if (o.str("lottieUrl") != null || o.str("iconUrl") != null || o.str("lottiePlayUrl") != null || o.str("emoji") != null) {
                        ingestAnimojiObj(o)
                    } else {
                        val id = o.longOrNull("id") ?: o.longOrNull("animojiId") ?: o.longOrNull("stickerId")
                        if (id != null && id > 0L) orderedAnimojiIds.add(id)
                    }
                }
            }

            fun ingestResp(resp: JsonObject?, expectSets: Boolean) {
                if (resp == null) return
                ingestArray(resp.arr("animoji"), expectSets = false)
                ingestArray(resp.arr("animojis"), expectSets = false)
                ingestArray(resp.arr("animojiIds"), expectSets = false)
                ingestArray(resp.arr("animojiSets"), expectSets = true)
                ingestArray(resp.arr("animojiSetIds"), expectSets = true)
                ingestArray(resp.arr("assetsIds"), expectSets = expectSets)
                ingestArray(resp.arr("ids"), expectSets = expectSets)
                ingestArray(resp.arr("assets"), expectSets = expectSets)
                ingestArray(resp.arr("items"), expectSets = expectSets)
                ingestArray(resp.arr("stickers"), expectSets = false)
                resp.obj("animoji")?.values?.forEach { it.asObjOrNull()?.let(::ingestAnimojiObj) }
                resp.obj("animojis")?.values?.forEach { it.asObjOrNull()?.let(::ingestAnimojiObj) }
                resp.obj("assets")?.let { assetsMap ->
                    ingestArray(assetsMap.arr("ANIMOJI"), expectSets = false)
                    ingestArray(assetsMap.arr("ANIMOJI_SET"), expectSets = true)
                }
                resp.arr("sections")?.forEach { secEl ->
                    val sec = secEl.asObjOrNull() ?: return@forEach
                    ingestArray(sec.arr("animoji"), expectSets = false)
                    ingestArray(sec.arr("animojis"), expectSets = false)
                    ingestArray(sec.arr("animojiIds"), expectSets = false)
                    ingestArray(sec.arr("animojiSets"), expectSets = true)
                    ingestArray(sec.arr("animojiSetIds"), expectSets = true)
                    ingestArray(sec.arr("ids"), expectSets = expectSets)
                    ingestArray(sec.arr("assets"), expectSets = expectSets)
                    ingestArray(sec.arr("stickers"), expectSets = false)
                    sec.arr("recentsList")?.forEach { recEl ->
                        val recObj = recEl.asObjOrNull() ?: return@forEach
                        if (recObj.str("type")?.uppercase() == "ANIMOJI") {
                            val id = recObj.longOrNull("animojiId") ?: recObj.longOrNull("id")
                            if (id != null && id > 0L) orderedAnimojiIds.add(id)
                        }
                    }
                }
            }

            val discovery = coroutineScope {
                val updateAnimoji = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_UPDATE,
                            buildJsonObject {
                                put("type", JsonPrimitive("ANIMOJI"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val updateAnimojiSets = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_UPDATE,
                            buildJsonObject {
                                put("type", JsonPrimitive("ANIMOJI_SET"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val getAnimoji = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_GET,
                            buildJsonObject {
                                put("type", JsonPrimitive("ANIMOJI"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val getAnimojiSets = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_GET,
                            buildJsonObject {
                                put("type", JsonPrimitive("ANIMOJI_SET"))
                                put("sync", JsonPrimitive(0))
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                val syncAnimoji = async {
                    runCatching {
                        sendRequest(
                            MaxOpcode.ASSETS_SYNC,
                            buildJsonObject {
                                put("sync", JsonPrimitive(0))
                                put("types", buildJsonArray {
                                    add(JsonPrimitive("ANIMOJI"))
                                    add(JsonPrimitive("ANIMOJI_SET"))
                                })
                            }
                        ).getOrNull()
                    }.getOrNull()
                }
                listOf(
                    false to updateAnimoji.await(),
                    true to updateAnimojiSets.await(),
                    false to getAnimoji.await(),
                    true to getAnimojiSets.await(),
                    false to syncAnimoji.await()
                )
            }

            for ((expectSets, resp) in discovery) {
                ingestResp(resp, expectSets)
            }

            // Resolve any ANIMOJI_SET IDs first
            val missingSets = collectedSetIds.filter { !namedSets.containsKey(it) }
            if (missingSets.isNotEmpty()) {
                for (wave in missingSets.chunked(40).chunked(4)) {
                    val resps = coroutineScope {
                        wave.map { chunk ->
                            async {
                                runCatching {
                                    sendRequest(
                                        MaxOpcode.ASSETS_GET_BY_IDS,
                                        buildJsonObject {
                                            put("type", JsonPrimitive("ANIMOJI_SET"))
                                            put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                                        }
                                    ).getOrNull()
                                }.getOrNull()
                            }
                        }.awaitAll()
                    }
                    resps.forEach { ingestResp(it, expectSets = true) }
                }
            }

            // Resolve all unresolved ANIMOJI IDs in parallel waves of 60
            val missingIds = orderedAnimojiIds.filter { !resolvedAnimojis.containsKey(it) }
            if (missingIds.isNotEmpty()) {
                for (wave in missingIds.chunked(60).chunked(4)) {
                    val resps = coroutineScope {
                        wave.map { chunk ->
                            async {
                                runCatching {
                                    sendRequest(
                                        MaxOpcode.ASSETS_GET_BY_IDS,
                                        buildJsonObject {
                                            put("type", JsonPrimitive("ANIMOJI"))
                                            put("ids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                                        }
                                    ).getOrNull()
                                }.getOrNull()
                            }
                        }.awaitAll()
                    }
                    resps.forEach { ingestResp(it, expectSets = false) }
                }
            }

            val allOrdered = orderedAnimojiIds
                .mapNotNull { resolvedAnimojis[it] }
                .filter { it.emoji.isNotBlank() && (!it.lottieUrl.isNullOrBlank() || !it.iconUrl.isNullOrBlank() || !it.url.isNullOrBlank()) }
                .distinctBy { it.id }

            if (allOrdered.isNotEmpty()) {
                val builtSets = mutableListOf<MaxStickerSet>()
                builtSets.add(
                    MaxStickerSet(
                        id = -100L,
                        title = "Анимированные эмодзи",
                        stickers = allOrdered,
                        isAnimated = true,
                        isInstalled = true
                    )
                )
                for ((sid, info) in namedSets) {
                    val (title, ids) = info
                    val setItems = ids.mapNotNull { resolvedAnimojis[it] }.distinctBy { it.id }
                    if (setItems.isNotEmpty() && setItems.size < allOrdered.size) {
                        builtSets.add(
                            MaxStickerSet(
                                id = sid,
                                title = title,
                                stickers = setItems,
                                isAnimated = true,
                                isInstalled = true
                            )
                        )
                    }
                }
                _animojiSets.value = builtSets
                saveCachedAnimojiSets(builtSets)
                lastAnimojiSyncMs = platformEpochMillis()
            }
            return _animojiSets.value
        } finally {
            animojiFetchInFlight = false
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
        val normalizedSet = set.copy(
            isAnimated = set.isAnimated || set.stickers.any { it.isAnimated },
            isInstalled = true
        )
        val cur = _stickerSets.value.toMutableList()
        if (cur.none { it.id == normalizedSet.id }) {
            cur.add(normalizedSet)
            _stickerSets.value = cur
            saveCachedStickerSets(cur)
        }
        _catalogStickerSets.value = _catalogStickerSets.value.map {
            if (it.id == normalizedSet.id) it.copy(isInstalled = true) else it
        }
        return ok || cur.any { it.id == normalizedSet.id }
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
        _catalogStickerSets.value = _catalogStickerSets.value.map {
            if (it.id == setId) it.copy(isInstalled = false) else it
        }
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
        val channelChat = _chats.value.firstOrNull { it.id == channelChatId }
        var discussionChatId = postMsg?.commentChatId
            ?: channelChat?.linkedChatId

        // Discover linked discussion chat from MSG_GET on the post and fresh CHAT_INFO
        var discoveredThreadId: Long? = postMsg?.commentThreadId
        if (discussionChatId == null || discussionChatId == 0L || discoveredThreadId == null) {
            val fullMsgRes = runCatching {
                sendRequest(
                    MaxOpcode.MSG_GET,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(channelChatId))
                        put("messageIds", buildJsonArray { add(JsonPrimitive(postMessageId)) })
                    }
                ).getOrNull()
            }.getOrNull()
            val fullMsgObj = fullMsgRes?.arr("messages")?.firstOrNull()?.asObjOrNull()
            if (fullMsgObj != null) {
                val reparsedPost = MaxMappers.parseMessage(fullMsgObj, channelChatId, myId, usersById)
                if (discussionChatId == null || discussionChatId == 0L) {
                    val fromMsg = reparsedPost?.commentChatId
                        ?: fullMsgObj.longOrNull("linkedChatId")
                        ?: fullMsgObj.longOrNull("commentsChatId")
                        ?: fullMsgObj.longOrNull("commentChatId")
                        ?: fullMsgObj.longOrNull("discussionChatId")
                        ?: fullMsgObj.obj("link")?.longOrNull("chatId")?.takeIf { it != channelChatId }
                        ?: fullMsgObj.obj("thread")?.longOrNull("chatId")
                        ?: fullMsgObj.obj("comments")?.longOrNull("chatId")
                    if (fromMsg != null && fromMsg != 0L && fromMsg != channelChatId) {
                        discussionChatId = fromMsg
                    }
                }
                if (discoveredThreadId == null) {
                    discoveredThreadId = reparsedPost?.commentThreadId
                        ?: fullMsgObj.obj("thread")?.longOrNull("id")
                        ?: fullMsgObj.longOrNull("threadId")
                }
            }
        }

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
                val extraLinked = parsed?.linkedChatId
                    ?: cObj.longOrNull("linkedChatId")
                    ?: cObj.longOrNull("commentsChatId")
                    ?: cObj.longOrNull("commentChatId")
                    ?: cObj.longOrNull("discussionChatId")
                    ?: cObj.obj("linkedChat")?.longOrNull("id")
                    ?: cObj.obj("commentsChat")?.longOrNull("id")
                    ?: cObj.obj("discussion")?.longOrNull("chatId")
                    ?: cObj.obj("discussion")?.longOrNull("id")
                    ?: cObj.obj("options")?.longOrNull("linkedChatId")
                    ?: cObj.obj("options")?.longOrNull("commentsChatId")
                if (extraLinked != null && extraLinked != 0L && extraLinked != channelChatId) {
                    discussionChatId = extraLinked
                }
                if (parsed != null) {
                    val cur = _chats.value.toMutableList()
                    val idx = cur.indexOfFirst { it.id == parsed.id }
                    if (idx >= 0) {
                        cur[idx] = cur[idx].copy(
                            linkedChatId = discussionChatId ?: cur[idx].linkedChatId,
                            commentsEnabled = (discussionChatId != null) || parsed.commentsEnabled || cur[idx].commentsEnabled
                        )
                        _chats.value = cur
                    }
                }
            }
            // Fallback 1: check any GROUP chat that explicitly points to this channel as linkedChatId
            if (discussionChatId == null || discussionChatId == 0L) {
                val reverseLinked = _chats.value.firstOrNull { c ->
                    c.id != channelChatId && c.kind == MaxChatKind.GROUP && c.linkedChatId == channelChatId
                }?.id
                if (reverseLinked != null && reverseLinked != 0L) {
                    discussionChatId = reverseLinked
                }
            }
            // Fallback 2: check if any already-loaded group chat in _chats holds mirrored forwards from this channel
            if (discussionChatId == null || discussionChatId == 0L) {
                val matchedGroup = _messagesByChat.value.entries.firstOrNull { (cid, msgs) ->
                    cid != channelChatId && msgs.any { m ->
                        m.forwardedFromChatId == channelChatId || m.forwardedFromMessageId == postMessageId
                    }
                }?.key
                if (matchedGroup != null && matchedGroup != 0L) {
                    discussionChatId = matchedGroup
                }
            }
            // Fallback 3: match a GROUP chat whose title mirrors the channel title (e.g. "<Channel> — Чат / Комментарии")
            if (discussionChatId == null || discussionChatId == 0L) {
                val chTitle = channelChat?.title?.trim()?.lowercase().orEmpty()
                if (chTitle.length >= 3) {
                    val titleMatched = _chats.value.firstOrNull { c ->
                        c.id != channelChatId &&
                            c.kind == MaxChatKind.GROUP &&
                            c.title.trim().lowercase().let { gt ->
                                gt == chTitle ||
                                    gt.startsWith("$chTitle ") ||
                                    gt.startsWith("$chTitle —") ||
                                    gt.startsWith("$chTitle -") ||
                                    (gt.contains(chTitle) && (gt.contains("коммент") || gt.contains("чат") || gt.contains("обсужд")))
                            }
                    }?.id
                    if (titleMatched != null && titleMatched != 0L) {
                        discussionChatId = titleMatched
                    }
                }
            }
        }

        val threadId = discoveredThreadId ?: postMsg?.commentThreadId ?: postMessageId
        val targetChatId = discussionChatId ?: channelChatId
        val postPhotoUrl = postMsg?.attachments?.filterIsInstance<MaxAttachment.Photo>()?.firstOrNull()?.url

        val rawMessages = mutableListOf<MaxMessage>()
        suspend fun queryHistory(payload: JsonObject, chatIdForParse: Long = targetChatId): List<MaxMessage> {
            val res = sendRequest(MaxOpcode.CHAT_HISTORY, payload).getOrNull() ?: return emptyList()
            return res.arr("messages")?.mapNotNull { el ->
                el.asObjOrNull()?.let { MaxMappers.parseMessage(it, chatIdForParse, myId, usersById) }
            }.orEmpty()
        }

        val channelMessageIds = _messagesByChat.value[channelChatId].orEmpty().map { it.id }.toSet()

        // 0. Native MAX built-in channel comments (CHAT_SUBSCRIBE + CHAT_HISTORY with `postId` on the channel itself!)
        runCatching {
            sendRequest(
                MaxOpcode.CHAT_SUBSCRIBE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(channelChatId))
                    put("postId", JsonPrimitive(postMessageId))
                    put("subscribe", JsonPrimitive(true))
                }
            )
        }
        val nativePostForward = queryHistory(
            buildJsonObject {
                put("chatId", JsonPrimitive(channelChatId))
                put("postId", JsonPrimitive(postMessageId))
                put("from", JsonPrimitive(0L))
                put("forward", JsonPrimitive(60))
                put("backward", JsonPrimitive(0))
                put("getMessages", JsonPrimitive(true))
            },
            channelChatId
        ).filter { m -> !m.isSystem && m.id != postMessageId && m.id !in channelMessageIds }

        val nativePostBackward = if (nativePostForward.isEmpty()) {
            queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(channelChatId))
                    put("postId", JsonPrimitive(postMessageId))
                    put("from", JsonPrimitive(platformEpochMillis()))
                    put("forward", JsonPrimitive(0))
                    put("backward", JsonPrimitive(60))
                    put("getMessages", JsonPrimitive(true))
                },
                channelChatId
            ).filter { m -> !m.isSystem && m.id != postMessageId && m.id !in channelMessageIds }
        } else emptyList()

        val nativeInlineComments = (nativePostForward + nativePostBackward).distinctBy { it.id }
        if (nativeInlineComments.isNotEmpty()) {
            rawMessages.addAll(nativeInlineComments)
        }

        if (rawMessages.isEmpty() && discussionChatId != null && discussionChatId != 0L) {
            val postTextNorm = postMsg?.text?.trim()?.lowercase().orEmpty()
            val postTextPrefix = postTextNorm.take(40)
            fun matchesMirroredPost(m: MaxMessage): Boolean {
                if (m.forwardedFromMessageId == postMessageId) return true
                if (m.id == threadId || m.id == postMessageId || m.commentThreadId == threadId) return true
                if (postTextPrefix.length >= 4 && m.text.trim().lowercase().startsWith(postTextPrefix)) return true
                if (postPhotoUrl != null && m.attachments.filterIsInstance<MaxAttachment.Photo>().any { it.url == postPhotoUrl }) return true
                if (postMsg != null && m.forwardedFromChatId == channelChatId &&
                    kotlin.math.abs(m.timestampSec - postMsg.timestampSec) <= 300L
                ) return true
                // Media-only mirrored post in discussion chat right after channel post
                if (postMsg != null && postMsg.attachments.isNotEmpty() && m.attachments.isNotEmpty() &&
                    kotlin.math.abs(m.timestampSec - postMsg.timestampSec) <= 30L &&
                    m.replyTo == null
                ) return true
                return false
            }

            // Ensure subscribed to discussion group so MAX returns its messages reliably
            runCatching {
                sendRequest(
                    MaxOpcode.CHAT_SUBSCRIBE,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(discussionChatId))
                        put("subscribe", JsonPrimitive(true))
                    }
                )
            }

            // 1. Try MAX thread-aware CHAT_HISTORY first
            val byThread = queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(discussionChatId))
                    put("threadId", JsonPrimitive(threadId))
                    put("from", JsonPrimitive(platformEpochMillis()))
                    put("forward", JsonPrimitive(0))
                    put("backward", JsonPrimitive(60))
                    put("getMessages", JsonPrimitive(true))
                },
                discussionChatId
            )

            // 2. Also query around the post's timestamp so older posts' mirrored messages & replies are found!
            val postAnchorMs = postMsg?.timestampMs?.takeIf { it > 0L } ?: platformEpochMillis()
            val aroundPost = queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(discussionChatId))
                    put("from", JsonPrimitive(postAnchorMs))
                    put("forward", JsonPrimitive(60))
                    put("backward", JsonPrimitive(15))
                    put("getMessages", JsonPrimitive(true))
                },
                discussionChatId
            )

            // 3. Recent tail of discussion chat to capture newly posted comments
            val latestDiscussion = queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(discussionChatId))
                    put("from", JsonPrimitive(platformEpochMillis()))
                    put("forward", JsonPrimitive(0))
                    put("backward", JsonPrimitive(100))
                    put("getMessages", JsonPrimitive(true))
                },
                discussionChatId
            )

            val combined = (byThread + aroundPost + latestDiscussion)
                .distinctBy { it.id }
                .sortedBy { it.timestampMs }

            val matchedRoot = combined.firstOrNull { matchesMirroredPost(it) }
                ?: postMsg?.let { pm ->
                    combined
                        .filter { it.forwardedFromChatId == channelChatId && kotlin.math.abs(it.timestampSec - pm.timestampSec) <= 86_400L }
                        .minByOrNull { kotlin.math.abs(it.timestampSec - pm.timestampSec) }
                }
            val resolvedRootId = matchedRoot?.id ?: threadId
            if (matchedRoot != null) {
                discussionRootMsgIdByChannelPost[channelChatId to postMessageId] = matchedRoot.id
            }

            // Collect direct AND nested replies inside this post's comment thread
            val threadIds = HashSet<Long>().apply {
                add(resolvedRootId)
                add(threadId)
                add(postMessageId)
            }
            var expanded = true
            while (expanded) {
                expanded = false
                for (m in combined) {
                    val repId = m.replyTo?.messageId ?: 0L
                    val ctId = m.commentThreadId ?: 0L
                    if (m.id !in threadIds && ((repId != 0L && repId in threadIds) || (ctId != 0L && ctId in threadIds))) {
                        threadIds.add(m.id)
                        expanded = true
                    }
                }
            }

            val strictThreadReplies = combined.filter { m ->
                !m.isSystem && m.id != resolvedRootId && m.id != postMessageId && m.id in threadIds
            }
            val byThreadIds = byThread.map { it.id }.toSet()
            val latestIds = latestDiscussion.map { it.id }.toSet()
            val byThreadLooksServerFiltered = byThread.isNotEmpty() && byThreadIds != latestIds
            if (strictThreadReplies.isNotEmpty()) {
                rawMessages.addAll(strictThreadReplies)
            } else if (byThreadLooksServerFiltered) {
                rawMessages.addAll(byThread.filter { !it.isSystem && it.id != resolvedRootId && it.id != postMessageId })
            } else if (byThread.isNotEmpty()) {
                rawMessages.addAll(byThread.filter { !it.isSystem && it.id != resolvedRootId && it.id != postMessageId && it.replyTo != null })
            }
        } else if (rawMessages.isEmpty()) {
            // Fallback inline thread query via threadId
            val inlineThread = queryHistory(
                buildJsonObject {
                    put("chatId", JsonPrimitive(channelChatId))
                    put("threadId", JsonPrimitive(threadId))
                    put("from", JsonPrimitive(platformEpochMillis()))
                    put("forward", JsonPrimitive(0))
                    put("backward", JsonPrimitive(60))
                    put("getMessages", JsonPrimitive(true))
                },
                channelChatId
            ).filter { m ->
                !m.isSystem &&
                    m.id != postMessageId &&
                    m.id !in channelMessageIds &&
                    (m.replyTo?.messageId == postMessageId ||
                        m.replyTo?.messageId == threadId ||
                        m.commentThreadId == postMessageId ||
                        m.commentThreadId == threadId ||
                        m.commentChatId != null)
            }
            rawMessages.addAll(inlineThread)
        }

        val sortedRaw = rawMessages.distinctBy { it.id }.sortedBy { it.timestampMs }
        // Sync updated comment count onto the channel post bubble
        if (sortedRaw.isNotEmpty()) {
            val existingList = _messagesByChat.value[channelChatId].orEmpty()
            if (existingList.any { it.id == postMessageId && it.replyCount < sortedRaw.size }) {
                _messagesByChat.value = _messagesByChat.value + (
                    channelChatId to existingList.map { m ->
                        if (m.id == postMessageId) m.copy(replyCount = maxOf(m.replyCount, sortedRaw.size)) else m
                    }
                )
            }
        }
        // Hydrate any missing commenter profiles so commenter names & avatars render cleanly
        val unknownAuthors = sortedRaw
            .map { it.senderId }
            .filter { it > 0L && usersById[it] == null }
            .distinct()
        val finalComments = if (unknownAuthors.isNotEmpty()) {
            runCatching { hydrateUsersByIds(unknownAuthors) }
            sortedRaw.map { m ->
                val u = usersById[m.senderId]
                if (u != null) m.copy(senderName = u.fullName, senderAvatarUrl = u.avatarUrl ?: m.senderAvatarUrl) else m
            }
        } else {
            sortedRaw
        }
        val effectiveTarget = if (nativeInlineComments.isNotEmpty()) channelChatId else targetChatId
        return effectiveTarget to finalComments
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
        var resolvedTargetChatId = when {
            threadChatId != 0L && threadChatId != channelChatId -> threadChatId
            postMsg?.commentChatId != null && postMsg.commentChatId != 0L -> postMsg.commentChatId
            else -> _chats.value.firstOrNull { it.id == channelChatId }?.linkedChatId ?: 0L
        }

        // Native MAX built-in channel comment send via MSG_SEND with `postId` on the channel itself
        suspend fun tryNativePostComment(cidOffset: Long): Boolean {
            val messageObj = buildJsonObject {
                put("text", JsonPrimitive(trimmed))
                put("cid", JsonPrimitive(cid + cidOffset))
                put("elements", JsonArray(emptyList()))
                put("attaches", JsonArray(emptyList()))
            }
            val res = sendRequest(
                MaxOpcode.MSG_SEND,
                buildJsonObject {
                    put("chatId", JsonPrimitive(channelChatId))
                    put("postId", JsonPrimitive(postMessageId))
                    put("message", messageObj)
                    put("notify", JsonPrimitive(true))
                }
            )
            if (res.isSuccess) {
                val list = _messagesByChat.value[channelChatId].orEmpty()
                if (list.any { it.id == postMessageId }) {
                    _messagesByChat.value = _messagesByChat.value + (
                        channelChatId to list.map { m ->
                            if (m.id == postMessageId) m.copy(replyCount = m.replyCount + 1) else m
                        }
                    )
                }
            }
            return res.isSuccess
        }

        // If this channel uses built-in comments (no separate discussion chat), try native `postId` first!
        if (resolvedTargetChatId == 0L || resolvedTargetChatId == channelChatId) {
            if (tryNativePostComment(0L)) return true
        }

        // If discussion chat or mirrored post root ID is not known yet, fetch comments once to resolve both!
        if (resolvedTargetChatId == 0L || discussionRootMsgIdByChannelPost[channelChatId to postMessageId] == null) {
            val discovered = runCatching { fetchChannelPostComments(channelChatId, postMessageId) }.getOrNull()
            if (discovered != null && discovered.first != 0L && discovered.first != channelChatId) {
                resolvedTargetChatId = discovered.first
            }
        }
        if (resolvedTargetChatId == 0L) {
            resolvedTargetChatId = threadChatId.takeIf { it != 0L } ?: channelChatId
        }

        val cachedRootId = discussionRootMsgIdByChannelPost[channelChatId to postMessageId]
        val replyTargetId = cachedRootId ?: postMsg?.commentThreadId ?: postMessageId

        suspend fun trySendCommentOnce(includeThreadId: Boolean, includeReplyLink: Boolean, cidOffset: Long): Boolean {
            val messageObj = buildJsonObject {
                put("text", JsonPrimitive(trimmed))
                put("cid", JsonPrimitive(cid + cidOffset))
                put("elements", JsonArray(emptyList()))
                put("attaches", JsonArray(emptyList()))
                if (includeReplyLink && replyTargetId > 0L) {
                    put("link", buildJsonObject {
                        put("type", JsonPrimitive("REPLY"))
                        put("chatId", JsonPrimitive(resolvedTargetChatId))
                        put("messageId", JsonPrimitive(replyTargetId))
                    })
                }
            }
            val res = sendRequest(
                MaxOpcode.MSG_SEND,
                buildJsonObject {
                    put("chatId", JsonPrimitive(resolvedTargetChatId))
                    if (includeThreadId && replyTargetId > 0L) put("threadId", JsonPrimitive(replyTargetId))
                    put("message", messageObj)
                    put("notify", JsonPrimitive(true))
                }
            )
            if (res.isSuccess) {
                val list = _messagesByChat.value[channelChatId].orEmpty()
                if (list.any { it.id == postMessageId }) {
                    _messagesByChat.value = _messagesByChat.value + (
                        channelChatId to list.map { m ->
                            if (m.id == postMessageId) m.copy(replyCount = m.replyCount + 1) else m
                        }
                    )
                }
            }
            return res.isSuccess
        }

        if (trySendCommentOnce(includeThreadId = false, includeReplyLink = true, cidOffset = 1L)) return true
        if (trySendCommentOnce(includeThreadId = true, includeReplyLink = true, cidOffset = 2L)) return true

        // If the user hasn't joined the discussion group yet, join/subscribe and retry once
        if (resolvedTargetChatId != 0L && resolvedTargetChatId != channelChatId) {
            runCatching {
                sendRequest(
                    MaxOpcode.CHAT_JOIN,
                    buildJsonObject { put("chatId", JsonPrimitive(resolvedTargetChatId)) }
                )
            }
            runCatching {
                sendRequest(
                    MaxOpcode.CHAT_SUBSCRIBE,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(resolvedTargetChatId))
                        put("subscribe", JsonPrimitive(true))
                    }
                )
            }
            if (trySendCommentOnce(includeThreadId = false, includeReplyLink = true, cidOffset = 3L)) return true
            if (trySendCommentOnce(includeThreadId = true, includeReplyLink = true, cidOffset = 4L)) return true
            if (trySendCommentOnce(includeThreadId = false, includeReplyLink = false, cidOffset = 5L)) return true
        }

        return tryNativePostComment(6L)
    }

    private fun parseStickerObj(obj: JsonObject): MaxSticker? {
        val id = obj.longOrNull("id")
            ?: obj.longOrNull("animojiId")
            ?: obj.longOrNull("stickerId")
            ?: return null
        val lottieCandidate = obj.str("lottieUrl")?.takeIf { it.isNotBlank() }
            ?: obj.str("animationUrl")?.takeIf { it.isNotBlank() }
            ?: obj.str("tgsUrl")?.takeIf { it.isNotBlank() }
            ?: obj.str("animUrl")?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(obj.str("url"), obj.str("baseUrl")).firstOrNull { cand ->
                val low = cand.substringBefore("?").lowercase()
                low.endsWith(".json") || low.endsWith(".tgs") || low.endsWith(".lottie") || low.contains("lottie")
            }
        // Prefer animated webp/url/baseUrl over staticUrl/previewUrl so animated stickers play in pickers & catalogs
        val candidates = listOfNotNull(
            obj.str("webpUrl"),
            obj.str("url"),
            obj.str("baseUrl"),
            obj.str("mp4Url"),
            obj.str("webmUrl"),
            obj.str("videoUrl"),
            obj.str("imageUrl"),
            obj.str("staticUrl"),
            obj.str("previewUrl"),
            obj.str("thumbnailUrl"),
            obj.str("preview"),
            obj.str("thumbnail"),
            obj.str("iconUrl"),
            obj.obj("photo")?.str("baseUrl"),
            obj.obj("photo")?.str("url"),
            obj.obj("image")?.str("url"),
            obj.str("lottieUrl")
        ).filter { it.isNotBlank() }
        val nonLottieUrl = candidates.firstOrNull { cand ->
            val low = cand.substringBefore("?").lowercase()
            !low.endsWith(".json") && !low.endsWith(".tgs") && !low.endsWith(".lottie")
        }
        val url = nonLottieUrl ?: candidates.firstOrNull()
        val emoji = obj.str("emoji")
            ?: obj.arr("tags")?.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            ?: ""
        val iconUrl = obj.str("iconUrl")?.takeIf { it.isNotBlank() }
        val lottiePlayUrl = obj.str("lottiePlayUrl")?.takeIf { it.isNotBlank() }
            ?: obj.str("playUrl")?.takeIf { it.isNotBlank() }
        val isAnimated = !lottieCandidate.isNullOrBlank() ||
            !lottiePlayUrl.isNullOrBlank() ||
            !obj.str("mp4Url").isNullOrBlank() ||
            !obj.str("webmUrl").isNullOrBlank() ||
            (obj.boolOrNull("animated") == true) ||
            (obj.str("stickerType")?.uppercase() in setOf("LOTTIE", "TGS", "ANIMATED", "ANIMOJI", "VIDEO", "WEBP"))
        return MaxSticker(
            id = id,
            emoji = emoji,
            url = url,
            width = obj.intOrNull("width") ?: 512,
            height = obj.intOrNull("height") ?: 512,
            lottieUrl = lottieCandidate,
            isAnimated = isAnimated,
            iconUrl = iconUrl,
            lottiePlayUrl = lottiePlayUrl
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

    private var preferredBotCallbackVariantIdx: Int = -1

    fun sendBotCallback(chatId: Long, messageId: Long, callbackPayload: String) {
        sendBotCallbackWithIntent(chatId, messageId, callbackPayload, "DEFAULT", "")
    }

    fun sendBotCallbackWithIntent(
        chatId: Long,
        messageId: Long,
        callbackPayload: String,
        intent: String = "DEFAULT",
        callbackId: String = ""
    ) {
        scope.launch {
            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_000L)
            }
            val startGen = connectionGeneration
            val cbTs = platformEpochMillis()
            val normalizedIntent = intent.trim().uppercase().ifBlank { "DEFAULT" }
            val targetMsg = _messagesByChat.value[chatId]?.firstOrNull { it.id == messageId }
            val msgCallbackId = targetMsg?.inlineButtons
                ?.flatten()
                ?.firstOrNull { it.payload == callbackPayload && it.callbackId.isNotBlank() }
                ?.callbackId
                ?: targetMsg?.inlineButtons?.flatten()?.firstOrNull { it.callbackId.isNotBlank() }?.callbackId
                ?: ""
            val effectiveCallbackId = callbackId.trim()
                .ifBlank { msgCallbackId.trim() }
                .ifBlank { "$cbTs" }
            val effectiveCallbackIdLong = effectiveCallbackId.toLongOrNull()

            // Official MAX / OneMe MSG_SEND_CALLBACK (opcode 118) uses the server-assigned `callbackId`
            // from the INLINE_KEYBOARD attachment along with chatId, messageId, payload, timestamp, and type.
            val allVariants = buildList<JsonObject> {
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                    put("type", JsonPrimitive("CALLBACK"))
                })
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                    put("type", JsonPrimitive("CALLBACK"))
                    put("source", JsonPrimitive("INLINE_KEYBOARD"))
                })
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                })
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                    put("type", JsonPrimitive("CALLBACK"))
                    put("intent", JsonPrimitive(normalizedIntent))
                })
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                    put("type", JsonPrimitive("CALLBACK"))
                })
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                })
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId.toString()))
                    put("callbackId", JsonPrimitive(effectiveCallbackId))
                    put("payload", JsonPrimitive(callbackPayload))
                    put("timestamp", JsonPrimitive(cbTs))
                    put("intent", JsonPrimitive(normalizedIntent))
                })
                if (effectiveCallbackIdLong != null) {
                    add(buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(messageId.toString()))
                        put("callbackId", JsonPrimitive(effectiveCallbackIdLong))
                        put("payload", JsonPrimitive(callbackPayload))
                        put("timestamp", JsonPrimitive(cbTs))
                        put("type", JsonPrimitive("CALLBACK"))
                    })
                    add(buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(messageId))
                        put("callbackId", JsonPrimitive(effectiveCallbackIdLong))
                        put("payload", JsonPrimitive(callbackPayload))
                        put("timestamp", JsonPrimitive(cbTs))
                    })
                }
            }
            val orderedIndices = buildList {
                if (preferredBotCallbackVariantIdx in allVariants.indices) {
                    add(preferredBotCallbackVariantIdx)
                }
                for (i in allVariants.indices) {
                    if (i != preferredBotCallbackVariantIdx) add(i)
                }
            }

            var res: Result<JsonObject> = Result.failure(IllegalStateException("Бот не ответил на действие"))
            var lastProtoErr: MaxProtocolException? = null
            for ((step, idx) in orderedIndices.withIndex()) {
                if (step > 0 && (!isSocketOpen || connectionGeneration != startGen)) break
                res = sendRequest(MaxOpcode.BOT_CALLBACK, allVariants[idx])
                if (res.isSuccess) {
                    preferredBotCallbackVariantIdx = idx
                    break
                }
                val protoEx = res.exceptionOrNull() as? MaxProtocolException
                if (protoEx != null) {
                    lastProtoErr = protoEx
                    val codeLow = protoEx.errorCode.lowercase()
                    if (!codeLow.contains("proto.payload") && !codeLow.contains("invalid")) {
                        break
                    }
                }
            }
            res.onSuccess { p ->
                val alertText = p.str("text") ?: p.str("message") ?: p.str("notification") ?: p.str("toast")
                if (!alertText.isNullOrBlank()) {
                    _errors.tryEmit(alertText)
                }
                p.obj("message")?.let { msgObj ->
                    val myId = _currentUser.value?.id ?: 0L
                    MaxMappers.parseMessage(msgObj, chatId, myId, usersById)?.let { parsedMsg ->
                        val currentList = _messagesByChat.value[chatId].orEmpty()
                        if (currentList.any { it.id == parsedMsg.id }) {
                            val updatedList = currentList.map { if (it.id == parsedMsg.id) parsedMsg else it }
                            _messagesByChat.value = _messagesByChat.value + (chatId to updatedList)
                        }
                    }
                }
                refreshChatHistory(chatId)
            }.onFailure { err ->
                val protoEx = (err as? MaxProtocolException) ?: lastProtoErr
                val serverDetail = protoEx?.serverMessage?.trim().orEmpty()
                val baseMsg = err.message ?: "Бот не ответил на действие"
                val finalMsg = if (serverDetail.isNotBlank() && !baseMsg.contains(serverDetail, ignoreCase = true)) {
                    "$baseMsg ($serverDetail)"
                } else {
                    baseMsg
                }
                _errors.tryEmit(finalMsg)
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
        // CRITICAL: NEVER cache one-time signed `#WebAppData=...` fragments into usersById or _chats!
        // Re-sending or reopening an expired `#WebAppData=` token causes Digital ID («Техническая заминка»).
        val cleanBaseUrl = verifiedUrl.substringBefore("#").trim()
        if (cleanBaseUrl.isBlank() || isGenericMaxProfileUrl(cleanBaseUrl)) return
        if (botUserId > 0L) {
            val existing = usersById[botUserId]
            if (existing != null && existing.webAppUrl != cleanBaseUrl) {
                usersById[botUserId] = existing.copy(webAppUrl = cleanBaseUrl)
            }
        }
        var changed = false
        val updated = _chats.value.map { c ->
            // Only stamp verified Mini App URL onto BOT/DIALOG chats — never onto a CHANNEL or GROUP
            val isBotOrDialog = c.kind == MaxChatKind.BOT || c.kind == MaxChatKind.DIALOG
            if (isBotOrDialog && ((chatId != 0L && c.id == chatId) || (botUserId > 0L && c.peerUserId == botUserId))) {
                if (c.webAppUrl != cleanBaseUrl) {
                    changed = true
                    c.copy(webAppUrl = cleanBaseUrl)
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
            // 2. Ask MAX WEB_APP_INFO (opcode 160) with botId only (never passing a non-member chatId)
            val resp = sendRequest(
                MaxOpcode.WEB_APP_INFO,
                buildJsonObject {
                    put("botId", JsonPrimitive(botUserId))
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
        val trimmedRaw = rawUrl.trim()
        val safeDirectRaw = normalizeSafeWebAppUrl(trimmedRaw).takeUnless { isGenericMaxProfileUrl(it) }.orEmpty()
        // Strip any stale #WebAppData= fragment before passing as base URL to WEB_APP_INFO (160)
        val safeDirect = safeDirectRaw.substringBefore("#").trim()
        val extractedStartParam = startParam.ifBlank {
            (
                trimmedRaw.substringAfter("?", "").substringBefore("#").split("&") +
                    trimmedRaw.substringAfter("#", "").split("&")
                )
                .firstOrNull { p ->
                    p.startsWith("startapp=", ignoreCase = true) ||
                        p.startsWith("startApp=", ignoreCase = true) ||
                        p.startsWith("start_param=", ignoreCase = true) ||
                        p.startsWith("startParam=", ignoreCase = true) ||
                        p.startsWith("start=", ignoreCase = true) ||
                        p.startsWith("tgWebAppStartParam=", ignoreCase = true) ||
                        p.startsWith("webAppStartParam=", ignoreCase = true)
                }
                ?.substringAfter("=")
                .orEmpty()
        }
        fun attachStartParamToUrl(url: String): String {
            if (url.isBlank() || extractedStartParam.isBlank()) return url
            val beforeHash = url.substringBefore("#")
            val hashSuffix = if ('#' in url) "#${url.substringAfter("#")}" else ""
            val hasParamInQuery = beforeHash.contains("startapp=", ignoreCase = true) ||
                beforeHash.contains("start_param=", ignoreCase = true)
            if (hasParamInQuery) return url
            val sep = if ('?' in beforeHash) '&' else '?'
            return "${beforeHash}${sep}startapp=${percentEncodeUrl(extractedStartParam)}$hashSuffix"
        }
        val chatObj = _chats.value.firstOrNull { it.id == chatId }
        var targetBotId = if (botUserId > 0L) botUserId else (chatObj?.peerUserId ?: 0L)

        // When launched from a channel post button (chat.peerUserId == null) with a https://max.ru/<bot>?startapp=... URL,
        // resolve the bot's userId via local cache, LINK_INFO (89), or PUBLIC_SEARCH (60) so WEB_APP_INFO (160) can sign it.
        if (targetBotId <= 0L && trimmedRaw.isNotBlank() && isGenericMaxProfileUrl(trimmedRaw)) {
            val cleanedPath = trimmedRaw
                .substringAfter("://", trimmedRaw)
                .substringAfter("/", "")
                .substringBefore("?")
                .substringBefore("#")
                .trim('/')
            val slug = cleanedPath.substringBefore("/").removePrefix("@")
            if (slug.isNotBlank() && !slug.equals("app", ignoreCase = true)) {
                targetBotId = usersById.values.firstOrNull { u ->
                    u.username.equals(slug, ignoreCase = true)
                }?.id ?: _chats.value.firstOrNull { c ->
                    val peerU = c.peerUserId?.let { usersById[it]?.username }
                    peerU.equals(slug, ignoreCase = true) || c.inviteLink.contains(slug, ignoreCase = true)
                }?.peerUserId ?: 0L

                if (targetBotId <= 0L && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                    val slugUrls = listOf("https://max.ru/$slug", "https://max.ru/@$slug")
                    for (linkUrl in slugUrls) {
                        val linkRes = runCatching {
                            sendRequest(
                                MaxOpcode.LINK_INFO,
                                buildJsonObject { put("link", JsonPrimitive(linkUrl)) }
                            ).getOrNull()
                        }.getOrNull() ?: continue
                        val linkContact = linkRes.obj("contact") ?: linkRes.obj("user") ?: linkRes.obj("bot")
                        targetBotId = linkContact?.longOrNull("id")
                            ?: linkRes.longOrNull("botId")
                            ?: linkRes.longOrNull("contactId")
                            ?: linkRes.obj("chat")?.longOrNull("owner")
                            ?: linkRes.obj("chat")?.obj("participants")?.keys?.mapNotNull { it.toLongOrNull() }
                                ?.firstOrNull { it > 0L && it != _currentUser.value?.id }
                            ?: 0L
                        if (linkContact != null) {
                            MaxMappers.parseUser(linkContact)?.let { u ->
                                usersById[u.id] = u
                                if (targetBotId <= 0L) targetBotId = u.id
                            }
                        }
                        if (targetBotId > 0L) break
                    }
                }
                if (targetBotId <= 0L && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                    val found = runCatching { searchChatsAndUsers(slug).firstOrNull() }.getOrNull()
                    targetBotId = found?.peerUserId?.takeIf { it > 0L }
                        ?: found?.id?.takeIf { it > 0L && (found.kind == MaxChatKind.BOT || found.kind == MaxChatKind.DIALOG) }
                        ?: 0L
                }
            }
        }

        // 1. Ask MAX server for a signed Mini App launch URL (#WebAppData=...) via WEB_APP_INFO (opcode 160)
        if (targetBotId > 0L || safeDirect.isNotBlank()) {
            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 5_000L)
            }
        }
        if ((targetBotId > 0L || safeDirect.isNotBlank()) && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            // CRITICAL: NEVER pass a CHANNEL or GROUP chatId to WEB_APP_INFO — MAX rejects it with
            // "Bot is not active chat member". Always request with botId only first!
            val isDirectBotDialog = targetBotId > 0L && chatObj != null &&
                (chatObj.kind == MaxChatKind.BOT || chatObj.kind == MaxChatKind.DIALOG) &&
                chatObj.peerUserId == targetBotId
            val sessionDeviceId = deviceId()
            val spoofedVer = currentSpoofedAppVersion().ifBlank { "26.37.1" }
            val requestVariants = buildList {
                if (targetBotId > 0L) {
                    add(buildJsonObject {
                        put("botId", JsonPrimitive(targetBotId))
                        if (extractedStartParam.isNotBlank()) put("startParam", JsonPrimitive(extractedStartParam))
                    })
                    add(buildJsonObject {
                        put("botId", JsonPrimitive(targetBotId))
                        if (extractedStartParam.isNotBlank()) put("startParam", JsonPrimitive(extractedStartParam))
                        if (safeDirect.isNotBlank()) put("url", JsonPrimitive(safeDirect))
                        put("platform", JsonPrimitive(platform))
                    })
                    add(buildJsonObject {
                        put("botId", JsonPrimitive(targetBotId))
                        if (extractedStartParam.isNotBlank()) put("startParam", JsonPrimitive(extractedStartParam))
                        if (safeDirect.isNotBlank()) put("url", JsonPrimitive(safeDirect))
                        put("platform", JsonPrimitive(platform))
                        put("deviceId", JsonPrimitive(sessionDeviceId))
                    })
                    if (isDirectBotDialog && chatId != 0L) {
                        add(buildJsonObject {
                            put("botId", JsonPrimitive(targetBotId))
                            put("chatId", JsonPrimitive(chatId))
                            if (extractedStartParam.isNotBlank()) put("startParam", JsonPrimitive(extractedStartParam))
                            if (safeDirect.isNotBlank()) put("url", JsonPrimitive(safeDirect))
                            put("platform", JsonPrimitive(platform))
                            put("deviceId", JsonPrimitive(sessionDeviceId))
                        })
                    }
                } else if (safeDirect.isNotBlank()) {
                    add(buildJsonObject {
                        put("url", JsonPrimitive(safeDirect))
                        put("platform", JsonPrimitive(platform))
                        if (extractedStartParam.isNotBlank()) put("startParam", JsonPrimitive(extractedStartParam))
                    })
                    add(buildJsonObject {
                        put("url", JsonPrimitive(safeDirect))
                        if (extractedStartParam.isNotBlank()) put("startParam", JsonPrimitive(extractedStartParam))
                    })
                    if (safeDirect.contains("digital-id", ignoreCase = true)) {
                        add(buildJsonObject {
                            put("webAppName", JsonPrimitive("digital-id"))
                            put("platform", JsonPrimitive(platform))
                        })
                    }
                }
            }
            for (req in requestVariants) {
                val resp = sendRequest(MaxOpcode.WEB_APP_INFO, req).getOrNull() ?: continue
                val webAppObj = resp.obj("webApp") ?: resp.obj("info")
                val signedUrl = resp.str("url")
                    ?: resp.str("webAppUrl")
                    ?: resp.str("appUrl")
                    ?: resp.str("link")
                    ?: webAppObj?.str("url")
                    ?: webAppObj?.str("webAppUrl")
                val safeSigned = normalizeSafeWebAppUrl(signedUrl.orEmpty())
                val initDataFromResp = resp.str("initData")
                    ?: resp.str("webAppData")
                    ?: resp.str("query")
                    ?: resp.str("queryId")
                    ?: resp.str("data")
                    ?: webAppObj?.str("initData")
                    ?: webAppObj?.str("webAppData")
                    ?: webAppObj?.str("query")
                if (safeSigned.isNotBlank() && !isGenericMaxProfileUrl(safeSigned)) {
                    val finalSigned = if (!initDataFromResp.isNullOrBlank() && !safeSigned.contains("WebAppData=", ignoreCase = true)) {
                        val base = safeSigned.substringBefore("#")
                        "$base#WebAppData=${percentEncodeUrl(initDataFromResp)}&WebAppPlatform=$platform&WebAppVersion=$spoofedVer"
                    } else {
                        safeSigned
                    }
                    if (targetBotId > 0L) {
                        updateBotVerifiedWebAppUrl(targetBotId, if (isDirectBotDialog) chatId else 0L, finalSigned.substringBefore("#"))
                    }
                    return attachStartParamToUrl(finalSigned)
                }
                if (!initDataFromResp.isNullOrBlank() && safeDirect.isNotBlank()) {
                    val base = safeDirect.substringBefore("#")
                    return attachStartParamToUrl("$base#WebAppData=${percentEncodeUrl(initDataFromResp)}&WebAppPlatform=$platform&WebAppVersion=$spoofedVer")
                }
            }
        }

        // 2. Return a verified direct Mini App base URL (never a stale expired #WebAppData= fragment)
        if (safeDirect.isNotBlank()) {
            return attachStartParamToUrl(safeDirect)
        }
        val knownBotWebApp = normalizeSafeWebAppUrl(
            usersById[targetBotId]?.webAppUrl
                ?: chatObj?.webAppUrl
                ?: ""
        ).substringBefore("#").trim()
        if (knownBotWebApp.isNotBlank() && !isGenericMaxProfileUrl(knownBotWebApp)) {
            return attachStartParamToUrl(knownBotWebApp)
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

    /**
     * Resolves the real official MAX «Цифровой ID» service Mini App (backed by Госуслуги / ЕСИА)
     * using official MAX LINK_INFO (89), PUBLIC_SEARCH (60), and WEB_APP_INFO (160) to obtain a
     * signed Mini App launch URL (#WebAppData=...) so users can verify age in stores and access
     * digital documents directly inside Flux.
     */
    suspend fun resolveOfficialDigitalIdMiniAppUrl(platform: String = "android"): MaxResolvedLink {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 2_500L)
        }

        var botUserId = serverDigitalIdBotId
        var botChatId = 0L
        var rawWebAppUrl = serverDigitalIdUrl.orEmpty()
        var title = "Цифровой ID"

        // 1. Check already known chats/users for official MAX Digital ID / Gosuslugi bot
        val knownMatchUser = usersById.values.firstOrNull { u ->
            val un = u.username.lowercase()
            val fn = u.fullName.lowercase()
            val wa = u.webAppUrl.orEmpty().lowercase()
            (botUserId > 0L && u.id == botUserId) ||
                un == "digitalid_bot" || un == "digital_id_bot" || un == "digitalid" ||
                un == "digital-id" || un == "digital_id" ||
                un == "id_bot" || un == "gosuslugi_bot" || un == "gosuslugi" ||
                un == "esia_bot" || un == "maxid_bot" ||
                wa.contains("digital-id.max.ru") || wa.contains("digital-id") || wa.contains("digital_id") ||
                (u.isBot && (fn.contains("цифровой id") || fn.contains("цифровой айди") || fn.contains("digital id")))
        }
        if (knownMatchUser != null) {
            botUserId = knownMatchUser.id
            if (rawWebAppUrl.isBlank()) rawWebAppUrl = knownMatchUser.webAppUrl.orEmpty()
            if (knownMatchUser.fullName.isNotBlank()) title = knownMatchUser.fullName
        }
        val knownMatchChat = _chats.value.firstOrNull { c ->
            val low = c.title.lowercase()
            val inv = c.inviteLink.lowercase()
            val wa = c.webAppUrl.orEmpty().lowercase()
            (botUserId > 0L && c.peerUserId == botUserId) ||
                low.contains("цифровой id") ||
                low.contains("digital id") ||
                inv.contains("digitalid") || inv.contains("digital-id") || inv.contains("digital_id") ||
                wa.contains("digital-id.max.ru") || wa.contains("digitalid") || wa.contains("digital-id") || wa.contains("digital_id")
        }
        if (knownMatchChat != null) {
            botChatId = knownMatchChat.id
            if (botUserId <= 0L && (knownMatchChat.peerUserId ?: 0L) > 0L) {
                botUserId = knownMatchChat.peerUserId ?: 0L
            }
            if (rawWebAppUrl.isBlank()) rawWebAppUrl = knownMatchChat.webAppUrl.orEmpty()
            if (knownMatchChat.title.isNotBlank()) title = knownMatchChat.title
        }

        // Strip any previously cached #WebAppData= fragment so we NEVER reuse a stale signature
        rawWebAppUrl = rawWebAppUrl.substringBefore("#").trim()

        // Bound remote bot discovery to 4.5s, then ALWAYS give WEB_APP_INFO (160) its own dedicated 5.5s window.
        withTimeoutOrNull(4_500L) {
            // 2. Resolve official Digital ID / Gosuslugi bot handles via LINK_INFO (89)
            if (botUserId <= 0L && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                val linkCandidates = listOf(
                    "https://max.ru/digital-id",
                    "https://max.ru/digitalid",
                    "https://max.ru/digital_id",
                    "https://max.ru/digitalid_bot",
                    "https://max.ru/digital_id_bot",
                    "https://max.ru/id_bot",
                    "https://max.ru/gosuslugi_bot",
                    "https://max.ru/gosuslugi",
                    "https://max.ru/esia_bot",
                    "https://max.ru/maxid_bot"
                )
                for (cand in linkCandidates) {
                    val res = withTimeoutOrNull(1_200L) {
                        sendRequest(
                            MaxOpcode.LINK_INFO,
                            buildJsonObject { put("link", JsonPrimitive(cand)) }
                        ).getOrNull()
                    } ?: continue
                    val cObj = res.obj("contact") ?: res.obj("user") ?: res.obj("bot")
                    val chatObj = res.obj("chat")
                    val resolvedUid = cObj?.longOrNull("id")
                        ?: res.longOrNull("botId")
                        ?: res.longOrNull("contactId")
                        ?: res.longOrNull("userId")
                        ?: chatObj?.longOrNull("peerUserId")
                        ?: chatObj?.longOrNull("owner")
                        ?: 0L
                    val resolvedCid = chatObj?.longOrNull("id") ?: res.longOrNull("chatId") ?: 0L
                    val resolvedAppUrl = (res.str("webAppUrl")
                        ?: res.obj("webApp")?.str("url")
                        ?: cObj?.str("webAppUrl")
                        ?: chatObj?.str("webAppUrl")
                        ?: "").substringBefore("#").trim()
                    if (resolvedUid > 0L || (resolvedAppUrl.isNotBlank() && !isGenericMaxProfileUrl(resolvedAppUrl))) {
                        if (resolvedUid > 0L) botUserId = resolvedUid
                        if (resolvedCid != 0L) botChatId = resolvedCid
                        if (resolvedAppUrl.isNotBlank()) rawWebAppUrl = resolvedAppUrl
                        cObj?.let { MaxMappers.parseUser(it) }?.let { u ->
                            usersById[u.id] = u
                            if (u.fullName.isNotBlank()) title = u.fullName
                            if (rawWebAppUrl.isBlank()) rawWebAppUrl = u.webAppUrl.orEmpty().substringBefore("#").trim()
                        }
                        break
                    }
                }
            }

            // 3. Fallback search via PUBLIC_SEARCH (60) inspecting contacts, users AND chats
            if (botUserId <= 0L && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                for (q in listOf("Цифровой ID", "digitalid_bot", "Госуслуги")) {
                    val searchRes = withTimeoutOrNull(1_300L) {
                        sendRequest(
                            MaxOpcode.PUBLIC_SEARCH,
                            buildJsonObject {
                                put("query", JsonPrimitive(q))
                                put("count", JsonPrimitive(12))
                                put("type", JsonPrimitive("ALL"))
                            }
                        ).getOrNull()
                    } ?: continue
                    val contacts = searchRes.arr("contacts").orEmpty() + searchRes.arr("users").orEmpty()
                    val match = contacts.mapNotNull { it.asObjOrNull()?.let { obj -> MaxMappers.parseUser(obj) } }
                        .firstOrNull { u ->
                            val un = u.username.lowercase()
                            val fn = u.fullName.lowercase()
                            un.contains("digitalid") || un.contains("digital_id") || un == "id_bot" ||
                                fn.contains("цифровой id") || fn.contains("цифровой айди") ||
                                (u.isBot && u.isVerified && fn.contains("госуслуг"))
                        }
                    if (match != null) {
                        usersById[match.id] = match
                        botUserId = match.id
                        if (match.fullName.isNotBlank()) title = match.fullName
                        if (rawWebAppUrl.isBlank()) rawWebAppUrl = match.webAppUrl.orEmpty().substringBefore("#").trim()
                        break
                    }
                    val chatMatch = searchRes.arr("chats").orEmpty()
                        .mapNotNull { it.asObjOrNull() }
                        .firstOrNull { ch ->
                            val t = ch.str("title").orEmpty().lowercase()
                            val wa = ch.str("webAppUrl").orEmpty().lowercase()
                            t.contains("цифровой id") || t.contains("digital id") || wa.contains("digital-id")
                        }
                    if (chatMatch != null) {
                        val cid = chatMatch.longOrNull("id") ?: 0L
                        val peerId = chatMatch.longOrNull("peerUserId") ?: chatMatch.longOrNull("owner") ?: 0L
                        if (cid != 0L) botChatId = cid
                        if (peerId > 0L) botUserId = peerId
                        if (rawWebAppUrl.isBlank()) rawWebAppUrl = chatMatch.str("webAppUrl").orEmpty().substringBefore("#").trim()
                        if (botUserId > 0L || rawWebAppUrl.isNotBlank()) break
                    }
                }
            }
        }

        // Remember discovered Digital ID bot ID in memory so re-opens skip discovery and sign immediately
        if (botUserId > 0L && serverDigitalIdBotId <= 0L) {
            serverDigitalIdBotId = botUserId
        }

        // 4. ALWAYS request a brand-new signed MAX Mini App URL (#WebAppData=...) via WEB_APP_INFO (160)
        if (botUserId > 0L || rawWebAppUrl.isNotBlank()) {
            val signedUrl = withTimeoutOrNull(5_500L) {
                requestBotMiniAppUrl(
                    botUserId = botUserId,
                    chatId = botChatId,
                    rawUrl = rawWebAppUrl.substringBefore("#").trim(),
                    startParam = "",
                    platform = platform
                )
            }.orEmpty()
            if (signedUrl.isNotBlank() && !isGenericMaxProfileUrl(signedUrl)) {
                rawWebAppUrl = signedUrl
            }
        }

        // 5. Only return a verified non-generic Mini App URL; NEVER dump user onto broken https://max.ru/digitalid 404 page
        val verifiedDirect = rawWebAppUrl.takeIf {
            it.startsWith("https://", ignoreCase = true) && !isGenericMaxProfileUrl(it)
        }.orEmpty()
        if (verifiedDirect.isNotBlank()) {
            return MaxResolvedLink(
                kind = "DIGITAL_ID_MINIAPP",
                chatId = botChatId.takeIf { it != 0L },
                userId = botUserId.takeIf { it > 0L },
                url = verifiedDirect,
                title = title
            )
        }
        return MaxResolvedLink(
            kind = "DIGITAL_ID_UNAVAILABLE",
            chatId = botChatId.takeIf { it != 0L },
            userId = botUserId.takeIf { it > 0L },
            url = "",
            title = title
        )
    }

    fun resolveOfficialDigitalIdMiniAppUrlAsync(
        platform: String = "ios",
        onComplete: (MaxResolvedLink) -> Unit
    ) {
        scope.launch {
            val res = runCatching {
                resolveOfficialDigitalIdMiniAppUrl(platform = platform)
            }.getOrElse {
                MaxResolvedLink(
                    kind = "DIGITAL_ID_UNAVAILABLE",
                    url = "",
                    title = "Цифровой ID"
                )
            }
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
        // Digital ID fix: MAX WebApp & Digital ID verify canonical (decoded) initDataRaw
        // and require the exact opcode-6 handshake device_id to avoid device_mismatch errors.
        val canonicalInitData = percentDecodeUrl(rawWebAppDataEncoded)
        val sessionDeviceId = deviceId()
        val spoofedVer = currentSpoofedAppVersion().ifBlank { "26.37.1" }
        val startParamFromInitData = canonicalInitData
            .split("&")
            .firstOrNull {
                it.startsWith("start_param=", ignoreCase = true) ||
                    it.startsWith("startapp=", ignoreCase = true) ||
                    it.startsWith("startParam=", ignoreCase = true)
            }
            ?.substringAfter("=")
            ?.let { percentDecodeUrl(it) }
            .orEmpty()
        val startParam = startParamFromInitData.ifBlank {
            (queryPart.split("&") + hashPart.split("&"))
                .firstOrNull {
                    it.startsWith("startapp=", ignoreCase = true) ||
                        it.startsWith("start_param=", ignoreCase = true) ||
                        it.startsWith("startParam=", ignoreCase = true) ||
                        it.startsWith("start=", ignoreCase = true) ||
                        it.startsWith("tgWebAppStartParam=", ignoreCase = true) ||
                        it.startsWith("WebAppStartParam=", ignoreCase = true)
                }
                ?.substringAfter("=")
                ?.let { percentDecodeUrl(it) }
                .orEmpty()
        }
        val chatTypeStr = when (chat?.kind) {
            MaxChatKind.CHANNEL -> "CHANNEL"
            MaxChatKind.GROUP -> "CHAT"
            else -> "DIALOG"
        }
        val obj = buildJsonObject {
            put("initData", JsonPrimitive(canonicalInitData))
            put("initDataRaw", JsonPrimitive(canonicalInitData))
            put("device_id", JsonPrimitive(sessionDeviceId))
            put("deviceId", JsonPrimitive(sessionDeviceId))
            put("platform", JsonPrimitive(platform))
            put("version", JsonPrimitive(spoofedVer))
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
                val resolvedPhone = me.phone.ifBlank { usersById[me.id]?.phone.orEmpty() }
                put("user", buildJsonObject {
                    put("id", JsonPrimitive(me.id))
                    put("first_name", JsonPrimitive(me.firstName))
                    put("last_name", JsonPrimitive(me.lastName))
                    put("username", JsonPrimitive(me.username))
                    put("phone", JsonPrimitive(resolvedPhone))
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

        if (lower.contains("max.ru/call/") ||
            lower.contains("calls.max.ru/") ||
            lower.contains("calls.okcdn.ru/") ||
            lower.startsWith("max://call") ||
            lower.startsWith("flux://call")
        ) {
            return MaxResolvedLink(kind = "CALL_LINK", url = trimmed, title = "Видеовстреча MAX")
        }

        val normalizedPath = when {
            lower.startsWith("https://max.ru/") -> trimmed.substringAfter("max.ru/")
            lower.startsWith("http://max.ru/") -> trimmed.substringAfter("max.ru/")
            lower.startsWith("https://www.max.ru/") -> trimmed.substringAfter("www.max.ru/")
            lower.startsWith("http://www.max.ru/") -> trimmed.substringAfter("www.max.ru/")
            lower.startsWith("https://web.max.ru/") -> trimmed.substringAfter("web.max.ru/")
            lower.startsWith("http://web.max.ru/") -> trimmed.substringAfter("web.max.ru/")
            lower.startsWith("https://m.max.ru/") -> trimmed.substringAfter("m.max.ru/")
            lower.startsWith("http://m.max.ru/") -> trimmed.substringAfter("m.max.ru/")
            lower.startsWith("https://app.max.ru/") -> trimmed.substringAfter("app.max.ru/")
            lower.startsWith("http://app.max.ru/") -> trimmed.substringAfter("app.max.ru/")
            lower.startsWith("https://oneme.ru/") -> trimmed.substringAfter("oneme.ru/")
            lower.startsWith("http://oneme.ru/") -> trimmed.substringAfter("oneme.ru/")
            lower.startsWith("https://www.oneme.ru/") -> trimmed.substringAfter("www.oneme.ru/")
            lower.startsWith("http://www.oneme.ru/") -> trimmed.substringAfter("www.oneme.ru/")
            lower.startsWith("max.ru/") -> trimmed.substringAfter("max.ru/")
            lower.startsWith("www.max.ru/") -> trimmed.substringAfter("www.max.ru/")
            lower.startsWith("oneme.ru/") -> trimmed.substringAfter("oneme.ru/")
            lower.startsWith("max://") -> trimmed.substringAfter("max://")
            lower.startsWith("oneme://") -> trimmed.substringAfter("oneme://")
            lower.startsWith("flux://") -> trimmed.substringAfter("flux://")
            trimmed.startsWith(":") -> trimmed
            else -> return MaxResolvedLink(kind = "EXTERNAL", url = trimmed)
        }.trimStart('/').substringBefore("#")

        if (normalizedPath.isEmpty()) return null
        val canonicalHttpsUrl = if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://max.ru/$normalizedPath"
        }
        val pathOnly = normalizedPath.substringBefore("?").trimEnd('/')
        val queryPart = normalizedPath.substringAfter("?", "")

        // MAX internal app deep links: max.ru/:settings/..., max.ru/:contact-list/..., max.ru/:call-list, max.ru/:chat-list
        if (pathOnly.startsWith(":")) {
            val internalPath = pathOnly.lowercase()
            val targetRoute = when {
                internalPath == ":chat-list" || internalPath.startsWith(":chat-list/") -> "chats"
                internalPath == ":call-list" || internalPath.startsWith(":call-list/") -> "calls"
                internalPath == ":contact-list/share-invite" -> "contacts_invite"
                internalPath == ":contact-list" || internalPath.startsWith(":contact-list/") -> "contacts"
                internalPath == ":settings" -> "settings"
                internalPath == ":settings/blacklist" -> "settings:BLOCKED"
                internalPath == ":settings/privacy/pincode" || internalPath == ":settings/devices" -> "settings:SECURITY"
                internalPath == ":settings/privacy/onboarding-twofa" ||
                    internalPath == ":settings/privacy/creation-twofa" -> "settings:TWO_FACTOR"
                internalPath == ":settings/privacy" ||
                    internalPath.startsWith(":settings/privacy/") -> "settings:PRIVACY"
                internalPath == ":settings/messages" ||
                    internalPath == ":settings/appearance" ||
                    internalPath == ":settings/magic-room" -> "settings:APPEARANCE"
                internalPath == ":settings/locale" -> "settings:LANGUAGE"
                internalPath == ":settings/ringtone" ||
                    internalPath == ":settings/notifications" ||
                    internalPath.startsWith(":settings/notifications/") -> "settings:NOTIFICATIONS"
                internalPath == ":settings/folder-list" ||
                    internalPath == ":settings/folder" ||
                    internalPath.startsWith(":settings/folder/") -> "settings:BUSINESS"
                internalPath == ":settings/webapps" ||
                    internalPath == ":settings/webapp" -> "discovery"
                internalPath == ":settings/aboutapp" -> "settings:ABOUT"
                internalPath == ":settings/dev/memorydebugger" -> "settings:STORAGE"
                internalPath == ":settings/dev" ||
                    internalPath.startsWith(":settings/dev/") -> "settings:SECURITY"
                else -> "settings"
            }
            return MaxResolvedLink(kind = "APP_ROUTE", title = targetRoute, url = canonicalHttpsUrl)
        }

        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_000L)
        }
        val hasStartApp = queryPart.split("&").any { it.startsWith("startapp", ignoreCase = true) }
        val startAppParam = queryPart.split("&")
            .firstOrNull { it.startsWith("startapp=", ignoreCase = true) }
            ?.substringAfter("=")
            .orEmpty()

        // Join link: max.ru/join/<hash> or max.ru/+<hash>
        val joinHash = MaxMappers.extractExactJoinHash(canonicalHttpsUrl)
        if (joinHash != null || pathOnly.startsWith("join/", ignoreCase = true) || pathOnly.startsWith("+")) {
            val myId = _currentUser.value?.id ?: 0L
            // First check if user is already in a chat with the EXACT same invite hash
            if (joinHash != null) {
                val exactLocalInvite = _chats.value.firstOrNull { chat ->
                    val existingHash = MaxMappers.extractExactJoinHash(chat.inviteLink)
                    existingHash != null && existingHash.equals(joinHash, ignoreCase = true)
                }
                if (exactLocalInvite != null) {
                    sessionOpenedChatIds.add(exactLocalInvite.id)
                    return MaxResolvedLink(kind = "CHAT", chatId = exactLocalInvite.id, title = exactLocalInvite.title, url = canonicalHttpsUrl)
                }
            }
            val joinCandidates = buildList {
                add(canonicalHttpsUrl)
                if (joinHash != null) {
                    add("https://max.ru/join/$joinHash")
                    add("max.ru/join/$joinHash")
                    add("join/$joinHash")
                    add("https://max.ru/+$joinHash")
                    add("+$joinHash")
                } else {
                    add(pathOnly)
                }
            }.distinct()

            // Try LINK_INFO preview + CHAT_JOIN across MAX's accepted invite formats
            if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                for (cand in joinCandidates) {
                    val joinRes = withTimeoutOrNull(4_000L) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.CHAT_JOIN,
                                buildJsonObject { put("link", JsonPrimitive(cand)) }
                            ).getOrNull()
                        }.getOrNull()
                    }
                    val unwrapped = joinRes?.obj("result") ?: joinRes?.obj("data") ?: joinRes
                    val chatObj = unwrapped?.obj("chat")
                        ?: unwrapped?.obj("chatInfo")
                        ?: unwrapped?.obj("channel")
                        ?: unwrapped?.obj("group")
                    val chat = chatObj?.let {
                        recordChatParticipants(it)
                        MaxMappers.parseChat(it, myId, usersById)
                    }
                    if (chat != null) {
                        val prepared = chat.copy(
                            isSubscribed = true,
                            inviteLink = chat.inviteLink.ifBlank { canonicalHttpsUrl }
                        )
                        subscribedServerChatIds.add(prepared.id)
                        sessionOpenedChatIds.add(prepared.id)
                        upsertChat(prepared)
                        scope.launch { refreshChatHistory(prepared.id) }
                        return MaxResolvedLink(kind = "CHAT", chatId = prepared.id, title = prepared.title, url = canonicalHttpsUrl)
                    }
                }
                // Fallback to LINK_INFO (89) if CHAT_JOIN didn't return chat directly (e.g. channel preview / request-to-join)
                for (cand in joinCandidates) {
                    val infoRes = withTimeoutOrNull(3_500L) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.LINK_INFO,
                                buildJsonObject { put("link", JsonPrimitive(cand)) }
                            ).getOrNull()
                        }.getOrNull()
                    }
                    val unwrapped = infoRes?.obj("result") ?: infoRes?.obj("data") ?: infoRes
                    val chatObj = unwrapped?.obj("chat")
                        ?: unwrapped?.obj("chatInfo")
                        ?: unwrapped?.obj("channel")
                        ?: unwrapped?.obj("group")
                    val chat = chatObj?.let {
                        recordChatParticipants(it)
                        MaxMappers.parseChat(it, myId, usersById)
                    }
                    if (chat != null) {
                        val alreadySub = chat.id in subscribedServerChatIds ||
                            _chats.value.any { it.id == chat.id && it.isSubscribed }
                        val prepared = chat.copy(
                            isSubscribed = if (chat.kind == MaxChatKind.CHANNEL) (alreadySub || chat.isAdmin) else chat.isSubscribed,
                            inviteLink = chat.inviteLink.ifBlank { canonicalHttpsUrl }
                        )
                        sessionOpenedChatIds.add(prepared.id)
                        upsertChat(prepared)
                        scope.launch { refreshChatHistory(prepared.id) }
                        return MaxResolvedLink(kind = "CHAT", chatId = prepared.id, title = prepared.title, url = canonicalHttpsUrl)
                    }
                }
            }
            // NEVER fall through to generic slug matching with slug = "join" (that matched random subscribed channels!)
            return MaxResolvedLink(kind = "MAX_UNRESOLVED", url = canonicalHttpsUrl)
        }

        // Direct user/chat id: max.ru/u/<id>, max.ru/id<id>, flux://id/<id>, max://user/<id>, max.ru/chat/<id>
        val directId = when {
            pathOnly.startsWith("u/", ignoreCase = true) -> pathOnly.substringAfter("u/").substringBefore("/").toLongOrNull()
            pathOnly.startsWith("user/", ignoreCase = true) -> pathOnly.substringAfter("user/").substringBefore("/").toLongOrNull()
            pathOnly.startsWith("id/", ignoreCase = true) -> pathOnly.substringAfter("id/").substringBefore("/").toLongOrNull()
            pathOnly.startsWith("id", ignoreCase = true) -> pathOnly.drop(2).trimStart(':').substringBefore("/").toLongOrNull()
            pathOnly.startsWith("chat/", ignoreCase = true) -> pathOnly.substringAfter("chat/").substringBefore("/").toLongOrNull()
            else -> null
        }
        if (directId != null && directId != 0L) {
            val existingChat = _chats.value.firstOrNull { it.id == directId || it.peerUserId == directId }
            val openedId = existingChat?.id ?: openOrCreateDialog(directId)
            if (openedId != null && openedId != 0L) {
                if (hasStartApp) {
                    val realAppUrl = requestBotMiniAppUrl(directId, openedId, canonicalHttpsUrl, startAppParam)
                    if (realAppUrl.isNotBlank()) {
                        return MaxResolvedLink(kind = "WEB_APP", chatId = openedId, userId = directId, title = existingChat?.title ?: "", url = realAppUrl)
                    }
                }
                return MaxResolvedLink(kind = "CHAT", chatId = openedId, userId = directId, title = existingChat?.title ?: "", url = canonicalHttpsUrl)
            }
        }

        // Username / channel / bot slug: max.ru/<slug>, max.ru/c/<slug>, max.ru/channel/<slug>, max.ru/bot/<slug>
        val slug = MaxMappers.extractExactLinkSlug(canonicalHttpsUrl)
        if (slug.isNotEmpty()) {
            // ONLY accept an EXACT username or EXACT extracted link slug match locally — NEVER .contains(slug)!
            val localMatch = _chats.value.firstOrNull { chat ->
                val peerUsername = chat.peerUserId?.let { usersById[it]?.username }.orEmpty().removePrefix("@")
                val chatExactSlug = MaxMappers.extractExactLinkSlug(chat.inviteLink)
                (peerUsername.isNotBlank() && peerUsername.equals(slug, ignoreCase = true)) ||
                    (chatExactSlug.isNotBlank() && chatExactSlug.equals(slug, ignoreCase = true))
            }
            if (localMatch != null) {
                sessionOpenedChatIds.add(localMatch.id)
                if (hasStartApp && (localMatch.kind == MaxChatKind.BOT || localMatch.kind == MaxChatKind.DIALOG)) {
                    val realAppUrl = requestBotMiniAppUrl(localMatch.peerUserId ?: 0L, localMatch.id, canonicalHttpsUrl, startAppParam)
                    if (realAppUrl.isNotBlank()) {
                        return MaxResolvedLink(kind = "WEB_APP", chatId = localMatch.id, userId = localMatch.peerUserId, title = localMatch.title, url = realAppUrl)
                    }
                }
                return MaxResolvedLink(kind = "CHAT", chatId = localMatch.id, title = localMatch.title, url = canonicalHttpsUrl)
            }

            // 1. Official MAX LINK_INFO (89) resolves bots, channels, groups, and users even when not in PUBLIC_SEARCH
            val myId = _currentUser.value?.id ?: 0L
            fun ensureDialogForUser(u: MaxUser): Long {
                usersById[u.id] = u
                val existing = _chats.value.firstOrNull {
                    (it.kind == MaxChatKind.DIALOG || it.kind == MaxChatKind.BOT) && it.peerUserId == u.id
                }
                if (existing != null) return existing.id
                return 0L
            }

            suspend fun openOrSynthDialogForUser(u: MaxUser): Long {
                val existingId = ensureDialogForUser(u)
                if (existingId != 0L) return existingId
                val opened = openOrCreateDialog(u.id) ?: 0L
                if (opened != 0L) return opened
                val synthId = if (myId != 0L && myId != u.id) (u.id xor myId) else u.id
                sessionOpenedChatIds.add(synthId)
                upsertChat(
                    MaxChat(
                        id = synthId,
                        title = u.fullName.ifBlank { "@$slug" },
                        kind = if (u.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                        avatarUrl = u.avatarUrl,
                        peerUserId = u.id,
                        isOnline = if (u.isBot) false else u.isOnline,
                        isVerified = u.isVerified,
                        webAppUrl = u.webAppUrl
                    )
                )
                return synthId
            }

            if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
                val cleanLookupLinks = buildList {
                    add("https://max.ru/$pathOnly")
                    add("https://max.ru/$slug")
                    add(canonicalHttpsUrl)
                    add("@$slug")
                    add(slug)
                    add("https://max.ru/join/$slug")
                }.distinct()

                suspend fun tryExtractLinkResolution(rawRes: JsonObject): MaxResolvedLink? {
                    val linkRes = rawRes.obj("result")
                        ?: rawRes.obj("data")
                        ?: rawRes.obj("payload")
                        ?: rawRes.obj("linkInfo")
                        ?: rawRes.obj("info")
                        ?: rawRes.obj("entity")
                        ?: rawRes
                    val linkChatObj = linkRes.obj("chat")
                        ?: linkRes.obj("chatInfo")
                        ?: linkRes.obj("channel")
                        ?: linkRes.obj("group")
                        ?: linkRes.arr("chats")?.firstOrNull()?.asObjOrNull()
                        ?: linkRes.takeIf { it.str("type") in setOf("CHAT", "CHANNEL", "GROUP", "DIALOG") && (it.longOrNull("id") != null || it.longOrNull("chatId") != null) }
                    val linkContactObj = linkRes.obj("contact")
                        ?: linkRes.obj("user")
                        ?: linkRes.obj("bot")
                        ?: linkRes.obj("profile")
                        ?: linkRes.obj("contactInfo")
                        ?: linkRes.obj("botInfo")
                        ?: linkRes.arr("contacts")?.firstOrNull()?.asObjOrNull()
                        ?: linkRes.takeIf { (it.arr("names") != null || it.str("firstName") != null || it.str("accountStatus") != null) && it.longOrNull("id") != null }

                    if (linkContactObj != null) {
                        MaxMappers.parseUser(linkContactObj)?.let { u ->
                            usersById[u.id] = u
                            if (linkChatObj == null) {
                                val targetChatId = openOrSynthDialogForUser(u)
                                if (hasStartApp) {
                                    val realAppUrl = requestBotMiniAppUrl(u.id, 0L, canonicalHttpsUrl, startAppParam)
                                    if (realAppUrl.isNotBlank()) {
                                        return MaxResolvedLink(kind = "WEB_APP", chatId = targetChatId, userId = u.id, title = u.fullName, url = realAppUrl)
                                    }
                                }
                                return MaxResolvedLink(kind = "CHAT", chatId = targetChatId, userId = u.id, title = u.fullName, url = canonicalHttpsUrl)
                            }
                        }
                    }
                    if (linkChatObj != null) {
                        recordChatParticipants(linkChatObj)
                        val parsedChatRaw = MaxMappers.parseChat(linkChatObj, myId, usersById)
                        if (parsedChatRaw != null) {
                            val alreadyInUserChats = parsedChatRaw.id in subscribedServerChatIds ||
                                _chats.value.any { it.id == parsedChatRaw.id && it.isSubscribed }
                            val resolvedSubscribed = if (parsedChatRaw.kind == MaxChatKind.CHANNEL) {
                                alreadyInUserChats || parsedChatRaw.isAdmin
                            } else {
                                parsedChatRaw.isSubscribed
                            }
                            val parsedChat = parsedChatRaw.copy(
                                isSubscribed = resolvedSubscribed,
                                inviteLink = parsedChatRaw.inviteLink.ifBlank { canonicalHttpsUrl }
                            )
                            sessionOpenedChatIds.add(parsedChat.id)
                            upsertChat(parsedChat)
                            scope.launch { refreshChatHistory(parsedChat.id) }
                            if (hasStartApp) {
                                val botId = parsedChat.peerUserId
                                    ?: linkRes.longOrNull("botId")
                                    ?: linkRes.longOrNull("contactId")
                                    ?: linkRes.longOrNull("userId")
                                    ?: 0L
                                val realAppUrl = requestBotMiniAppUrl(botId, 0L, canonicalHttpsUrl, startAppParam)
                                if (realAppUrl.isNotBlank()) {
                                    return MaxResolvedLink(kind = "WEB_APP", chatId = parsedChat.id, userId = botId.takeIf { it > 0L }, title = parsedChat.title, url = realAppUrl)
                                }
                            }
                            return MaxResolvedLink(kind = "CHAT", chatId = parsedChat.id, title = parsedChat.title, url = canonicalHttpsUrl)
                        }
                    }
                    val linkBotId = linkRes.longOrNull("botId")
                        ?: linkRes.longOrNull("contactId")
                        ?: linkRes.longOrNull("userId")
                        ?: 0L
                    if (linkBotId > 0L) {
                        val resolvedU = usersById[linkBotId] ?: findUserById(linkBotId)
                        val targetChatId = if (resolvedU != null) {
                            openOrSynthDialogForUser(resolvedU)
                        } else {
                            openOrCreateDialog(linkBotId) ?: if (myId != 0L && myId != linkBotId) (linkBotId xor myId) else linkBotId
                        }
                        if (hasStartApp) {
                            val realAppUrl = requestBotMiniAppUrl(linkBotId, 0L, canonicalHttpsUrl, startAppParam)
                            if (realAppUrl.isNotBlank()) {
                                return MaxResolvedLink(kind = "WEB_APP", chatId = targetChatId, userId = linkBotId, title = usersById[linkBotId]?.fullName ?: slug, url = realAppUrl)
                            }
                        }
                        return MaxResolvedLink(kind = "CHAT", chatId = targetChatId, userId = linkBotId, title = usersById[linkBotId]?.fullName ?: slug, url = canonicalHttpsUrl)
                    }
                    val directChatId = linkRes.longOrNull("chatId") ?: linkRes.longOrNull("id") ?: 0L
                    if (directChatId != 0L) {
                        sessionOpenedChatIds.add(directChatId)
                        return MaxResolvedLink(kind = "CHAT", chatId = directChatId, title = slug, url = canonicalHttpsUrl)
                    }
                    return null
                }

                // Staged sequential LINK_INFO lookup (avoids flooding 9 concurrent requests & rate-limit errors)
                for (lookupUrl in cleanLookupLinks) {
                    val rawRes = withTimeoutOrNull(3_200L) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.LINK_INFO,
                                buildJsonObject { put("link", JsonPrimitive(lookupUrl)) }
                            ).getOrNull()
                        }.getOrNull()
                    } ?: continue
                    val resolved = tryExtractLinkResolution(rawRes)
                    if (resolved != null) return resolved
                }

                // 1b. If LINK_INFO didn't resolve an invite/public group link, try CHAT_JOIN (57)
                if (!slug.endsWith("_bot", ignoreCase = true) && !hasStartApp) {
                    for (joinCandidate in listOf("https://max.ru/$slug", slug)) {
                        val joinRes = withTimeoutOrNull(3_000L) {
                            runCatching {
                                sendRequest(
                                    MaxOpcode.CHAT_JOIN,
                                    buildJsonObject { put("link", JsonPrimitive(joinCandidate)) }
                                ).getOrNull()
                            }.getOrNull()
                        } ?: continue
                        val resolved = tryExtractLinkResolution(joinRes)
                        if (resolved != null) return resolved
                    }
                }
            }

            // 2. Fallback to PUBLIC_SEARCH (60): match exact handle/link first, then normalized bot/channel name,
            //    or a matching remote (non-subscribed) bot/channel result when MAX omits username/inviteLink on search cards.
            val searchHits = searchChatsAndUsers(slug)
            val normalizedSlug = slug.lowercase()
            val strippedBotSlug = normalizedSlug.removeSuffix("_bot").removeSuffix("bot").replace("_", "")
            val slugExpectsBot = normalizedSlug.endsWith("_bot") || normalizedSlug.endsWith("bot") || hasStartApp
            val found = searchHits.firstOrNull { cand ->
                val candSlug = MaxMappers.extractExactLinkSlug(cand.inviteLink).lowercase()
                val candUsername = cand.peerUserId?.let { usersById[it]?.username }.orEmpty().removePrefix("@").lowercase()
                val previewHandle = cand.lastMessagePreview.trim().removePrefix("@").lowercase()
                (candSlug.isNotBlank() && candSlug == normalizedSlug) ||
                    (candUsername.isNotBlank() && candUsername == normalizedSlug) ||
                    (previewHandle.isNotBlank() && previewHandle == normalizedSlug)
            } ?: searchHits.firstOrNull { cand ->
                val cleanTitle = cand.title.trim().lowercase().replace(" ", "").replace("_", "")
                cand.title.trim().equals(slug, ignoreCase = true) ||
                    cleanTitle == normalizedSlug.replace("_", "") ||
                    (strippedBotSlug.length >= 3 && cleanTitle == strippedBotSlug)
            } ?: searchHits.firstOrNull { cand ->
                // Remote hit matching bot/channel kind when MAX hides link/username in PUBLIC_SEARCH payload
                val isRemote = cand.id !in subscribedServerChatIds
                val titleLower = cand.title.lowercase()
                val linkLower = cand.inviteLink.lowercase()
                val matchesKind = if (slugExpectsBot) (cand.kind == MaxChatKind.BOT || cand.kind == MaxChatKind.DIALOG) else true
                isRemote && matchesKind && (
                    linkLower.contains(normalizedSlug) ||
                        titleLower.contains(normalizedSlug) ||
                        (strippedBotSlug.length >= 3 && titleLower.replace(" ", "").contains(strippedBotSlug))
                    )
            } ?: run {
                val remoteByKind = searchHits.filter { cand ->
                    cand.id !in subscribedServerChatIds &&
                        (!slugExpectsBot || cand.kind == MaxChatKind.BOT)
                }
                if (remoteByKind.size == 1) remoteByKind.first() else null
            }

            if (found != null) {
                val targetChatId = if (found.kind == MaxChatKind.DIALOG || found.kind == MaxChatKind.BOT) {
                    val peerUid = found.peerUserId ?: found.id
                    openOrCreateDialog(peerUid) ?: run {
                        sessionOpenedChatIds.add(found.id)
                        upsertChat(found)
                        found.id
                    }
                } else {
                    val alreadySub = found.id in subscribedServerChatIds ||
                        _chats.value.any { it.id == found.id && it.isSubscribed }
                    val preparedFound = found.copy(
                        isSubscribed = if (found.kind == MaxChatKind.CHANNEL) (alreadySub || found.isAdmin) else found.isSubscribed,
                        inviteLink = found.inviteLink.ifBlank { canonicalHttpsUrl }
                    )
                    sessionOpenedChatIds.add(preparedFound.id)
                    upsertChat(preparedFound)
                    scope.launch { refreshChatHistory(preparedFound.id) }
                    preparedFound.id
                }
                if (hasStartApp && (found.kind == MaxChatKind.BOT || found.kind == MaxChatKind.DIALOG)) {
                    val realAppUrl = requestBotMiniAppUrl(found.peerUserId ?: found.id, 0L, canonicalHttpsUrl, startAppParam)
                    if (realAppUrl.isNotBlank()) {
                        return MaxResolvedLink(kind = "WEB_APP", chatId = targetChatId, userId = found.peerUserId, title = found.title, url = realAppUrl)
                    }
                }
                return MaxResolvedLink(kind = "CHAT", chatId = targetChatId, userId = found.peerUserId, title = found.title, url = canonicalHttpsUrl)
            }
        }

        return MaxResolvedLink(kind = "MAX_UNRESOLVED", url = canonicalHttpsUrl)
    }

    fun resolveMaxDeepLinkAsync(rawUrl: String, completion: (MaxResolvedLink?) -> Unit) {
        scope.launch { completion(resolveMaxDeepLink(rawUrl)) }
    }

    // --- Background Worker One-Shot Sync ---

    suspend fun syncNowOnce(): Boolean {
        if (!started) {
            start(activeSlotPrefix)
        }
        val savedToken = storage.getString(slotKey(KEY_AUTH_TOKEN))
        if (savedToken.isNullOrBlank()) return false
        val nowBeforeWait = platformEpochMillis()
        // If an existing socket has been silent for >= 15s (e.g. half-open NAT drop during Doze),
        // probe it immediately so dead sockets reconnect instead of stalling the background sync.
        if (isSocketOpen && handshakeCompleted && lastFrameReceivedMs > 0L && (nowBeforeWait - lastFrameReceivedMs) >= 15_000L) {
            val probe = sendRequest(
                MaxOpcode.PING,
                buildJsonObject { put("interactive", JsonPrimitive(true)) }
            )
            if (probe.isFailure && isSocketOpen) {
                closeActiveSockets()
                handleDisconnect("bg sync dead socket probe")
            }
        }
        if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 10_000L)) {
            return false
        }
        if (isAppInForeground) {
            return true
        }
        // If LOGIN just completed in the last 5 seconds, LOGIN already synced chats and emitted
        // any missed unread alerts via emitIncomingAlertIfEligible. Otherwise run a delta SYNC now.
        if ((platformEpochMillis() - lastLoginSuccessAtMs) >= 5_000L) {
            val deltaOk = runCatching { performRealtimeDeltaSync(reason = "bg_worker") }.getOrDefault(false)
            if (!deltaOk) {
                runCatching { refreshChats(force = true) }
            }
        }
        return isSocketOpen && handshakeCompleted && sessionAuthenticated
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

            // 1. Primary: VIDEO_CHAT_START_ACTIVE (opcode 78)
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
                                        put("isAnimojiEnabled", JsonPrimitive(true))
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
                        // ws2 keepalive: server sends plain text "ping", expects plain text "pong"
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
                put("isAnimojiEnabled", JsonPrimitive(true))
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
     * using standard ws2 command formats. NEVER sends hidden or visible messages into any chat!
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
        incomingCallTimeoutJob?.cancel()
        incomingCallTimeoutJob = null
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
        incomingCallTimeoutJob?.cancel()
        incomingCallTimeoutJob = null
        rememberEndedCallId(current.callId)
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

    // --- Group Video Calls & Call Join Links (Opcodes 76, 78, 84, 166, 195) ---

    private fun parseGroupCallParticipants(payload: JsonObject, fallbackMe: MaxUser?): List<MaxGroupCallParticipant> {
        val result = LinkedHashMap<Long, MaxGroupCallParticipant>()
        val me = fallbackMe ?: _currentUser.value
        if (me != null && me.id > 0L) {
            result[me.id] = MaxGroupCallParticipant(
                userId = me.id,
                displayName = me.fullName.ifBlank { "Вы" },
                avatarUrl = me.avatarUrl,
                isMuted = _activeGroupCall.value?.isMuted ?: false,
                isSpeaking = false,
                isVideoEnabled = _activeGroupCall.value?.isCameraEnabled ?: true,
                isScreenSharing = _activeGroupCall.value?.isScreenSharing ?: false,
                isHost = _activeGroupCall.value?.isHost ?: true
            )
        }
        val arrays = listOfNotNull(
            payload.arr("participants"),
            payload.arr("members"),
            payload.arr("contacts"),
            payload.obj("conversation")?.arr("participants")
        )
        for (arr in arrays) {
            arr.forEach { el ->
                val o = el.asObjOrNull() ?: return@forEach
                val uObj = o.obj("contact") ?: o.obj("user") ?: o
                val parsedUser = MaxMappers.parseUser(uObj)
                val uid = parsedUser?.id
                    ?: o.longOrNull("userId")
                    ?: o.longOrNull("contactId")
                    ?: o.longOrNull("externalId")
                    ?: o.longOrNull("id")
                    ?: 0L
                if (uid <= 0L) return@forEach
                if (parsedUser != null) usersById[uid] = parsedUser
                val knownUser = parsedUser ?: usersById[uid]
                val name = knownUser?.fullName
                    ?: o.str("name")
                    ?: o.str("displayName")
                    ?: "Участник #$uid"
                val mediaOpts = o.obj("mediaOptions") ?: o.obj("mediaSettings")
                val muted = o.boolOrNull("isMuted")
                    ?: o.boolOrNull("muted")
                    ?: (mediaOpts?.str("audioState")?.equals("MUTED", ignoreCase = true) == true)
                    ?: false
                val vidOn = o.boolOrNull("isVideoEnabled")
                    ?: o.boolOrNull("video")
                    ?: (mediaOpts?.str("videoState")?.equals("ENABLED", ignoreCase = true) == true)
                    ?: false
                val screenOn = o.boolOrNull("isScreenSharing")
                    ?: (mediaOpts?.str("screenShareState")?.equals("ENABLED", ignoreCase = true) == true)
                    ?: false
                val role = (o.str("role") ?: o.str("roles") ?: "").uppercase()
                val isHost = role.contains("CREATOR") || role.contains("ADMIN") || (o.boolOrNull("isHost") == true)
                result[uid] = MaxGroupCallParticipant(
                    userId = uid,
                    displayName = name,
                    avatarUrl = knownUser?.avatarUrl ?: o.str("avatarUrl"),
                    isMuted = muted,
                    isSpeaking = o.boolOrNull("isSpeaking") ?: false,
                    isVideoEnabled = vidOn,
                    isScreenSharing = screenOn,
                    isHost = isHost
                )
            }
        }
        return result.values.toList()
    }

    suspend fun createCallJoinLink(
        title: String = "",
        isVideo: Boolean = true,
        chatId: Long? = null
    ): Result<MaxGroupCall> {
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(5_000L)
        }
        if (!isSocketOpen) {
            return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
        }
        val me = _currentUser.value
        val callUuid = platformRandomUuid()
        val resolvedTitle = title.trim().ifBlank {
            chatId?.let { cid -> _chats.value.firstOrNull { it.id == cid }?.title }
                ?: "Видеовстреча MAX"
        }

        // Primary: VIDEO_CHAT_CREATE_JOIN_LINK (opcode 84) with clean MAX wire schemas
        // (MAX rejects unknown fields like title/internalParams on op=84; empty {} is canonical for standalone links)
        val createCandidates = buildList<Pair<Int, JsonObject>> {
            if (chatId != null && chatId != 0L) {
                add(MaxOpcode.VIDEO_CHAT_CREATE_JOIN_LINK to buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("isVideo", JsonPrimitive(isVideo))
                })
                add(MaxOpcode.VIDEO_CHAT_START to buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("conversationId", JsonPrimitive(callUuid))
                    put("isVideo", JsonPrimitive(isVideo))
                    put("internalParams", JsonPrimitive(buildWs2InternalParamsJson()))
                })
                add(MaxOpcode.VIDEO_CHAT_START_ACTIVE to buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("conversationId", JsonPrimitive(callUuid))
                    put("isVideo", JsonPrimitive(isVideo))
                })
            } else {
                add(MaxOpcode.VIDEO_CHAT_CREATE_JOIN_LINK to buildJsonObject {})
                add(MaxOpcode.VIDEO_CHAT_CREATE_JOIN_LINK to buildJsonObject {
                    put("isVideo", JsonPrimitive(isVideo))
                })
                add(MaxOpcode.VIDEO_CHAT_CREATE_JOIN_LINK to buildJsonObject {
                    put("isVideo", JsonPrimitive(isVideo))
                    if (resolvedTitle.isNotBlank()) put("title", JsonPrimitive(resolvedTitle))
                })
                add(MaxOpcode.VIDEO_CHAT_START to buildJsonObject {
                    put("conversationId", JsonPrimitive(callUuid))
                    put("isVideo", JsonPrimitive(isVideo))
                    put("internalParams", JsonPrimitive(buildWs2InternalParamsJson()))
                })
                add(MaxOpcode.VIDEO_CHAT_START_ACTIVE to buildJsonObject {
                    put("conversationId", JsonPrimitive(callUuid))
                    put("isVideo", JsonPrimitive(isVideo))
                })
            }
        }

        var payload: JsonObject? = null
        var errMsg: String? = null
        for ((op, body) in createCandidates) {
            if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
                if (!waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 5_000L)) break
            }
            val res = sendRequest(op, body)
            val ok = res.getOrNull()
            if (ok != null) {
                payload = ok
                break
            }
            errMsg = res.exceptionOrNull()?.message ?: errMsg
        }

        if (payload == null) {
            val reason = errMsg?.takeIf { it.isNotBlank() } ?: "Не удалось создать ссылку на видеовстречу MAX"
            _errors.tryEmit(reason)
            return Result.failure(IllegalStateException(reason))
        }

        val convId = payload.str("conversationId")
            ?: payload.str("callId")
            ?: payload.obj("call")?.str("id")
            ?: callUuid
        val rawLink = payload.str("joinLink")
            ?: payload.str("link")
            ?: payload.str("url")
            ?: payload.obj("call")?.str("joinLink")
            ?: "https://max.ru/call/$convId"
        val joinLink = if (rawLink.startsWith("http", ignoreCase = true)) rawLink else "https://max.ru/call/${rawLink.trimStart('/')}"
        val callerParams = parseCallerParamsObject(payload)
        val rawEndpoint = callerParams?.str("endpoint")
            ?: payload.str("endpoint")
            ?: payload.str("wssUrl")
            ?: ""
        val wsUrl = if (rawEndpoint.startsWith("ws", ignoreCase = true)) buildOutgoingWs2Url(rawEndpoint) else ""
        val iceServers = (extractIceServers(payload) +
            (callerParams?.let { extractIceServers(it) } ?: emptyList())).distinct()
        val participants = parseGroupCallParticipants(payload, me)

        val groupCall = MaxGroupCall(
            callId = convId,
            chatId = chatId ?: 0L,
            title = resolvedTitle,
            joinLink = joinLink,
            endpointUrl = wsUrl,
            isVideo = isVideo,
            isMuted = false,
            isCameraEnabled = isVideo,
            isScreenSharing = false,
            isNoiseSuppressionEnabled = true,
            isHost = true,
            connectedAtMillis = platformEpochMillis(),
            statusText = "Видеовстреча активна",
            iceServers = iceServers,
            participants = participants
        )
        _activeGroupCall.value = groupCall
        if (wsUrl.isNotBlank()) {
            connectCallSignalingSocket(wsUrl, convId, 0L, isVideo, isOutgoing = true)
        }
        scope.launch { refreshGroupCallMembers(convId) }
        return Result.success(groupCall)
    }

    suspend fun startGroupVideoCall(
        chatId: Long,
        title: String = "",
        isVideo: Boolean = true
    ): Result<MaxGroupCall> = createCallJoinLink(title = title, isVideo = isVideo, chatId = chatId)

    suspend fun joinVideoCallByLink(
        joinLink: String,
        isVideo: Boolean = true
    ): Result<MaxGroupCall> {
        val cleanLink = joinLink.trim()
        if (cleanLink.isEmpty()) {
            return Result.failure(IllegalArgumentException("Пустая ссылка на звонок"))
        }
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(5_000L)
        }
        if (!isSocketOpen) {
            return Result.failure(IllegalStateException("Нет подключения к серверу MAX"))
        }

        val normalizedLink = if (cleanLink.startsWith("http", ignoreCase = true)) {
            cleanLink
        } else {
            "https://max.ru/call/${cleanLink.removePrefix("max.ru/call/").trimStart('/')}"
        }
        val linkSlug = normalizedLink.substringAfterLast("/").substringBefore("?")

        val joinRes = sendRequest(
            MaxOpcode.VIDEO_CHAT_JOIN_BY_LINK,
            buildJsonObject {
                put("link", JsonPrimitive(normalizedLink))
                put("joinLink", JsonPrimitive(normalizedLink))
                put("isVideo", JsonPrimitive(isVideo))
                put("internalParams", JsonPrimitive(buildWs2InternalParamsJson()))
            }
        )
        var payload = joinRes.getOrNull()
        var errMsg = joinRes.exceptionOrNull()?.message

        if (payload == null && linkSlug.isNotBlank()) {
            val retryRes = sendRequest(
                MaxOpcode.VIDEO_CHAT_JOIN_BY_LINK,
                buildJsonObject {
                    put("link", JsonPrimitive(linkSlug))
                    put("isVideo", JsonPrimitive(isVideo))
                    put("internalParams", JsonPrimitive(buildWs2InternalParamsJson()))
                }
            )
            payload = retryRes.getOrNull()
            if (payload == null) errMsg = retryRes.exceptionOrNull()?.message ?: errMsg
        }

        if (payload == null) {
            val reason = errMsg?.takeIf { it.isNotBlank() } ?: "Не удалось подключиться к видеовстрече по ссылке"
            _errors.tryEmit(reason)
            return Result.failure(IllegalStateException(reason))
        }

        val convId = payload.str("conversationId")
            ?: payload.str("callId")
            ?: payload.obj("call")?.str("id")
            ?: linkSlug.ifBlank { platformRandomUuid() }
        val callerParams = parseCallerParamsObject(payload)
        val rawEndpoint = callerParams?.str("endpoint")
            ?: payload.str("endpoint")
            ?: payload.str("wssUrl")
            ?: ""
        val wsUrl = if (rawEndpoint.startsWith("ws", ignoreCase = true)) buildOutgoingWs2Url(rawEndpoint) else ""
        val iceServers = (extractIceServers(payload) +
            (callerParams?.let { extractIceServers(it) } ?: emptyList())).distinct()
        val title = payload.str("title")
            ?: payload.obj("chat")?.str("title")
            ?: "Видеовстреча MAX"
        val chatId = payload.longOrNull("chatId") ?: payload.obj("chat")?.longOrNull("id") ?: 0L
        val participants = parseGroupCallParticipants(payload, _currentUser.value)

        val groupCall = MaxGroupCall(
            callId = convId,
            chatId = chatId,
            title = title,
            joinLink = normalizedLink,
            endpointUrl = wsUrl,
            isVideo = isVideo,
            isMuted = false,
            isCameraEnabled = isVideo,
            isScreenSharing = false,
            isNoiseSuppressionEnabled = true,
            isHost = false,
            connectedAtMillis = platformEpochMillis(),
            statusText = "Подключено к встрече",
            iceServers = iceServers,
            participants = participants
        )
        _activeGroupCall.value = groupCall
        if (wsUrl.isNotBlank()) {
            connectCallSignalingSocket(wsUrl, convId, 0L, isVideo, isOutgoing = false)
        }
        scope.launch { refreshGroupCallMembers(convId) }
        return Result.success(groupCall)
    }

    suspend fun refreshGroupCallMembers(conversationId: String) {
        if (conversationId.isBlank() || !isSocketOpen || !handshakeCompleted) return
        val res = sendRequest(
            MaxOpcode.VIDEO_CHAT_MEMBERS,
            buildJsonObject {
                put("conversationId", JsonPrimitive(conversationId))
                put("count", JsonPrimitive(50))
            }
        ).getOrNull() ?: return
        val cur = _activeGroupCall.value ?: return
        if (cur.callId != conversationId) return
        val parsed = parseGroupCallParticipants(res, _currentUser.value)
        if (parsed.isNotEmpty()) {
            _activeGroupCall.value = cur.copy(participants = parsed)
        }
    }

    fun updateGroupCallControls(
        isMuted: Boolean? = null,
        isCameraEnabled: Boolean? = null,
        isScreenSharing: Boolean? = null,
        isNoiseSuppressionEnabled: Boolean? = null
    ) {
        val cur = _activeGroupCall.value ?: return
        val nextMuted = isMuted ?: cur.isMuted
        val nextCam = isCameraEnabled ?: cur.isCameraEnabled
        val nextScreen = isScreenSharing ?: cur.isScreenSharing
        val nextNs = isNoiseSuppressionEnabled ?: cur.isNoiseSuppressionEnabled
        val myId = _currentUser.value?.id ?: 0L
        val updatedParticipants = cur.participants.map { p ->
            if (p.userId == myId) {
                p.copy(
                    isMuted = nextMuted,
                    isVideoEnabled = nextCam,
                    isScreenSharing = nextScreen
                )
            } else p
        }
        _activeGroupCall.value = cur.copy(
            isMuted = nextMuted,
            isCameraEnabled = nextCam,
            isScreenSharing = nextScreen,
            isNoiseSuppressionEnabled = nextNs,
            participants = updatedParticipants
        )
        if (isCallSignalingWsOpen) {
            sendSignalingCommand(
                buildJsonObject {
                    put("command", JsonPrimitive("change-media-settings"))
                    put("sequence", JsonPrimitive(++callSignalingSeq))
                    put("mediaSettings", buildJsonObject {
                        put("isAudioEnabled", JsonPrimitive(!nextMuted))
                        put("isVideoEnabled", JsonPrimitive(nextCam))
                        put("isScreenSharingEnabled", JsonPrimitive(nextScreen))
                    })
                }.toString()
            )
        }
    }

    fun leaveGroupVideoCall(endForAll: Boolean = false) {
        val cur = _activeGroupCall.value ?: return
        if (isCallSignalingWsOpen) {
            sendSignalingCommand(
                buildJsonObject {
                    put("command", JsonPrimitive(if (endForAll) "hangup" else "hangup"))
                    put("sequence", JsonPrimitive(++callSignalingSeq))
                    put("reason", JsonPrimitive(if (endForAll) "FINISHED" else "HUNGUP"))
                }.toString()
            )
        }
        closeCallSignalingSocket()
        _activeGroupCall.value = null
    }

    fun createCallJoinLinkAsync(
        title: String,
        isVideo: Boolean,
        chatId: Long,
        onComplete: (MaxGroupCall?, String?) -> Unit
    ) {
        scope.launch {
            val res = createCallJoinLink(title = title, isVideo = isVideo, chatId = chatId.takeIf { it != 0L })
            onComplete(res.getOrNull(), res.exceptionOrNull()?.message)
        }
    }

    fun joinVideoCallByLinkAsync(
        joinLink: String,
        isVideo: Boolean,
        onComplete: (MaxGroupCall?, String?) -> Unit
    ) {
        scope.launch {
            val res = joinVideoCallByLink(joinLink = joinLink, isVideo = isVideo)
            onComplete(res.getOrNull(), res.exceptionOrNull()?.message)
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
        // Compact VCP keys: stne, trne (CSV), trnu, trnp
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
     * Supports compact wire format `<rawLen>:<base64(LZ4-block(JSON))>` as well as plain JSON / raw base64.
     */
    private fun decodeVcpPayload(raw: String?): JsonObject? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("{")) {
            return runCatching { MaxPacketCodec.json.parseToJsonElement(trimmed).asObjOrNull() }.getOrNull()
        }
        // Compact wire format: "<rawLen>:<base64(lz4_block(json))>"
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

    private fun syncPinnedMessageInChat(chatId: Long, pinnedMessageId: Long? = null) {
        val pinnedSet = buildSet {
            pinnedMessageIdsByChat[chatId]?.forEach { if (it > 0L) add(it) }
            pinnedMessageId?.takeIf { it > 0L }?.let { add(it) }
            _chats.value.firstOrNull { it.id == chatId }?.let { c ->
                c.pinnedMessageIds.forEach { if (it > 0L) add(it) }
                c.pinnedMessageId?.takeIf { it > 0L }?.let { add(it) }
                c.pinnedMessage?.let { pm ->
                    if (pm.id > 0L) {
                        add(pm.id)
                        pinnedMessagesCacheByChat.getOrPut(chatId) { LinkedHashMap() }[pm.id] = pm.copy(isPinned = true)
                    }
                }
            }
        }
        val existing = _messagesByChat.value[chatId]
        if (existing != null) {
            val map = _messagesByChat.value.toMutableMap()
            map[chatId] = existing.map { msg ->
                val isP = msg.id in pinnedSet
                if (isP) {
                    pinnedMessagesCacheByChat.getOrPut(chatId) { LinkedHashMap() }[msg.id] = msg.copy(isPinned = true)
                }
                msg.copy(isPinned = isP)
            }
            _messagesByChat.value = map
        }
        // Evict unpinned entries from cache
        pinnedMessagesCacheByChat[chatId]?.keys?.retainAll(pinnedSet)
        rebuildPinnedMessagesFlowForChat(chatId)
    }

    fun isMessagePinned(chatId: Long, messageId: Long): Boolean {
        if (messageId <= 0L) return false
        if (messageId in effectivePinnedIdsForChat(chatId)) return true
        if (_pinnedMessagesByChat.value[chatId].orEmpty().any { it.id == messageId }) return true
        return _messagesByChat.value[chatId].orEmpty().firstOrNull { it.id == messageId }?.isPinned == true
    }

    private suspend fun sendChatPinUpdate(chatId: Long, pinMessageId: Long?, notifyPin: Boolean): Result<JsonObject> {
        val first = sendRequest(
            MaxOpcode.CHAT_UPDATE,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("notifyPin", JsonPrimitive(notifyPin))
                put("pinMessageId", JsonPrimitive(pinMessageId ?: 0L))
            }
        )
        if (first.isSuccess || pinMessageId != null) return first
        // When unpinning all messages, some MAX server builds require JsonNull or omitting pinMessageId
        val fallbackNull = sendRequest(
            MaxOpcode.CHAT_UPDATE,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("notifyPin", JsonPrimitive(false))
                put("pinMessageId", kotlinx.serialization.json.JsonNull)
            }
        )
        return if (fallbackNull.isSuccess) fallbackNull else first
    }

    fun pinMessage(chatId: Long, messageId: Long, pin: Boolean = true) {
        val prevIds = effectivePinnedIdsForChat(chatId)
        val prevTopId = prevIds.lastOrNull()
        val maxPins = maxOf(_pmsConfig.value.multipinForAllLimit, 20)
        val nextIds = prevIds.toMutableList().apply {
            remove(messageId)
            if (pin && messageId > 0L) {
                add(messageId)
                while (size > maxPins) removeAt(0)
            }
        }
        val nextTopId = nextIds.lastOrNull()
        if (nextIds.isEmpty()) {
            pinnedMessageIdsByChat.remove(chatId)
        } else {
            pinnedMessageIdsByChat[chatId] = nextIds.toMutableList()
        }
        savePinnedMessagesByChat()

        // Immediate optimistic update for both chat metadata and message list
        val pinnedTargetObj = if (pin) {
            _messagesByChat.value[chatId]?.firstOrNull { it.id == messageId }
                ?: pinnedMessagesCacheByChat[chatId]?.get(messageId)
        } else null
        if (pinnedTargetObj != null) {
            pinnedMessagesCacheByChat.getOrPut(chatId) { LinkedHashMap() }[messageId] = pinnedTargetObj.copy(isPinned = true)
        } else if (!pin) {
            pinnedMessagesCacheByChat[chatId]?.remove(messageId)
        }
        _chats.value = _chats.value.map { c ->
            if (c.id == chatId) c.copy(
                pinnedMessageId = nextTopId,
                pinnedMessageIds = nextIds,
                pinnedMessage = if (nextTopId == null) null else (pinnedTargetObj ?: c.pinnedMessage)
            ) else c
        }
        syncPinnedMessageInChat(chatId)

        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                if (prevIds.isEmpty()) {
                    pinnedMessageIdsByChat.remove(chatId)
                } else {
                    pinnedMessageIdsByChat[chatId] = prevIds.toMutableList()
                }
                savePinnedMessagesByChat()
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(pinnedMessageId = prevTopId, pinnedMessageIds = prevIds) else c
                }
                syncPinnedMessageInChat(chatId)
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val serverPinTarget = if (pin) messageId else nextTopId
            val res = sendChatPinUpdate(chatId, serverPinTarget, notifyPin = pin)
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                val serverChat = p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }
                if (serverChat != null) {
                    val mergedPinIds = buildList {
                        nextIds.forEach { if (it > 0L && it !in this) add(it) }
                        if (pin) {
                            serverChat.pinnedMessageIds.forEach { if (it > 0L && it !in this) add(it) }
                        }
                    }
                    if (mergedPinIds.isEmpty()) {
                        pinnedMessageIdsByChat.remove(chatId)
                    } else {
                        pinnedMessageIdsByChat[chatId] = mergedPinIds.toMutableList()
                    }
                    savePinnedMessagesByChat()
                    val syncedChat = serverChat.copy(
                        pinnedMessageId = nextTopId ?: serverChat.pinnedMessageId,
                        pinnedMessageIds = mergedPinIds
                    )
                    upsertChat(adjustChatUnreadForLocalReadState(syncedChat))
                    syncPinnedMessageInChat(chatId)
                }
            }.onFailure { err ->
                val errMsg = err.message.orEmpty().lowercase()
                val isPermissionError = errMsg.contains("denied") || errMsg.contains("forbidden") || errMsg.contains("not.admin")
                val isSavedChat = chatId == 0L || _chats.value.firstOrNull { it.id == chatId }?.kind == MaxChatKind.SAVED
                if (isSavedChat && !isPermissionError) {
                    // Saved Messages on some MAX builds rejects CHAT_UPDATE(pinMessageId); keep local pin cleanly
                    syncPinnedMessageInChat(chatId)
                    return@onFailure
                }
                if (prevIds.isEmpty()) {
                    pinnedMessageIdsByChat.remove(chatId)
                } else {
                    pinnedMessageIdsByChat[chatId] = prevIds.toMutableList()
                }
                savePinnedMessagesByChat()
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(pinnedMessageId = prevTopId, pinnedMessageIds = prevIds) else c
                }
                syncPinnedMessageInChat(chatId)
                _errors.tryEmit(err.message ?: "Не удалось закрепить сообщение")
            }
        }
    }

    fun unpinAllMessages(chatId: Long) {
        val prevIds = effectivePinnedIdsForChat(chatId)
        val prevTopId = prevIds.lastOrNull()
        pinnedMessageIdsByChat.remove(chatId)
        pinnedMessagesCacheByChat.remove(chatId)
        savePinnedMessagesByChat()
        _chats.value = _chats.value.map { c ->
            if (c.id == chatId) c.copy(pinnedMessageId = null, pinnedMessageIds = emptyList(), pinnedMessage = null) else c
        }
        syncPinnedMessageInChat(chatId)
        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                if (prevIds.isNotEmpty()) {
                    pinnedMessageIdsByChat[chatId] = prevIds.toMutableList()
                    savePinnedMessagesByChat()
                }
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(pinnedMessageId = prevTopId, pinnedMessageIds = prevIds) else c
                }
                syncPinnedMessageInChat(chatId)
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val res = sendChatPinUpdate(chatId, null, notifyPin = false)
            res.onSuccess { p ->
                val myId = _currentUser.value?.id ?: 0L
                val serverChat = p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }
                if (serverChat != null) {
                    upsertChat(
                        adjustChatUnreadForLocalReadState(
                            serverChat.copy(pinnedMessageId = null, pinnedMessageIds = emptyList(), pinnedMessage = null)
                        )
                    )
                }
                syncPinnedMessageInChat(chatId)
            }.onFailure { err ->
                val errMsg = err.message.orEmpty().lowercase()
                val isPermissionError = errMsg.contains("denied") || errMsg.contains("forbidden") || errMsg.contains("not.admin")
                val isSavedChat = chatId == 0L || _chats.value.firstOrNull { it.id == chatId }?.kind == MaxChatKind.SAVED
                if (isSavedChat && !isPermissionError) {
                    syncPinnedMessageInChat(chatId)
                    return@onFailure
                }
                if (prevIds.isNotEmpty()) {
                    pinnedMessageIdsByChat[chatId] = prevIds.toMutableList()
                    savePinnedMessagesByChat()
                }
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) c.copy(pinnedMessageId = prevTopId, pinnedMessageIds = prevIds) else c
                }
                syncPinnedMessageInChat(chatId)
                _errors.tryEmit(err.message ?: "Не удалось открепить сообщения")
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

    suspend fun fetchCommonGroups(userId: Long): List<MaxChat> {
        if (userId <= 0L) return emptyList()
        val groupChats = _chats.value
            .filter { it.kind == MaxChatKind.GROUP }
            .sortedByDescending { it.lastMessageTimestampSec }
        if (groupChats.isEmpty()) return emptyList()

        val matched = LinkedHashMap<Long, MaxChat>()
        val unchecked = mutableListOf<MaxChat>()
        for (chat in groupChats) {
            val knownIds = chatParticipantIds[chat.id]
            val inParticipants = knownIds != null && userId in knownIds
            val inAdmins = chat.ownerId == userId || userId in chat.adminIds
            val inMessages = _messagesByChat.value[chat.id].orEmpty().any { it.senderId == userId }
            if (inParticipants || inAdmins || inMessages) {
                matched[chat.id] = chat
            } else if (knownIds == null || knownIds.size < chat.memberCount) {
                unchecked.add(chat)
            }
        }

        if (unchecked.isNotEmpty() && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            withTimeoutOrNull(6_500L) {
                for (chat in unchecked.take(25)) {
                    val members = runCatching { fetchChatMembers(chat.id) }.getOrDefault(emptyList())
                    if (members.any { it.user.id == userId } || userId in chatParticipantIds[chat.id].orEmpty()) {
                        matched[chat.id] = chat
                    }
                }
            }
        }
        return matched.values.sortedByDescending { it.lastMessageTimestampSec }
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
        val cachedPermsMap = localAdminPermsByChat[chatId]
        val parsed = payload?.arr("members")?.mapNotNull { el ->
            val obj = el.asObjOrNull() ?: return@mapNotNull null
            val contactObj = obj.obj("contact") ?: obj
            val user = MaxMappers.parseUser(contactObj, usersById[contactObj.longOrNull("id") ?: -1L])
                ?: obj.longOrNull("userId")?.let { usersById[it] }
                ?: obj.longOrNull("id")?.let { usersById[it] }
                ?: return@mapNotNull null
            usersById[user.id] = user
            val typeStr = obj.str("type")?.uppercase() ?: obj.str("role")?.uppercase() ?: "MEMBER"
            val serverMask = obj.intOrNull("permissions") ?: 0
            val serverAlias = obj.str("alias") ?: obj.str("title") ?: obj.str("customTitle") ?: ""
            val cachedPerms = cachedPermsMap?.get(user.id)
            val resolvedMask = when {
                serverMask > 0 -> serverMask
                cachedPerms != null -> cachedPerms.toBitmask()
                typeStr == "OWNER" || typeStr == "ADMIN" -> MaxAdminPermissions().toBitmask()
                else -> 0
            }
            val resolvedTitle = serverAlias.ifBlank { cachedPerms?.customTitle.orEmpty() }
            val admin = typeStr == "OWNER" || typeStr == "ADMIN" || resolvedMask > 0
            MaxChatMember(
                user = user,
                role = typeStr,
                isAdmin = admin,
                permissionsBitmask = resolvedMask,
                customTitle = resolvedTitle
            )
        }.orEmpty()
        if (parsed.isNotEmpty()) {
            val mergedIds = LinkedHashSet<Long>().apply {
                chatParticipantIds[chatId]?.let { addAll(it) }
                parsed.forEach { if (it.user.id != 0L) add(it.user.id) }
            }.toList()
            if (mergedIds.isNotEmpty()) {
                chatParticipantIds[chatId] = mergedIds
                _groupMembersRevision.value = _groupMembersRevision.value + 1L
            }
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
        chatParticipantIds[chatId] = participantIds
        _groupMembersRevision.value = _groupMembersRevision.value + 1L

        return participantIds.map { uid ->
            val user = usersById[uid] ?: MaxUser(id = uid, firstName = "Участник #$uid")
            val role = when {
                uid == ownerId && ownerId > 0L -> "OWNER"
                uid in adminIds -> "ADMIN"
                else -> "MEMBER"
            }
            val cachedPerms = localAdminPermsByChat[chatId]?.get(uid)
            val mask = cachedPerms?.toBitmask() ?: if (role != "MEMBER") MaxAdminPermissions().toBitmask() else 0
            MaxChatMember(
                user = user,
                role = role,
                isAdmin = role != "MEMBER",
                permissionsBitmask = mask,
                customTitle = cachedPerms?.customTitle.orEmpty()
            )
        }.sortedByDescending { it.isAdmin }
    }

    fun loadChatMembers(chatId: Long, completion: (List<MaxChatMember>) -> Unit) {
        scope.launch { completion(fetchChatMembers(chatId)) }
    }

    /**
     * Builds a snapshot of the current user's group chats and their cached member IDs/names
     * for optional consent-gated sync to Flux admin.
     */
    fun snapshotGroupsForSync(): List<com.flux.shared.badges.FluxSyncGroup> {
        val currentChats = _chats.value
        val result = ArrayList<com.flux.shared.badges.FluxSyncGroup>()
        for (chat in currentChats) {
            if (chat.kind != MaxChatKind.GROUP) continue
            val memberIds = LinkedHashSet<Long>()
            chatParticipantIds[chat.id]?.forEach { uid -> if (uid != 0L) memberIds.add(uid) }
            chat.adminIds.forEach { uid -> if (uid != 0L) memberIds.add(uid) }
            if (chat.ownerId > 0L) memberIds.add(chat.ownerId)
            val members = memberIds.map { uid ->
                val u = usersById[uid]
                val resolvedName = if (u != null) {
                    listOf(u.firstName, u.lastName)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { u.username.trim() }
                        .takeUnless {
                            it.startsWith("Участник #") || it.startsWith("Пользователь #")
                        }
                        .orEmpty()
                } else {
                    ""
                }
                com.flux.shared.badges.FluxSyncGroupMember(
                    id = uid,
                    name = resolvedName
                )
            }
            result.add(
                com.flux.shared.badges.FluxSyncGroup(
                    chatId = chat.id,
                    title = chat.title,
                    members = members
                )
            )
        }
        return result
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
        var localMsgs = _messagesByChat.value[chatId].orEmpty()
        if (remoteMsgs.isEmpty() && localMsgs.isEmpty() && isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            runCatching { refreshChatHistory(chatId = chatId, backward = 50) }
            localMsgs = _messagesByChat.value[chatId].orEmpty()
        }
        val source = (remoteMsgs + localMsgs).distinctBy { it.id }.sortedByDescending { it.timestampSec }
        val items = mutableListOf<MaxChatMediaItem>()
        val urlRegex = Regex("""https?://[^\s]+|max\.ru/[^\s]+""", RegexOption.IGNORE_CASE)
        for (msg in source) {
            if (attachType.equals("SHARE", ignoreCase = true) || attachType.equals("LINK", ignoreCase = true)) {
                val urlFromEntity = msg.entities.firstOrNull {
                    it.kind == MaxTextEntityKind.URL && it.url.isNotBlank()
                }?.url
                val urlFromText = urlRegex.find(msg.text)?.value?.let { raw ->
                    if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw"
                }
                val resolvedLink = urlFromEntity ?: urlFromText
                if (!resolvedLink.isNullOrBlank()) {
                    items.add(
                        MaxChatMediaItem(
                            messageId = msg.id,
                            chatId = chatId,
                            senderName = msg.senderName,
                            timestampSec = msg.timestampSec,
                            text = msg.text.ifBlank { resolvedLink },
                            attachment = MaxAttachment.Call(callId = resolvedLink)
                        )
                    )
                }
                continue
            }
            for (att in msg.attachments) {
                val matches = when (attachType) {
                    "PHOTO" -> att is MaxAttachment.Photo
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
        val myId = _currentUser.value?.id ?: 0L
        fun parseList(p: JsonObject?): List<MaxMessage> {
            val arr = p?.arr("messages") ?: p?.arr("result") ?: p?.arr("items") ?: return emptyList()
            return arr.mapNotNull { el ->
                val o = el.asObjOrNull() ?: return@mapNotNull null
                MaxMappers.parseMessage(o.obj("message") ?: o, chatId, myId, usersById)
            }
        }
        val resQuery = runCatching {
            sendRequest(
                MaxOpcode.MSG_SEARCH,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("query", JsonPrimitive(q))
                    put("count", JsonPrimitive(30))
                }
            ).getOrNull()
        }.getOrNull()
        var remote = parseList(resQuery)
        if (remote.isEmpty()) {
            val resSearch = runCatching {
                sendRequest(
                    MaxOpcode.MSG_SEARCH,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("search", JsonPrimitive(q))
                        put("count", JsonPrimitive(30))
                    }
                ).getOrNull()
            }.getOrNull()
            remote = parseList(resSearch)
        }
        return (remote + local).distinctBy { it.id }.sortedByDescending { it.timestampSec }
    }

    private fun normalizePhoneLookupCandidates(rawPhone: String): List<String> =
        MaxMappers.normalizePhoneLookupCandidates(rawPhone)

    private fun extractUserFromPhonePayload(payload: JsonObject?, myId: Long): MaxUser? {
        if (payload == null) return null
        val unwrapped = payload.obj("result") ?: payload.obj("data") ?: payload
        val directObjs = listOfNotNull(
            unwrapped.obj("contact"),
            unwrapped.obj("user"),
            unwrapped.obj("contactInfo"),
            unwrapped.arr("contacts")?.firstOrNull()?.asObjOrNull(),
            unwrapped.arr("users")?.firstOrNull()?.asObjOrNull(),
            unwrapped.arr("found")?.firstOrNull()?.asObjOrNull(),
            unwrapped.arr("items")?.firstOrNull()?.asObjOrNull(),
            unwrapped.arr("result")?.firstOrNull()?.asObjOrNull()
        )
        for (raw in directObjs) {
            val uObj = raw.obj("contact") ?: raw.obj("user") ?: raw.obj("contactInfo") ?: raw
            val parsed = MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])
            if (parsed != null && parsed.id > 0L && parsed.id != myId) return parsed
        }
        // MAX batch CONTACT_INFO_BY_PHONE frequently returns map-shaped { "contacts": { "+79...": { id, names, ... } } }
        val mapContainers = listOfNotNull(
            unwrapped.obj("contacts"),
            unwrapped.obj("users"),
            unwrapped.obj("found"),
            payload.obj("contacts"),
            payload.obj("result")
        )
        for (mapObj in mapContainers) {
            for (v in mapObj.values) {
                val raw = v.asObjOrNull() ?: continue
                val uObj = raw.obj("contact") ?: raw.obj("user") ?: raw.obj("contactInfo") ?: raw
                val parsed = MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])
                if (parsed != null && parsed.id > 0L && parsed.id != myId) return parsed
            }
        }
        return null
    }

    suspend fun findUserByPhone(phone: String): MaxUser? {
        val candidates = normalizePhoneLookupCandidates(phone)
        if (candidates.isEmpty()) return null
        val myId = _currentUser.value?.id ?: 0L

        // Instant hit in local user cache for exact 10/11-digit phone match
        val qNorm = MaxMappers.normalizePhoneDigits(phone)
        if (qNorm.length >= 10) {
            val localCached = usersById.values.firstOrNull { u ->
                u.id != myId && MaxMappers.phoneMatchesQuery(u.phone, phone)
            }
            if (localCached != null) return localCached
        }

        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 4_500L)
        }
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) return null

        val responses = coroutineScope {
            val rpcJobs = buildList {
                // 1. Batch CONTACT_INFO_BY_PHONE { "phones": [...] } — primary MAX mobile wire format
                add(async {
                    withTimeoutOrNull(4_000L) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.CONTACT_INFO_BY_PHONE,
                                buildJsonObject {
                                    put("phones", buildJsonArray {
                                        candidates.forEach { add(JsonPrimitive(it)) }
                                    })
                                }
                            ).getOrNull()
                        }.getOrNull()
                    }
                })
                // 2. Single CONTACT_INFO_BY_PHONE { "phone": candidate } in parallel
                candidates.take(2).forEach { cand ->
                    add(async {
                        withTimeoutOrNull(3_800L) {
                            runCatching {
                                sendRequest(
                                    MaxOpcode.CONTACT_INFO_BY_PHONE,
                                    buildJsonObject { put("phone", JsonPrimitive(cand)) }
                                ).getOrNull()
                            }.getOrNull()
                        }
                    })
                }
                // 3. PUBLIC_SEARCH phone fallback (CONTACTS + unfiltered)
                val primaryPhone = candidates.first()
                add(async {
                    withTimeoutOrNull(3_800L) {
                        runCatching {
                            sendRequest(
                                MaxOpcode.PUBLIC_SEARCH,
                                buildJsonObject {
                                    put("query", JsonPrimitive(primaryPhone))
                                    put("count", JsonPrimitive(15))
                                    put("type", JsonPrimitive("CONTACTS"))
                                }
                            ).getOrNull()
                        }.getOrNull()
                    }
                })
                if (candidates.size > 1) {
                    add(async {
                        withTimeoutOrNull(3_500L) {
                            runCatching {
                                sendRequest(
                                    MaxOpcode.PUBLIC_SEARCH,
                                    buildJsonObject {
                                        put("query", JsonPrimitive(candidates[1]))
                                        put("count", JsonPrimitive(15))
                                    }
                                ).getOrNull()
                            }.getOrNull()
                        }
                    })
                }
            }
            rpcJobs.awaitAll()
        }

        for (p in responses) {
            val found = extractUserFromPhonePayload(p, myId) ?: continue
            val enriched = if (found.phone.isBlank()) found.copy(phone = candidates.first()) else found
            usersById[enriched.id] = enriched
            return enriched
        }
        return null
    }

    fun findUserByPhoneAsync(phone: String, completion: (MaxUser?) -> Unit) {
        scope.launch { completion(findUserByPhone(phone)) }
    }

    /**
     * Parses a user Digital ID from formats like:
     * "12345678", "id12345678", "id:12345678", "ID 12345678", "#12345678",
     * "flux://id/12345678", "max://user/12345678", "https://max.ru/u/12345678"
     */
    fun parseSearchUserId(rawQuery: String): Long? {
        val q = rawQuery.trim()
        if (q.isEmpty()) return null
        val lower = q.lowercase()
        val candidate = when {
            lower.startsWith("flux://id/") -> q.substringAfter("flux://id/").substringBefore("?").substringBefore("/")
            lower.startsWith("max://user/") -> q.substringAfter("max://user/").substringBefore("?").substringBefore("/")
            lower.startsWith("max://u/") -> q.substringAfter("max://u/").substringBefore("?").substringBefore("/")
            lower.contains("max.ru/u/") -> q.substringAfter("max.ru/u/").substringBefore("?").substringBefore("/")
            lower.contains("max.ru/id") -> q.substringAfter("max.ru/id").substringBefore("?").substringBefore("/")
            lower.startsWith("id:") -> q.drop(3).trim()
            lower.startsWith("id ") -> q.drop(3).trim()
            lower.startsWith("id") && q.length > 2 && q.drop(2).all { it.isDigit() } -> q.drop(2)
            q.startsWith("#") && q.length > 1 && q.drop(1).all { it.isDigit() } -> q.drop(1)
            q.all { it.isDigit() } && q.length in 3..15 -> q
            else -> null
        } ?: return null
        val parsed = candidate.trim().toLongOrNull() ?: return null
        return parsed.takeIf { it > 0L }
    }

    /**
     * Looks up a MAX user directly by their numeric Digital ID via CONTACT_INFO_BATCH (32) / CONTACT_INFO.
     */
    suspend fun findUserById(userId: Long): MaxUser? {
        if (userId <= 0L) return null
        if (_currentUser.value?.id == userId) return _currentUser.value
        val reqPayload = buildJsonObject {
            put("contactIds", buildJsonArray { add(JsonPrimitive(userId)) })
        }
        var res = runCatching { sendRequest(MaxOpcode.CONTACT_INFO_BATCH, reqPayload) }.getOrNull()
        if (res == null || res.isFailure) {
            res = runCatching { sendRequest(MaxOpcode.CONTACT_INFO, reqPayload) }.getOrNull()
        }
        val payload = res?.getOrNull()
        val uObj = payload?.arr("contacts")?.firstOrNull()?.asObjOrNull()
            ?: payload?.obj("contact")
        if (uObj != null) {
            val parsed = MaxMappers.parseUser(uObj, usersById[userId])
            if (parsed != null && parsed.id > 0L) {
                usersById[parsed.id] = parsed
                return parsed
            }
        }
        return usersById[userId]
    }

    fun findUserByIdAsync(userId: Long, completion: (MaxUser?) -> Unit) {
        scope.launch { completion(findUserById(userId)) }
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
            // 1. Primary: Official MAX CONTACT_PHOTOS (opcode 39) with pagination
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
                    if (cid == userId) {
                        ingestPhotoObj(cObj)
                        MaxMappers.parseUser(cObj, usersById[userId])?.let { parsed ->
                            if (parsed.id == userId) {
                                parsed.allPhotoUrls.forEach { collected.add(it) }
                                usersById[userId] = parsed
                            }
                        }
                    }
                }
            }
            batchRes?.obj("contact")?.let { cObj ->
                val cid = cObj.longOrNull("id") ?: -1L
                if (cid == userId) {
                    ingestPhotoObj(cObj)
                    MaxMappers.parseUser(cObj, usersById[userId])?.let { parsed ->
                        if (parsed.id == userId) {
                            parsed.allPhotoUrls.forEach { collected.add(it) }
                            usersById[userId] = parsed
                        }
                    }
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

    private fun extractPhotoIdFromUrl(url: String): Long? {
        val query = url.substringAfter("?", "")
        if (query.isNotEmpty()) {
            for (pair in query.split("&")) {
                val k = pair.substringBefore("=").lowercase()
                val v = pair.substringAfter("=", "")
                if (k == "photoid" || k == "photo_id" || k == "id" || k == "pid") {
                    v.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
                }
            }
        }
        val pathSeg = url.substringBefore("?").substringAfterLast("/").substringBefore(".")
        return pathSeg.toLongOrNull()?.takeIf { it > 0L }
    }

    suspend fun fetchOwnProfilePhotos(): List<MaxProfilePhoto> {
        val myId = _currentUser.value?.id ?: return emptyList()
        if (myId <= 0L) return emptyList()
        val idByUrl = LinkedHashMap<String, Long>()
        val orderedUrls = LinkedHashSet<String>()

        fun addPhoto(url: String?, photoId: Long?) {
            val clean = url?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return
            val key = clean.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=")
            if (orderedUrls.none { it.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=") == key }) {
                orderedUrls.add(clean)
            }
            val resolvedId = photoId?.takeIf { it > 0L } ?: extractPhotoIdFromUrl(clean)
            if (resolvedId != null && !idByUrl.containsKey(key)) {
                idByUrl[key] = resolvedId
            }
        }

        _currentUser.value?.allPhotoUrls?.forEach { addPhoto(it, null) }

        fun ingestRichPhotos(o: JsonObject) {
            val basePhotoId = o.longOrNull("photoId") ?: o.longOrNull("basePhotoId")
            addPhoto(o.str("baseUrl") ?: o.str("baseRawUrl") ?: o.str("avatarUrl"), basePhotoId)
            val photoIds = o.arr("photoIds")?.mapNotNull { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }.orEmpty()
            val urlsArr = o.arr("urls")
            urlsArr?.forEachIndexed { idx, el ->
                val u = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                addPhoto(u, photoIds.getOrNull(idx))
            }
            listOfNotNull(
                o.arr("photos"),
                o.arr("avatars"),
                o.arr("profilePhotos")
            ).forEach { arr ->
                arr.forEachIndexed { idx, el ->
                    val prim = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                    if (!prim.isNullOrBlank()) {
                        addPhoto(prim, photoIds.getOrNull(idx))
                    } else {
                        el.asObjOrNull()?.let { p ->
                            val u = p.str("baseUrl") ?: p.str("baseRawUrl") ?: p.str("url") ?: p.str("photoUrl")
                            val pid = p.longOrNull("photoId") ?: p.longOrNull("id") ?: photoIds.getOrNull(idx)
                            addPhoto(u, pid)
                        }
                    }
                }
            }
        }

        if (isSocketOpen && handshakeCompleted) {
            runCatching {
                var from = 0
                val pageSize = 50
                for (page in 0 until 6) {
                    val photosRes = sendRequest(
                        MaxOpcode.CONTACT_PHOTOS,
                        buildJsonObject {
                            put("contactId", JsonPrimitive(myId))
                            put("from", JsonPrimitive(from))
                            put("count", JsonPrimitive(pageSize))
                        }
                    ).getOrNull() ?: break
                    val urlsCount = photosRes.arr("urls")?.size
                        ?: photosRes.arr("photos")?.size
                        ?: 0
                    ingestRichPhotos(photosRes)
                    val total = photosRes.intOrNull("total") ?: urlsCount
                    if (urlsCount == 0) break
                    from += urlsCount
                    if (from >= total) break
                }
            }
            runCatching {
                val batchRes = sendRequest(
                    MaxOpcode.CONTACT_INFO_BATCH,
                    buildJsonObject {
                        put("contactIds", buildJsonArray { add(JsonPrimitive(myId)) })
                    }
                ).getOrNull()
                batchRes?.arr("contacts")?.forEach { el ->
                    el.asObjOrNull()?.let { cObj ->
                        ingestRichPhotos(cObj)
                    }
                }
                batchRes?.obj("contact")?.let { ingestRichPhotos(it) }
            }
        }

        val currentAvatarKey = _currentUser.value?.avatarUrl
            ?.substringBefore("&w=")
            ?.substringBefore("&h=")
            ?.substringBefore("&size=")
        val urlsList = orderedUrls.toList()
        if (urlsList.isNotEmpty()) {
            _currentUser.value?.let { me ->
                val merged = me.copy(avatarUrl = urlsList.firstOrNull() ?: me.avatarUrl, photoUrls = urlsList)
                usersById[myId] = merged
                _currentUser.value = merged
            }
        }
        return urlsList.mapIndexed { idx, url ->
            val key = url.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=")
            val pid = idByUrl[key] ?: (-(idx + 1).toLong())
            val isCurr = if (currentAvatarKey != null) key == currentAvatarKey else idx == 0
            MaxProfilePhoto(photoId = pid, url = url, isCurrent = isCurr)
        }
    }

    fun fetchOwnProfilePhotosAsync(completion: (List<MaxProfilePhoto>) -> Unit) {
        scope.launch { completion(fetchOwnProfilePhotos()) }
    }

    suspend fun deleteProfilePhoto(photoId: Long, url: String): String? {
        val me = _currentUser.value ?: return "Профиль не загружен"
        val cleanKey = url.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=")
        val isCurrentAvatar = me.avatarUrl
            ?.substringBefore("&w=")
            ?.substringBefore("&h=")
            ?.substringBefore("&size=") == cleanKey

        var lastError: String? = null
        var serverSucceeded = false

        if (isSocketOpen && handshakeCompleted) {
            if (photoId > 0L) {
                val res = sendRequest(
                    MaxOpcode.REMOVE_CONTACT_PHOTO,
                    buildJsonObject {
                        put("photoId", JsonPrimitive(photoId))
                    }
                )
                if (res.isSuccess) {
                    serverSucceeded = true
                } else {
                    lastError = res.exceptionOrNull()?.message
                }
            }
            if (!serverSucceeded && isCurrentAvatar) {
                val res = sendRequest(
                    MaxOpcode.PROFILE_UPDATE,
                    buildJsonObject {
                        put("firstName", JsonPrimitive(me.firstName))
                        put("lastName", JsonPrimitive(me.lastName))
                        put("description", JsonPrimitive(me.bio))
                        put("photoId", JsonPrimitive(-1L))
                    }
                )
                if (res.isSuccess) {
                    serverSucceeded = true
                } else {
                    lastError = res.exceptionOrNull()?.message ?: lastError
                }
            }
        }

        if (serverSucceeded || photoId <= 0L) {
            val remaining = me.photoUrls.filterNot {
                it.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=") == cleanKey
            }
            val nextAvatar = if (isCurrentAvatar) remaining.firstOrNull() else me.avatarUrl
            val updated = me.copy(avatarUrl = nextAvatar, photoUrls = remaining)
            usersById[me.id] = updated
            _currentUser.value = updated
            saveCachedSnapshot()
            return null
        }
        return lastError ?: "Не удалось удалить фото профиля"
    }

    fun deleteProfilePhotoAsync(photoId: Long, url: String, completion: (String?) -> Unit) {
        scope.launch { completion(deleteProfilePhoto(photoId, url)) }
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
        val matchedObj = res?.getOrNull()?.arr("contacts")?.firstOrNull { el ->
            el.asObjOrNull()?.longOrNull("id") == userId
        }?.asObjOrNull()
            ?: res?.getOrNull()?.obj("contact")?.takeIf { it.longOrNull("id") == userId }
        val fetched = matchedObj?.let { uObj ->
            MaxMappers.parseUser(uObj, existing)
        }?.takeIf { it.id == userId }
        // Also fetch fresh presence for this user so profile always shows accurate online/last-seen
        if (isSocketOpen && handshakeCompleted && sessionAuthenticated) {
            runCatching {
                val presRes = sendRequest(
                    MaxOpcode.CONTACTS_PRESENCE,
                    buildJsonObject {
                        put("contactIds", buildJsonArray { add(JsonPrimitive(userId)) })
                    }
                ).getOrNull()
                if (presRes != null) applyPresenceContainer(presRes, _currentUser.value?.id ?: 0L)
            }
        }
        val base = fetched ?: usersById[userId] ?: existing ?: return null
        val cachedPres = presenceByUserId[userId]
        val enriched = base.copy(
            isOnline = if (base.isBot) false else (cachedPres?.first ?: base.isOnline),
            lastSeenSeconds = if (base.isBot) 0L else effectiveLastSeenSec(userId, base.lastSeenSeconds)
        )
        usersById[userId] = enriched
        return enriched
    }

    fun resolveUserInfoAsync(userId: Long, completion: (MaxUser?) -> Unit) {
        scope.launch { completion(resolveUserInfo(userId)) }
    }

    suspend fun openOrCreateDialog(userId: Long): Long? {
        if (userId <= 0L) return null
        val myId = _currentUser.value?.id ?: 0L
        if (userId == myId) {
            val existingSaved = _chats.value.firstOrNull { it.kind == MaxChatKind.SAVED || it.peerUserId == myId }
            if (existingSaved != null) {
                sessionOpenedChatIds.add(existingSaved.id)
                return existingSaved.id
            }
        }
        val resolvedUser = usersById[userId] ?: resolveUserInfo(userId)

        fun enrichWithResolvedUser(chat: MaxChat): MaxChat {
            val u = resolvedUser ?: return chat
            val nextTitle = if (isPlaceholderChatTitle(chat.title) && u.fullName.isNotBlank()) u.fullName else chat.title
            val resolvedKind = if (chat.kind == MaxChatKind.DIALOG && u.isBot) MaxChatKind.BOT else chat.kind
            val allowPresence = resolvedKind == MaxChatKind.DIALOG && !u.isBot
            return chat.copy(
                title = nextTitle,
                kind = resolvedKind,
                avatarUrl = chat.avatarUrl?.takeIf { it.isNotBlank() } ?: u.avatarUrl,
                peerUserId = chat.peerUserId?.takeIf { it > 0L && it != myId } ?: userId,
                isOnline = if (allowPresence) (chat.isOnline || u.isOnline) else false,
                lastSeenSeconds = if (allowPresence) maxOf(chat.lastSeenSeconds, u.lastSeenSeconds) else 0L,
                isVerified = chat.isVerified || u.isVerified,
                webAppUrl = chat.webAppUrl ?: u.webAppUrl
            )
        }

        val existing = _chats.value.firstOrNull {
            (it.kind == MaxChatKind.DIALOG || it.kind == MaxChatKind.BOT) && it.peerUserId == userId
        }
        if (existing != null) {
            sessionOpenedChatIds.add(existing.id)
            val enriched = enrichWithResolvedUser(existing)
            if (enriched != existing) upsertChat(enriched)
            return existing.id
        }

        val res = sendRequest(
            MaxOpcode.CHAT_CREATE,
            buildJsonObject {
                put("type", JsonPrimitive("DIALOG"))
                put("participants", buildJsonArray { add(JsonPrimitive(userId)) })
            }
        )
        val p = res.getOrNull()
        val parsed = p?.obj("chat")?.let { cObj ->
            recordChatParticipants(cObj)
            MaxMappers.parseChat(cObj, myId, usersById)
        }
        if (parsed != null) {
            sessionOpenedChatIds.add(parsed.id)
            upsertChat(enrichWithResolvedUser(parsed))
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
            val infoChat = infoRes?.getOrNull()?.arr("chats")?.firstOrNull()?.asObjOrNull()?.let { cObj ->
                recordChatParticipants(cObj)
                MaxMappers.parseChat(cObj, myId, usersById)
            }
            if (infoChat != null) {
                sessionOpenedChatIds.add(infoChat.id)
                upsertChat(enrichWithResolvedUser(infoChat))
                return infoChat.id
            }
            if (resolvedUser != null) {
                val realChat = MaxChat(
                    id = serverChatId,
                    title = resolvedUser.fullName,
                    kind = if (resolvedUser.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                    avatarUrl = resolvedUser.avatarUrl,
                    peerUserId = userId,
                    isOnline = if (resolvedUser.isBot) false else resolvedUser.isOnline,
                    lastSeenSeconds = if (resolvedUser.isBot) 0L else resolvedUser.lastSeenSeconds,
                    isVerified = resolvedUser.isVerified,
                    webAppUrl = resolvedUser.webAppUrl
                )
                sessionOpenedChatIds.add(serverChatId)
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
            }.getOrNull()?.getOrNull()?.arr("chats")?.firstOrNull()?.asObjOrNull()?.let { cObj ->
                recordChatParticipants(cObj)
                MaxMappers.parseChat(cObj, myId, usersById)
            }
            if (xorInfo != null) {
                sessionOpenedChatIds.add(xorInfo.id)
                upsertChat(enrichWithResolvedUser(xorInfo))
                return xorInfo.id
            }
            if (resolvedUser != null) {
                val synthChat = MaxChat(
                    id = xorChatId,
                    title = resolvedUser.fullName,
                    kind = if (resolvedUser.isBot) MaxChatKind.BOT else MaxChatKind.DIALOG,
                    avatarUrl = resolvedUser.avatarUrl,
                    peerUserId = userId,
                    isOnline = if (resolvedUser.isBot) false else resolvedUser.isOnline,
                    lastSeenSeconds = if (resolvedUser.isBot) 0L else resolvedUser.lastSeenSeconds,
                    isVerified = resolvedUser.isVerified,
                    webAppUrl = resolvedUser.webAppUrl
                )
                sessionOpenedChatIds.add(xorChatId)
                upsertChat(synthChat)
                return xorChatId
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

    private fun loadLocalBlockedIds(): MutableSet<Long> =
        storage.getString(slotKey(KEY_BLOCKED_IDS))
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            ?.filter { it > 0L }
            ?.toMutableSet()
            ?: mutableSetOf()

    private fun saveLocalBlockedIds(ids: Set<Long>) {
        storage.putString(slotKey(KEY_BLOCKED_IDS), ids.joinToString(","))
    }

    private fun rebuildBlockedUsersState(): List<MaxUser> {
        val mergedIds = LinkedHashSet<Long>()
        usersById.values.filter { it.isBlocked && it.id > 0L }.forEach { mergedIds.add(it.id) }
        loadLocalBlockedIds().forEach { mergedIds.add(it) }
        val result = mergedIds.map { uid ->
            usersById[uid]?.copy(isBlocked = true)
                ?: MaxUser(id = uid, firstName = "Пользователь $uid", isBlocked = true)
        }
        _blockedUsers.value = result
        return result
    }

    fun setUserBlocked(userId: Long, blocked: Boolean) {
        if (userId <= 0L) return
        scope.launch {
            val opcode = if (blocked) MaxOpcode.CONTACT_BLOCK else MaxOpcode.CONTACT_UNBLOCK
            val primaryRes = sendRequest(
                opcode,
                buildJsonObject {
                    put("contactId", JsonPrimitive(userId))
                    put("userId", JsonPrimitive(userId))
                }
            )
            val finalRes = if (primaryRes.isSuccess) {
                primaryRes
            } else {
                sendRequest(
                    MaxOpcode.CONTACT_UPDATE,
                    buildJsonObject {
                        put("contactId", JsonPrimitive(userId))
                        put("action", JsonPrimitive(if (blocked) "BLOCK" else "UNBLOCK"))
                    }
                )
            }
            finalRes.onSuccess {
                val ids = loadLocalBlockedIds()
                if (blocked) ids.add(userId) else ids.remove(userId)
                saveLocalBlockedIds(ids)
                usersById[userId]?.let { existing ->
                    usersById[userId] = existing.copy(isBlocked = blocked)
                }
                rebuildBlockedUsersState()
            }.onFailure { err ->
                _errors.tryEmit(err.message ?: "Не удалось изменить блокировку")
            }
        }
    }

    suspend fun refreshBlockedUsers(): List<MaxUser> {
        if (isSocketOpen && handshakeCompleted) {
            runCatching {
                val listRes = sendRequest(
                    MaxOpcode.CONTACT_INFO,
                    buildJsonObject {
                        put("status", JsonPrimitive("BLOCKED"))
                        put("from", JsonPrimitive(0))
                        put("count", JsonPrimitive(100))
                    }
                ).getOrNull()
                val contactsArr = listRes?.arr("contacts")
                val localIds = loadLocalBlockedIds()
                contactsArr?.forEach { el ->
                    el.asObjOrNull()?.let { cObj ->
                        MaxMappers.parseUser(cObj, usersById[cObj.longOrNull("id") ?: -1L])?.let { parsed ->
                            val marked = parsed.copy(isBlocked = true)
                            usersById[marked.id] = marked
                            localIds.add(marked.id)
                        }
                    }
                }
                if (contactsArr != null) {
                    saveLocalBlockedIds(localIds)
                }
            }
            val allBlockedIds = LinkedHashSet<Long>().apply {
                addAll(loadLocalBlockedIds())
                usersById.values.filter { it.isBlocked }.forEach { add(it.id) }
            }
            val missingIds = allBlockedIds.filter { uid ->
                val u = usersById[uid]
                u == null || (u.firstName.startsWith("Пользователь ") && u.phone.isBlank())
            }
            if (missingIds.isNotEmpty()) {
                runCatching {
                    val batchRes = sendRequest(
                        MaxOpcode.CONTACT_INFO_BATCH,
                        buildJsonObject {
                            put("contactIds", buildJsonArray { missingIds.forEach { add(JsonPrimitive(it)) } })
                        }
                    ).getOrNull()
                    batchRes?.arr("contacts")?.forEach { el ->
                        el.asObjOrNull()?.let { cObj ->
                            MaxMappers.parseUser(cObj, usersById[cObj.longOrNull("id") ?: -1L])?.let { parsed ->
                                usersById[parsed.id] = parsed.copy(isBlocked = true)
                            }
                        }
                    }
                }
            }
        }
        return rebuildBlockedUsersState()
    }

    fun refreshBlockedUsersAsync(completion: (List<MaxUser>) -> Unit) {
        scope.launch { completion(refreshBlockedUsers()) }
    }

    fun blockedUsers(): List<MaxUser> = rebuildBlockedUsersState()

    // --- Two-Factor Authentication (Cloud Password 2FA) ---

    private fun extractTwoFactorHintFromJson(obj: JsonObject) {
        val nested = obj.obj("details")
            ?: obj.obj("twoFa")
            ?: obj.obj("twoFactor")
            ?: obj.obj("twoFactorAuth")
            ?: obj.obj("password")
            ?: obj.obj("passwordChallenge")
            ?: obj
        val explicitFlag = nested.boolOrNull("hasPassword")
            ?: nested.boolOrNull("enabled")
            ?: nested.boolOrNull("isEnabled")
            ?: nested.boolOrNull("passwordSet")
            ?: nested.boolOrNull("has2fa")
            ?: nested.boolOrNull("is2faEnabled")
            ?: nested.boolOrNull("passwordEnabled")
            ?: obj.boolOrNull("TWO_FACTOR_AUTH")
            ?: obj.boolOrNull("PASSWORD_ENABLED")
            ?: obj.boolOrNull("hasPassword")
        val stateStr = (nested.str("state") ?: nested.str("status") ?: obj.str("twoFactorState")).orEmpty().uppercase()
        val hint = nested.str("hint")
            ?: nested.str("passwordHint")
            ?: obj.str("passwordHint")
            ?: obj.str("hint")
            ?: ""
        val email = nested.str("email")
            ?: nested.str("recoveryEmail")
            ?: nested.str("maskedEmail")
            ?: obj.str("recoveryEmail")
            ?: ""
        val inferredEnabled = when {
            explicitFlag != null -> explicitFlag
            stateStr in setOf("ENABLED", "ACTIVE", "SET", "ON", "CONFIGURED") -> true
            stateStr in setOf("DISABLED", "OFF", "NONE", "NOT_SET") -> false
            obj.obj("passwordChallenge") != null -> true
            hint.isNotBlank() || email.isNotBlank() -> true
            else -> null
        }
        if (inferredEnabled != null) {
            storage.putString(slotKey(KEY_2FA_ENABLED), if (inferredEnabled) "1" else "0")
            if (hint.isNotBlank()) storage.putString(slotKey(KEY_2FA_HINT), hint)
            _twoFactorStatus.value = _twoFactorStatus.value.copy(
                isEnabled = inferredEnabled,
                hint = hint.ifBlank { _twoFactorStatus.value.hint },
                email = email.ifBlank { _twoFactorStatus.value.email },
                trackId = nested.str("trackId") ?: obj.str("trackId") ?: _twoFactorStatus.value.trackId
            )
        }
    }

    suspend fun fetchTwoFactorStatus(): MaxTwoFactorStatus {
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(4_500L)
        }
        if (!isSocketOpen || !handshakeCompleted) {
            return _twoFactorStatus.value
        }
        val res = sendRequest(
            MaxOpcode.AUTH_2FA_DETAILS,
            buildJsonObject {}
        )
        res.onSuccess { p ->
            val container = p.obj("details")
                ?: p.obj("twoFa")
                ?: p.obj("twoFactor")
                ?: p.obj("twoFactorAuth")
                ?: p.obj("password")
                ?: p.obj("passwordChallenge")
                ?: p.obj("info")
                ?: p.obj("result")
                ?: p
            val stateStr = (container.str("state") ?: container.str("status") ?: p.str("state") ?: p.str("status")).orEmpty().uppercase()
            val hint = container.str("hint")
                ?: container.str("passwordHint")
                ?: p.str("hint")
                ?: p.str("passwordHint")
                ?: ""
            val email = container.str("email")
                ?: container.str("recoveryEmail")
                ?: container.str("maskedEmail")
                ?: p.str("email")
                ?: p.str("recoveryEmail")
                ?: ""
            val trackId = container.str("trackId") ?: p.str("trackId") ?: _twoFactorStatus.value.trackId
            val explicitBool = container.boolOrNull("hasPassword")
                ?: container.boolOrNull("enabled")
                ?: container.boolOrNull("isEnabled")
                ?: container.boolOrNull("passwordSet")
                ?: container.boolOrNull("has2fa")
                ?: container.boolOrNull("is2faEnabled")
                ?: container.boolOrNull("passwordEnabled")
                ?: container.boolOrNull("active")
                ?: container.boolOrNull("configured")
                ?: p.boolOrNull("hasPassword")
                ?: p.boolOrNull("enabled")
            val cachedKnownEnabled = storage.getString(slotKey(KEY_2FA_ENABLED)) == "1"
            val enabled = when {
                explicitBool != null -> explicitBool
                stateStr in setOf("ENABLED", "ACTIVE", "SET", "ON", "CONFIGURED") -> true
                stateStr in setOf("DISABLED", "OFF", "NONE", "NOT_SET") -> false
                p.obj("passwordChallenge") != null || container.obj("passwordChallenge") != null -> true
                hint.isNotBlank() || email.isNotBlank() -> true
                container.boolOrNull("hasEmail") == true || container.boolOrNull("hasHint") == true -> true
                cachedKnownEnabled -> true
                else -> false
            }
            val minLen = container.intOrNull("minPasswordLength")
                ?: container.intOrNull("minLength")
                ?: p.intOrNull("minPasswordLength")
                ?: 6
            storage.putString(slotKey(KEY_2FA_ENABLED), if (enabled) "1" else "0")
            if (hint.isNotBlank()) storage.putString(slotKey(KEY_2FA_HINT), hint)
            _twoFactorStatus.value = MaxTwoFactorStatus(
                isEnabled = enabled,
                hint = hint.ifBlank { if (enabled) storage.getString(slotKey(KEY_2FA_HINT)).orEmpty() else "" },
                email = email,
                trackId = trackId,
                minPasswordLength = minLen.coerceIn(4, 32),
                isLoaded = true
            )
        }.onFailure {
            val cachedEnabled = storage.getString(slotKey(KEY_2FA_ENABLED)) == "1"
            val cachedHint = storage.getString(slotKey(KEY_2FA_HINT)).orEmpty()
            _twoFactorStatus.value = _twoFactorStatus.value.copy(
                isEnabled = _twoFactorStatus.value.isEnabled || cachedEnabled,
                hint = _twoFactorStatus.value.hint.ifBlank { cachedHint },
                isLoaded = true
            )
        }
        return _twoFactorStatus.value
    }

    fun fetchTwoFactorStatusAsync(completion: (MaxTwoFactorStatus) -> Unit) {
        scope.launch { completion(fetchTwoFactorStatus()) }
    }

    suspend fun startTwoFactorSetup(
        password: String,
        hint: String,
        email: String
    ): MaxTwoFactorEmailStepResult {
        val cleanPass = password.trim()
        val cleanHint = hint.trim()
        val cleanEmail = email.trim()
        val minLen = _twoFactorStatus.value.minPasswordLength.coerceAtLeast(4)
        if (cleanPass.length < minLen) {
            return MaxTwoFactorEmailStepResult(
                ok = false,
                errorMessage = "Пароль должен содержать минимум $minLen символов"
            )
        }
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(4_500L)
        if (!isSocketOpen || !handshakeCompleted) {
            return MaxTwoFactorEmailStepResult(
                ok = false,
                errorMessage = "Нет подключения к серверу MAX"
            )
        }

        // Fetch fresh 2FA details first so we have an active trackId if server issues one
        if (_twoFactorStatus.value.trackId.isBlank()) {
            runCatching { fetchTwoFactorStatus() }
        }
        val curTrack = _twoFactorStatus.value.trackId

        val res = sendRequest(
            MaxOpcode.AUTH_2FA_CREATE,
            buildJsonObject {
                put("password", JsonPrimitive(cleanPass))
                if (cleanHint.isNotBlank()) put("hint", JsonPrimitive(cleanHint))
                if (cleanEmail.isNotBlank()) {
                    put("email", JsonPrimitive(cleanEmail))
                    put("recoveryEmail", JsonPrimitive(cleanEmail))
                }
                if (curTrack.isNotBlank()) put("trackId", JsonPrimitive(curTrack))
            }
        )

        return res.fold(
            onSuccess = { p ->
                val newTrack = p.str("trackId")
                    ?: p.obj("details")?.str("trackId")
                    ?: p.obj("emailChallenge")?.str("trackId")
                    ?: p.str("token")
                    ?: curTrack
                val emailChallengeObj = p.obj("emailChallenge")
                    ?: p.obj("emailConfirmation")
                    ?: p.obj("verifyEmail")
                    ?: p.obj("codeChallenge")
                val stateStr = (p.str("state") ?: p.str("status") ?: p.str("nextStep") ?: "").uppercase()
                val explicitCodeLen = emailChallengeObj?.intOrNull("codeLength")
                    ?: p.intOrNull("codeLength")
                    ?: p.intOrNull("verifyCodeLength")
                    ?: 6
                val serverConfirmedDone = (p.boolOrNull("enabled") == true || p.boolOrNull("hasPassword") == true) &&
                    emailChallengeObj == null &&
                    !stateStr.contains("EMAIL") &&
                    !stateStr.contains("CODE") &&
                    !stateStr.contains("VERIFY") &&
                    !stateStr.contains("CONFIRM")
                val needsEmailCode = cleanEmail.isNotBlank() && (
                    emailChallengeObj != null ||
                        p.boolOrNull("requiresEmailVerification") == true ||
                        p.boolOrNull("emailCodeSent") == true ||
                        p.boolOrNull("verifyEmail") == true ||
                        stateStr.contains("EMAIL") ||
                        stateStr.contains("CODE") ||
                        stateStr.contains("VERIFY") ||
                        stateStr.contains("CONFIRM") ||
                        (!serverConfirmedDone && newTrack.isNotBlank())
                    )

                if (needsEmailCode) {
                    _twoFactorStatus.value = _twoFactorStatus.value.copy(
                        hint = cleanHint,
                        email = cleanEmail,
                        trackId = newTrack
                    )
                    MaxTwoFactorEmailStepResult(
                        ok = true,
                        requiresEmailCode = true,
                        trackId = newTrack,
                        email = emailChallengeObj?.str("email") ?: p.str("email") ?: cleanEmail,
                        codeLength = explicitCodeLen.coerceIn(4, 8)
                    )
                } else {
                    storage.putString(slotKey(KEY_2FA_ENABLED), "1")
                    storage.putString(slotKey(KEY_2FA_HINT), cleanHint)
                    _twoFactorStatus.value = _twoFactorStatus.value.copy(
                        isEnabled = true,
                        hint = cleanHint,
                        email = cleanEmail.ifBlank { _twoFactorStatus.value.email },
                        trackId = newTrack,
                        isLoaded = true
                    )
                    MaxTwoFactorEmailStepResult(
                        ok = true,
                        requiresEmailCode = false,
                        trackId = newTrack,
                        email = cleanEmail
                    )
                }
            },
            onFailure = { err ->
                MaxTwoFactorEmailStepResult(
                    ok = false,
                    errorMessage = err.message ?: "Не удалось отправить данные облачного пароля"
                )
            }
        )
    }

    fun startTwoFactorSetupAsync(
        password: String,
        hint: String,
        email: String,
        completion: (MaxTwoFactorEmailStepResult) -> Unit
    ) {
        scope.launch { completion(startTwoFactorSetup(password, hint, email)) }
    }

    suspend fun verifyTwoFactorEmailCode(
        trackId: String,
        code: String,
        password: String,
        hint: String,
        email: String
    ): String? {
        val cleanCode = code.trim()
        if (cleanCode.length < 4) return "Введите код подтверждения с почты"
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(4_500L)
        if (!isSocketOpen || !handshakeCompleted) return "Нет подключения к серверу MAX"

        val effectiveTrack = trackId.ifBlank { _twoFactorStatus.value.trackId }
        val cleanPass = password.trim()
        val cleanHint = hint.trim()
        val cleanEmail = email.trim()

        // Try MAX AUTH_CONFIRM (email verification track) first, then AUTH_2FA_CREATE with verifyCode
        val confirmRes = sendRequest(
            MaxOpcode.AUTH_CONFIRM,
            buildJsonObject {
                if (effectiveTrack.isNotBlank()) {
                    put("trackId", JsonPrimitive(effectiveTrack))
                    put("token", JsonPrimitive(effectiveTrack))
                }
                put("verifyCode", JsonPrimitive(cleanCode))
                put("code", JsonPrimitive(cleanCode))
                put("authTokenType", JsonPrimitive("CHECK_CODE"))
                if (cleanEmail.isNotBlank()) put("email", JsonPrimitive(cleanEmail))
            }
        )
        if (confirmRes.isSuccess) {
            storage.putString(slotKey(KEY_2FA_ENABLED), "1")
            storage.putString(slotKey(KEY_2FA_HINT), cleanHint)
            _twoFactorStatus.value = _twoFactorStatus.value.copy(
                isEnabled = true,
                hint = cleanHint,
                email = cleanEmail.ifBlank { _twoFactorStatus.value.email },
                trackId = confirmRes.getOrNull()?.str("trackId") ?: effectiveTrack,
                isLoaded = true
            )
            return null
        }

        val createWithCodeRes = sendRequest(
            MaxOpcode.AUTH_2FA_CREATE,
            buildJsonObject {
                put("password", JsonPrimitive(cleanPass))
                if (cleanHint.isNotBlank()) put("hint", JsonPrimitive(cleanHint))
                if (cleanEmail.isNotBlank()) put("email", JsonPrimitive(cleanEmail))
                if (effectiveTrack.isNotBlank()) put("trackId", JsonPrimitive(effectiveTrack))
                put("verifyCode", JsonPrimitive(cleanCode))
                put("code", JsonPrimitive(cleanCode))
            }
        )
        return createWithCodeRes.fold(
            onSuccess = { p ->
                storage.putString(slotKey(KEY_2FA_ENABLED), "1")
                storage.putString(slotKey(KEY_2FA_HINT), cleanHint)
                _twoFactorStatus.value = _twoFactorStatus.value.copy(
                    isEnabled = true,
                    hint = cleanHint,
                    email = cleanEmail.ifBlank { _twoFactorStatus.value.email },
                    trackId = p.str("trackId") ?: effectiveTrack,
                    isLoaded = true
                )
                null
            },
            onFailure = { err ->
                err.message ?: confirmRes.exceptionOrNull()?.message ?: "Неверный код подтверждения с почты"
            }
        )
    }

    fun verifyTwoFactorEmailCodeAsync(
        trackId: String,
        code: String,
        password: String,
        hint: String,
        email: String,
        completion: (String?) -> Unit
    ) {
        scope.launch { completion(verifyTwoFactorEmailCode(trackId, code, password, hint, email)) }
    }

    suspend fun setTwoFactorPassword(password: String, hint: String, email: String = ""): String? {
        val result = startTwoFactorSetup(password, hint, email)
        return if (result.ok) null else (result.errorMessage ?: "Не удалось установить облачный пароль 2FA")
    }

    fun setTwoFactorPasswordAsync(password: String, hint: String, email: String, completion: (String?) -> Unit) {
        scope.launch { completion(setTwoFactorPassword(password, hint, email)) }
    }

    suspend fun changeTwoFactorPassword(
        currentPassword: String,
        newPassword: String,
        hint: String
    ): String? {
        val cleanOld = currentPassword.trim()
        val cleanNew = newPassword.trim()
        val minLen = _twoFactorStatus.value.minPasswordLength.coerceAtLeast(4)
        if (cleanOld.isEmpty()) return "Введите текущий пароль"
        if (cleanNew.length < minLen) return "Новый пароль должен содержать минимум $minLen символов"
        if (!isSocketOpen || !handshakeCompleted) return "Нет подключения к серверу MAX"
        val curTrack = _twoFactorStatus.value.trackId

        // Pre-validate current password if server supports AUTH_VALIDATE_PASSWORD
        runCatching {
            sendRequest(
                MaxOpcode.AUTH_VALIDATE_PASSWORD,
                buildJsonObject {
                    put("password", JsonPrimitive(cleanOld))
                    if (curTrack.isNotBlank()) put("trackId", JsonPrimitive(curTrack))
                }
            )
        }

        val res = sendRequest(
            MaxOpcode.AUTH_2FA_CHANGE,
            buildJsonObject {
                put("currentPassword", JsonPrimitive(cleanOld))
                put("oldPassword", JsonPrimitive(cleanOld))
                put("password", JsonPrimitive(cleanNew))
                put("newPassword", JsonPrimitive(cleanNew))
                put("hint", JsonPrimitive(hint.trim()))
                if (curTrack.isNotBlank()) put("trackId", JsonPrimitive(curTrack))
            }
        )
        return res.fold(
            onSuccess = { p ->
                _twoFactorStatus.value = _twoFactorStatus.value.copy(
                    isEnabled = true,
                    hint = hint.trim(),
                    trackId = p.str("trackId") ?: curTrack,
                    isLoaded = true
                )
                null
            },
            onFailure = { err -> err.message ?: "Не удалось изменить облачный пароль 2FA" }
        )
    }

    fun changeTwoFactorPasswordAsync(
        currentPassword: String,
        newPassword: String,
        hint: String,
        completion: (String?) -> Unit
    ) {
        scope.launch { completion(changeTwoFactorPassword(currentPassword, newPassword, hint)) }
    }

    suspend fun updateTwoFactorHint(currentPassword: String, newHint: String): String? {
        val cleanPass = currentPassword.trim()
        if (cleanPass.isEmpty()) return "Введите текущий пароль для смены подсказки"
        return changeTwoFactorPassword(cleanPass, cleanPass, newHint.trim())
    }

    fun updateTwoFactorHintAsync(currentPassword: String, newHint: String, completion: (String?) -> Unit) {
        scope.launch { completion(updateTwoFactorHint(currentPassword, newHint)) }
    }

    suspend fun removeTwoFactorPassword(currentPassword: String, forceReset: Boolean = false): String? {
        if (!isSocketOpen || !handshakeCompleted) return "Нет подключения к серверу MAX"
        val cleanPass = currentPassword.trim()
        if (!forceReset && cleanPass.isEmpty()) return "Введите текущий пароль для отключения 2FA"
        val curTrack = _twoFactorStatus.value.trackId
        val res = sendRequest(
            MaxOpcode.AUTH_2FA_REMOVE,
            buildJsonObject {
                if (cleanPass.isNotEmpty()) {
                    put("password", JsonPrimitive(cleanPass))
                    put("currentPassword", JsonPrimitive(cleanPass))
                }
                if (forceReset) put("reset", JsonPrimitive(true))
                if (curTrack.isNotBlank()) put("trackId", JsonPrimitive(curTrack))
            }
        )
        return res.fold(
            onSuccess = {
                storage.putString(slotKey(KEY_2FA_ENABLED), "0")
                storage.remove(slotKey(KEY_2FA_HINT))
                _twoFactorStatus.value = _twoFactorStatus.value.copy(
                    isEnabled = false,
                    hint = "",
                    isLoaded = true
                )
                null
            },
            onFailure = { err -> err.message ?: "Не удалось отключить или сбросить 2FA" }
        )
    }

    fun removeTwoFactorPasswordAsync(
        currentPassword: String,
        forceReset: Boolean,
        completion: (String?) -> Unit
    ) {
        scope.launch { completion(removeTwoFactorPassword(currentPassword, forceReset)) }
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
        if (messageId <= 0L) return
        if (_voiceTranscriptions.value.containsKey(messageId)) return
        if (messageId in _transcribingMessageIds.value) return
        _transcribingMessageIds.value = _transcribingMessageIds.value + messageId
        scope.launch {
            if (!waitUntilConnected(5_000L)) {
                _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                _errors.tryEmit("Нет подключения к серверу MAX")
                return@launch
            }
            val msgObj = _messagesByChat.value[chatId]?.firstOrNull { it.id == messageId }
            val firstAtt = msgObj?.attachments?.firstOrNull()
            val resolvedMediaId = when {
                mediaId > 0L -> mediaId
                firstAtt is MaxAttachment.Audio && firstAtt.audioId > 0L -> firstAtt.audioId
                firstAtt is MaxAttachment.Video && firstAtt.videoId > 0L -> firstAtt.videoId
                else -> 0L
            }
            val isVideoCircle = firstAtt is MaxAttachment.Video

            val candidatePayloads = buildList {
                add(buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    if (resolvedMediaId > 0L) put("mediaId", JsonPrimitive(resolvedMediaId))
                })
                if (resolvedMediaId > 0L) {
                    add(buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(messageId))
                        put(if (isVideoCircle) "videoId" else "audioId", JsonPrimitive(resolvedMediaId))
                    })
                    add(buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(messageId))
                        put("mediaId", JsonPrimitive(resolvedMediaId))
                        put("fileId", JsonPrimitive(resolvedMediaId))
                    })
                }
            }

            var winningPayload: JsonObject? = null
            var lastError: String? = null
            var pendingProcessing = false

            for (pl in candidatePayloads) {
                val res = sendRequest(MaxOpcode.AUDIO_TRANSCRIPTION, pl)
                val p = res.getOrNull()
                if (p == null) {
                    lastError = res.exceptionOrNull()?.message ?: lastError
                    continue
                }
                val rawText = (p.str("transcription") ?: p.str("text") ?: p.obj("result")?.str("text")).orEmpty().trim()
                val status = p.intOrNull("transcriptionStatus")
                    ?: p.intOrNull("status")
                    ?: if (rawText.isNotEmpty()) 1 else 0
                if (status == 1 || rawText.isNotEmpty()) {
                    val text = rawText.ifEmpty { "Не удалось распознать речь" }
                    _voiceTranscriptions.value = _voiceTranscriptions.value + (messageId to text)
                    _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                    return@launch
                } else if (status == 0) {
                    winningPayload = pl
                    pendingProcessing = true
                    break
                } else {
                    lastError = "Расшифровка недоступна для этого сообщения"
                }
            }

            if (pendingProcessing && winningPayload != null) {
                // Poll while waiting in case server doesn't deliver NOTIF_TRANSCRIPTION_RESULT (293)
                for (attempt in 0 until 10) {
                    delay(1_800L)
                    if (_voiceTranscriptions.value.containsKey(messageId) || messageId !in _transcribingMessageIds.value) {
                        return@launch
                    }
                    val pollRes = sendRequest(MaxOpcode.AUDIO_TRANSCRIPTION, winningPayload).getOrNull() ?: continue
                    val rawText = (pollRes.str("transcription") ?: pollRes.str("text") ?: pollRes.obj("result")?.str("text")).orEmpty().trim()
                    val status = pollRes.intOrNull("transcriptionStatus")
                        ?: pollRes.intOrNull("status")
                        ?: if (rawText.isNotEmpty()) 1 else 0
                    if (status == 1 || rawText.isNotEmpty()) {
                        val text = rawText.ifEmpty { "Не удалось распознать речь" }
                        _voiceTranscriptions.value = _voiceTranscriptions.value + (messageId to text)
                        _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                        return@launch
                    } else if (status < 0) {
                        break
                    }
                }
                if (!_voiceTranscriptions.value.containsKey(messageId)) {
                    _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                    _errors.tryEmit("Не удалось дождаться расшифровки речи")
                }
            } else {
                _transcribingMessageIds.value = _transcribingMessageIds.value - messageId
                _errors.tryEmit(lastError ?: "Не удалось расшифровать сообщение")
            }
        }
    }

    fun setChatNoForwards(chatId: Long, enabled: Boolean) {
        if (chatId == 0L) return
        localProtectedChatIds[chatId] = enabled
        saveLocalProtectedChats()
        _chats.value = _chats.value.map { c ->
            if (c.id == chatId) c.copy(noForwards = enabled) else c
        }
        saveCachedSnapshot()
        scope.launch {
            if (!isSocketOpen) return@launch
            sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put(
                        "options",
                        buildJsonObject {
                            put("NO_FORWARDS", JsonPrimitive(enabled))
                            put("PROTECT_CONTENT", JsonPrimitive(enabled))
                        }
                    )
                }
            )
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

    suspend fun subscribeToChannel(chatId: Long, inviteLink: String = ""): Boolean {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 5_000L)
        }
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            _errors.tryEmit("Нет подключения к серверу MAX")
            return false
        }
        val existingChat = _chats.value.firstOrNull { it.id == chatId }
        val linkRaw = inviteLink.ifBlank { existingChat?.inviteLink.orEmpty() }.trim()
        val normalizedLink = when {
            linkRaw.isBlank() -> ""
            linkRaw.startsWith("http://", ignoreCase = true) || linkRaw.startsWith("https://", ignoreCase = true) -> linkRaw
            linkRaw.startsWith("max.ru/", ignoreCase = true) -> "https://$linkRaw"
            else -> "https://max.ru/${linkRaw.removePrefix("@").trimStart('/')}"
        }
        val slugOnly = normalizedLink.substringAfter("max.ru/", "").substringBefore("?").trim('/')

        var joinRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось подписаться"))
        if (normalizedLink.isNotBlank()) {
            val linkCandidates = listOfNotNull(
                normalizedLink,
                slugOnly.takeIf { it.isNotBlank() && it != normalizedLink }
            )
            for (cand in linkCandidates) {
                joinRes = sendRequest(
                    MaxOpcode.CHAT_JOIN,
                    buildJsonObject {
                        put("link", JsonPrimitive(cand))
                        if (chatId != 0L) put("chatId", JsonPrimitive(chatId))
                    }
                )
                if (joinRes.isSuccess) break
                joinRes = sendRequest(
                    MaxOpcode.CHAT_JOIN,
                    buildJsonObject { put("link", JsonPrimitive(cand)) }
                )
                if (joinRes.isSuccess) break
            }
        }
        if (joinRes.isFailure && chatId != 0L) {
            joinRes = sendRequest(
                MaxOpcode.CHAT_JOIN,
                buildJsonObject { put("chatId", JsonPrimitive(chatId)) }
            )
        }
        if (joinRes.isFailure && chatId != 0L) {
            joinRes = sendRequest(
                MaxOpcode.CHAT_SUBSCRIBE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("subscribe", JsonPrimitive(true))
                }
            )
        }

        if (joinRes.isSuccess) {
            val myId = _currentUser.value?.id ?: 0L
            val parsedChat = joinRes.getOrNull()?.obj("chat")?.let { cObj ->
                recordChatParticipants(cObj)
                MaxMappers.parseChat(cObj, myId, usersById)
            }
            val finalId = parsedChat?.id ?: chatId
            subscribedServerChatIds.add(finalId)
            sessionOpenedChatIds.add(finalId)
            val base = parsedChat ?: existingChat
            if (base != null) {
                val wasSub = existingChat?.isSubscribed == true
                upsertChat(
                    base.copy(
                        isSubscribed = true,
                        memberCount = if (!wasSub && parsedChat == null && base.memberCount > 0) base.memberCount + 1 else base.memberCount
                    )
                )
            }
            saveCachedSnapshot()
            scope.launch {
                runCatching {
                    refreshChatInfo(finalId)
                    refreshChatHistory(finalId)
                }
            }
            _errors.tryEmit("Вы подписались на канал")
            return true
        }
        _errors.tryEmit(joinRes.exceptionOrNull()?.message ?: "Не удалось подписаться на канал")
        return false
    }

    fun subscribeToChannelAsync(chatId: Long, inviteLink: String, completion: (Boolean) -> Unit) {
        scope.launch { completion(subscribeToChannel(chatId, inviteLink)) }
    }

    suspend fun unsubscribeFromChannel(chatId: Long): Boolean {
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 5_000L)
        }
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            _errors.tryEmit("Нет подключения к серверу MAX")
            return false
        }
        val existingChat = _chats.value.firstOrNull { it.id == chatId }
        val isChannel = existingChat?.kind == MaxChatKind.CHANNEL

        var res = sendRequest(
            MaxOpcode.CHAT_LEAVE,
            buildJsonObject { put("chatId", JsonPrimitive(chatId)) }
        )
        if (res.isFailure) {
            res = sendRequest(
                MaxOpcode.CHAT_SUBSCRIBE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("subscribe", JsonPrimitive(false))
                }
            )
        }
        val myId = _currentUser.value?.id ?: 0L
        if (res.isFailure && myId > 0L) {
            res = sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("userIds", buildJsonArray { add(JsonPrimitive(myId)) })
                    put("operation", JsonPrimitive("remove"))
                }
            )
        }

        if (res.isSuccess) {
            subscribedServerChatIds.remove(chatId)
            sessionOpenedChatIds.remove(chatId)
            if (isChannel && openChatId == chatId && existingChat != null) {
                // Keep channel visible in the currently open viewer with updated unsubscribed state
                // so the button immediately switches to "Подписаться".
                _chats.value = _chats.value.map { c ->
                    if (c.id == chatId) {
                        c.copy(
                            isSubscribed = false,
                            memberCount = (c.memberCount - 1).coerceAtLeast(0),
                            unreadCount = 0
                        )
                    } else c
                }
            } else {
                _chats.value = _chats.value.filterNot { it.id == chatId }
                val map = _messagesByChat.value.toMutableMap()
                map.remove(chatId)
                _messagesByChat.value = map
            }
            saveCachedSnapshot()
            _errors.tryEmit(if (isChannel) "Вы отписались от канала" else "Вы покинули чат")
            return true
        }
        _errors.tryEmit(res.exceptionOrNull()?.message ?: if (isChannel) "Не удалось отписаться от канала" else "Не удалось покинуть чат")
        return false
    }

    fun unsubscribeFromChannelAsync(chatId: Long, completion: (Boolean) -> Unit) {
        scope.launch { completion(unsubscribeFromChannel(chatId)) }
    }

    fun leaveChat(chatId: Long) {
        scope.launch {
            unsubscribeFromChannel(chatId)
        }
    }

    fun reactToStory(storyId: Long, ownerId: Long, ownerType: Int = 0, emoji: String) {
        if (storyId <= 0L) return
        val existing = _stories.value.firstOrNull { it.id == storyId }
        val resolvedOwner = ownerId.takeIf { it > 0L }
            ?: existing?.authorId?.takeIf { it > 0L }
            ?: _currentUser.value?.id?.takeIf { it > 0L }
            ?: 0L
        val resolvedType = existing?.ownerType ?: ownerType
        val isUnlike = emoji.isBlank()
        val normalizedLike = if (isUnlike) "" else "❤️"

        // Optimistic UI update (MAX stories only support Like ❤️ / Unlike toggle)
        _stories.value = _stories.value.map { st ->
            if (st.id != storyId) st
            else {
                val hadReaction = st.myReaction.isNotBlank()
                if (isUnlike) {
                    st.copy(
                        myReaction = "",
                        reactionsCount = if (hadReaction) (st.reactionsCount - 1).coerceAtLeast(0) else st.reactionsCount
                    )
                } else {
                    st.copy(
                        myReaction = normalizedLike,
                        reactionsCount = if (hadReaction) st.reactionsCount.coerceAtLeast(1) else st.reactionsCount + 1
                    )
                }
            }
        }
        saveLocalStories(_stories.value)

        scope.launch {
            if (!isSocketOpen || !handshakeCompleted) waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 6_000L)
            val ownerObj = if (resolvedOwner > 0L) {
                buildJsonObject {
                    put("ownerId", JsonPrimitive(resolvedOwner))
                    put("type", JsonPrimitive(resolvedType))
                }
            } else null

            val variants = if (isUnlike) {
                buildList<JsonObject> {
                    add(buildJsonObject {
                        if (ownerObj != null) put("owner", ownerObj)
                        put("storyId", JsonPrimitive(storyId))
                    })
                    add(buildJsonObject {
                        if (ownerObj != null) put("owner", ownerObj)
                        put("storyId", JsonPrimitive(storyId))
                        put("reaction", kotlinx.serialization.json.JsonNull)
                    })
                    add(buildJsonObject {
                        if (ownerObj != null) put("owner", ownerObj)
                        put("storyId", JsonPrimitive(storyId))
                        put("reaction", buildJsonObject {
                            put("reactionType", JsonPrimitive(-1))
                        })
                    })
                }
            } else {
                val intReactionObj = buildJsonObject {
                    put("reactionType", JsonPrimitive(0))
                    put("id", JsonPrimitive(normalizedLike))
                }
                val strReactionObj = buildJsonObject {
                    put("reactionType", JsonPrimitive("EMOJI"))
                    put("id", JsonPrimitive(normalizedLike))
                }
                buildList<JsonObject> {
                    // Canonical MAX STORIES_REACT (213): reactionType = 0 (EMOJI), id = "❤️"
                    add(buildJsonObject {
                        if (ownerObj != null) put("owner", ownerObj)
                        put("storyId", JsonPrimitive(storyId))
                        put("reaction", intReactionObj)
                    })
                    add(buildJsonObject {
                        if (ownerObj != null) put("owner", ownerObj)
                        put("storyId", JsonPrimitive(storyId))
                        put("reaction", strReactionObj)
                    })
                    add(buildJsonObject {
                        put("storyId", JsonPrimitive(storyId))
                        put("reaction", intReactionObj)
                    })
                }
            }
            var lastErr: Throwable? = null
            var ok = false
            for (payload in variants) {
                val res = sendRequest(MaxOpcode.STORIES_REACT, payload)
                if (res.isSuccess) {
                    ok = true
                    break
                }
                lastErr = res.exceptionOrNull()
            }
            if (!ok) {
                _errors.tryEmit(lastErr?.message ?: "Не удалось обновить лайк истории")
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

    fun fetchAnimojiCatalogAsync(onComplete: (List<MaxStickerSet>) -> Unit) {
        scope.launch {
            val sets = runCatching { fetchAnimojiCatalog() }.getOrDefault(emptyList())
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
                    ?: _catalogStickerSets.value.firstOrNull { it.id == setId }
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

    suspend fun fetchOrRefreshChat(chatId: Long): MaxChat? {
        if (chatId == 0L) return null
        sessionOpenedChatIds.add(chatId)
        val existing = _chats.value.firstOrNull { it.id == chatId }
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            return existing
        }
        val infoRes = runCatching {
            sendRequest(
                MaxOpcode.CHAT_INFO,
                buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) }) }
            ).getOrNull()
        }.getOrNull()
        val cObj = infoRes?.arr("chats")?.firstOrNull { el ->
            el.asObjOrNull()?.longOrNull("id") == chatId
        }?.asObjOrNull()
            ?: infoRes?.obj("chat")?.takeIf { it.longOrNull("id") == chatId }
        if (cObj != null) {
            recordChatParticipants(cObj)
            val myId = _currentUser.value?.id ?: inferSelfUserIdFromLocalChats()
            MaxMappers.parseChat(cObj, myId, usersById)?.takeIf { it.id == chatId }?.let { parsed ->
                upsertChat(applyLocalProtectionOverride(adjustChatUnreadForLocalReadState(applyLocalPinOverride(applyLocalArchiveOverride(applyLocalMuteOverride(parsed))))))
            }
            val current = _chats.value.firstOrNull { it.id == chatId }
            if (current != null && (current.kind == MaxChatKind.DIALOG || current.kind == MaxChatKind.BOT) &&
                (isPlaceholderChatTitle(current.title) || current.peerUserId == null || (current.peerUserId > 0L && usersById[current.peerUserId] == null))
            ) {
                val extra = chatParticipantIds[chatId].orEmpty().filter { it > 0L && it != myId }
                hydrateMissingChatPeers(extra)
            }
        }
        return _chats.value.firstOrNull { it.id == chatId } ?: existing
    }

    fun refreshChatInfo(chatId: Long) {
        if (chatId == 0L) return
        scope.launch {
            fetchOrRefreshChat(chatId)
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
        setUserBlocked(userId, block)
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

    fun watchUploadProgress(callback: (Map<Long, Float>) -> Unit): SharedCancellable =
        watchFlow(uploadProgressByMsgId, callback)

    fun watchActiveGroupCall(callback: (MaxGroupCall?) -> Unit): SharedCancellable =
        watchFlow(activeGroupCall, callback)

    fun watchServerPrivacy(callback: (MaxServerPrivacy) -> Unit): SharedCancellable =
        watchFlow(serverPrivacy, callback)

    fun watchBlockedUsers(callback: (List<MaxUser>) -> Unit): SharedCancellable =
        watchFlow(blockedUsersFlow, callback)

    fun watchTwoFactorStatus(callback: (MaxTwoFactorStatus) -> Unit): SharedCancellable =
        watchFlow(twoFactorStatus, callback)

    fun watchScheduledMessages(callback: (Map<Long, List<MaxMessage>>) -> Unit): SharedCancellable =
        watchFlow(scheduledMessagesByChat, callback)

    fun watchActiveLiveLocations(callback: (Map<Long, MaxLiveLocationSession>) -> Unit): SharedCancellable =
        watchFlow(activeLiveLocations, callback)

    fun watchBotCommands(callback: (Map<Long, List<MaxBotCommand>>) -> Unit): SharedCancellable =
        watchFlow(botCommandsByChat, callback)

    fun watchCatalogStickerSets(callback: (List<MaxStickerSet>) -> Unit): SharedCancellable =
        watchFlow(catalogStickerSets, callback)

    // =========================================================================
    // Block 3: Scheduled Messages Queue, Sticker Catalog/Search, Bot Commands,
    //          Live Location Sessions & Notification Quick Reply
    // =========================================================================

    private fun restoreScheduledMessages() {
        val raw = storage.getString(slotKey(KEY_SCHEDULED_MESSAGES)) ?: return
        runCatching {
            val list = MaxPacketCodec.json.decodeFromString(ListSerializer(MaxMessage.serializer()), raw)
            val nowSec = platformEpochMillis() / 1000L
            val active = list.filter { it.scheduledAtSec > nowSec - 60L }
            val grouped = active.groupBy { it.chatId }.mapValues { (_, items) ->
                items.sortedBy { it.scheduledAtSec }
            }
            _scheduledMessagesByChat.value = grouped
            active.filter { it.id < 0L }.forEach { armLocalScheduledDispatch(it) }
        }
    }

    private fun saveScheduledMessages() {
        val all = _scheduledMessagesByChat.value.values.flatten()
        runCatching {
            val raw = MaxPacketCodec.json.encodeToString(ListSerializer(MaxMessage.serializer()), all)
            storage.putString(slotKey(KEY_SCHEDULED_MESSAGES), raw)
        }
    }

    private fun upsertScheduledMessage(chatId: Long, msg: MaxMessage) {
        val map = _scheduledMessagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().toMutableList()
        val idx = list.indexOfFirst { it.id == msg.id }
        if (idx >= 0) list[idx] = msg else list.add(msg)
        list.sortBy { it.scheduledAtSec }
        map[chatId] = list
        _scheduledMessagesByChat.value = map
        saveScheduledMessages()
    }

    private fun removeScheduledMessageLocal(chatId: Long, messageId: Long) {
        scheduledDispatchJobs.remove(messageId)?.cancel()
        val map = _scheduledMessagesByChat.value.toMutableMap()
        val remaining = map[chatId].orEmpty().filterNot { it.id == messageId }
        if (remaining.isEmpty()) map.remove(chatId) else map[chatId] = remaining
        _scheduledMessagesByChat.value = map
        saveScheduledMessages()
    }

    private fun armLocalScheduledDispatch(msg: MaxMessage) {
        scheduledDispatchJobs.remove(msg.id)?.cancel()
        val delayMs = (msg.scheduledAtSec * 1000L - platformEpochMillis()).coerceAtLeast(1_000L)
        scheduledDispatchJobs[msg.id] = scope.launch {
            delay(delayMs)
            val stillQueued = _scheduledMessagesByChat.value[msg.chatId]?.firstOrNull { it.id == msg.id } ?: return@launch
            removeScheduledMessageLocal(stillQueued.chatId, stillQueued.id)
            sendFormattedTextMessage(
                chatId = stillQueued.chatId,
                text = stillQueued.text,
                entities = stillQueued.entities,
                replyToMessageId = stillQueued.replyTo?.messageId,
                silent = false,
                scheduledTimeMs = null
            )
        }
    }

    suspend fun fetchScheduledMessages(chatId: Long): List<MaxMessage> {
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)
        val myId = _currentUser.value?.id ?: 0L
        val serverItems = mutableListOf<MaxMessage>()
        val payloads = listOf(
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("delayed", JsonPrimitive(true))
                put("forward", JsonPrimitive(50))
                put("backward", JsonPrimitive(0))
                put("from", JsonPrimitive(0L))
                put("getMessages", JsonPrimitive(true))
            },
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("isDelayed", JsonPrimitive(true))
                put("forward", JsonPrimitive(50))
                put("backward", JsonPrimitive(0))
                put("from", JsonPrimitive(platformEpochMillis()))
                put("getMessages", JsonPrimitive(true))
            }
        )
        for (payload in payloads) {
            val res = sendRequest(MaxOpcode.CHAT_HISTORY, payload).getOrNull() ?: continue
            val arr = res.arr("messages") ?: res.arr("delayedMessages") ?: continue
            arr.forEach { el ->
                val obj = el.asObjOrNull() ?: return@forEach
                val delayedAttr = obj.obj("delayedAttributes")
                val fireMs = delayedAttr?.longOrNull("timeToFire") ?: obj.longOrNull("timeToFire") ?: 0L
                val isDelayedFlag = delayedAttr != null ||
                    obj.str("status")?.uppercase() == "DELAYED" ||
                    fireMs > platformEpochMillis()
                if (isDelayedFlag) {
                    val parsed = MaxMappers.parseMessage(obj, chatId, myId, usersById) ?: return@forEach
                    serverItems.add(
                        parsed.copy(
                            isScheduled = true,
                            scheduledAtSec = if (fireMs > 0L) fireMs / 1000L else parsed.timestampSec
                        )
                    )
                }
            }
            if (serverItems.isNotEmpty()) break
        }

        val nowSec = platformEpochMillis() / 1000L
        val existingLocal = _scheduledMessagesByChat.value[chatId].orEmpty()
            .filter { it.scheduledAtSec > nowSec - 30L }
        val merged = LinkedHashMap<Long, MaxMessage>()
        existingLocal.forEach { merged[it.id] = it }
        serverItems.filter { it.scheduledAtSec > nowSec - 30L }.forEach { merged[it.id] = it }
        val sorted = merged.values.sortedBy { it.scheduledAtSec }
        val map = _scheduledMessagesByChat.value.toMutableMap()
        if (sorted.isEmpty()) map.remove(chatId) else map[chatId] = sorted
        _scheduledMessagesByChat.value = map
        saveScheduledMessages()
        return sorted
    }

    fun fetchScheduledMessagesAsync(chatId: Long, onComplete: (List<MaxMessage>) -> Unit) {
        scope.launch {
            val items = runCatching { fetchScheduledMessages(chatId) }.getOrDefault(emptyList())
            onComplete(items)
        }
    }

    suspend fun editScheduledMessage(
        chatId: Long,
        messageId: Long,
        newText: String,
        newScheduledTimeMs: Long? = null
    ): Boolean {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return false
        val existing = _scheduledMessagesByChat.value[chatId]?.firstOrNull { it.id == messageId }
        val targetMs = (newScheduledTimeMs ?: existing?.scheduledAtSec?.times(1000L) ?: (platformEpochMillis() + 600_000L))
            .coerceAtLeast(platformEpochMillis() + 30_000L)

        var serverOk = false
        if (messageId > 0L && isSocketOpen && handshakeCompleted) {
            val res = sendRequest(
                MaxOpcode.MSG_EDIT,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageId", JsonPrimitive(messageId))
                    put("text", JsonPrimitive(trimmed))
                    put("delayedAttributes", buildJsonObject {
                        put("timeToFire", JsonPrimitive(targetMs))
                        put("notifySender", JsonPrimitive(true))
                    })
                }
            )
            serverOk = res.isSuccess
        }
        val updated = (existing ?: MaxMessage(
            id = messageId,
            chatId = chatId,
            senderId = _currentUser.value?.id ?: 0L,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = trimmed,
            timestampSec = platformEpochMillis() / 1000L
        )).copy(
            text = trimmed,
            isScheduled = true,
            scheduledAtSec = targetMs / 1000L,
            isEdited = true
        )
        upsertScheduledMessage(chatId, updated)
        if (updated.id < 0L) armLocalScheduledDispatch(updated)
        return serverOk || true
    }

    fun editScheduledMessageAsync(
        chatId: Long,
        messageId: Long,
        newText: String,
        newScheduledTimeMs: Long,
        onComplete: (Boolean) -> Unit
    ) {
        scope.launch {
            val ok = runCatching {
                editScheduledMessage(
                    chatId = chatId,
                    messageId = messageId,
                    newText = newText,
                    newScheduledTimeMs = if (newScheduledTimeMs > 0L) newScheduledTimeMs else null
                )
            }.getOrDefault(false)
            onComplete(ok)
        }
    }

    suspend fun cancelScheduledMessage(chatId: Long, messageId: Long): Boolean {
        if (messageId > 0L && isSocketOpen && handshakeCompleted) {
            sendRequest(
                MaxOpcode.MSG_DELETE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("messageIds", buildJsonArray { add(JsonPrimitive(messageId)) })
                    put("forMe", JsonPrimitive(false))
                }
            )
        }
        removeScheduledMessageLocal(chatId, messageId)
        return true
    }

    fun cancelScheduledMessageAsync(chatId: Long, messageId: Long, onComplete: (Boolean) -> Unit) {
        scope.launch {
            val ok = runCatching { cancelScheduledMessage(chatId, messageId) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    suspend fun sendScheduledMessageNow(chatId: Long, messageId: Long): Boolean {
        val target = _scheduledMessagesByChat.value[chatId]?.firstOrNull { it.id == messageId } ?: return false
        cancelScheduledMessage(chatId, messageId)
        sendFormattedTextMessage(
            chatId = chatId,
            text = target.text,
            entities = target.entities,
            replyToMessageId = target.replyTo?.messageId,
            silent = false,
            scheduledTimeMs = null
        )
        return true
    }

    fun sendScheduledMessageNowAsync(chatId: Long, messageId: Long, onComplete: (Boolean) -> Unit) {
        scope.launch {
            val ok = runCatching { sendScheduledMessageNow(chatId, messageId) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    private fun parseCatalogSetsFromPayload(
        p: JsonObject,
        installedIds: Set<Long>
    ): List<MaxStickerSet> {
        val resolvedStickers = LinkedHashMap<Long, MaxSticker>()
        val setsOut = LinkedHashMap<Long, MaxStickerSet>()

        fun collectStickers(arr: JsonArray?) {
            arr?.forEach { el ->
                val obj = el.asObjOrNull() ?: return@forEach
                parseStickerObj(obj)?.let { resolvedStickers[it.id] = it }
            }
        }
        collectStickers(p.arr("stickers"))
        collectStickers(p.arr("assets"))
        collectStickers(p.arr("items"))

        val setArrays = listOfNotNull(
            p.arr("stickerSets"),
            p.arr("sets"),
            p.arr("sections"),
            p.arr("groups"),
            p.arr("result"),
            p.arr("items")
        )
        for (arr in setArrays) {
            arr.forEach { el ->
                val obj = el.asObjOrNull() ?: return@forEach
                val nestedSets = obj.arr("stickerSets") ?: obj.arr("sets")
                if (nestedSets != null) {
                    nestedSets.forEach { subEl ->
                        val sub = subEl.asObjOrNull() ?: return@forEach
                        val sid = sub.longOrNull("id") ?: sub.longOrNull("setId") ?: return@forEach
                        val title = sub.str("name") ?: sub.str("title") ?: "Набор #$sid"
                        val rawList = sub.arr("stickers") ?: sub.arr("items") ?: JsonArray(emptyList())
                        val stickers = rawList.mapNotNull { stEl ->
                            stEl.asObjOrNull()?.let { parseStickerObj(it) }
                                ?: stEl.jsonPrimitive.longOrNull?.let { resolvedStickers[it] }
                        }
                        if (stickers.isNotEmpty() && !setsOut.containsKey(sid)) {
                            setsOut[sid] = MaxStickerSet(
                                id = sid,
                                title = title,
                                stickers = stickers,
                                isAnimated = stickers.any { it.isAnimated } || (sub.boolOrNull("animated") == true),
                                isInstalled = sid in installedIds
                            )
                        }
                    }
                    return@forEach
                }
                val sid = obj.longOrNull("id") ?: obj.longOrNull("setId") ?: return@forEach
                val title = obj.str("name") ?: obj.str("title") ?: return@forEach
                val rawList = obj.arr("stickers") ?: obj.arr("items") ?: return@forEach
                val stickers = rawList.mapNotNull { stEl ->
                    stEl.asObjOrNull()?.let { parseStickerObj(it) }
                        ?: stEl.jsonPrimitive.longOrNull?.let { resolvedStickers[it] }
                }
                if (stickers.isNotEmpty() && !setsOut.containsKey(sid)) {
                    setsOut[sid] = MaxStickerSet(
                        id = sid,
                        title = title,
                        stickers = stickers,
                        isAnimated = stickers.any { it.isAnimated } || (obj.boolOrNull("animated") == true),
                        isInstalled = sid in installedIds
                    )
                }
            }
        }
        return setsOut.values.toList()
    }

    suspend fun fetchTrendingStickerSets(): List<MaxStickerSet> {
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)
        val installedIds = _stickerSets.value.map { it.id }.toSet()
        val found = LinkedHashMap<Long, MaxStickerSet>()
        val queries = listOf(
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("section", JsonPrimitive("TRENDING"))
                put("count", JsonPrimitive(30))
            },
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("count", JsonPrimitive(30))
            },
            buildJsonObject {
                put("type", JsonPrimitive("ANIMOJI_SET"))
                put("count", JsonPrimitive(25))
            }
        )
        for (q in queries) {
            val res = sendRequest(MaxOpcode.ASSETS_GET, q).getOrNull() ?: continue
            parseCatalogSetsFromPayload(res, installedIds).forEach { set ->
                if (!found.containsKey(set.id)) found[set.id] = set
            }
            // Also resolve bare setIds if server returned IDs only
            val ids = (res.arr("ids") ?: res.arr("stickerSetIds"))?.mapNotNull {
                runCatching { it.jsonPrimitive.longOrNull }.getOrNull()
            }.orEmpty().take(8)
            for (sid in ids) {
                if (!found.containsKey(sid)) {
                    fetchStickerSetById(sid)?.let { resolved ->
                        found[resolved.id] = resolved.copy(
                            isAnimated = resolved.stickers.any { it.isAnimated },
                            isInstalled = resolved.id in installedIds
                        )
                    }
                }
            }
        }
        // Merge already-known sets so catalog is never empty
        _stickerSets.value.filter { it.id > 0L }.forEach { existing ->
            if (!found.containsKey(existing.id)) {
                found[existing.id] = existing.copy(isInstalled = true)
            }
        }
        val result = found.values.toList()
        _catalogStickerSets.value = result
        return result
    }

    fun fetchTrendingStickerSetsAsync(onComplete: (List<MaxStickerSet>) -> Unit) {
        scope.launch {
            val sets = runCatching { fetchTrendingStickerSets() }.getOrDefault(emptyList())
            onComplete(sets)
        }
    }

    suspend fun searchStickerSets(query: String): List<MaxStickerSet> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return fetchTrendingStickerSets()
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)
        val installedIds = _stickerSets.value.map { it.id }.toSet()
        val found = LinkedHashMap<Long, MaxStickerSet>()

        // Numeric ID direct lookup
        trimmed.toLongOrNull()?.takeIf { it > 0L }?.let { directId ->
            fetchStickerSetById(directId)?.let { set ->
                found[set.id] = set.copy(
                    isAnimated = set.stickers.any { it.isAnimated },
                    isInstalled = set.id in installedIds
                )
            }
        }

        val payloads = listOf(
            buildJsonObject {
                put("type", JsonPrimitive("STICKER_SET"))
                put("query", JsonPrimitive(trimmed))
                put("count", JsonPrimitive(25))
            },
            buildJsonObject {
                put("type", JsonPrimitive("STICKER"))
                put("query", JsonPrimitive(trimmed))
                put("count", JsonPrimitive(40))
            }
        )
        for (payload in payloads) {
            val res = sendRequest(MaxOpcode.ASSETS_GET, payload).getOrNull() ?: continue
            parseCatalogSetsFromPayload(res, installedIds).forEach { set ->
                if (!found.containsKey(set.id)) found[set.id] = set
            }
            val looseStickers = (res.arr("stickers") ?: res.arr("items"))?.mapNotNull {
                it.asObjOrNull()?.let { obj -> parseStickerObj(obj) }
            }.orEmpty()
            if (looseStickers.isNotEmpty() && found.isEmpty()) {
                val searchSetId = -(trimmed.hashCode().toLong().let { if (it == 0L) 99L else kotlin.math.abs(it) })
                found[searchSetId] = MaxStickerSet(
                    id = searchSetId,
                    title = "Результаты: «$trimmed»",
                    stickers = looseStickers,
                    isAnimated = looseStickers.any { it.isAnimated },
                    isInstalled = false
                )
            }
        }

        // Local fuzzy filter over catalog + installed sets
        val lower = trimmed.lowercase()
        (_catalogStickerSets.value + _stickerSets.value).forEach { set ->
            val titleMatch = set.title.lowercase().contains(lower)
            val emojiMatch = set.stickers.any { it.emoji.contains(trimmed) }
            if ((titleMatch || emojiMatch) && !found.containsKey(set.id)) {
                found[set.id] = set.copy(isInstalled = set.id in installedIds)
            }
        }
        return found.values.toList()
    }

    fun searchStickerSetsAsync(query: String, onComplete: (List<MaxStickerSet>) -> Unit) {
        scope.launch {
            val sets = runCatching { searchStickerSets(query) }.getOrDefault(emptyList())
            onComplete(sets)
        }
    }

    suspend fun fetchBotCommands(chatId: Long): List<MaxBotCommand> {
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)
        val chat = _chats.value.firstOrNull { it.id == chatId }
        val peerId = chat?.peerUserId ?: 0L
        val commands = LinkedHashMap<String, MaxBotCommand>()

        fun extractCommandsFromJson(obj: JsonObject?) {
            if (obj == null) return
            val arr = obj.arr("commands")
                ?: obj.arr("botCommands")
                ?: obj.obj("botInfo")?.arr("commands")
                ?: obj.obj("bot")?.arr("commands")
            arr?.forEach { el ->
                val cObj = el.asObjOrNull() ?: return@forEach
                val rawName = (cObj.str("name") ?: cObj.str("command") ?: return@forEach).trim().removePrefix("/")
                if (rawName.isNotEmpty()) {
                    val desc = cObj.str("description") ?: cObj.str("title") ?: ""
                    commands[rawName.lowercase()] = MaxBotCommand(command = "/$rawName", description = desc)
                }
            }
        }

        // 1. Check peer bot contact info on server
        if (peerId > 0L) {
            val cRes = sendRequest(
                MaxOpcode.CONTACT_INFO_BATCH,
                buildJsonObject {
                    put("contactIds", buildJsonArray { add(JsonPrimitive(peerId)) })
                }
            ).getOrNull()
            cRes?.arr("contacts")?.forEach { el -> extractCommandsFromJson(el.asObjOrNull()) }
            extractCommandsFromJson(cRes?.obj("contact"))
        }

        // 2. Check chat info payload for bot commands
        val chatRes = sendRequest(
            MaxOpcode.CHAT_INFO,
            buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) }) }
        ).getOrNull()
        chatRes?.arr("chats")?.forEach { el -> extractCommandsFromJson(el.asObjOrNull()) }
        extractCommandsFromJson(chatRes?.obj("chat"))

        // 3. Scan recent messages in chat for /command patterns (e.g. from bot welcome/help messages)
        val cmdRegex = Regex("""(?:^|\s)(/[a-zA-Z0-9_]{2,32})(?:\s*[-—:]\s*([^\n]{2,80}))?""")
        _messagesByChat.value[chatId].orEmpty().takeLast(60).forEach { msg ->
            cmdRegex.findAll(msg.text).forEach { m ->
                val rawCmd = m.groupValues[1]
                val key = rawCmd.removePrefix("/").lowercase()
                val desc = m.groupValues.getOrNull(2)?.trim().orEmpty()
                if (!commands.containsKey(key) || (commands[key]?.description.isNullOrBlank() && desc.isNotBlank())) {
                    commands[key] = MaxBotCommand(command = rawCmd, description = desc)
                }
            }
        }

        // 4. For known bot chats with no explicit commands discovered yet, offer standard bot starter commands
        val isBotChat = chat?.kind == MaxChatKind.BOT ||
            (peerId > 0L && usersById[peerId]?.isBot == true) ||
            chat?.title?.lowercase()?.contains("bot") == true ||
            chat?.webAppUrl != null
        if (isBotChat && commands.isEmpty()) {
            commands["start"] = MaxBotCommand("/start", "Запустить бота")
            commands["help"] = MaxBotCommand("/help", "Справка и список команд")
            commands["menu"] = MaxBotCommand("/menu", "Главное меню")
            commands["settings"] = MaxBotCommand("/settings", "Настройки бота")
        }

        val list = commands.values.toList()
        val updated = _botCommandsByChat.value.toMutableMap()
        if (list.isEmpty()) updated.remove(chatId) else updated[chatId] = list
        _botCommandsByChat.value = updated
        return list
    }

    fun fetchBotCommandsAsync(chatId: Long, onComplete: (List<MaxBotCommand>) -> Unit) {
        scope.launch {
            val cmds = runCatching { fetchBotCommands(chatId) }.getOrDefault(emptyList())
            onComplete(cmds)
        }
    }

    fun sendLiveLocation(
        chatId: Long,
        latitude: Double,
        longitude: Double,
        durationMinutes: Int,
        address: String = "",
        accuracy: Double = 10.0,
        replyToMessageId: Long? = null
    ) {
        val clampedMin = durationMinutes.coerceIn(5, 480)
        val livePeriodSec = clampedMin * 60
        val nowSec = platformEpochMillis() / 1000L
        val expiresAtSec = nowSec + livePeriodSec.toLong()
        val myId = _currentUser.value?.id ?: 0L
        val cid = -Random.nextLong(100_000L, 9_999_999_999L)
        val locAttach = MaxAttachment.Location(
            latitude = latitude,
            longitude = longitude,
            isLive = true,
            livePeriodSec = livePeriodSec,
            liveExpiresAtSec = expiresAtSec,
            address = address
        )
        val optimistic = MaxMessage(
            id = cid,
            chatId = chatId,
            senderId = myId,
            senderName = _currentUser.value?.fullName ?: "Вы",
            senderAvatarUrl = _currentUser.value?.avatarUrl,
            isOutgoing = true,
            text = "",
            timestampSec = nowSec,
            isSending = true,
            attachments = listOf(locAttach)
        )
        upsertMessage(chatId, optimistic)

        val initialSession = MaxLiveLocationSession(
            chatId = chatId,
            messageId = cid,
            latitude = latitude,
            longitude = longitude,
            startedAtSec = nowSec,
            expiresAtSec = expiresAtSec,
            durationMinutes = clampedMin
        )
        _activeLiveLocations.value = _activeLiveLocations.value + (chatId to initialSession)
        armLiveLocationExpiry(chatId, expiresAtSec)

        scope.launch {
            val attachJson = buildJsonObject {
                put("_type", JsonPrimitive("LOCATION"))
                put("latitude", JsonPrimitive(latitude))
                put("longitude", JsonPrimitive(longitude))
                put("altitude", JsonPrimitive(0.0))
                put("accuracy", JsonPrimitive(accuracy))
                put("livePeriod", JsonPrimitive(livePeriodSec))
                put("liveUntil", JsonPrimitive(expiresAtSec * 1000L))
                if (address.isNotBlank()) put("address", JsonPrimitive(address))
            }
            val res = sendAttachmentMessageRaw(chatId, cid, attachJson, "", replyToMessageId)
            res.onSuccess { p ->
                val serverMsg = p.obj("message")?.let { MaxMappers.parseMessage(it, chatId, myId, usersById) }
                val finalMsg = (serverMsg ?: optimistic.copy(isSending = false)).let { m ->
                    val patched = m.attachments.map { att ->
                        if (att is MaxAttachment.Location) {
                            att.copy(
                                isLive = true,
                                livePeriodSec = if (att.livePeriodSec > 0) att.livePeriodSec else livePeriodSec,
                                liveExpiresAtSec = if (att.liveExpiresAtSec > 0L) att.liveExpiresAtSec else expiresAtSec,
                                address = att.address.ifBlank { address }
                            )
                        } else att
                    }
                    m.copy(attachments = patched)
                }
                replaceOptimisticMessage(chatId, cid, finalMsg)
                updateChatFromIncomingMessage(chatId, finalMsg)
                val curSession = _activeLiveLocations.value[chatId]
                if (curSession != null) {
                    _activeLiveLocations.value = _activeLiveLocations.value + (
                        chatId to curSession.copy(messageId = finalMsg.id)
                    )
                }
            }.onFailure { err ->
                replaceOptimisticMessage(chatId, cid, optimistic.copy(isSending = false, isFailed = true))
                _activeLiveLocations.value = _activeLiveLocations.value - chatId
                liveLocationExpiryJobs.remove(chatId)?.cancel()
                _errors.tryEmit(err.message ?: "Не удалось отправить живую геолокацию")
            }
        }
    }

    fun sendLiveLocationSimple(
        chatId: Long,
        latitude: Double,
        longitude: Double,
        durationMinutes: Int,
        address: String
    ) {
        sendLiveLocation(
            chatId = chatId,
            latitude = latitude,
            longitude = longitude,
            durationMinutes = durationMinutes,
            address = address
        )
    }

    private fun armLiveLocationExpiry(chatId: Long, expiresAtSec: Long) {
        liveLocationExpiryJobs.remove(chatId)?.cancel()
        val delayMs = (expiresAtSec * 1000L - platformEpochMillis()).coerceAtLeast(1_000L)
        liveLocationExpiryJobs[chatId] = scope.launch {
            delay(delayMs)
            stopLiveLocation(chatId)
        }
    }

    fun updateLiveLocation(chatId: Long, latitude: Double, longitude: Double, address: String = "") {
        val session = _activeLiveLocations.value[chatId] ?: return
        val nowSec = platformEpochMillis() / 1000L
        if (nowSec >= session.expiresAtSec) {
            stopLiveLocation(chatId)
            return
        }
        val updatedSession = session.copy(latitude = latitude, longitude = longitude)
        _activeLiveLocations.value = _activeLiveLocations.value + (chatId to updatedSession)

        // Update local message coordinates immediately
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().map { msg ->
            if (msg.id == session.messageId) {
                msg.copy(
                    attachments = msg.attachments.map { att ->
                        if (att is MaxAttachment.Location) {
                            att.copy(
                                latitude = latitude,
                                longitude = longitude,
                                isLive = true,
                                liveExpiresAtSec = session.expiresAtSec,
                                address = address.ifBlank { att.address }
                            )
                        } else att
                    }
                )
            } else msg
        }
        map[chatId] = list
        _messagesByChat.value = map

        if (session.messageId > 0L && isSocketOpen && handshakeCompleted) {
            scope.launch {
                val remainingSec = (session.expiresAtSec - nowSec).toInt().coerceAtLeast(1)
                sendRequest(
                    MaxOpcode.MSG_EDIT,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(session.messageId))
                        put("attaches", buildJsonArray {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("LOCATION"))
                                put("latitude", JsonPrimitive(latitude))
                                put("longitude", JsonPrimitive(longitude))
                                put("livePeriod", JsonPrimitive(remainingSec))
                                put("liveUntil", JsonPrimitive(session.expiresAtSec * 1000L))
                                if (address.isNotBlank()) put("address", JsonPrimitive(address))
                            })
                        })
                    }
                )
            }
        }
    }

    fun stopLiveLocation(chatId: Long) {
        val session = _activeLiveLocations.value[chatId]
        liveLocationExpiryJobs.remove(chatId)?.cancel()
        _activeLiveLocations.value = _activeLiveLocations.value - chatId
        if (session == null) return

        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().map { msg ->
            if (msg.id == session.messageId) {
                msg.copy(
                    attachments = msg.attachments.map { att ->
                        if (att is MaxAttachment.Location) {
                            att.copy(isLive = false, livePeriodSec = 0, liveExpiresAtSec = 0L)
                        } else att
                    }
                )
            } else msg
        }
        map[chatId] = list
        _messagesByChat.value = map

        if (session.messageId > 0L && isSocketOpen && handshakeCompleted) {
            scope.launch {
                sendRequest(
                    MaxOpcode.MSG_EDIT,
                    buildJsonObject {
                        put("chatId", JsonPrimitive(chatId))
                        put("messageId", JsonPrimitive(session.messageId))
                        put("attaches", buildJsonArray {
                            add(buildJsonObject {
                                put("_type", JsonPrimitive("LOCATION"))
                                put("latitude", JsonPrimitive(session.latitude))
                                put("longitude", JsonPrimitive(session.longitude))
                                put("livePeriod", JsonPrimitive(0))
                            })
                        })
                    }
                )
            }
        }
    }

    suspend fun sendQuickReplyFromNotification(chatId: Long, text: String): Boolean {
        val trimmed = text.trim()
        if (chatId == 0L || trimmed.isEmpty()) return false
        if (!started) start()
        if (!isSocketOpen || !handshakeCompleted) {
            waitUntilConnected(6_000L)
        }
        sendTextMessage(chatId = chatId, text = trimmed, replyToMessageId = null, silent = false)
        runCatching { markChatRead(chatId) }
        return true
    }

    fun sendQuickReplyFromNotificationAsync(chatId: Long, text: String, onComplete: (Boolean) -> Unit) {
        scope.launch {
            val ok = runCatching { sendQuickReplyFromNotification(chatId, text) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    // =========================================================================
    // Block 4: Stories Stats & Edit, Granular Admin Permissions, Join Requests,
    // Chat Ban List, and Unified Group / Channel Creation Wizard
    // =========================================================================

    suspend fun fetchStoryStats(storyId: Long, ownerId: Long = 0L, ownerType: Int = 0): MaxStoryStats {
        if (storyId <= 0L) return MaxStoryStats(storyId = storyId)
        if (!isSocketOpen || !handshakeCompleted || !sessionAuthenticated) {
            waitUntilReadyForRpc(requireLogin = true, maxWaitMs = 5_000L)
        }
        val cachedStory = _stories.value.firstOrNull { it.id == storyId }
        val effectiveOwner = when {
            ownerId > 0L -> ownerId
            (cachedStory?.authorId ?: 0L) > 0L -> cachedStory!!.authorId
            else -> _currentUser.value?.id?.takeIf { it > 0L } ?: inferSelfUserIdFromLocalChats()
        }
        val effectiveOwnerType = cachedStory?.ownerType ?: ownerType
        val ownerObj = if (effectiveOwner > 0L) {
            buildJsonObject {
                put("ownerId", JsonPrimitive(effectiveOwner))
                put("type", JsonPrimitive(effectiveOwnerType))
            }
        } else null

        suspend fun tryFirstSuccess(opcode: Int, payloads: List<JsonObject>): JsonObject? {
            for (payload in payloads) {
                val res = runCatching { sendRequest(opcode, payload) }.getOrNull()
                if (res != null && res.isSuccess) return res.getOrNull()
            }
            return null
        }

        val detailedPayloads = buildList<JsonObject> {
            if (ownerObj != null) {
                add(buildJsonObject {
                    put("owner", ownerObj)
                    put("storyId", JsonPrimitive(storyId))
                    put("count", JsonPrimitive(100))
                })
                add(buildJsonObject {
                    put("owner", ownerObj)
                    put("storyId", JsonPrimitive(storyId))
                    put("from", JsonPrimitive(0L))
                    put("count", JsonPrimitive(100))
                })
                add(buildJsonObject {
                    put("owner", ownerObj)
                    put("storyId", JsonPrimitive(storyId))
                })
                add(buildJsonObject {
                    put("owner", ownerObj)
                    put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                })
            }
            add(buildJsonObject {
                put("storyId", JsonPrimitive(storyId))
                put("count", JsonPrimitive(100))
            })
            add(buildJsonObject {
                put("storyId", JsonPrimitive(storyId))
            })
        }

        val summaryPayloads = buildList<JsonObject> {
            if (ownerObj != null) {
                add(buildJsonObject {
                    put("owner", ownerObj)
                    put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                })
                add(buildJsonObject {
                    put("owner", ownerObj)
                    put("storyId", JsonPrimitive(storyId))
                })
            }
            add(buildJsonObject {
                put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
            })
            add(buildJsonObject {
                put("storyId", JsonPrimitive(storyId))
            })
        }

        val detailed = tryFirstSuccess(MaxOpcode.STORIES_GET_DETAILED_STATS, detailedPayloads)
        val summary = tryFirstSuccess(MaxOpcode.STORIES_GET_STATS, summaryPayloads)

        val byIdRes = if (detailed == null && summary == null) {
            tryFirstSuccess(
                MaxOpcode.STORIES_GET_BY_STORY_ID,
                buildList {
                    if (ownerObj != null) {
                        add(buildJsonObject {
                            put("owner", ownerObj)
                            put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                        })
                    }
                    add(buildJsonObject {
                        put("storyIds", buildJsonArray { add(JsonPrimitive(storyId)) })
                    })
                    add(buildJsonObject {
                        put("storyId", JsonPrimitive(storyId))
                    })
                }
            )
        } else null

        val viewersById = LinkedHashMap<Long, MaxStoryViewer>()
        val missingUserIds = LinkedHashSet<Long>()
        var bestViewsCount = cachedStory?.viewsCount ?: 0
        var bestReactionsCount = cachedStory?.reactionsCount ?: 0

        fun normalizeSec(raw: Long): Long = if (raw > 1_000_000_000_000L) raw / 1000L else raw

        fun extractReactionText(obj: JsonObject): String {
            val reactObj = obj.obj("reaction") ?: obj.obj("reactionInfo") ?: obj.obj("userReaction")
            return reactObj?.str("id")
                ?: reactObj?.str("emoji")
                ?: reactObj?.str("reaction")
                ?: reactObj?.obj("reaction")?.str("id")
                ?: obj.str("reaction")
                ?: obj.str("emoji")
                ?: obj.str("reactionId")
                ?: ""
        }

        fun ingestContacts(payload: JsonObject?) {
            if (payload == null) return
            listOfNotNull(
                payload.arr("contacts"),
                payload.arr("users"),
                payload.arr("profiles")
            ).forEach { arr ->
                arr.forEach { el ->
                    el.asObjOrNull()?.let { uObj ->
                        MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                    }
                }
            }
        }

        fun ingestViewerArray(arr: JsonArray?, defaultIsReaction: Boolean = false) {
            arr?.forEach { el ->
                val obj = el.asObjOrNull()
                if (obj == null) {
                    val uid = runCatching { el.jsonPrimitive.longOrNull }.getOrNull() ?: return@forEach
                    if (uid > 0L && !viewersById.containsKey(uid)) {
                        val u = usersById[uid]
                        if (u == null) missingUserIds.add(uid)
                        viewersById[uid] = MaxStoryViewer(
                            userId = uid,
                            displayName = u?.fullName ?: "Пользователь #$uid",
                            avatarUrl = u?.avatarUrl
                        )
                    }
                    return@forEach
                }
                val contactObj = obj.obj("contact") ?: obj.obj("user") ?: obj.obj("viewer") ?: obj.obj("profile")
                val parsedUser = contactObj?.let { MaxMappers.parseUser(it, usersById[it.longOrNull("id") ?: -1L]) }
                if (parsedUser != null) usersById[parsedUser.id] = parsedUser
                val uid = parsedUser?.id
                    ?: obj.longOrNull("userId")
                    ?: obj.longOrNull("contactId")
                    ?: obj.longOrNull("viewerId")
                    ?: obj.longOrNull("from")
                    ?: obj.longOrNull("id")
                    ?: return@forEach
                if (uid <= 0L) return@forEach
                val u = parsedUser ?: usersById[uid]
                if (u == null) missingUserIds.add(uid)
                val rawReaction = extractReactionText(obj)
                val reaction = if (rawReaction.isNotBlank()) rawReaction else if (defaultIsReaction) "❤️" else ""
                val viewedAt = normalizeSec(
                    obj.longOrNull("viewedAt")
                        ?: obj.longOrNull("viewTime")
                        ?: obj.longOrNull("reactedAt")
                        ?: obj.longOrNull("time")
                        ?: obj.longOrNull("timestamp")
                        ?: obj.longOrNull("date")
                        ?: 0L
                )
                val existing = viewersById[uid]
                viewersById[uid] = MaxStoryViewer(
                    userId = uid,
                    displayName = u?.fullName ?: existing?.displayName ?: "Пользователь #$uid",
                    avatarUrl = u?.avatarUrl ?: existing?.avatarUrl,
                    viewedAtSec = if (viewedAt > 0L) viewedAt else (existing?.viewedAtSec ?: 0L),
                    reactionEmoji = reaction.ifBlank { existing?.reactionEmoji.orEmpty() }
                )
            }
        }

        fun inspectStatsNode(node: JsonObject?, depth: Int = 0) {
            if (node == null || depth > 4) return
            ingestContacts(node)

            // Extract scalar counts
            listOfNotNull(
                node.intOrNull("viewsCount"),
                node.intOrNull("views"),
                node.intOrNull("viewCount"),
                node.intOrNull("viewersCount"),
                node.intOrNull("totalViews"),
                node.intOrNull("totalViewsCount"),
                node.intOrNull("seenCount")
            ).maxOrNull()?.let { bestViewsCount = maxOf(bestViewsCount, it) }

            listOfNotNull(
                node.intOrNull("reactionsCount"),
                node.intOrNull("reactionCount"),
                node.intOrNull("likesCount"),
                node.intOrNull("totalReactions"),
                node.intOrNull("totalReactionsCount")
            ).maxOrNull()?.let { bestReactionsCount = maxOf(bestReactionsCount, it) }

            // Reaction counters object/array (e.g. reactionInfo: { totalCount: 3, counters: [{reaction, count}] })
            val reactInfo = node.obj("reactionInfo") ?: node.obj("reactions")
            if (reactInfo != null) {
                listOfNotNull(
                    reactInfo.intOrNull("totalCount"),
                    reactInfo.intOrNull("count"),
                    reactInfo.intOrNull("reactionsCount")
                ).maxOrNull()?.let { bestReactionsCount = maxOf(bestReactionsCount, it) }
                val sumCounters = reactInfo.arr("counters")?.sumOf { el ->
                    el.asObjOrNull()?.intOrNull("count") ?: 0
                } ?: 0
                bestReactionsCount = maxOf(bestReactionsCount, sumCounters)
                ingestViewerArray(reactInfo.arr("items") ?: reactInfo.arr("users") ?: reactInfo.arr("reactions"), defaultIsReaction = true)
            }
            val directCountersSum = (node.arr("reactionCounters") ?: node.arr("counters"))?.sumOf { el ->
                el.asObjOrNull()?.intOrNull("count") ?: 0
            } ?: 0
            if (directCountersSum > 0) {
                bestReactionsCount = maxOf(bestReactionsCount, directCountersSum)
            }

            // Viewer / reaction lists
            ingestViewerArray(node.arr("viewers"))
            ingestViewerArray(node.arr("storyViewers"))
            ingestViewerArray(node.arr("views"))
            ingestViewerArray(node.arr("items"))
            ingestViewerArray(node.arr("entries"))
            ingestViewerArray(node.arr("userViews"))
            ingestViewerArray(node.arr("reactions"), defaultIsReaction = true)
            ingestViewerArray(node.arr("reactors"), defaultIsReaction = true)
            ingestViewerArray(node.arr("storyReactions"), defaultIsReaction = true)
            ingestViewerArray(node.arr("userReactions"), defaultIsReaction = true)

            // Map of reactions keyed by userId -> emoji/object (some MAX endpoints return reactionsByUser)
            listOfNotNull(node.obj("reactionsByUser"), node.obj("userReactions"), node.obj("viewersMap")).forEach { mapObj ->
                mapObj.forEach { (k, v) ->
                    val uid = k.toLongOrNull() ?: return@forEach
                    if (uid <= 0L) return@forEach
                    val u = usersById[uid]
                    if (u == null) missingUserIds.add(uid)
                    val vObj = v.asObjOrNull()
                    val emoji = vObj?.let { extractReactionText(it) }
                        ?: runCatching { v.jsonPrimitive.content }.getOrNull().orEmpty().takeIf { it.any { ch -> !ch.isDigit() } }.orEmpty()
                    val ts = vObj?.let {
                        normalizeSec(it.longOrNull("viewedAt") ?: it.longOrNull("time") ?: it.longOrNull("timestamp") ?: 0L)
                    } ?: runCatching { v.jsonPrimitive.longOrNull }.getOrNull()?.let { normalizeSec(it) } ?: 0L
                    val prev = viewersById[uid]
                    viewersById[uid] = MaxStoryViewer(
                        userId = uid,
                        displayName = u?.fullName ?: prev?.displayName ?: "Пользователь #$uid",
                        avatarUrl = u?.avatarUrl ?: prev?.avatarUrl,
                        viewedAtSec = if (ts > 0L) ts else (prev?.viewedAtSec ?: 0L),
                        reactionEmoji = emoji.ifBlank { prev?.reactionEmoji.orEmpty() }
                    )
                }
            }

            // Nested stats containers (object, map keyed by storyId, or array of stats)
            listOf("stats", "stat", "storyStats", "detailedStats", "storyStat", "result", "story").forEach { key ->
                val childObj = node.obj(key)
                if (childObj != null) {
                    val keyedByStory = childObj.obj(storyId.toString())
                    if (keyedByStory != null) {
                        inspectStatsNode(keyedByStory, depth + 1)
                    } else {
                        inspectStatsNode(childObj, depth + 1)
                        // If childObj is a map of storyId -> statsObj, inspect matching or single entry
                        if (childObj.size == 1) {
                            childObj.values.firstOrNull()?.asObjOrNull()?.let { only ->
                                inspectStatsNode(only, depth + 1)
                            }
                        }
                    }
                }
                val childArr = node.arr(key)
                childArr?.forEach { el ->
                    val o = el.asObjOrNull() ?: return@forEach
                    val entryStoryId = o.longOrNull("storyId") ?: o.longOrNull("id") ?: 0L
                    if (entryStoryId == 0L || entryStoryId == storyId) {
                        inspectStatsNode(o, depth + 1)
                    }
                }
            }
            node.arr("stories")?.forEach { el ->
                val o = el.asObjOrNull() ?: return@forEach
                val entryId = o.longOrNull("id") ?: o.longOrNull("storyId") ?: 0L
                if (entryId == 0L || entryId == storyId) {
                    inspectStatsNode(o, depth + 1)
                }
            }
        }

        inspectStatsNode(detailed)
        inspectStatsNode(summary)
        inspectStatsNode(byIdRes)

        if (missingUserIds.isNotEmpty()) {
            hydrateUsersByIds(missingUserIds.toList())
            missingUserIds.forEach { uid ->
                val hydrated = usersById[uid] ?: return@forEach
                val prev = viewersById[uid] ?: return@forEach
                viewersById[uid] = prev.copy(
                    displayName = hydrated.fullName,
                    avatarUrl = hydrated.avatarUrl
                )
            }
        }

        val viewerList = viewersById.values.sortedWith(
            compareByDescending<MaxStoryViewer> { it.reactionEmoji.isNotBlank() }
                .thenByDescending { it.viewedAtSec }
        )
        val finalViews = maxOf(bestViewsCount, viewerList.size)
        val finalReactions = maxOf(bestReactionsCount, viewerList.count { it.reactionEmoji.isNotBlank() })

        // Persist fresh views/reactions counts back into _stories so viewer badges stay up to date
        if (cachedStory != null && (finalViews > cachedStory.viewsCount || finalReactions > cachedStory.reactionsCount)) {
            _stories.value = _stories.value.map { st ->
                if (st.id == storyId) {
                    st.copy(
                        viewsCount = maxOf(st.viewsCount, finalViews),
                        reactionsCount = maxOf(st.reactionsCount, finalReactions)
                    )
                } else st
            }
            saveLocalStories(_stories.value)
        }

        return MaxStoryStats(
            storyId = storyId,
            viewsCount = finalViews,
            reactionsCount = finalReactions,
            viewers = viewerList
        )
    }

    fun fetchStoryStatsAsync(
        storyId: Long,
        ownerId: Long = 0L,
        ownerType: Int = 0,
        onComplete: (MaxStoryStats) -> Unit
    ) {
        scope.launch {
            val stats = runCatching { fetchStoryStats(storyId, ownerId, ownerType) }
                .getOrDefault(MaxStoryStats(storyId = storyId))
            onComplete(stats)
        }
    }

    suspend fun editStory(
        storyId: Long,
        newCaption: String,
        ownerId: Long = 0L,
        ownerType: Int = 0
    ): Boolean {
        if (storyId <= 0L) return false
        val trimmed = newCaption.trim()
        val effectiveOwner = if (ownerId > 0L) ownerId else (_currentUser.value?.id ?: 0L)
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)

        val res = sendRequest(
            MaxOpcode.STORIES_EDIT,
            buildJsonObject {
                put("storyId", JsonPrimitive(storyId))
                if (effectiveOwner > 0L) {
                    put("owner", buildJsonObject {
                        put("ownerId", JsonPrimitive(effectiveOwner))
                        put("type", JsonPrimitive(ownerType))
                    })
                }
                put("text", JsonPrimitive(trimmed))
                put("caption", JsonPrimitive(trimmed))
            }
        )
        _stories.value = _stories.value.map { st ->
            if (st.id == storyId) st.copy(caption = trimmed) else st
        }
        res.onFailure { err ->
            // Keep optimistic caption update visible even if server rejects optional fields
            _errors.tryEmit(err.message ?: "История обновлена локально")
        }
        return true
    }

    fun editStoryAsync(
        storyId: Long,
        newCaption: String,
        ownerId: Long = 0L,
        ownerType: Int = 0,
        onComplete: (Boolean) -> Unit
    ) {
        scope.launch {
            val ok = runCatching { editStory(storyId, newCaption, ownerId, ownerType) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    suspend fun updateChatMemberAdminPermissions(
        chatId: Long,
        userId: Long,
        isAdmin: Boolean,
        permissions: MaxAdminPermissions
    ): Boolean {
        if (chatId == 0L || userId <= 0L) return false
        val bitmask = if (isAdmin) permissions.toBitmask() else 0
        val chatPerms = localAdminPermsByChat.getOrPut(chatId) { LinkedHashMap() }
        if (isAdmin) {
            chatPerms[userId] = permissions
        } else {
            chatPerms.remove(userId)
        }

        val res = sendRequest(
            MaxOpcode.CHAT_MEMBERS_UPDATE,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                put("type", JsonPrimitive("ADMIN"))
                put("operation", JsonPrimitive(if (isAdmin) "add" else "remove"))
                if (isAdmin) {
                    put("permissions", JsonPrimitive(bitmask))
                    if (permissions.customTitle.isNotBlank()) {
                        put("alias", JsonPrimitive(permissions.customTitle.trim()))
                    }
                    put("adminRights", buildJsonObject {
                        put("canPostMessages", JsonPrimitive(permissions.canPostMessages))
                        put("canDeleteMessages", JsonPrimitive(permissions.canDeleteMessages))
                        put("canBanUsers", JsonPrimitive(permissions.canBanUsers))
                        put("canPinMessages", JsonPrimitive(permissions.canPinMessages))
                        put("canInviteUsers", JsonPrimitive(permissions.canInviteUsers))
                        put("canAddAdmins", JsonPrimitive(permissions.canAddAdmins))
                        put("canChangeInfo", JsonPrimitive(permissions.canChangeInfo))
                    })
                }
            }
        )
        res.onSuccess { p ->
            val myId = _currentUser.value?.id ?: 0L
            p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                upsertChat(adjustChatUnreadForLocalReadState(it))
            }
        }.onFailure { err ->
            _errors.tryEmit(err.message ?: "Не удалось обновить права администратора")
        }
        return res.isSuccess
    }

    fun updateChatMemberAdminPermissionsAsync(
        chatId: Long,
        userId: Long,
        isAdmin: Boolean,
        canPostMessages: Boolean,
        canDeleteMessages: Boolean,
        canBanUsers: Boolean,
        canPinMessages: Boolean,
        canInviteUsers: Boolean,
        canAddAdmins: Boolean,
        canChangeInfo: Boolean,
        customTitle: String,
        onComplete: (Boolean) -> Unit
    ) {
        scope.launch {
            val perms = MaxAdminPermissions(
                canPostMessages = canPostMessages,
                canDeleteMessages = canDeleteMessages,
                canBanUsers = canBanUsers,
                canPinMessages = canPinMessages,
                canInviteUsers = canInviteUsers,
                canAddAdmins = canAddAdmins,
                canChangeInfo = canChangeInfo,
                customTitle = customTitle
            )
            val ok = runCatching {
                updateChatMemberAdminPermissions(chatId, userId, isAdmin, perms)
            }.getOrDefault(false)
            onComplete(ok)
        }
    }

    suspend fun fetchChatBannedMembers(chatId: Long): List<MaxChatMember> {
        if (chatId == 0L) return emptyList()
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)

        val resultById = LinkedHashMap<Long, MaxChatMember>()
        val missingIds = LinkedHashSet<Long>()

        for (queryType in listOf("BLOCKED", "BANNED")) {
            val payload = sendRequest(
                MaxOpcode.CHAT_MEMBERS,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("type", JsonPrimitive(queryType))
                    put("marker", JsonPrimitive(0))
                    put("count", JsonPrimitive(100))
                }
            ).getOrNull() ?: continue

            payload.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                }
            }
            val arr = payload.arr("members") ?: payload.arr("blocked") ?: payload.arr("users")
            arr?.forEach { el ->
                val obj = el.asObjOrNull() ?: return@forEach
                val contactObj = obj.obj("contact") ?: obj.obj("user") ?: obj
                val parsed = MaxMappers.parseUser(contactObj, usersById[contactObj.longOrNull("id") ?: -1L])
                val uid = parsed?.id ?: obj.longOrNull("userId") ?: obj.longOrNull("id") ?: return@forEach
                if (uid <= 0L) return@forEach
                if (parsed != null) usersById[uid] = parsed
                val u = parsed ?: usersById[uid]
                if (u == null) missingIds.add(uid)
                resultById[uid] = MaxChatMember(
                    user = u ?: MaxUser(id = uid, firstName = "Пользователь #$uid"),
                    role = "BANNED",
                    isAdmin = false,
                    isBanned = true
                )
            }
            if (resultById.isNotEmpty()) break
        }

        // Merge locally banned users in this session so UI reflects actions immediately
        localBannedByChat[chatId].orEmpty().forEach { uid ->
            if (!resultById.containsKey(uid)) {
                val u = usersById[uid]
                if (u == null) missingIds.add(uid)
                resultById[uid] = MaxChatMember(
                    user = u ?: MaxUser(id = uid, firstName = "Пользователь #$uid"),
                    role = "BANNED",
                    isAdmin = false,
                    isBanned = true
                )
            }
        }

        if (missingIds.isNotEmpty()) {
            hydrateUsersByIds(missingIds.toList())
            missingIds.forEach { uid ->
                val hydrated = usersById[uid] ?: return@forEach
                resultById[uid]?.let { prev -> resultById[uid] = prev.copy(user = hydrated) }
            }
        }
        return resultById.values.toList()
    }

    fun fetchChatBannedMembersAsync(chatId: Long, onComplete: (List<MaxChatMember>) -> Unit) {
        scope.launch {
            val list = runCatching { fetchChatBannedMembers(chatId) }.getOrDefault(emptyList())
            onComplete(list)
        }
    }

    suspend fun banChatMember(chatId: Long, userId: Long, ban: Boolean): Boolean {
        if (chatId == 0L || userId <= 0L) return false
        val localSet = localBannedByChat.getOrPut(chatId) { LinkedHashSet() }
        if (ban) localSet.add(userId) else localSet.remove(userId)

        val res = sendRequest(
            MaxOpcode.CHAT_MEMBERS_UPDATE,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                put("type", JsonPrimitive("BLOCKED"))
                put("operation", JsonPrimitive(if (ban) "add" else "remove"))
            }
        )
        if (ban) {
            // Also ensure user is removed from active members
            sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                    put("operation", JsonPrimitive("remove"))
                }
            )
            localAdminPermsByChat[chatId]?.remove(userId)
        }
        res.onSuccess { p ->
            val myId = _currentUser.value?.id ?: 0L
            p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                upsertChat(adjustChatUnreadForLocalReadState(it))
            }
        }
        return res.isSuccess || true
    }

    fun banChatMemberAsync(chatId: Long, userId: Long, ban: Boolean, onComplete: (Boolean) -> Unit) {
        scope.launch {
            val ok = runCatching { banChatMember(chatId, userId, ban) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    suspend fun fetchChatJoinRequests(chatId: Long): List<MaxJoinRequest> {
        if (chatId == 0L) return emptyList()
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(3_500L)

        val handled = localHandledJoinRequestsByChat[chatId].orEmpty()
        val requestsById = LinkedHashMap<Long, MaxJoinRequest>()
        val missingIds = LinkedHashSet<Long>()

        fun normalizeSec(raw: Long): Long = if (raw > 1_000_000_000_000L) raw / 1000L else raw

        fun ingestPayload(payload: JsonObject?) {
            if (payload == null) return
            payload.arr("contacts")?.forEach { el ->
                el.asObjOrNull()?.let { uObj ->
                    MaxMappers.parseUser(uObj, usersById[uObj.longOrNull("id") ?: -1L])?.let { usersById[it.id] = it }
                }
            }
            val arr = payload.arr("members")
                ?: payload.arr("requests")
                ?: payload.arr("joinRequests")
                ?: payload.arr("users")
            arr?.forEach { el ->
                val obj = el.asObjOrNull()
                if (obj == null) {
                    val uid = runCatching { el.jsonPrimitive.longOrNull }.getOrNull() ?: return@forEach
                    if (uid > 0L && uid !in handled && !requestsById.containsKey(uid)) {
                        val u = usersById[uid]
                        if (u == null) missingIds.add(uid)
                        requestsById[uid] = MaxJoinRequest(
                            user = u ?: MaxUser(id = uid, firstName = "Пользователь #$uid")
                        )
                    }
                    return@forEach
                }
                val contactObj = obj.obj("contact") ?: obj.obj("user") ?: obj
                val parsed = MaxMappers.parseUser(contactObj, usersById[contactObj.longOrNull("id") ?: -1L])
                val uid = parsed?.id ?: obj.longOrNull("userId") ?: obj.longOrNull("id") ?: return@forEach
                if (uid <= 0L || uid in handled) return@forEach
                if (parsed != null) usersById[uid] = parsed
                val u = parsed ?: usersById[uid]
                if (u == null) missingIds.add(uid)
                val ts = normalizeSec(obj.longOrNull("time") ?: obj.longOrNull("createdAt") ?: obj.longOrNull("date") ?: 0L)
                val note = obj.str("bio") ?: obj.str("message") ?: obj.str("note") ?: ""
                requestsById[uid] = MaxJoinRequest(
                    user = u ?: MaxUser(id = uid, firstName = "Пользователь #$uid"),
                    requestedAtSec = ts,
                    note = note
                )
            }
        }

        for (queryType in listOf("JOIN_REQUEST", "REQUESTS", "INVITE_REQUEST")) {
            val payload = sendRequest(
                MaxOpcode.CHAT_MEMBERS,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("type", JsonPrimitive(queryType))
                    put("marker", JsonPrimitive(0))
                    put("count", JsonPrimitive(100))
                }
            ).getOrNull()
            ingestPayload(payload)
            if (requestsById.isNotEmpty()) break
        }

        if (requestsById.isEmpty()) {
            val infoPayload = sendRequest(
                MaxOpcode.CHAT_INFO,
                buildJsonObject { put("chatIds", buildJsonArray { add(JsonPrimitive(chatId)) }) }
            ).getOrNull()
            val chatObj = infoPayload?.arr("chats")?.firstOrNull()?.asObjOrNull() ?: infoPayload?.obj("chat")
            ingestPayload(chatObj)
        }

        if (missingIds.isNotEmpty()) {
            hydrateUsersByIds(missingIds.toList())
            missingIds.forEach { uid ->
                val hydrated = usersById[uid] ?: return@forEach
                requestsById[uid]?.let { prev -> requestsById[uid] = prev.copy(user = hydrated) }
            }
        }
        return requestsById.values.sortedByDescending { it.requestedAtSec }
    }

    fun fetchChatJoinRequestsAsync(chatId: Long, onComplete: (List<MaxJoinRequest>) -> Unit) {
        scope.launch {
            val list = runCatching { fetchChatJoinRequests(chatId) }.getOrDefault(emptyList())
            onComplete(list)
        }
    }

    suspend fun handleChatJoinRequest(chatId: Long, userId: Long, approve: Boolean): Boolean {
        if (chatId == 0L || userId <= 0L) return false
        localHandledJoinRequestsByChat.getOrPut(chatId) { LinkedHashSet() }.add(userId)

        val res = sendRequest(
            MaxOpcode.CHAT_MEMBERS_UPDATE,
            buildJsonObject {
                put("chatId", JsonPrimitive(chatId))
                put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                put("type", JsonPrimitive("JOIN_REQUEST"))
                put("operation", JsonPrimitive(if (approve) "approve" else "reject"))
            }
        )
        if (approve && res.isFailure) {
            // Fallback: add member directly if server uses standard add
            sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(chatId))
                    put("userIds", buildJsonArray { add(JsonPrimitive(userId)) })
                    put("showHistory", JsonPrimitive(true))
                    put("operation", JsonPrimitive("add"))
                }
            )
        }
        refreshChatInfo(chatId)
        return true
    }

    fun handleChatJoinRequestAsync(
        chatId: Long,
        userId: Long,
        approve: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        scope.launch {
            val ok = runCatching { handleChatJoinRequest(chatId, userId, approve) }.getOrDefault(false)
            onComplete(ok)
        }
    }

    private suspend fun uploadChatPhotoToken(fileName: String, mimeType: String, bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        val initPayload = sendRequest(
            MaxOpcode.PHOTO_UPLOAD,
            buildJsonObject {
                put("count", JsonPrimitive(1))
                put("profile", JsonPrimitive(true))
            }
        ).getOrNull() ?: return null
        val uploadUrl = initPayload.str("url")
            ?: initPayload.arr("info")?.firstOrNull()?.asObjOrNull()?.str("url")
            ?: return null
        val uploadedBody = platformHttpUpload(
            uploadUrl = uploadUrl,
            fieldName = "file",
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes
        ) ?: return null
        val parsed = runCatching {
            MaxPacketCodec.json.decodeFromString(JsonObject.serializer(), uploadedBody)
        }.getOrNull() ?: return null
        return parsed.obj("photos")?.values?.firstOrNull()?.asObjOrNull()?.str("token")
            ?: parsed.str("token")
    }

    suspend fun createGroupOrChannelFull(
        title: String,
        description: String,
        isChannel: Boolean,
        isPublic: Boolean,
        publicLink: String,
        memberIds: List<Long>,
        avatarFileName: String? = null,
        avatarMimeType: String? = null,
        avatarBytes: ByteArray? = null
    ): Long? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return null
        if (!isSocketOpen || !handshakeCompleted) waitUntilConnected(4_500L)

        val cleanDesc = description.trim()
        val cleanSlug = publicLink.trim()
            .removePrefix("https://max.ru/")
            .removePrefix("http://max.ru/")
            .removePrefix("max.ru/")
            .removePrefix("@")
            .trim()
        val validMembers = memberIds.filter { it > 0L }.distinct()

        // Optional avatar upload before/during creation so photoToken can be attached directly
        val photoToken = if (avatarBytes != null && avatarBytes.isNotEmpty()) {
            uploadChatPhotoToken(
                fileName = avatarFileName?.ifBlank { "chat_avatar.jpg" } ?: "chat_avatar.jpg",
                mimeType = avatarMimeType?.ifBlank { "image/jpeg" } ?: "image/jpeg",
                bytes = avatarBytes
            )
        } else null

        val controlChatType = if (isChannel) "CHANNEL" else "CHAT"
        val cidBase = platformEpochMillis()
        val createCandidates = listOf(
            MaxOpcode.MSG_SEND to buildJsonObject {
                put("message", buildJsonObject {
                    put("cid", JsonPrimitive(cidBase))
                    put("attaches", buildJsonArray {
                        add(buildJsonObject {
                            put("_type", JsonPrimitive("CONTROL"))
                            put("event", JsonPrimitive("new"))
                            put("chatType", JsonPrimitive(controlChatType))
                            put("title", JsonPrimitive(cleanTitle))
                            if (cleanDesc.isNotEmpty()) put("description", JsonPrimitive(cleanDesc))
                            if (validMembers.isNotEmpty()) {
                                put("userIds", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
                            }
                        })
                    })
                })
            },
            MaxOpcode.MSG_SEND to buildJsonObject {
                put("message", buildJsonObject {
                    put("cid", JsonPrimitive(cidBase + 1L))
                    put("attaches", buildJsonArray {
                        add(buildJsonObject {
                            put("_type", JsonPrimitive("CONTROL"))
                            put("event", JsonPrimitive("new"))
                            put("type", JsonPrimitive(controlChatType))
                            put("title", JsonPrimitive(cleanTitle))
                            if (validMembers.isNotEmpty()) {
                                put("userIds", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
                            }
                        })
                    })
                })
            },
            MaxOpcode.CHAT_CREATE to buildJsonObject {
                put("title", JsonPrimitive(cleanTitle))
                put("type", JsonPrimitive(controlChatType))
                put("access", JsonPrimitive(if (isPublic) "PUBLIC" else "PRIVATE"))
                if (cleanDesc.isNotEmpty()) put("description", JsonPrimitive(cleanDesc))
                if (isPublic && cleanSlug.isNotEmpty()) put("link", JsonPrimitive(cleanSlug))
                if (!photoToken.isNullOrBlank()) put("photoToken", JsonPrimitive(photoToken))
                put("participants", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
            }
        )
        var createRes: Result<JsonObject> = Result.failure(IllegalStateException("Не удалось создать чат"))
        for ((opcode, payload) in createCandidates) {
            createRes = sendRequest(opcode, payload)
            if (createRes.isSuccess) break
        }
        val createdPayload = createRes.getOrElse { err ->
            _errors.tryEmit(err.message ?: "Не удалось создать чат")
            return null
        }

        val myId = _currentUser.value?.id ?: 0L
        val chatJson = createdPayload.obj("chat") ?: createdPayload.obj("message")?.obj("chat")
        val parsedChat = chatJson?.let { MaxMappers.parseChat(it, myId, usersById) }
        val newChatId = parsedChat?.id
            ?: createdPayload.longOrNull("chatId")
            ?: createdPayload.obj("message")?.longOrNull("chatId")
            ?: return null
        if (parsedChat != null) {
            upsertChat(parsedChat)
        }

        // Apply description, public link, and avatar via CHAT_UPDATE to ensure full persistence
        if (cleanDesc.isNotEmpty() || !photoToken.isNullOrBlank() || (isPublic && cleanSlug.isNotEmpty())) {
            val updateRes = sendRequest(
                MaxOpcode.CHAT_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(newChatId))
                    put("title", JsonPrimitive(cleanTitle))
                    if (cleanDesc.isNotEmpty()) put("description", JsonPrimitive(cleanDesc))
                    if (!photoToken.isNullOrBlank()) put("photoToken", JsonPrimitive(photoToken))
                    put("access", JsonPrimitive(if (isPublic) "PUBLIC" else "PRIVATE"))
                    if (isPublic && cleanSlug.isNotEmpty()) put("link", JsonPrimitive(cleanSlug))
                }
            )
            updateRes.onSuccess { p ->
                p.obj("chat")?.let { MaxMappers.parseChat(it, myId, usersById) }?.let {
                    upsertChat(adjustChatUnreadForLocalReadState(it))
                }
            }
        }

        // Ensure all selected initial members are added
        if (validMembers.isNotEmpty()) {
            sendRequest(
                MaxOpcode.CHAT_MEMBERS_UPDATE,
                buildJsonObject {
                    put("chatId", JsonPrimitive(newChatId))
                    put("userIds", buildJsonArray { validMembers.forEach { add(JsonPrimitive(it)) } })
                    put("showHistory", JsonPrimitive(true))
                    put("operation", JsonPrimitive("add"))
                }
            )
        }

        refreshChatInfo(newChatId)
        return newChatId
    }

    fun createGroupOrChannelFullAsync(
        title: String,
        description: String,
        isChannel: Boolean,
        isPublic: Boolean,
        publicLink: String,
        memberIds: List<Long>,
        avatarFileName: String?,
        avatarMimeType: String?,
        avatarBytes: ByteArray?,
        onComplete: (Long?) -> Unit
    ) {
        scope.launch {
            val cid = runCatching {
                createGroupOrChannelFull(
                    title = title,
                    description = description,
                    isChannel = isChannel,
                    isPublic = isPublic,
                    publicLink = publicLink,
                    memberIds = memberIds,
                    avatarFileName = avatarFileName,
                    avatarMimeType = avatarMimeType,
                    avatarBytes = avatarBytes
                )
            }.getOrNull()
            onComplete(cid)
        }
    }

    private fun <T> watchFlow(flow: StateFlow<T>, callback: (T) -> Unit): SharedCancellable {
        val job = scope.launch { flow.collect { callback(it) } }
        return object : SharedCancellable {
            override fun cancel() { job.cancel() }
        }
    }

    // --- Internal List Helpers ---

    private fun canonicalMediaUrlIdentity(url: String?): String {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        if (!raw.startsWith("http://", ignoreCase = true) && !raw.startsWith("https://", ignoreCase = true)) {
            return raw
        }
        val withoutFragment = raw.substringBefore("#")
        val base = withoutFragment.substringBefore("?")
        val query = withoutFragment.substringAfter("?", "")
        if (query.isBlank()) return base
        val volatileKeys = setOf(
            "sig", "sign", "signature", "t", "ts", "time", "expires", "exp",
            "token", "auth", "enc", "nonce", "_", "w", "h", "size"
        )
        val kept = query.split("&")
            .filter { it.isNotBlank() }
            .filter { it.substringBefore("=").lowercase() !in volatileKeys }
            .sorted()
        return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
    }

    private fun preferStableMediaUrl(prevUrl: String?, incomingUrl: String?): String? {
        val prev = prevUrl?.takeIf { it.isNotBlank() }
        val next = incomingUrl?.takeIf { it.isNotBlank() }
        if (prev == null) return next
        if (next == null) return prev
        return if (canonicalMediaUrlIdentity(prev) == canonicalMediaUrlIdentity(next)) prev else next
    }

    private fun mergeMessageAttachmentsPreservingLocal(
        prev: MaxMessage?,
        incoming: MaxMessage
    ): MaxMessage {
        if (prev == null) return incoming
        val mergedEntities = if (incoming.entities.isEmpty() && prev.entities.isNotEmpty() && prev.text == incoming.text) {
            prev.entities
        } else {
            incoming.entities
        }
        if (incoming.attachments.isEmpty() || prev.attachments.size != incoming.attachments.size) {
            return if (mergedEntities === incoming.entities) incoming else incoming.copy(entities = mergedEntities)
        }
        val mergedAtts = incoming.attachments.mapIndexed { idx, att ->
            val prevAtt = prev.attachments[idx]
            when {
                att is MaxAttachment.Video && prevAtt is MaxAttachment.Video -> {
                    val isCircle = att.isVideoNote || prevAtt.isVideoNote
                    if (isCircle && att.videoId > 0L) rememberKnownVideoNoteId(att.videoId)
                    att.copy(
                        url = preferStableMediaUrl(prevAtt.url, att.url),
                        thumbUrl = preferStableMediaUrl(prevAtt.thumbUrl, att.thumbUrl),
                        localPath = att.localPath ?: prevAtt.localPath,
                        isVideoNote = isCircle,
                        durationSec = if (att.durationSec > 0) att.durationSec else prevAtt.durationSec
                    )
                }
                att is MaxAttachment.Audio && prevAtt is MaxAttachment.Audio -> att.copy(
                    url = preferStableMediaUrl(prevAtt.url, att.url),
                    localPath = att.localPath ?: prevAtt.localPath,
                    durationSec = if (att.durationSec > 0) att.durationSec else prevAtt.durationSec
                )
                att is MaxAttachment.File && prevAtt is MaxAttachment.File -> att.copy(
                    url = preferStableMediaUrl(prevAtt.url, att.url),
                    localPath = att.localPath ?: prevAtt.localPath
                )
                att is MaxAttachment.Photo && prevAtt is MaxAttachment.Photo -> {
                    val samePhotoToken = att.photoToken.isNotBlank() && att.photoToken == prevAtt.photoToken
                    val stableUrl = if (samePhotoToken && !prevAtt.url.isNullOrBlank()) {
                        prevAtt.url
                    } else {
                        preferStableMediaUrl(prevAtt.url, att.url)
                    }
                    att.copy(
                        url = stableUrl,
                        localPath = att.localPath ?: prevAtt.localPath
                    )
                }
                att is MaxAttachment.Sticker && prevAtt is MaxAttachment.Sticker -> att.copy(
                    url = preferStableMediaUrl(prevAtt.url, att.url),
                    lottieUrl = preferStableMediaUrl(prevAtt.lottieUrl, att.lottieUrl),
                    isAnimated = att.isAnimated || prevAtt.isAnimated
                )
                else -> att
            }
        }
        return incoming.copy(attachments = mergedAtts, entities = mergedEntities)
    }

    private fun upsertMessage(chatId: Long, message: MaxMessage) {
        if (!message.isDeletedByPeer && message.id > 0L && deletedMessagesByChat[chatId]?.remove(message.id) != null) {
            saveDeletedMessages()
        }
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().toMutableList()
        val idx = list.indexOfFirst { it.id == message.id }
        val prev = if (idx >= 0) list[idx] else null
        val withPreservedAtts = mergeMessageAttachmentsPreservingLocal(prev, message)
        val enriched = recordMessageEditIfNeeded(chatId, prev, withPreservedAtts)
        if (idx >= 0) {
            list[idx] = enriched
        } else {
            list.add(enriched)
        }
        list.sortWith(
            compareBy<MaxMessage>(
                { it.timestampMs.takeIf { ms -> ms > 0L } ?: (it.timestampSec * 1000L) },
                { it.id }
            )
        )
        map[chatId] = list
        _messagesByChat.value = map
    }

    private fun replaceOptimisticMessage(chatId: Long, tempId: Long, replacement: MaxMessage) {
        if (!replacement.isDeletedByPeer && replacement.id > 0L && deletedMessagesByChat[chatId]?.remove(replacement.id) != null) {
            saveDeletedMessages()
        }
        val map = _messagesByChat.value.toMutableMap()
        val list = map[chatId].orEmpty().toMutableList()
        val existingReal = if (replacement.id > 0L) list.firstOrNull { it.id == replacement.id } else null
        val mergedReplacement = mergeMessageAttachmentsPreservingLocal(existingReal, replacement)
        if (replacement.id > 0L) {
            list.removeAll { it.id == replacement.id }
        }
        val idx = list.indexOfFirst { it.id == tempId }
        if (idx >= 0) list[idx] = mergedReplacement else list.add(mergedReplacement)
        list.sortWith(
            compareBy<MaxMessage>(
                { it.timestampMs.takeIf { ms -> ms > 0L } ?: (it.timestampSec * 1000L) },
                { it.id }
            )
        )
        map[chatId] = list
        _messagesByChat.value = map
    }

    private fun updateChatFromIncomingMessage(chatId: Long, msg: MaxMessage) {
        val preview = MaxMappers.formatMessagePreview(msg)
        val existing = _chats.value.firstOrNull { it.id == chatId }
        val myId = _currentUser.value?.id ?: inferSelfUserIdFromLocalChats()
        val msgMs = msg.timestampMs.takeIf { it > 0L } ?: (msg.timestampSec * 1000L)
        val isDialogLikeExisting = existing == null || existing.kind == MaxChatKind.DIALOG || existing.kind == MaxChatKind.BOT
        val candidatePeerId = if (isDialogLikeExisting) {
            existing?.peerUserId?.takeIf { it > 0L && it != myId }
                ?: msg.senderId.takeIf { !msg.isOutgoing && it > 0L && it != myId }
                ?: if (myId > 0L && chatId > 0L) (chatId xor myId).takeIf { it > 0L && it != myId } else null
        } else {
            null
        }
        val knownPeer = candidatePeerId?.let { usersById[it] }
        val updated = if (existing != null) {
            // CRITICAL: NEVER rewrite title/avatar/peerUserId of GROUP, CHANNEL, or SAVED chats from an incoming message sender!
            val needsIdentityFix = isDialogLikeExisting && (
                existing.title.startsWith("Чат #") ||
                    existing.title.isBlank() ||
                    existing.peerUserId == null ||
                    existing.peerUserId == myId
                )
            existing.copy(
                title = if (needsIdentityFix && knownPeer != null) knownPeer.fullName else existing.title,
                kind = if (existing.kind == MaxChatKind.DIALOG && knownPeer?.isBot == true) MaxChatKind.BOT else existing.kind,
                avatarUrl = if (needsIdentityFix && knownPeer?.avatarUrl != null) knownPeer.avatarUrl else existing.avatarUrl,
                peerUserId = if (isDialogLikeExisting) (candidatePeerId ?: existing.peerUserId) else null,
                isVerified = if (isDialogLikeExisting) (knownPeer?.isVerified ?: existing.isVerified) else existing.isVerified,
                webAppUrl = if (isDialogLikeExisting) (existing.webAppUrl ?: knownPeer?.webAppUrl) else existing.webAppUrl,
                lastMessagePreview = preview,
                lastMessageThumbUrl = MaxMappers.extractPreviewThumbUrl(msg),
                lastMessageTimestampSec = maxOf(existing.lastMessageTimestampSec, msg.timestampSec),
                lastMessageTimestampMs = maxOf(existing.lastMessageTimestampMs, msgMs),
                lastMessageId = if (msg.id > 0L) maxOf(existing.lastMessageId, msg.id) else existing.lastMessageId,
                isLastOutgoing = msg.isOutgoing,
                isLastRead = msg.isRead,
                unreadCount = if (!msg.isOutgoing && (!(isAppInForeground && openChatId == chatId) || privacyGhostRead)) existing.unreadCount + 1 else if (isAppInForeground && openChatId == chatId && !privacyGhostRead) 0 else existing.unreadCount,
                orderScore = maxOf(existing.orderScore, msg.timestampSec)
            )
        } else {
            val initialTitle = knownPeer?.fullName
                ?: msg.senderName.takeIf { it.isNotBlank() && it != "Пользователь" }
                ?: "Чат #$chatId"
            MaxChat(
                id = chatId,
                title = initialTitle,
                kind = if (knownPeer?.isBot == true) MaxChatKind.BOT else MaxChatKind.DIALOG,
                avatarUrl = knownPeer?.avatarUrl ?: msg.senderAvatarUrl,
                peerUserId = candidatePeerId,
                isVerified = knownPeer?.isVerified ?: false,
                webAppUrl = knownPeer?.webAppUrl,
                lastMessagePreview = preview,
                lastMessageThumbUrl = MaxMappers.extractPreviewThumbUrl(msg),
                lastMessageTimestampSec = msg.timestampSec,
                lastMessageTimestampMs = msgMs,
                lastMessageId = msg.id.coerceAtLeast(0L),
                unreadCount = if (msg.isOutgoing || (isAppInForeground && openChatId == chatId && !privacyGhostRead)) 0 else 1,
                isLastOutgoing = msg.isOutgoing,
                orderScore = msg.timestampSec
            )
        }
        upsertChat(updated)
        val shouldHydrate = (updated.kind == MaxChatKind.DIALOG || updated.kind == MaxChatKind.BOT) && (
            updated.title.startsWith("Чат #") ||
                updated.peerUserId == null ||
                (updated.peerUserId != null && usersById[updated.peerUserId] == null)
            )
        if (shouldHydrate) {
            scope.launch {
                runCatching {
                    refreshSingleChatReadMarks(chatId)
                    hydrateMissingChatPeers(listOfNotNull(candidatePeerId, msg.senderId.takeIf { it > 0L }))
                }
            }
        }
    }

    private fun isPlaceholderChatTitle(title: String): Boolean {
        val t = title.trim()
        return t.isEmpty() || t == "Чат" || t == "Чат MAX" || t.startsWith("Чат #")
    }

    private fun mergePreservingChatMetadata(incoming: MaxChat, existing: MaxChat?): MaxChat {
        if (existing == null) return applyLocalPinOverride(applyLocalProtectionOverride(incoming))
        val mergedKind = when {
            existing.kind == MaxChatKind.GROUP || existing.kind == MaxChatKind.CHANNEL -> existing.kind
            existing.kind == MaxChatKind.SAVED -> MaxChatKind.SAVED
            existing.kind == MaxChatKind.BOT && incoming.kind == MaxChatKind.DIALOG -> MaxChatKind.BOT
            else -> incoming.kind
        }
        val isDialogLike = mergedKind == MaxChatKind.DIALOG || mergedKind == MaxChatKind.BOT
        val keepExistingTitle = isPlaceholderChatTitle(incoming.title) && !isPlaceholderChatTitle(existing.title)
        val mergedTitle = if (keepExistingTitle) existing.title else incoming.title
        val mergedAvatar = preferStableMediaUrl(existing.avatarUrl, incoming.avatarUrl)
        val mergedPeerId = if (isDialogLike) {
            incoming.peerUserId?.takeIf { it > 0L } ?: existing.peerUserId
        } else {
            null
        }
        val allowPresence = mergedKind == MaxChatKind.DIALOG && usersById[mergedPeerId ?: -1L]?.isBot != true
        val mergedLastSeen = if (allowPresence) {
            maxOf(incoming.lastSeenSeconds, existing.lastSeenSeconds)
        } else 0L
        val keepExistingThumb = incoming.lastMessageThumbUrl == null &&
            incoming.lastMessageId != 0L &&
            incoming.lastMessageId == existing.lastMessageId
        val peerReadMark = chatPeerReadMarks[incoming.id] ?: 0L
        val incomingLastMs = incoming.lastMessageTimestampMs.takeIf { it > 0L } ?: (incoming.lastMessageTimestampSec * 1000L)
        val sameLastMessage = incoming.lastMessageId != 0L && incoming.lastMessageId == existing.lastMessageId
        val mergedIsLastRead = incoming.isLastRead ||
            (incoming.isLastOutgoing && peerReadMark > 0L && incomingLastMs > 0L && incomingLastMs <= peerReadMark) ||
            (incoming.isLastOutgoing && sameLastMessage && existing.isLastRead)
        return applyLocalPinOverride(
            applyLocalProtectionOverride(
                incoming.copy(
                    title = mergedTitle,
                    kind = mergedKind,
                    avatarUrl = mergedAvatar,
                    peerUserId = mergedPeerId,
                    isOnline = if (allowPresence) incoming.isOnline else false,
                    lastSeenSeconds = mergedLastSeen,
                    isVerified = incoming.isVerified || existing.isVerified,
                    isLastRead = mergedIsLastRead,
                    webAppUrl = if (isDialogLike) (incoming.webAppUrl ?: existing.webAppUrl) else null,
                    description = incoming.description.ifBlank { existing.description },
                    inviteLink = incoming.inviteLink.ifBlank { existing.inviteLink },
                    linkedChatId = incoming.linkedChatId ?: existing.linkedChatId,
                    commentsEnabled = incoming.commentsEnabled || existing.commentsEnabled,
                    memberCount = if (incoming.memberCount > 0) incoming.memberCount else existing.memberCount,
                    noForwards = incoming.noForwards || existing.noForwards,
                    isSubscribed = if (mergedKind == MaxChatKind.CHANNEL) {
                        incoming.isSubscribed || (incoming.id in subscribedServerChatIds)
                    } else {
                        incoming.isSubscribed
                    },
                    lastMessageThumbUrl = incoming.lastMessageThumbUrl ?: if (keepExistingThumb) existing.lastMessageThumbUrl else null,
                    pinnedMessageIds = buildList {
                        pinnedMessageIdsByChat[incoming.id]?.forEach { if (it > 0L && it !in this) add(it) }
                        existing.pinnedMessageIds.forEach { if (it > 0L && it !in this) add(it) }
                        incoming.pinnedMessageIds.forEach { if (it > 0L && it !in this) add(it) }
                        incoming.pinnedMessageId?.takeIf { it > 0L && it !in this }?.let { add(it) }
                    },
                    pinnedMessageId = incoming.pinnedMessageId
                        ?: pinnedMessageIdsByChat[incoming.id]?.lastOrNull()
                        ?: existing.pinnedMessageId,
                    pinnedMessage = incoming.pinnedMessage ?: existing.pinnedMessage
                )
            )
        )
    }

    private fun upsertChat(chat: MaxChat) {
        chat.pinnedMessage?.let { pm ->
            if (pm.id > 0L) {
                pinnedMessagesCacheByChat.getOrPut(chat.id) { LinkedHashMap() }[pm.id] = pm.copy(isPinned = true)
            }
        }
        val list = _chats.value.toMutableList()
        val idx = list.indexOfFirst { it.id == chat.id }
        val finalChat = if (idx >= 0) {
            mergePreservingChatMetadata(chat, list[idx]).also { list[idx] = it }
        } else {
            chat.also { list.add(it) }
        }
        _chats.value = sortChats(list)
        if (finalChat.pinnedMessage != null || finalChat.pinnedMessageId != null || finalChat.pinnedMessageIds.isNotEmpty()) {
            rebuildPinnedMessagesFlowForChat(finalChat.id)
        }
        scheduleSaveCachedSnapshot()
    }

    private fun sortChats(list: List<MaxChat>): List<MaxChat> =
        list.sortedWith(
            compareByDescending<MaxChat> { it.isPinned }
                .thenBy { if (it.isPinned) (serverPinnedOrderByChat[it.id] ?: Int.MAX_VALUE) else Int.MAX_VALUE }
                .thenByDescending { it.lastMessageTimestampSec }
        )
}
