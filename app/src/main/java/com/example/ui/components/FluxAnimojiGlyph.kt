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
import androidx.compose.ui.unit.Dp
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.ui.theme.LocalFluxVisualConfig

enum class FluxAnimojiMode {
    Still,
    Loop,
    PlayOnce
}

/**
 * Maps normalized emoji glyphs to server-provided MAX animoji Lottie URLs when available.
 */
class FluxAnimojiIndex(
    private val byEmoji: Map<String, StickerItemUi>
) {
    fun lookup(emoji: String): StickerItemUi? {
        if (byEmoji.isEmpty() || emoji.isBlank()) return null
        return byEmoji[emoji] ?: byEmoji[normalizeEmojiKey(emoji)]
    }

    companion object {
        val EMPTY = FluxAnimojiIndex(emptyMap())

        fun fromSets(sets: List<StickerSetUi>): FluxAnimojiIndex {
            if (sets.isEmpty()) return EMPTY
            val map = LinkedHashMap<String, StickerItemUi>(sets.sumOf { it.stickers.size } * 2)
            for (set in sets) {
                for (st in set.stickers) {
                    val key = st.emoji.trim()
                    if (key.isEmpty()) continue
                    if (st.lottieUrl.isNullOrBlank() && st.remoteUrl.isNullOrBlank()) continue
                    map.putIfAbsent(key, st)
                    map.putIfAbsent(normalizeEmojiKey(key), st)
                }
            }
            return FluxAnimojiIndex(map)
        }

        private fun normalizeEmojiKey(raw: String): String =
            raw.replace("\uFE0F", "").replace("\uFE0E", "").trim()
    }
}

val LocalFluxAnimojiIndex = compositionLocalOf { FluxAnimojiIndex.EMPTY }

private const val NOTO_LOTTIE_BASE = "https://fonts.gstatic.com/s/e/notoemoji/latest/"

/**
 * Builds candidate Lottie JSON URLs for Google Noto Animated Emojis
 * (e.g. https://fonts.gstatic.com/s/e/notoemoji/latest/1f525/lottie.json).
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
 * Renders a real animated Lottie emoji (Animoji) with seamless instant fallback:
 * 1. Uses MAX server animoji `lottieUrl` if available in [LocalFluxAnimojiIndex] (or passed directly).
 * 2. Otherwise loads real Google Noto Animated Emoji Lottie JSON via [FluxContentLottie] (background-rendered & frame-cached).
 * 3. Falls back cleanly to crisp [AppleEmojiIcon] while loading, on Ultra-Optimization mode, or if no Lottie exists.
 */
@Composable
fun FluxAnimojiGlyph(
    emoji: String,
    size: Dp,
    modifier: Modifier = Modifier,
    mode: FluxAnimojiMode = FluxAnimojiMode.Loop,
    explicitLottieUrl: String? = null,
    targetFps: Float = FLUX_GRID_LOTTIE_FPS,
    contentDescription: String? = null,
    onFinished: (() -> Unit)? = null
) {
    val visual = LocalFluxVisualConfig.current
    val animojiIndex = LocalFluxAnimojiIndex.current

    if (visual.isUltraLite || !visual.animationsEnabled) {
        AppleEmojiIcon(
            emoji = emoji,
            size = size,
            modifier = modifier,
            contentDescription = contentDescription
        )
        return
    }

    val serverLottie = remember(emoji, explicitLottieUrl, animojiIndex) {
        explicitLottieUrl?.takeIf { it.isNotBlank() }
            ?: animojiIndex.lookup(emoji)?.lottieUrl?.takeIf { it.isNotBlank() }
    }
    val candidates = remember(emoji, serverLottie) {
        buildList {
            if (!serverLottie.isNullOrBlank()) add(serverLottie)
            addAll(notoAnimatedLottieUrls(emoji))
        }.distinct().filterNot { FluxLottieFrameCache.hasFailed(it) }
    }

    var candidateIdx by remember(emoji, serverLottie) { mutableIntStateOf(0) }
    var lottieLoaded by remember(emoji, serverLottie) { mutableStateOf(false) }
    val activeUrl = candidates.getOrNull(candidateIdx)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (!lottieLoaded || activeUrl == null) {
            AppleEmojiIcon(
                emoji = emoji,
                size = size,
                contentDescription = contentDescription
            )
        }
        if (activeUrl != null) {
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
                onFinished = onFinished
            )
        }
    }
}
