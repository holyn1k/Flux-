package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LocalFluxVisualConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

enum class FluxInAppNoticeTone {
    SUCCESS,
    ERROR,
    WARNING,
    INFO
}

data class FluxInAppNotice(
    val id: Long,
    val message: String,
    val tone: FluxInAppNoticeTone,
    val title: String,
    val durationMs: Long
)

class FluxInAppNotifier {
    private val _currentNotice = MutableStateFlow<FluxInAppNotice?>(null)
    val currentNotice: StateFlow<FluxInAppNotice?> = _currentNotice.asStateFlow()

    private var seq: Long = 1L

    fun show(
        message: String,
        tone: FluxInAppNoticeTone? = null,
        title: String? = null
    ) {
        val cleaned = message.trim()
        if (cleaned.isEmpty()) return
        val resolvedTone = tone ?: inferTone(cleaned)
        val resolvedTitle = title ?: when (resolvedTone) {
            FluxInAppNoticeTone.SUCCESS -> "Готово"
            FluxInAppNoticeTone.ERROR -> "Ошибка"
            FluxInAppNoticeTone.WARNING -> "Внимание"
            FluxInAppNoticeTone.INFO -> "Flux"
        }
        val durationMs = when (resolvedTone) {
            FluxInAppNoticeTone.ERROR -> 4_600L
            FluxInAppNoticeTone.WARNING -> 3_500L
            FluxInAppNoticeTone.SUCCESS -> 2_900L
            FluxInAppNoticeTone.INFO -> 2_800L
        }
        seq += 1L
        _currentNotice.value = FluxInAppNotice(
            id = seq,
            message = cleaned,
            tone = resolvedTone,
            title = resolvedTitle,
            durationMs = durationMs
        )
    }

    fun dismiss(noticeId: Long? = null) {
        val current = _currentNotice.value ?: return
        if (noticeId == null || current.id == noticeId) {
            _currentNotice.value = null
        }
    }

    private fun inferTone(text: String): FluxInAppNoticeTone {
        val low = text.lowercase()
        return when {
            low.contains("ошибк") ||
                low.contains("отклонил") ||
                low.contains("не удалось") ||
                low.contains("не найден") ||
                low.contains("нет подключения") ||
                low.contains("прервано") ||
                low.contains("ограничил") ||
                low.contains("сбой") ||
                low.contains("неверн") ||
                low.contains("failed") ||
                low.contains("error") ||
                low.contains("denied") ||
                low.contains("forbidden") -> FluxInAppNoticeTone.ERROR

            low.contains("удерживайте") ||
                low.contains("слишком") ||
                low.contains("разрешите") ||
                low.contains("доступ") ||
                low.contains("отменен") ||
                low.contains("отмена") ||
                low.contains("лимит") ||
                low.contains("подождите") -> FluxInAppNoticeTone.WARNING

            low.contains("опубликована") ||
                low.contains("сохранен") ||
                low.contains("скопирован") ||
                low.contains("подтвержд") ||
                low.contains("успешн") ||
                low.contains("подписались") ||
                low.contains("отправлен") ||
                low.contains("обновлен") ||
                low.contains("удален") ||
                low.contains("создан") ||
                low.contains("включен") ||
                low.contains("готово") ||
                low.contains("saved") ||
                low.contains("copied") -> FluxInAppNoticeTone.SUCCESS

            else -> FluxInAppNoticeTone.INFO
        }
    }
}

val LocalFluxInAppNotifier = staticCompositionLocalOf { FluxInAppNotifier() }

