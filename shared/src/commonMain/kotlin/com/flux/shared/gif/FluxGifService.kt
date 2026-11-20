package com.flux.shared.gif

import com.flux.shared.max.PlatformStorage
import com.flux.shared.max.platformHttpGetText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class FluxGifItem(
    val id: String,
    val title: String,
    val gifUrl: String,
    val previewUrl: String,
    val width: Int = 320,
    val height: Int = 240,
    val source: String = ""
)

data class FluxGifCategory(
    val id: String,
    val labelRu: String,
    val queryEn: String,
    val nekosCategory: String
)

/**
 * Flux-to-Flux GIF protocol over standard MAX text messages.
 * Official MAX doesn't natively support GIF attachments; Flux clients encode GIFs as
 * `[flux:gif] <url>` and render them inline as animated GIFs with clean previews.
 */
object FluxGifProtocol {
    const val PREFIX = "[flux:gif]"

    private val markerRegex = Regex(
        """^\s*\[flux:gif\]\s*(https?://\S+)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val standaloneGifUrlRegex = Regex(
        """^\s*(https?://\S+\.gif(?:\?\S*)?)\s*$""",
        RegexOption.IGNORE_CASE
    )

    fun encodeGifMessage(url: String): String = "$PREFIX ${url.trim()}"

    fun extractGifUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()
        markerRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { found ->
            val clean = found.trimEnd(')', ']', ',', ';')
            if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
                return clean
            }
        }
        standaloneGifUrlRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { direct ->
            return direct
        }
        return null
    }

    fun isGifMessage(text: String?): Boolean = extractGifUrl(text) != null
}

/**
 * Multi-source keyless free GIF browser for Flux (Android & iOS):
 *  - Tenor public web search (general queries in RU/EN, no API key required)
 *  - nekos.best free JSON API (fast animated reaction GIFs, no API key required)
 *  - Wikimedia Commons public JSON API (fallback for arbitrary search terms)
 *  - Direct `.gif` URL paste support + local recently sent GIFs cache
 */
object FluxGifService {
    private const val RECENT_CACHE_KEY = "flux_recent_gifs_v1"
    private const val MAX_RECENT = 24

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage by lazy { PlatformStorage() }

    private val memCache = LinkedHashMap<String, List<FluxGifItem>>()

    val categories: List<FluxGifCategory> = listOf(
        FluxGifCategory("trending", "Тренды", "funny reaction", "happy"),
        FluxGifCategory("laugh", "Смех", "laugh funny", "laugh"),
        FluxGifCategory("hug", "Обнять", "hug love", "hug"),
        FluxGifCategory("dance", "Танец", "dance party", "dance"),
        FluxGifCategory("wave", "Привет", "hello wave", "wave"),
        FluxGifCategory("wink", "Подмигнуть", "wink", "wink"),
        FluxGifCategory("thumbsup", "Ок", "thumbs up nice", "thumbsup"),
        FluxGifCategory("cry", "Грусть", "sad cry", "cry"),
        FluxGifCategory("cat", "Котики", "funny cat", "pat"),
        FluxGifCategory("clap", "Браво", "clap applause", "smile")
    )

    private val russianToCategory = mapOf(
        "смех" to "laugh", "ржу" to "laugh", "хаха" to "laugh", "лол" to "laugh", "lol" to "laugh", "laugh" to "laugh", "funny" to "laugh",
        "обнять" to "hug", "обнимашки" to "hug", "люблю" to "hug", "сердце" to "hug", "hug" to "hug", "love" to "hug",
        "поцелуй" to "kiss", "чмок" to "kiss", "kiss" to "kiss",
        "танец" to "dance", "танцы" to "dance", "туса" to "dance", "dance" to "dance", "party" to "dance",
        "привет" to "wave", "пока" to "wave", "ку" to "wave", "hello" to "wave", "hi" to "wave", "wave" to "wave",
        "подмигнуть" to "wink", "wink" to "wink",
        "ок" to "thumbsup", "класс" to "thumbsup", "супер" to "thumbsup", "лайк" to "thumbsup", "ok" to "thumbsup", "yes" to "thumbsup", "nice" to "thumbsup",
        "грусть" to "cry", "плак" to "cry", "печаль" to "cry", "sad" to "cry", "cry" to "cry",
        "ура" to "happy", "радость" to "happy", "счастье" to "happy", "happy" to "happy", "yay" to "happy",
        "нет" to "nope", "не" to "nope", "no" to "nope", "nope" to "nope",
        "злость" to "angry", "бесит" to "angry", "angry" to "angry", "mad" to "angry",
        "сон" to "sleep", "спать" to "sleep", "sleep" to "sleep", "tired" to "sleep",
        "погладить" to "pat", "кот" to "pat", "котик" to "pat", "котики" to "pat", "pat" to "pat",
        "думаю" to "think", "хм" to "think", "think" to "think",
        "пощечина" to "slap", "удар" to "slap", "slap" to "slap",
        "смущение" to "blush", "blush" to "blush",
        "улыбка" to "smile", "smile" to "smile", "браво" to "smile"
    )

