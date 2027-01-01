package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.SimpleColorFilter
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.example.ui.theme.LocalFluxVisualConfig
import com.example.ui.theme.RubikFontFamily
import com.example.ui.theme.UnboundedFontFamily
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

val FluxNavEaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Exact 7 vertical gradient fills for avatars without photos from AvatarFill.kt.
 */
private val FLUX_AVATAR_GRADIENTS = listOf(
    listOf(Color(0xFFFF845E), Color(0xFFD45246)),
    listOf(Color(0xFFFEBB5B), Color(0xFFF68136)),
    listOf(Color(0xFFB694F9), Color(0xFF6C61DF)),
    listOf(Color(0xFF9AD164), Color(0xFF46BA43)),
    listOf(Color(0xFF5BCBE3), Color(0xFF359AD4)),
    listOf(Color(0xFF5CAFFA), Color(0xFF408ACF)),
    listOf(Color(0xFFFF8AAC), Color(0xFFD95574))
)

fun fluxAvatarGradientBrush(seed: String): Brush {
    val idx = (seed.hashCode() and Int.MAX_VALUE) % FLUX_AVATAR_GRADIENTS.size
    return Brush.verticalGradient(FLUX_AVATAR_GRADIENTS[idx])
}

/**
 * Material 3 Expressive 8-lobed scalloped cookie shape used for the morphing Send action button.
 */
class FluxScallopCookieShape(
    private val lobes: Int = 8,
    private val amplitudeFraction: Float = 0.085f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = min(cx, cy) * (1f - amplitudeFraction)
        val amp = min(cx, cy) * amplitudeFraction
        val steps = 96
        val path = Path()
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val r = baseR + amp * cos(lobes * theta).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Clean underline TabPill from the original Chats/Calls design (no heavy box background).
 */
@Composable
fun FluxUnderlineTabPill(
    label: String,
    count: Int = 0,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val textColor by animateColorAsState(
        targetValue = if (selected) cs.primary else cs.onSurfaceVariant,
        animationSpec = tween(160),
        label = "tab_pill_text"
    )
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (count > 0) {
                Surface(
                    shape = CircleShape,
                    color = if (selected) cs.primary else cs.surfaceContainerHighest,
                    modifier = Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 20.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (count > 99) "99+" else count.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Visible
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 28.dp else 0.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(if (selected) cs.primary else Color.Transparent)
        )
    }
}

/**
 * Signature tonal pill container from the new Flux design.
 */
@Composable
fun FluxPill(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    radius: Dp = 28.dp,
    shadowElevation: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(radius),
        color = color,
        shadowElevation = shadowElevation
    ) {
        Box(content = content)
    }
}

/**
 * Clean 64.dp top header bar with display font title, optional back icon and trailing actions.
 */
@Composable
fun FluxTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(64.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("flux_top_bar_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Назад",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = UnboundedFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 21.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = actions
        )
    }
}

/**
 * One-shot Lottie asset icon (from app/src/main/assets/lottie/) tinted with [tint].
 * Plays once whenever [playTrigger] increments; stays crisp on its resting frame otherwise.
 */
@Composable
fun FluxAnimatedLottieIcon(
    assetPath: String,
    tint: Color,
    playTrigger: Int,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val composition by rememberLottieComposition(LottieCompositionSpec.Asset(assetPath))
    var playing by remember { mutableStateOf(false) }
    var lastTrigger by remember { mutableIntStateOf(playTrigger) }

    LaunchedEffect(playTrigger) {
        if (playTrigger != lastTrigger) {
            lastTrigger = playTrigger
            playing = true
        }
    }

    val progress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = playing,
        iterations = 1,
        restartOnPlay = true
    )

    LaunchedEffect(progress, playing) {
        if (playing && progress >= 0.99f) {
            playing = false
        }
    }

    val dynamicProps = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR_FILTER,
            value = SimpleColorFilter(tint.toArgb()),
            keyPath = arrayOf("**")
        )
    )

    LottieAnimation(
        composition = composition,
        progress = { if (playing) progress else 0f },
        dynamicProperties = dynamicProps,
        modifier = modifier.size(size)
    )
}

