package com.example.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import coil.size.Size
import java.util.concurrent.ConcurrentHashMap

private const val APPLE_EMOJI_CDN_PRIMARY =
    "https://cdn.jsdelivr.net/npm/emoji-datasource-apple@15.1.2/img/apple/64/"
private const val APPLE_EMOJI_CDN_FALLBACK =
    "https://unpkg.com/emoji-datasource-apple@15.1.2/img/apple/64/"
private const val NOTO_ANIMATED_EMOJI_CDN =
    "https://fonts.gstatic.com/s/e/notoemoji/latest/"

private val resolvedAppleEmojiUrlCache = ConcurrentHashMap<String, String>()
private val resolvedAnimatedEmojiUrlCache = ConcurrentHashMap<String, String>()
private val unsupportedAnimatedEmojiSet = ConcurrentHashMap.newKeySet<String>()

data class AnimatedEmojiEntry(
    val emoji: String,
    val keywords: String
)

/**
 * Curated catalog of real Google Noto Animated Emojis (matching Komet's animated emoji sheet
 * & quick-reaction picker), with Russian & English search keywords.
 */
val FLUX_ANIMATED_EMOJIS: List<AnimatedEmojiEntry> = listOf(
    AnimatedEmojiEntry("👍", "лайк класс палец вверх да ок like thumbs up ok"),
    AnimatedEmojiEntry("❤️", "сердце любовь красное heart love red"),
    AnimatedEmojiEntry("😂", "смех слезы хаха lol laugh joy tears"),
    AnimatedEmojiEntry("🔥", "огонь топ круто fire lit hot"),
    AnimatedEmojiEntry("😭", "плач слезы грусть cry sob sad"),
    AnimatedEmojiEntry("😍", "влюблен сердечки глаза heart eyes love"),
    AnimatedEmojiEntry("💯", "сто процентов идеал 100 hundred perfect"),
    AnimatedEmojiEntry("✅", "галочка готово да check done yes"),
    AnimatedEmojiEntry("💩", "какашка шутка poop"),
    AnimatedEmojiEntry("😡", "злой гнев бесит angry mad rage"),
    AnimatedEmojiEntry("🎉", "праздник хлопушка ура party tada confetti"),
    AnimatedEmojiEntry("👎", "дизлайк палец вниз нет dislike thumbs down no"),
    AnimatedEmojiEntry("😱", "шок ужас страх scream shock omg"),
    AnimatedEmojiEntry("🥺", "пожалуйста милый умоляю pleading puppy eyes"),
    AnimatedEmojiEntry("⚡", "молния быстро энергия zap lightning bolt"),
    AnimatedEmojiEntry("💔", "разбитое сердце боль broken heart"),
    AnimatedEmojiEntry("🤩", "звезды восторг вау star struck wow"),
    AnimatedEmojiEntry("💀", "череп умер смешно skull dead"),
    AnimatedEmojiEntry("🤟", "рок круто любовь rock love you"),
    AnimatedEmojiEntry("🤡", "клоун цирк clown"),
    AnimatedEmojiEntry("😎", "крутой очки стиль cool sunglasses"),
    AnimatedEmojiEntry("🙄", "закатил глаза ну да eye roll"),
    AnimatedEmojiEntry("😐", "нейтральный без эмоций neutral poker"),
    AnimatedEmojiEntry("🤯", "взрыв мозга шок mind blown exploding"),
    AnimatedEmojiEntry("😀", "улыбка радость grin smile happy"),
    AnimatedEmojiEntry("😜", "язык подмигивание шутка wink tongue crazy"),
    AnimatedEmojiEntry("🙂", "улыбка ок smile slight"),
    AnimatedEmojiEntry("🤤", "слюнки вкусно drool yummy"),
    AnimatedEmojiEntry("😇", "ангел нимб добрый angel halo innocent"),
    AnimatedEmojiEntry("😗", "поцелуй чмок kiss"),
    AnimatedEmojiEntry("🥳", "день рождения праздник party celebrate"),
    AnimatedEmojiEntry("🥰", "любовь сердечки мило smiling hearts adore"),
    AnimatedEmojiEntry("🤔", "думаю вопрос хм thinking hmm"),
    AnimatedEmojiEntry("🙏", "спасибо пожалуйста молитва pray thanks please"),
    AnimatedEmojiEntry("👌", "ок отлично супер ok perfect"),
    AnimatedEmojiEntry("👏", "аплодисменты браво clap applause"),
    AnimatedEmojiEntry("✨", "искры магия блеск sparkles magic"),
    AnimatedEmojiEntry("🚀", "ракета космос поехали rocket launch"),
    AnimatedEmojiEntry("🤝", "рукопожатие сделка handshake deal"),
    AnimatedEmojiEntry("😴", "спать сон устал sleep zzz tired"),
    AnimatedEmojiEntry("😈", "дьявол хитрый чертик devil imp"),
    AnimatedEmojiEntry("🤬", "мат ярость злость cursing angry"),
    AnimatedEmojiEntry("🥶", "холодно мороз замерз cold freezing"),
    AnimatedEmojiEntry("🥵", "жарко пот hot sweating"),
    AnimatedEmojiEntry("🤢", "тошнит фу sick nauseated"),
    AnimatedEmojiEntry("🤮", "рвота фу vomit"),
    AnimatedEmojiEntry("🤧", "чих простуда sneeze"),
    AnimatedEmojiEntry("😵‍💫", "головокружение спираль dizzy spiral"),
    AnimatedEmojiEntry("🤠", "ковбой шляпа cowboy"),
    AnimatedEmojiEntry("🤑", "деньги богатый money rich"),
    AnimatedEmojiEntry("🤗", "обнимашки объятия hug"),
    AnimatedEmojiEntry("🤫", "тихо секрет тсс shush quiet secret"),
    AnimatedEmojiEntry("🤭", "ой смешок хихи giggle oops"),
    AnimatedEmojiEntry("🤨", "подозрение бровь raised eyebrow"),
    AnimatedEmojiEntry("😏", "ухмылка хитрый smirk"),
    AnimatedEmojiEntry("😒", "недовольный скучно unamused"),
    AnimatedEmojiEntry("😔", "грустный печаль pensive sad"),
    AnimatedEmojiEntry("😌", "спокойствие облегчение relieved calm"),
    AnimatedEmojiEntry("🙃", "перевернутый сарказм upside down"),
    AnimatedEmojiEntry("😉", "подмигивание wink"),
    AnimatedEmojiEntry("😊", "стесняюсь улыбка blush happy"),
    AnimatedEmojiEntry("😘", "поцелуй сердечко kiss heart"),
    AnimatedEmojiEntry("😋", "вкусно ням yum delicious"),
    AnimatedEmojiEntry("🤪", "сумасшедший веселье zany crazy"),
    AnimatedEmojiEntry("🤓", "ботан очки умный nerd smart"),
    AnimatedEmojiEntry("🧐", "монокль проверка monocle inspect"),
    AnimatedEmojiEntry("😮", "ого удивление wow open mouth"),
    AnimatedEmojiEntry("😲", "шок удивлен astonished"),
    AnimatedEmojiEntry("😳", "смущение краснею flushed embarrassed"),
    AnimatedEmojiEntry("😢", "слеза грусть cry tear"),
    AnimatedEmojiEntry("🥱", "зеваю скучно yawn bored"),
    AnimatedEmojiEntry("😤", "пар фыркает triumph huff"),
    AnimatedEmojiEntry("👻", "привидение бу ghost boo"),
    AnimatedEmojiEntry("👽", "инопланетянин нло alien"),
    AnimatedEmojiEntry("🤖", "робот бот robot bot"),
    AnimatedEmojiEntry("🎃", "тыква хэллоуин pumpkin halloween"),
    AnimatedEmojiEntry("🙈", "не вижу стыдно monkey see no evil"),
    AnimatedEmojiEntry("🙉", "не слышу monkey hear no evil"),
    AnimatedEmojiEntry("🙊", "не говорю monkey speak no evil"),
    AnimatedEmojiEntry("🫶", "сердце руками любовь heart hands"),
    AnimatedEmojiEntry("👀", "глаза смотрю eyes look"),
    AnimatedEmojiEntry("🌹", "роза цветок rose flower"),
    AnimatedEmojiEntry("🏆", "кубок победа трофей trophy win"),
    AnimatedEmojiEntry("💎", "алмаз бриллиант gem diamond"),
    AnimatedEmojiEntry("🎵", "музыка нота music note"),
    AnimatedEmojiEntry("🌟", "звезда сияние star glow"),
    AnimatedEmojiEntry("☀️", "солнце тепло sun"),
    AnimatedEmojiEntry("🌈", "радуга rainbow"),
    AnimatedEmojiEntry("🍕", "пицца еда pizza food"),
    AnimatedEmojiEntry("☕", "кофе чай утро coffee tea"),
    AnimatedEmojiEntry("🎂", "торт день рождения cake birthday"),
    AnimatedEmojiEntry("🫡", "есть сэр салют salute"),
    AnimatedEmojiEntry("🫠", "таю расплавился melting"),
    AnimatedEmojiEntry("🥹", "умиление слезы радости holding back tears"),
    AnimatedEmojiEntry("🤣", "ржу катаюсь rofl laughing"),
    AnimatedEmojiEntry("🍓", "клубника ягода strawberry")
)

