package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.ui.theme.LocalFluxVisualConfig

enum class FluxAnimojiMode {
    Still,
    Loop,
    PlayOnce
}

/**
 * Index of real MAX server animojis (fetched via ASSETS_UPDATE/ASSETS_GET/ASSETS_GET_BY_IDS type="ANIMOJI"),
 * indexed by both entityId and normalized emoji glyph, preserving the exact server order.
 */
class FluxAnimojiIndex(
    val all: List<StickerItemUi>,
    private val byEmoji: Map<String, StickerItemUi>,
    private val byId: Map<Long, StickerItemUi>
) {
    val quick: List<StickerItemUi> get() = all.take(6)

    fun lookup(emoji: String): StickerItemUi? {
        if (byEmoji.isEmpty() || emoji.isBlank()) return null
        return byEmoji[emoji] ?: byEmoji[normalizeEmojiKey(emoji)]
    }

    fun lookupById(entityId: Long): StickerItemUi? {
        if (entityId <= 0L || byId.isEmpty()) return null
        return byId[entityId]
    }

    companion object {
        val EMPTY = FluxAnimojiIndex(emptyList(), emptyMap(), emptyMap())

        fun fromSets(sets: List<StickerSetUi>): FluxAnimojiIndex {
            if (sets.isEmpty()) return EMPTY
            val ordered = ArrayList<StickerItemUi>()
            val seenIds = HashSet<Long>()
            val mapEmoji = LinkedHashMap<String, StickerItemUi>()
            val mapId = LinkedHashMap<Long, StickerItemUi>()
            for (set in sets) {
                for (st in set.stickers) {
                    val key = st.emoji.trim()
                    val hasVisual = !st.lottieUrl.isNullOrBlank() ||
                        !st.lottiePlayUrl.isNullOrBlank() ||
                        !st.iconUrl.isNullOrBlank() ||
                        !st.remoteUrl.isNullOrBlank()
                    if (!hasVisual) continue
                    if (st.stickerId > 0L) {
                        mapId.putIfAbsent(st.stickerId, st)
                        if (seenIds.add(st.stickerId)) ordered.add(st)
                    } else if (key.isNotEmpty()) {
                        ordered.add(st)
                    }
                    if (key.isNotEmpty()) {
                        mapEmoji.putIfAbsent(key, st)
                        mapEmoji.putIfAbsent(normalizeEmojiKey(key), st)
                    }
                }
            }
            return FluxAnimojiIndex(ordered, mapEmoji, mapId)
        }

        private fun normalizeEmojiKey(raw: String): String =
            raw.replace("\uFE0F", "").replace("\uFE0E", "").trim()
    }
}

val LocalFluxAnimojiIndex = compositionLocalOf { FluxAnimojiIndex.EMPTY }

private const val NOTO_LOTTIE_BASE = "https://fonts.gstatic.com/s/e/notoemoji/latest/"

/**
 * Fallback Lottie URL builder for standard Unicode emoji when MAX server has no animoji entry for it.
 */
fun notoAnimatedLottieUrls(emoji: String): List<String> {
    if (emoji.isBlank()) return emptyList()
    val cps = mutableListOf<Int>()
    var idx = 0
    while (idx < emoji.length) {
        val cp = Character.codePointAt(emoji, idx)
        cps.add(cp)
        idx += Character.charCount(cp)
    }
    if (cps.isEmpty()) return emptyList()

    fun List<Int>.slug(): String = joinToString("_") { it.toString(16).lowercase() }

    val slugs = LinkedHashSet<String>()
    val withoutFe0f = cps.filter { it != 0xFE0F && it != 0xFE0E }
    if (withoutFe0f.isNotEmpty()) slugs.add(withoutFe0f.slug())
    slugs.add(cps.slug())
    if (withoutFe0f.size == 1 && !cps.contains(0xFE0F)) {
        slugs.add(listOf(withoutFe0f.first(), 0xFE0F).slug())
    }
    return slugs.map { "$NOTO_LOTTIE_BASE$it/lottie.json" }
}

/**
 * Renders a real MAX server Animoji following the exact server asset priority:
 * - [FluxAnimojiMode.Still]: server `iconUrl` bitmap -> server `lottieUrl` first frame -> AppleEmoji fallback.
 * - [FluxAnimojiMode.PlayOnce]: server `lottiePlayUrl` (one-shot, then settles on still `iconUrl`) -> server `lottieUrl`.
 * - [FluxAnimojiMode.Loop]: explicit message `animojiLottieUrl` -> server `lottieUrl` -> fallback.
 */