/**
 * Morphing Lottie composer action button: transitions seamlessly between Mic, VideoCam, and Send
 * using the 6 bundled Lottie morph assets.
 */
enum class FluxComposerActionMode {
    MIC, VIDEOCAM, SEND
}

@Composable
fun FluxComposerMorphIcon(
    mode: FluxComposerActionMode,
    tint: Color,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    var prevMode by remember { mutableStateOf(mode) }
    var activeAsset by remember { mutableStateOf("lottie/ic_send_to_mic.json") }
    var playCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(mode) {
        if (mode != prevMode) {
            activeAsset = when (prevMode to mode) {
                FluxComposerActionMode.MIC to FluxComposerActionMode.SEND -> "lottie/ic_mic_to_send.json"
                FluxComposerActionMode.SEND to FluxComposerActionMode.MIC -> "lottie/ic_send_to_mic.json"
                FluxComposerActionMode.MIC to FluxComposerActionMode.VIDEOCAM -> "lottie/ic_mic_to_videocam.json"
                FluxComposerActionMode.VIDEOCAM to FluxComposerActionMode.MIC -> "lottie/ic_videocam_to_mic.json"
                FluxComposerActionMode.SEND to FluxComposerActionMode.VIDEOCAM -> "lottie/ic_send_to_videocam.json"
                FluxComposerActionMode.VIDEOCAM to FluxComposerActionMode.SEND -> "lottie/ic_videocam_to_send.json"
                else -> "lottie/ic_send_to_mic.json"
            }
            prevMode = mode
            playCount += 1
        }
    }

    val restAsset = when (mode) {
        FluxComposerActionMode.MIC -> "lottie/ic_send_to_mic.json"
        FluxComposerActionMode.VIDEOCAM -> "lottie/ic_mic_to_videocam.json"
        FluxComposerActionMode.SEND -> "lottie/ic_mic_to_send.json"
    }
    val effectiveAsset = if (playCount == 0) restAsset else activeAsset
    val composition by rememberLottieComposition(LottieCompositionSpec.Asset(effectiveAsset))
    val animProgress by animateLottieCompositionAsState(
        composition = composition,
        isPlaying = playCount > 0,
        iterations = 1,
        restartOnPlay = true
    )

    val dynamicProps = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(
            property = LottieProperty.COLOR_FILTER,
            value = SimpleColorFilter(tint.toArgb()),
            keyPath = arrayOf("**")
        )
    )

    LottieAnimation(
        composition = composition,
        progress = { if (playCount == 0) 1f else animProgress },
        dynamicProperties = dynamicProps,
        modifier = modifier.size(size)
    )
}

/**
 * Grouped settings card (RoundedCornerShape(20.dp), surfaceContainerHigh) from the new Flux design.
 */
@Composable
fun FluxSettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(content = content)
    }
}

@Composable
fun FluxSettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 58.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    )
}