fun searchAnimatedEmojis(query: String): List<AnimatedEmojiEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return FLUX_ANIMATED_EMOJIS
    return FLUX_ANIMATED_EMOJIS.filter { entry ->
        entry.emoji == q || entry.keywords.contains(q)
    }
}

object FluxRecentEmojiStore {
    private const val PREFS = "flux_recent_emojis_v1"
    private const val KEY = "recent_list"
    private const val MAX_ITEMS = 18

    fun load(context: Context): List<String> {
        val raw = runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        }.getOrDefault("")
        if (raw.isBlank()) return listOf("👍", "❤️", "😂", "🔥", "😭", "😍", "🎉", "😎")
        return raw.split("\u001F").filter { it.isNotBlank() }.distinct().take(MAX_ITEMS)
    }

    fun record(context: Context, emoji: String) {
        if (emoji.isBlank()) return
        val existing = load(context).filterNot { it == emoji }
        val updated = (listOf(emoji) + existing).take(MAX_ITEMS)
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, updated.joinToString("\u001F"))
                .apply()
        }
    }
}

internal data class AppleEmojiRun(
    val start: Int,
    val end: Int,
    val emoji: String
)

private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF
private fun isSkinToneModifier(cp: Int): Boolean = cp in 0x1F3FB..0x1F3FF
private fun isTagSpecChar(cp: Int): Boolean = cp in 0xE0020..0xE007E
private fun isKeycapBase(cp: Int): Boolean =
    cp == '#'.code || cp == '*'.code || cp in '0'.code..'9'.code

