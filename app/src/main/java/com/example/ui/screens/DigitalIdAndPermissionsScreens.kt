package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxQrCodeView
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.components.MiniAppWebViewDialog
import com.flux.shared.max.MaxResolvedLink
import kotlinx.coroutines.launch

@Composable
fun DigitalIdScreen(
    currentUser: UserProfileUi?,
    strings: FluxStrings,
    isDark: Boolean,
    onResolveOfficialDigitalId: suspend () -> MaxResolvedLink,
    onBuildMiniAppBridgeConfig: (botUserId: Long, chatId: Long, url: String, isDark: Boolean) -> String,
    onOpenInAppLink: (String) -> Unit,
    onBack: () -> Unit,
    onFindUserById: suspend (String) -> UserProfileUi?,
    onOpenUserChat: suspend (Long) -> Unit,
    onOpenUserProfile: (Long) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = currentUser?.id ?: 0L
    val displayName = listOfNotNull(
        currentUser?.firstName?.takeIf { it.isNotBlank() },
        currentUser?.lastName?.takeIf { it.isNotBlank() }
    ).joinToString(" ").ifBlank { "Пользователь MAX" }
    val idText = if (userId > 0L) userId.toString() else "—"

    var resolvingService by remember { mutableStateOf(false) }
    var activeMiniApp by remember { mutableStateOf<MaxResolvedLink?>(null) }
    var serviceNotice by remember { mutableStateOf<String?>(null) }
    var lookupInput by remember { mutableStateOf("") }
    var lookupBusy by remember { mutableStateOf(false) }
    var lookupResult by remember { mutableStateOf<UserProfileUi?>(null) }
    var lookupError by remember { mutableStateOf<String?>(null) }

    fun launchOfficialDigitalId(isUserTap: Boolean = true) {
        if (resolvingService) return
        resolvingService = true
        serviceNotice = null
        scope.launch {
            val resolved = runCatching { onResolveOfficialDigitalId() }.getOrElse {
                MaxResolvedLink(
                    kind = "DIGITAL_ID_UNAVAILABLE",
                    url = "",
                    title = "Цифровой ID MAX"
                )
            }
            resolvingService = false
            if (resolved.url.startsWith("https://", ignoreCase = true) &&
                resolved.kind == "DIGITAL_ID_MINIAPP"
            ) {
                activeMiniApp = resolved
            } else if (isUserTap) {
                // Never jump out to the original MAX app — open official Gosuslugi Digital ID / Documents
                // directly inside Flux's built-in Mini App WebView.
                activeMiniApp = MaxResolvedLink(
                    kind = "DIGITAL_ID_WEB",
                    url = "https://lk.gosuslugi.ru/profile/personal",
                    title = "Госуслуги • Цифровой ID"
                )
            } else {
                serviceNotice = "Нажмите кнопку ниже, чтобы открыть Цифровой ID и документы через Госуслуги прямо внутри Flux."
            }
        }
    }

    activeMiniApp?.let { app ->
        val bridgeConfig = remember(app, isDark) {
            onBuildMiniAppBridgeConfig(
                app.userId ?: 0L,
                app.chatId ?: 0L,
                app.url,
                isDark
            )
        }
        MiniAppWebViewDialog(
            title = app.title.ifBlank { "Цифровой ID" },
            url = app.url,
            strings = strings,
            bridgeConfigJson = bridgeConfig,
            onOpenInAppLink = onOpenInAppLink,
            onDismiss = { activeMiniApp = null }
        )
    }

    SettingsSubScaffold(title = "Цифровой ID", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Official MAX Digital ID Service Card (Gosuslugi / Age Verification / Passport — NO brightness button)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ОФИЦИАЛЬНЫЙ СЕРВИС MAX • ГОСУСЛУГИ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    FluxAvatar(
                        title = displayName,
                        localPath = currentUser?.avatarLocalPath,
                        size = 72.dp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentUser?.isVerified == true) {
                            FluxVerifiedBadge(size = 18.dp)
                        }
                        FluxBadge(userId = userId, displayName = displayName, size = 19.dp)
                    }

                    Text(
                        text = "Оригинальный сервис «Цифровой ID» в MAX: подтверждение возраста 18+ на кассе, паспорт, СНИЛС, полис ОМС и льготы через ЕСИА (Госуслуги).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Если страница «Цифровой ID» показывает «Техническая заминка», серверы MAX/Госуслуги требуют официальный подписанный клиент MAX — в этом случае откройте документы через кнопку «Госуслуги» ниже.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )

                    serviceNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )
                    }

                    Button(
                        onClick = { launchOfficialDigitalId(isUserTap = true) },
                        enabled = !resolvingService,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("digital_id_open_official_service")
                    ) {
                        if (resolvingService) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Подключение к сервису MAX…")
                        } else {
                            Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Открыть Цифровой ID MAX", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (userId > 0L) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("MAX ID", idText))
                                    onNotify("ID $idText скопирован")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("digital_id_copy_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ID: $idText", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                activeMiniApp = MaxResolvedLink(
                                    kind = "DIGITAL_ID_WEB",
                                    url = "https://lk.gosuslugi.ru/profile/personal",
                                    title = "Госуслуги • Документы"
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("digital_id_open_gosuslugi")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Госуслуги", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Personal MAX QR Code Card
            val cleanHandle = currentUser?.username?.trim()?.removePrefix("@").orEmpty()
            val qrProfileUrl = when {
                cleanHandle.isNotBlank() -> "https://max.ru/$cleanHandle"
                userId > 0L -> "https://max.ru/u/$userId"
                else -> ""
            }
            if (qrProfileUrl.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Мой QR-код MAX",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            FluxQrCodeView(
                                content = qrProfileUrl,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(200.dp)
                                    .testTag("digital_id_qr_code")
                            )
                        }
                        Text(
                            text = if (cleanHandle.isNotBlank()) "@$cleanHandle • $qrProfileUrl" else qrProfileUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("MAX QR", qrProfileUrl))
                                    onNotify("Ссылка скопирована")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("digital_id_qr_copy_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Копировать", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, qrProfileUrl)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Поделиться QR-ссылкой"))
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("digital_id_qr_share_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Поделиться", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Quick Search by ID Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Найти аккаунт по цифровому ID",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = lookupInput,
                        onValueChange = {
                            lookupInput = it
                            lookupError = null
                        },
                        singleLine = true,
                        label = { Text("Введите ID (например: 12345678 или id12345678)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("digital_id_lookup_input")
                    )
                    Button(
                        onClick = {
                            val q = lookupInput.trim()
                            if (q.isEmpty()) return@Button
                            scope.launch {
                                lookupBusy = true
                                lookupError = null
                                lookupResult = null
                                val found = runCatching { onFindUserById(q) }.getOrNull()
                                lookupBusy = false
                                if (found != null) {
                                    lookupResult = found
                                } else {
                                    lookupError = "Пользователь с таким ID не найден"
                                }
                            }
                        },
                        enabled = !lookupBusy && lookupInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("digital_id_lookup_submit")
                    ) {
                        if (lookupBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Найти по ID")
                        }
                    }

                    lookupError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    lookupResult?.let { found ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenUserProfile(found.id) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FluxAvatar(
                                title = found.fullName,
                                localPath = found.avatarLocalPath,
                                size = 46.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = found.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "ID: ${found.id}" + if (found.username.isNotBlank()) " • @${found.username}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    scope.launch { onOpenUserChat(found.id) }
                                },
                                modifier = Modifier.testTag("digital_id_open_chat_btn")
                            ) {
                                Text("Написать")
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class FluxPermissionEntry(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val iconBg: Color,
    val manifestPermission: String?,
    val alwaysGrantedNote: String? = null
)

@Composable
fun PermissionsSettingsScreen(
    onBack: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    // Re-check permissions automatically whenever user returns from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshTick++
        onNotify(if (granted) "Разрешение выдано" else "Разрешение не выдано — можно включить в настройках системы")
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshTick++
        val grantedCount = results.values.count { it }
        onNotify("Выдано разрешений: $grantedCount из ${results.size}")
    }

    val entries = remember {
        buildList {
            add(
                FluxPermissionEntry(
                    id = "camera",
                    title = "Камера",
                    description = "Видеозвонки, кружки, съёмка историй и сканирование QR-кодов",
                    icon = Icons.Rounded.CameraAlt,
                    iconBg = Color(0xFF4C8BF5),
                    manifestPermission = Manifest.permission.CAMERA
                )
            )
            add(
                FluxPermissionEntry(
                    id = "microphone",
                    title = "Микрофон",
                    description = "Голосовые сообщения, кружки и аудио/видеозвонки MAX",
                    icon = Icons.Rounded.Mic,
                    iconBg = Color(0xFFEF5350),
                    manifestPermission = Manifest.permission.RECORD_AUDIO
                )
            )
            add(
                FluxPermissionEntry(
                    id = "notifications",
                    title = "Уведомления",
                    description = "Мгновенные оповещения о сообщениях, звонках и реакциях",
                    icon = Icons.Rounded.Notifications,
                    iconBg = Color(0xFFFF9800),
                    manifestPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.POST_NOTIFICATIONS
                    } else null,
                    alwaysGrantedNote = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        "Разрешено системой"
                    } else null
                )
            )
            add(
                FluxPermissionEntry(
                    id = "contacts",
                    title = "Контакты",
                    description = "Поиск друзей из телефонной книги в MAX",
                    icon = Icons.Rounded.Contacts,
                    iconBg = Color(0xFF43A047),
                    manifestPermission = Manifest.permission.READ_CONTACTS
                )
            )
            add(
                FluxPermissionEntry(
                    id = "location",
                    title = "Геолокация",
                    description = "Отправка точки на карте и трансляция живой геолокации",
                    icon = Icons.Rounded.LocationOn,
                    iconBg = Color(0xFF26A69A),
                    manifestPermission = Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
            add(
                FluxPermissionEntry(
                    id = "lockscreen_calls",
                    title = "Звонки на экране блокировки",
                    description = "Показ входящего звонка поверх заблокированного экрана",
                    icon = Icons.Rounded.Notifications,
                    iconBg = Color(0xFF00ACC1),
                    manifestPermission = null,
                    alwaysGrantedNote = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        "Разрешено системой"
                    } else null
                )
            )
            add(
                FluxPermissionEntry(
                    id = "photo_picker",
                    title = "Фото и видео",
                    description = "Безопасный системный выбор медиа (не требует доступа ко всей галерее)",
                    icon = Icons.Rounded.PhotoLibrary,
                    iconBg = Color(0xFF8E5AE0),
                    manifestPermission = null,
                    alwaysGrantedNote = "Системный Photo Picker"
                )
            )
        }
    }

    fun isGranted(entry: FluxPermissionEntry): Boolean {
        if (entry.id == "lockscreen_calls") {
            return com.example.notifications.FluxNotificationHelper.canUseFullScreenCallIntent(context)
        }
        val perm = entry.manifestPermission ?: return true
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    // Read refreshTick so status updates immediately on resume/grant
    val grantedSnapshot = remember(refreshTick) {
        entries.associate { it.id to isGranted(it) }
    }
    val missingPerms = remember(grantedSnapshot) {
        entries.mapNotNull { entry ->
            val perm = entry.manifestPermission
            if (perm != null && grantedSnapshot[entry.id] != true) perm else null
        }
    }

    SettingsSubScaffold(title = "Разрешения", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Управление доступами Flux",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (missingPerms.isEmpty()) {
                                "Все основные разрешения выданы"
                            } else {
                                "Не выдано разрешений: ${missingPerms.size}. Нажмите на любой пункт, чтобы запросить доступ."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (missingPerms.isNotEmpty()) {
                Button(
                    onClick = { multiPermLauncher.launch(missingPerms.toTypedArray()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("permissions_request_all_button")
                ) {
                    Text("Запросить все основные разрешения (${missingPerms.size})")
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    entries.forEachIndexed { idx, entry ->
                        val granted = grantedSnapshot[entry.id] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = entry.manifestPermission != null || entry.id == "lockscreen_calls") {
                                    if (entry.id == "lockscreen_calls") {
                                        runCatching {
                                            context.startActivity(
                                                com.example.notifications.FluxNotificationHelper.createFullScreenIntentSettingsIntent(context)
                                            )
                                        }
                                        return@clickable
                                    }
                                    val perm = entry.manifestPermission ?: return@clickable
                                    if (!granted) {
                                        singlePermLauncher.launch(perm)
                                    } else {
                                        onNotify("${entry.title}: доступ уже выдан")
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("permission_row_${entry.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(entry.iconBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = entry.icon,
                                    contentDescription = entry.title,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (granted) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFF43A047).copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Разрешено",
                                            tint = Color(0xFF2E7D32),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = entry.alwaysGrantedNote ?: "Выдано",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF2E7D32)
                                        )
                                    }
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        if (entry.id == "lockscreen_calls") {
                                            runCatching {
                                                context.startActivity(
                                                    com.example.notifications.FluxNotificationHelper.createFullScreenIntentSettingsIntent(context)
                                                )
                                            }
                                        } else {
                                            entry.manifestPermission?.let { singlePermLauncher.launch(it) }
                                        }
                                    },
                                    modifier = Modifier.testTag("permission_request_${entry.id}")
                                ) {
                                    Text("Запросить", maxLines = 1)
                                }
                            }
                        }
                        if (idx < entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 64.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("permissions_open_system_settings")
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Открыть системные настройки приложения")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