@Composable
fun FluxInAppNotificationBanner(
    notifier: FluxInAppNotifier,
    modifier: Modifier = Modifier
) {
    val activeNotice by notifier.currentNotice.collectAsStateWithLifecycle()
    val visual = LocalFluxVisualConfig.current
    val cs = MaterialTheme.colorScheme

    val rememberedNotice = remember { mutableListOf<FluxInAppNotice>() }
    if (activeNotice != null) {
        rememberedNotice.clear()
        rememberedNotice.add(activeNotice!!)
    }
    val displayNotice = activeNotice ?: rememberedNotice.lastOrNull()

    val progress = remember { Animatable(1f) }
    var dragOffsetY by remember(activeNotice?.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(activeNotice?.id) {
        val current = activeNotice ?: return@LaunchedEffect
        dragOffsetY = 0f
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = current.durationMs.toInt(),
                easing = LinearEasing
            )
        )
        notifier.dismiss(current.id)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = activeNotice != null && displayNotice != null,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMedium
                ),
                initialOffsetY = { -it - 64 }
            ) + fadeIn(animationSpec = tween(180)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
            ),
            exit = slideOutVertically(
                animationSpec = tween(220),
                targetOffsetY = { -it - 48 }
            ) + fadeOut(animationSpec = tween(170)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(170)
            )
        ) {
            val notice = displayNotice ?: return@AnimatedVisibility
            val accentColor = when (notice.tone) {
                FluxInAppNoticeTone.SUCCESS -> cs.primary
                FluxInAppNoticeTone.ERROR -> cs.error
                FluxInAppNoticeTone.WARNING -> cs.tertiary
                FluxInAppNoticeTone.INFO -> cs.secondary
            }
            val iconContainerColor = when (notice.tone) {
                FluxInAppNoticeTone.SUCCESS -> cs.primaryContainer
                FluxInAppNoticeTone.ERROR -> cs.errorContainer
                FluxInAppNoticeTone.WARNING -> cs.tertiaryContainer
                FluxInAppNoticeTone.INFO -> cs.secondaryContainer
            }
            val iconTint = when (notice.tone) {
                FluxInAppNoticeTone.SUCCESS -> cs.onPrimaryContainer
                FluxInAppNoticeTone.ERROR -> cs.onErrorContainer
                FluxInAppNoticeTone.WARNING -> cs.onTertiaryContainer
                FluxInAppNoticeTone.INFO -> cs.onSecondaryContainer
            }
            val iconVector: ImageVector = when (notice.tone) {
                FluxInAppNoticeTone.SUCCESS -> Icons.Rounded.CheckCircle
                FluxInAppNoticeTone.ERROR -> Icons.Rounded.ErrorOutline
                FluxInAppNoticeTone.WARNING -> Icons.Rounded.WarningAmber
                FluxInAppNoticeTone.INFO -> Icons.Rounded.NotificationsActive
            }
            val containerColor = if (visual.isGlassActive) {
                cs.surfaceContainerHigh.copy(alpha = 0.90f)
            } else {
                cs.surfaceContainerHigh
            }
            val borderBrush = Brush.horizontalGradient(
                listOf(
                    accentColor.copy(alpha = if (visual.isGlassActive) 0.52f else 0.34f),
                    cs.outlineVariant.copy(alpha = if (visual.isGlassActive) 0.40f else 0.26f)
                )
            )
            val shape = RoundedCornerShape(22.dp)

            Surface(
                shape = shape,
                color = containerColor,
                tonalElevation = if (visual.isGlassActive) 6.dp else 10.dp,
                shadowElevation = if (visual.isGlassActive) 10.dp else 14.dp,
                border = BorderStroke(1.dp, borderBrush),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                    .pointerInput(notice.id) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffsetY < -36f) {
                                    notifier.dismiss(notice.id)
                                }
                                dragOffsetY = 0f
                            },
                            onDragCancel = { dragOffsetY = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                val next = (dragOffsetY + dragAmount).coerceAtMost(14f)
                                dragOffsetY = next
                            }
                        )
                    }
                    .clip(shape)
                    .clickable { notifier.dismiss(notice.id) }
                    .testTag("flux_in_app_banner")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(iconContainerColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = notice.title,
                                tint = iconTint,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = notice.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = notice.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { notifier.dismiss(notice.id) },
                            modifier = Modifier.testTag("flux_in_app_banner_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть уведомление",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Subtle countdown progress bar along the bottom edge
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(accentColor.copy(alpha = 0.10f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                                .height(2.5.dp)
                                .background(accentColor.copy(alpha = 0.72f))
                        )
                    }
                }
            }
        }
    }
}