private fun isStandaloneEmojiCodepoint(cp: Int): Boolean {
    if (cp >= 0x1F000) {
        return cp in 0x1F004..0x1F0CF ||
            cp in 0x1F170..0x1F251 ||
            cp in 0x1F300..0x1F9FF ||
            cp in 0x1FA70..0x1FAFF
    }
    return when (cp) {
        0x231A, 0x231B, 0x2328, 0x23CF,
        in 0x23E9..0x23F3, in 0x23F8..0x23FA,
        0x2600, 0x2601, 0x2602, 0x2603, 0x2604, 0x260E, 0x2611,
        0x2614, 0x2615, 0x2618, 0x261D, 0x2620, 0x2622, 0x2623,
        0x2626, 0x262A, 0x262E, 0x262F, 0x2638, 0x2639, 0x263A,
        0x2640, 0x2642, in 0x2648..0x2653, 0x265F, 0x2660, 0x2663,
        0x2665, 0x2666, 0x2668, 0x267B, 0x267E, 0x267F, in 0x2692..0x2697,
        0x2699, 0x269B, 0x269C, 0x26A0, 0x26A1, 0x26A7, 0x26AA, 0x26AB,
        0x26B0, 0x26B1, 0x26BD, 0x26BE, 0x26C4, 0x26C5, 0x26C8, 0x26CE,
        0x26CF, 0x26D1, 0x26D3, 0x26D4, 0x26E9, 0x26EA, in 0x26F0..0x26F5,
        in 0x26F7..0x26FA, 0x26FD,
        0x2702, 0x2705, in 0x2708..0x270D, 0x270F, 0x2712, 0x2714, 0x2716,
        0x271D, 0x2721, 0x2728, 0x2733, 0x2734, 0x2744, 0x2747, 0x274C,
        0x274E, in 0x2753..0x2755, 0x2757, 0x2763, 0x2764, in 0x2795..0x2797,
        0x27A1, 0x27B0, 0x27BF, 0x2934, 0x2935, in 0x2B05..0x2B07,
        0x2B1B, 0x2B1C, 0x2B50, 0x2B55, 0x3030, 0x303D, 0x3297, 0x3299 -> true
        else -> false
    }
}