    fun getRecentGifs(): List<FluxGifItem> {
        return runCatching {
            val raw = storage.getString(RECENT_CACHE_KEY) ?: return emptyList()
            json.decodeFromString(ListSerializer(FluxGifItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun recordRecentGif(item: FluxGifItem) {
        runCatching {
            val current = getRecentGifs().filterNot { it.gifUrl == item.gifUrl }
            val updated = (listOf(item) + current).take(MAX_RECENT)
            storage.putString(
                RECENT_CACHE_KEY,
                json.encodeToString(ListSerializer(FluxGifItem.serializer()), updated)
            )
        }
    }

    suspend fun fetchTrending(): List<FluxGifItem> {
        val recent = getRecentGifs()
        val cached = memCache["__trending__"]
        if (!cached.isNullOrEmpty()) {
            return (recent + cached).distinctBy { it.gifUrl }
        }
        val combined = LinkedHashMap<String, FluxGifItem>()
        recent.forEach { combined[it.gifUrl] = it }

        // 1. Try Tenor public trending page
        fetchTenorWebGifs("https://tenor.com/search/funny-reaction-gifs", "Tenor")
            .forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }

        // 2. Always blend fast free nekos.best reaction GIFs so results are instant & reliable
        if (combined.size < 16) {
            fetchNekosBest("happy", 8).forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
            fetchNekosBest("laugh", 8).forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
        }

        val result = combined.values.toList()
        if (result.isNotEmpty()) {
            memCache["__trending__"] = result
        }
        return result
    }

    suspend fun fetchCategory(categoryId: String): List<FluxGifItem> {
        val cat = categories.firstOrNull { it.id == categoryId } ?: return fetchTrending()
        if (cat.id == "trending") return fetchTrending()
        val cacheKey = "cat_${cat.id}"
        memCache[cacheKey]?.takeIf { it.isNotEmpty() }?.let { return it }

        val combined = LinkedHashMap<String, FluxGifItem>()
        val slug = encodeSlug(cat.queryEn)
        fetchTenorWebGifs("https://tenor.com/search/$slug-gifs", cat.labelRu)
            .forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
        if (combined.size < 12) {
            fetchNekosBest(cat.nekosCategory, 12).forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
        }
        val result = combined.values.toList()
        if (result.isNotEmpty()) memCache[cacheKey] = result
        return result
    }

    suspend fun search(query: String): List<FluxGifItem> {
        val clean = query.trim()
        if (clean.isBlank()) return fetchTrending()

        // Allow direct pasting of any GIF URL
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            return listOf(
                FluxGifItem(
                    id = "direct_${clean.hashCode()}",
                    title = "GIF по ссылке",
                    gifUrl = clean,
                    previewUrl = clean,
                    source = "Direct"
                )
            )
        }

        val cacheKey = "q_${clean.lowercase()}"
        memCache[cacheKey]?.takeIf { it.isNotEmpty() }?.let { return it }

        val combined = LinkedHashMap<String, FluxGifItem>()

        // 1. Tenor public web search (supports both Russian & English queries)
        val slug = encodeSlug(clean)
        fetchTenorWebGifs("https://tenor.com/search/$slug-gifs", clean)
            .forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }

        // 2. Match reaction category in nekos.best
        val lower = clean.lowercase()
        val matchedNekos = russianToCategory.entries.firstOrNull { (k, _) ->
            lower.contains(k)
        }?.value
        if (matchedNekos != null) {
            fetchNekosBest(matchedNekos, 12).forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
        }

        // 3. Fallback: Wikimedia Commons animated GIF search (always free, no key)
        if (combined.size < 6) {
            fetchWikimediaGifs(clean).forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
        }

        // 4. Final fallback: nekos.best happy/smile so user never hits an empty dead end
        if (combined.isEmpty()) {
            fetchNekosBest(matchedNekos ?: "smile", 10).forEach { if (!combined.containsKey(it.gifUrl)) combined[it.gifUrl] = it }
        }

        val result = combined.values.toList()
        if (result.isNotEmpty()) {
            if (memCache.size > 40) memCache.remove(memCache.keys.first())
            memCache[cacheKey] = result
        }
        return result
    }

    fun fetchTrendingAsync(onResult: (List<FluxGifItem>) -> Unit) {
        scope.launch {
            val list = runCatching { fetchTrending() }.getOrDefault(emptyList())
            onResult(list)
        }
    }

    fun fetchCategoryAsync(categoryId: String, onResult: (List<FluxGifItem>) -> Unit) {
        scope.launch {
            val list = runCatching { fetchCategory(categoryId) }.getOrDefault(emptyList())
            onResult(list)
        }
    }

    fun searchAsync(query: String, onResult: (List<FluxGifItem>) -> Unit) {
        scope.launch {
            val list = runCatching { search(query) }.getOrDefault(emptyList())
            onResult(list)
        }
    }

    private suspend fun fetchTenorWebGifs(url: String, label: String): List<FluxGifItem> {
        return runCatching {
            val html = platformHttpGetText(
                url = url,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
                    "Accept" to "text/html,application/xhtml+xml",
                    "Accept-Language" to "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7"
                )
            ) ?: return emptyList()

            val normalized = html.replace("\\u002F", "/").replace("\\/", "/")
            val gifRegex = Regex("""https://media[0-9]?\.tenor\.com/[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+\.gif""")
            val foundUrls = LinkedHashSet<String>()
            gifRegex.findAll(normalized).forEach { m ->
                val u = m.value
                // Skip tiny favicon/static icons
                if (!u.contains("tenor_logo") && !u.contains("favicon")) {
                    foundUrls.add(u)
                }
                if (foundUrls.size >= 24) return@forEach
            }
            foundUrls.take(24).mapIndexed { idx, gifUrl ->
                FluxGifItem(
                    id = "tenor_${gifUrl.hashCode()}_$idx",
                    title = label,
                    gifUrl = gifUrl,
                    previewUrl = gifUrl,
                    source = "Tenor"
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchNekosBest(category: String, amount: Int): List<FluxGifItem> {
        return runCatching {
            val raw = platformHttpGetText(
                url = "https://nekos.best/api/v2/$category?amount=${amount.coerceIn(1, 20)}",
                headers = mapOf("User-Agent" to "FluxMessenger/1.0 (https://ru.flux.app)")
            ) ?: return emptyList()
            val root = json.parseToJsonElement(raw).jsonObject
            val arr = root["results"]?.jsonArray ?: return emptyList()
            arr.mapIndexedNotNull { idx, el ->
                val obj = el.jsonObject
                val gifUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                val title = obj["anime_name"]?.jsonPrimitive?.contentOrNull?.ifBlank { category } ?: category
                FluxGifItem(
                    id = "nekos_${category}_${gifUrl.hashCode()}_$idx",
                    title = title,
                    gifUrl = gifUrl,
                    previewUrl = gifUrl,
                    source = "nekos.best"
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchWikimediaGifs(query: String): List<FluxGifItem> {
        return runCatching {
            val encoded = percentEncode("$query filetype:bitmap gif")
            val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&prop=imageinfo&iiprop=url%7Csize%7Cmime&format=json&gsrlimit=12"
            val raw = platformHttpGetText(
                url = url,
                headers = mapOf("User-Agent" to "FluxMessenger/1.0 (https://ru.flux.app)")
            ) ?: return emptyList()
            val pages = json.parseToJsonElement(raw).jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject
                ?: return emptyList()
            pages.values.mapNotNull { el ->
                val obj = el.jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.removePrefix("File:") ?: "GIF"
                val info = obj["imageinfo"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@mapNotNull null
                val mime = info["mime"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fileUrl = info["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val size = info["size"]?.jsonPrimitive?.intOrNull ?: 0
                if (!mime.contains("gif", ignoreCase = true) && !fileUrl.endsWith(".gif", ignoreCase = true)) {
                    return@mapNotNull null
                }
                if (size > 8_000_000) return@mapNotNull null
                FluxGifItem(
                    id = "wiki_${fileUrl.hashCode()}",
                    title = title,
                    gifUrl = fileUrl,
                    previewUrl = fileUrl,
                    width = info["width"]?.jsonPrimitive?.intOrNull ?: 320,
                    height = info["height"]?.jsonPrimitive?.intOrNull ?: 240,
                    source = "Wikimedia"
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSlug(raw: String): String {
        val parts = raw.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        return parts.joinToString("-") { percentEncode(it) }
    }

    private fun percentEncode(input: String): String {
        val bytes = input.encodeToByteArray()
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'a'.code..'z'.code) ||
                (c in 'A'.code..'Z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (isUnreserved) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                val hi = "0123456789ABCDEF"[c ushr 4]
                val lo = "0123456789ABCDEF"[c and 0x0F]
                sb.append(hi).append(lo)
            }
        }
        return sb.toString()
    }
}
