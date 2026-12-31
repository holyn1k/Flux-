package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Size
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.example.ui.theme.RubikFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

/**
 * Signature rounded square "flux" emblem with diagonal mint & lavender pastel stripes.
 */
@Composable
fun FluxLogo(
    size: Dp = 96.dp,
    modifier: Modifier = Modifier
) {
    val fluxColors = LocalFluxColors.current
    val strokeColor = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val corner = w * 0.26f

            drawRoundRect(
                color = fluxColors.stripeMint,
                cornerRadius = CornerRadius(corner, corner)
            )

            val bandWidth = w * 0.16f
            clipRect {
                for (i in -4..10) {
                    val startX = i * bandWidth * 1.45f
                    drawLine(
                        color = if (i % 2 == 0) fluxColors.stripeLavender else fluxColors.stripeMint,
                        start = Offset(startX - bandWidth, h + bandWidth),
                        end = Offset(startX + w * 0.72f + bandWidth, -bandWidth),
                        strokeWidth = bandWidth * 0.62f
                    )
                }
            }

            val borderStroke = (w * 0.042f).coerceAtLeast(2f)
            drawRoundRect(
                color = strokeColor,
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = borderStroke)
            )

            val cx = w * 0.5f
            val cy = h * 0.48f
            val bw = w * 0.66f
            val bh = h * 0.52f
            val left = cx - bw / 2f
            val top = cy - bh / 2f
            val right = cx + bw / 2f
            val bottom = cy + bh / 2f
            val r = bw * 0.34f

            val bubble = Path().apply {
                moveTo(left + r, top)
                lineTo(right - r, top)
                cubicTo(right, top, right, top + r * 0.5f, right, cy)
                cubicTo(right, bottom - r * 0.3f, right - r * 0.3f, bottom, right - r, bottom)
                lineTo(left + bw * 0.32f, bottom)
                lineTo(left + bw * 0.14f, bottom + bh * 0.16f)
                lineTo(left + bw * 0.18f, bottom - bh * 0.06f)
                cubicTo(left, bottom - r * 0.3f, left, cy + r * 0.2f, left, cy)
                cubicTo(left, top + r * 0.5f, left, top, left + r, top)
                close()
            }
            drawPath(
                path = bubble,
                color = strokeColor,
                style = Stroke(
                    width = (w * 0.036f).coerceAtLeast(2f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        Text(
            text = "flux",
            fontFamily = RubikFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (size.value * 0.26f).sp,
            color = strokeColor,
            modifier = Modifier.padding(bottom = size * 0.03f)
        )
    }
}

/**
 * Official MAX verified account checkmark badge.
 */
@Composable
fun FluxVerifiedBadge(
    size: Dp = 16.dp,
    contentDescription: String = "Официальный аккаунт MAX",
    modifier: Modifier = Modifier
) {
    val fluxColors = LocalFluxColors.current
    Icon(
        imageVector = Icons.Rounded.Verified,
        contentDescription = contentDescription,
        tint = fluxColors.verifiedBadge,
        modifier = modifier.size(size)
    )
}

/**
 * Slow, smooth, flowing entrance animation driven by LocalFluxVisualConfig.
 */
@Composable
fun FluxFlowEntrance(
    delayMs: Int = 0,
    offsetYDp: Float = 16f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val visual = LocalFluxVisualConfig.current
    val duration = visual.animationDurationMillis.coerceAtMost(180)
    if (duration <= 0 || visual.lowPerformanceMode) {
        Box(modifier = modifier) { content() }
        return
    }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs.coerceAtMost(80).toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * offsetYDp * density
        }
    ) {
        content()
    }
}

/**
 * Atmospheric customizable Flux chat & screen wallpaper driven by LocalFluxVisualConfig.
 */