private fun isVs16EmojiCandidate(cp: Int): Boolean {
    if (isStandaloneEmojiCodepoint(cp)) return true
    return when (cp) {
        0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139,
        in 0x2194..0x2199, 0x21A9, 0x21AA, 0x24C2,
        0x25AA, 0x25AB, 0x25B6, 0x25C0, in 0x25FB..0x25FE -> true
        else -> false
    }
}

private fun needsTrailingFe0fInDatasource(cp: Int): Boolean {
    return when (cp) {
        0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139,
        in 0x2194..0x2199, 0x21A9, 0x21AA, 0x2328, 0x23CF,
        0x23ED, 0x23EE, 0x23EF, 0x23F1, 0x23F2, 0x23F8, 0x23F9, 0x23FA,
        0x24C2, 0x25AA, 0x25AB, 0x25B6, 0x25C0, 0x25FB, 0x25FC,
        0x2600, 0x2601, 0x2602, 0x2603, 0x2604, 0x260E, 0x2611, 0x2618,
        0x261D, 0x2620, 0x2622, 0x2623, 0x2626, 0x262A, 0x262E, 0x262F,
        0x2638, 0x2639, 0x263A, 0x2640, 0x2642, 0x265F, 0x2660, 0x2663,
        0x2665, 0x2666, 0x2668, 0x267B, 0x267E, 0x2692, 0x2694, 0x2695,
        0x2696, 0x2697, 0x2699, 0x269B, 0x269C, 0x26A0, 0x26A7, 0x26B0,
        0x26B1, 0x26C8, 0x26CF, 0x26D1, 0x26D3, 0x26E9, 0x26F0, 0x26F1,
        0x26F4, 0x26F7, 0x26F8, 0x26F9, 0x2702, 0x2708, 0x2709, 0x270C,
        0x270D, 0x270F, 0x2712, 0x2714, 0x2716, 0x271D, 0x2721, 0x2733,
        0x2734, 0x2744, 0x2747, 0x2763, 0x2764, 0x27A1, 0x2934, 0x2935,
        0x2B05, 0x2B06, 0x2B07, 0x3030, 0x303D, 0x3297, 0x3299,
        0x1F170, 0x1F171, 0x1F17E, 0x1F17F, 0x1F202, 0x1F237,
        0x1F321, 0x1F324, 0x1F325, 0x1F326, 0x1F327, 0x1F328, 0x1F329,
        0x1F32A, 0x1F32B, 0x1F32C, 0x1F336, 0x1F37D, 0x1F396, 0x1F397,
        0x1F399, 0x1F39A, 0x1F39B, 0x1F39E, 0x1F39F, 0x1F3CB, 0x1F3CC,
        0x1F3CD, 0x1F3CE, 0x1F3D4, 0x1F3D5, 0x1F3D6, 0x1F3D7, 0x1F3D8,
        0x1F3D9, 0x1F3DA, 0x1F3DB, 0x1F3DC, 0x1F3DD, 0x1F3DE, 0x1F3DF,
        0x1F3F3, 0x1F3F5, 0x1F3F7, 0x1F43F, 0x1F441, 0x1F4FD, 0x1F549,
        0x1F54A, 0x1F56F, 0x1F570, 0x1F573, 0x1F574, 0x1F575, 0x1F576,
        0x1F577, 0x1F578, 0x1F579, 0x1F587, 0x1F58A, 0x1F58B, 0x1F58C,
        0x1F58D, 0x1F590, 0x1F5A5, 0x1F5A8, 0x1F5B1, 0x1F5B2, 0x1F5BC,
        0x1F5C2, 0x1F5C3, 0x1F5C4, 0x1F5D1, 0x1F5D2, 0x1F5D3, 0x1F5DC,
        0x1F5DD, 0x1F5DE, 0x1F5E1, 0x1F5E3, 0x1F5E8, 0x1F5EF, 0x1F5F3,
        0x1F5FA, 0x1F6CB, 0x1F6CD, 0x1F6CE, 0x1F6CF, 0x1F6E0, 0x1F6E1,
        0x1F6E2, 0x1F6E3, 0x1F6E4, 0x1F6E5, 0x1F6E9, 0x1F6F0, 0x1F6F3 -> true
        else -> false
    }
}

