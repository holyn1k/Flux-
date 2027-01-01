package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.TextButton
import androidx.core.content.ContextCompat
import com.example.data.UserProfileUi
import com.example.data.UserStatusUi
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxIcons
import com.example.ui.components.FluxLogo
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxSearchBar
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.components.FluxWallpaperBackground
import com.example.ui.theme.ChatDesignStyle
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.example.ui.theme.NavigationBarStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen dark Flux lock screen displayed whenever the authenticated user
 * has `banned: true` in https://flux-admin.holyn1k3.workers.dev/api/public.
 * The only allowed action is messaging the configured support administrator or refreshing status.
 */
@Composable
fun FluxBannedScreen(
    onOpenSupportChat: suspend () -> Boolean,
    onCheckStatus: suspend () -> Boolean,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var openingSupport by remember { mutableStateOf(false) }
    var checkingStatus by remember { mutableStateOf(false) }

    // Banned users cannot bypass the lock screen with hardware/gesture Back
    BackHandler(enabled = true) {}

    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1A0D12),
            Color(0xFF0E1016),
            Color(0xFF090A0F)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FluxLogo(size = 76.dp)

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = CircleShape,
                color = Color(0xFFE53935).copy(alpha = 0.16f),
                border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.45f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = "Заблокирован",
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Text(
                text = "Вы заблокированы",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFF5252),
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("banned_title")
            )

            Text(
                text = "администратором",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE2E6F0),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Напишите администратору, чтобы получить разблокировку",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB8C0D4),
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = {
                    if (openingSupport) return@Button
                    openingSupport = true
                    scope.launch {
                        val opened = runCatching { onOpenSupportChat() }.getOrDefault(false)
                        openingSupport = false
                        if (!opened) {
                            onShowToast("Не удалось открыть чат с администратором. Попробуйте позже.")
                        }
                    }
                },
                enabled = !openingSupport,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE53935),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("banned_write_admin_button")
            ) {
                if (openingSupport) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.SupportAgent,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Написать администратору",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (checkingStatus) return@OutlinedButton
                    checkingStatus = true
                    scope.launch {
                        val ok = runCatching { onCheckStatus() }.getOrDefault(false)
                        checkingStatus = false
                        onShowToast(if (ok) "Статус обновлён" else "Нет связи с сервером Flux")
                    }
                },
                enabled = !checkingStatus,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE2E6F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("banned_check_status_button")
            ) {
                if (checkingStatus) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFFE2E6F0)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Проверить статус",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Mandatory post-login onboarding setup wizard (unskippable):
 *  Step 0: Notifications & Background Sync
 *  Step 1: Chat Design (Новый / Старый) with live preview
 *  Step 2: Navigation Style (С полоской / Без полоски (снизу)) with visual preview
 */
