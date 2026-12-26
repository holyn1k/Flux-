package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccountSlotUi
import com.example.data.BlockedUserUi
import com.example.data.ChatFolderUi
import com.example.data.ChatItemUi
import com.example.data.FluxCacheCategory
import com.example.data.FluxCacheStats
import com.example.data.MaxUiHelpers
import com.example.data.PrivacyOption
import com.example.data.ScopeNotificationUi
import com.example.data.SessionItemUi
import com.example.data.UserAppPreferences
import com.example.data.UserProfileUi
import com.example.localization.AppLanguage
import com.example.localization.FluxStrings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.FilterChip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxFlowEntrance
import com.example.ui.components.FluxLogo
import com.example.ui.components.FluxPastelBanner
import com.example.ui.theme.AnimationSpeedMode
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.FluxWallpaperPreset
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
internal fun SettingsSubScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            FluxPastelBanner {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_sub_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    actions()
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            content()
        }
    }
}

@Composable
fun ProfileEditScreen(
    strings: FluxStrings,
    user: UserProfileUi?,
    profilePhotos: List<com.flux.shared.max.MaxProfilePhoto> = emptyList(),
    onBack: () -> Unit,
    onSaveProfile: suspend (String, String, String, String) -> Result<Unit>,
    onSaveBirthdate: suspend (Int, Int, Int) -> Result<Unit>,
    onUpdatePhotoUri: (Uri) -> Unit,
    onLoadProfilePhotos: () -> Unit = {},
    onDeleteProfilePhoto: suspend (Long, String) -> String? = { _, _ -> null },
    onSaveProfilePhoto: suspend (String) -> Boolean = { false },
    onLogOut: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var firstName by remember(user) { mutableStateOf(user?.firstName.orEmpty()) }
    var lastName by remember(user) { mutableStateOf(user?.lastName.orEmpty()) }
    var username by remember(user) { mutableStateOf(user?.username.orEmpty()) }
    var bio by remember(user) { mutableStateOf(user?.bio.orEmpty()) }
    var bDay by remember(user) { mutableStateOf(user?.birthdate?.day?.takeIf { it > 0 }?.toString().orEmpty()) }
    var bMonth by remember(user) { mutableStateOf(user?.birthdate?.month?.takeIf { it > 0 }?.toString().orEmpty()) }
    var bYear by remember(user) { mutableStateOf(user?.birthdate?.year?.takeIf { it > 0 }?.toString().orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showPhotosManager by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onLoadProfilePhotos()
    }

    var pendingCropAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingCropAvatarUri = uri
    }

    pendingCropAvatarUri?.let { rawUri ->
        com.example.ui.components.AvatarCropDialog(
            sourceUri = rawUri,
            title = "Обрезка аватара",
            onDismiss = { pendingCropAvatarUri = null },
            onCropped = { croppedUri ->
                pendingCropAvatarUri = null
                onUpdatePhotoUri(croppedUri)
            }
        )
    }

    SettingsSubScaffold(title = strings.profile, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .clickable {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
            ) {
                FluxAvatar(
                    title = "$firstName $lastName",
                    localPath = user?.avatarLocalPath,
                    size = 92.dp
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("profile_upload_photo_btn")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Новое фото", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = {
                        onLoadProfilePhotos()
                        showPhotosManager = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("profile_manage_photos_btn")
                ) {
                    Text(
                        text = if (profilePhotos.isNotEmpty()) "Все фото (${profilePhotos.size})" else "Фото профиля",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { strings.profile },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FluxBadge(
                    userId = user?.id,
                    displayName = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" "),
                    size = 18.dp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = user?.phoneNumber.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (user != null && user.id != 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .clickable {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(user.id.toString()))
                            statusMsg = "ID скопирован: ${user.id}"
                        }
                        .testTag("profile_copy_id_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ID: ${user.id}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Скопировать ID",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = it },
                label = { Text(strings.firstName) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it },
                label = { Text(strings.lastName) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            val cleanHandle = username.trim().removePrefix("@").removePrefix("https://max.ru/").filter { it.isLetterOrDigit() || it == '_' }
            val publicLink = if (cleanHandle.isNotBlank()) "https://max.ru/$cleanHandle" else ""
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username / публичная ссылка MAX") },
                prefix = { Text("max.ru/", color = MaterialTheme.colorScheme.primary) },
                supportingText = {
                    Text(
                        if (publicLink.isNotBlank()) "Ваша ссылка: $publicLink"
                        else "Задайте публичное имя, чтобы вас находили по ссылке max.ru/..."
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_username_input")
            )
            if (publicLink.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(publicLink))
                            statusMsg = "Ссылка скопирована: $publicLink"
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("profile_copy_link_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Копировать", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, publicLink)
                            }
                            context.startActivity(android.content.Intent.createChooser(sendIntent, "Поделиться ссылкой профиля"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("profile_share_link_btn")
                    ) {
                        Text("Поделиться", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("О себе / Bio") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = bDay,
                    onValueChange = { if (it.length <= 2) bDay = it.filter(Char::isDigit) },
                    label = { Text("День") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bMonth,
                    onValueChange = { if (it.length <= 2) bMonth = it.filter(Char::isDigit) },
                    label = { Text("Месяц") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bYear,
                    onValueChange = { if (it.length <= 4) bYear = it.filter(Char::isDigit) },
                    label = { Text("Год") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f)
                )
            }

            if (statusMsg != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(statusMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    scope.launch {
                        saving = true
                        val res = onSaveProfile(firstName, lastName, bio, username)
                        val d = bDay.toIntOrNull() ?: 0
                        val m = bMonth.toIntOrNull() ?: 0
                        val y = bYear.toIntOrNull() ?: 0
                        if (d in 1..31 && m in 1..12) {
                            onSaveBirthdate(d, m, y)
                        } else if (bDay.isBlank() && bMonth.isBlank() && user?.birthdate != null) {
                            onSaveBirthdate(0, 0, 0)
                        }
                        saving = false
                        statusMsg = res.fold(
                            onSuccess = { "Профиль сохранён ✓" },
                            onFailure = { it.message ?: "Ошибка сохранения" }
                        )
                    }
                },
                enabled = firstName.isNotBlank() && !saving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(strings.save)
            }

            Spacer(modifier = Modifier.height(24.dp))

            OutlinedButton(
                onClick = onLogOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.logOut)
            }
        }
    }

    if (showPhotosManager) {
        ProfilePhotosManageDialog(
            photos = profilePhotos,
            onDismiss = { showPhotosManager = false },
            onAddNewPhoto = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onDeletePhoto = onDeleteProfilePhoto,
            onSavePhoto = onSaveProfilePhoto
        )
    }
}

@Composable
fun SecuritySettingsScreen(
    strings: FluxStrings,
    prefs: UserAppPreferences,
    twoFactorStatus: com.flux.shared.max.MaxTwoFactorStatus = com.flux.shared.max.MaxTwoFactorStatus(),
    blockedCount: Int = 0,
    onBack: () -> Unit,
    onSetPasscode: (Boolean, String) -> Unit,
    onSetBiometricUnlock: (Boolean) -> Unit = {},
    onAutoLockMinutesChange: (Int) -> Unit = {},
    onOpenTwoFactor: () -> Unit = {},
    onOpenBlacklist: () -> Unit = {},
    onFetchSessions: suspend () -> List<SessionItemUi>,
    onTerminateSession: suspend (Long) -> Boolean,
    onTerminateAllOtherSessions: suspend () -> Boolean = { false },
    isVpnActive: Boolean = false,
    networkRouteLabel: String = "",
    onToggleVpnBypass: (Boolean) -> Unit = {},
    connectionProtocolMode: com.flux.shared.max.MaxConnectionProtocolMode = com.flux.shared.max.MaxConnectionProtocolMode.MODERN_V13,
    connectionDiagnostics: String = "",
    realtimeSyncState: com.flux.shared.max.MaxRealtimeSyncState = com.flux.shared.max.MaxRealtimeSyncState(),
    pmsConfig: com.flux.shared.max.MaxPmsConfigSnapshot = com.flux.shared.max.MaxPmsConfigSnapshot(),
    onSelectConnectionProtocol: (com.flux.shared.max.MaxConnectionProtocolMode) -> Unit = {},
    onRetryConnection: () -> Unit = {},
    onForceRealtimeSync: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricAvailable = remember(context) { BiometricAuthHelper.isBiometricAvailable(context) }
    var sessions by remember { mutableStateOf<List<SessionItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var terminatingAll by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var showProtocolDialog by remember { mutableStateOf(false) }
    var showPmsKeysDialog by remember { mutableStateOf(false) }
    var pmsSearchQuery by remember { mutableStateOf("") }

    if (showProtocolDialog) {
        com.example.ui.components.ConnectionProtocolPickerDialog(
            currentMode = connectionProtocolMode,
            connectionDiagnostics = connectionDiagnostics,
            onSelectMode = onSelectConnectionProtocol,
            onRetryCurrent = onRetryConnection,
            onDismiss = { showProtocolDialog = false }
        )
    }

    if (showPmsKeysDialog) {
        val displayEntries = remember(pmsConfig, pmsSearchQuery) {
            val all = pmsConfig.toDisplayMap().entries.toList()
            val q = pmsSearchQuery.trim().lowercase()
            if (q.isEmpty()) all else all.filter { (k, v) ->
                k.lowercase().contains(q) || v.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showPmsKeysDialog = false },
            title = {
                Text(
                    text = "MAX PmsKeys (${pmsConfig.totalServerKeys} с сервера / ${pmsConfig.totalEffectiveKeys})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pmsSearchQuery,
                        onValueChange = { pmsSearchQuery = it },
                        placeholder = { Text("Поиск ключа PmsKey…") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pms_keys_search_input")
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayEntries, key = { it.key }) { (k, v) ->
                            val isFromServer = pmsConfig.hasServerValue(k)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isFromServer) 0.7f else 0.35f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = k,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isFromServer) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = v,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isFromServer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onForceRealtimeSync() },
                    modifier = Modifier.testTag("pms_keys_sync_button")
                ) {
                    Text("Обновить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPmsKeysDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }

    fun refreshDevices() {
        scope.launch {
            loading = true
            sessions = onFetchSessions()
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        sessions = onFetchSessions()
        loading = false
    }

    SettingsSubScaffold(title = strings.security, onBack = onBack) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "two_factor_card") {
                FluxFlowEntrance(delayMs = 20, offsetYDp = 16f) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenTwoFactor)
                            .testTag("security_open_twofa_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Двухфакторная защита (2FA)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (twoFactorStatus.isEnabled) {
                                            if (twoFactorStatus.hint.isNotBlank()) "Включена • Подсказка: ${twoFactorStatus.hint}"
                                            else "Облачный пароль установлен"
                                        } else {
                                            "Установка, смена, подсказка и сброс пароля MAX"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (twoFactorStatus.isEnabled) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = if (twoFactorStatus.isEnabled) "Вкл" else "Настроить",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (twoFactorStatus.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "passcode_card") {
                FluxFlowEntrance(delayMs = 50, offsetYDp = 18f) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(strings.passcodeLock, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = if (prefs.passcodeEnabled) "Код-пароль активен" else "Защита входа в приложение",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = prefs.passcodeEnabled,
                                    onCheckedChange = { enable ->
                                        if (enable) {
                                            pinInput = ""
                                            showPinDialog = true
                                        } else {
                                            onSetPasscode(false, "")
                                        }
                                    },
                                    modifier = Modifier.testTag("security_passcode_switch")
                                )
                            }

                            if (prefs.passcodeEnabled) {
                                OutlinedButton(
                                    onClick = {
                                        pinInput = ""
                                        showPinDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("security_change_pin_btn")
                                ) {
                                    Text("Сменить 4-значный код-пароль")
                                }

                                if (biometricAvailable) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = "Отпечаток пальца / Face ID",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Быстрая разблокировка биометрией",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = prefs.biometricUnlockEnabled,
                                            onCheckedChange = onSetBiometricUnlock,
                                            modifier = Modifier.testTag("security_biometric_switch")
                                        )
                                    }
                                }

                                Text(
                                    text = "Автоблокировка после сворачивания",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf(-1 to "Сразу", 1 to "1м", 5 to "5м", 15 to "15м", 0 to "Выкл").forEach { (mins, lbl) ->
                                        val selected = prefs.autoLockMinutes == mins
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onAutoLockMinutesChange(mins) }
                                                .testTag("security_autolock_$mins")
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "blacklist_quick_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenBlacklist)
                        .testTag("security_open_blacklist_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Чёрный список", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Управление заблокированными пользователями MAX",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "$blockedCount",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            item(key = "vpn_bypass_card") {
                FluxFlowEntrance(delayMs = 80, offsetYDp = 18f) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VpnKey,
                                        contentDescription = strings.vpnBypassTitle,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = strings.vpnBypassTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = strings.vpnBypassDesc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = prefs.vpnBypassEnabled,
                                    onCheckedChange = onToggleVpnBypass,
                                    modifier = Modifier.testTag("vpn_bypass_switch")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showProtocolDialog = true }
                                    .minimumInteractiveComponentSize()
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_connection_protocol_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Протокол подключения",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when (connectionProtocolMode) {
                                            com.flux.shared.max.MaxConnectionProtocolMode.LEGACY_V12 ->
                                                "Старый (как в 1.1 и 1.2) • TCP api.oneme.ru"
                                            com.flux.shared.max.MaxConnectionProtocolMode.MODERN_V13 ->
                                                "Новый (1.3+ • подпись MAX) • TCP api2.oneme.ru"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(onClick = { showProtocolDialog = true }) {
                                    Text("Изменить")
                                }
                            }
                            if (connectionDiagnostics.isNotBlank() || networkRouteLabel.isNotBlank() || isVpnActive) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                ) {
                                    Text(
                                        text = connectionDiagnostics.ifBlank {
                                            buildString {
                                                if (isVpnActive && connectionProtocolMode != com.flux.shared.max.MaxConnectionProtocolMode.LEGACY_V12) {
                                                    append("VPN • ")
                                                }
                                                append(networkRouteLabel.ifBlank { if (prefs.vpnBypassEnabled) "Direct" else "System" })
                                            }
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showPmsKeysDialog = true }
                                    .minimumInteractiveComponentSize()
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_realtime_pms_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Синхронизация и PmsKeys",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (realtimeSyncState.isLive) "Реальное время активно" else "Ожидание соединения")
                                            append(" • push: ${realtimeSyncState.pushEventsCount}")
                                            append(" • PmsKeys: ${pmsConfig.totalServerKeys}/${pmsConfig.totalEffectiveKeys}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = onForceRealtimeSync,
                                    modifier = Modifier.testTag("settings_force_realtime_sync_button")
                                ) {
                                    Text("Синхр.")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "sessions_header") {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${strings.activeSessions} (${sessions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = { refreshDevices() },
                        enabled = !loading,
                        modifier = Modifier.testTag("refresh_sessions_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = strings.refreshSessions, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.refreshSessions)
                    }
                }
            }

            if (sessions.any { !it.isCurrent }) {
                item(key = "terminate_all_others") {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                terminatingAll = true
                                val ok = onTerminateAllOtherSessions()
                                if (ok) {
                                    sessions = onFetchSessions()
                                }
                                terminatingAll = false
                            }
                        },
                        enabled = !terminatingAll,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("terminate_all_other_sessions_button")
                    ) {
                        if (terminatingAll) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(strings.terminateAllOthers)
                    }
                }
            }

            if (loading) {
                item(key = "sessions_loading") {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (sessions.isEmpty()) {
                item(key = "sessions_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.noChatsTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (session.isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (session.isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val sessionTitle = listOf(session.deviceModel, session.applicationName)
                                            .map { it.trim() }
                                            .filter { it.isNotBlank() }
                                            .distinctBy { it.lowercase() }
                                            .joinToString(" • ")
                                            .ifBlank { "Устройство MAX" }
                                        Text(
                                            text = sessionTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (session.isCurrent) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = strings.currentDeviceBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    val metaLine = listOf(
                                        session.platform,
                                        session.country,
                                        session.ipAddress.takeIf { it.isNotBlank() }?.let { "IP: $it" }.orEmpty()
                                    ).filter { it.isNotBlank() }.joinToString(" • ")
                                    if (metaLine.isNotBlank()) {
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = if (session.isCurrent) strings.online
                                        else MaxUiHelpers.formatTimestamp(session.lastActiveDate),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (!session.isCurrent) {
                                TextButton(onClick = {
                                    scope.launch {
                                        if (onTerminateSession(session.id)) {
                                            sessions = sessions.filterNot { it.id == session.id }
                                        }
                                    }
                                }) {
                                    Text(strings.terminateSession, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(strings.passcodeLock) },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("PIN (4 цифры)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSetPasscode(true, pinInput)
                        showPinDialog = false
                    },
                    enabled = pinInput.length == 4
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun AppearanceSettingsScreen(
    strings: FluxStrings,
    prefs: UserAppPreferences,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentChange: (FluxAccentPreset) -> Unit,
    onTextSizeChange: (Float) -> Unit,
    onWallpaperChange: (FluxWallpaperPreset) -> Unit = {},
    onBubbleCornerChange: (Float) -> Unit = {},
    onCompactModeChange: (Boolean) -> Unit = {},
    onAnimationsChange: (Boolean) -> Unit = {},
    onGlassHeaderChange: (Boolean) -> Unit = {},
    onChatDesignChange: (com.example.ui.theme.ChatDesignStyle) -> Unit = {},
    onGlassInterfaceChange: (Boolean) -> Unit = {},
    onNavStyleChange: (com.example.ui.theme.NavigationBarStyle) -> Unit = {},
    onAnimationSpeedChange: (AnimationSpeedMode) -> Unit = {},
    onMaterial3ExpressiveChange: (Boolean) -> Unit = {},
    onCustomColorsEnabledChange: (Boolean) -> Unit = {},
    onCustomColorHexChange: (String, Long) -> Unit = { _, _ -> },
    onResetCustomColors: () -> Unit = {},
    onUltraOptimizationChange: (Boolean) -> Unit = {}
) {
    val isDark = when (prefs.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val fluxColors = LocalFluxColors.current
    val visual = LocalFluxVisualConfig.current
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    val cornerDp = prefs.bubbleCornerDp.coerceIn(10f, 26f)
    val tailDp = (cornerDp * 0.3f).coerceAtLeast(4f)

    var selectedColorSlot by remember { mutableStateOf("primary") }
    val slotItems = remember(prefs.language) {
        if (prefs.language == AppLanguage.RU) {
            listOf(
                "primary" to "Акцент",
                "outgoing" to "Исходящие",
                "incoming" to "Входящие",
                "wallpaper_top" to "Верх обоев",
                "wallpaper_bottom" to "Низ обоев"
            )
        } else {
            listOf(
                "primary" to "Accent",
                "outgoing" to "Outgoing",
                "incoming" to "Incoming",
                "wallpaper_top" to "BG Top",
                "wallpaper_bottom" to "BG Bottom"
            )
        }
    }
    val activeSlotColor = remember(selectedColorSlot, prefs, fluxColors, isDark) {
        when (selectedColorSlot) {
            "primary" -> prefs.customPrimaryHex?.let { Color(it.toInt()) }
                ?: if (isDark) prefs.accentPreset.primaryDark else prefs.accentPreset.primaryLight
            "outgoing" -> prefs.customOutgoingBubbleHex?.let { Color(it.toInt()) } ?: fluxColors.outgoingBubble
            "incoming" -> prefs.customIncomingBubbleHex?.let { Color(it.toInt()) } ?: fluxColors.incomingBubble
            "wallpaper_top" -> prefs.customWallpaperTopHex?.let { Color(it.toInt()) }
                ?: (if (isDark) prefs.wallpaperPreset.darkColors.first() else prefs.wallpaperPreset.lightColors.first())
            else -> prefs.customWallpaperBottomHex?.let { Color(it.toInt()) }
                ?: (if (isDark) prefs.wallpaperPreset.darkColors.last() else prefs.wallpaperPreset.lightColors.last())
        }
    }
    val hsvInit = remember(selectedColorSlot, activeSlotColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(activeSlotColor.toArgb(), it) }
    }
    var hue by remember(selectedColorSlot, activeSlotColor) { mutableStateOf(hsvInit[0]) }
    var sat by remember(selectedColorSlot, activeSlotColor) { mutableStateOf(hsvInit[1]) }
    var value by remember(selectedColorSlot, activeSlotColor) { mutableStateOf(hsvInit[2]) }

    val curatedSwatches = remember {
        listOf(
            0xFF2B6AF3L, 0xFF6B52EFL, 0xFF1F9D78L, 0xFFE66B4BL, 0xFFC84A98L,
            0xFF0EA5E9L, 0xFF8B5CF6L, 0xFFD9ECFFL, 0xFFE7E2FFL, 0xFFFFFFFFL,
            0xFFF6F9FFL, 0xFF1E2433L
        )
    }

    SettingsSubScaffold(title = strings.appearance, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Ultra Optimization mode for weak / low-end devices
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (prefs.ultraOptimizationEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    width = if (prefs.ultraOptimizationEnabled) 1.5.dp else 1.dp,
                    color = if (prefs.ultraOptimizationEnabled) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ultra_optimization_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUltraOptimizationChange(!prefs.ultraOptimizationEnabled) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (prefs.language == AppLanguage.RU) {
                                "Ультра-оптимизация (слабые устройства)"
                            } else {
                                "Ultra Optimization (Low-End Devices)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (prefs.language == AppLanguage.RU) {
                                "Отключает стекло, градиенты, анимации, авто-воспроизведение стикеров и видео, снижает расход ОЗУ"
                            } else {
                                "Disables glass, gradients, animations, sticker/video auto-play and reduces RAM usage"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.ultraOptimizationEnabled,
                        onCheckedChange = onUltraOptimizationChange,
                        modifier = Modifier.testTag("ultra_optimization_switch")
                    )
                }
            }

            // Single unified Glass Interface switch + live preview + Navigation Bar
            FluxFlowEntrance(delayMs = 10, offsetYDp = 16f) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Дизайн чатов",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val isGlassOn = prefs.glassInterfaceEnabled || prefs.chatDesignStyle == com.example.ui.theme.ChatDesignStyle.GLASS
                    DesignMiniPreviewCard(
                        design = if (isGlassOn) com.example.ui.theme.ChatDesignStyle.GLASS else com.example.ui.theme.ChatDesignStyle.MODERN
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Стеклянный интерфейс",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Полупрозрачные панели и пузыри (оптимизировано для слабых устройств)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isGlassOn,
                                onCheckedChange = { enabled ->
                                    onGlassInterfaceChange(enabled)
                                    onChatDesignChange(
                                        if (enabled) com.example.ui.theme.ChatDesignStyle.GLASS
                                        else com.example.ui.theme.ChatDesignStyle.MODERN
                                    )
                                },
                                modifier = Modifier.testTag("appearance_glass_toggle")
                            )
                        }
                    }

                    Text(
                        text = "Панель навигации",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            com.example.ui.theme.NavigationBarStyle.RAIL to "С полоской",
                            com.example.ui.theme.NavigationBarStyle.BOTTOM_BAR to "Без полоски (снизу)"
                        ).forEach { (navStyle, label) ->
                            val selected = prefs.navigationBarStyle == navStyle
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onNavStyleChange(navStyle) }
                                    .testTag("appearance_nav_${navStyle.id}")
                            ) {
                                Box(modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FluxFlowEntrance(delayMs = 20, offsetYDp = 18f) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.themeMode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.SYSTEM to strings.themeSystem,
                            ThemeMode.LIGHT to strings.themeLight,
                            ThemeMode.DARK to strings.themeDark
                        ).forEach { (mode, label) ->
                            val selected = prefs.themeMode == mode
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onThemeModeChange(mode) }
                                    .testTag("theme_mode_${mode.name.lowercase()}")
                            ) {
                                Box(modifier = Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            // Material 3 Expressive Card
            FluxFlowEntrance(delayMs = 70, offsetYDp = 18f) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = strings.material3ExpressiveLabel,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = strings.material3ExpressiveLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = strings.material3ExpressiveDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.material3Expressive,
                            onCheckedChange = onMaterial3ExpressiveChange,
                            modifier = Modifier.testTag("m3_expressive_switch")
                        )
                    }
                }
            }

            // Animation Pacing Card
            FluxFlowEntrance(delayMs = 110, offsetYDp = 18f) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.animationSpeedLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AnimationSpeedMode.SLOW_SMOOTH to strings.animationSlowSmooth,
                            AnimationSpeedMode.MEDIUM to strings.animationMedium,
                            AnimationSpeedMode.OFF to strings.animationOff
                        ).forEach { (speed, label) ->
                            val selected = prefs.animationSpeed == speed
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onAnimationSpeedChange(speed) }
                                    .testTag("anim_speed_${speed.id}")
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 11.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(strings.accentColor, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FluxAccentPreset.entries.forEach { preset ->
                    val selected = prefs.accentPreset == preset
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                        modifier = Modifier
                            .size(54.dp)
                            .clickable { onAccentChange(preset) }
                            .testTag("accent_preset_${preset.id}")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth().background(preset.stripeA))
                            Box(modifier = Modifier.weight(1f).fillMaxWidth().background(preset.stripeB))
                        }
                    }
                }
            }

            // Custom Color Studio
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.ColorLens, contentDescription = strings.customColorsTitle, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(strings.customColorsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(strings.customColorsDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(
                            checked = prefs.customColorsEnabled,
                            onCheckedChange = onCustomColorsEnabledChange,
                            modifier = Modifier.testTag("custom_colors_switch")
                        )
                    }

                    AnimatedVisibility(
                        visible = prefs.customColorsEnabled,
                        enter = fadeIn(tween(animMs, easing = FastOutSlowInEasing)) + expandVertically(tween(animMs, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween((animMs * 0.65f).toInt().coerceAtLeast(1))) + shrinkVertically(tween((animMs * 0.65f).toInt().coerceAtLeast(1)))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                slotItems.forEach { (slotId, label) ->
                                    FilterChip(
                                        selected = selectedColorSlot == slotId,
                                        onClick = { selectedColorSlot = slotId },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                curatedSwatches.forEach { swatchHex ->
                                    val swatchColor = Color(swatchHex.toInt())
                                    Surface(
                                        shape = CircleShape,
                                        color = swatchColor,
                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clickable {
                                                onCustomColorHexChange(selectedColorSlot, swatchHex)
                                            }
                                    ) {}
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Оттенок (${hue.toInt()}°)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = hue,
                                    onValueChange = { nextHue ->
                                        hue = nextHue
                                        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                        onCustomColorHexChange(selectedColorSlot, argb.toLong() and 0xFFFFFFFFL)
                                    },
                                    valueRange = 0f..360f
                                )
                                Text("Насыщенность (${(sat * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = sat,
                                    onValueChange = { nextSat ->
                                        sat = nextSat
                                        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                        onCustomColorHexChange(selectedColorSlot, argb.toLong() and 0xFFFFFFFFL)
                                    },
                                    valueRange = 0f..1f
                                )
                                Text("Яркость (${(value * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Slider(
                                    value = value,
                                    onValueChange = { nextVal ->
                                        value = nextVal
                                        val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
                                        onCustomColorHexChange(selectedColorSlot, argb.toLong() and 0xFFFFFFFFL)
                                    },
                                    valueRange = 0.12f..1f
                                )
                            }

                            OutlinedButton(
                                onClick = onResetCustomColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_custom_colors_button")
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.resetColorsAction)
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(strings.chatWallpaperLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FluxWallpaperPreset.entries.forEach { wp ->
                    val selected = prefs.wallpaperPreset == wp
                    val colors = if (isDark) wp.darkColors else wp.lightColors
                    val title = if (prefs.language == AppLanguage.RU) wp.titleRu else wp.titleEn
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .width(86.dp)
                            .clickable { onWallpaperChange(wp) }
                            .testTag("wallpaper_preset_${wp.id}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                if (selected) 2.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(colors)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(4.dp).size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "${strings.bubbleRoundnessLabel}: ${cornerDp.toInt()} dp",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = cornerDp,
                onValueChange = onBubbleCornerChange,
                valueRange = 10f..26f
            )

            Text(
                text = "${strings.textSize}: ${prefs.chatTextSizeSp.toInt()} sp",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Slider(
                value = prefs.chatTextSizeSp,
                onValueChange = onTextSizeChange,
                valueRange = 13f..20f
            )

            // Live two-bubble preview (respecting custom wallpaper & custom bubble colors)
            val previewWpColors = if (prefs.customColorsEnabled &&
                prefs.customWallpaperTopHex != null &&
                prefs.customWallpaperBottomHex != null
            ) {
                listOf(
                    Color(prefs.customWallpaperTopHex.toInt()),
                    Color(prefs.customWallpaperBottomHex.toInt())
                )
            } else if (isDark) {
                prefs.wallpaperPreset.darkColors
            } else {
                prefs.wallpaperPreset.lightColors
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(previewWpColors))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = cornerDp.dp,
                            topEnd = cornerDp.dp,
                            bottomStart = tailDp.dp,
                            bottomEnd = cornerDp.dp
                        ),
                        color = fluxColors.incomingBubble,
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Text(
                            text = "Привет! Как дела в MAX?",
                            fontSize = prefs.chatTextSizeSp.sp,
                            color = fluxColors.incomingBubbleText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = cornerDp.dp,
                            topEnd = cornerDp.dp,
                            bottomStart = cornerDp.dp,
                            bottomEnd = tailDp.dp
                        ),
                        color = fluxColors.outgoingBubble,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Отлично! Оформление flux на высоте ✨",
                            fontSize = prefs.chatTextSizeSp.sp,
                            color = fluxColors.outgoingBubbleText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            HorizontalDivider()

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.compactModeLabel, style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = prefs.compactMode, onCheckedChange = onCompactModeChange)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.glassHeaderLabel, style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = prefs.glassHeaderEnabled, onCheckedChange = onGlassHeaderChange)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.animationsEnabledLabel, style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = prefs.animationsEnabled, onCheckedChange = onAnimationsChange)
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsSettingsScreen(
    strings: FluxStrings,
    prefs: UserAppPreferences = UserAppPreferences(),
    mutedChats: List<ChatItemUi> = emptyList(),
    onBack: () -> Unit,
    onFetchScopes: suspend () -> Triple<ScopeNotificationUi, ScopeNotificationUi, ScopeNotificationUi>,
    onUpdateScope: (Int, Boolean, Boolean) -> Unit,
    onUpdateNotifToggle: (String, Boolean) -> Unit = { _, _ -> },
    onUnmuteChat: (Long) -> Unit = {},
    onResetNotifications: () -> Unit = {},
    backgroundSyncEnabled: Boolean = true,
    onToggleBackgroundSync: (Boolean) -> Unit = {},
    showBackgroundNotification: Boolean = true,
    onToggleShowBackgroundNotification: (Boolean) -> Unit = {},
    isBackgroundServiceRunning: Boolean = false
) {
    val context = LocalContext.current
    var priv by remember(prefs.notifPrivateMuted, prefs.notifPrivatePreview) {
        mutableStateOf(ScopeNotificationUi(prefs.notifPrivateMuted, prefs.notifPrivatePreview))
    }
    var grp by remember(prefs.notifGroupMuted, prefs.notifGroupPreview) {
        mutableStateOf(ScopeNotificationUi(prefs.notifGroupMuted, prefs.notifGroupPreview))
    }
    var ch by remember(prefs.notifChannelMuted, prefs.notifChannelPreview) {
        mutableStateOf(ScopeNotificationUi(prefs.notifChannelMuted, prefs.notifChannelPreview))
    }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val res = onFetchScopes()
        priv = res.first
        grp = res.second
        ch = res.third
        loading = false
    }

    SettingsSubScaffold(title = strings.notifications, onBack = onBack) {
        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Master notification switch
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Все уведомления",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (prefs.notificationsMasterEnabled) {
                                    "Уведомления о сообщениях и звонках включены"
                                } else {
                                    "Все уведомления приложения полностью отключены"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.notificationsMasterEnabled,
                            onCheckedChange = { onUpdateNotifToggle("master", it) },
                            modifier = Modifier.testTag("notif_master_switch")
                        )
                    }
                }

                // Background sync & battery card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = strings.backgroundSyncLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isBackgroundServiceRunning) {
                                            Color(0xFF22C573).copy(alpha = 0.20f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ) {
                                        Text(
                                            text = if (isBackgroundServiceRunning) "Активна" else "Остановлена",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = if (isBackgroundServiceRunning) {
                                                Color(0xFF15803D)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(strings.backgroundSyncDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = backgroundSyncEnabled,
                                onCheckedChange = onToggleBackgroundSync,
                                modifier = Modifier.testTag("background_sync_switch")
                            )
                        }
                        if (backgroundSyncEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = "Показывать плашку в шторке",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Рекомендуется оставить включённой — так система не усыпит соединение, уведомления и входящие звонки в фоне.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = showBackgroundNotification,
                                    onCheckedChange = onToggleShowBackgroundNotification,
                                    modifier = Modifier.testTag("show_bg_notif_switch")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.30f))
                            OutlinedButton(
                                onClick = {
                                    val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    val opened = runCatching { context.startActivity(batteryIntent) }.isSuccess
                                    if (!opened) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:${context.packageName}")
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_battery_settings_button")
                            ) {
                                Text("Настройки батареи (без ограничений)")
                            }
                            if (com.example.notifications.FluxNotificationHelper.isHuaweiOrHonorDevice()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Для Huawei / Honor: откройте «Запуск приложений», найдите flux, переключите на «Управление вручную» и включите Автозапуск, Косвенный запуск и Работу в фоновом режиме.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    com.example.notifications.FluxNotificationHelper.openOemAutoLaunchSettings(context)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_autostart_settings_button")
                            ) {
                                Text(
                                    if (com.example.notifications.FluxNotificationHelper.isHuaweiOrHonorDevice()) {
                                        "Запуск приложений (Huawei / Honor)"
                                    } else {
                                        "Автозапуск и фоновая работа (Huawei / Xiaomi / ОС)"
                                    }
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    com.example.notifications.FluxNotificationHelper.openAppNotificationSettings(context)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_system_notif_settings_button")
                            ) {
                                Text("Системные каналы уведомлений")
                            }
                        }
                    }
                }

                if (prefs.notificationsMasterEnabled) {
                    NotificationScopeCard(
                        title = strings.privateChats,
                        strings = strings,
                        state = priv,
                        soundEnabled = prefs.notifPrivateSound,
                        vibrateEnabled = prefs.notifPrivateVibrate,
                        onSoundChange = { onUpdateNotifToggle("priv_sound", it) },
                        onVibrateChange = { onUpdateNotifToggle("priv_vibrate", it) }
                    ) { muted, preview ->
                        priv = ScopeNotificationUi(muted, preview)
                        onUpdateScope(0, muted, preview)
                    }
                    NotificationScopeCard(
                        title = strings.groups,
                        strings = strings,
                        state = grp,
                        soundEnabled = prefs.notifGroupSound,
                        vibrateEnabled = prefs.notifGroupVibrate,
                        onSoundChange = { onUpdateNotifToggle("grp_sound", it) },
                        onVibrateChange = { onUpdateNotifToggle("grp_vibrate", it) }
                    ) { muted, preview ->
                        grp = ScopeNotificationUi(muted, preview)
                        onUpdateScope(1, muted, preview)
                    }
                    NotificationScopeCard(
                        title = strings.channels,
                        strings = strings,
                        state = ch,
                        soundEnabled = prefs.notifChannelSound,
                        vibrateEnabled = prefs.notifChannelVibrate,
                        onSoundChange = { onUpdateNotifToggle("ch_sound", it) },
                        onVibrateChange = { onUpdateNotifToggle("ch_vibrate", it) }
                    ) { muted, preview ->
                        ch = ScopeNotificationUi(muted, preview)
                        onUpdateScope(2, muted, preview)
                    }

                    // Calls & Events
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Звонки и события", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            NotifToggleRow("Входящие звонки", prefs.notifCallsEnabled) {
                                onUpdateNotifToggle("calls_enabled", it)
                            }
                            NotifToggleRow("Вибрация при звонке", prefs.notifCallsVibrate) {
                                onUpdateNotifToggle("calls_vibrate", it)
                            }
                            NotifToggleRow("Упоминания (@) и ответы", prefs.notifMentionsReplies) {
                                onUpdateNotifToggle("mentions_replies", it)
                            }
                            NotifToggleRow("Реакции на сообщения", prefs.notifReactions) {
                                onUpdateNotifToggle("reactions", it)
                            }
                            NotifToggleRow("Счётчик непрочитанных на иконке", prefs.notifBadgeCount) {
                                onUpdateNotifToggle("badge_count", it)
                            }
                            NotifToggleRow("Скрывать текст на экране блокировки", prefs.privacyLockScreenHidePreview) {
                                onUpdateNotifToggle("lock_hide_preview", it)
                            }
                        }
                    }

                    // In-app notifications
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("В приложении", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            NotifToggleRow("Звук в приложении", prefs.notifInAppSound) {
                                onUpdateNotifToggle("in_app_sound", it)
                            }
                            NotifToggleRow("Вибрация в приложении", prefs.notifInAppVibrate) {
                                onUpdateNotifToggle("in_app_vibrate", it)
                            }
                        }
                    }
                }

                // Muted chats management
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Чаты без звука (${mutedChats.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (mutedChats.isEmpty()) {
                            Text(
                                text = "Нет чатов с отключёнными уведомлениями",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            mutedChats.forEach { mChat ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        FluxAvatar(
                                            title = mChat.title,
                                            localPath = mChat.avatarLocalPath,
                                            size = 36.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = mChat.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                    TextButton(onClick = { onUnmuteChat(mChat.id) }) {
                                        Text("Включить")
                                    }
                                }
                            }
                        }
                    }
                }

                // System channels & reset
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Системные каналы уведомлений Android")
                }

                OutlinedButton(
                    onClick = onResetNotifications,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Сбросить настройки уведомлений")
                }
            }
        }
    }
}

@Composable
private fun NotifToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun NotificationScopeCard(
    title: String,
    strings: FluxStrings,
    state: ScopeNotificationUi,
    soundEnabled: Boolean,
    vibrateEnabled: Boolean,
    onSoundChange: (Boolean) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onChange: (Boolean, Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Switch(
                    checked = !state.muted,
                    onCheckedChange = { enabled -> onChange(!enabled, state.showPreview) }
                )
            }
            if (!state.muted) {
                NotifToggleRow(strings.showPreview, state.showPreview) { preview ->
                    onChange(state.muted, preview)
                }
                NotifToggleRow("Звук", soundEnabled, onSoundChange)
                NotifToggleRow("Вибрация", vibrateEnabled, onVibrateChange)
            }
        }
    }
}