@Composable
fun FluxWallpaperBackground(modifier: Modifier = Modifier) {
    val visualConfig = LocalFluxVisualConfig.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val colors = remember(
        visualConfig.customColorsEnabled,
        visualConfig.customWallpaperTopHex,
        visualConfig.customWallpaperBottomHex,
        visualConfig.wallpaper,
        dark
    ) {
        if (visualConfig.customColorsEnabled &&
            visualConfig.customWallpaperTopHex != null &&
            visualConfig.customWallpaperBottomHex != null
        ) {
            val top = Color(visualConfig.customWallpaperTopHex.toInt())
            val bottom = Color(visualConfig.customWallpaperBottomHex.toInt())
            val mid = Color(
                red = (top.red + bottom.red) / 2f,
                green = (top.green + bottom.green) / 2f,
                blue = (top.blue + bottom.blue) / 2f,
                alpha = 1f
            )
            listOf(top, mid, bottom)
        } else if (dark) {
            visualConfig.wallpaper.darkColors
        } else {
            visualConfig.wallpaper.lightColors
        }
    }
    val fluxColors = LocalFluxColors.current
    val mintAccent = fluxColors.stripeMint
    val lavenderAccent = fluxColors.stripeLavender

    val lowPerf = visualConfig.lowPerformanceMode
    val ultraLite = visualConfig.isUltraLite
    val newBgColor = MaterialTheme.colorScheme.background
    val primaryGlow = MaterialTheme.colorScheme.primary
    if (visualConfig.isNewDesign && !visualConfig.customColorsEnabled) {
        if (ultraLite || lowPerf) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(newBgColor)
            )
        } else {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) {
                            onDrawBehind { }
                        } else {
                            val topGlowCenter = Offset(w * 0.22f, h * 0.12f)
                            val topGlowRadius = (w * 0.85f).coerceAtLeast(1f)
                            val topGlow = Brush.radialGradient(
                                colors = listOf(
                                    primaryGlow.copy(alpha = if (dark) 0.08f else 0.06f),
                                    Color.Transparent
                                ),
                                center = topGlowCenter,
                                radius = topGlowRadius
                            )
                            onDrawBehind {
                                drawRect(color = newBgColor)
                                drawCircle(brush = topGlow, radius = topGlowRadius, center = topGlowCenter)
                            }
                        }
                    }
            )
        }
        return
    }
    if (ultraLite) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.first())
        )
        return
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind { }
                } else if (lowPerf) {
                    val bgBrush = Brush.verticalGradient(colors = colors)
                    onDrawBehind {
                        drawRect(brush = bgBrush)
                    }
                } else {
                    val bgBrush = Brush.verticalGradient(colors = colors)
                    val mintCenter = Offset(w * 0.16f, h * 0.18f)
                    val mintRadius = (w * 0.72f).coerceAtLeast(1f)
                    val mintBrush = Brush.radialGradient(
                        colors = listOf(
                            mintAccent.copy(alpha = if (dark) 0.14f else 0.24f),
                            Color.Transparent
                        ),
                        center = mintCenter,
                        radius = mintRadius
                    )
                    val lavCenter = Offset(w * 0.86f, h * 0.76f)
                    val lavRadius = (w * 0.75f).coerceAtLeast(1f)
                    val lavBrush = Brush.radialGradient(
                        colors = listOf(
                            lavenderAccent.copy(alpha = if (dark) 0.15f else 0.24f),
                            Color.Transparent
                        ),
                        center = lavCenter,
                        radius = lavRadius
                    )
                    onDrawBehind {
                        drawRect(brush = bgBrush)
                        drawCircle(brush = mintBrush, radius = mintRadius, center = mintCenter)
                        drawCircle(brush = lavBrush, radius = lavRadius, center = lavCenter)
                    }
                }
            }
    )
}

/**
 * Clean luminous frosted top banner (crisp glass in Light Mode, subtle atmospheric tint in Dark Mode).
 */
@Composable
fun FluxPastelBanner(
    modifier: Modifier = Modifier,
    alphaScale: Float = 0.42f,
    content: @Composable () -> Unit
) {
    val fluxColors = LocalFluxColors.current
    val visualConfig = LocalFluxVisualConfig.current
    val surfaceBackdrop = MaterialTheme.colorScheme.surface
    val primaryTint = MaterialTheme.colorScheme.primary
    val dividerColor = MaterialTheme.colorScheme.outline
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val glassEnabled = visualConfig.effectiveGlassHeader
    val expressive = visualConfig.material3Expressive && !visualConfig.isUltraLite
    if (visualConfig.isNewDesign) {
        val newHeaderBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        val newLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.32f else 0.50f)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clipToBounds()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val lineY = h - 0.6.dp.toPx()
                    val strokePx = 0.75.dp.toPx()
                    onDrawBehind {
                        drawRect(color = newHeaderBg)
                        drawLine(
                            color = newLineColor,
                            start = Offset(0f, lineY),
                            end = Offset(w, lineY),
                            strokeWidth = strokePx
                        )
                    }
                }
        ) {
            content()
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind { }
                } else {
                    val vBrush = if (!glassEnabled) {
                        null
                    } else if (!dark) {
                        val a = alphaScale.coerceIn(0.32f, 0.96f)
                        Brush.verticalGradient(
                            0.0f to surfaceBackdrop.copy(alpha = 0.96f.coerceAtLeast(a)),
                            0.85f to surfaceBackdrop.copy(alpha = 0.92f),
                            1.0f to surfaceBackdrop.copy(alpha = 0.86f)
                        )
                    } else {
                        val a = alphaScale.coerceIn(0.18f, 0.88f)
                        Brush.verticalGradient(
                            0.0f to surfaceBackdrop.copy(alpha = (0.86f * a + 0.14f).coerceIn(0.55f, 0.92f)),
                            0.80f to surfaceBackdrop.copy(alpha = (0.72f * a + 0.12f).coerceIn(0.45f, 0.84f)),
                            1.0f to surfaceBackdrop.copy(alpha = 0.30f)
                        )
                    }
                    val hBrush = if (!glassEnabled) {
                        null
                    } else if (!dark) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                fluxColors.stripeMint.copy(alpha = if (expressive) 0.45f else 0.30f),
                                primaryTint.copy(alpha = 0.06f),
                                fluxColors.stripeLavender.copy(alpha = if (expressive) 0.45f else 0.30f)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                fluxColors.stripeMint.copy(alpha = 0.24f),
                                fluxColors.stripeLavender.copy(alpha = 0.24f)
                            )
                        )
                    }
                    val lineY = h - 0.8.dp.toPx()
                    val lineStroke = 1.dp.toPx()
                    val lineColor = dividerColor.copy(alpha = if (dark) 0.34f else 0.72f)
                    onDrawBehind {
                        if (vBrush == null) {
                            drawRect(color = surfaceBackdrop)
                        } else {
                            drawRect(brush = vBrush)
                            if (hBrush != null) drawRect(brush = hBrush)
                        }
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, lineY),
                            end = Offset(w, lineY),
                            strokeWidth = lineStroke
                        )
                    }
                }
            }
    ) {
        content()
    }
}

