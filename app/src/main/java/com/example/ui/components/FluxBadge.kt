package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import coil.size.Size
import com.flux.shared.badges.FluxBadgesService
import com.flux.shared.badges.FluxResolvedBadge
import java.nio.ByteBuffer

/**
 * Snapshot provided once at app root so individual chat/message rows never attach
 * dozens of duplicate StateFlow collectors while scrolling.
 */
val LocalFluxBadgesSnapshot = compositionLocalOf { FluxBadgesService.snapshot.value }

/**
 * Reusable custom SVG badge synced from https://flux-admin.holyn1k3.workers.dev/api/public.
 *
 * - Renders static SVGs via bounded-size Coil SvgDecoder for minimal overhead on weak devices.
 * - Renders animated SVGs (SMIL `<animate>` / CSS `@keyframes`) live via a lightweight
 *   transparent touch-passthrough WebView that properly releases its Chromium resources on scroll.
 * - Clicking only activates when the user has a non-empty individual [FluxResolvedBadge.text].
 */
@Composable
fun FluxBadge(
    userId: Long?,
    displayName: String = "",
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
    fallbackId: Long? = null
) {
    val hasPrimary = userId != null && userId != 0L
    val hasFallback = fallbackId != null && fallbackId != 0L
    if (!hasPrimary && !hasFallback) return
    val snapshot = LocalFluxBadgesSnapshot.current
    val badge = remember(userId, fallbackId, snapshot.revision) {
        FluxBadgesService.badgeForAnyId(userId, fallbackId)
    } ?: return

    val resolvedKey = badge.userId
    val hasText = badge.text.isNotBlank()
    var showDetailDialog by remember(resolvedKey, badge.badgeId) { mutableStateOf(false) }

    val clickModifier = if (hasText) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { showDetailDialog = true }
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .then(clickModifier)
            .testTag("flux_badge_$resolvedKey"),
        contentAlignment = Alignment.Center
    ) {
        FluxSvgIcon(
            svgMarkup = badge.normalizedSvg,
            contentDescription = badge.name.ifBlank { "Значок flux" },
            size = size,
            isAnimated = badge.isAnimated
        )
    }

    if (showDetailDialog && hasText) {
        FluxBadgeDetailDialog(
            badge = badge,
            displayName = displayName,
            onDismiss = { showDetailDialog = false }
        )
    }
}

@Composable
fun FluxSvgIcon(
    svgMarkup: String,
    contentDescription: String?,
    size: Dp,
    isAnimated: Boolean = FluxBadgesService.isSvgAnimated(svgMarkup),
    modifier: Modifier = Modifier
) {
    if (isAnimated) {
        AnimatedSvgWebView(
            svgMarkup = svgMarkup,
            size = size,
            modifier = modifier
        )
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val px = with(density) { size.roundToPx() }.coerceIn(32, 256)
    val request = remember(svgMarkup, px) {
        val bytes = svgMarkup.toByteArray(Charsets.UTF_8)
        ImageRequest.Builder(context)
            .data(ByteBuffer.wrap(bytes))
            .decoderFactory(SvgDecoder.Factory())
            .size(Size(px, px))
            .memoryCacheKey("flux_svg_${svgMarkup.hashCode()}_$px")
            .build()
    }
    Image(
        painter = rememberAsyncImagePainter(model = request),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun AnimatedSvgWebView(
    svgMarkup: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val html = remember(svgMarkup) {
        """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no"><style>html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;overflow:hidden;display:flex;align-items:center;justify-content:center;}svg{width:100%;height:100%;max-width:100%;max-height:100%;display:block;}</style></head><body>$svgMarkup</body></html>"""
    }
    val htmlHash = remember(html) { html.hashCode() }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(AndroidColor.TRANSPARENT)
                setLayerType(View.LAYER_TYPE_NONE, null)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                isClickable = false
                isFocusable = false
                isFocusableInTouchMode = false
                setOnTouchListener { _, _ -> false }
                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    blockNetworkLoads = true
                    loadsImagesAutomatically = false
                    setSupportZoom(false)
                    displayZoomControls = false
                    builtInZoomControls = false
                }
                tag = htmlHash
                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            if (webView.tag != htmlHash) {
                webView.tag = htmlHash
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
        onRelease = { webView ->
            runCatching {
                webView.stopLoading()
                webView.onPause()
                webView.loadUrl("about:blank")
                webView.removeAllViews()
                webView.destroy()
            }
        },
        modifier = modifier.size(size)
    )
}

@Composable
private fun FluxBadgeDetailDialog(
    badge: FluxResolvedBadge,
    displayName: String,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .testTag("flux_badge_modal")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FluxSvgIcon(
                            svgMarkup = badge.normalizedSvg,
                            contentDescription = badge.name.ifBlank { "Значок flux" },
                            size = 48.dp,
                            isAnimated = badge.isAnimated
                        )
                    }
                }

                val heading = displayName.trim().ifBlank { badge.name.trim().ifBlank { "Значок flux" } }
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                if (badge.name.isNotBlank() && !badge.name.equals(heading, ignoreCase = true)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = badge.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = badge.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("flux_badge_modal_close")
                ) {
                    Text(
                        text = "Понятно",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Animated Flux-to-Flux GIF bubble rendered via Coil's animated GIF decoder.
 */
@Composable
fun FluxGifBubble(
    gifUrl: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val request = remember(gifUrl) {
        ImageRequest.Builder(context)
            .data(gifUrl)
            .crossfade(true)
            .build()
    }
    Box(
        modifier = modifier
            .widthIn(min = 160.dp, max = 250.dp)
            .heightIn(min = 120.dp, max = 240.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = rememberAsyncImagePainter(model = request),
            contentDescription = "GIF",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.56f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(7.dp)
        ) {
            Text(
                text = "GIF",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