@Composable
fun FluxSettingsNavTile(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badge: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
    testTag: String? = null,
    extraSubtitle: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 20.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            extraSubtitle?.invoke()
        }
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun FluxSettingsToggleTile(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Animated sliding segmented pill selector from the new Flux design.
 */
@Composable
fun <T> FluxSegmentedPillToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "segmented"
) {
    val selectedIdx = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    var trackWidthPx by remember { mutableIntStateOf(0) }
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIdx.toFloat(),
        animationSpec = tween(260, easing = FluxNavEaseOutQuint),
        label = "segmented_pill"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .onSizeChanged { trackWidthPx = it.width }
        ) {
            if (options.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth(1f / options.size.toFloat())
                        .fillMaxHeight()
                        .graphicsLayer {
                            val segW = if (trackWidthPx > 0) trackWidthPx / options.size.toFloat() else size.width
                            translationX = segW * animatedIndex
                        }
                ) {}
            }
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { idx, (value, label) ->
                    val isSel = idx == selectedIdx
                    val textColor by animateColorAsState(
                        targetValue = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "seg_text_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(value) }
                            .testTag("${testTagPrefix}_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive HSV Color Wheel picker from the new Flux design.
 */
@Composable
fun FluxColorWheelPicker(
    color: Color,
    onColorChange: (Color) -> Unit,
    modifier: Modifier = Modifier,
    wheelSize: Dp = 188.dp
) {
    val initialHsv = remember(color) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.25f)) }

    LaunchedEffect(color) {
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
        hue = hsv[0]
        sat = hsv[1]
        brightness = hsv[2].coerceAtLeast(0.25f)
    }

    fun emit() {
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, brightness))
        onColorChange(Color(argb))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(wheelSize)
                .pointerInput(Unit) {
                    fun updateFromOffset(pos: Offset) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxR = min(cx, cy).coerceAtLeast(1f)
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val dist = hypot(dx, dy)
                        val angleDeg = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                        hue = angleDeg.toFloat()
                        sat = (dist / maxR).coerceIn(0f, 1f)
                        emit()
                    }
                    detectTapGestures { updateFromOffset(it) }
                }
                .pointerInput(Unit) {
                    fun updateFromOffset(pos: Offset) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val maxR = min(cx, cy).coerceAtLeast(1f)
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val dist = hypot(dx, dy)
                        val angleDeg = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                        hue = angleDeg.toFloat()
                        sat = (dist / maxR).coerceIn(0f, 1f)
                        emit()
                    }
                    detectDragGestures { change, _ ->
                        change.consume()
                        updateFromOffset(change.position)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                val sweep = Brush.sweepGradient(
                    colors = listOf(
                        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                    ),
                    center = center
                )
                drawCircle(brush = sweep, radius = radius, center = center)
                val radial = Brush.radialGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    center = center,
                    radius = radius
                )
                drawCircle(brush = radial, radius = radius, center = center)
                if (brightness < 1f) {
                    drawCircle(
                        color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.85f)),
                        radius = radius,
                        center = center
                    )
                }
                // Selector thumb
                val rad = Math.toRadians(hue.toDouble())
                val tx = center.x + (cos(rad) * sat * radius).toFloat()
                val ty = center.y + (sin(rad) * sat * radius).toFloat()
                val thumbColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, brightness)))
                drawCircle(color = Color.White, radius = 12.dp.toPx(), center = Offset(tx, ty))
                drawCircle(color = thumbColor, radius = 9.dp.toPx(), center = Offset(tx, ty))
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Яркость",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = brightness,
                onValueChange = {
                    brightness = it
                    emit()
                },
                valueRange = 0.22f..1f,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Animated vector status ticks (single check -> double check) from the new Flux design.
 */
