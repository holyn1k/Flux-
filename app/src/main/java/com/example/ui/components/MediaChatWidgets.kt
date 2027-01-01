package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.provider.Settings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.rounded.Description
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.GifItemUi
import com.example.data.InlineButtonTypeKind
import com.example.data.InlineButtonUi
import com.example.data.MaxUiHelpers
import com.example.data.MessageMediaUi
import com.example.data.StickerFormatKind
import com.example.data.TextEntityKind
import com.example.data.TextEntityUi
import com.example.localization.FluxStrings
import com.example.ui.FileDownloadStateUi
import com.example.ui.PlayingAudioUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

@Composable
fun KeepScreenOnEffect(enabled: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view, context, enabled) {
        if (enabled) {
            val prev = view.keepScreenOn
            view.keepScreenOn = true
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            val activityWindow = (context as? Activity)?.window
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose {
                view.keepScreenOn = prev
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        } else {
            onDispose { }
        }
    }
}

private val FLUX_URL_REGEX = Regex(
    """(https?://[^\s]+|max://[^\s]+|oneme://[^\s]+|flux://[^\s]+|(?:www\.|web\.|m\.|app\.|calls\.)?(?:max\.ru|oneme\.ru)/[^\s]+)""",
    RegexOption.IGNORE_CASE
)

private val FLUX_USERNAME_REGEX = Regex(
    """(?<![A-Za-z0-9._%+-])@([A-Za-z0-9_]{3,64})\b"""
)

private fun isFluxInAppMaxLink(url: String): Boolean {
    val lower = url.trim().lowercase()
    return lower.contains("://max.ru/") ||
        lower.contains("://www.max.ru/") ||
        lower.contains("://web.max.ru/") ||
        lower.contains("://m.max.ru/") ||
        lower.contains("://app.max.ru/") ||
        lower.contains("://calls.max.ru/") ||
        lower.contains("://oneme.ru/") ||
        lower.startsWith("max.ru/") ||
        lower.startsWith("www.max.ru/") ||
        lower.startsWith("web.max.ru/") ||
        lower.startsWith("oneme.ru/") ||
        lower.startsWith("max://") ||
        lower.startsWith("oneme://") ||
        lower.startsWith("flux://") ||
        lower.startsWith(":") ||
        lower == "https://max.ru" ||
        lower == "http://max.ru"
}

fun buildFormattedMessageAnnotatedString(
    rawText: String,
    rawEntities: List<TextEntityUi>,
    baseColor: Color,
    linkColor: Color,
    codeBgColor: Color,
    spoilerBgColor: Color,
    spoilerRevealed: Boolean,
    hideSpoilerText: Boolean = true,
    includeAutoLinks: Boolean = true,
    allowMarkdownFallback: Boolean = true
): AnnotatedString {
    val (text, entities) = if (
        allowMarkdownFallback &&
        rawEntities.isEmpty() &&
        rawText.isNotEmpty() &&
        !com.flux.shared.gif.FluxGifProtocol.isGifMessage(rawText)
    ) {
        val (parsedText, parsedMax) = com.flux.shared.max.MaxMappers.parseMarkdownEntities(rawText)
        if (parsedMax.isNotEmpty()) {
            parsedText to parsedMax.map { e ->
                TextEntityUi(
                    offset = e.offset,
                    length = e.length,
                    kind = when (e.kind) {
                        com.flux.shared.max.MaxTextEntityKind.BOLD -> TextEntityKind.BOLD
                        com.flux.shared.max.MaxTextEntityKind.ITALIC -> TextEntityKind.ITALIC
                        com.flux.shared.max.MaxTextEntityKind.STRIKETHROUGH -> TextEntityKind.STRIKETHROUGH
                        com.flux.shared.max.MaxTextEntityKind.UNDERLINE -> TextEntityKind.UNDERLINE
                        com.flux.shared.max.MaxTextEntityKind.CODE -> TextEntityKind.CODE
                        com.flux.shared.max.MaxTextEntityKind.SPOILER -> TextEntityKind.SPOILER
                        com.flux.shared.max.MaxTextEntityKind.URL -> TextEntityKind.URL
                        com.flux.shared.max.MaxTextEntityKind.MENTION -> TextEntityKind.MENTION
                        com.flux.shared.max.MaxTextEntityKind.ANIMOJI -> TextEntityKind.ANIMOJI
                    },
                    url = e.url,
                    entityId = e.entityId
                )
            }
        } else {
            rawText to rawEntities
        }
    } else {
        rawText to rawEntities
    }

    return buildAnnotatedString {
        append(text)
        if (baseColor != Color.Unspecified && text.isNotEmpty()) {
            addStyle(SpanStyle(color = baseColor), 0, text.length)
        }
        val len = text.length
        if (len > 0 && entities.isNotEmpty()) {
            val boundaries = sortedSetOf(0, len)
            entities.forEach { e ->
                val s = e.offset.coerceIn(0, len)
                val end = (e.offset + e.length).coerceIn(s, len)
                if (end > s) {
                    boundaries.add(s)
                    boundaries.add(end)
                }
            }
            val bounds = boundaries.toList()
            for (i in 0 until bounds.size - 1) {
                val segStart = bounds[i]
                val segEnd = bounds[i + 1]
                if (segEnd <= segStart) continue
                val active = entities.filter { e ->
                    val s = e.offset.coerceIn(0, len)
                    val end = (e.offset + e.length).coerceIn(s, len)
                    s <= segStart && end >= segEnd
                }
                if (active.isEmpty()) continue
                val isBold = active.any { it.kind == TextEntityKind.BOLD }
                val isItalic = active.any { it.kind == TextEntityKind.ITALIC }
                val isUnderline = active.any { it.kind == TextEntityKind.UNDERLINE }
                val isStrike = active.any { it.kind == TextEntityKind.STRIKETHROUGH }
                val isCode = active.any { it.kind == TextEntityKind.CODE }
                val isSpoiler = active.any { it.kind == TextEntityKind.SPOILER }
                val urlEntity = active.firstOrNull { it.kind == TextEntityKind.URL }
                val mentionEntity = active.firstOrNull { it.kind == TextEntityKind.MENTION }

                val decorations = mutableListOf<TextDecoration>()
                if (isUnderline || urlEntity != null) decorations.add(TextDecoration.Underline)
                if (isStrike) decorations.add(TextDecoration.LineThrough)
                val combinedDecoration = when {
                    decorations.isEmpty() -> null
                    decorations.size == 1 -> decorations[0]
                    else -> TextDecoration.combine(decorations)
                }

                val segColor = when {
                    isSpoiler && !spoilerRevealed && hideSpoilerText -> Color.Transparent
                    urlEntity != null || mentionEntity != null -> linkColor
                    else -> Color.Unspecified
                }
                val segBg = when {
                    isSpoiler && !spoilerRevealed -> spoilerBgColor
                    isSpoiler && spoilerRevealed -> spoilerBgColor.copy(alpha = (spoilerBgColor.alpha * 0.35f).coerceIn(0.08f, 0.25f))
                    isCode -> codeBgColor
                    else -> Color.Unspecified
                }

                addStyle(
                    SpanStyle(
                        color = segColor,
                        fontWeight = when {
                            isBold -> FontWeight.Bold
                            mentionEntity != null -> FontWeight.Medium
                            else -> null
                        },
                        fontStyle = if (isItalic) FontStyle.Italic else null,
                        textDecoration = combinedDecoration,
                        fontFamily = if (isCode) FontFamily.Monospace else null,
                        background = segBg
                    ),
                    segStart,
                    segEnd
                )

                if (isSpoiler && !spoilerRevealed && hideSpoilerText) {
                    addStringAnnotation("SPOILER", "1", segStart, segEnd)
                }
                val animojiEntity = active.firstOrNull { it.kind == TextEntityKind.ANIMOJI }
                if (animojiEntity != null) {
                    addStringAnnotation(
                        "ANIMOJI",
                        "${animojiEntity.entityId}|${animojiEntity.url}",
                        segStart,
                        segEnd
                    )
                }
                if (urlEntity != null) {
                    val targetUrl = urlEntity.url.ifBlank { text.substring(segStart, segEnd) }
                    val finalUrl = if (targetUrl.startsWith("http") || targetUrl.startsWith("max://") || targetUrl.startsWith("flux://")) {
                        targetUrl
                    } else {
                        "https://$targetUrl"
                    }
                    addStringAnnotation("URL", finalUrl, segStart, segEnd)
                } else if (mentionEntity != null) {
                    val rawHandle = text.substring(segStart, segEnd).trim().removePrefix("@")
                    val targetUrl = when {
                        mentionEntity.entityId > 0L -> "https://max.ru/u/${mentionEntity.entityId}"
                        mentionEntity.url.isNotBlank() -> mentionEntity.url
                        rawHandle.isNotBlank() -> "https://max.ru/$rawHandle"
                        else -> ""
                    }
                    if (targetUrl.isNotBlank()) {
                        addStringAnnotation("URL", targetUrl, segStart, segEnd)
                    }
                }
            }
        }
        // Auto-link raw https://max.ru/... / max://... links AND standalone @username MAX handles
        if (includeAutoLinks && len > 0) {
            val linkedRanges = mutableListOf<IntRange>()
            FLUX_URL_REGEX.findAll(text).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                val url = match.value.trimEnd('.', ',', ')', ']', ';')
                val clippedEnd = (start + url.length).coerceAtMost(end)
                if (clippedEnd > start) {
                    linkedRanges.add(start until clippedEnd)
                    val alreadyHasStrike = entities.any { e ->
                        e.kind == TextEntityKind.STRIKETHROUGH &&
                            e.offset <= start && (e.offset + e.length) >= clippedEnd
                    }
                    val linkDec = if (alreadyHasStrike) {
                        TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                    } else {
                        TextDecoration.Underline
                    }
                    addStyle(
                        SpanStyle(color = linkColor, textDecoration = linkDec),
                        start, clippedEnd
                    )
                    addStringAnnotation("URL", url, start, clippedEnd)
                }
            }
            FLUX_USERNAME_REGEX.findAll(text).forEach { match ->
                val start = match.range.first
                val end = match.range.last + 1
                val username = match.groupValues.getOrNull(1).orEmpty()
                if (username.length < 3 || end <= start) return@forEach
                val overlapsUrl = linkedRanges.any { r -> start < r.last + 1 && end > r.first }
                if (overlapsUrl) return@forEach
                val overlapsProtectedEntity = entities.any { e ->
                    val eStart = e.offset
                    val eEnd = e.offset + e.length
                    (e.kind == TextEntityKind.URL || e.kind == TextEntityKind.MENTION || e.kind == TextEntityKind.CODE) &&
                        start < eEnd && end > eStart
                }
                if (overlapsProtectedEntity) return@forEach
                val alreadyHasStrike = entities.any { e ->
                    e.kind == TextEntityKind.STRIKETHROUGH &&
                        e.offset <= start && (e.offset + e.length) >= end
                }
                val isSpoilerHidden = !spoilerRevealed && hideSpoilerText && entities.any { e ->
                    e.kind == TextEntityKind.SPOILER &&
                        e.offset <= start && (e.offset + e.length) >= end
                }
                addStyle(
                    SpanStyle(
                        color = if (isSpoilerHidden) Color.Transparent else linkColor,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (alreadyHasStrike) TextDecoration.LineThrough else null
                    ),
                    start,
                    end
                )
                addStringAnnotation("URL", "https://max.ru/$username", start, end)
            }
        }
    }
}

@Composable
fun RichFormattedMessageText(
    text: String,
    entities: List<TextEntityUi>,
    baseStyle: TextStyle,
    color: Color,
    linkColor: Color,
    strings: FluxStrings,
    onOpenInAppLink: ((String) -> Unit)? = null,
    onNonLinkTap: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var spoilerRevealed by remember(text) { mutableStateOf(false) }

    val annotated = remember(text, entities, spoilerRevealed, color, linkColor) {
        buildFormattedMessageAnnotatedString(
            rawText = text,
            rawEntities = entities,
            baseColor = color,
            linkColor = linkColor,
            codeBgColor = color.copy(alpha = 0.12f),
            spoilerBgColor = color.copy(alpha = 0.35f),
            spoilerRevealed = spoilerRevealed,
            hideSpoilerText = true,
            includeAutoLinks = true,
            allowMarkdownFallback = true
        )
    }

    val animojiEntitiesOnly = remember(text, entities) {
        val animojis = entities.filter { it.kind == TextEntityKind.ANIMOJI }
        if (animojis.isNotEmpty() && animojis.size <= 4) {
            val stripped = buildString {
                var cursor = 0
                animojis.sortedBy { it.offset }.forEach { e ->
                    val s = e.offset.coerceIn(0, text.length)
                    val end = (e.offset + e.length).coerceIn(s, text.length)
                    if (s > cursor) append(text.substring(cursor, s))
                    cursor = maxOf(cursor, end)
                }
                if (cursor < text.length) append(text.substring(cursor))
            }
            if (stripped.isBlank()) animojis.sortedBy { it.offset } else null
        } else null
    }

    val jumboEmojis = remember(text, entities) {
        if (entities.isEmpty()) extractJumboEmojisOrNull(text) else null
    }

    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentOpenLink by rememberUpdatedState(onOpenInAppLink)
    val currentNonLinkTap by rememberUpdatedState(onNonLinkTap)
    val currentDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentLongPress by rememberUpdatedState(onLongPress)

    if (animojiEntitiesOnly != null) {
        val jumboSize = when (animojiEntitiesOnly.size) {
            1 -> 96.dp
            2 -> 76.dp
            3 -> 64.dp
            else -> 56.dp
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.pointerInput(text) {
                detectTapGestures(
                    onDoubleTap = { currentDoubleTap?.invoke() },
                    onLongPress = { currentLongPress?.invoke() },
                    onTap = { currentNonLinkTap?.invoke() }
                )
            }
        ) {
            animojiEntitiesOnly.forEach { entity ->
                val s = entity.offset.coerceIn(0, text.length)
                val end = (entity.offset + entity.length).coerceIn(s, text.length)
                val glyph = text.substring(s, end).ifBlank { "✨" }
                FluxAnimojiGlyph(
                    emoji = glyph,
                    size = jumboSize,
                    mode = FluxAnimojiMode.Loop,
                    explicitLottieUrl = entity.url.takeIf { it.isNotBlank() },
                    entityId = entity.entityId
                )
            }
        }
        return
    }

    if (jumboEmojis != null) {
        val jumboSize = when (jumboEmojis.size) {
            1 -> 88.dp
            2 -> 68.dp
            else -> 56.dp
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.pointerInput(text) {
                detectTapGestures(
                    onDoubleTap = { currentDoubleTap?.invoke() },
                    onLongPress = { currentLongPress?.invoke() },
                    onTap = { currentNonLinkTap?.invoke() }
                )
            }
        ) {
            jumboEmojis.forEach { emoji ->
                FluxAnimojiGlyph(
                    emoji = emoji,
                    size = jumboSize,
                    mode = FluxAnimojiMode.Loop
                )
            }
        }
        return
    }

    AppleEmojiAnnotatedText(
        annotated = annotated,
        style = baseStyle,
        hideEmojisInsideSpoiler = !spoilerRevealed,
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(annotated) {
            detectTapGestures(
                onDoubleTap = { currentDoubleTap?.invoke() },
                onLongPress = { currentLongPress?.invoke() },
                onTap = { pos ->
                    val layout = layoutResult
                    if (layout != null) {
                        val offset = layout.getOffsetForPosition(pos)
                        val sp = annotated.getStringAnnotations("SPOILER", offset, offset).firstOrNull()
                        if (sp != null) {
                            spoilerRevealed = !spoilerRevealed
                            return@detectTapGestures
                        }
                        val urlAnn = annotated.getStringAnnotations("URL", offset, offset).firstOrNull()
                        if (urlAnn != null) {
                            val target = urlAnn.item
                            val openInApp = currentOpenLink
                            if (openInApp != null) {
                                openInApp(target)
                            } else {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                                }
                            }
                            return@detectTapGestures
                        }
                    }
                    currentNonLinkTap?.invoke()
                }
            )
        }
    )
}

private val stickerRemoteProbeCache = ConcurrentHashMap<String, String>()

private fun startAnimatedStickerDrawable(drawable: Drawable?) {
    var cur: Drawable? = drawable
    var depth = 0
    while (cur != null && depth < 6) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cur is AnimatedImageDrawable) {
            runCatching {
                cur.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                cur.setVisible(true, true)
                cur.start()
                cur.invalidateSelf()
            }
            return
        }
        if (cur is Animatable) {
            runCatching {
                cur.setVisible(true, true)
                cur.start()
                cur.invalidateSelf()
            }
            return
        }
        cur = when {
            cur is coil.drawable.ScaleDrawable -> cur.child
            cur is DrawableWrapper -> cur.drawable
            else -> null
        }
        depth++
    }
}

private fun stopAnimatedStickerDrawable(drawable: Drawable?) {
    var cur: Drawable? = drawable
    var depth = 0
    while (cur != null && depth < 6) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cur is AnimatedImageDrawable) {
            runCatching {
                if (cur.isRunning) cur.stop()
            }
            return
        }
        if (cur is Animatable) {
            runCatching {
                if (cur.isRunning) cur.stop()
            }
            return
        }
        cur = when {
            cur is coil.drawable.ScaleDrawable -> cur.child
            cur is DrawableWrapper -> cur.drawable
            else -> null
        }
        depth++
    }
}

@Composable
private fun rememberStickerViewportVisible(): Pair<Boolean, Modifier> {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isInViewport by remember { mutableStateOf(true) }
    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME, Lifecycle.Event.ON_START -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val trackMod = Modifier.onGloballyPositioned { coords ->
        if (!coords.isAttached) {
            if (isInViewport) isInViewport = false
            return@onGloballyPositioned
        }
        val root = view.rootView
        val winW = (root?.width?.takeIf { it > 1 } ?: view.width).toFloat()
        val winH = (root?.height?.takeIf { it > 1 } ?: view.height).toFloat()
        if (winW <= 1f || winH <= 1f) {
            if (!isInViewport) isInViewport = true
            return@onGloballyPositioned
        }
        // boundsInWindow() is already in window coordinates [0..winW] x [0..winH]
        val b = coords.boundsInWindow()
        val visible = b.width > 1f &&
            b.height > 1f &&
            b.right > -32f &&
            b.left < winW + 32f &&
            b.bottom > -32f &&
            b.top < winH + 32f
        if (visible != isInViewport) {
            isInViewport = visible
        }
    }
    return (isInViewport && isLifecycleResumed) to trackMod
}

@Composable
private fun AnimatedStickerImage(
    data: Any,
    contentDescription: String,
    size: Dp,
    isVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isUltraLite = com.example.ui.theme.LocalFluxVisualConfig.current.isUltraLite
    val req = remember(data, isUltraLite) {
        coil.request.ImageRequest.Builder(context)
            .data(data)
            .apply {
                if (isUltraLite) {
                    size(192, 192)
                    memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                    allowRgb565(true)
                    setParameter("coil#repeat_count", 0)
                } else {
                    memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                    allowHardware(false)
                    allowRgb565(false)
                    setParameter("coil#repeat_count", -1)
                }
            }
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = req)
    val painterState = painter.state
    val shouldAnimate = !isUltraLite && isVisible
    LaunchedEffect(painterState, shouldAnimate) {
        val drawable = (painterState as? AsyncImagePainter.State.Success)?.result?.drawable
        if (drawable != null) {
            if (shouldAnimate) {
                startAnimatedStickerDrawable(drawable)
            } else {
                stopAnimatedStickerDrawable(drawable)
            }
        }
    }
    DisposableEffect(painterState, shouldAnimate) {
        val drawable = (painterState as? AsyncImagePainter.State.Success)?.result?.drawable
        if (drawable != null) {
            if (shouldAnimate) {
                startAnimatedStickerDrawable(drawable)
            } else {
                stopAnimatedStickerDrawable(drawable)
            }
        }
        onDispose {
            if (drawable != null) {
                stopAnimatedStickerDrawable(drawable)
            }
        }
    }
    Image(
        painter = painter,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .then(modifier)
    )
}

