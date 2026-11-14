package com.example.ui.components

import androidx.compose.animation.core.animateFloat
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.RubikFontFamily
import java.io.File
import kotlin.math.abs

/**
 * Custom Canvas rendering of the hand-sketched "flux" icon:
 * Rounded square with diagonal mint/lavender/sky pastel stripes and bold speech bubble containing "flux".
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
            .clip(RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val corner = w * 0.28f

            // Diagonal soft pastel stripe gradient matching the user's sketch
            val stripeBrush = Brush.linearGradient(
                0.0f to fluxColors.stripeMint,
                0.25f to fluxColors.stripeLavender,
                0.50f to fluxColors.stripeSky,
                0.75f to fluxColors.stripeMint,
                1.0f to fluxColors.stripeLavender,
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
            drawRoundRect(
                brush = stripeBrush,
                cornerRadius = CornerRadius(corner, corner)
            )

            // Subtle diagonal marker-stroke bands clipped cleanly inside icon bounds
            val bandWidth = w * 0.14f
            clipRect {
                for (i in -3..8) {
                    val startX = i * bandWidth * 1.4f
                    drawLine(
                        color = if (i % 2 == 0) fluxColors.stripeMint.copy(alpha = 0.45f)
                        else fluxColors.stripeLavender.copy(alpha = 0.45f),
                        start = Offset(startX - bandWidth, h + bandWidth),
                        end = Offset(startX + w * 0.65f + bandWidth, -bandWidth),
                        strokeWidth = bandWidth * 0.55f
                    )
                }
            }

            // Outer squircle border
            val borderStroke = (w * 0.045f).coerceAtLeast(2f)
            drawRoundRect(
                color = strokeColor,
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = borderStroke)
            )

            // Speech bubble path inside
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
 * Diagonal pastel mint & lavender header strip inspired directly by Sketch 1 ("Чаты и сообщества").
 */
@Composable
fun FluxPastelBanner(
    modifier: Modifier = Modifier,
    alphaScale: Float = 0.52f,
    content: @Composable () -> Unit
) {
    val fluxColors = LocalFluxColors.current
    val surfaceBackdrop = MaterialTheme.colorScheme.background
    val dividerColor = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val a = alphaScale.coerceIn(0.15f, 1.0f)
            clipRect {
                drawRect(
                    color = surfaceBackdrop.copy(alpha = (0.78f * a + 0.14f).coerceIn(0f, 0.90f))
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            fluxColors.stripeMint.copy(alpha = (0.20f * a).coerceAtMost(0.36f)),
                            fluxColors.stripeLavender.copy(alpha = (0.18f * a).coerceAtMost(0.34f)),
                            fluxColors.stripeSky.copy(alpha = (0.20f * a).coerceAtMost(0.36f))
                        )
                    )
                )
                val step = 30.dp.toPx()
                val strokeW = step * 0.36f
                val pad = strokeW * 1.6f
                var x = -h - pad
                var idx = 0
                while (x < w + h + pad) {
                    drawLine(
                        color = if (idx % 2 == 0) fluxColors.stripeMint.copy(alpha = (0.16f * a).coerceAtMost(0.32f))
                        else fluxColors.stripeLavender.copy(alpha = (0.16f * a).coerceAtMost(0.32f)),
                        start = Offset(x, h + pad),
                        end = Offset(x + h * 0.92f + pad, -pad),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Butt
                    )
                    x += step
                    idx++
                }
                drawLine(
                    color = dividerColor.copy(alpha = 0.18f),
                    start = Offset(0f, h - 0.5.dp.toPx()),
                    end = Offset(w, h - 0.5.dp.toPx()),
                    strokeWidth = 0.75.dp.toPx()
                )
            }
        }
        content()
    }
}

/**
 * Signature vertical edge-rail navigation bar from Sketches 1 & 4:
 * - On Chats screen (right edge): "Настройки"
 * - On Settings screen (left edge): "Чаты и сообщества"
 */
@Composable
fun FluxEdgeRail(
    label: String,
    isLeftEdge: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val fluxColors = LocalFluxColors.current
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)

    Box(
        modifier = modifier
            .width(48.dp)
            .fillMaxHeight()
            .clipToBounds()
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            clipRect {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            fluxColors.stripeMint.copy(alpha = 0.48f),
                            fluxColors.stripeLavender.copy(alpha = 0.48f),
                            fluxColors.stripeMint.copy(alpha = 0.48f)
                        )
                    )
                )
                val step = 28.dp.toPx()
                val strokeW = step * 0.48f
                val pad = strokeW * 1.6f
                var y = -w - pad
                var idx = 0
                while (y < h + w + pad) {
                    drawLine(
                        color = if (idx % 2 == 0) fluxColors.stripeMint.copy(alpha = 0.56f)
                        else fluxColors.stripeLavender.copy(alpha = 0.56f),
                        start = Offset(-pad, y - pad * 0.5f),
                        end = Offset(w + pad, y + w * 0.85f + pad * 0.5f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Butt
                    )
                    y += step
                    idx++
                }
                val lineX = if (isLeftEdge) w - 0.8.dp.toPx() else 0.8.dp.toPx()
                drawLine(
                    color = borderColor,
                    start = Offset(lineX, 0f),
                    end = Offset(lineX, h),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
        }

        // Rotated vertical label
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
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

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
    val initials = title
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "F" }

    val bgPalette = listOf(
        Color(0xFF7AC99B),
        Color(0xFFA78CE0),
        Color(0xFF69B5DC),
        Color(0xFFE0977A),
        Color(0xFF68BEB0),
        Color(0xFFC289CA)
    )
    val fallbackBg = bgPalette[abs(title.hashCode()) % bgPalette.size]

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        val ringModifier = if (hasUnreadStory) {
            Modifier
                .fillMaxSize()
                .border(
                    width = 2.5.dp,
                    brush = Brush.linearGradient(
                        listOf(fluxColors.stripeMint, MaterialTheme.colorScheme.secondary)
                    ),
                    shape = CircleShape
                )
                .padding(3.dp)
        } else {
            Modifier.fillMaxSize()
        }

        Box(
            modifier = ringModifier
                .clip(CircleShape)
                .background(if (isSavedMessages) MaterialTheme.colorScheme.primary else fallbackBg),
            contentAlignment = Alignment.Center
        ) {
            when {
                isSavedMessages -> {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(size * 0.48f)
                    )
                }
                !localPath.isNullOrBlank() && File(localPath).exists() -> {
                    Image(
                        painter = rememberAsyncImagePainter(model = File(localPath)),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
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

/**
 * Pill-shaped outlined search bar matching Sketches 1 & 2.
 */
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
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = placeholder,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        imageVector = Icons.Rounded.Close,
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

@Composable
fun GiftSparkleOverlay(
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "sparkle")
    val pulse = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(1300),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "sparkle_alpha"
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stars = listOf(
            Offset(w * 0.14f, h * 0.22f) to 5.dp.toPx(),
            Offset(w * 0.86f, h * 0.18f) to 6.dp.toPx(),
            Offset(w * 0.22f, h * 0.82f) to 4.dp.toPx(),
            Offset(w * 0.80f, h * 0.78f) to 5.5.dp.toPx()
        )
        stars.forEachIndexed { i, (center, r) ->
            val alpha = if (i % 2 == 0) pulse.value else 1.15f - pulse.value
            val c = tint.copy(alpha = alpha.coerceIn(0.15f, 0.9f))
            drawLine(c, Offset(center.x - r, center.y), Offset(center.x + r, center.y), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            drawLine(c, Offset(center.x, center.y - r), Offset(center.x, center.y + r), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

