package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.RubikFontFamily
import kotlin.math.roundToInt

/**
 * Material 3 Expressive visual tokens for Photo, Video, and Story editors.
 * Matches the rounded, airy, light/dark-adaptive aesthetic of Profile & Settings.
 */
@Composable
internal fun fluxStudioColors(): FluxStudioPalette {
    val cs = MaterialTheme.colorScheme
    return FluxStudioPalette(
        canvasBase = cs.background,
        stageSurface = cs.surfaceContainerLowest,
        dockSurface = cs.surfaceContainerLow,
        cardSurface = cs.surfaceContainerHigh,
        cardSurfaceElevated = cs.surfaceContainerHighest,
        pillGlass = cs.surfaceContainerHigh,
        hairline = cs.outlineVariant.copy(alpha = 0.34f),
        hairlineStrong = cs.primary.copy(alpha = 0.55f),
        textPrimary = cs.onSurface,
        textSecondary = cs.onSurfaceVariant,
        accentPrimary = cs.primary,
        accentOnPrimary = cs.onPrimary,
        accentContainer = cs.primaryContainer,
        accentOnContainer = cs.onPrimaryContainer,
        secondaryContainer = cs.secondaryContainer,
        onSecondaryContainer = cs.onSecondaryContainer,
        errorColor = cs.error
    )
}

internal data class FluxStudioPalette(
    val canvasBase: Color,
    val stageSurface: Color,
    val dockSurface: Color,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val pillGlass: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentPrimary: Color,
    val accentOnPrimary: Color,
    val accentContainer: Color,
    val accentOnContainer: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val errorColor: Color
)

/**
 * Clean Material 3 Expressive adaptive backdrop (matches Profile & Settings).
 */
@Composable
internal fun FluxStudioBackdrop(
    palette: FluxStudioPalette,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvasBase)
    ) {
        content()
    }
}

/**
 * Material 3 Expressive rounded pill container.
 */
@Composable
internal fun FluxGlassCapsule(
    palette: FluxStudioPalette,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (highlighted) palette.accentContainer else palette.cardSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) palette.hairlineStrong else palette.hairline
        )
    ) {
        content()
    }
}

/**
 * Circular Material 3 Expressive icon button with guaranteed 48.dp touch target.
 */
@Composable
internal fun FluxStudioCircleButton(
    icon: ImageVector,
    contentDescription: String,
    palette: FluxStudioPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    tint: Color = if (active) palette.accentOnContainer else palette.textPrimary
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = if (active) palette.accentContainer else palette.cardSurface,
            border = BorderStroke(
                width = 1.dp,
                color = if (active) palette.hairlineStrong else palette.hairline
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) tint else palette.textSecondary.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Clean Material 3 Expressive top bar with close, mode pill, undo/redo, compare, and reset.
 */
@Composable
internal fun FluxStudioTopBar(
    palette: FluxStudioPalette,
    modeLabel: String,
    isStoryMode: Boolean,
    subtitleBadge: String? = null,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    showCompare: Boolean = false,
    hasEdits: Boolean = false,
    onClose: () -> Unit,
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onComparePressChange: ((Boolean) -> Unit)? = null,
    onResetAll: (() -> Unit)? = null,
    trailingExtra: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FluxStudioCircleButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Закрыть редактор",
                palette = palette,
                onClick = onClose,
                modifier = Modifier.testTag("editor_close_btn")
            )

            FluxGlassCapsule(palette = palette) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary)
                    )
                    Text(
                        text = modeLabel,
                        fontFamily = RubikFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = palette.textPrimary,
                        maxLines = 1
                    )
                    if (!subtitleBadge.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.accentContainer)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = subtitleBadge,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accentOnContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (onUndo != null && onRedo != null && (canUndo || canRedo)) {
                FluxGlassCapsule(palette = palette) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier.testTag("editor_undo_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Отменить",
                                tint = if (canUndo) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onRedo,
                            enabled = canRedo,
                            modifier = Modifier.testTag("editor_redo_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = "Повторить",
                                tint = if (canRedo) palette.textPrimary else palette.textSecondary.copy(alpha = 0.35f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            if (showCompare && onComparePressChange != null) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.cardSurface)
                        .border(1.dp, palette.hairline, CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    onComparePressChange(true)
                                    tryAwaitRelease()
                                    onComparePressChange(false)
                                }
                            )
                        }
                        .testTag("editor_compare_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = "Сравнить с оригиналом",
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (hasEdits && onResetAll != null) {
                FluxStudioCircleButton(
                    icon = Icons.Rounded.RestartAlt,
                    contentDescription = "Сбросить изменения",
                    palette = palette,
                    onClick = onResetAll,
                    tint = palette.accentPrimary,
                    modifier = Modifier.testTag("editor_reset_all_btn")
                )
            }

            trailingExtra?.invoke()
        }
    }
}