fun containsPotentialAppleEmoji(text: String): Boolean {
    for (i in text.indices) {
        val c = text[i]
        if (Character.isHighSurrogate(c)) return true
        val code = c.code
        if (code == 0xFE0F || code == 0x20E3) return true
        if (code in 0x231A..0x27BF || code in 0x2934..0x2B55 || code == 0x3030 || code == 0x303D || code == 0x3297 || code == 0x3299) {
            return true
        }
    }
    return false
}

internal fun findAppleEmojiRuns(text: String): List<AppleEmojiRun> {
    if (text.isEmpty() || !containsPotentialAppleEmoji(text)) return emptyList()
    val runs = mutableListOf<AppleEmojiRun>()
    val len = text.length
    var i = 0
    while (i < len) {
        val cp = Character.codePointAt(text, i)
        val cpLen = Character.charCount(cp)

        if (isKeycapBase(cp)) {
            var j = i + cpLen
            if (j < len && text[j] == '\uFE0F') j++
            if (j < len && text[j] == '\u20E3') {
                j++
                runs.add(AppleEmojiRun(i, j, text.substring(i, j)))
                i = j
                continue
            }
        }

        if (isRegionalIndicator(cp) && i + cpLen < len) {
            val nextCp = Character.codePointAt(text, i + cpLen)
            if (isRegionalIndicator(nextCp)) {
                val end = i + cpLen + Character.charCount(nextCp)
                runs.add(AppleEmojiRun(i, end, text.substring(i, end)))
                i = end
                continue
            }
        }

        if (cp == 0x1F3F4 && i + cpLen < len) {
            var j = i + cpLen
            var hasTag = false
            while (j < len) {
                val t = Character.codePointAt(text, j)
                if (isTagSpecChar(t)) {
                    hasTag = true
                    j += Character.charCount(t)
                } else if (t == 0xE007F && hasTag) {
                    j += Character.charCount(t)
                    runs.add(AppleEmojiRun(i, j, text.substring(i, j)))
                    i = j
                    break
                } else {
                    break
                }
            }
            if (i == j && hasTag) continue
        }

        val nextIsVs16 = (i + cpLen < len) && text[i + cpLen] == '\uFE0F'
        val nextIsVs15 = (i + cpLen < len) && text[i + cpLen] == '\uFE0E'
        val startsEmoji = !nextIsVs15 && (
            isStandaloneEmojiCodepoint(cp) || (nextIsVs16 && isVs16EmojiCandidate(cp))
        )
        if (startsEmoji) {
            var j = i + cpLen
            if (j < len && text[j] == '\uFE0F') j++
            if (j < len) {
                val mod = Character.codePointAt(text, j)
                if (isSkinToneModifier(mod)) {
                    j += Character.charCount(mod)
                }
            }
            while (j < len && text[j] == '\u200D') {
                val afterZwj = j + 1
                if (afterZwj >= len) break
                val zwjCp = Character.codePointAt(text, afterZwj)
                val zwjCpLen = Character.charCount(zwjCp)
                if (isVs16EmojiCandidate(zwjCp) || isStandaloneEmojiCodepoint(zwjCp)) {
                    j = afterZwj + zwjCpLen
                    if (j < len && text[j] == '\uFE0F') j++
                    if (j < len) {
                        val mod = Character.codePointAt(text, j)
                        if (isSkinToneModifier(mod)) {
                            j += Character.charCount(mod)
                        }
                    }
                } else {
                    break
                }
            }
            runs.add(AppleEmojiRun(i, j, text.substring(i, j)))
            i = j
            continue
        }

        i += cpLen
    }
    return runs
}