/**
 * Signature vertical edge-rail navigation bar ("Настройки" / "Чаты")
 * with unmistakably visible purple diagonal stripes in both Light and Dark themes.
 */
@Composable
fun FluxEdgeRail(
    label: String,
    isLeftEdge: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val railBase = if (dark) com.example.ui.theme.FluxRailBaseDark else com.example.ui.theme.FluxRailBaseLight
    val stripePrimary = if (dark) com.example.ui.theme.FluxRailPurpleDark else com.example.ui.theme.FluxRailPurpleLight
    val stripeSecondary = if (dark) Color(0xFF6B53CC) else com.example.ui.theme.FluxRailLavenderLight
    val accentBorder = if (dark) stripePrimary.copy(alpha = 0.55f) else stripePrimary.copy(alpha = 0.65f)
    val labelColor = if (dark) Color(0xFFE6DCFF) else Color(0xFF3E228F)

    Box(
        modifier = modifier
            .width(48.dp)
            .fillMaxHeight()
            .clipToBounds()
            .clickable(onClick = onClick)
            .drawWithCache {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) {
                    onDrawBehind { }
                } else {
                    val bgBrush = Brush.verticalGradient(
                        colors = listOf(
                            railBase,
                            stripeSecondary.copy(alpha = if (dark) 0.26f else 0.36f),
                            railBase
                        )
                    )
                    val step = 26.dp.toPx()
                    val strokeW = step * 0.42f
                    val slope = 0.85f
                    val pad = strokeW * 1.5f
                    val primaryStripeColor = stripePrimary.copy(alpha = if (dark) 0.34f else 0.36f)
                    val secondaryStripeColor = stripeSecondary.copy(alpha = if (dark) 0.22f else 0.26f)
                    val innerBorderX = if (isLeftEdge) w - 1.dp.toPx() else 1.dp.toPx()
                    val borderStroke = 1.6.dp.toPx()
                    // Phase-align stripes across the seam where Page 0's right rail (x = w) meets Page 1's left rail (x = 0).
                    // Line equation: Y(x) = y0 + slope * (phaseX + x) -> at seam, left side has phaseX=0, x=w => y0 + slope*w;
                    // right side has phaseX=w, x=0 => y0 + slope*w. Exact 0px continuity & identical stripe parity!
                    val phaseX = if (isLeftEdge) w else 0f
                    val kMin = kotlin.math.floor((-(slope * (w * 2f + pad)) - pad) / step).toInt() - 1
                    val kMax = kotlin.math.ceil((h + slope * (w + pad) + pad) / step).toInt() + 1
                    onDrawBehind {
                        drawRect(brush = bgBrush)
                        for (k in kMin..kMax) {
                            val y0 = k * step
                            val isPrimary = (k and 1) == 0
                            drawLine(
                                color = if (isPrimary) primaryStripeColor else secondaryStripeColor,
                                start = Offset(-pad, y0 + slope * (phaseX - pad)),
                                end = Offset(w + pad, y0 + slope * (phaseX + w + pad)),
                                strokeWidth = strokeW,
                                cap = StrokeCap.Butt
                            )
                        }
                        drawLine(
                            color = accentBorder,
                            start = Offset(innerBorderX, 0f),
                            end = Offset(innerBorderX, h),
                            strokeWidth = borderStroke
                        )
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    rotationZ = if (isLeftEdge) -90f else 90f
                }
                .requiredWidth(260.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val AVATAR_WHITESPACE_REGEX = Regex("\\s+")
private val AVATAR_BG_PALETTE = listOf(
    Color(0xFF4F8FF7),
    Color(0xFF45B592),
    Color(0xFF7D6DF0),
    Color(0xFFE08C6D),
    Color(0xFF4EAEC4),
    Color(0xFFB578C9)
)

@Composable
fun FluxAvatar(
    title: String,
    localPath: String?,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    hasUnreadStory: Boolean = false,
    isSavedMessages: Boolean = false,
    modifier: Modifier = Modifier
) {
    val fluxColors = LocalFluxColors.current
    val (initials, isEmojiInitial) = remember(title) {
        extractAvatarInitialsOrEmoji(title)
    }
    val fallbackBg = AVATAR_BG_PALETTE[(title.hashCode() and Int.MAX_VALUE) % AVATAR_BG_PALETTE.size]

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        val ringModifier = if (hasUnreadStory) {
            Modifier
                .fillMaxSize()
                .border(
                    width = 2.5.dp,
                    brush = Brush.linearGradient(
                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                    ),
                    shape = CircleShape
                )
                .padding(3.dp)
        } else {
            Modifier.fillMaxSize()
        }

        val savedTelegramBlueBrush = remember {
            Brush.linearGradient(
                listOf(Color(0xFF4CA8F5), Color(0xFF2481CC))
            )
        }
        val isNewDesign = LocalFluxVisualConfig.current.isNewDesign
        val gradientBrush = remember(title) { fluxAvatarGradientBrush(title) }
        val baseModifier = when {
            isSavedMessages -> ringModifier
                .clip(CircleShape)
                .background(savedTelegramBlueBrush)
            isNewDesign -> ringModifier
                .clip(CircleShape)
                .background(gradientBrush)
            else -> ringModifier
                .clip(CircleShape)
                .background(fallbackBg)
        }
        Box(
            modifier = baseModifier,
            contentAlignment = Alignment.Center
        ) {
            val context = LocalContext.current
            val density = LocalDensity.current
            val isUltraLite = LocalFluxVisualConfig.current.isUltraLite
            val px = remember(size, density, isUltraLite) {
                val raw = with(density) { size.roundToPx() }
                if (isUltraLite) raw.coerceIn(48, 96) else raw.coerceIn(48, 256)
            }
            val resolvedAvatarModel: Any? = remember(localPath) {
                when {
                    localPath.isNullOrBlank() -> null
                    localPath.startsWith("http", ignoreCase = true) -> localPath
                    else -> File(localPath).takeIf { it.exists() }
                }
            }
            when {
                isSavedMessages && resolvedAvatarModel == null -> {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.50f)
                    )
                }
                resolvedAvatarModel != null -> {
                    val avatarCacheKey = remember(resolvedAvatarModel, px, isUltraLite) {
                        fluxCanonicalImageCacheKey(resolvedAvatarModel, "av_${px}_${if (isUltraLite) 1 else 0}")
                    }
                    val avatarDiskKey = remember(resolvedAvatarModel) {
                        fluxCanonicalImageCacheKey(resolvedAvatarModel)
                    }
                    val avatarRequest = remember(avatarCacheKey) {
                        ImageRequest.Builder(context)
                            .data(resolvedAvatarModel)
                            .size(Size(px, px))
                            .memoryCacheKey(avatarCacheKey)
                            .diskCacheKey(avatarDiskKey)
                            .placeholderMemoryCacheKey(coil.memory.MemoryCache.Key(avatarCacheKey))
                            .allowRgb565(isUltraLite)
                            .crossfade(false)
                            .build()
                    }
                    Image(
                        painter = rememberAsyncImagePainter(model = avatarRequest),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    if (isEmojiInitial) {
                        AppleEmojiIcon(
                            emoji = initials,
                            size = size * 0.56f,
                            contentDescription = title
                        )
                    } else {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = (size.value * 0.36f).sp
                        )
                    }
                }
            }
        }

        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.28f).coerceAtLeast(11.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(fluxColors.onlineDot)
                )
            }
        }
    }
}

@Composable
fun FluxSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = FluxIcons.Search,
                contentDescription = placeholder,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = FluxIcons.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TypingDotsIndicator(
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "typing")
    val offsets = (0..2).map { index ->
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -4f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(
                    durationMillis = 420,
                    delayMillis = index * 140
                ),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ),
            label = "dot_$index"
        )
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        offsets.forEach { anim ->
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .graphicsLayer { translationY = anim.value }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