@Composable
fun StickerBubbleView(
    sticker: MessageMediaUi.Sticker,
    size: Dp = 136.dp,
    onDownloadFile: (Int) -> Unit,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val (isVisibleOnScreen, visibilityMod) = rememberStickerViewportVisible()
    val localPath = sticker.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val remoteUrl = sticker.remoteUrl?.takeIf { it.isNotBlank() }
    val explicitVideoUrl = remoteUrl?.takeIf { u ->
        val low = u.substringBefore("?").lowercase()
        low.endsWith(".mp4") || low.endsWith(".webm")
    }
    val explicitLottieUrl = sticker.lottieUrl?.takeIf { it.isNotBlank() }
        ?: remoteUrl?.takeIf { u ->
            val low = u.substringBefore("?").lowercase()
            low.endsWith(".json") || low.endsWith(".tgs") || low.endsWith(".lottie")
        }
    val needsExtensionlessProbe = localPath == null &&
        explicitVideoUrl == null &&
        explicitLottieUrl == null &&
        remoteUrl != null &&
        run {
            val low = remoteUrl.substringBefore("?").lowercase()
            !low.endsWith(".webp") && !low.endsWith(".png") && !low.endsWith(".jpg") &&
                !low.endsWith(".jpeg") && !low.endsWith(".gif")
        }

    val clickMod = visibilityMod.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)

    // Probe extensionless remote URLs once (cached in-memory + disk) to distinguish Lottie/TGS vs WebM/MP4 vs Animated WebP
    var probedKind by remember(remoteUrl, explicitLottieUrl, explicitVideoUrl) {
        mutableStateOf(
            when {
                explicitVideoUrl != null -> "VIDEO"
                explicitLottieUrl != null -> stickerRemoteProbeCache[explicitLottieUrl]
                remoteUrl != null && needsExtensionlessProbe -> stickerRemoteProbeCache[remoteUrl]
                else -> "RASTER"
            }
        )
    }

    val urlToFetch = explicitLottieUrl ?: if (needsExtensionlessProbe) remoteUrl else null
    if (localPath == null && urlToFetch != null && probedKind == null) {
        LaunchedEffect(urlToFetch, isVisibleOnScreen) {
            if (!isVisibleOnScreen || stickerRemoteProbeCache.containsKey(urlToFetch)) {
                probedKind = stickerRemoteProbeCache[urlToFetch] ?: probedKind
                return@LaunchedEffect
            }
            val detected = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val cacheDir = File(context.cacheDir, "lottie_stickers").apply { mkdirs() }
                    val cacheFile = File(cacheDir, "${urlToFetch.hashCode().toUInt()}.json")
                    if (cacheFile.exists() && cacheFile.length() > 16L) {
                        val cached = cacheFile.readText()
                        if (cached.trimStart().startsWith("{")) return@runCatching "LOTTIE:$cached"
                    }
                    val req = okhttp3.Request.Builder().url(urlToFetch).get().build()
                    val rawBytes = com.flux.shared.max.platformMaxOkHttpClient()
                        .newCall(req)
                        .execute()
                        .use { resp -> if (resp.isSuccessful) resp.body?.bytes() else null }
                        ?: return@runCatching "RASTER"
                    if (rawBytes.isEmpty()) return@runCatching "RASTER"
                    val isGzip = rawBytes.size >= 2 && rawBytes[0] == 0x1f.toByte() && rawBytes[1] == 0x8b.toByte()
                    if (isGzip) {
                        val jsonStr = GZIPInputStream(java.io.ByteArrayInputStream(rawBytes)).bufferedReader().use { it.readText() }
                        if (jsonStr.trimStart().startsWith("{")) {
                            runCatching { cacheFile.writeText(jsonStr) }
                            return@runCatching "LOTTIE:$jsonStr"
                        }
                    }
                    val isWebM = rawBytes.size >= 4 &&
                        rawBytes[0] == 0x1a.toByte() && rawBytes[1] == 0x45.toByte() &&
                        rawBytes[2] == 0xdf.toByte() && rawBytes[3] == 0xa3.toByte()
                    val isMp4 = rawBytes.size >= 8 &&
                        rawBytes[4] == 'f'.code.toByte() && rawBytes[5] == 't'.code.toByte() &&
                        rawBytes[6] == 'y'.code.toByte() && rawBytes[7] == 'p'.code.toByte()
                    if (isWebM || isMp4) {
                        return@runCatching "VIDEO"
                    }
                    val head = rawBytes.take(32).toByteArray().decodeToString().trimStart()
                    if (head.startsWith("{")) {
                        val fullJson = rawBytes.decodeToString()
                        if (fullJson.trimStart().startsWith("{")) {
                            runCatching { cacheFile.writeText(fullJson) }
                            return@runCatching "LOTTIE:$fullJson"
                        }
                    }
                    "RASTER"
                }.getOrDefault("RASTER")
            }
            stickerRemoteProbeCache[urlToFetch] = detected
            probedKind = detected
        }
    }

    // 1. Remote Lottie / TGS animated sticker
    val lottieJsonPayload = probedKind?.takeIf { it.startsWith("LOTTIE:") }?.removePrefix("LOTTIE:")
    if (localPath == null && !lottieJsonPayload.isNullOrBlank()) {
        val isUltraLite = com.example.ui.theme.LocalFluxVisualConfig.current.isUltraLite
        val composition by rememberLottieComposition(
            spec = LottieCompositionSpec.JsonString(lottieJsonPayload),
            cacheKey = urlToFetch ?: lottieJsonPayload.hashCode().toString()
        )
        if (composition != null) {
            val progress by com.airbnb.lottie.compose.animateLottieCompositionAsState(
                composition = composition,
                isPlaying = !isUltraLite && isVisibleOnScreen,
                restartOnPlay = false,
                iterations = if (isUltraLite) 1 else LottieConstants.IterateForever
            )
            LottieAnimation(
                composition = composition,
                progress = { if (isUltraLite) 0f else progress },
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(12.dp))
                    .then(clickMod)
            )
            return
        }
    }

    // 2. Remote video sticker (MP4 / WebM)
    if (localPath == null && (explicitVideoUrl != null || probedKind == "VIDEO") && remoteUrl != null) {
        InlineLoopingVideoBox(
            path = explicitVideoUrl ?: remoteUrl,
            muted = true,
            fillCrop = false,
            isVisible = isVisibleOnScreen,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(14.dp))
                .then(clickMod)
        )
        return
    }

    // 3. Remote animated WebP / GIF / PNG raster sticker (or optimistic render while probing extensionless URL)
    if (localPath == null && remoteUrl != null && explicitLottieUrl == null) {
        AnimatedStickerImage(
            data = remoteUrl,
            contentDescription = sticker.emoji.ifBlank { "Sticker" },
            size = size,
            isVisible = isVisibleOnScreen,
            modifier = clickMod
        )
        return
    }

    if (localPath == null && remoteUrl != null) {
        AnimatedStickerImage(
            data = remoteUrl,
            contentDescription = sticker.emoji.ifBlank { "Sticker" },
            size = size,
            isVisible = isVisibleOnScreen,
            modifier = clickMod
        )
        return
    }

    if (localPath == null) {
        Box(
            modifier = Modifier
                .size(size)
                .then(visibilityMod)
                .clickable { onClick?.invoke() ?: onDownloadFile(sticker.fileId) },
            contentAlignment = Alignment.Center
        ) {
            AppleEmojiIcon(emoji = sticker.emoji.ifBlank { "🙂" }, size = 56.dp)
        }
        return
    }

    when (sticker.format) {
        StickerFormatKind.TGS -> {
            val lottieJson = remember(localPath) {
                runCatching {
                    val bytes = File(localPath).readBytes()
                    if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                        GZIPInputStream(java.io.ByteArrayInputStream(bytes)).bufferedReader().use { it.readText() }
                    } else {
                        bytes.decodeToString()
                    }
                }.getOrNull()
            }
            if (!lottieJson.isNullOrBlank()) {
                val isUltraLite = com.example.ui.theme.LocalFluxVisualConfig.current.isUltraLite
                val composition by rememberLottieComposition(
                    spec = LottieCompositionSpec.JsonString(lottieJson),
                    cacheKey = localPath
                )
                val progress by com.airbnb.lottie.compose.animateLottieCompositionAsState(
                    composition = composition,
                    isPlaying = !isUltraLite && isVisibleOnScreen,
                    restartOnPlay = false,
                    iterations = if (isUltraLite) 1 else LottieConstants.IterateForever
                )
                LottieAnimation(
                    composition = composition,
                    progress = { if (isUltraLite) 0f else progress },
                    modifier = Modifier.size(size).then(clickMod)
                )
            } else {
                AppleEmojiIcon(emoji = sticker.emoji.ifBlank { "✨" }, size = 56.dp)
            }
        }
        StickerFormatKind.WEBM -> {
            InlineLoopingVideoBox(
                path = localPath,
                muted = true,
                fillCrop = false,
                isVisible = isVisibleOnScreen,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(14.dp))
                    .then(clickMod)
            )
        }
        StickerFormatKind.WEBP -> {
            AnimatedStickerImage(
                data = File(localPath),
                contentDescription = sticker.emoji.ifBlank { "Sticker" },
                size = size,
                isVisible = isVisibleOnScreen,
                modifier = clickMod
            )
        }
    }
}

