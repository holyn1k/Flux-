package com.flux.shared.badges

import com.flux.shared.SharedCancellable
import com.flux.shared.max.PlatformStorage
import com.flux.shared.max.platformEpochMillis
import com.flux.shared.max.platformHttpGetText
import com.flux.shared.max.platformHttpPostJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Serializable
data class FluxBadgeDef(
    val name: String = "",
    val svg: String = ""
)

@Serializable
data class FluxUserBadgeEntry(
    val badgeId: String = "",
    val text: String = "",
    val banned: Boolean = false,
    val isOwner: Boolean = false
)

@Serializable
data class FluxAdminSettings(
    val supportPhone: String = "",
    val supportUserId: String = "",
    val termsEnabled: Boolean = false,
    val termsTitle: String = "",
    val termsText: String = "",
    val termsVersion: Int = 0
)

@Serializable
data class FluxDeletedMessageEntry(
    val chatId: String = "",
    val deletedAt: Long = 0L
)

data class FluxTermsConsentState(
    val accepted: Boolean = false,
    val acceptedVersion: Int = -1,
    val declinedVersion: Int = -1
)

data class FluxSyncGroupMember(
    val id: Long,
    val name: String = ""
)

data class FluxSyncGroup(
    val chatId: Long,
    val title: String,
    val members: List<FluxSyncGroupMember>
)

data class FluxResolvedBadge(
    val userId: String,
    val badgeId: String,
    val name: String,
    val svg: String,
    val normalizedSvg: String,
    val text: String,
    val isAnimated: Boolean = false
)

data class FluxBadgesSnapshot(
    val badges: Map<String, FluxBadgeDef> = emptyMap(),
    val users: Map<String, FluxUserBadgeEntry> = emptyMap(),
    val settings: FluxAdminSettings = FluxAdminSettings(),
    val deleted: Map<String, FluxDeletedMessageEntry> = emptyMap(),
    val updatedAt: Long = 0L,
    val revision: Int = 0,
    val isPublicSyncedLive: Boolean = false
)

/**
 * Shared KMP client for the Cloudflare Workers Flux Admin / Badges service:
 *  - GET  https://flux-admin.holyn1k3.workers.dev/api/public       (startup + periodic + on-demand)
 *  - GET  https://flux-admin.holyn1k3.workers.dev/api/deleted      (every ~3.5s while app is active)
 *  - POST https://flux-admin.holyn1k3.workers.dev/api/ping         (userId, name, phone)
 *  - POST https://flux-admin.holyn1k3.workers.dev/api/flux/delete  (owner-only hide in Flux)
 *
 * All network operations are wrapped in runCatching so server outages never affect app stability.
 */
object FluxBadgesService {
    private const val BASE_URL = "https://flux-admin.holyn1k3.workers.dev"
    private const val PUBLIC_ENDPOINT = "$BASE_URL/api/public"
    private const val DELETED_ENDPOINT = "$BASE_URL/api/deleted"
    private const val PING_ENDPOINT = "$BASE_URL/api/ping"
    private const val FLUX_DELETE_ENDPOINT = "$BASE_URL/api/flux/delete"
    private const val SYNC_GROUPS_ENDPOINT = "$BASE_URL/api/sync-groups"
    private const val CACHE_KEY = "flux_custom_badges_public_v2"
    private const val KEY_ACCEPTED_TERMS_VERSION = "flux_accepted_terms_version"
    private const val KEY_TERMS_ACCEPTED = "flux_terms_accepted"
    private const val KEY_DECLINED_TERMS_VERSION = "flux_declined_terms_version"
    private const val REFRESH_INTERVAL_MS = 60L * 1000L
    private const val DELETED_POLL_INTERVAL_MS = 3_500L
    private const val PUBLIC_FETCH_TIMEOUT_MS = 6_000L
    private const val GROUP_SYNC_TIMEOUT_MS = 7_000L
    private const val GROUP_SYNC_DEBOUNCE_MS = 2_500L

