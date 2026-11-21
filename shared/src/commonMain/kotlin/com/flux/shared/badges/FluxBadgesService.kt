package com.flux.shared.badges

import com.flux.shared.SharedCancellable
import com.flux.shared.max.PlatformStorage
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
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
    val text: String = ""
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
    val updatedAt: Long = 0L,
    val revision: Int = 0
)

/**
 * Shared KMP client for the Cloudflare Workers custom SVG badges service:
 *  - GET  https://flux-admin.holyn1k3.workers.dev/api/public (on startup + every 5 min)
 *  - POST https://flux-admin.holyn1k3.workers.dev/api/ping   (silently once per session)
 *
 * Cached both in memory and in PlatformStorage for instant display without blocking UI.
 */
object FluxBadgesService {
    private const val BASE_URL = "https://flux-admin.holyn1k3.workers.dev"
    private const val PUBLIC_ENDPOINT = "$BASE_URL/api/public"
    private const val PING_ENDPOINT = "$BASE_URL/api/ping"
    private const val CACHE_KEY = "flux_custom_badges_public_v1"
    private const val REFRESH_INTERVAL_MS = 5L * 60L * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage by lazy { PlatformStorage() }

    private val _snapshot = MutableStateFlow(FluxBadgesSnapshot())
    val snapshot: StateFlow<FluxBadgesSnapshot> = _snapshot.asStateFlow()

    private var refreshJob: Job? = null
    private var cacheLoaded: Boolean = false
    private var lastPingedKey: String? = null

    fun ensureCacheLoaded() {
        if (cacheLoaded) return
        cacheLoaded = true
        runCatching {
            val raw = storage.getString(CACHE_KEY)
            if (!raw.isNullOrBlank()) {
                parsePublicPayload(raw)?.let { parsed ->
                    _snapshot.value = parsed.copy(revision = _snapshot.value.revision + 1)
                }
            }
        }
    }

    fun startAutoRefresh() {
        ensureCacheLoaded()
        if (refreshJob?.isActive == true) return
        refreshJob = scope.launch {
            while (isActive) {
                runCatching { refreshNow() }
                delay(REFRESH_INTERVAL_MS)
            }
        }
    }

    suspend fun refreshNow(): Boolean {
        ensureCacheLoaded()
        return runCatching {
            val raw = platformHttpGetText(PUBLIC_ENDPOINT) ?: return@runCatching false
            val parsed = parsePublicPayload(raw) ?: return@runCatching false
            _snapshot.value = parsed.copy(revision = _snapshot.value.revision + 1)
            runCatching { storage.putString(CACHE_KEY, raw) }
            true
        }.getOrDefault(false)
    }

    fun triggerRefreshAsync() {
        scope.launch { runCatching { refreshNow() } }
    }

    /**
     * Silently registers the authenticated user once per session with /api/ping.
     * Any failure is completely ignored.
     */
    fun pingUserIfNeeded(userId: Long, name: String) {
        if (userId == 0L) return
        val uidStr = userId.toString()
        val cleanName = name.trim().ifBlank { "User #$uidStr" }
        val sessionKey = "$uidStr|$cleanName"
        if (lastPingedKey == sessionKey) return
        lastPingedKey = sessionKey

        scope.launch {
            runCatching {
                val payload = buildJsonObject {
                    put("userId", JsonPrimitive(uidStr))
                    put("name", JsonPrimitive(cleanName))
                }.toString()
                platformHttpPostJson(
                    url = PING_ENDPOINT,
                    jsonBody = payload
                )
            }
        }
    }

    fun resetSessionPing() {
        lastPingedKey = null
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
                    if (badgeId.isNotBlank()) {
                        usersMap[uid.trim()] = FluxUserBadgeEntry(badgeId = badgeId, text = text)
                    }
                }
            }
            val updatedAt = root["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L
            FluxBadgesSnapshot(
                badges = badgesMap,
                users = usersMap,
                updatedAt = updatedAt
            )
        }.getOrNull()
    }
}