@Composable
fun FluxStatusTicks(
    isRead: Boolean,
    tint: Color,
    size: Dp = 16.dp,
    modifier: Modifier = Modifier
) {
    val secondTickProgress by animateFloatAsState(
        targetValue = if (isRead) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "flux_status_ticks"
    )
    Canvas(modifier = modifier.size(width = size * 1.25f, height = size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(
            width = (h * 0.11f).coerceAtLeast(1.4.dp.toPx()),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        // First check
        val p1 = Path().apply {
            moveTo(w * 0.08f, h * 0.56f)
            lineTo(w * 0.30f, h * 0.78f)
            lineTo(w * 0.68f, h * 0.24f)
        }
        drawPath(p1, color = tint, style = stroke)

        // Second check animates in when read
        if (secondTickProgress > 0.01f) {
            val p2 = Path().apply {
                moveTo(w * 0.44f, h * 0.70f)
                lineTo(w * 0.52f, h * 0.78f)
                lineTo(w * 0.92f, h * 0.24f)
            }
            val measure = PathMeasure()
            measure.setPath(p2, false)
            val partial = Path()
            measure.getSegment(0f, measure.length * secondTickProgress, partial, true)
            drawPath(partial, color = tint, style = stroke)
        }
    }
}

/**
 * Animated spinning sending clock from the new Flux design.
 */
@Composable
fun FluxSendingClock(
    tint: Color,
    size: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val visual = LocalFluxVisualConfig.current
    val transition = rememberInfiniteTransition(label = "sending_clock")
    val minuteAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (visual.isUltraLite) 4000 else 1400, easing = LinearEasing)
        ),
        label = "clock_min"
    )
    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val strokePx = (r * 0.18f).coerceAtLeast(1.2.dp.toPx())
        drawCircle(color = tint, radius = r - strokePx, center = c, style = Stroke(width = strokePx))
        val radMin = Math.toRadians((minuteAngle - 90f).toDouble())
        val radHour = Math.toRadians(((minuteAngle / 6f) - 90f).toDouble())
        drawLine(
            color = tint,
            start = c,
            end = Offset(c.x + (cos(radMin) * r * 0.58f).toFloat(), c.y + (sin(radMin) * r * 0.58f).toFloat()),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = c,
            end = Offset(c.x + (cos(radHour) * r * 0.36f).toFloat(), c.y + (sin(radHour) * r * 0.36f).toFloat()),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Drifting particle cloud spoiler modifier (used for phone numbers & hidden spoilers),
 * ported from the new Flux design. Tapping reveals content smoothly.
 */
fun Modifier.fluxSpoiler(
    revealed: Boolean,
    particleColor: Color,
    onRevealClick: (() -> Unit)? = null
): Modifier = composed {
    val visual = LocalFluxVisualConfig.current
    val revealProgress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(if (visual.isUltraLite) 0 else 280, easing = FastOutSlowInEasing),
        label = "spoiler_reveal"
    )
    val transition = rememberInfiniteTransition(label = "spoiler_particles")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spoiler_phase"
    )

    val clickMod = if (onRevealClick != null) {
        Modifier.clickable { onRevealClick() }
    } else {
        Modifier
    }

    this
        .then(clickMod)
        .drawWithContent {
            if (revealProgress > 0.05f) {
                drawContent()
            }
            val cloudAlpha = (1f - revealProgress).coerceIn(0f, 1f)
            if (cloudAlpha > 0.01f && size.width > 1f && size.height > 1f) {
                val count = ((size.width * size.height) / 140f).toInt().coerceIn(18, 72)
                for (i in 0 until count) {
                    val seedA = ((i * 73 + 19) % 97) / 97f
                    val seedB = ((i * 41 + 7) % 89) / 89f
                    val speed = 0.6f + (i % 5) * 0.18f
                    val xFrac = (seedA + phase * speed * 0.35f) % 1f
                    val yFrac = (seedB + sin((phase * 2f * PI + i).toDouble()).toFloat() * 0.09f).coerceIn(0.08f, 0.92f)
                    val twinkle = (0.45f + 0.55f * sin((phase * 2f * PI + i * 1.7).toDouble()).toFloat()).coerceIn(0.2f, 1f)
                    val radius = (1.1f + (i % 3) * 0.55f).dp.toPx()
                    drawCircle(
                        color = particleColor.copy(alpha = cloudAlpha * twinkle * 0.85f),
                        radius = radius,
                        center = Offset(xFrac * size.width, yFrac * size.height)
                    )
                }
            }
        }
}

/**
 * Floating "scroll to bottom" pill button with unseen message counter badge from the new Flux design.
 */
@Composable
fun FluxPageDownButton(
    visible: Boolean,
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.82f) + slideInVertically { it / 2 },
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.82f) + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .padding(top = if (unreadCount > 0) 10.dp else 0.dp)
                    .size(48.dp)
                    .testTag("chat_page_down_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Вниз",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            if (unreadCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .height(20.dp)
                        .widthIn(min = 20.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Animated chat skeleton shimmer while messages load.
 */
@Composable
fun FluxChatLoadingShimmer(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "chat_shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "shimmer_alpha"
    )
    val bubbleColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        listOf(
            false to 0.64f,
            true to 0.52f,
            false to 0.74f,
            true to 0.44f,
            false to 0.58f
        ).forEach { (isRight, frac) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isRight) Arrangement.End else Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .height(48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bubbleColor)
                )
            }
        }
    }
}