@Composable
fun FluxAnimojiGlyph(
    emoji: String,
    size: Dp,
    modifier: Modifier = Modifier,
    mode: FluxAnimojiMode = FluxAnimojiMode.Loop,
    explicitLottieUrl: String? = null,
    entityId: Long = 0L,
    targetFps: Float = FLUX_GRID_LOTTIE_FPS,
    contentDescription: String? = null,
    onFinished: (() -> Unit)? = null
) {
    val visual = LocalFluxVisualConfig.current
    val animojiIndex = LocalFluxAnimojiIndex.current

    val serverItem = remember(emoji, entityId, animojiIndex) {
        animojiIndex.lookupById(entityId) ?: animojiIndex.lookup(emoji)
    }
    val serverIconUrl = serverItem?.iconUrl?.takeIf { it.isNotBlank() }
        ?: serverItem?.remoteUrl?.takeIf {
            it.isNotBlank() && !it.substringBefore("?").lowercase().endsWith(".json")
        }

    // Still or ultra-lite mode: display the server's crisp static animoji icon if available
    if (visual.isUltraLite || !visual.animationsEnabled || (mode == FluxAnimojiMode.Still && !serverIconUrl.isNullOrBlank())) {
        if (!serverIconUrl.isNullOrBlank()) {
            var iconFailed by remember(serverIconUrl) { mutableStateOf(false) }
            Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
                if (iconFailed) {
                    AppleEmojiIcon(emoji = emoji, size = size, contentDescription = contentDescription)
                } else {
                    AsyncImage(
                        model = serverIconUrl,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        onError = { iconFailed = true }
                    )
                }
            }
            return
        }
        if (visual.isUltraLite || !visual.animationsEnabled) {
            AppleEmojiIcon(
                emoji = emoji,
                size = size,
                modifier = modifier,
                contentDescription = contentDescription
            )
            return
        }
    }

    val candidates = remember(emoji, explicitLottieUrl, serverItem, mode) {
        buildList {
            if (mode == FluxAnimojiMode.PlayOnce) {
                serverItem?.lottiePlayUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            explicitLottieUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            serverItem?.lottieUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (mode != FluxAnimojiMode.PlayOnce) {
                serverItem?.lottiePlayUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            // Only use Noto Lottie fallback if MAX server returned no animoji URL for this emoji
            if (isEmpty()) {
                addAll(notoAnimatedLottieUrls(emoji))
            }
        }.distinct().filterNot { FluxLottieFrameCache.hasFailed(it) }
    }

    var candidateIdx by remember(emoji, explicitLottieUrl, serverItem, mode) { mutableIntStateOf(0) }
    var lottieLoaded by remember(emoji, explicitLottieUrl, serverItem, mode) { mutableStateOf(false) }
    var finishedPlayOnce by remember(emoji, explicitLottieUrl, serverItem, mode) { mutableStateOf(false) }
    val activeUrl = candidates.getOrNull(candidateIdx)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Show server still icon (or AppleEmoji) underneath while Lottie loads or after PlayOnce finishes
        if (!lottieLoaded || activeUrl == null || (mode == FluxAnimojiMode.PlayOnce && finishedPlayOnce)) {
            if (!serverIconUrl.isNullOrBlank()) {
                AsyncImage(
                    model = serverIconUrl,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AppleEmojiIcon(
                    emoji = emoji,
                    size = size,
                    contentDescription = contentDescription
                )
            }
        }
        if (activeUrl != null && !(mode == FluxAnimojiMode.PlayOnce && finishedPlayOnce)) {
            FluxContentLottie(
                url = activeUrl,
                modifier = Modifier.fillMaxSize(),
                playing = mode != FluxAnimojiMode.Still,
                iterations = if (mode == FluxAnimojiMode.PlayOnce) 1 else Int.MAX_VALUE,
                targetFps = targetFps,
                onLoaded = { lottieLoaded = true },
                onFailed = {
                    lottieLoaded = false
                    candidateIdx += 1
                },
                onFinished = {
                    if (mode == FluxAnimojiMode.PlayOnce) {
                        finishedPlayOnce = true
                    }
                    onFinished?.invoke()
                }
            )
        }
    }
}