@Composable
fun PrivacySettingsScreen(
    strings: FluxStrings,
    prefs: UserAppPreferences = UserAppPreferences(),
    onBack: () -> Unit,
    onFetchPrivacy: suspend () -> Triple<PrivacyOption, PrivacyOption, PrivacyOption>,
    onUpdatePrivacy: (Int, PrivacyOption) -> Unit,
    onUpdatePrivacyToggle: (String, Boolean) -> Unit = { _, _ -> },
    onAutoLockMinutesChange: (Int) -> Unit = {},
    blockedCount: Int = 0,
    onOpenBlacklist: () -> Unit = {},
    onFetchBlocked: suspend () -> List<BlockedUserUi>,
    onUnblock: (Long) -> Unit
) {
    val entries = PrivacyOption.entries
    var lastSeen by remember(prefs.privacyLastSeen) { mutableStateOf(entries.getOrElse(prefs.privacyLastSeen) { PrivacyOption.EVERYBODY }) }
    var phone by remember(prefs.privacyPhone) { mutableStateOf(entries.getOrElse(prefs.privacyPhone) { PrivacyOption.CONTACTS }) }
    var photo by remember(prefs.privacyPhoto) { mutableStateOf(entries.getOrElse(prefs.privacyPhoto) { PrivacyOption.EVERYBODY }) }
    var calls by remember(prefs.privacyCalls) { mutableStateOf(entries.getOrElse(prefs.privacyCalls) { PrivacyOption.EVERYBODY }) }
    var groups by remember(prefs.privacyGroups) { mutableStateOf(entries.getOrElse(prefs.privacyGroups) { PrivacyOption.CONTACTS }) }
    var forwards by remember(prefs.privacyForwards) { mutableStateOf(entries.getOrElse(prefs.privacyForwards) { PrivacyOption.EVERYBODY }) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val p = onFetchPrivacy()
        lastSeen = p.first
        phone = p.second
        photo = p.third
        onFetchBlocked()
        loading = false
    }

    SettingsSubScaffold(title = strings.privacy, onBack = onBack) {
        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "section_blacklist_nav") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenBlacklist)
                            .testTag("privacy_open_blacklist_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.blockedUsers,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Отдельный список заблокированных с разблокировкой",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = "$blockedCount",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                item(key = "section_visibility") {
                    Text(
                        text = "Серверные настройки MAX",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                item(key = "priv_last_seen") {
                    PrivacyOptionSelector("Последняя активность и онлайн", lastSeen, strings) { opt ->
                        lastSeen = opt
                        onUpdatePrivacy(0, opt)
                    }
                }
                item(key = "priv_phone") {
                    PrivacyOptionSelector("Номер телефона", phone, strings) { opt ->
                        phone = opt
                        onUpdatePrivacy(1, opt)
                    }
                }
                item(key = "priv_photo") {
                    PrivacyOptionSelector("Фотография профиля", photo, strings) { opt ->
                        photo = opt
                        onUpdatePrivacy(2, opt)
                    }
                }
                item(key = "priv_calls") {
                    PrivacyOptionSelector("Кто может мне звонить", calls, strings) { opt ->
                        calls = opt
                        onUpdatePrivacy(3, opt)
                    }
                }
                item(key = "priv_groups") {
                    PrivacyOptionSelector("Кто может приглашать в группы и каналы", groups, strings) { opt ->
                        groups = opt
                        onUpdatePrivacy(4, opt)
                    }
                }
                item(key = "priv_forwards") {
                    PrivacyOptionSelector("Ссылка при пересылке сообщений", forwards, strings) { opt ->
                        forwards = opt
                        onUpdatePrivacy(5, opt)
                    }
                }

                item(key = "section_stealth") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Невидимка и защита",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                item(key = "priv_toggles_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            PrivacyToggleRow(
                                title = "Режим удалёнок",
                                subtitle = "Сохранять сообщения, удалённые собеседником, с красной меткой «Удалено»",
                                checked = prefs.privacyKeepDeletedMessages,
                                testTag = "privacy_keep_deleted_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("keep_deleted", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Режим изменений",
                                subtitle = "Сохранять историю редактирования сообщений и показывать прошлые версии",
                                checked = prefs.privacyKeepEditHistory,
                                testTag = "privacy_keep_edit_history_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("keep_edit_history", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Поиск по номеру телефона",
                                subtitle = "Разрешить находить ваш профиль MAX по номеру",
                                checked = prefs.privacyFindByPhone,
                                testTag = "privacy_find_by_phone_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("find_by_phone", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Скрыть «печатает…»",
                                subtitle = "Собеседники не увидят индикатор набора текста",
                                checked = prefs.privacyHideTyping,
                                testTag = "privacy_hide_typing_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("hide_typing", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Режим невидимки (чтение)",
                                subtitle = "Не отправлять отметки о прочтении сообщений",
                                checked = prefs.privacyGhostRead,
                                testTag = "privacy_ghost_read_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("ghost_read", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Невидимка для историй",
                                subtitle = "Просматривать истории контактов и каналов без отметки о просмотре",
                                checked = prefs.privacyAntiStoryView,
                                testTag = "privacy_anti_story_view_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("anti_story_view", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Следить за онлайном",
                                subtitle = "Запоминать, когда собеседник был в сети, даже если время скрыто",
                                checked = prefs.privacyTrackOnline,
                                testTag = "privacy_track_online_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("track_online", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Запретить скриншоты и запись",
                                subtitle = "Скрывает экран flux на снимках и в списке недавних",
                                checked = prefs.privacyBlockScreenshots,
                                testTag = "privacy_block_screenshots_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("block_screenshots", it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            PrivacyToggleRow(
                                title = "Скрывать текст на экране блокировки",
                                subtitle = "На заблокированном экране показывать «Новое сообщение»",
                                checked = prefs.privacyLockScreenHidePreview,
                                testTag = "privacy_lock_hide_preview_switch",
                                onCheckedChange = { onUpdatePrivacyToggle("lock_hide_preview", it) }
                            )
                        }
                    }
                }

                item(key = "priv_autolock") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Автоблокировка код-паролем",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (prefs.passcodeEnabled) {
                                    "Блокировать приложение после сворачивания"
                                } else {
                                    "Включите код-пароль в разделе «Безопасность»"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(-1 to "Сразу", 1 to "1м", 5 to "5м", 15 to "15м", 0 to "Выкл").forEach { (mins, lbl) ->
                                    val selected = prefs.autoLockMinutes == mins
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onAutoLockMinutesChange(mins) }
                                            .testTag("autolock_option_$mins")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 3.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (checked) "Вкл" else "Выкл",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PrivacyOptionSelector(
    label: String,
    current: PrivacyOption,
    strings: FluxStrings,
    onSelect: (PrivacyOption) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                val currentLabel = when (current) {
                    PrivacyOption.EVERYBODY -> strings.everybody
                    PrivacyOption.CONTACTS -> strings.myContacts
                    PrivacyOption.NOBODY -> strings.nobody
                }
                Text(
                    text = currentLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    PrivacyOption.EVERYBODY to strings.everybody,
                    PrivacyOption.CONTACTS to strings.myContacts,
                    PrivacyOption.NOBODY to strings.nobody
                ).forEach { (opt, text) ->
                    val selected = current == opt
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelect(opt) }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StorageCacheSettingsScreen(
    strings: FluxStrings,
    prefs: UserAppPreferences,
    onBack: () -> Unit,
    onMeasureCache: () -> FluxCacheStats,
    onClearCache: ((FluxCacheStats) -> Unit) -> Unit,
    onClearCacheCategories: (Set<FluxCacheCategory>, (FluxCacheStats) -> Unit) -> Unit = { _, cb -> onClearCache(cb) },
    onToggleAutoClean: (Boolean) -> Unit,
    onSelectMaxCacheMb: (Int) -> Unit
) {
    var stats by remember { mutableStateOf(onMeasureCache()) }
    var clearing by remember { mutableStateOf(false) }
    var selectedCategories by remember { mutableStateOf(FluxCacheCategory.entries.toSet()) }

    val categoryColors = remember {
        mapOf(
            FluxCacheCategory.PHOTOS to Color(0xFF3B82F6),
            FluxCacheCategory.VIDEOS to Color(0xFFA855F7),
            FluxCacheCategory.AUDIO to Color(0xFF10B981),
            FluxCacheCategory.FILES to Color(0xFFF59E0B),
            FluxCacheCategory.STICKERS_OTHER to Color(0xFFEC4899)
        )
    }

    val selectedBytes = remember(stats, selectedCategories) {
        selectedCategories.sumOf { stats.bytesFor(it) }
    }

    SettingsSubScaffold(title = "Данные и кеш", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Telegram-style circular Donut Chart hero card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val emptyRingColor = MaterialTheme.colorScheme.surfaceVariant
                    Box(
                        modifier = Modifier.size(168.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 16.dp.toPx()
                            val inset = strokeW / 2f + 2.dp.toPx()
                            val arcSize = androidx.compose.ui.geometry.Size(
                                size.width - inset * 2f,
                                size.height - inset * 2f
                            )
                            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                            drawArc(
                                color = emptyRingColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = strokeW,
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                                )
                            )
                            val activeBytes = stats.totalBytes.coerceAtLeast(0L)
                            if (activeBytes > 0L) {
                                var startAngle = -90f
                                val activeEntries = FluxCacheCategory.entries.filter { stats.bytesFor(it) > 0L }
                                val gapDeg = if (activeEntries.size > 1) 5f else 0f
                                val usableSweep = (360f - gapDeg * activeEntries.size).coerceAtLeast(180f)
                                activeEntries.forEach { cat ->
                                    val bytes = stats.bytesFor(cat)
                                    val sweep = ((bytes.toFloat() / activeBytes.toFloat()) * usableSweep)
                                        .coerceAtLeast(6f)
                                    val isSelected = cat in selectedCategories
                                    val segColor = (categoryColors[cat] ?: Color(0xFF3B82F6))
                                        .copy(alpha = if (isSelected) 1f else 0.28f)
                                    drawArc(
                                        color = segColor,
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = strokeW,
                                            cap = androidx.compose.ui.graphics.StrokeCap.Round
                                        )
                                    )
                                    startAngle += sweep + gapDeg
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = MaxUiHelpers.formatFileSize(stats.totalBytes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Память flux",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (stats.totalBytes > 0L) {
                            "Медиафайлы и кеш хранятся локально для мгновенного открытия и не занимают облако MAX."
                        } else {
                            "Кеш полностью очищен — приложение занимает минимум места на устройстве."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            // Category list card (Telegram style)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Использование по категориям",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    FluxCacheCategory.entries.forEachIndexed { idx, cat ->
                        val checked = cat in selectedCategories
                        val catBytes = stats.bytesFor(cat)
                        val catCount = stats.countFor(cat)
                        val dotColor = categoryColors[cat] ?: MaterialTheme.colorScheme.primary
                        if (idx > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
                                modifier = Modifier.padding(start = 48.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    selectedCategories = if (checked) {
                                        selectedCategories - cat
                                    } else {
                                        selectedCategories + cat
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                                .testTag("cache_category_${cat.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedCategories = if (isChecked) {
                                        selectedCategories + cat
                                    } else {
                                        selectedCategories - cat
                                    }
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (catCount > 0) "$catCount файл(ов)" else "Пусто",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MaxUiHelpers.formatFileSize(catBytes),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (catBytes > 0L) dotColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    clearing = true
                    onClearCacheCategories(selectedCategories) { updated ->
                        stats = updated
                        clearing = false
                    }
                },
                enabled = !clearing && selectedCategories.isNotEmpty(),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("clear_cache_button")
            ) {
                if (clearing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                val label = if (selectedCategories.size == FluxCacheCategory.entries.size) {
                    "Очистить весь кеш (${MaxUiHelpers.formatFileSize(stats.totalBytes)})"
                } else {
                    "Очистить выбранное (${MaxUiHelpers.formatFileSize(selectedBytes)})"
                }
                Text(label, fontWeight = FontWeight.Bold)
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    PrivacyToggleRow(
                        title = "Автоочистка кеша",
                        subtitle = "Автоматически удалять старые временные файлы при запуске",
                        checked = prefs.cacheAutoCleanEnabled,
                        testTag = "cache_autoclean_switch",
                        onCheckedChange = onToggleAutoClean
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Максимальный размер кеша",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(50, 100, 200, 500).forEach { mb ->
                            val selected = prefs.cacheMaxSizeMb == mb
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onSelectMaxCacheMb(mb)
                                        stats = onMeasureCache()
                                    }
                                    .testTag("cache_limit_$mb")
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = "$mb МБ",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun CacheStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun LanguageSettingsScreen(
    strings: FluxStrings,
    currentLanguage: AppLanguage,
    onBack: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    SettingsSubScaffold(title = strings.appLanguageLabel, onBack = onBack) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            AppLanguage.entries.forEach { lang ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectLanguage(lang) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(lang.displayName, style = MaterialTheme.typography.titleMedium)
                    RadioButton(
                        selected = currentLanguage == lang,
                        onClick = { onSelectLanguage(lang) }
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun BusinessToolsScreen(
    strings: FluxStrings,
    folders: List<ChatFolderUi>,
    quickReplies: List<String>,
    onBack: () -> Unit,
    onSaveQuickReplies: (List<String>) -> Unit,
    onCreateFolder: suspend (String, Boolean, Boolean, Boolean, Boolean) -> Result<Unit> = { _, _, _, _, _ -> Result.success(Unit) },
    onOpenSavedMessages: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var newTemplate by remember { mutableStateOf("") }
    var showCreateFolder by remember { mutableStateOf(false) }

    SettingsSubScaffold(title = strings.fluxForBusiness, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSavedMessages)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Bookmark, contentDescription = null)
                    Text(strings.savedMessages, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.foldersLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { showCreateFolder = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.createFolder)
                }
            }
            if (folders.isEmpty()) {
                Text("Папки хранятся локально и синхронизируются с аккаунтом Макс.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                folders.forEach { folder ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(folder.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            HorizontalDivider()

            Text("Быстрые ответы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newTemplate,
                    onValueChange = { newTemplate = it },
                    placeholder = { Text("Шаблон быстрого ответа…") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )
                IconButton(
                    onClick = {
                        if (newTemplate.isNotBlank()) {
                            onSaveQuickReplies(quickReplies + newTemplate.trim())
                            newTemplate = ""
                        }
                    },
                    modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                }
            }

            quickReplies.forEachIndexed { idx, tpl ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tpl, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = {
                            onSaveQuickReplies(quickReplies.filterIndexed { i, _ -> i != idx })
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolder) {
        CreateFolderDialog(
            strings = strings,
            onDismiss = { showCreateFolder = false },
            onCreate = { title, grp, ch, cnt, bots ->
                scope.launch {
                    onCreateFolder(title, grp, ch, cnt, bots)
                    showCreateFolder = false
                }
            }
        )
    }
}

@Composable
fun AccountsSettingsScreen(
    strings: FluxStrings,
    accounts: List<AccountSlotUi>,
    activeAccountId: String,
    onBack: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onRemoveAccount: (String) -> Unit
) {
    SettingsSubScaffold(title = strings.accountsLabel, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            accounts.forEach { acc ->
                val isActive = acc.id == activeAccountId
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSwitchAccount(acc.id) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            FluxAvatar(title = acc.displayName.ifBlank { "A" }, localPath = null, size = 44.dp)
                            Column {
                                Text(
                                    text = acc.displayName.ifBlank { strings.accountsLabel },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (acc.phone.isNotBlank()) {
                                    Text(
                                        text = acc.phone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (isActive) {
                            Icon(Icons.Rounded.Check, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                        } else if (accounts.size > 1) {
                            IconButton(onClick = { onRemoveAccount(acc.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onAddAccount,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_account_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.addAccount)
            }
        }
    }
}

@Composable
fun HelpAboutScreen(
    isAbout: Boolean,
    strings: FluxStrings,
    onBack: () -> Unit
) {
    SettingsSubScaffold(title = if (isAbout) strings.aboutApp else strings.help, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FluxLogo(size = 86.dp)
            Text("flux v1.4", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                text = if (isAbout) {
                    "Быстрый и плавный клиент MAX на базе общего ядра Kotlin Multiplatform (Android и iOS) с цифровым ID, поиском по ID, звонками, историями и расширенной приватностью."
                } else {
                    "• Для входа используйте номер телефона с СМС или QR-код MAX.\n• В Настройках под профилем доступен Цифровой ID с QR-кодом и быстрым поиском аккаунтов по ID.\n• В разделе «Разрешения» можно удобно выдать доступ к камере, микрофону, уведомлениям, контактам и геолокации.\n• Переключайте дизайн (Обычный / Стеклянный) и стиль навигации (С полоской / Без полоски) в Настройках → Внешний вид."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isAbout) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Что нового в flux v1.4",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "• Исправлено отображение форматирования текста (жирный, курсив, подчёркнутый, зачёркнутый, моноширинный, спойлер), включая комбинированные стили и сообщения из MAX\n" +
                                "• Исправлена подпись голосовых и аудиосообщений при выделении, ответе и закреплении (больше не отображается как «Фото»)\n" +
                                "• Обновлена конфигурация MAX PMS до актуальной схемы (610 ключей): автоповтор загрузки медиа по новому URL, backoff опкодов, лимиты глобального поиска, опции TTL историй, статус-индикаторы звонков и новые флаги каналов/WebApp",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "История версий",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "v1.3: Поиск по цифровому ID, экран «Разрешения», исправление зеркальности камеры в кружках, стикеры, истории и глубокая оптимизация.\n\n" +
                                "v1.2: Выбор панели навигации, поиск по всему MAX, множественное выделение и пересылка, отмена голоса в опросах, 2FA, статистика историй, права админов и мастер создания групп/каналов.\n\n" +
                                "v1.1: Реакции двойным тапом, расшифровка голосовых и кружков, просмотр прочитавших, видеозвонки WebRTC, обход VPN и кастомные значки.\n\n" +
                                "v1.0: Базовый клиент MAX — чаты, группы, каналы, медиа, голосовые, опросы, стикеры, папки, темы, мультиаккаунт и PIN-код.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PasscodeLockOverlay(
    strings: FluxStrings,
    onUnlockAttempt: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FluxLogo(size = 84.dp)
            Spacer(modifier = Modifier.height(20.dp))
            Text(strings.passcodeLock, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = {
                    val digits = it.filter { c -> c.isDigit() }.take(4)
                    pin = digits
                    wrong = false
                    if (digits.length == 4) {
                        if (!onUnlockAttempt(digits)) {
                            wrong = true
                            pin = ""
                        }
                    }
                },
                label = { Text("PIN") },
                isError = wrong,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                trailingIcon = {
                    if (pin.length == 4) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                    }
                }
            )
        }
    }
}
