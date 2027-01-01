package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.ui.theme.LocalFluxVisualConfig
import kotlin.math.roundToInt

enum class FluxAnimojiMode {
    /** The server's still artwork: message reaction chips, compact labels. */
    Still,

    /** The looping picker/inline animation: emoji panel, quick row, animated emoji messages. */
    Loop,

    /** The one-shot reaction effect, settling on the still artwork once finished. */
    PlayOnce
}

/**
 * Index of real MAX server animojis (fetched via ASSETS_UPDATE / ASSETS_GET / ASSETS_GET_BY_IDS
 * type="ANIMOJI"), indexed by both entityId and normalized emoji glyph in exact server order.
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

/**
 * Authentic MAX server Animoji renderer:
 * Draws the server's own artwork (`iconUrl`, `lottieUrl`, `lottiePlayUrl`) using
 * `rememberLottieComposition(LottieCompositionSpec.Url(...))` + our shared 3-buffered
 * [FluxContentLottie] engine, keeping crisp [AppleEmojiIcon] only as placeholder while loading
 * or when the server has no animoji entry for this emoji. Never substitutes fake third-party blobs.
 */
@Composable
fun FluxAnimojiGlyph(
    emoji: String,
    size: Dp,
    modifier: Modifier = Modifier,
    mode: FluxAnimojiMode = FluxAnimojiMode.Still,
    explicitLottieUrl: String? = null,
    entityId: Long = 0L,
    targetFps: Float = 60f,
    contentDescription: String? = null,
    onFinished: (() -> Unit)? = null
) {
    val visual = LocalFluxVisualConfig.current
    val animojiIndex = LocalFluxAnimojiIndex.current

    val source = remember(emoji, entityId, animojiIndex) {
        animojiIndex.lookupById(entityId) ?: animojiIndex.lookup(emoji)
    }
    val serverIconUrl = source?.iconUrl?.takeIf { it.isNotBlank() }
        ?: source?.remoteUrl?.takeIf {
            it.isNotBlank() &&
                !it.substringBefore("?").lowercase().endsWith(".json") &&
                !it.substringBefore("?").lowercase().endsWith(".lottie")
        }

    val lottieUrl = if (visual.isUltraLite || !visual.animationsEnabled) {
        null
    } else {
        when (mode) {
            FluxAnimojiMode.Still -> null
            FluxAnimojiMode.Loop -> explicitLottieUrl?.takeIf { it.isNotBlank() }
                ?: source?.lottieUrl?.takeIf { it.isNotBlank() }
                ?: source?.lottiePlayUrl?.takeIf { it.isNotBlank() }
            FluxAnimojiMode.PlayOnce -> source?.lottiePlayUrl?.takeIf { it.isNotBlank() }
                ?: explicitLottieUrl?.takeIf { it.isNotBlank() }
                ?: source?.lottieUrl?.takeIf { it.isNotBlank() }
        }
    }

    var played by remember(emoji, entityId, mode, lottieUrl) { mutableStateOf(false) }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        val still: @Composable () -> Unit = {
            if (serverIconUrl != null) {
                var iconFailed by remember(serverIconUrl) { mutableStateOf(false) }
                if (iconFailed) {
                    AppleEmojiIcon(emoji = emoji, size = size, contentDescription = contentDescription)
                } else {
                    AsyncImage(
                        model = serverIconUrl,
                        contentDescription = contentDescription ?: emoji,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(size),
                        onError = { iconFailed = true }
                    )
                }
            } else {
                AppleEmojiIcon(emoji = emoji, size = size, contentDescription = contentDescription)
            }
        }

        if (lottieUrl == null || played) {
            still()
            return@Box
        }

        val composition by rememberLottieComposition(LottieCompositionSpec.Url(lottieUrl))
        val loop = mode == FluxAnimojiMode.Loop
        if (composition == null) {
            still()
        } else {
            FluxContentLottie(
                composition = composition,
                modifier = Modifier.size(size),
                isPlaying = true,
                iterations = if (loop) LottieConstants.IterateForever else 1,
                maxFps = if (targetFps > 0f) targetFps.roundToInt() else 60,
                cacheKey = lottieUrl,
                onFinished = {
                    played = true
                    onFinished?.invoke()
                }
            )
        }
    }
}