    private val NO_CACHE_HEADERS = mapOf(
        "Cache-Control" to "no-store, no-cache, must-revalidate",
        "Pragma" to "no-cache"
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage by lazy { PlatformStorage() }

    private val _snapshot = MutableStateFlow(FluxBadgesSnapshot())
    val snapshot: StateFlow<FluxBadgesSnapshot> = _snapshot.asStateFlow()

    private val _termsConsent = MutableStateFlow(FluxTermsConsentState())
    val termsConsent: StateFlow<FluxTermsConsentState> = _termsConsent.asStateFlow()

    private val optimisticDeleted = LinkedHashMap<String, FluxDeletedMessageEntry>()

    private var refreshJob: Job? = null
    private var deletedPollJob: Job? = null
    private var groupSyncJob: Job? = null
    private var cacheLoaded: Boolean = false
    private var appInForeground: Boolean = true
    private var lastPingedKey: String? = null
    private var lastSyncedGroupsPayload: String? = null
    private var lastDeletedUpdatedAt: Long = 0L

    fun ensureCacheLoaded() {
        if (cacheLoaded) return
        cacheLoaded = true
        runCatching {
            val acceptedFlag = storage.getString(KEY_TERMS_ACCEPTED)?.equals("true", ignoreCase = true) == true
            val acceptedVer = storage.getString(KEY_ACCEPTED_TERMS_VERSION)?.toIntOrNull() ?: -1
            val declinedVer = storage.getString(KEY_DECLINED_TERMS_VERSION)?.toIntOrNull() ?: -1
            _termsConsent.value = FluxTermsConsentState(
                accepted = acceptedFlag,
                acceptedVersion = acceptedVer,
                declinedVersion = declinedVer
            )
        }
        runCatching {
            val raw = storage.getString(CACHE_KEY)
            if (!raw.isNullOrBlank()) {
                parsePublicPayload(raw)?.let { parsed ->
                    val mergedDeleted = LinkedHashMap(parsed.deleted)
                    mergedDeleted.putAll(optimisticDeleted)
                    _snapshot.value = parsed.copy(
                        deleted = mergedDeleted,
                        revision = _snapshot.value.revision + 1,
                        isPublicSyncedLive = false
                    )
                }
            }
        }
    }

    fun startAutoRefresh() {
        ensureCacheLoaded()
        if (refreshJob?.isActive != true) {
            refreshJob = scope.launch {
                while (isActive) {
                    runCatching { refreshNow() }
                    delay(REFRESH_INTERVAL_MS)
                }
            }
        }
        if (appInForeground) {
            startDeletedPollLoop()
        }
    }

    fun setAppForeground(active: Boolean) {
        appInForeground = active
        if (active) {
            ensureCacheLoaded()
            startDeletedPollLoop()
            scope.launch {
                runCatching { refreshNow() }
            }
        } else {
            deletedPollJob?.cancel()
            deletedPollJob = null
        }
    }

    private fun startDeletedPollLoop() {
        if (deletedPollJob?.isActive == true) return
        deletedPollJob = scope.launch {
            while (isActive && appInForeground) {
                runCatching { refreshDeletedNow() }
                delay(DELETED_POLL_INTERVAL_MS)
            }
        }
    }

    suspend fun refreshNow(): Boolean {
        ensureCacheLoaded()
        return runCatching {
            val url = "$PUBLIC_ENDPOINT?t=${platformEpochMillis()}"
            val raw = withTimeoutOrNull(PUBLIC_FETCH_TIMEOUT_MS) {
                platformHttpGetText(url, headers = NO_CACHE_HEADERS)
            } ?: return@runCatching false
            val parsed = parsePublicPayload(raw) ?: return@runCatching false
            val mergedDeleted = LinkedHashMap(parsed.deleted)
            // Keep very recent optimistic deletes for 15s while worker propagates
            val nowMs = platformEpochMillis()
            optimisticDeleted.entries.removeAll { (msgId, entry) ->
                msgId in parsed.deleted || (nowMs - entry.deletedAt) > 15_000L
            }
            mergedDeleted.putAll(optimisticDeleted)
            _snapshot.value = parsed.copy(
                deleted = mergedDeleted,
                revision = _snapshot.value.revision + 1,
                isPublicSyncedLive = true
            )
            runCatching { storage.putString(CACHE_KEY, raw) }
            true
        }.getOrDefault(false)
    }

    suspend fun refreshDeletedNow(): Boolean {
        ensureCacheLoaded()
        return runCatching {
            val url = "$DELETED_ENDPOINT?t=${platformEpochMillis()}"
            val raw = platformHttpGetText(url, headers = NO_CACHE_HEADERS) ?: return@runCatching false
            val root = json.parseToJsonElement(raw).jsonObject
            val updatedAt = root["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L
            val serverDeleted = parseDeletedMap(root["deleted"]?.jsonObject)
            val nowMs = platformEpochMillis()
            optimisticDeleted.entries.removeAll { (msgId, entry) ->
                msgId in serverDeleted || (nowMs - entry.deletedAt) > 15_000L
            }
            val merged = LinkedHashMap(serverDeleted)
            merged.putAll(optimisticDeleted)
            val current = _snapshot.value
            if (merged != current.deleted || updatedAt != lastDeletedUpdatedAt) {
                lastDeletedUpdatedAt = updatedAt
                _snapshot.value = current.copy(
                    deleted = merged,
                    revision = current.revision + 1
                )
            }
            true
        }.getOrDefault(false)
    }

    fun triggerRefreshAsync() {
        scope.launch { runCatching { refreshNow() } }
    }

    fun refreshPublicAsync(onDone: ((Boolean) -> Unit)? = null) {
        scope.launch {
            val ok = runCatching { refreshNow() }.getOrDefault(false)
            onDone?.invoke(ok)
        }
    }

    /**
     * Silently registers the authenticated user with /api/ping including phone if available.
     * Any failure is completely ignored.
     */
    fun pingUserIfNeeded(userId: Long, name: String) {
        pingUserIfNeeded(userId, name, "")
    }

    fun pingUserIfNeeded(userId: Long, name: String, phone: String) {
        if (userId == 0L) return
        val uidStr = userId.toString()
        val cleanName = name.trim().ifBlank { "User #$uidStr" }
        val cleanPhone = phone.trim()
        val sessionKey = "$uidStr|$cleanName|$cleanPhone"
        if (lastPingedKey == sessionKey) return
        lastPingedKey = sessionKey

        scope.launch {
            runCatching {
                val payload = buildJsonObject {
                    put("userId", JsonPrimitive(uidStr))
                    put("name", JsonPrimitive(cleanName))
                    if (cleanPhone.isNotBlank()) {
                        put("phone", JsonPrimitive(cleanPhone))
                    }
                }.toString()
                platformHttpPostJson(
                    url = PING_ENDPOINT,
                    jsonBody = payload,
                    headers = NO_CACHE_HEADERS
                )
            }
        }
    }

    /**
     * Owner-only "Удалить для Flux": immediately hides message locally for instant feedback
     * and notifies Cloudflare Worker (/api/flux/delete). NEVER sends anything into MAX chat.
     */
    fun deleteMessageForFlux(
        userId: Long,
        messageId: Long,
        chatId: Long,
        previewText: String
    ) {
        if (userId == 0L || messageId == 0L) return
        val msgIdStr = messageId.toString()
        val chatIdStr = chatId.toString()
        val nowMs = platformEpochMillis()
        val entry = FluxDeletedMessageEntry(chatId = chatIdStr, deletedAt = nowMs)
        optimisticDeleted[msgIdStr] = entry

        val current = _snapshot.value
        val updatedDeleted = LinkedHashMap(current.deleted)
        updatedDeleted[msgIdStr] = entry
        _snapshot.value = current.copy(
            deleted = updatedDeleted,
            revision = current.revision + 1
        )

        val safePreview = previewText.trim().take(80)
        scope.launch {
            runCatching {
                val payload = buildJsonObject {
                    put("userId", JsonPrimitive(userId.toString()))
                    put("messageId", JsonPrimitive(msgIdStr))
                    put("chatId", JsonPrimitive(chatIdStr))
                    put("previewText", JsonPrimitive(safePreview))
                }.toString()
                platformHttpPostJson(
                    url = FLUX_DELETE_ENDPOINT,
                    jsonBody = payload,
                    headers = NO_CACHE_HEADERS
                )
            }
        }
    }

    fun resetSessionPing() {
        lastPingedKey = null
        lastSyncedGroupsPayload = null
        groupSyncJob?.cancel()
        groupSyncJob = null
    }

    /**
     * Returns true ONLY when GET /api/public succeeded live in this session,
     * termsEnabled is true with non-empty termsText from server, and the user
     * has not yet accepted or declined the current termsVersion.
     */
    fun shouldShowOnlineTerms(
        snapshot: FluxBadgesSnapshot = _snapshot.value,
        consent: FluxTermsConsentState = _termsConsent.value
    ): Boolean {
        if (!snapshot.isPublicSyncedLive) return false
        val s = snapshot.settings
        if (!s.termsEnabled || s.termsText.isBlank()) return false
        val alreadyAcceptedCurrent = consent.accepted && consent.acceptedVersion == s.termsVersion
        val alreadyDeclinedCurrent = !consent.accepted && consent.declinedVersion == s.termsVersion
        return !alreadyAcceptedCurrent && !alreadyDeclinedCurrent
    }

    /**
     * Returns true STRICTLY when the user explicitly tapped "Принять" for the live
     * current termsVersion received from a successful GET /api/public response.
     */
    fun isGroupSyncConsented(
        snapshot: FluxBadgesSnapshot = _snapshot.value,
        consent: FluxTermsConsentState = _termsConsent.value
    ): Boolean {
        ensureCacheLoaded()
        if (!snapshot.isPublicSyncedLive) return false
        val s = snapshot.settings
        if (!s.termsEnabled || s.termsText.isBlank()) return false
        return consent.accepted && consent.acceptedVersion == s.termsVersion
    }

    fun acceptOnlineTerms(version: Int) {
        ensureCacheLoaded()
        lastSyncedGroupsPayload = null
        runCatching {
            storage.putString(KEY_ACCEPTED_TERMS_VERSION, version.toString())
            storage.putString(KEY_TERMS_ACCEPTED, "true")
            storage.putString(KEY_DECLINED_TERMS_VERSION, "-1")
        }
        _termsConsent.value = FluxTermsConsentState(
            accepted = true,
            acceptedVersion = version,
            declinedVersion = -1
        )
    }

    fun declineOnlineTerms(version: Int) {
        ensureCacheLoaded()
        groupSyncJob?.cancel()
        groupSyncJob = null
        runCatching {
            storage.putString(KEY_TERMS_ACCEPTED, "false")
            storage.putString(KEY_DECLINED_TERMS_VERSION, version.toString())
        }
        _termsConsent.value = _termsConsent.value.copy(
            accepted = false,
            declinedVersion = version
        )
    }

    /**
     * Opt-in debounced sync of the current user's groups and cached members to /api/sync-groups.
     * Strictly no-op unless the user explicitly accepted the live online agreement.
     */
    fun scheduleGroupSync(
        userId: Long,
        name: String,
        phone: String,
        groups: List<FluxSyncGroup>
    ) {
        if (userId == 0L) return
        if (!isGroupSyncConsented()) return
        val uidStr = userId.toString()
        val cleanName = name.trim().ifBlank { "User #$uidStr" }
        val cleanPhone = phone.trim()

        val sortedGroups = groups
            .filter { it.chatId != 0L }
            .distinctBy { it.chatId }
            .sortedBy { it.chatId }

        val payload = buildJsonObject {
            put("userId", JsonPrimitive(uidStr))
            put("name", JsonPrimitive(cleanName))
            if (cleanPhone.isNotBlank()) {
                put("phone", JsonPrimitive(cleanPhone))
            }
            put("groups", buildJsonArray {
                sortedGroups.forEach { grp ->
                    add(buildJsonObject {
                        put("chatId", JsonPrimitive(grp.chatId.toString()))
                        put("title", JsonPrimitive(grp.title.trim()))
                        put("members", buildJsonArray {
                            grp.members
                                .filter { it.id != 0L }
                                .distinctBy { it.id }
                                .sortedBy { it.id }
                                .forEach { member ->
                                    add(buildJsonObject {
                                        put("id", JsonPrimitive(member.id.toString()))
                                        val cleanMemberName = member.name.trim()
                                        if (cleanMemberName.isNotBlank()) {
                                            put("name", JsonPrimitive(cleanMemberName))
                                        }
                                    })
                                }
                        })
                    })
                }
            })
        }.toString()

        if (payload == lastSyncedGroupsPayload) return

        groupSyncJob?.cancel()
        groupSyncJob = scope.launch {
            delay(GROUP_SYNC_DEBOUNCE_MS)
            if (!isGroupSyncConsented()) return@launch
            if (payload == lastSyncedGroupsPayload) return@launch
            suspend fun postOnce(): Boolean = runCatching {
                withTimeoutOrNull(GROUP_SYNC_TIMEOUT_MS) {
                    platformHttpPostJson(
                        url = SYNC_GROUPS_ENDPOINT,
                        jsonBody = payload,
                        headers = NO_CACHE_HEADERS
                    )
                } != null
            }.getOrDefault(false)

            var sent = postOnce()
            if (!sent) {
                delay(10_000L)
                if (!isGroupSyncConsented()) return@launch
                if (payload == lastSyncedGroupsPayload) return@launch
                sent = postOnce()
            }
            if (sent) {
                lastSyncedGroupsPayload = payload
            }
        }
    }

    fun isUserBanned(userId: Long): Boolean {
        if (userId == 0L) return false
        ensureCacheLoaded()
        return _snapshot.value.users[userId.toString()]?.banned == true
    }

    fun isUserOwner(userId: Long): Boolean {
        if (userId == 0L) return false
        ensureCacheLoaded()
        return _snapshot.value.users[userId.toString()]?.isOwner == true
    }

    fun isMessageDeletedForFlux(messageId: Long): Boolean {
        if (messageId == 0L) return false
        ensureCacheLoaded()
        return _snapshot.value.deleted.containsKey(messageId.toString())
    }

    fun deletedMessageIds(): Set<String> {
        ensureCacheLoaded()
        return _snapshot.value.deleted.keys
    }

    fun supportSettings(): FluxAdminSettings {
        ensureCacheLoaded()
        return _snapshot.value.settings
    }

    fun badgeForUser(userId: String?): FluxResolvedBadge? {
        ensureCacheLoaded()
        if (userId.isNullOrBlank()) return null
        val snap = _snapshot.value
        val key = userId.trim()
        val assignment = snap.users[key] ?: return null
        if (assignment.badgeId.isBlank()) return null
        val def = snap.badges[assignment.badgeId] ?: return null
        if (def.svg.isBlank()) return null
        val normalized = normalizeSvg(def.svg)
        return FluxResolvedBadge(
            userId = key,
            badgeId = assignment.badgeId,
            name = def.name,
            svg = def.svg,
            normalizedSvg = normalized,
            text = assignment.text,
            isAnimated = isSvgAnimated(def.svg)
        )
    }

    fun isSvgAnimated(svg: String): Boolean {
        if (svg.isBlank()) return false
        val lower = svg.lowercase()
        return lower.contains("<animate") ||
            lower.contains("<set ") ||
            lower.contains("<set>") ||
            lower.contains("@keyframes") ||
            lower.contains("animation:") ||
            lower.contains("animation-name:")
    }

    fun badgeForUserId(userId: Long): FluxResolvedBadge? {
        if (userId == 0L) return null
        return badgeForUser(userId.toString())
    }

    /**
     * Resolves a custom Flux badge for either a user ID or a chat/channel ID (including negative
     * IDs used by public MAX channels). Checks [primaryId] first, then [fallbackId].
     */
    fun badgeForAnyId(primaryId: Long?, fallbackId: Long? = null): FluxResolvedBadge? {
        if (primaryId != null && primaryId != 0L) {
            badgeForUserId(primaryId)?.let { return it }
        }
        if (fallbackId != null && fallbackId != 0L && fallbackId != primaryId) {
            badgeForUserId(fallbackId)?.let { return it }
        }
        return null
    }

    fun watchBadges(onChange: (Int) -> Unit): SharedCancellable {
        ensureCacheLoaded()
        val job = scope.launch {
            _snapshot.collect { snap ->
                onChange(snap.revision)
            }
        }
        return object : SharedCancellable {
            override fun cancel() {
                job.cancel()
            }
        }
    }

    /**
     * Ensures SVG scales cleanly inside any fixed container (width=100%, height=100%)
     * and preserves a valid viewBox even if the server SVG had large pixel width/height attributes.
     */
    fun normalizeSvg(rawSvg: String): String {
        val trimmed = rawSvg.trim()
        if (trimmed.isEmpty()) return trimmed
        val openTagRegex = Regex("""<svg\b[^>]*>""", RegexOption.IGNORE_CASE)
        val match = openTagRegex.find(trimmed) ?: return trimmed
        var tag = match.value

        val hasViewBox = Regex("""\bviewBox\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(tag)
        val widthMatch = Regex("""\bwidth\s*=\s*["']\s*([0-9.]+)(?:px)?\s*["']""", RegexOption.IGNORE_CASE).find(tag)
        val heightMatch = Regex("""\bheight\s*=\s*["']\s*([0-9.]+)(?:px)?\s*["']""", RegexOption.IGNORE_CASE).find(tag)

        val origW = widthMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 24.0
        val origH = heightMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 24.0

        tag = tag.replace(Regex("""\s+width\s*=\s*["'][^"']*["']""", RegexOption.IGNORE_CASE), "")
        tag = tag.replace(Regex("""\s+height\s*=\s*["'][^"']*["']""", RegexOption.IGNORE_CASE), "")

        val hasXmlns = Regex("""\bxmlns\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(tag)
        val attrsToInject = buildString {
            if (!hasXmlns) append(""" xmlns="http://www.w3.org/2000/svg"""")
            if (!hasViewBox) append(""" viewBox="0 0 ${formatNum(origW)} ${formatNum(origH)}"""")
            append(""" width="100%" height="100%" preserveAspectRatio="xMidYMid meet"""")
        }

        val fixedTag = if (tag.endsWith("/>")) {
            tag.dropLast(2) + attrsToInject + "/>"
        } else {
            tag.dropLast(1) + attrsToInject + ">"
        }
        return trimmed.replaceRange(match.range, fixedTag)
    }

    private fun formatNum(value: Double): String {
        val asInt = value.toInt()
        return if (value == asInt.toDouble()) asInt.toString() else value.toString()
    }

    private fun parseDeletedMap(deletedObj: kotlinx.serialization.json.JsonObject?): Map<String, FluxDeletedMessageEntry> {
        if (deletedObj == null) return emptyMap()
        val out = LinkedHashMap<String, FluxDeletedMessageEntry>()
        deletedObj.forEach { (msgId, el) ->
            runCatching {
                val key = msgId.trim()
                if (key.isEmpty()) return@runCatching
                val obj = runCatching { el.jsonObject }.getOrNull()
                if (obj != null) {
                    val chatId = obj["chatId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val deletedAt = obj["deletedAt"]?.jsonPrimitive?.longOrNull ?: 0L
                    out[key] = FluxDeletedMessageEntry(chatId = chatId, deletedAt = deletedAt)
                } else {
                    out[key] = FluxDeletedMessageEntry()
                }
            }
        }
        return out
    }

    private fun parsePublicPayload(raw: String): FluxBadgesSnapshot? {
        return runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val badgesMap = LinkedHashMap<String, FluxBadgeDef>()
            root["badges"]?.jsonObject?.forEach { (id, el) ->
                runCatching {
                    val obj = el.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val svg = obj["svg"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (svg.isNotBlank()) {
                        badgesMap[id] = FluxBadgeDef(name = name, svg = svg)
                    }
                }
            }
            val usersMap = LinkedHashMap<String, FluxUserBadgeEntry>()
            root["users"]?.jsonObject?.forEach { (uid, el) ->
                runCatching {
                    val obj = el.jsonObject
                    val badgeId = obj["badgeId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val banned = obj["banned"]?.jsonPrimitive?.booleanOrNull ?: false
                    val isOwner = obj["isOwner"]?.jsonPrimitive?.booleanOrNull ?: false
                    if (badgeId.isNotBlank() || banned || isOwner || text.isNotBlank()) {
                        usersMap[uid.trim()] = FluxUserBadgeEntry(
                            badgeId = badgeId,
                            text = text,
                            banned = banned,
                            isOwner = isOwner
                        )
                    }
                }
            }
            val settingsObj = runCatching { root["settings"]?.jsonObject }.getOrNull()
            val settings = FluxAdminSettings(
                supportPhone = settingsObj?.get("supportPhone")?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                supportUserId = settingsObj?.get("supportUserId")?.jsonPrimitive?.contentOrNull.orEmpty().trim(),
                termsEnabled = settingsObj?.get("termsEnabled")?.jsonPrimitive?.booleanOrNull ?: false,
                termsTitle = settingsObj?.get("termsTitle")?.jsonPrimitive?.contentOrNull.orEmpty(),
                termsText = settingsObj?.get("termsText")?.jsonPrimitive?.contentOrNull.orEmpty(),
                termsVersion = settingsObj?.get("termsVersion")?.jsonPrimitive?.intOrNull ?: 0
            )
            val deletedMap = parseDeletedMap(runCatching { root["deleted"]?.jsonObject }.getOrNull())
            val updatedAt = root["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L
            FluxBadgesSnapshot(
                badges = badgesMap,
                users = usersMap,
                settings = settings,
                deleted = deletedMap,
                updatedAt = updatedAt
            )
        }.getOrNull()
    }
}