internal fun appleEmojiCandidateUrls(emoji: String): List<String> {
    if (emoji.isBlank()) return emptyList()
    resolvedAppleEmojiUrlCache[emoji]?.let { cached ->
        return listOf(cached)
    }

    val cps = mutableListOf<Int>()
    var idx = 0
    while (idx < emoji.length) {
        val cp = Character.codePointAt(emoji, idx)
        cps.add(cp)
        idx += Character.charCount(cp)
    }
    if (cps.isEmpty()) return emptyList()

    val hasZwj = cps.contains(0x200D)
    val hasKeycap = cps.contains(0x20E3)

    fun List<Int>.toHexSlug(): String = joinToString("-") { cp ->
        val hex = cp.toString(16).lowercase()
        if (hex.length < 4) hex.padStart(4, '0') else hex
    }

    val slugs = LinkedHashSet<String>()

    when {
        hasKeycap -> {
            val base = cps.first()
            slugs.add(listOf(base, 0xFE0F, 0x20E3).toHexSlug())
            slugs.add(listOf(base, 0x20E3).toHexSlug())
        }
        hasZwj -> {
            slugs.add(cps.toHexSlug())
            val normalizedZwj = buildList {
                for (i in cps.indices) {
                    val c = cps[i]
                    add(c)
                    val next = cps.getOrNull(i + 1)
                    if (c != 0xFE0F && c != 0x200D && next != 0xFE0F && needsTrailingFe0fInDatasource(c)) {
                        add(0xFE0F)
                    }
                }
            }
            slugs.add(normalizedZwj.toHexSlug())
            val withoutFe0f = cps.filter { it != 0xFE0F }
            if (withoutFe0f.isNotEmpty()) slugs.add(withoutFe0f.toHexSlug())
        }
        else -> {
            val withoutFe0f = cps.filter { it != 0xFE0F }
            val first = withoutFe0f.firstOrNull() ?: cps.first()
            val singleNeedsFe0f = withoutFe0f.size == 1 && needsTrailingFe0fInDatasource(first)
            if (singleNeedsFe0f) {
                slugs.add(listOf(first, 0xFE0F).toHexSlug())
                slugs.add(listOf(first).toHexSlug())
            } else {
                if (withoutFe0f.isNotEmpty()) slugs.add(withoutFe0f.toHexSlug())
                slugs.add(cps.toHexSlug())
                if (withoutFe0f.size == 1) {
                    slugs.add(listOf(first, 0xFE0F).toHexSlug())
                }
            }
        }
    }

    val urls = ArrayList<String>(slugs.size * 2)
    for (slug in slugs) {
        urls.add("$APPLE_EMOJI_CDN_PRIMARY$slug.png")
    }
    for (slug in slugs) {
        urls.add("$APPLE_EMOJI_CDN_FALLBACK$slug.png")
    }
    return urls
}

fun extractAvatarInitialsOrEmoji(title: String): Pair<String, Boolean> {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return "F" to false
    val runs = findAppleEmojiRuns(trimmed)
    if (runs.isNotEmpty() && runs.first().start == 0) {
        return runs.first().emoji to true
    }
    val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val letters = buildString {
        for (w in words) {
            if (length >= 2) break
            val cp = Character.codePointAt(w, 0)
            if (!isStandaloneEmojiCodepoint(cp) && !isRegionalIndicator(cp)) {
                append(String(Character.toChars(cp)).uppercase())
            }
        }
    }
    if (letters.isNotEmpty()) return letters to false
    if (runs.isNotEmpty()) return runs.first().emoji to true
    return "F" to false
}

fun extractJumboEmojisOrNull(text: String): List<String>? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed.length > 36 || !containsPotentialAppleEmoji(trimmed)) return null
    val runs = findAppleEmojiRuns(trimmed)
    if (runs.isEmpty() || runs.size > 3) return null
    var cursor = 0
    for (run in runs) {
        if (trimmed.substring(cursor, run.start).isNotBlank()) return null
        cursor = run.end
    }
    if (trimmed.substring(cursor).isNotBlank()) return null
    return runs.map { it.emoji }
}