fun formatTelegramDownloadStatus(state: FileDownloadStateUi?): String? {
    if (state == null || !state.isDownloading) return null
    val dl = state.downloadedBytes.coerceAtLeast(0L)
    val total = state.totalBytes.coerceAtLeast(0L)
    return when {
        total > 0L -> {
            val pct = ((dl.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
            "$pct% • ${MaxUiHelpers.formatFileSize(dl)} / ${MaxUiHelpers.formatFileSize(total)}"
        }
        dl > 0L -> "Загрузка • ${MaxUiHelpers.formatFileSize(dl)}"
        else -> "Загрузка…"
    }
}

/**
 * Telegram-style circular progress ring overlay for photos, videos, video notes, voice & files.
 * Shows animated radial progress with a cancel X icon while downloading, download arrow before
 * download, or play icon when ready.
 */
@Composable
fun FluxTelegramDownloadBadge(
    downloadState: FileDownloadStateUi?,
    isBusy: Boolean = false,
    isReady: Boolean = false,
    isPlaying: Boolean = false,
    badgeSize: Dp = 52.dp,
    containerColor: Color = Color.Black.copy(alpha = 0.58f),
    contentColor: Color = Color.White,
    showStatusPill: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDownloading = downloadState?.isDownloading == true
    val dl = downloadState?.downloadedBytes ?: 0L
    val total = downloadState?.totalBytes ?: 0L
    val rawProgress = if (isDownloading && total > 0L) {
        (dl.toFloat() / total.toFloat()).coerceIn(0.03f, 1f)
    } else {
        -1f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress.coerceAtLeast(0.03f),
        animationSpec = tween(durationMillis = 120),
        label = "tg_media_dl_ring"
    )
    val statusText = remember(downloadState) { formatTelegramDownloadStatus(downloadState) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier
                .size(badgeSize)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isDownloading || isBusy) {
                    if (rawProgress >= 0f) {
                        CircularProgressIndicator(
                            progress = { animatedProgress },
                            color = contentColor,
                            trackColor = contentColor.copy(alpha = 0.25f),
                            strokeWidth = 3.dp,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.size(badgeSize - 6.dp)
                        )
                    } else {
                        CircularProgressIndicator(
                            color = contentColor,
                            trackColor = contentColor.copy(alpha = 0.25f),
                            strokeWidth = 3.dp,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.size(badgeSize - 6.dp)
                        )
                    }
                    if (isDownloading) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Отменить загрузку",
                            tint = contentColor,
                            modifier = Modifier.size((badgeSize.value * 0.42f).dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = when {
                            !isReady -> Icons.Rounded.Download
                            isPlaying -> Icons.Rounded.Pause
                            else -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = if (!isReady) "Скачать" else if (isPlaying) "Пауза" else "Воспроизвести",
                        tint = contentColor,
                        modifier = Modifier.size((badgeSize.value * 0.54f).dp)
                    )
                }
            }
        }
        if (showStatusPill && statusText != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.68f)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoNoteBubble(
    videoNote: MessageMediaUi.VideoNote,
    strings: FluxStrings,
    onDownloadFile: (Int) -> Unit,
    onResolveUrl: (suspend () -> String?)? = null,
    messageId: Long = 0L,
    transcription: String? = null,
    isTranscribing: Boolean = false,
    onRequestTranscription: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    onToggleSelect: () -> Unit = {},
    downloadState: FileDownloadStateUi? = null,
    onStartDownload: ((onReady: (String) -> Unit) -> Unit)? = null,
    onCancelDownload: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resolvedUrl by remember(videoNote.fileId, videoNote.remoteId) { mutableStateOf<String?>(null) }
    var resolving by remember(videoNote.fileId, videoNote.remoteId) { mutableStateOf(false) }
    val playableLocal = downloadState?.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ?: videoNote.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val playableRemote = videoNote.remoteUrl?.takeIf { it.isNotBlank() } ?: resolvedUrl
    val playableSource = playableLocal ?: playableRemote
    val isDownloading = downloadState?.isDownloading == true

    // Keep player alive once activated so pausing freezes the exact frame and resuming continues seamlessly
    var activated by remember(videoNote.fileId, playableSource) { mutableStateOf(false) }
    var playing by remember(videoNote.fileId, playableSource) { mutableStateOf(false) }
    var isSpeed2x by remember(videoNote.fileId, playableSource) { mutableStateOf(false) }
    var isScrubbing by remember(videoNote.fileId, playableSource) { mutableStateOf(false) }
    var scrubFraction by remember(videoNote.fileId, playableSource) { mutableStateOf(0f) }
    var currentPosMs by remember(videoNote.fileId, playableSource) { mutableLongStateOf(0L) }
    var durationMs by remember(videoNote.fileId, playableSource) {
        mutableLongStateOf((videoNote.durationSec.coerceAtLeast(1)) * 1000L)
    }
    var transcriptExpanded by remember(messageId, videoNote.remoteId) { mutableStateOf(true) }
    val primaryColor = MaterialTheme.colorScheme.primary

    val circleSize by animateDpAsState(
        targetValue = if (activated && playing) 244.dp else if (activated) 222.dp else 196.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "video_note_size"
    )
    val ringExtraDp = if (activated) 16.dp else 0.dp

    // Create & keep ExoPlayer while activated (NOT destroyed on pause!)
    val activePlayer = remember(activated, playableSource) {
        if (!activated || playableSource == null) null
        else {
            runCatching {
                val uri = if (playableSource.startsWith("http", ignoreCase = true)) {
                    Uri.parse(playableSource)
                } else {
                    Uri.fromFile(File(playableSource))
                }
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(uri))
                    repeatMode = Player.REPEAT_MODE_OFF
                    prepare()
                    playWhenReady = true
                }
            }.getOrNull()
        }
    }

    DisposableEffect(activePlayer) {
        val player = activePlayer
        val listener = if (player != null) {
            object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        player.playWhenReady = false
                        player.seekTo(0L)
                        currentPosMs = 0L
                        isSpeed2x = false
                        playing = false
                        activated = false
                    }
                }
            }
        } else null
        if (player != null && listener != null) {
            player.addListener(listener)
        }
        onDispose {
            if (player != null && listener != null) {
                player.removeListener(listener)
            }
            player?.release()
        }
    }

    LaunchedEffect(activePlayer, playing) {
        val player = activePlayer ?: return@LaunchedEffect
        if (playing && player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            currentPosMs = 0L
        }
        player.playWhenReady = playing
    }

    LaunchedEffect(activePlayer, isSpeed2x) {
        activePlayer?.setPlaybackParameters(PlaybackParameters(if (isSpeed2x) 2.0f else 1.0f))
    }

    LaunchedEffect(activePlayer, playing, isScrubbing) {
        val player = activePlayer ?: return@LaunchedEffect
        while (true) {
            val d = player.duration
            if (d > 0L) durationMs = d
            if (!isScrubbing) {
                currentPosMs = player.currentPosition.coerceAtLeast(0L)
            }
            kotlinx.coroutines.delay(if (playing) 80L else 250L)
        }
    }

    val latestPlayableSource by rememberUpdatedState(playableSource)
    val latestPlayableLocal by rememberUpdatedState(playableLocal)
    val latestIsDownloading by rememberUpdatedState(isDownloading)
    val latestActivated by rememberUpdatedState(activated)
    val latestPlaying by rememberUpdatedState(playing)
    val latestPlayer by rememberUpdatedState(activePlayer)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
    val latestOnToggleSelect by rememberUpdatedState(onToggleSelect)

    val progressFraction = if (isScrubbing) {
        scrubFraction
    } else {
        (currentPosMs.toFloat() / durationMs.coerceAtLeast(1000L).toFloat()).coerceIn(0f, 1f)
    }

    val triggerActivateOrToggle: () -> Unit = {
        if (latestIsDownloading) {
            onCancelDownload?.invoke()
        } else if (latestPlayableLocal != null) {
            if (!latestActivated) {
                currentPosMs = 0L
                activated = true
                playing = true
            } else {
                if (!latestPlaying && latestPlayer?.playbackState == Player.STATE_ENDED) {
                    latestPlayer?.seekTo(0L)
                    currentPosMs = 0L
                }
                playing = !latestPlaying
            }
        } else if (onStartDownload != null) {
            onStartDownload { localFile ->
                resolvedUrl = localFile
                currentPosMs = 0L
                activated = true
                playing = true
            }
        } else if (latestPlayableSource != null) {
            if (!latestActivated) {
                currentPosMs = 0L
                activated = true
                playing = true
            } else {
                if (!latestPlaying && latestPlayer?.playbackState == Player.STATE_ENDED) {
                    latestPlayer?.seekTo(0L)
                    currentPosMs = 0L
                }
                playing = !latestPlaying
            }
        } else if (onResolveUrl != null && !resolving) {
            resolving = true
            scope.launch {
                val fetched = runCatching { onResolveUrl() }.getOrNull()
                resolving = false
                if (!fetched.isNullOrBlank()) {
                    resolvedUrl = fetched
                    activated = true
                    playing = true
                } else {
                    onDownloadFile(videoNote.fileId)
                }
            }
        } else {
            onDownloadFile(videoNote.fileId)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(circleSize + ringExtraDp)
                .pointerInput(videoNote.fileId, playableSource) {
                    val touchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Consume down immediately so tapping/pausing/holding the video circle
                        // never leaks through to parent message bubble click handlers.
                        down.consume()

                        if (latestIsSelectionMode) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    val upDist = kotlin.math.hypot(
                                        (change.position.x - down.position.x).toDouble(),
                                        (change.position.y - down.position.y).toDouble()
                                    ).toFloat()
                                    if (upDist <= touchSlopPx * 1.5f) {
                                        latestOnToggleSelect()
                                    }
                                    break
                                }
                            }
                            return@awaitEachGesture
                        }

                        val downPos = down.position
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerRadius = minOf(cx, cy).coerceAtLeast(1f)
                        val distFromCenter = kotlin.math.hypot(
                            (downPos.x - cx).toDouble(),
                            (downPos.y - cy).toDouble()
                        ).toFloat()

                        fun angleToFraction(pos: Offset): Float {
                            val angleRad = kotlin.math.atan2(
                                (pos.y - cy).toDouble(),
                                (pos.x - cx).toDouble()
                            )
                            // Shift so -90 deg (12 o'clock) = 0.0, clockwise to 1.0
                            val deg = (Math.toDegrees(angleRad) + 90.0 + 360.0) % 360.0
                            return (deg / 360.0).toFloat().coerceIn(0f, 1f)
                        }

                        var startedScrub = latestActivated && distFromCenter >= outerRadius * 0.74f
                        if (startedScrub) {
                            val frac = angleToFraction(downPos)
                            isScrubbing = true
                            scrubFraction = frac
                            val seekMs = (frac * latestDurationMs).toLong()
                            currentPosMs = seekMs
                            latestPlayer?.seekTo(seekMs)
                        }

                        var dragged = startedScrub
                        var activated2x = false
                        val holdJob = if (latestActivated && latestPlaying && !startedScrub) {
                            scope.launch {
                                kotlinx.coroutines.delay(260L)
                                if (!dragged && latestPlaying) {
                                    activated2x = true
                                    isSpeed2x = true
                                }
                            }
                        } else null

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    if (!dragged && !activated2x) {
                                        triggerActivateOrToggle()
                                    }
                                    break
                                }
                                val moveDist = kotlin.math.hypot(
                                    (change.position.x - downPos.x).toDouble(),
                                    (change.position.y - downPos.y).toDouble()
                                ).toFloat()
                                if (!dragged && latestActivated && moveDist > touchSlopPx * 1.4f && !activated2x) {
                                    dragged = true
                                    holdJob?.cancel()
                                    isScrubbing = true
                                }
                                if (dragged && latestActivated) {
                                    val frac = angleToFraction(change.position)
                                    scrubFraction = frac
                                    val seekMs = (frac * latestDurationMs).toLong()
                                    currentPosMs = seekMs
                                    latestPlayer?.seekTo(seekMs)
                                    change.consume()
                                }
                            }
                        } finally {
                            holdJob?.cancel()
                            if (isSpeed2x) isSpeed2x = false
                            if (isScrubbing) isScrubbing = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Interactive circular progress & seek ring around the video circle
            if (activated) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = if (isScrubbing) 5.dp.toPx() else 3.5.dp.toPx()
                    val pad = strokePx / 2f + 1.dp.toPx()
                    val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                    val topLeft = Offset(pad, pad)
                    drawArc(
                        color = primaryColor.copy(alpha = 0.22f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = primaryColor,
                        startAngle = -90f,
                        sweepAngle = (progressFraction * 360f).coerceIn(0f, 360f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    // Draggable thumb knob on the circular progress ring
                    val thumbAngleRad = Math.toRadians((progressFraction * 360.0) - 90.0)
                    val ringRadius = arcSize.width / 2f
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val thumbX = centerX + (ringRadius * kotlin.math.cos(thumbAngleRad)).toFloat()
                    val thumbY = centerY + (ringRadius * kotlin.math.sin(thumbAngleRad)).toFloat()
                    drawCircle(
                        color = primaryColor,
                        radius = if (isScrubbing) 6.5.dp.toPx() else 4.5.dp.toPx(),
                        center = Offset(thumbX, thumbY)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isScrubbing) 3.dp.toPx() else 2.dp.toPx(),
                        center = Offset(thumbX, thumbY)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(circleSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (activated && activePlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                this.player = activePlayer
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { view ->
                            if (view.player !== activePlayer) {
                                view.player = activePlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Translucent play badge when paused so user knows it can resume from current frame
                    if (!playing && !isScrubbing) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.50f),
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = strings.videoNoteLabel,
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    // Minimalist SVG-style 2x fast-forward pill while holding
                    if (isSpeed2x) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.72f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "2x",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Canvas(modifier = Modifier.size(width = 14.dp, height = 10.dp)) {
                                    val h = size.height
                                    val w = size.width
                                    val midY = h / 2f
                                    val triW = w * 0.44f
                                    val leftTri = Path().apply {
                                        moveTo(0f, h * 0.12f)
                                        lineTo(triW, midY)
                                        lineTo(0f, h * 0.88f)
                                        close()
                                    }
                                    val rightStart = w * 0.48f
                                    val rightTri = Path().apply {
                                        moveTo(rightStart, h * 0.12f)
                                        lineTo(rightStart + triW, midY)
                                        lineTo(rightStart, h * 0.88f)
                                        close()
                                    }
                                    drawPath(path = leftTri, color = Color.White)
                                    drawPath(
                                        path = leftTri,
                                        color = Color.White,
                                        style = Stroke(width = 1.1.dp.toPx(), join = StrokeJoin.Round)
                                    )
                                    drawPath(path = rightTri, color = Color.White)
                                    drawPath(
                                        path = rightTri,
                                        color = Color.White,
                                        style = Stroke(width = 1.1.dp.toPx(), join = StrokeJoin.Round)
                                    )
                                }
                            }
                        }
                    }
                    // Live seek time overlay while scrubbing the circular ring
                    if (isScrubbing) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Text(
                                text = "${MaxUiHelpers.formatDuration((currentPosMs / 1000L).toInt())} / ${MaxUiHelpers.formatDuration((durationMs / 1000L).toInt())}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                } else {
                    val thumb = videoNote.thumbnailPath?.takeIf { it.isNotBlank() }
                    val thumbModel: Any? = when {
                        thumb == null -> null
                        thumb.startsWith("http", ignoreCase = true) -> thumb
                        File(thumb).exists() -> File(thumb)
                        else -> null
                    }
                    if (thumbModel != null) {
                        Image(
                            painter = rememberAsyncImagePainter(model = thumbModel),
                            contentDescription = strings.videoNoteLabel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    FluxTelegramDownloadBadge(
                        downloadState = downloadState,
                        isBusy = resolving,
                        isReady = playableLocal != null || (onStartDownload == null && playableSource != null),
                        isPlaying = false,
                        badgeSize = 54.dp,
                        showStatusPill = true
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
            ) {
                val timeLabel = if (activated) {
                    val elapsedSec = (currentPosMs / 1000L).toInt().coerceAtLeast(0)
                    val totalSec = (durationMs / 1000L).toInt().coerceAtLeast(videoNote.durationSec)
                    "📹 ${MaxUiHelpers.formatDuration(elapsedSec)} / ${MaxUiHelpers.formatDuration(totalSec)}"
                } else {
                    "📹 ${MaxUiHelpers.formatDuration(videoNote.durationSec)}"
                }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (!transcription.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = primaryColor.copy(alpha = 0.16f),
                    modifier = Modifier
                        .clickable { transcriptExpanded = !transcriptExpanded }
                        .testTag("video_note_transcript_toggle_$messageId")
                ) {
                    Text(
                        text = if (transcriptExpanded) "Скрыть" else "А→",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else if (onRequestTranscription != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = primaryColor.copy(alpha = 0.16f),
                    modifier = Modifier
                        .clickable(enabled = !isTranscribing) {
                            transcriptExpanded = true
                            onRequestTranscription()
                        }
                        .testTag("video_note_transcribe_button_$messageId")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTranscribing) {
                            CircularProgressIndicator(
                                color = primaryColor,
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(12.dp)
                            )
                        } else {
                            Text(
                                text = "А→",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor
                            )
                        }
                    }
                }
            }
        }
        if (!transcription.isNullOrBlank() && transcriptExpanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Расшифровка",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryColor
                        )
                        Text(
                            text = "Скрыть",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { transcriptExpanded = false }
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = transcription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun InlineLoopingVideoBox(
    path: String,
    muted: Boolean,
    modifier: Modifier = Modifier,
    fillCrop: Boolean = true,
    isVisible: Boolean = true
) {
    val context = LocalContext.current
    val isUltraLite = com.example.ui.theme.LocalFluxVisualConfig.current.isUltraLite
    var userActivated by remember(path) { mutableStateOf(false) }
    if (isUltraLite && !userActivated) {
        Box(
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { userActivated = true },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Воспроизвести",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
        return
    }
    val player = remember(path) {
        runCatching {
            val uri = if (path.startsWith("http", ignoreCase = true) || path.startsWith("content://", ignoreCase = true)) {
                Uri.parse(path)
            } else {
                Uri.fromFile(File(path))
            }
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                repeatMode = Player.REPEAT_MODE_ALL
                volume = if (muted) 0f else 1f
                prepare()
                playWhenReady = isVisible
            }
        }.getOrNull()
    }
    if (player == null) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Воспроизвести",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
        return
    }
    LaunchedEffect(player, isVisible) {
        player.playWhenReady = isVisible
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = false
                resizeMode = if (fillCrop) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { pv ->
            pv.resizeMode = if (fillCrop) {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        },
        modifier = modifier
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FluxFullscreenVideoPlayerDialog(
    videoSource: String,
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onSaveVideo: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }

    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(true) }
    var zoomFill by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var videoAspectRatio by remember { mutableFloatStateOf(0f) }

    val player = remember(videoSource) {
        val uri = if (
            videoSource.startsWith("http://", ignoreCase = true) ||
            videoSource.startsWith("https://", ignoreCase = true) ||
            videoSource.startsWith("content://", ignoreCase = true)
        ) {
            Uri.parse(videoSource)
        } else {
            Uri.fromFile(File(videoSource))
        }
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ALL
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                val dur = player.duration
                if (dur > 0L) durationMs = dur
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val rotated = videoSize.unappliedRotationDegrees == 90 || videoSize.unappliedRotationDegrees == 270
                    val w = if (rotated) videoSize.height.toFloat() else videoSize.width.toFloat()
                    val h = if (rotated) videoSize.width.toFloat() else videoSize.height.toFloat()
                    val ratio = (w * videoSize.pixelWidthHeightRatio) / h
                    if (ratio.isFinite() && ratio > 0.15f && ratio < 6f) {
                        videoAspectRatio = ratio
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            if (!isSeeking) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (dur > 0L) durationMs = dur
            }
            kotlinx.coroutines.delay(200L)
        }
    }

    fun formatMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return "%d:%02d".format(mins, secs)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { showControls = !showControls },
            contentAlignment = Alignment.Center
        ) {
            val playerModifier = if (!zoomFill && videoAspectRatio > 0.15f) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(videoAspectRatio, matchHeightConstraintsFirst = videoAspectRatio < 1f)
            } else {
                Modifier.fillMaxSize()
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        setKeepContentOnPlayerReset(true)
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { pv ->
                    pv.resizeMode = if (zoomFill) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = playerModifier
            )

            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp)
                )
            }

            // Top bar
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.52f))
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("video_player_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                player.volume = if (isMuted) 0f else 1f
                            },
                            modifier = Modifier.testTag("video_player_mute")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Включить звук" else "Выключить звук",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                isLooping = !isLooping
                                player.repeatMode = if (isLooping) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                            },
                            modifier = Modifier.testTag("video_player_loop")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Повтор",
                                tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f)
                            )
                        }
                        if (onSaveVideo != null) {
                            IconButton(
                                onClick = onSaveVideo,
                                modifier = Modifier.testTag("video_player_save")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Сохранить видео",
                                    tint = Color.White
                                )
                            }
                        }
                        IconButton(
                            onClick = { zoomFill = !zoomFill },
                            modifier = Modifier.testTag("video_player_aspect")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = if (zoomFill) "Вписать" else "Заполнить",
                                tint = if (zoomFill) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                }
            }

            // Center transport controls (-10s, Play/Pause, +10s)
            AnimatedVisibility(
                visible = showControls && !isBuffering,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val next = (player.currentPosition - 10_000L).coerceAtLeast(0L)
                                player.seekTo(next)
                                positionMs = next
                            },
                            modifier = Modifier.testTag("video_player_rewind_10")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "-10 сек",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(68.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (player.isPlaying) {
                                    player.pause()
                                } else {
                                    if (player.playbackState == Player.STATE_ENDED) {
                                        player.seekTo(0L)
                                    }
                                    player.play()
                                }
                            },
                            modifier = Modifier.testTag("video_player_play_pause")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier.size(52.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val maxPos = durationMs.coerceAtLeast(player.currentPosition + 10_000L)
                                val next = (player.currentPosition + 10_000L).coerceAtMost(maxPos)
                                player.seekTo(next)
                                positionMs = next
                            },
                            modifier = Modifier.testTag("video_player_forward_10")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "+10 сек",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }

            // Bottom seek bar + speed selector pills
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            isSeeking = true
                            positionMs = (frac * safeDuration).toLong()
                        },
                        onValueChangeFinished = {
                            player.seekTo(positionMs)
                            isSeeking = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_player_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatMs(positionMs)} / ${formatMs(durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                        Text(
                            text = if (zoomFill) "Заполнение" else "По размеру",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }

                    // Playback speed chips (0.5x .. 2x)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(speeds) { spd ->
                            val selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f
                            val label = if (spd == 1.0f) "1x" else if (spd == 2.0f) "2x" else "${spd}x"
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clickable {
                                        playbackSpeed = spd
                                        player.setPlaybackSpeed(spd)
                                    }
                                    .testTag("video_player_speed_$label")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AudioTrackBubble(
    audio: MessageMediaUi.Audio,
    isPlaying: Boolean,
    strings: FluxStrings,
    onPlayClick: (String) -> Unit,
    onDownloadFile: (Int) -> Unit,
    onResolveUrl: (suspend () -> String?)? = null,
    downloadState: FileDownloadStateUi? = null,
    onStartDownload: ((onReady: (String) -> Unit) -> Unit)? = null,
    onCancelDownload: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var resolvedUrl by remember(audio.fileId, audio.remoteId) { mutableStateOf<String?>(null) }
    var resolving by remember(audio.fileId, audio.remoteId) { mutableStateOf(false) }
    val localReady = downloadState?.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ?: audio.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val playableSource = localReady
        ?: audio.remoteUrl?.takeIf { it.isNotBlank() }
        ?: resolvedUrl
    val isDownloading = downloadState?.isDownloading == true
    val dlStatusText = remember(downloadState) { formatTelegramDownloadStatus(downloadState) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isDownloading) {
                    onCancelDownload?.invoke()
                } else if (localReady != null) {
                    onPlayClick(localReady)
                } else if (onStartDownload != null) {
                    onStartDownload { localFile ->
                        resolvedUrl = localFile
                        onPlayClick(localFile)
                    }
                } else if (playableSource != null) {
                    onPlayClick(playableSource)
                } else if (onResolveUrl != null && !resolving) {
                    resolving = true
                    scope.launch {
                        val fetched = runCatching { onResolveUrl() }.getOrNull()
                        resolving = false
                        if (!fetched.isNullOrBlank()) {
                            resolvedUrl = fetched
                            onPlayClick(fetched)
                        } else {
                            onDownloadFile(audio.fileId)
                        }
                    }
                } else {
                    onDownloadFile(audio.fileId)
                }
            }
            .padding(vertical = 4.dp)
    ) {
        FluxTelegramDownloadBadge(
            downloadState = downloadState,
            isBusy = resolving,
            isReady = localReady != null || (onStartDownload == null && playableSource != null),
            isPlaying = isPlaying,
            badgeSize = 42.dp,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            showStatusPill = false
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = audio.title.ifBlank { strings.audioLabel },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = dlStatusText ?: buildString {
                    if (audio.performer.isNotBlank()) append("${audio.performer} • ")
                    append(MaxUiHelpers.formatDuration(audio.durationSec))
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isDownloading) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlobalAudioMiniPlayerBar(
    playingAudio: PlayingAudioUi,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playingAudio.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (playingAudio.performer.isNotBlank()) {
                    Text(
                        text = playingAudio.performer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (playingAudio.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause"
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Stop")
            }
        }
    }
}

@Composable
fun VoiceMessageBubble(
    messageId: Long,
    media: MessageMediaUi.VoiceNote,
    isActive: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Int,
    durationMs: Int,
    playbackSpeed: Float,
    bubbleTextColor: Color,
    strings: FluxStrings,
    onTogglePlayPause: (String) -> Unit,
    onSeekFraction: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onResolveUrl: suspend () -> String?,
    onDownloadFallback: (Int) -> Unit,
    transcription: String? = null,
    isTranscribing: Boolean = false,
    onRequestTranscription: (() -> Unit)? = null,
    downloadState: FileDownloadStateUi? = null,
    onStartDownload: ((onReady: (String) -> Unit) -> Unit)? = null,
    onCancelDownload: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var resolvedVoiceUrl by remember(messageId, media.remoteId) { mutableStateOf<String?>(null) }
    var resolvingVoice by remember(messageId, media.remoteId) { mutableStateOf(false) }
    val localReady = downloadState?.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
        ?: media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
    val voiceSource = localReady
        ?: media.remoteUrl?.takeIf { it.isNotBlank() }
        ?: resolvedVoiceUrl
    val isDownloading = downloadState?.isDownloading == true
    val dlStatusText = remember(downloadState) { formatTelegramDownloadStatus(downloadState) }

    val effectiveDurationMs = when {
        isActive && durationMs > 0 -> durationMs
        media.durationSec > 0 -> media.durationSec * 1000
        else -> 0
    }
    var dragFraction by remember(messageId) { mutableStateOf<Float?>(null) }
    val currentFraction = when {
        dragFraction != null -> dragFraction!!
        isActive && effectiveDurationMs > 0 -> (positionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    // Deterministic Telegram-like waveform bars per voice message
    val bars = remember(messageId) {
        val count = 30
        var seed = (messageId xor (messageId ushr 17)).let { if (it == 0L) 1337L else it }
        FloatArray(count) { idx ->
            seed = seed * 6364136223846793005L + 1442695040888963407L
            val r = (((seed ushr 24) and 0xFF).toFloat() / 255f)
            val envelope = kotlin.math.sin((idx + 1).toDouble() / (count + 1).toDouble() * Math.PI).toFloat()
            (0.22f + (r * 0.65f + envelope * 0.25f)).coerceIn(0.20f, 1.0f)
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val unplayedColor = bubbleTextColor.copy(alpha = 0.28f)
    val playedSec = ((currentFraction * effectiveDurationMs) / 1000f).toInt().coerceAtLeast(0)
    val totalSec = (effectiveDurationMs / 1000).coerceAtLeast(media.durationSec)

    val triggerPlayOrResolve: () -> Unit = {
        if (isDownloading) {
            onCancelDownload?.invoke()
        } else if (localReady != null) {
            onTogglePlayPause(localReady)
        } else if (onStartDownload != null) {
            onStartDownload { localFile ->
                resolvedVoiceUrl = localFile
                onTogglePlayPause(localFile)
            }
        } else if (voiceSource != null) {
            onTogglePlayPause(voiceSource)
        } else if (!resolvingVoice) {
            resolvingVoice = true
            scope.launch {
                val fetched = runCatching { onResolveUrl() }.getOrNull()
                resolvingVoice = false
                if (!fetched.isNullOrBlank()) {
                    resolvedVoiceUrl = fetched
                    onTogglePlayPause(fetched)
                } else {
                    onDownloadFallback(media.fileId)
                }
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 2.dp)
    ) {
        FluxTelegramDownloadBadge(
            downloadState = downloadState,
            isBusy = resolvingVoice || (isActive && isBuffering),
            isReady = localReady != null || (onStartDownload == null && voiceSource != null),
            isPlaying = isActive && isPlaying,
            badgeSize = 42.dp,
            containerColor = primaryColor,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            showStatusPill = false,
            onClick = triggerPlayOrResolve
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(messageId, isActive, voiceSource) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            if (isActive) {
                                onSeekFraction(frac)
                            } else {
                                triggerPlayOrResolve()
                            }
                        }
                    }
                    .pointerInput(messageId, isActive) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (isActive) {
                                    dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                if (isActive) {
                                    change.consume()
                                    dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = {
                                val target = dragFraction
                                dragFraction = null
                                if (isActive && target != null) {
                                    onSeekFraction(target)
                                }
                            },
                            onDragCancel = {
                                dragFraction = null
                            }
                        )
                    }
            ) {
                val barCount = bars.size
                val slotW = size.width / barCount
                val barW = (slotW * 0.56f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
                val maxH = size.height * 0.88f
                val corner = CornerRadius(barW / 2f, barW / 2f)
                val progressX = currentFraction * size.width

                for (i in 0 until barCount) {
                    val h = (bars[i] * maxH).coerceAtLeast(4.dp.toPx())
                    val x = i * slotW + (slotW - barW) / 2f
                    val y = (size.height - h) / 2f
                    val barColor = if (x + barW * 0.5f <= progressX) primaryColor else unplayedColor
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, y),
                        size = Size(barW, h),
                        cornerRadius = corner
                    )
                }

                if (isActive || dragFraction != null) {
                    val thumbRadius = if (dragFraction != null) 5.5.dp.toPx() else 4.dp.toPx()
                    val clampedX = progressX.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius))
                    drawCircle(
                        color = primaryColor,
                        radius = thumbRadius,
                        center = Offset(clampedX, size.height / 2f)
                    )
                }
            }

            var transcriptExpanded by remember(messageId) { mutableStateOf(true) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val timeLabel = when {
                    dlStatusText != null -> dlStatusText
                    isActive || dragFraction != null -> "${MaxUiHelpers.formatDuration(playedSec)} / ${MaxUiHelpers.formatDuration(totalSec)}"
                    else -> MaxUiHelpers.formatDuration(totalSec)
                }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (dlStatusText != null) primaryColor else bubbleTextColor.copy(alpha = 0.78f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!transcription.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = primaryColor.copy(alpha = 0.14f),
                            modifier = Modifier
                                .clickable { transcriptExpanded = !transcriptExpanded }
                                .testTag("voice_transcript_toggle_$messageId")
                        ) {
                            Text(
                                text = if (transcriptExpanded) "Скрыть" else "А→",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (onRequestTranscription != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = primaryColor.copy(alpha = 0.14f),
                            modifier = Modifier
                                .clickable(enabled = !isTranscribing) {
                                    transcriptExpanded = true
                                    onRequestTranscription()
                                }
                                .testTag("voice_transcribe_button_$messageId")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isTranscribing) {
                                    CircularProgressIndicator(
                                        color = primaryColor,
                                        strokeWidth = 1.6.dp,
                                        modifier = Modifier.size(12.dp)
                                    )
                                } else {
                                    Text(
                                        text = "А→",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = primaryColor
                                    )
                                }
                            }
                        }
                    }
                    if (isActive) {
                        val speedText = when {
                            playbackSpeed >= 1.9f -> "2x"
                            playbackSpeed >= 1.4f -> "1.5x"
                            else -> "1x"
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = primaryColor.copy(alpha = 0.16f),
                            modifier = Modifier.clickable(onClick = onCycleSpeed)
                        ) {
                            Text(
                                text = speedText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            if (!transcription.isNullOrBlank() && transcriptExpanded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bubbleTextColor.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Расшифровка",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryColor
                            )
                            Text(
                                text = "Скрыть",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { transcriptExpanded = false }
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = transcription,
                            style = MaterialTheme.typography.bodySmall,
                            color = bubbleTextColor.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentMessageBubble(
    media: MessageMediaUi.Document,
    downloadState: FileDownloadStateUi?,
    bubbleTextColor: Color,
    strings: FluxStrings,
    onClick: () -> Unit,
    isUploading: Boolean = false,
    uploadProgress: Float? = null
) {
    val uploadingNow = isUploading || uploadProgress != null
    val isDownloading = !uploadingNow && downloadState?.isDownloading == true
    val localReady = !uploadingNow && !isDownloading && (
        downloadState?.localPath?.takeIf { File(it).exists() } != null ||
            media.localPath?.takeIf { it.isNotBlank() && File(it).exists() } != null
        )
    val effectiveTotal = maxOf(downloadState?.totalBytes ?: 0L, media.sizeBytes)
    val downloaded = downloadState?.downloadedBytes ?: 0L
    val uploadClamped = (uploadProgress ?: 0.04f).coerceIn(0f, 1f)
    val rawProgress = when {
        uploadingNow -> uploadClamped
        effectiveTotal > 0L -> (downloaded.toFloat() / effectiveTotal.toFloat()).coerceIn(0f, 1f)
        else -> -1f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress.coerceAtLeast(0f),
        animationSpec = tween(durationMillis = 120),
        label = "doc_transfer_ring"
    )
    val primaryColor = MaterialTheme.colorScheme.primary

    val subtitleText = when {
        uploadingNow -> {
            val pct = (uploadClamped * 100f).toInt().coerceIn(0, 100)
            if (effectiveTotal > 0L) {
                val sentBytes = (effectiveTotal * uploadClamped).toLong()
                "Отправка $pct% • ${MaxUiHelpers.formatFileSize(sentBytes)} / ${MaxUiHelpers.formatFileSize(effectiveTotal)}"
            } else {
                "Отправка файла • $pct%"
            }
        }
        isDownloading && effectiveTotal > 0L -> {
            val pct = ((downloaded.toFloat() / effectiveTotal.toFloat()) * 100f).toInt().coerceIn(0, 100)
            "${MaxUiHelpers.formatFileSize(downloaded)} / ${MaxUiHelpers.formatFileSize(effectiveTotal)} • $pct%"
        }
        isDownloading -> "${MaxUiHelpers.formatFileSize(downloaded)} загружено…"
        !downloadState?.error.isNullOrBlank() -> "Ошибка загрузки • Повторить"
        localReady -> "${MaxUiHelpers.formatFileSize(effectiveTotal)} • Открыть"
        else -> "${MaxUiHelpers.formatFileSize(media.sizeBytes)} • Скачать"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !uploadingNow, onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (uploadingNow || isDownloading) {
                        Surface(
                            shape = CircleShape,
                            color = primaryColor.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxSize()
                        ) {}
                        if (rawProgress >= 0f) {
                            CircularProgressIndicator(
                                progress = { animatedProgress.coerceAtLeast(0.03f) },
                                color = primaryColor,
                                trackColor = primaryColor.copy(alpha = 0.22f),
                                strokeWidth = 3.dp,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.size(42.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                color = primaryColor,
                                trackColor = primaryColor.copy(alpha = 0.22f),
                                strokeWidth = 3.dp,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                        Icon(
                            imageVector = if (uploadingNow) Icons.Rounded.Upload else Icons.Rounded.Close,
                            contentDescription = if (uploadingNow) "Отправка" else strings.cancel,
                            tint = primaryColor,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = primaryColor,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (localReady) Icons.Rounded.Description else Icons.Rounded.Download,
                                    contentDescription = media.fileName.ifBlank { strings.documentLabel },
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = media.fileName.ifBlank { strings.documentLabel },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = bubbleTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uploadingNow || isDownloading) primaryColor else bubbleTextColor.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (uploadingNow) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress.coerceAtLeast(0.03f) },
                    color = primaryColor,
                    trackColor = primaryColor.copy(alpha = 0.20f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }
    }
}

@Composable
fun LocationBubble(
    location: MessageMediaUi.Location,
    strings: FluxStrings,
    onOpenInteractiveMap: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val nowSec = System.currentTimeMillis() / 1000L
    val isLiveActive = location.isLive && (location.liveExpiresAtSec == 0L || location.liveExpiresAtSec > nowSec)
    val remainingMin = if (location.liveExpiresAtSec > nowSec) {
        ((location.liveExpiresAtSec - nowSec) / 60L).coerceAtLeast(1L)
    } else {
        (location.livePeriodSec / 60).coerceAtLeast(0).toLong()
    }
    val liveGreen = Color(0xFF10B981)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isLiveActive) liveGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(
            1.dp,
            if (isLiveActive) liveGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (onOpenInteractiveMap != null) {
                    onOpenInteractiveMap()
                } else {
                    runCatching {
                        val uri = Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}")
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isLiveActive) liveGreen.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.LocationOn,
                        contentDescription = strings.locationLabel,
                        tint = if (isLiveActive) liveGreen else MaterialTheme.colorScheme.primary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isLiveActive) "Живая геопозиция" else strings.locationLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isLiveActive) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = liveGreen
                        ) {
                            Text(
                                text = if (remainingMin > 0L) "LIVE • $remainingMin мин" else "LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (location.address.isNotBlank()) {
                    Text(
                        text = location.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = String.format(java.util.Locale.US, "%.5f, %.5f • Открыть карту", location.latitude, location.longitude),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ContactBubble(
    contact: MessageMediaUi.Contact,
    strings: FluxStrings,
    onOpenUserChat: (Long) -> Unit
) {
    val fullName = listOf(contact.firstName, contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
    val canOpen = contact.userId > 0L
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.24f),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = canOpen) { onOpenUserChat(contact.userId) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FluxAvatar(
                title = fullName.ifBlank { strings.contactLabel },
                localPath = null,
                size = 44.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fullName.ifBlank { strings.contactLabel },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = contact.phoneNumber.ifBlank { "Новый контакт…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canOpen) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onOpenUserChat(contact.userId) },
                        modifier = Modifier.testTag("contact_bubble_add_${contact.userId}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = FluxIcons.PersonAdd,
                                contentDescription = "Добавить контакт",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onOpenUserChat(contact.userId) },
                        modifier = Modifier.testTag("contact_bubble_chat_${contact.userId}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = FluxIcons.ChatBubbleFilled,
                                contentDescription = "Написать",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InlineKeyboardMarkupView(
    rows: List<List<InlineButtonUi>>,
    onCallbackClick: (ByteArray) -> Unit,
    onUrlClick: (String) -> Unit,
    onWebAppClick: (InlineButtonUi) -> Unit,
    onCallbackButtonClick: ((InlineButtonUi) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var activeCallbackKey by remember(rows) { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        rows.forEachIndexed { rowIdx, row ->
            if (row.isEmpty()) return@forEachIndexed
            val isLastRow = rowIdx == rows.lastIndex
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEachIndexed { colIdx, btn ->
                    val isFirstCol = colIdx == 0
                    val isLastCol = colIdx == row.lastIndex
                    val btnShape = RoundedCornerShape(
                        topStart = 10.dp,
                        topEnd = 10.dp,
                        bottomStart = if (isLastRow && isFirstCol) 18.dp else 10.dp,
                        bottomEnd = if (isLastRow && isLastCol) 18.dp else 10.dp
                    )
                    val intentUpper = btn.intent.uppercase()
                    val containerColor = when (intentUpper) {
                        "POSITIVE" -> Color(0xFF1F9D61).copy(alpha = 0.22f)
                        "NEGATIVE" -> MaterialTheme.colorScheme.error.copy(alpha = 0.20f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
                    }
                    val borderColor = when (intentUpper) {
                        "POSITIVE" -> Color(0xFF34D399).copy(alpha = 0.44f)
                        "NEGATIVE" -> MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
                    }
                    val labelColor = when (intentUpper) {
                        "POSITIVE" -> Color(0xFF22C55E)
                        "NEGATIVE" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    }

                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()
                    val pressScale by animateFloatAsState(
                        targetValue = if (isPressed) 0.965f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessHigh
                        ),
                        label = "inlineBtnScale"
                    )
                    val btnKey = "${rowIdx}_${colIdx}_${btn.text}"
                    val isLoadingCallback = activeCallbackKey == btnKey

                    Surface(
                        shape = btnShape,
                        color = containerColor,
                        border = BorderStroke(0.75.dp, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 44.dp)
                            .graphicsLayer {
                                scaleX = pressScale
                                scaleY = pressScale
                            }
                            .clip(btnShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (btn.kind) {
                                        InlineButtonTypeKind.CALLBACK -> {
                                            activeCallbackKey = btnKey
                                            scope.launch {
                                                delay(850)
                                                if (activeCallbackKey == btnKey) activeCallbackKey = null
                                            }
                                            if (onCallbackButtonClick != null) {
                                                onCallbackButtonClick(btn)
                                            } else {
                                                onCallbackClick(btn.callbackData)
                                            }
                                        }
                                        InlineButtonTypeKind.URL -> {
                                            onUrlClick(btn.url)
                                        }
                                        InlineButtonTypeKind.WEB_APP -> {
                                            onWebAppClick(btn)
                                        }
                                    }
                                }
                            )
                            .testTag("inline_btn_${rowIdx}_${colIdx}")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isLoadingCallback) {
                                    CircularProgressIndicator(
                                        strokeWidth = 1.8.dp,
                                        color = labelColor.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else if (btn.kind == InlineButtonTypeKind.WEB_APP) {
                                    Icon(
                                        imageVector = Icons.Rounded.Widgets,
                                        contentDescription = null,
                                        tint = labelColor.copy(alpha = 0.88f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                AppleEmojiText(
                                    text = btn.text,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        textAlign = TextAlign.Center
                                    ),
                                    color = labelColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (btn.kind == InlineButtonTypeKind.URL) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = labelColor.copy(alpha = 0.56f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(11.dp)
                                )
                            } else if (btn.kind == InlineButtonTypeKind.WEB_APP) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.78f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sanitizeMiniAppUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    return when (scheme) {
        "https" -> if (!uri.host.isNullOrBlank()) trimmed else null
        "http" -> if (!uri.host.isNullOrBlank()) "https://" + trimmed.substring(7) else null
        else -> null
    }
}

private fun isMiniAppInternalAuthOrServiceUrl(url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    val lower = url.lowercase()
    return host.endsWith("digital-id.max.ru") ||
        host.endsWith("digitalid.max.ru") ||
        host.endsWith("id.max.ru") ||
        host.endsWith("oauth.max.ru") ||
        host.endsWith("auth.max.ru") ||
        host.endsWith("lk.max.ru") ||
        host.endsWith("gosuslugi.ru") ||
        host.endsWith("gu-st.ru") ||
        host.endsWith("esia.gosuslugi.ru") ||
        host.endsWith("vk.com") ||
        host.endsWith("vk.ru") ||
        host.endsWith("sberbank.ru") ||
        host.endsWith("sber.ru") ||
        host.endsWith("tbank.ru") ||
        host.endsWith("alfabank.ru") ||
        host.contains("esia") ||
        host.contains("sso.") ||
        lower.contains("webappdata=") ||
        lower.contains("/oauth") ||
        lower.contains("/auth") ||
        lower.contains("/login") ||
        lower.contains("/signin") ||
        lower.contains("/authorize") ||
        lower.contains("/callback") ||
        lower.contains("esia") ||
        lower.contains("gosuslugi") ||
        lower.contains("digital-id") ||
        lower.contains("digitalid") ||
        lower.contains("gosid") ||
        lower.contains("state=") ||
        lower.contains("redirect_uri=")
}

private tailrec fun Context.findMiniAppActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findMiniAppActivity()
    else -> null
}

private fun buildCleanFallbackMiniAppJs(bridgeConfigJson: String): String {
    val safeCfg = bridgeConfigJson.trim().takeIf { it.startsWith("{") && it.endsWith("}") } ?: "{}"
    val escapedCfg = org.json.JSONObject.quote(safeCfg)
    return """
(function() {
  try {
    if (window.WebApp) {
      return;
    }
    var cfg = {};
    try { cfg = JSON.parse($escapedCfg); } catch (e) { cfg = {}; }
    var listeners = {};
    var post = function(type, data) {
      try {
        if (window.WebViewHandler && typeof window.WebViewHandler.postEvent === 'function') {
          window.WebViewHandler.postEvent(String(type), typeof data === 'string' ? data : JSON.stringify(data || {}));
        }
      } catch (e) {}
    };
    if (!window.WebView) {
      window.WebView = {
        receiveEvent: function(ev, payload) {
          try {
            var parsed = typeof payload === 'string' ? JSON.parse(payload) : (payload || {});
            var arr = listeners[ev] || [];
            for (var i = 0; i < arr.length; i++) { try { arr[i](parsed); } catch (e) {} }
          } catch (e) {}
        },
        postEvent: function(ev, cb, data) {
          post(ev, data);
          if (typeof cb === 'function') { try { cb(); } catch (e) {} }
        }
      };
    }
    var backBtn = {
      isVisible: false,
      show: function() { this.isVisible = true; post('WebAppSetupBackButton', { is_visible: true }); },
      hide: function() { this.isVisible = false; post('WebAppSetupBackButton', { is_visible: false }); },
      onClick: function(cb) { listeners.backButtonClicked = listeners.backButtonClicked || []; listeners.backButtonClicked.push(cb); },
      offClick: function(cb) { listeners.backButtonClicked = (listeners.backButtonClicked || []).filter(function(f){ return f !== cb; }); }
    };
    var mainBtn = {
      text: 'Продолжить',
      isVisible: false,
      isActive: true,
      setText: function(t) { this.text = String(t || ''); this._sync(); return this; },
      show: function() { this.isVisible = true; this._sync(); return this; },
      hide: function() { this.isVisible = false; this._sync(); return this; },
      enable: function() { this.isActive = true; this._sync(); return this; },
      disable: function() { this.isActive = false; this._sync(); return this; },
      setParams: function(p) {
        if (p && p.text !== undefined) this.text = String(p.text);
        if (p && p.is_visible !== undefined) this.isVisible = !!p.is_visible;
        if (p && p.is_active !== undefined) this.isActive = !!p.is_active;
        this._sync();
        return this;
      },
      _sync: function() { post('WebAppSetupMainButton', { is_visible: this.isVisible, is_active: this.isActive, text: this.text }); },
      onClick: function(cb) { listeners.mainButtonClicked = listeners.mainButtonClicked || []; listeners.mainButtonClicked.push(cb); },
      offClick: function(cb) { listeners.mainButtonClicked = (listeners.mainButtonClicked || []).filter(function(f){ return f !== cb; }); }
    };
    var haptic = {
      impactOccurred: function(style) { post('WebAppHapticFeedback', { type: 'impact', impact_style: style || 'medium' }); },
      notificationOccurred: function(type) { post('WebAppHapticFeedback', { type: 'notification', notification_type: type || 'success' }); },
      selectionChanged: function() { post('WebAppHapticFeedback', { type: 'selection_change' }); }
    };
    var storage = {
      setItem: function(k, v, cb) { try { localStorage.setItem('max_wa_' + k, String(v)); if (cb) cb(null, true); } catch(e) { if (cb) cb(e); } },
      getItem: function(k, cb) { try { var v = localStorage.getItem('max_wa_' + k); if (cb) cb(null, v); return v; } catch(e) { if (cb) cb(e); return null; } },
      removeItem: function(k, cb) { try { localStorage.removeItem('max_wa_' + k); if (cb) cb(null, true); } catch(e) { if (cb) cb(e); } }
    };
    var initUnsafe = {
      user: cfg.user || undefined,
      chat: cfg.chat || undefined,
      auth_date: cfg.auth_date || Math.floor(Date.now() / 1000),
      start_param: cfg.start_param || ''
    };
    var canonicalInit = cfg.initDataRaw || cfg.initData || '';
    var api = {
      initData: canonicalInit,
      initDataRaw: canonicalInit,
      initDataUnsafe: initUnsafe,
      deviceId: cfg.device_id || cfg.deviceId || '',
      platform: cfg.platform || 'android',
      version: cfg.version || '26.37.1',
      colorScheme: cfg.colorScheme || 'light',
      themeParams: cfg.themeParams || {},
      isExpanded: true,
      viewportHeight: window.innerHeight,
      viewportStableHeight: window.innerHeight,
      BackButton: backBtn,
      MainButton: mainBtn,
      HapticFeedback: haptic,
      DeviceStorage: storage,
      SecureStorage: storage,
      CloudStorage: storage,
      BiometricManager: {
        isInited: false,
        isBiometricAvailable: false,
        biometricType: 'unknown',
        isAccessRequested: false,
        isAccessGranted: false,
        isBiometricTokenSaved: false,
        deviceId: cfg.device_id || cfg.deviceId || '',
        init: function(cb) { post('WebAppBiometryGetInfo', {}); if (cb) cb(); return this; }
      },
      ready: function() { post('WebAppReady', {}); },
      expand: function() { this.isExpanded = true; post('WebAppExpand', {}); },
      close: function() { post('WebAppClose', {}); },
      openLink: function(u) { post('WebAppOpenLink', { url: String(u || '') }); },
      openMaxLink: function(u) { post('WebAppOpenMaxLink', { url: String(u || '') }); },
      shareContent: function(d) { post('WebAppShare', d || {}); },
      sendData: function(d) { post('WebAppSendData', { data: String(d || '') }); },
      requestPhone: function(cb) {
        return new Promise(function(resolve) {
          var rid = 'ph_' + Date.now() + '_' + Math.floor(Math.random() * 10000);
          var handler = function(d) {
            if (d && d.req_id && d.req_id !== rid) return;
            listeners.phone_requested = (listeners.phone_requested || []).filter(function(f){ return f !== handler; });
            var ok = !!(d && d.status === 'sent');
            if (typeof cb === 'function') { try { cb(ok, d); } catch(e) {} }
            resolve(d || { status: 'cancelled' });
          };
          listeners.phone_requested = listeners.phone_requested || [];
          listeners.phone_requested.push(handler);
          post('WebAppRequestPhone', { req_id: rid });
        });
      },
      requestContact: function(cb) {
        return new Promise(function(resolve) {
          var rid = 'ct_' + Date.now() + '_' + Math.floor(Math.random() * 10000);
          var handler = function(d) {
            if (d && d.req_id && d.req_id !== rid) return;
            listeners.contact_requested = (listeners.contact_requested || []).filter(function(f){ return f !== handler; });
            var ok = !!(d && d.status === 'sent');
            if (typeof cb === 'function') { try { cb(ok, d); } catch(e) {} }
            resolve(d || { status: 'cancelled' });
          };
          listeners.contact_requested = listeners.contact_requested || [];
          listeners.contact_requested.push(handler);
          post('WebAppRequestContact', { req_id: rid });
        });
      },
      requestWriteAccess: function(cb) {
        return new Promise(function(resolve) {
          var rid = 'wa_' + Date.now() + '_' + Math.floor(Math.random() * 10000);
          var handler = function(d) {
            if (d && d.req_id && d.req_id !== rid) return;
            listeners.write_access_requested = (listeners.write_access_requested || []).filter(function(f){ return f !== handler; });
            var ok = !!(d && d.status === 'allowed');
            if (typeof cb === 'function') { try { cb(ok); } catch(e) {} }
            resolve(ok);
          };
          listeners.write_access_requested = listeners.write_access_requested || [];
          listeners.write_access_requested.push(handler);
          post('WebAppRequestWriteAccess', { req_id: rid });
        });
      },
      LocationManager: {
        isInited: false,
        isLocationAvailable: true,
        isAccessRequested: false,
        isAccessGranted: false,
        init: function(cb) {
          var self = this;
          var handler = function(d) {
            listeners.location_info_received = (listeners.location_info_received || []).filter(function(f){ return f !== handler; });
            self.isInited = true;
            if (d) {
              self.isLocationAvailable = d.available !== false;
              self.isAccessRequested = !!d.access_requested;
              self.isAccessGranted = !!d.access_granted;
            }
            if (typeof cb === 'function') { try { cb(); } catch(e) {} }
          };
          listeners.location_info_received = listeners.location_info_received || [];
          listeners.location_info_received.push(handler);
          post('WebAppLocationInit', {});
          return this;
        },
        getLocation: function(cb) {
          return new Promise(function(resolve) {
            var rid = 'loc_' + Date.now() + '_' + Math.floor(Math.random() * 10000);
            var handler = function(d) {
              if (d && d.req_id && d.req_id !== rid) return;
              listeners.location_received = (listeners.location_received || []).filter(function(f){ return f !== handler; });
              var res = (d && d.access_granted && typeof d.latitude === 'number') ? d : null;
              if (typeof cb === 'function') { try { cb(res); } catch(e) {} }
              resolve(res);
            };
            listeners.location_received = listeners.location_received || [];
            listeners.location_received.push(handler);
            post('WebAppRequestLocation', { req_id: rid });
          });
        },
        openSettings: function() { post('WebAppLocationOpenSettings', {}); }
      },
      onEvent: function(ev, cb) { listeners[ev] = listeners[ev] || []; listeners[ev].push(cb); },
      offEvent: function(ev, cb) { listeners[ev] = (listeners[ev] || []).filter(function(f){ return f !== cb; }); }
    };
    window.WebApp = api;
    if (!window.Telegram) {
      window.Telegram = { WebApp: api };
    }
  } catch (e) {}
})();
""".trimIndent()
}

private data class PendingMiniAppPhoneRequest(
    val eventName: String,
    val parsedData: org.json.JSONObject?,
    val isContactRequest: Boolean
)

private data class PendingMiniAppJsLocationRequest(
    val eventName: String,
    val parsedData: org.json.JSONObject?
)

private data class PendingMiniAppWriteAccessRequest(
    val parsedData: org.json.JSONObject?
)

private data class PendingMiniAppMediaBridgeRequest(
    val eventName: String,
    val parsedData: org.json.JSONObject?,
    val androidPermission: String,
    val resultEvent: String,
    val labelRu: String
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniAppWebViewDialog(
    title: String,
    url: String,
    strings: FluxStrings,
    bridgeConfigJson: String = "{}",
    onSendDataToBot: ((String) -> Unit)? = null,
    onOpenInAppLink: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val safeInitialUrl = remember(url) { sanitizeMiniAppUrl(url) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val miniAppPrefs = remember(context) {
        context.getSharedPreferences("flux_miniapp_storage", Context.MODE_PRIVATE)
    }
    val parsedBridgeConfig = remember(bridgeConfigJson) {
        runCatching { org.json.JSONObject(bridgeConfigJson) }.getOrNull()
    }
    var showUserQrDialog by remember { mutableStateOf(false) }
    val userQrInfo = remember(parsedBridgeConfig) {
        val uObj = parsedBridgeConfig?.optJSONObject("user")
        val uid = uObj?.optLong("id", 0L) ?: 0L
        val uname = uObj?.optString("username").orEmpty().trim().removePrefix("@")
        val phone = uObj?.optString("phone").orEmpty().trim()
        val label = when {
            uname.isNotBlank() -> "@$uname"
            phone.isNotBlank() -> phone
            uid > 0L -> "ID: $uid"
            else -> ""
        }
        val qrLink = when {
            uname.isNotBlank() -> "https://max.ru/$uname"
            uid > 0L -> "https://max.ru/u/$uid"
            else -> ""
        }
        if (qrLink.isNotBlank()) label to qrLink else null
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember(url) { mutableStateOf(safeInitialUrl.orEmpty()) }
    var pageTitle by remember(title) { mutableStateOf(title.ifBlank { strings.openMiniApp }) }
    var loadProgress by remember { mutableStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var jsBackButtonVisible by remember { mutableStateOf(false) }
    var mainButtonVisible by remember { mutableStateOf(false) }
    var mainButtonEnabled by remember { mutableStateOf(true) }
    var mainButtonText by remember { mutableStateOf("") }
    var pendingJsAlert by remember { mutableStateOf<Pair<String, JsResult>?>(null) }
    var pendingJsConfirm by remember { mutableStateOf<Pair<String, JsResult>?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingCameraCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFallbackMimes by remember { mutableStateOf<Array<String>?>(null) }
    var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var pendingWebPermissionAwaitingOs by remember { mutableStateOf<PermissionRequest?>(null) }
    var pendingGeoPrompt by remember { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    var pendingGeoAwaitingOs by remember { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    var pendingJsLocationPrompt by remember { mutableStateOf<PendingMiniAppJsLocationRequest?>(null) }
    var pendingJsLocationAwaitingOs by remember { mutableStateOf<PendingMiniAppJsLocationRequest?>(null) }
    var pendingPhoneRequest by remember { mutableStateOf<PendingMiniAppPhoneRequest?>(null) }
    var editableSharePhone by remember(bridgeConfigJson) {
        mutableStateOf(parsedBridgeConfig?.optJSONObject("user")?.optString("phone").orEmpty())
    }
    var pendingWriteAccessRequest by remember { mutableStateOf<PendingMiniAppWriteAccessRequest?>(null) }
    var pendingMediaBridgePrompt by remember { mutableStateOf<PendingMiniAppMediaBridgeRequest?>(null) }
    var pendingMediaBridgeAwaitingOs by remember { mutableStateOf<PendingMiniAppMediaBridgeRequest?>(null) }
    var mainFrameError by remember(url) { mutableStateOf<String?>(null) }
    val openedAtElapsedMs = remember(url) { SystemClock.elapsedRealtime() }
    var hasLoadedMainPage by remember(url) { mutableStateOf(false) }
    var hasUserInteracted by remember(url) { mutableStateOf(false) }

    fun hasRuntimePerm(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun echoBridgeRequestId(source: org.json.JSONObject?, target: org.json.JSONObject) {
        val reqId = source?.optString("req_id").orEmpty()
            .ifBlank { source?.optString("requestId").orEmpty() }
            .ifBlank { source?.optString("request_id").orEmpty() }
        if (reqId.isNotBlank()) {
            target.put("req_id", reqId)
            target.put("requestId", reqId)
            target.put("request_id", reqId)
        }
    }

    fun dispatchWebViewEvent(wv: WebView?, eventName: String, payload: org.json.JSONObject = org.json.JSONObject()) {
        if (wv == null) return
        val evQuoted = org.json.JSONObject.quote(eventName)
        val payloadJson = payload.toString()
        val msgEnvelope = org.json.JSONObject()
            .put("eventType", eventName)
            .put("eventData", payload)
            .toString()
        val msgQuoted = org.json.JSONObject.quote(msgEnvelope)
        val js = "(function(){try{" +
            "var d=$payloadJson;" +
            "var deliveredToWebView=false;" +
            "if(window.WebView&&typeof window.WebView.receiveEvent==='function'){window.WebView.receiveEvent($evQuoted,d);deliveredToWebView=true;}" +
            "if(window.WebApp&&typeof window.WebApp.receiveEvent==='function'&&window.WebApp!==window.WebView){window.WebApp.receiveEvent($evQuoted,d);}" +
            "try{window.dispatchEvent(new MessageEvent('message',{data:$msgQuoted,origin:window.location.origin||'*'}));}catch(_e){}" +
            "try{window.dispatchEvent(new CustomEvent($evQuoted,{detail:d}));}catch(_e2){}" +
            "}catch(e){}})();"
        wv.evaluateJavascript(js, null)
    }

    @SuppressLint("MissingPermission")
    fun readBestLastKnownLocation(): Location? {
        if (!hasRuntimePerm(Manifest.permission.ACCESS_FINE_LOCATION) &&
            !hasRuntimePerm(Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            return null
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || loc.time > best.time || (loc.accuracy > 0f && loc.accuracy < best.accuracy)) {
                best = loc
            }
        }
        return best
    }

    fun dispatchJsLocationResponse(req: PendingMiniAppJsLocationRequest, granted: Boolean) {
        val loc = if (granted) readBestLastKnownLocation() else null
        val out = org.json.JSONObject()
            .put("available", true)
            .put("isLocationAvailable", true)
            .put("access_requested", true)
            .put("isAccessRequested", true)
            .put("access_granted", granted)
            .put("isAccessGranted", granted)
            .put("status", if (granted) "granted" else "denied")
        if (loc != null) {
            out.put("latitude", loc.latitude)
                .put("longitude", loc.longitude)
                .put("altitude", if (loc.hasAltitude()) loc.altitude else 0.0)
                .put("accuracy", loc.accuracy.toDouble())
                .put("horizontal_accuracy", loc.accuracy.toDouble())
                .put("course", if (loc.hasBearing()) loc.bearing.toDouble() else 0.0)
                .put("speed", if (loc.hasSpeed()) loc.speed.toDouble() else 0.0)
        }
        echoBridgeRequestId(req.parsedData, out)
        dispatchWebViewEvent(webViewRef, "location_received", out)
        dispatchWebViewEvent(webViewRef, "location_data_received", out)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraCaptureUri
        pendingCameraCaptureUri = null
        pendingCameraFallbackMimes = null
        if (success && uri != null) {
            pendingFileCallback?.onReceiveValue(arrayOf(uri))
        } else {
            pendingFileCallback?.onReceiveValue(null)
        }
        pendingFileCallback = null
    }

    fun launchMiniAppCameraCapture(): Boolean {
        val tempFile = runCatching {
            File.createTempFile("miniapp_cam_", ".jpg", context.cacheDir)
        }.getOrNull() ?: return false
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
        }.getOrNull() ?: return false
        pendingCameraCaptureUri = uri
        return runCatching {
            cameraCaptureLauncher.launch(uri)
            true
        }.getOrElse {
            pendingCameraCaptureUri = null
            false
        }
    }

    val cameraCapturePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val fallbackMimes = pendingCameraFallbackMimes ?: arrayOf("image/*")
        if (granted && launchMiniAppCameraCapture()) {
            return@rememberLauncherForActivityResult
        }
        pendingCameraFallbackMimes = null
        val openedPicker = runCatching {
            filePickerLauncher.launch(fallbackMimes)
            true
        }.getOrDefault(false)
        if (!openedPicker) {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
        }
    }

    val webPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        pendingWebPermissionAwaitingOs?.let { req ->
            pendingWebPermissionAwaitingOs = null
            val approvedResources = req.resources.filter { res ->
                when (res) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> hasRuntimePerm(Manifest.permission.CAMERA)
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> hasRuntimePerm(Manifest.permission.RECORD_AUDIO)
                    else -> true
                }
            }
            runCatching {
                if (approvedResources.isNotEmpty()) {
                    req.grant(approvedResources.toTypedArray())
                } else {
                    req.deny()
                }
            }
        }
        pendingMediaBridgeAwaitingOs?.let { req ->
            pendingMediaBridgeAwaitingOs = null
            val granted = hasRuntimePerm(req.androidPermission)
            val out = org.json.JSONObject()
                .put("status", if (granted) "granted" else "denied")
                .put("granted", granted)
                .put("access_granted", granted)
            echoBridgeRequestId(req.parsedData, out)
            dispatchWebViewEvent(webViewRef, req.resultEvent, out)
        }
    }

    val geoPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val granted = hasRuntimePerm(Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasRuntimePerm(Manifest.permission.ACCESS_COARSE_LOCATION)
        pendingGeoAwaitingOs?.let { (origin, cb) ->
            pendingGeoAwaitingOs = null
            runCatching { cb.invoke(origin, granted, false) }
        }
        pendingJsLocationAwaitingOs?.let { jsReq ->
            pendingJsLocationAwaitingOs = null
            dispatchJsLocationResponse(jsReq, granted)
        }
    }

    val handleBackNavigation: () -> Unit = {
        val wv = webViewRef
        when {
            jsBackButtonVisible && wv != null -> {
                dispatchWebViewEvent(wv, "back_button_pressed")
                dispatchWebViewEvent(wv, "backButtonClicked")
            }
            wv != null && wv.canGoBack() -> {
                wv.goBack()
            }
            else -> onDismiss()
        }
    }

    val wasSecureBeforeMiniApp = remember(context) {
        val flags = context.findMiniAppActivity()?.window?.attributes?.flags ?: 0
        (flags and android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                val win = context.findMiniAppActivity()?.window
                if (win != null) {
                    if (!wasSecureBeforeMiniApp) {
                        win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    val lp = win.attributes
                    if (lp.screenBrightness >= 0f) {
                        lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        win.attributes = lp
                    }
                }
            }
            pendingWebPermissionRequest?.let { runCatching { it.deny() } }
            pendingWebPermissionRequest = null
            pendingWebPermissionAwaitingOs?.let { runCatching { it.deny() } }
            pendingWebPermissionAwaitingOs = null
            pendingGeoPrompt?.let { (origin, cb) -> runCatching { cb.invoke(origin, false, false) } }
            pendingGeoPrompt = null
            pendingGeoAwaitingOs?.let { (origin, cb) -> runCatching { cb.invoke(origin, false, false) } }
            pendingGeoAwaitingOs = null
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("WebViewHandler")
                removeJavascriptInterface("WebViewProxy")
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false)
    ) {
        BackHandler(onBack = handleBackNavigation)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .statusBarsPadding()
                .padding(top = 12.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Telegram-style compact grabber + translucent Mini App header
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = handleBackNavigation,
                                modifier = Modifier.testTag("miniapp_back_button")
                            ) {
                                Icon(
                                    imageVector = if (canGoBack || jsBackButtonVisible) FluxIcons.Back else FluxIcons.Close,
                                    contentDescription = if (canGoBack || jsBackButtonVisible) "Назад" else strings.close,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            ) {
                                Text(
                                    text = pageTitle.ifBlank { strings.openMiniApp },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val hostLabel = remember(currentUrl) {
                                    runCatching { Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("")
                                }
                                if (hostLabel.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = hostLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (userQrInfo != null && (title.contains("Цифровой", ignoreCase = true) || isMiniAppInternalAuthOrServiceUrl(safeInitialUrl.orEmpty()))) {
                                IconButton(
                                    onClick = { showUserQrDialog = true },
                                    modifier = Modifier.testTag("miniapp_qr_button")
                                ) {
                                    Icon(
                                        imageVector = FluxIcons.QrCode,
                                        contentDescription = "Мой QR-код",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    mainFrameError = null
                                    webViewRef?.reload()
                                },
                                modifier = Modifier.testTag("miniapp_reload_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Обновить",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            val browserUrl = sanitizeMiniAppUrl(currentUrl) ?: safeInitialUrl
                            if (browserUrl != null) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(browserUrl)))
                                        }
                                    },
                                    modifier = Modifier.testTag("miniapp_open_browser_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInBrowser,
                                        contentDescription = "Открыть в браузере",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("miniapp_close_button")
                            ) {
                                Icon(
                                    imageVector = FluxIcons.Close,
                                    contentDescription = strings.close,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                        )
                    }

                    if (loadProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { loadProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent
                        )
                    }

                if (safeInitialUrl == null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Небезопасный или некорректный адрес мини-приложения",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Встроенный WebApp поддерживает только защищённые HTTPS-приложения.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onDismiss) {
                                Text(strings.close)
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setOnTouchListener { _, _ ->
                                    hasUserInteracted = true
                                    false
                                }
                                val parsedConfig = runCatching { org.json.JSONObject(bridgeConfigJson) }.getOrNull()
                                val spoofedMaxVer = parsedConfig?.optString("version").orEmpty().ifBlank { "26.37.1" }
                                val sessionDeviceId = parsedConfig?.optString("device_id").orEmpty()
                                    .ifBlank { parsedConfig?.optString("deviceId").orEmpty() }
                                val maxSpoofHeaders = mapOf("X-Requested-With" to "ru.oneme.app")
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    setGeolocationEnabled(true)
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    @Suppress("DEPRECATION")
                                    allowFileAccessFromFileURLs = false
                                    @Suppress("DEPRECATION")
                                    allowUniversalAccessFromFileURLs = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    javaScriptCanOpenWindowsAutomatically = true
                                    setSupportMultipleWindows(true)
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    mediaPlaybackRequiresUserGesture = false
                                    runCatching {
                                        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                            // Suppress Chromium's automatic X-Requested-With: ru.flux.app on all subresources/XHR/fetch
                                            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
                                        }
                                    }
                                    runCatching {
                                        val cleanUa = userAgentString.orEmpty()
                                            .replace("; wv", "")
                                            .replace("wv)", ")")
                                            .trim()
                                        userAgentString = buildString {
                                            append(cleanUa)
                                            if (!cleanUa.contains("OneMe/", ignoreCase = true)) {
                                                append(" OneMe/").append(spoofedMaxVer)
                                            }
                                            if (!cleanUa.contains("Max/", ignoreCase = true)) {
                                                append(" Max/").append(spoofedMaxVer)
                                            }
                                        }
                                    }
                                }
                                runCatching {
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                }

                                val wvInstance = this
                                val themeParamsObj = parsedConfig?.optJSONObject("themeParams") ?: org.json.JSONObject()

                                fun storageOriginKey(): String {
                                    val host = runCatching { Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("")
                                    return host.ifBlank { "default" }
                                }

                                fun echoRequestId(source: org.json.JSONObject?, target: org.json.JSONObject) {
                                    val reqId = source?.optString("req_id").orEmpty()
                                        .ifBlank { source?.optString("requestId").orEmpty() }
                                        .ifBlank { source?.optString("request_id").orEmpty() }
                                    if (reqId.isNotBlank()) {
                                        target.put("req_id", reqId)
                                        target.put("requestId", reqId)
                                        target.put("request_id", reqId)
                                    }
                                }

                                fun queryBiometryStatus(): Triple<Boolean, Boolean, String> {
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Triple(false, false, "unknown")
                                    val bm = context.getSystemService(BiometricManager::class.java) ?: return Triple(false, false, "unknown")
                                    val bioSuccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        bm.canAuthenticate(
                                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                                BiometricManager.Authenticators.BIOMETRIC_WEAK
                                        ) == BiometricManager.BIOMETRIC_SUCCESS
                                    } else {
                                        @Suppress("DEPRECATION")
                                        bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
                                    }
                                    val deviceCredSuccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        bm.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
                                    } else {
                                        false
                                    }
                                    val available = bioSuccess || deviceCredSuccess
                                    val type = when {
                                        bioSuccess && context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT) -> "finger"
                                        bioSuccess -> "face"
                                        deviceCredSuccess -> "unknown"
                                        else -> "unknown"
                                    }
                                    return Triple(available, bioSuccess, type)
                                }

                                fun buildBiometryInfoPayload(): org.json.JSONObject {
                                    val origin = storageOriginKey()
                                    val (avail, _, bioType) = queryBiometryStatus()
                                    val requested = miniAppPrefs.getBoolean("bio_req_$origin", false)
                                    val granted = miniAppPrefs.getBoolean("bio_grant_$origin", avail)
                                    val tokenSaved = !miniAppPrefs.getString("bio_tok_$origin", null).isNullOrEmpty()
                                    return org.json.JSONObject()
                                        .put("isInited", true)
                                        .put("available", avail)
                                        .put("isBiometricAvailable", avail)
                                        .put("biometric_type", bioType)
                                        .put("biometricType", bioType)
                                        .put("type", bioType)
                                        .put("access_requested", requested)
                                        .put("isAccessRequested", requested)
                                        .put("access_granted", avail && granted)
                                        .put("isAccessGranted", avail && granted)
                                        .put("token_saved", tokenSaved)
                                        .put("isBiometricTokenSaved", tokenSaved)
                                        .put("device_id", sessionDeviceId)
                                        .put("deviceId", sessionDeviceId)
                                }

                                val nativeBridge = object {

                                    @JavascriptInterface
                                    fun postEvent(eventType: String?, eventData: String?) {
                                        val ev = eventType?.trim().orEmpty()
                                        val dataStr = eventData.orEmpty()
                                        mainHandler.post {
                                            val parsed = runCatching {
                                                if (dataStr.isNotBlank()) org.json.JSONObject(dataStr) else null
                                            }.getOrNull()
                                            when (ev) {
                                                "WebAppReady", "web_app_ready" -> {
                                                    dispatchWebViewEvent(
                                                        wvInstance,
                                                        "theme_changed",
                                                        org.json.JSONObject().put("theme_params", themeParamsObj)
                                                    )
                                                    val hDp = (wvInstance.height / context.resources.displayMetrics.density)
                                                        .toInt().coerceAtLeast(320)
                                                    dispatchWebViewEvent(
                                                        wvInstance,
                                                        "viewport_changed",
                                                        org.json.JSONObject()
                                                            .put("height", hDp)
                                                            .put("is_expanded", true)
                                                            .put("is_state_stable", true)
                                                    )
                                                }
                                                "WebAppRequestTheme", "web_app_request_theme" -> {
                                                    val out = org.json.JSONObject().put("theme_params", themeParamsObj)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "theme_changed", out)
                                                }
                                                "WebAppRequestViewport", "web_app_request_viewport", "WebAppExpand", "web_app_expand" -> {
                                                    val hDp = (wvInstance.height / context.resources.displayMetrics.density)
                                                        .toInt().coerceAtLeast(320)
                                                    val out = org.json.JSONObject()
                                                        .put("height", hDp)
                                                        .put("is_expanded", true)
                                                        .put("is_state_stable", true)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "viewport_changed", out)
                                                }
                                                "WebAppRequestSafeArea", "web_app_request_safe_area" -> {
                                                    val out = org.json.JSONObject()
                                                        .put("top", 0).put("bottom", 0).put("left", 0).put("right", 0)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "safe_area_changed", out)
                                                }
                                                "WebAppRequestContentSafeArea", "web_app_request_content_safe_area" -> {
                                                    val out = org.json.JSONObject()
                                                        .put("top", 0).put("bottom", 0).put("left", 0).put("right", 0)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "content_safe_area_changed", out)
                                                }
                                                "WebAppClose", "web_app_close" -> {
                                                    // Prevent premature auto-close during Digital ID / Gosuslugi ESIA OAuth flows
                                                    val elapsed = SystemClock.elapsedRealtime() - openedAtElapsedMs
                                                    val isDigitalIdOrAuthFlow = isMiniAppInternalAuthOrServiceUrl(safeInitialUrl) ||
                                                        isMiniAppInternalAuthOrServiceUrl(currentUrl) ||
                                                        title.contains("Цифровой", ignoreCase = true) ||
                                                        title.contains("Госуслуг", ignoreCase = true)
                                                    if (isDigitalIdOrAuthFlow) {
                                                        // During Gosuslugi/ESIA OAuth inside Digital ID, the page or OAuth bridge
                                                        // often fires WebAppClose right after opening ESIA or returning from login.
                                                        // Never dismiss the Digital ID window automatically; step back if on a popup.
                                                        if (wvInstance.canGoBack() && (currentUrl.contains("esia", ignoreCase = true) || currentUrl.contains("gosuslugi", ignoreCase = true))) {
                                                            wvInstance.goBack()
                                                        }
                                                    } else if (hasLoadedMainPage && hasUserInteracted && elapsed > 1_200L) {
                                                        onDismiss()
                                                    }
                                                }
                                                "WebAppSetupBackButton", "web_app_setup_back_button" -> {
                                                    jsBackButtonVisible = parsed?.optBoolean("is_visible", false)
                                                        ?: (dataStr.contains("\"is_visible\":true") || dataStr.contains("\"is_visible\": true"))
                                                }
                                                "WebAppSetupMainButton", "web_app_setup_main_button" -> {
                                                    if (parsed != null) {
                                                        mainButtonVisible = parsed.optBoolean("is_visible", mainButtonVisible)
                                                        mainButtonEnabled = parsed.optBoolean("is_active", true)
                                                        val txt = parsed.optString("text", "")
                                                        if (txt.isNotBlank()) mainButtonText = txt
                                                    }
                                                }
                                                "WebAppSetupClosingBehavior", "web_app_setup_closing_behavior" -> {
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "closing_behavior_changed", out)
                                                }
                                                "WebAppSetupScreenCaptureBehavior", "web_app_setup_screen_capture_behavior" -> {
                                                    val disableCapture = parsed?.optBoolean("is_screen_capture_enabled", true) == false ||
                                                        parsed?.optBoolean("isScreenCaptureEnabled", true) == false
                                                    runCatching {
                                                        val act = context.findMiniAppActivity()
                                                        if (disableCapture) {
                                                            act?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                                                        } else {
                                                            act?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                                                        }
                                                    }
                                                    val out = org.json.JSONObject()
                                                        .put("status", "ok")
                                                        .put("is_screen_capture_enabled", !disableCapture)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "screen_capture_behavior_changed", out)
                                                }
                                                "WebAppSetScreenBrightness", "web_app_set_screen_brightness" -> {
                                                    val level = parsed?.optDouble("level", -1.0)?.toFloat()
                                                        ?: parsed?.optDouble("brightness", -1.0)?.toFloat()
                                                        ?: -1f
                                                    runCatching {
                                                        val win = context.findMiniAppActivity()?.window
                                                        if (win != null) {
                                                            val lp = win.attributes
                                                            lp.screenBrightness = if (level in 0f..1f) level else android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                                                            win.attributes = lp
                                                        }
                                                    }
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "screen_brightness_changed", out)
                                                }
                                                "WebAppNfcIsAvailable", "web_app_nfc_is_available" -> {
                                                    val nfcAdapter = runCatching {
                                                        android.nfc.NfcAdapter.getDefaultAdapter(context)
                                                    }.getOrNull()
                                                    val avail = nfcAdapter != null
                                                    val enabled = nfcAdapter?.isEnabled == true
                                                    val out = org.json.JSONObject()
                                                        .put("available", avail)
                                                        .put("isAvailable", avail)
                                                        .put("enabled", enabled)
                                                        .put("isEnabled", enabled)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "nfc_availability_received", out)
                                                }
                                                "WebAppNfcStartScan", "web_app_nfc_start_scan" -> {
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "nfc_scan_started", out)
                                                }
                                                "WebAppNfcStopScan", "web_app_nfc_stop_scan" -> {
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "nfc_scan_stopped", out)
                                                }
                                                "WebAppDeviceStorageSaveKey", "web_app_device_storage_save_key",
                                                "WebAppSecureStorageSaveKey", "web_app_secure_storage_save_key" -> {
                                                    val key = parsed?.optString("key").orEmpty()
                                                    val value = if (parsed == null || parsed.isNull("value")) null else parsed.optString("value")
                                                    val prefix = if (ev.lowercase().contains("secure")) "sec_" else "dev_"
                                                    if (key.isNotBlank()) {
                                                        val editor = miniAppPrefs.edit()
                                                        val fullKey = "${prefix}${storageOriginKey()}_$key"
                                                        if (value == null) editor.remove(fullKey) else editor.putString(fullKey, value)
                                                        editor.apply()
                                                    }
                                                    val out = org.json.JSONObject().put("status", "ok").put("key", key)
                                                    echoRequestId(parsed, out)
                                                    val respEvent = if (ev.lowercase().contains("secure")) {
                                                        "secure_storage_key_saved"
                                                    } else {
                                                        "device_storage_key_saved"
                                                    }
                                                    dispatchWebViewEvent(wvInstance, respEvent, out)
                                                }
                                                "WebAppDeviceStorageGetKey", "web_app_device_storage_get_key",
                                                "WebAppSecureStorageGetKey", "web_app_secure_storage_get_key" -> {
                                                    val key = parsed?.optString("key").orEmpty()
                                                    val prefix = if (ev.lowercase().contains("secure")) "sec_" else "dev_"
                                                    val fullKey = "${prefix}${storageOriginKey()}_$key"
                                                    val stored = if (key.isNotBlank()) miniAppPrefs.getString(fullKey, null) else null
                                                    val out = org.json.JSONObject()
                                                        .put("key", key)
                                                        .put("value", stored ?: org.json.JSONObject.NULL)
                                                    echoRequestId(parsed, out)
                                                    val respEvent = if (ev.lowercase().contains("secure")) {
                                                        "secure_storage_key_received"
                                                    } else {
                                                        "device_storage_key_received"
                                                    }
                                                    dispatchWebViewEvent(wvInstance, respEvent, out)
                                                }
                                                "WebAppDeviceStorageRemoveKey", "web_app_device_storage_remove_key",
                                                "WebAppSecureStorageRemoveKey", "web_app_secure_storage_remove_key" -> {
                                                    val key = parsed?.optString("key").orEmpty()
                                                    val prefix = if (ev.lowercase().contains("secure")) "sec_" else "dev_"
                                                    if (key.isNotBlank()) {
                                                        miniAppPrefs.edit().remove("${prefix}${storageOriginKey()}_$key").apply()
                                                    }
                                                    val out = org.json.JSONObject().put("status", "ok").put("key", key)
                                                    echoRequestId(parsed, out)
                                                    val respEvent = if (ev.lowercase().contains("secure")) {
                                                        "secure_storage_key_removed"
                                                    } else {
                                                        "device_storage_key_removed"
                                                    }
                                                    dispatchWebViewEvent(wvInstance, respEvent, out)
                                                }
                                                "WebAppDeviceStorageGetKeys", "web_app_device_storage_get_keys",
                                                "WebAppSecureStorageGetKeys", "web_app_secure_storage_get_keys" -> {
                                                    val prefix = (if (ev.lowercase().contains("secure")) "sec_" else "dev_") + "${storageOriginKey()}_"
                                                    val keysArr = org.json.JSONArray()
                                                    miniAppPrefs.all.keys
                                                        .filter { it.startsWith(prefix) }
                                                        .forEach { keysArr.put(it.removePrefix(prefix)) }
                                                    val out = org.json.JSONObject().put("keys", keysArr)
                                                    echoRequestId(parsed, out)
                                                    val respEvent = if (ev.lowercase().contains("secure")) {
                                                        "secure_storage_keys_received"
                                                    } else {
                                                        "device_storage_keys_received"
                                                    }
                                                    dispatchWebViewEvent(wvInstance, respEvent, out)
                                                }
                                                "WebAppDeviceStorageClear", "web_app_device_storage_clear",
                                                "WebAppSecureStorageClear", "web_app_secure_storage_clear" -> {
                                                    val prefix = (if (ev.lowercase().contains("secure")) "sec_" else "dev_") + "${storageOriginKey()}_"
                                                    val editor = miniAppPrefs.edit()
                                                    miniAppPrefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
                                                    editor.apply()
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    val respEvent = if (ev.lowercase().contains("secure")) {
                                                        "secure_storage_cleared"
                                                    } else {
                                                        "device_storage_cleared"
                                                    }
                                                    dispatchWebViewEvent(wvInstance, respEvent, out)
                                                }
                                                "WebAppGetViewportSize", "web_app_get_viewport_size", "get_viewport_size" -> {
                                                    val dm = context.resources.displayMetrics
                                                    val hDp = (wvInstance.height / dm.density).toInt().coerceAtLeast(320)
                                                    val wDp = (wvInstance.width / dm.density).toInt().coerceAtLeast(320)
                                                    val out = org.json.JSONObject()
                                                        .put("height", hDp)
                                                        .put("width", wDp)
                                                        .put("is_expanded", true)
                                                        .put("is_state_stable", true)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "viewport_changed", out)
                                                }
                                                "WebAppGetAppInfo", "web_app_get_app_info" -> {
                                                    val out = org.json.JSONObject()
                                                        .put("platform", "android")
                                                        .put("version", spoofedMaxVer)
                                                        .put("app_version", spoofedMaxVer)
                                                        .put("package", "ru.oneme.app")
                                                        .put("device_id", sessionDeviceId)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "app_info_received", out)
                                                }
                                                "WebAppBiometryInit", "web_app_biometry_init",
                                                "WebAppBiometryGetInfo", "web_app_biometry_get_info" -> {
                                                    val out = buildBiometryInfoPayload()
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "biometry_info_received", out)
                                                }
                                                "WebAppBiometryRequestAccess", "web_app_biometry_request_access" -> {
                                                    val origin = storageOriginKey()
                                                    val (avail, _, _) = queryBiometryStatus()
                                                    miniAppPrefs.edit()
                                                        .putBoolean("bio_req_$origin", true)
                                                        .putBoolean("bio_grant_$origin", avail)
                                                        .apply()
                                                    val out = buildBiometryInfoPayload()
                                                        .put("status", if (avail) "authorized" else "failed")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "biometry_info_received", out)
                                                }
                                                "WebAppBiometryRequestAuth", "web_app_biometry_request_auth" -> {
                                                    val origin = storageOriginKey()
                                                    val (avail, bioOnlyAvail, _) = queryBiometryStatus()
                                                    val savedToken = miniAppPrefs.getString("bio_tok_$origin", "").orEmpty()
                                                    val promptHostCtx: Context = context.findMiniAppActivity() ?: context
                                                    if (avail && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                                        val reason = parsed?.optString("reason").orEmpty()
                                                            .ifBlank { "Подтвердите личность для Цифрового ID" }
                                                        var settled = false
                                                        fun finishAuth(authorized: Boolean) {
                                                            if (settled) return
                                                            settled = true
                                                            val resOut = org.json.JSONObject()
                                                                .put("status", if (authorized) "authorized" else "failed")
                                                                .put("isAuthorized", authorized)
                                                                .put("token", if (authorized) savedToken else "")
                                                                .put("device_id", sessionDeviceId)
                                                                .put("deviceId", sessionDeviceId)
                                                            echoRequestId(parsed, resOut)
                                                            dispatchWebViewEvent(wvInstance, "biometry_auth_requested", resOut)
                                                        }
                                                        runCatching {
                                                            val cancelSignal = CancellationSignal()
                                                            val builder = BiometricPrompt.Builder(promptHostCtx)
                                                                .setTitle("Подтверждение")
                                                                .setSubtitle(reason)
                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                                if (bioOnlyAvail) {
                                                                    builder.setAllowedAuthenticators(
                                                                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                                                            BiometricManager.Authenticators.BIOMETRIC_WEAK
                                                                    )
                                                                    builder.setNegativeButton("Отмена", promptHostCtx.mainExecutor) { _, _ ->
                                                                        finishAuth(false)
                                                                    }
                                                                } else {
                                                                    // DEVICE_CREDENTIAL must NOT set negative button on API 30+
                                                                    builder.setAllowedAuthenticators(
                                                                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                                                    )
                                                                }
                                                            } else {
                                                                builder.setNegativeButton("Отмена", promptHostCtx.mainExecutor) { _, _ ->
                                                                    finishAuth(false)
                                                                }
                                                            }
                                                            builder.build().authenticate(
                                                                cancelSignal,
                                                                promptHostCtx.mainExecutor,
                                                                object : BiometricPrompt.AuthenticationCallback() {
                                                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                                                                        finishAuth(true)
                                                                    }
                                                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                                                                        finishAuth(false)
                                                                    }
                                                                }
                                                            )
                                                        }.onFailure {
                                                            finishAuth(false)
                                                        }
                                                    } else {
                                                        val out = org.json.JSONObject()
                                                            .put("status", "failed")
                                                            .put("isAuthorized", false)
                                                            .put("available", false)
                                                            .put("device_id", sessionDeviceId)
                                                            .put("deviceId", sessionDeviceId)
                                                        echoRequestId(parsed, out)
                                                        dispatchWebViewEvent(wvInstance, "biometry_auth_requested", out)
                                                    }
                                                }
                                                "WebAppBiometryUpdateToken", "web_app_biometry_update_token" -> {
                                                    val origin = storageOriginKey()
                                                    val tok = parsed?.optString("token").orEmpty()
                                                    val editor = miniAppPrefs.edit()
                                                    if (tok.isEmpty()) editor.remove("bio_tok_$origin") else editor.putString("bio_tok_$origin", tok)
                                                    editor.apply()
                                                    val out = org.json.JSONObject()
                                                        .put("status", if (tok.isEmpty()) "removed" else "updated")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "biometry_token_updated", out)
                                                }
                                                "WebAppBiometryOpenSettings", "web_app_biometry_open_settings" -> {
                                                    runCatching {
                                                        context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                                    }
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "biometry_settings_opened", out)
                                                }
                                                "WebAppVerifyMobileId", "web_app_verify_mobile_id", "verify_mobile_id" -> {
                                                    val out = org.json.JSONObject()
                                                        .put("status", "ok")
                                                        .put("device_id", sessionDeviceId)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "mobile_id_verified", out)
                                                }
                                                "WebAppShare", "web_app_share", "web_app_max_share" -> {
                                                    val shareText = listOf(
                                                        parsed?.optString("text").orEmpty(),
                                                        parsed?.optString("link").orEmpty(),
                                                        parsed?.optString("url").orEmpty()
                                                    ).filter { it.isNotBlank() }.distinct().joinToString("\n")
                                                    if (shareText.isNotBlank()) {
                                                        runCatching {
                                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                                            }
                                                            context.startActivity(Intent.createChooser(intent, "Поделиться"))
                                                        }
                                                    }
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "share_completed", out)
                                                }
                                                "WebAppDownloadFile", "web_app_download_file" -> {
                                                    val dlUrl = sanitizeMiniAppUrl(parsed?.optString("url").orEmpty())
                                                    if (dlUrl != null) {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dlUrl)))
                                                        }
                                                    }
                                                    val out = org.json.JSONObject().put("status", if (dlUrl != null) "ok" else "cancelled")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "file_download_requested", out)
                                                }
                                                "WebAppSetHeaderColor", "web_app_set_header_color",
                                                "WebAppSetBackgroundColor", "web_app_set_background_color" -> {
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "theme_changed", org.json.JSONObject().put("theme_params", themeParamsObj))
                                                }
                                                "WebAppRequestPhone", "web_app_request_phone", "requestPhone" -> {
                                                    val knownPhone = parsedConfig?.optJSONObject("user")?.optString("phone").orEmpty()
                                                    if (editableSharePhone.isBlank() && knownPhone.isNotBlank()) {
                                                        editableSharePhone = knownPhone
                                                    }
                                                    pendingPhoneRequest = PendingMiniAppPhoneRequest(
                                                        eventName = ev,
                                                        parsedData = parsed,
                                                        isContactRequest = false
                                                    )
                                                }
                                                "WebAppRequestContact", "web_app_request_contact", "requestContact" -> {
                                                    val knownPhone = parsedConfig?.optJSONObject("user")?.optString("phone").orEmpty()
                                                    if (editableSharePhone.isBlank() && knownPhone.isNotBlank()) {
                                                        editableSharePhone = knownPhone
                                                    }
                                                    pendingPhoneRequest = PendingMiniAppPhoneRequest(
                                                        eventName = ev,
                                                        parsedData = parsed,
                                                        isContactRequest = true
                                                    )
                                                }
                                                "WebAppRequestWriteAccess", "web_app_request_write_access" -> {
                                                    pendingWriteAccessRequest = PendingMiniAppWriteAccessRequest(parsed)
                                                }
                                                "WebAppLocationInit", "web_app_location_init",
                                                "WebAppLocationGetInfo", "web_app_location_get_info" -> {
                                                    val origin = storageOriginKey()
                                                    val granted = hasRuntimePerm(Manifest.permission.ACCESS_FINE_LOCATION) ||
                                                        hasRuntimePerm(Manifest.permission.ACCESS_COARSE_LOCATION)
                                                    val requested = miniAppPrefs.getBoolean("loc_req_$origin", granted)
                                                    val out = org.json.JSONObject()
                                                        .put("isInited", true)
                                                        .put("available", true)
                                                        .put("isLocationAvailable", true)
                                                        .put("access_requested", requested)
                                                        .put("isAccessRequested", requested)
                                                        .put("access_granted", granted)
                                                        .put("isAccessGranted", granted)
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "location_info_received", out)
                                                }
                                                "WebAppRequestLocation", "web_app_request_location",
                                                "WebAppGetLocation", "web_app_get_location",
                                                "WebAppLocationGetData", "web_app_location_get_data" -> {
                                                    pendingJsLocationPrompt = PendingMiniAppJsLocationRequest(
                                                        eventName = ev,
                                                        parsedData = parsed
                                                    )
                                                }
                                                "WebAppLocationOpenSettings", "web_app_location_open_settings" -> {
                                                    runCatching {
                                                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                                    }
                                                    val out = org.json.JSONObject().put("status", "ok")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "location_settings_opened", out)
                                                }
                                                "WebAppRequestCamera", "web_app_request_camera" -> {
                                                    pendingMediaBridgePrompt = PendingMiniAppMediaBridgeRequest(
                                                        eventName = ev,
                                                        parsedData = parsed,
                                                        androidPermission = Manifest.permission.CAMERA,
                                                        resultEvent = "camera_permission_result",
                                                        labelRu = "камере"
                                                    )
                                                }
                                                "WebAppRequestMicrophone", "web_app_request_microphone" -> {
                                                    pendingMediaBridgePrompt = PendingMiniAppMediaBridgeRequest(
                                                        eventName = ev,
                                                        parsedData = parsed,
                                                        androidPermission = Manifest.permission.RECORD_AUDIO,
                                                        resultEvent = "microphone_permission_result",
                                                        labelRu = "микрофону"
                                                    )
                                                }
                                                "WebAppOpenMaxLink", "web_app_open_max_link" -> {
                                                    val rawLink = parsed?.optString("url").orEmpty()
                                                        .ifBlank { parsed?.optString("path").orEmpty().let { if (it.startsWith("/")) "https://max.ru$it" else it } }
                                                    if (rawLink.isNotBlank()) {
                                                        val inDigitalIdFlow = isMiniAppInternalAuthOrServiceUrl(safeInitialUrl) ||
                                                            isMiniAppInternalAuthOrServiceUrl(currentUrl) ||
                                                            title.contains("Цифровой", ignoreCase = true)
                                                        if (isMiniAppInternalAuthOrServiceUrl(rawLink) || inDigitalIdFlow) {
                                                            sanitizeMiniAppUrl(rawLink)?.let { wvInstance.loadUrl(it, maxSpoofHeaders) }
                                                        } else if (hasUserInteracted) {
                                                            onDismiss()
                                                            onOpenInAppLink?.invoke(rawLink)
                                                        }
                                                    }
                                                }
                                                "WebAppOpenLink", "web_app_open_link" -> {
                                                    val rawLink = parsed?.optString("url").orEmpty()
                                                    val inDigitalIdFlow = isMiniAppInternalAuthOrServiceUrl(safeInitialUrl) ||
                                                        isMiniAppInternalAuthOrServiceUrl(currentUrl) ||
                                                        title.contains("Цифровой", ignoreCase = true)
                                                    if (isMiniAppInternalAuthOrServiceUrl(rawLink) || inDigitalIdFlow) {
                                                        // Keep Gosuslugi / ESIA / Digital ID OAuth entirely inside WebView so cookies & session persist
                                                        sanitizeMiniAppUrl(rawLink)?.let { wvInstance.loadUrl(it, maxSpoofHeaders) }
                                                    } else if (isFluxInAppMaxLink(rawLink)) {
                                                        if (hasUserInteracted) {
                                                            onDismiss()
                                                            onOpenInAppLink?.invoke(rawLink)
                                                        }
                                                    } else {
                                                        val link = sanitizeMiniAppUrl(rawLink)
                                                        if (link != null) {
                                                            val opened = runCatching {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                                                true
                                                            }.getOrDefault(false)
                                                            if (!opened) {
                                                                wvInstance.loadUrl(link, maxSpoofHeaders)
                                                            }
                                                        }
                                                    }
                                                }
                                                "WebAppHapticFeedback", "web_app_trigger_haptic_feedback",
                                                "WebAppHapticImpact", "WebAppHapticNotification", "WebAppHapticSelectionChange" -> {
                                                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                    if (parsed != null && (parsed.has("requestId") || parsed.has("req_id") || parsed.has("request_id"))) {
                                                        val out = org.json.JSONObject().put("status", "ok")
                                                        echoRequestId(parsed, out)
                                                        dispatchWebViewEvent(wvInstance, "haptic_feedback_triggered", out)
                                                    }
                                                }
                                                "WebAppOpenCodeReader", "web_app_open_code_reader" -> {
                                                    val out = org.json.JSONObject().put("status", "cancelled")
                                                    echoRequestId(parsed, out)
                                                    dispatchWebViewEvent(wvInstance, "code_reader_closed", out)
                                                }
                                                "WebAppCopyText", "web_app_copy_text" -> {
                                                    val textToCopy = parsed?.optString("text").orEmpty()
                                                    if (textToCopy.isNotBlank()) {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("MiniApp", textToCopy))
                                                    }
                                                }
                                                "WebAppSendData", "web_app_data_send" -> {
                                                    val payload = parsed?.optString("data").orEmpty()
                                                    if (payload.isNotBlank()) {
                                                        onSendDataToBot?.invoke(payload)
                                                        onDismiss()
                                                    }
                                                }
                                                else -> {
                                                    // Never leave an unhandled MAX bridge Promise hanging until timeout («Техническая заминка»)
                                                    if (parsed != null && (parsed.has("requestId") || parsed.has("req_id") || parsed.has("request_id"))) {
                                                        val out = org.json.JSONObject()
                                                            .put("status", "ok")
                                                            .put("device_id", sessionDeviceId)
                                                        echoRequestId(parsed, out)
                                                        val normalizedEvent = ev
                                                            .replace(Regex("([a-z0-9])([A-Z])"), "$1_$2")
                                                            .lowercase()
                                                            .removePrefix("web_app_")
                                                            .ifBlank { "event" }
                                                        dispatchWebViewEvent(wvInstance, "${normalizedEvent}_result", out)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                addJavascriptInterface(nativeBridge, "WebViewHandler")
                                addJavascriptInterface(nativeBridge, "WebViewProxy")

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUri = request?.url ?: return true
                                        val targetStr = targetUri.toString()
                                        val isMainFrame = request.isForMainFrame
                                        val inDigitalIdFlow = isMiniAppInternalAuthOrServiceUrl(safeInitialUrl) ||
                                            isMiniAppInternalAuthOrServiceUrl(currentUrl) ||
                                            title.contains("Цифровой", ignoreCase = true) ||
                                            title.contains("Госуслуг", ignoreCase = true)
                                        val isMaxDeepLink = isFluxInAppMaxLink(targetStr) &&
                                            !inDigitalIdFlow &&
                                            !isMiniAppInternalAuthOrServiceUrl(targetStr) &&
                                            !targetStr.contains("WebAppData=", ignoreCase = true) &&
                                            !targetStr.contains("startapp=", ignoreCase = true)
                                        if (isMainFrame && isMaxDeepLink && request.hasGesture()) {
                                            onDismiss()
                                            onOpenInAppLink?.invoke(targetStr)
                                            return true
                                        }
                                        val scheme = targetUri.scheme?.lowercase().orEmpty()
                                        return when (scheme) {
                                            "https" -> false // Stay inside Mini App (preserves Gosuslugi/ESIA OAuth cookies)
                                            "http" -> {
                                                val upgraded = "https://" + targetStr.substring(7)
                                                if (isMainFrame) view?.loadUrl(upgraded, maxSpoofHeaders)
                                                true
                                            }
                                            "max", "oneme" -> {
                                                // Handle OAuth / Digital ID callback redirects embedded in max:// or oneme://
                                                val embeddedHttps = listOf("url", "link", "redirect", "redirect_uri", "callback", "return_url")
                                                    .firstNotNullOfOrNull { key ->
                                                        targetUri.getQueryParameter(key)?.let { sanitizeMiniAppUrl(it) }
                                                    }
                                                if (embeddedHttps != null) {
                                                    if (isMainFrame) view?.loadUrl(embeddedHttps, maxSpoofHeaders)
                                                } else if (inDigitalIdFlow || isMiniAppInternalAuthOrServiceUrl(targetStr)) {
                                                    // Keep Digital ID / ESIA callback inside the WebView instead of closing it!
                                                    val pathAndQuery = buildString {
                                                        val hostPart = targetUri.host.orEmpty()
                                                        val pathPart = targetUri.encodedPath.orEmpty()
                                                        if (hostPart.isNotBlank() && hostPart != "max.ru") {
                                                            append("/").append(hostPart)
                                                        }
                                                        append(pathPart)
                                                        val q = targetUri.encodedQuery.orEmpty()
                                                        if (q.isNotBlank()) append("?").append(q)
                                                    }
                                                    val converted = sanitizeMiniAppUrl("https://max.ru$pathAndQuery")
                                                    if (converted != null && isMainFrame) {
                                                        view?.loadUrl(converted, maxSpoofHeaders)
                                                    } else if (isMainFrame) {
                                                        view?.loadUrl(safeInitialUrl, maxSpoofHeaders)
                                                    }
                                                } else if (isMainFrame && onOpenInAppLink != null && (request.hasGesture() || hasUserInteracted)) {
                                                    onDismiss()
                                                    onOpenInAppLink.invoke(targetStr)
                                                }
                                                true
                                            }
                                            "intent" -> {
                                                // Gosuslugi / ESIA frequently uses intent:// with browser_fallback_url.
                                                // ALWAYS prefer browser_fallback_url inside the WebView first so ESIA login
                                                // stays inside Flux instead of jumping to ru.rostel (whose callback exits to MAX).
                                                val parsedIntent = runCatching {
                                                    Intent.parseUri(targetStr, Intent.URI_INTENT_SCHEME)
                                                }.getOrNull()
                                                val fallbackUrl = parsedIntent?.getStringExtra("browser_fallback_url")
                                                    ?.let { sanitizeMiniAppUrl(it) }
                                                    ?: parsedIntent?.dataString?.let { sanitizeMiniAppUrl(it) }
                                                if (fallbackUrl != null && isMainFrame) {
                                                    view?.loadUrl(fallbackUrl, maxSpoofHeaders)
                                                } else if (parsedIntent != null) {
                                                    val targetScheme = parsedIntent.data?.scheme?.lowercase().orEmpty()
                                                    if (targetScheme == "gosuslugi" || targetScheme == "esia" || parsedIntent.`package` == "ru.rostel") {
                                                        runCatching { context.startActivity(parsedIntent) }
                                                    }
                                                }
                                                true
                                            }
                                            "gosuslugi", "esia" -> {
                                                val embeddedHttps = listOf("url", "redirect_uri", "fallback", "callback")
                                                    .firstNotNullOfOrNull { key ->
                                                        targetUri.getQueryParameter(key)?.let { sanitizeMiniAppUrl(it) }
                                                    }
                                                if (embeddedHttps != null && isMainFrame) {
                                                    view?.loadUrl(embeddedHttps, maxSpoofHeaders)
                                                } else {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                                                    }
                                                }
                                                true
                                            }
                                            "mailto", "tel" -> {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                                                }
                                                true
                                            }
                                            else -> true // Block file:, javascript:, content:
                                        }
                                    }

                                    override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, pageUrl, favicon)
                                        mainFrameError = null
                                        if (!pageUrl.isNullOrBlank()) currentUrl = pageUrl
                                        canGoBack = view?.canGoBack() == true
                                        view?.evaluateJavascript(buildCleanFallbackMiniAppJs(bridgeConfigJson), null)
                                    }

                                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                        super.onPageFinished(view, pageUrl)
                                        hasLoadedMainPage = true
                                        if (!pageUrl.isNullOrBlank()) currentUrl = pageUrl
                                        canGoBack = view?.canGoBack() == true
                                        runCatching { CookieManager.getInstance().flush() }
                                        view?.evaluateJavascript(buildCleanFallbackMiniAppJs(bridgeConfigJson), null)
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            val errCode = error?.errorCode ?: 0
                                            val reqScheme = request.url?.scheme?.lowercase().orEmpty()
                                            // Ignore unsupported scheme errors triggered by custom OAuth redirects
                                            if (errCode == ERROR_UNSUPPORTED_SCHEME || reqScheme !in setOf("http", "https")) {
                                                return
                                            }
                                            val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                            mainFrameError = desc ?: "Не удалось загрузить страницу"
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        mainFrameError = "Страница мини-приложения была перезагружена системой"
                                        return true
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onCloseWindow(window: WebView?) {
                                        // Never dismiss the Mini App dialog when an OAuth/Gosuslugi popup calls window.close()
                                        if (wvInstance.canGoBack()) {
                                            wvInstance.goBack()
                                        }
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?
                                    ): Boolean {
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        val popupWebView = WebView(ctx).apply {
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            runCatching {
                                                CookieManager.getInstance().setAcceptCookie(true)
                                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                            }
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    popup: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean {
                                                    val targetUri = request?.url ?: return true
                                                    val targetStr = targetUri.toString()
                                                    val scheme = targetUri.scheme?.lowercase().orEmpty()
                                                    val inDigitalIdFlow = isMiniAppInternalAuthOrServiceUrl(safeInitialUrl) ||
                                                        isMiniAppInternalAuthOrServiceUrl(currentUrl) ||
                                                        title.contains("Цифровой", ignoreCase = true)
                                                    when (scheme) {
                                                        "https" -> wvInstance.loadUrl(targetStr, maxSpoofHeaders)
                                                        "http" -> wvInstance.loadUrl("https://" + targetStr.substring(7), maxSpoofHeaders)
                                                        "intent" -> {
                                                            val parsedIntent = runCatching {
                                                                Intent.parseUri(targetStr, Intent.URI_INTENT_SCHEME)
                                                            }.getOrNull()
                                                            val fb = parsedIntent?.getStringExtra("browser_fallback_url")
                                                                ?.let { sanitizeMiniAppUrl(it) }
                                                            if (fb != null) {
                                                                wvInstance.loadUrl(fb, maxSpoofHeaders)
                                                            } else if (parsedIntent != null) {
                                                                runCatching { context.startActivity(parsedIntent) }
                                                            }
                                                        }
                                                        "gosuslugi", "esia", "mailto", "tel" -> runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                                                        }
                                                        "max", "oneme" -> {
                                                            val embedded = listOf("url", "link", "redirect", "redirect_uri", "callback")
                                                                .firstNotNullOfOrNull { key ->
                                                                    targetUri.getQueryParameter(key)?.let { sanitizeMiniAppUrl(it) }
                                                                }
                                                            if (embedded != null) {
                                                                wvInstance.loadUrl(embedded, maxSpoofHeaders)
                                                            } else if (!inDigitalIdFlow && onOpenInAppLink != null) {
                                                                onDismiss()
                                                                onOpenInAppLink.invoke(targetStr)
                                                            }
                                                        }
                                                    }
                                                    popup?.destroy()
                                                    return true
                                                }
                                            }
                                        }
                                        transport.webView = popupWebView
                                        resultMsg.sendToTarget()
                                        return true
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        if (request == null) return
                                        mainHandler.post {
                                            val resources = request.resources ?: emptyArray()
                                            val needsCameraOrMic = resources.any {
                                                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                                                    it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                            }
                                            if (!needsCameraOrMic) {
                                                runCatching { request.grant(resources) }
                                            } else {
                                                pendingWebPermissionRequest?.let { old ->
                                                    if (old != request) runCatching { old.deny() }
                                                }
                                                pendingWebPermissionRequest = request
                                            }
                                        }
                                    }

                                    override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                                        if (request == null) return
                                        mainHandler.post {
                                            if (pendingWebPermissionRequest == request) {
                                                pendingWebPermissionRequest = null
                                            }
                                            if (pendingWebPermissionAwaitingOs == request) {
                                                pendingWebPermissionAwaitingOs = null
                                            }
                                        }
                                    }

                                    override fun onGeolocationPermissionsShowPrompt(
                                        origin: String?,
                                        callback: GeolocationPermissions.Callback?
                                    ) {
                                        if (callback == null) return
                                        mainHandler.post {
                                            pendingGeoPrompt?.let { (oldOrigin, oldCb) ->
                                                runCatching { oldCb.invoke(oldOrigin, false, false) }
                                            }
                                            pendingGeoPrompt = origin.orEmpty() to callback
                                        }
                                    }

                                    override fun onGeolocationPermissionsHidePrompt() {
                                        mainHandler.post {
                                            pendingGeoPrompt = null
                                        }
                                    }

                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, receivedTitle: String?) {
                                        if (!receivedTitle.isNullOrBlank() && !receivedTitle.startsWith("http")) {
                                            pageTitle = receivedTitle
                                        }
                                    }

                                    override fun onJsAlert(
                                        view: WebView?,
                                        url: String?,
                                        message: String?,
                                        result: JsResult?
                                    ): Boolean {
                                        if (result != null) {
                                            pendingJsAlert = (message.orEmpty()) to result
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onJsConfirm(
                                        view: WebView?,
                                        url: String?,
                                        message: String?,
                                        result: JsResult?
                                    ): Boolean {
                                        if (result != null) {
                                            pendingJsConfirm = (message.orEmpty()) to result
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = filePathCallback
                                        val mimeTypes = fileChooserParams?.acceptTypes
                                            ?.filter { it.isNotBlank() }
                                            ?.ifEmpty { listOf("*/*") }
                                            ?.toTypedArray()
                                            ?: arrayOf("*/*")
                                        val wantsCameraCapture = fileChooserParams?.isCaptureEnabled == true &&
                                            mimeTypes.any { it.startsWith("image/", ignoreCase = true) || it == "*/*" }
                                        if (wantsCameraCapture) {
                                            if (hasRuntimePerm(Manifest.permission.CAMERA)) {
                                                if (launchMiniAppCameraCapture()) return true
                                            } else {
                                                pendingCameraFallbackMimes = mimeTypes
                                                return runCatching {
                                                    cameraCapturePermissionLauncher.launch(Manifest.permission.CAMERA)
                                                    true
                                                }.getOrDefault(false)
                                            }
                                        }
                                        return runCatching {
                                            filePickerLauncher.launch(mimeTypes)
                                            true
                                        }.getOrDefault(false)
                                    }
                                }

                                webViewRef = this
                                loadUrl(safeInitialUrl, maxSpoofHeaders)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    mainFrameError?.let { errorMsg ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = "Не удалось открыть страницу",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            mainFrameError = null
                                            webViewRef?.reload()
                                        }
                                    ) {
                                        Text("Повторить")
                                    }
                                    val fallbackUrl = sanitizeMiniAppUrl(currentUrl) ?: safeInitialUrl
                                    if (fallbackUrl != null) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl))
                                                    )
                                                }
                                            }
                                        ) {
                                            Text("В браузере")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                if (mainButtonVisible && mainButtonText.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                dispatchWebViewEvent(webViewRef, "main_button_pressed")
                                dispatchWebViewEvent(webViewRef, "mainButtonClicked")
                            },
                            enabled = mainButtonEnabled,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .heightIn(min = 48.dp)
                                .testTag("miniapp_main_button")
                        ) {
                            Text(mainButtonText, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        }
    }

    if (showUserQrDialog && userQrInfo != null) {
        val (qrLabel, qrUrl) = userQrInfo
        AlertDialog(
            onDismissRequest = { showUserQrDialog = false },
            title = { Text("Мой QR-код MAX", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        FluxQrCodeView(
                            content = qrUrl,
                            modifier = Modifier
                                .padding(14.dp)
                                .size(210.dp)
                        )
                    }
                    if (qrLabel.isNotBlank()) {
                        Text(
                            text = qrLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = qrUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("MAX QR", qrUrl))
                        showUserQrDialog = false
                    }
                ) { Text("Копировать") }
            },
            dismissButton = {
                TextButton(onClick = { showUserQrDialog = false }) { Text(strings.close) }
            }
        )
    }

    pendingJsAlert?.let { (msg, res) ->
        AlertDialog(
            onDismissRequest = {
                res.cancel()
                pendingJsAlert = null
            },
            title = { Text(pageTitle) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = {
                    res.confirm()
                    pendingJsAlert = null
                }) { Text("OK") }
            }
        )
    }

    pendingJsConfirm?.let { (msg, res) ->
        AlertDialog(
            onDismissRequest = {
                res.cancel()
                pendingJsConfirm = null
            },
            title = { Text(pageTitle) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = {
                    res.confirm()
                    pendingJsConfirm = null
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    res.cancel()
                    pendingJsConfirm = null
                }) { Text(strings.cancel) }
            }
        )
    }

    val dialogHostLabel = remember(currentUrl) {
        runCatching { Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("")
    }

    // Native consent + Android runtime permission dialog for WebView Camera / Microphone (getUserMedia)
    pendingWebPermissionRequest?.let { req ->
        val wantsVideo = req.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        val wantsAudio = req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        val permTitle = when {
            wantsVideo && wantsAudio -> "Доступ к камере и микрофону"
            wantsVideo -> "Доступ к камере"
            else -> "Доступ к микрофону"
        }
        val permBody = buildString {
            append("Мини-приложение «")
            append(pageTitle.ifBlank { strings.openMiniApp })
            append("»")
            if (dialogHostLabel.isNotBlank()) append(" ($dialogHostLabel)")
            append(" запрашивает доступ к ")
            append(
                when {
                    wantsVideo && wantsAudio -> "камере и микрофону."
                    wantsVideo -> "камере."
                    else -> "микрофону."
                }
            )
        }
        AlertDialog(
            onDismissRequest = {
                runCatching { req.deny() }
                pendingWebPermissionRequest = null
            },
            icon = {
                Icon(
                    imageVector = if (wantsVideo) Icons.Rounded.CameraAlt else Icons.Rounded.Mic,
                    contentDescription = permTitle,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(permTitle) },
            text = { Text(permBody) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingWebPermissionRequest = null
                        val missingPerms = buildList {
                            if (wantsVideo && !hasRuntimePerm(Manifest.permission.CAMERA)) {
                                add(Manifest.permission.CAMERA)
                            }
                            if (wantsAudio && !hasRuntimePerm(Manifest.permission.RECORD_AUDIO)) {
                                add(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        if (missingPerms.isEmpty()) {
                            runCatching { req.grant(req.resources) }
                        } else {
                            pendingWebPermissionAwaitingOs = req
                            webPermissionLauncher.launch(missingPerms.toTypedArray())
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_perm_allow_button")
                ) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        runCatching { req.deny() }
                        pendingWebPermissionRequest = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_perm_deny_button")
                ) {
                    Text("Запретить")
                }
            }
        )
    }

    // Native consent + Android runtime permission dialog for WebView Geolocation
    pendingGeoPrompt?.let { (origin, callback) ->
        val originLabel = runCatching { Uri.parse(origin).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: dialogHostLabel
        AlertDialog(
            onDismissRequest = {
                runCatching { callback.invoke(origin, false, false) }
                pendingGeoPrompt = null
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = "Доступ к геолокации",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Доступ к геолокации") },
            text = {
                Text(
                    buildString {
                        append("Мини-приложение «")
                        append(pageTitle.ifBlank { strings.openMiniApp })
                        append("»")
                        if (originLabel.isNotBlank()) append(" ($originLabel)")
                        append(" запрашивает доступ к вашему местоположению.")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingGeoPrompt = null
                        val hasLoc = hasRuntimePerm(Manifest.permission.ACCESS_FINE_LOCATION) ||
                            hasRuntimePerm(Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (hasLoc) {
                            runCatching { callback.invoke(origin, true, false) }
                        } else {
                            pendingGeoAwaitingOs = origin to callback
                            geoPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_geo_allow_button")
                ) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        runCatching { callback.invoke(origin, false, false) }
                        pendingGeoPrompt = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_geo_deny_button")
                ) {
                    Text("Запретить")
                }
            }
        )
    }

    // Native consent + Android runtime permission dialog for JS Bridge LocationManager
    pendingJsLocationPrompt?.let { jsLocReq ->
        AlertDialog(
            onDismissRequest = {
                pendingJsLocationPrompt = null
                dispatchJsLocationResponse(jsLocReq, granted = false)
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = "Доступ к геолокации",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Поделиться геолокацией?") },
            text = {
                Text(
                    buildString {
                        append("Мини-приложение «")
                        append(pageTitle.ifBlank { strings.openMiniApp })
                        append("»")
                        if (dialogHostLabel.isNotBlank()) append(" ($dialogHostLabel)")
                        append(" запрашивает ваши текущие координаты.")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingJsLocationPrompt = null
                        val origin = dialogHostLabel.ifBlank { "default" }
                        miniAppPrefs.edit().putBoolean("loc_req_$origin", true).apply()
                        val hasLoc = hasRuntimePerm(Manifest.permission.ACCESS_FINE_LOCATION) ||
                            hasRuntimePerm(Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (hasLoc) {
                            dispatchJsLocationResponse(jsLocReq, granted = true)
                        } else {
                            pendingJsLocationAwaitingOs = jsLocReq
                            geoPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_js_geo_allow_button")
                ) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingJsLocationPrompt = null
                        dispatchJsLocationResponse(jsLocReq, granted = false)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_js_geo_deny_button")
                ) {
                    Text("Запретить")
                }
            }
        )
    }

    // Native consent dialog for JS Bridge Camera / Microphone pre-check
    pendingMediaBridgePrompt?.let { mediaReq ->
        AlertDialog(
            onDismissRequest = {
                pendingMediaBridgePrompt = null
                val out = org.json.JSONObject().put("status", "denied").put("granted", false).put("access_granted", false)
                echoBridgeRequestId(mediaReq.parsedData, out)
                dispatchWebViewEvent(webViewRef, mediaReq.resultEvent, out)
            },
            icon = {
                Icon(
                    imageVector = if (mediaReq.androidPermission == Manifest.permission.CAMERA) Icons.Rounded.CameraAlt else Icons.Rounded.Mic,
                    contentDescription = "Запрос доступа к ${mediaReq.labelRu}",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Запрос доступа") },
            text = {
                Text(
                    buildString {
                        append("Мини-приложение «")
                        append(pageTitle.ifBlank { strings.openMiniApp })
                        append("»")
                        if (dialogHostLabel.isNotBlank()) append(" ($dialogHostLabel)")
                        append(" запрашивает доступ к ${mediaReq.labelRu}.")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingMediaBridgePrompt = null
                        if (hasRuntimePerm(mediaReq.androidPermission)) {
                            val out = org.json.JSONObject().put("status", "granted").put("granted", true).put("access_granted", true)
                            echoBridgeRequestId(mediaReq.parsedData, out)
                            dispatchWebViewEvent(webViewRef, mediaReq.resultEvent, out)
                        } else {
                            pendingMediaBridgeAwaitingOs = mediaReq
                            webPermissionLauncher.launch(arrayOf(mediaReq.androidPermission))
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_bridge_media_allow_button")
                ) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingMediaBridgePrompt = null
                        val out = org.json.JSONObject().put("status", "denied").put("granted", false).put("access_granted", false)
                        echoBridgeRequestId(mediaReq.parsedData, out)
                        dispatchWebViewEvent(webViewRef, mediaReq.resultEvent, out)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_bridge_media_deny_button")
                ) {
                    Text("Запретить")
                }
            }
        )
    }

    // Native consent dialog for sharing user Phone Number / Contact with Mini App
    pendingPhoneRequest?.let { phoneReq ->
        val userObj = parsedBridgeConfig?.optJSONObject("user")
        val knownAccountPhone = userObj?.optString("phone").orEmpty().trim()
        val effectivePhone = editableSharePhone.trim()
        fun cancelPhoneShare() {
            pendingPhoneRequest = null
            val out = org.json.JSONObject().put("status", "cancelled")
            echoBridgeRequestId(phoneReq.parsedData, out)
            if (phoneReq.isContactRequest) {
                dispatchWebViewEvent(webViewRef, "contact_requested", out)
                dispatchWebViewEvent(webViewRef, "phone_requested", out)
            } else {
                dispatchWebViewEvent(webViewRef, "phone_requested", out)
                dispatchWebViewEvent(webViewRef, "contact_requested", out)
            }
        }
        AlertDialog(
            onDismissRequest = { cancelPhoneShare() },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Phone,
                    contentDescription = "Поделиться номером телефона",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Поделиться номером телефона?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        buildString {
                            append("Мини-приложение «")
                            append(pageTitle.ifBlank { strings.openMiniApp })
                            append("»")
                            if (dialogHostLabel.isNotBlank()) append(" ($dialogHostLabel)")
                            append(" запрашивает ваш номер телефона.")
                        }
                    )
                    if (knownAccountPhone.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Phone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = knownAccountPhone,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = editableSharePhone,
                            onValueChange = { editableSharePhone = it },
                            label = { Text("Номер телефона") },
                            placeholder = { Text("+7 900 000-00-00") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("miniapp_phone_input")
                        )
                    }
                }
            },
            confirmButton = {
                val phoneToSend = knownAccountPhone.ifBlank { effectivePhone }
                Button(
                    onClick = {
                        pendingPhoneRequest = null
                        val contactObj = org.json.JSONObject()
                            .put("phone", phoneToSend)
                            .put("phone_number", phoneToSend)
                            .put("first_name", userObj?.optString("first_name").orEmpty())
                            .put("last_name", userObj?.optString("last_name").orEmpty())
                            .put("user_id", userObj?.optLong("id", 0L) ?: 0L)
                        val out = org.json.JSONObject()
                            .put("status", "sent")
                            .put("phone", phoneToSend)
                            .put("phone_number", phoneToSend)
                            .put("contact", contactObj)
                        echoBridgeRequestId(phoneReq.parsedData, out)
                        if (phoneReq.isContactRequest) {
                            dispatchWebViewEvent(webViewRef, "contact_requested", out)
                            dispatchWebViewEvent(webViewRef, "phone_requested", out)
                        } else {
                            dispatchWebViewEvent(webViewRef, "phone_requested", out)
                            dispatchWebViewEvent(webViewRef, "contact_requested", out)
                        }
                    },
                    enabled = phoneToSend.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_phone_allow_button")
                ) {
                    Text("Поделиться")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { cancelPhoneShare() },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_phone_deny_button")
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Native consent dialog for Mini App bot write access
    pendingWriteAccessRequest?.let { writeReq ->
        AlertDialog(
            onDismissRequest = {
                pendingWriteAccessRequest = null
                val out = org.json.JSONObject().put("status", "cancelled")
                echoBridgeRequestId(writeReq.parsedData, out)
                dispatchWebViewEvent(webViewRef, "write_access_requested", out)
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "Разрешить отправку сообщений",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Отправка сообщений") },
            text = {
                Text(
                    buildString {
                        append("Разрешить мини-приложению «")
                        append(pageTitle.ifBlank { strings.openMiniApp })
                        append("» отправлять вам сообщения от имени бота?")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingWriteAccessRequest = null
                        val out = org.json.JSONObject().put("status", "allowed")
                        echoBridgeRequestId(writeReq.parsedData, out)
                        dispatchWebViewEvent(webViewRef, "write_access_requested", out)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_write_allow_button")
                ) {
                    Text("Разрешить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingWriteAccessRequest = null
                        val out = org.json.JSONObject().put("status", "cancelled")
                        echoBridgeRequestId(writeReq.parsedData, out)
                        dispatchWebViewEvent(webViewRef, "write_access_requested", out)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("miniapp_write_deny_button")
                ) {
                    Text("Запретить")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifPickerBottomSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onFetchSavedGifs: suspend () -> List<GifItemUi>,
    onSearchGifs: suspend (String) -> List<GifItemUi>,
    onSelectGif: (GifItemUi) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("trending") }
    var gifs by remember { mutableStateOf<List<GifItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(query, selectedCategory) {
        loading = true
        gifs = when {
            query.isNotBlank() -> {
                delay(320)
                onSearchGifs(query)
            }
            selectedCategory == "trending" -> onFetchSavedGifs()
            else -> onSearchGifs("cat:$selectedCategory")
        }
        loading = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, contentWindowInsets = { WindowInsets(0) }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(strings.gifLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Поиск GIF или вставьте ссылку .gif…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(com.flux.shared.gif.FluxGifService.categories, key = { it.id }) { cat ->
                    val active = query.isBlank() && selectedCategory == cat.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.clickable {
                            query = ""
                            selectedCategory = cat.id
                        }
                    ) {
                        Text(
                            text = cat.labelRu,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (gifs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text("GIF не найдены — введите запрос или ссылку .gif", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(280.dp)
                ) {
                    items(gifs, key = { "${it.queryId}_${it.resultId}_${it.remoteUrl.orEmpty()}" }) { gif ->
                        val preview = gif.thumbPath ?: gif.remoteUrl ?: gif.localPath
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .height(96.dp)
                                .clickable { onSelectGif(gif) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when {
                                    !preview.isNullOrBlank() && preview.startsWith("http") -> {
                                        coil.compose.AsyncImage(
                                            model = preview,
                                            contentDescription = gif.title.ifBlank { "GIF" },
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    !preview.isNullOrBlank() && File(preview).exists() -> {
                                        Image(
                                            painter = rememberAsyncImagePainter(File(preview)),
                                            contentDescription = "GIF",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    else -> {
                                        Icon(Icons.Rounded.GifBox, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
