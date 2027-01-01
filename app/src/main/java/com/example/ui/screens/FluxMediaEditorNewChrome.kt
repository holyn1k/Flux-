package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal val EditorPanelColor = Color(0xFF0A0A0A)
internal val EditorDrawPanelColor = Color(0xFF101010)
internal val EditorBarColor = Color(0xFF1E1E1E)

internal val PenWheelColors = listOf(
    Color(0xFFFF3B30),
    Color(0xFFFF9500),
    Color(0xFFFFCC00),
    Color(0xFF34C759),
    Color(0xFF00C7BE),
    Color(0xFF007AFF),
    Color(0xFFAF52DE),
    Color(0xFFFF2D55),
    Color(0xFFFF3B30)
)

@Composable
internal fun EditorPreviewTopBar(
    title: String,
    subtitle: String? = null,
    selectionOrder: Int? = null,
    onBack: () -> Unit,
    trailingExtra: (@Composable () -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("editor_close_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Назад",
                tint = Color.White
            )
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailingExtra?.invoke()
        if (selectionOrder != null) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (selectionOrder > 0) cs.primary else Color.Black.copy(alpha = 0.35f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selectionOrder > 0) {
                    Text(
                        text = selectionOrder.toString(),
                        color = cs.onPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Rounded 28.dp dark caption pill with 22-dash CountBadge matching original PreviewChrome.
 */
@Composable
internal fun EditorPreviewCaptionField(
    caption: String,
    onCaptionChange: (String) -> Unit,
    itemCount: Int,
    placeholder: String = "Добавить подпись…",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(50.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(EditorBarColor)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (caption.isEmpty()) {
                Text(
                    text = placeholder,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = caption,
                onValueChange = onCaptionChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_caption_input")
            )
        }
        DashedCountBadge(count = itemCount.coerceAtLeast(1))
    }
}

@Composable
internal fun DashedCountBadge(count: Int) {
    Box(
        modifier = Modifier.size(34.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(30.dp)) {
            val dashes = 22
            val sweep = 360f / dashes
            val dashAngle = sweep * 0.52f
            val strokePx = 1.6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            for (i in 0 until dashes) {
                drawArc(
                    color = Color.White.copy(alpha = 0.82f),
                    startAngle = -90f + i * sweep,
                    sweepAngle = dashAngle,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = count.toString(),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * 52.dp rounded pill toolbar in EditorBar (#1E1E1E) + 52.dp circular accent Send/Check button.
 */
@Composable
internal fun EditorPreviewToolbar(
    hasCropEdits: Boolean,
    hasDrawEdits: Boolean,
    hasAdjustEdits: Boolean,
    hasSpoiler: Boolean,
    isProcessing: Boolean,
    isConfirmCheck: Boolean = false,
    qualityLabel: String? = null,
    onCropClick: () -> Unit,
    onDrawClick: () -> Unit,
    onThirdActionClick: () -> Unit,
    onAdjustClick: () -> Unit,
    onSendClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(EditorBarColor)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            EditorToolbarIcon(
                icon = Icons.Rounded.CropRotate,
                contentDescription = "Обрезать",
                highlighted = hasCropEdits,
                onClick = onCropClick,
                modifier = Modifier.testTag("editor_tool_crop")
            )
            EditorToolbarIcon(
                icon = Icons.Rounded.Brush,
                contentDescription = "Рисовать",
                highlighted = hasDrawEdits,
                onClick = onDrawClick,
                modifier = Modifier.testTag("editor_tool_draw")
            )
            if (qualityLabel != null) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onThirdActionClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("editor_tool_quality"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = qualityLabel,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 10.sp
                        )
                        Icon(
                            imageVector = Icons.Rounded.Hd,
                            contentDescription = "Качество видео",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                EditorToolbarIcon(
                    icon = if (hasSpoiler) Icons.Rounded.HideImage else Icons.Rounded.Visibility,
                    contentDescription = if (hasSpoiler) "Убрать спойлер" else "Спойлер",
                    highlighted = hasSpoiler,
                    onClick = onThirdActionClick,
                    modifier = Modifier.testTag("editor_spoiler_toggle")
                )
            }
            EditorToolbarIcon(
                icon = Icons.Rounded.Tune,
                contentDescription = "Коррекция",
                highlighted = hasAdjustEdits,
                onClick = onAdjustClick,
                modifier = Modifier.testTag("editor_tool_adjust")
            )
        }

        Surface(
            onClick = onSendClick,
            enabled = !isProcessing,
            shape = CircleShape,
            color = cs.primary,
            contentColor = cs.onPrimary,
            modifier = Modifier
                .size(52.dp)
                .testTag("editor_send_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        color = cs.onPrimary,
                        strokeWidth = 2.4.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isConfirmCheck) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = if (isConfirmCheck) "Готово" else "Отправить",
                        tint = cs.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorToolbarIcon(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    IconButton(onClick = onClick, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (highlighted) cs.primary else Color.White,
                modifier = Modifier.size(23.dp)
            )
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(cs.primary)
                )
            }
        }
    }
}

/**
 * Interactive +/-45 degree horizontal StraightenRuler matching original CropChrome.
 */
@Composable
internal fun EditorStraightenRuler(
    angleDegrees: Float,
    onAngleChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "${if (abs(angleDegrees) < 0.25f) "0" else String.format("%.1f", angleDegrees)}°",
            color = if (abs(angleDegrees) > 0.25f) accent else Color.White.copy(alpha = 0.72f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            fontStyle = FontStyle.Italic
        )
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(angleDegrees) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val next = (angleDegrees - dragAmount * 0.22f).coerceIn(-45f, 45f)
                        onAngleChange(next)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onAngleChange(0f) })
                }
        ) {
            val centerX = size.width / 2f
            val pxPerDeg = size.width / 64f
            for (deg in -45..45 step 2) {
                val x = centerX + (deg - angleDegrees) * pxPerDeg
                if (x < 8f || x > size.width - 8f) continue
                val distRatio = (abs(x - centerX) / (size.width / 2f)).coerceIn(0f, 1f)
                val alpha = (1f - distRatio * 0.85f).coerceIn(0.15f, 1f)
                val isMajor = deg % 10 == 0
                val tickH = if (isMajor) size.height * 0.52f else size.height * 0.28f
                drawLine(
                    color = Color.White.copy(alpha = alpha * if (isMajor) 0.9f else 0.55f),
                    start = Offset(x, size.height - tickH),
                    end = Offset(x, size.height),
                    strokeWidth = if (isMajor) 2.2f else 1.4f,
                    cap = StrokeCap.Round
                )
            }
            // Accent center needle
            drawLine(
                color = accent,
                start = Offset(centerX, 2f),
                end = Offset(centerX, size.height),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Slim white 2.dp track / 7.dp thumb slider matching original EditorSlider.
 */
@Composable
internal fun EditorSlimSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    centeredOrigin: Float? = null
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(valueRange) {
                detectTapGestures { pos ->
                    val f = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * span)
                }
            }
            .pointerInput(valueRange) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + f * span)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            val cy = size.height / 2f
            val trackH = 2.dp.toPx()
            val thumbR = 7.dp.toPx()
            val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val thumbX = thumbR + fraction * usableW

            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(thumbR, cy),
                end = Offset(size.width - thumbR, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round
            )

            val originFrac = if (centeredOrigin != null) {
                ((centeredOrigin - valueRange.start) / span).coerceIn(0f, 1f)
            } else 0f
            val originX = thumbR + originFrac * usableW

            drawLine(
                color = Color.White,
                start = Offset(originX, cy),
                end = Offset(thumbX, cy),
                strokeWidth = trackH,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White,
                radius = thumbR,
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
internal fun PenWheelColorButton(
    selectedColor: Color,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(34.dp)) {
            drawCircle(
                brush = Brush.sweepGradient(PenWheelColors),
                style = Stroke(width = if (expanded) 3.5.dp.toPx() else 2.5.dp.toPx())
            )
            drawCircle(
                color = selectedColor,
                radius = size.minDimension * 0.34f
            )
        }
    }
}

/**
 * Expandable HSV saturation/value square + rainbow hue strip matching original ColorPickerPanel.
 */
@Composable
internal fun EditorHsvColorPickerPanel(
    color: Color,
    onColorChange: (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    val initHsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1].coerceIn(0f, 1f)) }
    var value by remember { mutableFloatStateOf(initHsv[2].coerceIn(0f, 1f)) }

    fun emit() {
        onColorChange(Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 132.dp Saturation / Value square
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        sat = (p.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        value = (1f - p.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        emit()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        sat = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        value = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        emit()
                    }
                }
        ) {
            val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, hueColor)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val cx = sat * size.width
            val cy = (1f - value) * size.height
            drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.5.dp.toPx()))
            drawCircle(color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))), radius = 6.5.dp.toPx(), center = Offset(cx, cy))
        }

        // 22.dp Rainbow Hue Strip
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        hue = ((p.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                        emit()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        hue = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                        emit()
                    }
                }
        ) {
            drawRoundRect(
                brush = Brush.horizontalGradient(PenWheelColors),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
            val hx = (hue / 360f).coerceIn(0f, 1f) * size.width
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = Offset(hx.coerceIn(10.dp.toPx(), size.width - 10.dp.toPx()), size.height / 2f),
                style = Stroke(2.5.dp.toPx())
            )
        }
    }
}