@Composable
fun AppleEmojiIcon(
    emoji: String,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val candidates = remember(emoji) { appleEmojiCandidateUrls(emoji) }
    var candidateIdx by remember(emoji) { mutableIntStateOf(0) }
    val currentUrl = candidates.getOrNull(candidateIdx)
    val context = LocalContext.current
    val density = LocalDensity.current
    val px = remember(size, density) {
        with(density) { size.roundToPx() }.coerceIn(32, 160)
    }

    if (currentUrl == null) {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            Text(
                text = emoji,
                fontSize = (size.value * 0.78f).sp,
                maxLines = 1,
                softWrap = false
            )
        }
        return
    }

    val request = remember(currentUrl, px) {
        ImageRequest.Builder(context)
            .data(currentUrl)
            .size(Size(px, px))
            .memoryCacheKey("apple_emoji_${currentUrl}_$px")
            .diskCacheKey("apple_emoji_$currentUrl")
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = request,
        onState = { state ->
            when (state) {
                is AsyncImagePainter.State.Success -> {
                    resolvedAppleEmojiUrlCache[emoji] = currentUrl
                }
                is AsyncImagePainter.State.Error -> {
                    if (candidateIdx + 1 <= candidates.size) {
                        candidateIdx += 1
                    }
                }
                else -> Unit
            }
        }
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (painter.state !is AsyncImagePainter.State.Success) {
            Text(
                text = emoji,
                fontSize = (size.value * 0.74f).sp,
                color = Color.Unspecified,
                maxLines = 1,
                softWrap = false
            )
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size)
        )
    }
}

internal fun animatedEmojiCandidateUrls(emoji: String): List<String> {
    if (emoji.isBlank() || unsupportedAnimatedEmojiSet.contains(emoji)) return emptyList()
    resolvedAnimatedEmojiUrlCache[emoji]?.let { return listOf(it) }

    val cps = mutableListOf<Int>()
    var idx = 0
    while (idx < emoji.length) {
        val cp = Character.codePointAt(emoji, idx)
        cps.add(cp)
        idx += Character.charCount(cp)
    }
    if (cps.isEmpty()) return emptyList()

    fun List<Int>.toNotoSlug(): String = joinToString("_") { cp ->
        cp.toString(16).lowercase()
    }

    val slugs = LinkedHashSet<String>()
    val withoutFe0f = cps.filter { it != 0xFE0F }
    val first = withoutFe0f.firstOrNull() ?: cps.first()
    val hasZwj = cps.contains(0x200D)

    if (hasZwj) {
        if (withoutFe0f.isNotEmpty()) slugs.add(withoutFe0f.toNotoSlug())
        slugs.add(cps.toNotoSlug())
    } else if (withoutFe0f.size == 1 && needsTrailingFe0fInDatasource(first)) {
        slugs.add(listOf(first, 0xFE0F).toNotoSlug())
        slugs.add(listOf(first).toNotoSlug())
    } else {
        if (withoutFe0f.isNotEmpty()) slugs.add(withoutFe0f.toNotoSlug())
        slugs.add(cps.toNotoSlug())
    }

    val preferWebp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    val urls = ArrayList<String>(slugs.size * 2)
    for (slug in slugs) {
        if (preferWebp) {
            urls.add("$NOTO_ANIMATED_EMOJI_CDN$slug/512.webp")
        }
        urls.add("$NOTO_ANIMATED_EMOJI_CDN$slug/512.gif")
    }
    return urls
}

/**
 * Renders a real animated emoji (Google Noto Animated Emoji WebP/GIF via Coil ImageDecoder/GifDecoder)
 * with instant Apple PNG placeholder underneath and seamless Apple PNG fallback if unavailable.
 */