/**
 * Material 3 Expressive slider row with clean tonal value pill and optional reset chip.
 */
@Composable
internal fun FluxStudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formattedValue: String,
    isModified: Boolean,
    palette: FluxStudioPalette,
    onValueChange: (Float) -> Unit,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = palette.textPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isModified) palette.accentContainer else palette.cardSurface
                        )
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = formattedValue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isModified) palette.accentOnContainer else palette.textSecondary
                    )
                }
                if (isModified && onReset != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(palette.secondaryContainer)
                            .clickable(onClick = onReset)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Сброс",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.onSecondaryContainer
                        )
                    }
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = palette.accentPrimary,
                activeTrackColor = palette.accentPrimary,
                inactiveTrackColor = palette.cardSurfaceElevated
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Live-thumbnail horizontal filter carousel in Material 3 Expressive rounded cards.
 */
@Composable
internal fun FluxFilterCarousel(
    selectedFilter: MediaFilterPreset,
    previewThumbnail: Bitmap?,
    palette: FluxStudioPalette,
    onSelect: (MediaFilterPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbImage = remember(previewThumbnail) { previewThumbnail?.asImageBitmap() }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(MediaFilterPreset.entries, key = { it.name }) { preset ->
            val selected = preset == selectedFilter
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.03f else 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                label = "filter_scale"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) palette.accentPrimary else palette.hairline,
                label = "filter_border"
            )
            val filterMatrix = remember(preset) {
                ColorMatrix(buildComposeColorMatrixValues(preset, 1f, PhotoAdjustments()))
            }

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .width(74.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.cardSurface)
                    .border(
                        width = if (selected) 2.2.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable { onSelect(preset) }
                    .testTag("filter_card_${preset.name.lowercase()}")
            ) {
                if (thumbImage != null) {
                    Image(
                        bitmap = thumbImage,
                        contentDescription = preset.label,
                        contentScale = ContentScale.Crop,
                        colorFilter = ColorFilter.colorMatrix(filterMatrix),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(preset.accentColorHex).copy(alpha = 0.72f),
                                        palette.cardSurfaceElevated
                                    )
                                )
                            )
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC0A0D16))
                            )
                        )
                        .padding(horizontal = 4.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.label,
                        fontFamily = RubikFontFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(palette.accentPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = palette.accentOnPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Material 3 Expressive rounded pill chip (preserves 48.dp touch target).
 */
@Composable
internal fun FluxStudioPillChip(
    label: String,
    selected: Boolean,
    palette: FluxStudioPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    showDot: Boolean = false
) {
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accentContainer else palette.cardSurface,
        label = "chip_bg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) palette.accentPrimary.copy(alpha = 0.45f) else palette.hairline,
        label = "chip_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) palette.accentOnContainer else palette.textPrimary,
        label = "chip_text"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) palette.accentPrimary else palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                fontFamily = RubikFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.sp,
                color = contentColor,
                maxLines = 1
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.accentPrimary)
                )
            }
        }
    }
}

/**
 * Clean tactile color swatches for brush & text color selection.
 */