@Composable
fun PostLoginSetupWizardScreen(
    currentDesign: ChatDesignStyle,
    currentNavStyle: NavigationBarStyle,
    backgroundSyncEnabled: Boolean,
    onSelectDesign: (ChatDesignStyle) -> Unit,
    onSelectNavStyle: (NavigationBarStyle) -> Unit,
    onToggleBackgroundSync: (Boolean) -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    // Cannot be skipped: Back returns to previous step, disabled on step 0
    BackHandler(enabled = true) {
        if (step > 0) step--
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top branding & step indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FluxLogo(size = 34.dp)
                    Text(
                        text = "Настройка flux",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Шаг ${step + 1} из 3",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(3) { idx ->
                    val active = idx <= step
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "post_login_setup_step"
                ) { currentStep ->
                    when (currentStep) {
                        0 -> SetupNotificationsStep(
                            notifGranted = notifGranted,
                            backgroundSyncEnabled = backgroundSyncEnabled,
                            onRequestNotifPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notifGranted = true
                                }
                            },
                            onToggleBackgroundSync = onToggleBackgroundSync
                        )
                        1 -> SetupDesignStep(
                            selectedDesign = currentDesign,
                            onSelectDesign = onSelectDesign
                        )
                        else -> SetupNavigationStep(
                            selectedNavStyle = currentNavStyle,
                            isNewDesign = currentDesign == ChatDesignStyle.NEW,
                            onSelectNavStyle = onSelectNavStyle
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(0.38f)
                            .height(54.dp)
                            .testTag("setup_back_button")
                    ) {
                        Text("Назад", fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        when (step) {
                            0 -> {
                                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                step = 1
                            }
                            1 -> step = 2
                            else -> onComplete()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(if (step > 0) 0.62f else 1f)
                        .height(54.dp)
                        .testTag("setup_next_button")
                ) {
                    Text(
                        text = if (step < 2) "Далее" else "Начать общение",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupNotificationsStep(
    notifGranted: Boolean,
    backgroundSyncEnabled: Boolean,
    onRequestNotifPermission: () -> Unit,
    onToggleBackgroundSync: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = "Уведомления",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Text(
            text = "Включите уведомления",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Чтобы новые сообщения и звонки приходили мгновенно, разрешите уведомления и фоновую синхронизацию.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
            border = BorderStroke(
                1.dp,
                if (notifGranted) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !notifGranted, onClick = onRequestNotifPermission)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (notifGranted) "Уведомления разрешены" else "Разрешить уведомления",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (notifGranted) "Готово к приёму сообщений" else "Нажмите, чтобы выдать разрешение",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                if (notifGranted) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Разрешено",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Button(
                        onClick = onRequestNotifPermission,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("setup_enable_notif_button")
                    ) {
                        Text("Включить", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Фоновая доставка",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Поддерживает связь даже когда приложение свёрнуто",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = backgroundSyncEnabled,
                    onCheckedChange = onToggleBackgroundSync
                )
            }
        }
    }
}

@Composable
private fun SetupDesignStep(
    selectedDesign: ChatDesignStyle,
    onSelectDesign: (ChatDesignStyle) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Выберите дизайн",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Любой стиль можно переключить позже в Настройках → Внешний вид. Все стили оптимизированы для плавной работы.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        // Live interactive chat preview card
        DesignMiniPreviewCard(design = selectedDesign)

        // 2 design buttons: Новый | Старый
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                Triple(ChatDesignStyle.NEW, "Новый", "Основной стиль flux"),
                Triple(ChatDesignStyle.OLD, "Старый", "Классический стиль")
            ).forEach { (style, title, subtitle) ->
                val isSelected = selectedDesign == style
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    label = "design_btn_border"
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectDesign(style) }
                        .testTag("setup_design_${style.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when (style) {
                                ChatDesignStyle.NEW -> Icons.Rounded.AutoAwesome
                                ChatDesignStyle.OLD -> Icons.Rounded.CheckCircle
                            },
                            contentDescription = title,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DesignMiniPreviewCard(design: ChatDesignStyle) {
    val fluxColors = LocalFluxColors.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val isNew = design == ChatDesignStyle.NEW
    val primary = MaterialTheme.colorScheme.primary
    val bgBrush = when (design) {
        ChatDesignStyle.NEW -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF0E1016), Color(0xFF12151E))
            else listOf(Color(0xFFF5F7FB), Color(0xFFEEF2F8))
        )
        ChatDesignStyle.OLD -> Brush.verticalGradient(
            if (isDark) listOf(Color(0xFF11161F), Color(0xFF151C28))
            else listOf(Color(0xFFEAF2FA), Color(0xFFF3F7FC))
        )
    }

    val headerColor = when (design) {
        ChatDesignStyle.NEW -> MaterialTheme.colorScheme.surfaceContainerHigh
        ChatDesignStyle.OLD -> MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    }

    val inBubbleColor = when (design) {
        ChatDesignStyle.NEW -> MaterialTheme.colorScheme.surfaceContainerHigh
        ChatDesignStyle.OLD -> if (isDark) Color(0xFF202938) else Color.White
    }

    val outBubbleColor = when (design) {
        ChatDesignStyle.NEW -> primary
        ChatDesignStyle.OLD -> if (isDark) primary.copy(alpha = 0.36f) else Color(0xFFD7ECFF)
    }
    val outBubbleTextColor = when (design) {
        ChatDesignStyle.NEW -> MaterialTheme.colorScheme.onPrimary
        ChatDesignStyle.OLD -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Preview header
            Surface(
                shape = if (isNew) RoundedCornerShape(18.dp) else RoundedCornerShape(14.dp),
                color = headerColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                if (isNew) com.example.ui.components.fluxAvatarGradientBrush("Алексей")
                                else Brush.linearGradient(listOf(primary.copy(alpha = 0.25f), primary.copy(alpha = 0.25f)))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "А",
                            fontWeight = FontWeight.Bold,
                            color = if (isNew) Color.White else primary
                        )
                    }
                    Column {
                        Text("Алексей", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("в сети", style = MaterialTheme.typography.labelSmall, color = fluxColors.onlineDot)
                    }
                }
            }

            // Incoming bubble
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Surface(
                    shape = if (isNew) {
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp)
                    } else {
                        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
                    },
                    color = inBubbleColor
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = "Привет! Как тебе новый дизайн?",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "12:41",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            // Outgoing bubble
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    shape = if (isNew) {
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
                    } else {
                        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp)
                    },
                    color = outBubbleColor
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Очень плавно и красиво ✨",
                            style = MaterialTheme.typography.bodySmall,
                            color = outBubbleTextColor
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "12:42",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (isNew) outBubbleTextColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isNew) {
                                com.example.ui.components.FluxStatusTicks(
                                    isRead = true,
                                    tint = outBubbleTextColor,
                                    size = 12.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    tint = primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Mini composer pill
            Surface(
                shape = CircleShape,
                color = headerColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Сообщение…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupNavigationStep(
    selectedNavStyle: NavigationBarStyle,
    isNewDesign: Boolean,
    onSelectNavStyle: (NavigationBarStyle) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Стиль навигации",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Выберите привычную боковую полоску Flux или нижний тактильный ползунок для плавного переключения экранов.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NavStylePreviewOptionCard(
                title = "С полоской",
                subtitle = "Боковая полоса Flux",
                selected = selectedNavStyle == NavigationBarStyle.RAIL,
                isBottomBar = false,
                isNewDesign = isNewDesign,
                testTag = "setup_nav_rail",
                onClick = { onSelectNavStyle(NavigationBarStyle.RAIL) },
                modifier = Modifier.weight(1f)
            )
            NavStylePreviewOptionCard(
                title = "Без полоски",
                subtitle = "Нижний ползунок",
                selected = selectedNavStyle == NavigationBarStyle.BOTTOM_BAR,
                isBottomBar = true,
                isNewDesign = isNewDesign,
                testTag = "setup_nav_bottom",
                onClick = { onSelectNavStyle(NavigationBarStyle.BOTTOM_BAR) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavStylePreviewOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    isBottomBar: Boolean,
    isNewDesign: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Wireframe miniature
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            ) {
                if (!isBottomBar) {
                    // Right side strip wireframe
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(18.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.ViewSidebar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                } else {
                    // Bottom pill bar wireframe
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(16.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (isNewDesign) MaterialTheme.colorScheme.surfaceContainerHigh
                            else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                                Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Tactile floating slider pill used when NavigationBarStyle.BOTTOM_BAR is selected.
 * Supports both smooth finger dragging across the capsule (with haptic ticks per section)
 * and direct taps — acting as the dedicated, responsive switcher between Чаты / Контакты / Настройки.
 */
@Composable
fun FluxBottomNavigationPill(
    selectedPage: Int,
    unreadCount: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pagePosition: Float = selectedPage.toFloat(),
    onScrubPage: ((Float) -> Unit)? = null
) {
    val visual = LocalFluxVisualConfig.current
    val haptic = LocalHapticFeedback.current
    val isNew = visual.isNewDesign
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f

    val items = remember {
        listOf(
            Triple(0, "Чаты", FluxIcons.ChatBubble),
            Triple(1, "Звонки", FluxIcons.Phone),
            Triple(2, "Контакты", FluxIcons.ContactsGroup),
            Triple(3, "Настройки", FluxIcons.Settings)
        )
    }
    val lottieAssets = remember {
        listOf(
            "lottie/ic_chat.json",
            "lottie/ic_call.json",
            "lottie/ic_contacts.json",
            "lottie/ic_settings.json"
        )
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedPage.toFloat()) }
    var lastHapticIdx by remember { mutableIntStateOf(selectedPage) }
    var trackWidthPx by remember { mutableIntStateOf(0) }
    val currentOnSelect by rememberUpdatedState(onSelectPage)
    val currentOnScrub by rememberUpdatedState(onScrubPage)
    val playTriggers = remember { androidx.compose.runtime.mutableStateListOf(0, 0, 0, 0) }

    val livePosition = (if (isDragging) dragFraction else pagePosition)
        .coerceIn(0f, items.lastIndex.toFloat())
    val highlightedPage = livePosition.roundToInt().coerceIn(0, items.lastIndex)

    LaunchedEffect(highlightedPage) {
        if (highlightedPage in playTriggers.indices) {
            playTriggers[highlightedPage] = playTriggers[highlightedPage] + 1
        }
    }

    if (isNew) {
        val cs = MaterialTheme.colorScheme
        val activeWeight = 2.35f
        val totalWeight = activeWeight + (items.size - 1) * 1f
        val targetPillLeftFrac = livePosition / totalWeight
        val targetPillWidthFrac = activeWeight / totalWeight

        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = cs.surfaceContainerHighest.copy(alpha = 0.94f),
                shadowElevation = if (visual.isUltraLite) 0.dp else 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 412.dp)
                    .height(64.dp)
                    .testTag("flux_bottom_nav_pill")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .onSizeChanged { trackWidthPx = it.width }
                        .pointerInput(items.size) {
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    isDragging = true
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val frac = ((startOffset.x / w) * items.size - 0.5f).coerceIn(0f, items.lastIndex.toFloat())
                                    dragFraction = frac
                                    val idx = frac.roundToInt().coerceIn(0, items.lastIndex)
                                    lastHapticIdx = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (currentOnScrub != null) {
                                        currentOnScrub?.invoke(frac)
                                    } else {
                                        currentOnSelect(idx)
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val frac = ((change.position.x / w) * items.size - 0.5f).coerceIn(0f, items.lastIndex.toFloat())
                                    dragFraction = frac
                                    currentOnScrub?.invoke(frac)
                                    val idx = frac.roundToInt().coerceIn(0, items.lastIndex)
                                    if (idx != lastHapticIdx) {
                                        lastHapticIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (currentOnScrub == null) {
                                            currentOnSelect(idx)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val targetIdx = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                    isDragging = false
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnSelect(targetIdx)
                                },
                                onDragCancel = {
                                    val targetIdx = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                    isDragging = false
                                    currentOnSelect(targetIdx)
                                }
                            )
                        }
                ) {
                    val density = LocalDensity.current
                    if (trackWidthPx > 0) {
                        val pillW = with(density) { (trackWidthPx * targetPillWidthFrac).toDp() }
                        val pillX = trackWidthPx * targetPillLeftFrac
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = cs.primaryContainer.copy(alpha = 0.94f),
                            shadowElevation = 0.dp,
                            modifier = Modifier
                                .width(pillW)
                                .fillMaxHeight()
                                .graphicsLayer { translationX = pillX }
                        ) {}
                    }

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { idx, (_, label, icon) ->
                            val focus = (1f - kotlin.math.abs(livePosition - idx)).coerceIn(0f, 1f)
                            val selected = highlightedPage == idx
                            val contentColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant
                            val slotWeight = 1f + (activeWeight - 1f) * focus
                            Box(
                                modifier = Modifier
                                    .weight(slotWeight)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(26.dp))
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        if (highlightedPage != idx) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentOnSelect(idx)
                                        }
                                    }
                                    .testTag("bottom_nav_tab_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (!visual.isUltraLite) {
                                            com.example.ui.components.FluxAnimatedLottieIcon(
                                                assetPath = lottieAssets[idx],
                                                tint = contentColor,
                                                playTrigger = playTriggers[idx],
                                                size = 20.dp
                                            )
                                        } else {
                                            val resolvedIcon = if (idx == 0 && selected) FluxIcons.ChatBubbleFilled else icon
                                            Icon(
                                                imageVector = resolvedIcon,
                                                contentDescription = label,
                                                tint = contentColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (idx == 0 && unreadCount > 0 && !selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 5.dp, y = (-3).dp)
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(cs.primary)
                                            )
                                        }
                                    }
                                    if (focus > 0.55f) {
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = contentColor.copy(alpha = ((focus - 0.55f) / 0.45f).coerceIn(0f, 1f)),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip
                                        )
                                        if (idx == 0 && unreadCount > 0 && focus > 0.72f) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = cs.primary.copy(alpha = 0.24f),
                                                modifier = Modifier.height(17.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 5.dp)
                                                ) {
                                                    Text(
                                                        text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = cs.onPrimaryContainer,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
    }
    val borderStroke = BorderStroke(
        1.dp,
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.6f)
    )
    val thumbColor = if (isDark) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
    }
    val thumbBorder = BorderStroke(
        1.dp,
        MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.45f else 0.25f)
    )
    val activeTint = MaterialTheme.colorScheme.primary
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.84f)
    val oldThumbFrac = livePosition

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = borderStroke,
            shadowElevation = if (visual.isUltraLite) 0.dp else 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 396.dp)
                .height(64.dp)
                .testTag("flux_bottom_nav_pill")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .onSizeChanged { trackWidthPx = it.width }
                    .pointerInput(items.size) {
                        detectTapGestures { offset ->
                            val segWidth = (size.width / items.size.toFloat()).coerceAtLeast(1f)
                            val idx = (offset.x / segWidth).toInt().coerceIn(0, items.lastIndex)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticIdx = idx
                            currentOnSelect(idx)
                        }
                    }
                    .pointerInput(items.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                isDragging = true
                                val segWidth = (size.width / items.size.toFloat()).coerceAtLeast(1f)
                                val frac = ((startOffset.x / segWidth) - 0.5f).coerceIn(0f, items.lastIndex.toFloat())
                                dragFraction = frac
                                val idx = frac.roundToInt().coerceIn(0, items.lastIndex)
                                lastHapticIdx = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (currentOnScrub != null) {
                                    currentOnScrub?.invoke(frac)
                                } else {
                                    currentOnSelect(idx)
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val segWidth = (size.width / items.size.toFloat()).coerceAtLeast(1f)
                                val frac = ((change.position.x / segWidth) - 0.5f).coerceIn(0f, items.lastIndex.toFloat())
                                dragFraction = frac
                                currentOnScrub?.invoke(frac)
                                val idx = frac.roundToInt().coerceIn(0, items.lastIndex)
                                if (idx != lastHapticIdx) {
                                    lastHapticIdx = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (currentOnScrub == null) {
                                        currentOnSelect(idx)
                                    }
                                }
                            },
                            onDragEnd = {
                                val targetIdx = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                isDragging = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnSelect(targetIdx)
                            },
                            onDragCancel = {
                                val targetIdx = dragFraction.roundToInt().coerceIn(0, items.lastIndex)
                                isDragging = false
                                currentOnSelect(targetIdx)
                            }
                        )
                    }
            ) {
                Surface(
                    shape = CircleShape,
                    color = thumbColor,
                    border = thumbBorder,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth(1f / items.size.toFloat())
                        .fillMaxHeight()
                        .graphicsLayer {
                            val segW = if (trackWidthPx > 0) trackWidthPx / items.size.toFloat() else size.width
                            translationX = segW * oldThumbFrac.coerceIn(0f, items.lastIndex.toFloat())
                            val sc = if (isDragging) 1.03f else 1f
                            scaleX = sc
                            scaleY = sc
                        }
                ) {}

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { (idx, label, icon) ->
                        val selected = highlightedPage == idx
                        val contentColor = if (selected) activeTint else inactiveTint

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("bottom_nav_tab_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    val resolvedIcon = if (idx == 0 && selected) FluxIcons.ChatBubbleFilled else icon
                                    Icon(
                                        imageVector = resolvedIcon,
                                        contentDescription = label,
                                        tint = contentColor,
                                        modifier = Modifier.size(if (selected) 23.dp else 22.dp)
                                    )
                                    if (idx == 0 && unreadCount > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            border = BorderStroke(1.5.dp, containerColor.copy(alpha = 0.95f)),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 9.dp, y = (-5).dp)
                                                .height(17.dp)
                                                .widthIn(min = 17.dp)
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            ) {
                                                Text(
                                                    text = if (unreadCount > 99) "99" else unreadCount.toString(),
                                                    fontSize = 9.sp,
                                                    lineHeight = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = contentColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class DevicePhoneEntry(
    val displayName: String,
    val rawPhone: String,
    val canonicalTail10: String
)

private fun canonicalPhoneTail10(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length >= 10) digits.takeLast(10) else digits
}

/**
 * High-performance Contacts tab screen backed by cached ViewModel contacts StateFlow
 * with device phone book sync, instant filtering, direct search by phone/@username/ID,
 * and "Ещё не в MAX" invite list.
 */
@Composable
fun FluxContactsTabScreen(
    contacts: List<UserProfileUi>,
    onEnsureContactsLoaded: () -> Unit,
    onSyncPhoneContacts: suspend (List<String>) -> Set<String> = { emptySet() },
    onFindUserById: suspend (String) -> UserProfileUi?,
    onOpenUserChat: suspend (Long) -> Unit,
    onOpenUserProfile: (Long) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var idLookupUser by remember { mutableStateOf<UserProfileUi?>(null) }
    var idLookupBusy by remember { mutableStateOf(false) }

    var hasContactsPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var devicePhoneEntries by remember { mutableStateOf<List<DevicePhoneEntry>>(emptyList()) }
    var syncedMaxPhoneTails by remember { mutableStateOf<Set<String>>(emptySet()) }
    var syncingPhoneBook by remember { mutableStateOf(false) }
    var didAutoRequestContacts by remember { mutableStateOf(false) }

    fun loadAndSyncDeviceContacts() {
        if (syncingPhoneBook) return
        scope.launch {
            syncingPhoneBook = true
            val entries = withContext(Dispatchers.IO) {
                val map = LinkedHashMap<String, DevicePhoneEntry>()
                runCatching {
                    context.contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER
                        ),
                        null,
                        null,
                        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                    )?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        while (cursor.moveToNext() && map.size < 600) {
                            val rawNum = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                            val tail = canonicalPhoneTail10(rawNum)
                            if (tail.length >= 7 && !map.containsKey(tail)) {
                                val dName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                                map[tail] = DevicePhoneEntry(
                                    displayName = dName.ifBlank { rawNum },
                                    rawPhone = rawNum,
                                    canonicalTail10 = tail
                                )
                            }
                        }
                    }
                }
                map.values.toList()
            }
            devicePhoneEntries = entries
            if (entries.isNotEmpty()) {
                val matched = runCatching { onSyncPhoneContacts(entries.map { it.rawPhone }) }.getOrDefault(emptySet())
                syncedMaxPhoneTails = matched.map { canonicalPhoneTail10(it) }.toSet()
            }
            syncingPhoneBook = false
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPerm = granted
        if (granted) {
            loadAndSyncDeviceContacts()
        }
    }

    // Fetch contacts once if cache is empty and automatically load/request device phone book sync
    LaunchedEffect(Unit) {
        if (contacts.isEmpty()) {
            onEnsureContactsLoaded()
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        hasContactsPerm = granted
        if (granted) {
            loadAndSyncDeviceContacts()
        } else if (!didAutoRequestContacts) {
            didAutoRequestContacts = true
            contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    // Debounced remote lookup for Digital ID, phone number, @username, or max.ru link
    LaunchedEffect(query) {
        val q = query.trim()
        val digits = q.filter { it.isDigit() }
        val looksLikeAsciiHandle = q.length >= 2 && q.all { (it.isLetterOrDigit() && it.code < 128) || it in "_-." }
        val looksLikeRemoteLookup = q.startsWith("#") ||
            q.startsWith("@") ||
            q.contains("max.ru/", ignoreCase = true) ||
            q.contains("oneme.ru/", ignoreCase = true) ||
            q.startsWith("id", ignoreCase = true) ||
            q.startsWith("flux://id/", ignoreCase = true) ||
            looksLikeAsciiHandle ||
            (digits.length >= 4 && (q.startsWith("+") || q.all { it.isDigit() || it in " +-()" }))
        if (!looksLikeRemoteLookup) {
            idLookupUser = null
            idLookupBusy = false
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(280L)
        idLookupBusy = true
        idLookupUser = runCatching { onFindUserById(q) }.getOrNull()
        idLookupBusy = false
    }

    val maxContactPhoneTails = remember(contacts, syncedMaxPhoneTails) {
        syncedMaxPhoneTails + contacts.mapNotNull { u ->
            canonicalPhoneTail10(u.phoneNumber).takeIf { it.length >= 7 }
        }
    }

    val filtered = remember(contacts, query) {
        val q = query.trim()
        val qDigits = q.filter { it.isDigit() }
        if (q.isEmpty()) contacts
        else contacts.filter {
            it.fullName.contains(q, ignoreCase = true) ||
                it.phoneNumber.contains(q, ignoreCase = true) ||
                (qDigits.length >= 4 && it.phoneNumber.filter { ch -> ch.isDigit() }.contains(qDigits)) ||
                it.username.contains(q.removePrefix("@"), ignoreCase = true) ||
                it.id.toString().contains(q)
        }
    }

    val nonMaxContacts = remember(devicePhoneEntries, maxContactPhoneTails, query) {
        val q = query.trim()
        devicePhoneEntries
            .filter { it.canonicalTail10 !in maxContactPhoneTails }
            .filter { entry ->
                q.isEmpty() ||
                    entry.displayName.contains(q, ignoreCase = true) ||
                    entry.rawPhone.contains(q, ignoreCase = true)
            }
    }

    val visual = LocalFluxVisualConfig.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            FluxPastelBanner(alphaScale = 0.40f) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(
                            horizontal = if (visual.isNewDesign) 20.dp else 16.dp,
                            vertical = 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("contacts_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Назад",
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                            Text(
                                text = "Контакты",
                                fontFamily = if (visual.isNewDesign) com.example.ui.theme.UnboundedFontFamily else null,
                                fontSize = if (visual.isNewDesign) 24.sp else 22.sp,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (syncingPhoneBook) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            TextButton(
                                onClick = {
                                    if (hasContactsPerm) {
                                        loadAndSyncDeviceContacts()
                                    } else {
                                        contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("contacts_sync_phonebook_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContactPhone,
                                    contentDescription = "Синхронизировать телефонную книгу",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (hasContactsPerm) "Обновить" else "Разрешить",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    FluxSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = "Имя, телефон, @username или ID",
                        testTag = "contacts_tab_search"
                    )
                }
            }

        if (filtered.isEmpty() && nonMaxContacts.isEmpty() && idLookupUser == null && !idLookupBusy && hasContactsPerm) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (query.isBlank()) "Нет контактов" else "Ничего не найдено",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = 92.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (!hasContactsPerm && query.isBlank()) {
                    item(key = "contacts_permission_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .clickable { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContactPhone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Выгрузить контакты с телефона",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "Покажем, кто уже в MAX, и кого можно пригласить в Flux",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (idLookupBusy) {
                    item(key = "id_lookup_loading", contentType = "lookup_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Поиск пользователя в MAX…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                idLookupUser?.let { found ->
                    if (filtered.none { it.id == found.id }) {
                        item(key = "id_lookup_${found.id}", contentType = "id_lookup_card") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                    .clickable { scope.launch { onOpenUserChat(found.id) } }
                                    .testTag("contacts_id_lookup_result")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    FluxAvatar(
                                        title = found.fullName,
                                        localPath = found.avatarLocalPath,
                                        size = 44.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = found.fullName,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (found.isBot) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SmartToy,
                                                    contentDescription = "Бот",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                            if (found.isVerified) {
                                                FluxVerifiedBadge(size = 15.dp)
                                            }
                                        }
                                        Text(
                                            text = when {
                                                found.username.isNotBlank() -> "@${found.username}"
                                                found.phoneNumber.isNotBlank() -> found.phoneNumber
                                                else -> "Найден в MAX • ID ${found.id}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "Открыть",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                items(
                    items = filtered,
                    key = { it.id },
                    contentType = { "contact_row" }
                ) { user ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch { onOpenUserChat(user.id) }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(modifier = Modifier.clickable { onOpenUserProfile(user.id) }) {
                            FluxAvatar(
                                title = user.fullName,
                                localPath = user.avatarLocalPath,
                                size = 46.dp,
                                isOnline = user.status == UserStatusUi.ONLINE
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = user.fullName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (user.isBot) {
                                    Icon(
                                        imageVector = Icons.Rounded.SmartToy,
                                        contentDescription = "Бот",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (user.isVerified) {
                                    FluxVerifiedBadge(size = 15.dp)
                                }
                                FluxBadge(userId = user.id, displayName = user.fullName, size = 16.dp)
                            }
                            Text(
                                text = when {
                                    user.status == UserStatusUi.ONLINE -> "в сети"
                                    user.phoneNumber.isNotBlank() -> user.phoneNumber
                                    user.username.isNotBlank() -> "@${user.username}"
                                    else -> "ID: ${user.id}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (user.status == UserStatusUi.ONLINE) LocalFluxColors.current.onlineDot
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 74.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                    )
                }

                if (nonMaxContacts.isNotEmpty()) {
                    item(key = "not_in_max_header") {
                        Text(
                            text = "Ещё не в MAX",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                        )
                    }
                    items(
                        items = nonMaxContacts,
                        key = { "phone_${it.canonicalTail10}" },
                        contentType = { "phone_invite_row" }
                    ) { phoneEntry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FluxAvatar(
                                title = phoneEntry.displayName,
                                localPath = null,
                                size = 44.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = phoneEntry.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = phoneEntry.rawPhone,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Привет! Присоединяйся к Flux для MAX: https://max.ru/channel_flux_mod"
                                        )
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, "Пригласить в Flux"))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Пригласить", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
                        )
                    }
                }
            }
        }
    }
    }
}