@Composable
fun AnimatedEmojiIcon(
    emoji: String,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val candidates = remember(emoji) { animatedEmojiCandidateUrls(emoji) }
    var candidateIdx by remember(emoji) { mutableIntStateOf(0) }
    val currentUrl = candidates.getOrNull(candidateIdx)
    val context = LocalContext.current
    val density = LocalDensity.current
    val px = remember(size, density) {
        with(density) { size.roundToPx() }.coerceIn(48, 256)
    }

    if (currentUrl == null) {
        AppleEmojiIcon(
            emoji = emoji,
            size = size,
            modifier = modifier,
            contentDescription = contentDescription
        )
        return
    }

    val request = remember(currentUrl, px) {
        ImageRequest.Builder(context)
            .data(currentUrl)
            .size(Size(px, px))
            .decoderFactory(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoderDecoder.Factory()
                } else {
                    GifDecoder.Factory()
                }
            )
            .memoryCacheKey("anim_emoji_${currentUrl}_$px")
            .diskCacheKey("anim_emoji_$currentUrl")
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = request,
        onState = { state ->
            when (state) {
                is AsyncImagePainter.State.Success -> {
                    resolvedAnimatedEmojiUrlCache[emoji] = currentUrl
                }
                is AsyncImagePainter.State.Error -> {
                    if (candidateIdx + 1 < candidates.size) {
                        candidateIdx += 1
                    } else {
                        unsupportedAnimatedEmojiSet.add(emoji)
                        candidateIdx = candidates.size
                    }
                }
                else -> Unit
            }
        }
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (painter.state !is AsyncImagePainter.State.Success) {
            AppleEmojiIcon(
                emoji = emoji,
                size = size,
                contentDescription = null
            )
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
fun AppleEmojiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    style: TextStyle = LocalTextStyle.current
) {
    val runs = remember(text) { findAppleEmojiRuns(text) }
    if (runs.isEmpty()) {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            style = style
        )
        return
    }

    val effectiveFontSize = when {
        fontSize.isSpecified -> fontSize
        style.fontSize.isSpecified -> style.fontSize
        else -> 15.sp
    }
    val emojiPlaceholderSp = (effectiveFontSize.value * 1.18f).sp
    val emojiDp = (effectiveFontSize.value * 1.16f).dp

    val (annotated, inlineContent) = remember(text, runs, emojiPlaceholderSp, emojiDp) {
        val map = HashMap<String, InlineTextContent>(runs.size)
        val built = buildAnnotatedString {
            var cursor = 0
            runs.forEachIndexed { idx, run ->
                if (run.start > cursor) {
                    append(text.substring(cursor, run.start))
                }
                val key = "ae_$idx"
                appendInlineContent(key, run.emoji)
                map[key] = InlineTextContent(
                    placeholder = Placeholder(
                        width = emojiPlaceholderSp,
                        height = emojiPlaceholderSp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                    )
                ) {
                    AppleEmojiIcon(emoji = run.emoji, size = emojiDp)
                }
                cursor = run.end
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
        built to map
    }

    Text(
        text = annotated,
        inlineContent = inlineContent,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        style = style
    )
}

@Composable
fun AppleEmojiAnnotatedText(
    annotated: AnnotatedString,
    style: TextStyle,
    hideEmojisInsideSpoiler: Boolean = false,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val rawText = annotated.text
    val runs = remember(rawText) { findAppleEmojiRuns(rawText) }
    if (runs.isEmpty()) {
        Text(
            text = annotated,
            style = style,
            onTextLayout = onTextLayout,
            modifier = modifier
        )
        return
    }

    val effectiveFontSize = if (style.fontSize.isSpecified) style.fontSize else 15.sp
    val emojiPlaceholderSp = (effectiveFontSize.value * 1.18f).sp
    val emojiDp = (effectiveFontSize.value * 1.16f).dp

    val (rebuilt, inlineContent) = remember(
        annotated,
        runs,
        hideEmojisInsideSpoiler,
        emojiPlaceholderSp,
        emojiDp
    ) {
        val map = HashMap<String, InlineTextContent>(runs.size)
        val result = buildAnnotatedString {
            var cursor = 0
            runs.forEachIndexed { idx, run ->
                if (run.start > cursor) {
                    append(rawText.substring(cursor, run.start))
                }
                val isInsideHiddenSpoiler = hideEmojisInsideSpoiler &&
                    annotated.getStringAnnotations("SPOILER", run.start, run.end).isNotEmpty()
                val key = "ae_$idx"
                appendInlineContent(key, run.emoji)
                map[key] = InlineTextContent(
                    placeholder = Placeholder(
                        width = emojiPlaceholderSp,
                        height = emojiPlaceholderSp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                    )
                ) {
                    if (isInsideHiddenSpoiler) {
                        Box(modifier = Modifier.size(emojiDp))
                    } else {
                        AppleEmojiIcon(emoji = run.emoji, size = emojiDp)
                    }
                }
                cursor = run.end
            }
            if (cursor < rawText.length) {
                append(rawText.substring(cursor))
            }
            annotated.spanStyles.forEach { range ->
                addStyle(range.item, range.start, range.end)
            }
            annotated.paragraphStyles.forEach { range ->
                addStyle(range.item, range.start, range.end)
            }
            annotated.getStringAnnotations(0, rawText.length).forEach { ann ->
                addStringAnnotation(ann.tag, ann.item, ann.start, ann.end)
            }
        }
        result to map
    }

    Text(
        text = rebuilt,
        inlineContent = inlineContent,
        style = style,
        onTextLayout = onTextLayout,
        modifier = modifier
    )
}