@Composable
internal fun FluxColorSwatchRow(
    selectedColor: Color,
    palette: FluxStudioPalette,
    onSelect: (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(EDITOR_PALETTE_COLORS, key = { it.value.toString() }) { swatch ->
            val selected = swatch == selectedColor
            val ringSize by animateDpAsState(
                targetValue = if (selected) 32.dp else 26.dp,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 460f),
                label = "swatch_size"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onSelect(swatch) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(ringSize)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 2.5.dp else 1.2.dp,
                            color = if (selected) palette.accentPrimary else palette.hairline,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}

/**
 * Material 3 Expressive segmented tool navigation row.
 */
@Composable
internal fun <T : Enum<T>> FluxStudioModeDock(
    tabs: List<T>,
    activeTab: T,
    labelOf: (T) -> String,
    iconOf: (T) -> ImageVector,
    hasEditsOf: (T) -> Boolean,
    palette: FluxStudioPalette,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(tabs, key = { it.name }) { tab ->
            val selected = tab == activeTab
            val hasEdits = hasEditsOf(tab)
            val bg by animateColorAsState(
                targetValue = if (selected) palette.accentContainer else Color.Transparent,
                label = "dock_bg"
            )
            val iconTint by animateColorAsState(
                targetValue = if (selected) palette.accentOnContainer else palette.textSecondary,
                label = "dock_fg"
            )

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(bg)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("studio_tab_${tab.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box {
                        Icon(
                            imageVector = iconOf(tab),
                            contentDescription = labelOf(tab),
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                        if (hasEdits) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentPrimary)
                            )
                        }
                    }
                    Text(
                        text = labelOf(tab),
                        fontFamily = RubikFontFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 11.sp,
                        color = if (selected) palette.accentOnContainer else palette.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Material 3 Expressive bottom caption bar + high-contrast primary Send/Publish button.
 */
@Composable
internal fun FluxStudioComposerFooter(
    caption: String,
    onCaptionChange: (String) -> Unit,
    placeholder: String,
    isStoryMode: Boolean,
    hasSpoiler: Boolean,
    onToggleSpoiler: (() -> Unit)?,
    isProcessing: Boolean,
    primaryButtonLabel: String,
    palette: FluxStudioPalette,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Rounded M3 Expressive caption input pill
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(palette.cardSurface)
                .border(1.dp, palette.hairline, RoundedCornerShape(26.dp))
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (caption.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.sp,
                        color = palette.textSecondary.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = caption,
                    onValueChange = onCaptionChange,
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = RubikFontFamily
                    ),
                    cursorBrush = SolidColor(palette.accentPrimary),
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_caption_input")
                )
            }

            if (onToggleSpoiler != null && !isStoryMode) {
                IconButton(
                    onClick = onToggleSpoiler,
                    modifier = Modifier.testTag("editor_spoiler_toggle")
                ) {
                    Icon(
                        imageVector = if (hasSpoiler) Icons.Rounded.HideImage else Icons.Rounded.Visibility,
                        contentDescription = if (hasSpoiler) "Убрать спойлер" else "Скрыть под спойлер",
                        tint = if (hasSpoiler) palette.accentPrimary else palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Vivid Material 3 Expressive Primary CTA (never muted or gray!)
        if (isStoryMode) {
            Surface(
                onClick = onSubmit,
                enabled = !isProcessing,
                shape = RoundedCornerShape(26.dp),
                color = palette.accentPrimary,
                contentColor = palette.accentOnPrimary,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .height(50.dp)
                    .widthIn(min = 132.dp)
                    .testTag("editor_publish_story_btn")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = palette.accentOnPrimary,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = palette.accentOnPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = primaryButtonLabel,
                                fontFamily = RubikFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = palette.accentOnPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                onClick = onSubmit,
                enabled = !isProcessing,
                shape = CircleShape,
                color = palette.accentPrimary,
                contentColor = palette.accentOnPrimary,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("editor_send_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = palette.accentOnPrimary,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = primaryButtonLabel,
                            tint = palette.accentOnPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Filmstrip video trimmer with extracted thumbnails and clean Material 3 Expressive slider.
 */
@Composable
internal fun FluxVideoFilmstripTrimmer(
    frames: List<Bitmap>,
    trimStartMs: Long,
    trimEndMs: Long,
    durationMs: Long,
    palette: FluxStudioPalette,
    onRangeChange: (Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1000L)
    val startFrac = (trimStartMs.toFloat() / safeDuration).coerceIn(0f, 0.95f)
    val endFrac = (trimEndMs.toFloat() / safeDuration).coerceIn((startFrac + 0.05f).coerceAtMost(1f), 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.cardSurface)
                .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
        ) {
            if (frames.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    frames.forEach { frame ->
                        Image(
                            bitmap = frame.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val leftPx = size.width * startFrac
                val rightPx = size.width * endFrac
                if (leftPx > 0f) {
                    drawRect(
                        color = Color(0x9E000000),
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(leftPx, size.height)
                    )
                }
                if (rightPx < size.width) {
                    drawRect(
                        color = Color(0x9E000000),
                        topLeft = Offset(rightPx, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width - rightPx, size.height)
                    )
                }
                drawRect(
                    color = palette.accentPrimary,
                    topLeft = Offset(leftPx, 1f),
                    size = androidx.compose.ui.geometry.Size((rightPx - leftPx).coerceAtLeast(4f), size.height - 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f)
                )
            }
        }

        RangeSlider(
            value = startFrac..endFrac,
            onValueChange = { range ->
                val newStart = (range.start * safeDuration).toLong().coerceIn(0L, safeDuration - 500L)
                val newEnd = (range.endInclusive * safeDuration).toLong().coerceIn(newStart + 500L, safeDuration)
                onRangeChange(newStart, newEnd)
            },
            colors = SliderDefaults.colors(
                thumbColor = palette.accentPrimary,
                activeTrackColor = palette.accentPrimary,
                inactiveTrackColor = palette.cardSurfaceElevated
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Floating quick-action pill for a selected Text overlay (scale, edit, delete, done).
 */
@Composable
internal fun FluxOverlaySelectionBar(
    title: String,
    scale: Float,
    palette: FluxStudioPalette,
    onScaleDown: () -> Unit,
    onScaleUp: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = palette.dockSurface,
        border = BorderStroke(1.dp, palette.hairline),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$title · ${(scale * 100).roundToInt()}%",
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = palette.textPrimary,
                modifier = Modifier.padding(start = 6.dp, end = 4.dp)
            )
            TextButtonCompact(label = "−", palette = palette, onClick = onScaleDown)
            TextButtonCompact(label = "+", palette = palette, onClick = onScaleUp)
            if (onEdit != null) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Изменить текст",
                        tint = palette.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Удалить элемент",
                    tint = palette.errorColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDone) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Готово",
                    tint = palette.accentPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TextButtonCompact(
    label: String,
    palette: FluxStudioPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(CircleShape)
            .background(palette.cardSurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = palette.textPrimary
        )
    }
}

/**
 * Material 3 Expressive Typography dialog for adding/editing text overlays.
 */
@Composable
internal fun FluxRichTextOverlayDialog(
    initialItem: TextOverlayItem?,
    palette: FluxStudioPalette,
    onDismiss: () -> Unit,
    onConfirm: (text: String, color: Color, style: TextStyleVariant, font: TextFontStyle) -> Unit
) {
    var text by remember(initialItem) { mutableStateOf(initialItem?.text.orEmpty()) }
    var color by remember(initialItem) { mutableStateOf(initialItem?.color ?: Color.White) }
    var style by remember(initialItem) { mutableStateOf(initialItem?.style ?: TextStyleVariant.PILL) }
    var font by remember(initialItem) { mutableStateOf(initialItem?.font ?: TextFontStyle.BOLD) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = palette.dockSurface,
            border = BorderStroke(1.dp, palette.hairline),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (initialItem == null) "Новый текст" else "Редактировать текст",
                        fontFamily = RubikFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = palette.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = palette.textSecondary
                        )
                    }
                }

                // Live preview stage (dark neutral card so white & colored typography reads clearly)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 78.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF141822))
                        .border(1.dp, palette.hairline, RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val previewText = text.ifBlank { "Введите текст..." }
                    val fontFamily = when (font) {
                        TextFontStyle.SANS -> RubikFontFamily
                        TextFontStyle.BOLD -> RubikFontFamily
                        TextFontStyle.MONO -> FontFamily.Monospace
                    }
                    val fontWeight = when (font) {
                        TextFontStyle.SANS -> FontWeight.Medium
                        TextFontStyle.BOLD -> FontWeight.ExtraBold
                        TextFontStyle.MONO -> FontWeight.SemiBold
                    }
                    val pillBg = when (style) {
                        TextStyleVariant.PILL -> if (color == Color.White) Color(0xCC0D111A) else color.copy(alpha = 0.24f)
                        TextStyleVariant.NEON -> color.copy(alpha = 0.16f)
                        else -> Color.Transparent
                    }
                    val pillBorder = when (style) {
                        TextStyleVariant.OUTLINE -> BorderStroke(1.5.dp, color)
                        TextStyleVariant.NEON -> BorderStroke(1.5.dp, color.copy(alpha = 0.85f))
                        else -> null
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = pillBg,
                        border = pillBorder
                    ) {
                        Text(
                            text = previewText,
                            fontFamily = fontFamily,
                            fontWeight = fontWeight,
                            fontSize = 20.sp,
                            color = if (text.isBlank()) Color.White.copy(alpha = 0.45f) else color,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Tonal input pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.cardSurface)
                        .border(1.dp, palette.hairline, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Ваш текст...",
                            color = palette.textSecondary.copy(alpha = 0.7f),
                            fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(120) },
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = RubikFontFamily
                        ),
                        cursorBrush = SolidColor(palette.accentPrimary),
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_text_dialog_input")
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TextStyleVariant.entries) { variant ->
                        FluxStudioPillChip(
                            label = variant.label,
                            selected = style == variant,
                            palette = palette,
                            onClick = { style = variant }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextFontStyle.entries.forEach { f ->
                        FluxStudioPillChip(
                            label = f.label,
                            selected = font == f,
                            palette = palette,
                            onClick = { font = f }
                        )
                    }
                }

                FluxColorSwatchRow(
                    selectedColor = color,
                    palette = palette,
                    onSelect = { color = it }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "Отмена",
                            fontFamily = RubikFontFamily,
                            fontWeight = FontWeight.Medium,
                            color = palette.textSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val canSave = text.trim().isNotEmpty()
                    Surface(
                        onClick = { if (canSave) onConfirm(text.trim(), color, style, font) },
                        enabled = canSave,
                        shape = RoundedCornerShape(24.dp),
                        color = if (canSave) palette.accentPrimary else palette.cardSurfaceElevated,
                        contentColor = if (canSave) palette.accentOnPrimary else palette.textSecondary,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("editor_text_dialog_confirm")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Готово",
                                fontFamily = RubikFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatStudioTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
