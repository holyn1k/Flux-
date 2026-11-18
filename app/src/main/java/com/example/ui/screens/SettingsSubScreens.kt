package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccountSlotUi
import com.example.data.BlockedUserUi
import com.example.data.ChatFolderUi
import com.example.data.MaxUiHelpers
import com.example.data.PrivacyOption
import com.example.data.ScopeNotificationUi
import com.example.data.SessionItemUi
import com.example.data.UserAppPreferences
import com.example.data.UserProfileUi
import com.example.localization.AppLanguage
import com.example.localization.FluxStrings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Brush
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxLogo
import com.example.ui.components.FluxPastelBanner
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.FluxWallpaperPreset
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
private fun SettingsSubScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
                        fontWeight = FontWeight.Bold
                    )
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
    onBack: () -> Unit,
    onSaveProfile: suspend (String, String, String, String) -> Result<Unit>,
    onSaveBirthdate: suspend (Int, Int, Int) -> Result<Unit>,
    onUpdatePhotoUri: (Uri) -> Unit,
    onLogOut: () -> Unit
) {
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

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUpdatePhotoUri(uri)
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

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = user?.phoneNumber.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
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
                            onSuccess = { "✓" },
                            onFailure = { it.message ?: "Error" }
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
}

@Composable
fun SecuritySettingsScreen(
    strings: FluxStrings,
    prefs: UserAppPreferences,
    onBack: () -> Unit,
    onSetPasscode: (Boolean, String) -> Unit,
    onFetchSessions: suspend () -> List<SessionItemUi>,
    onTerminateSession: suspend (Long) -> Boolean
) {
    val scope = rememberCoroutineScope()
    var sessions by remember { mutableStateOf<List<SessionItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        sessions = onFetchSessions()
        loading = false
    }

    SettingsSubScaffold(title = strings.security, onBack = onBack) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null)
                            Text(strings.passcodeLock, style = MaterialTheme.typography.titleMedium)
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
                            }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.activeSessions,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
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
                                Column {
                                    Text(
                                        text = "${session.deviceModel} • ${session.applicationName}".trim(' ', '•'),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${session.platform} • ${session.country} (${session.ipAddress})".trim(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
    onGlassHeaderChange: (Boolean) -> Unit = {}
) {
    val isDark = when (prefs.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val fluxColors = LocalFluxColors.current
    val cornerDp = prefs.bubbleCornerDp.coerceIn(10f, 26f)
    val tailDp = (cornerDp * 0.3f).coerceAtLeast(4f)

    SettingsSubScaffold(title = strings.appearance, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(strings.themeMode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    ThemeMode.SYSTEM to strings.themeSystem,
                    ThemeMode.LIGHT to strings.themeLight,
                    ThemeMode.DARK to strings.themeDark
                ).forEach { (mode, label) ->
                    val selected = prefs.themeMode == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onThemeModeChange(mode) }
                    ) {
                        Box(modifier = Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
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

            // Live two-bubble preview
            val previewWpColors = if (isDark) prefs.wallpaperPreset.darkColors else prefs.wallpaperPreset.lightColors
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
    onBack: () -> Unit,
    onFetchScopes: suspend () -> Triple<ScopeNotificationUi, ScopeNotificationUi, ScopeNotificationUi>,
    onUpdateScope: (Int, Boolean, Boolean) -> Unit,
    backgroundSyncEnabled: Boolean = true,
    onToggleBackgroundSync: (Boolean) -> Unit = {}
) {
    var priv by remember { mutableStateOf(ScopeNotificationUi(false, true)) }
    var grp by remember { mutableStateOf(ScopeNotificationUi(false, true)) }
    var ch by remember { mutableStateOf(ScopeNotificationUi(false, true)) }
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
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(strings.backgroundSyncLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(strings.backgroundSyncDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = backgroundSyncEnabled,
                            onCheckedChange = onToggleBackgroundSync,
                            modifier = Modifier.testTag("background_sync_switch")
                        )
                    }
                }

                NotificationScopeCard(strings.privateChats, strings, priv) { muted, preview ->
                    priv = ScopeNotificationUi(muted, preview)
                    onUpdateScope(0, muted, preview)
                }
                NotificationScopeCard(strings.groups, strings, grp) { muted, preview ->
                    grp = ScopeNotificationUi(muted, preview)
                    onUpdateScope(1, muted, preview)
                }
                NotificationScopeCard(strings.channels, strings, ch) { muted, preview ->
                    ch = ScopeNotificationUi(muted, preview)
                    onUpdateScope(2, muted, preview)
                }
            }
        }
    }
}

@Composable
private fun NotificationScopeCard(
    title: String,
    strings: FluxStrings,
    state: ScopeNotificationUi,
    onChange: (Boolean, Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Switch(
                    checked = !state.muted,
                    onCheckedChange = { enabled -> onChange(!enabled, state.showPreview) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.showPreview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Switch(
                    checked = state.showPreview,
                    onCheckedChange = { preview -> onChange(state.muted, preview) }
                )
            }
        }
    }
}

@Composable
fun PrivacySettingsScreen(
    strings: FluxStrings,
    onBack: () -> Unit,
    onFetchPrivacy: suspend () -> Triple<PrivacyOption, PrivacyOption, PrivacyOption>,
    onUpdatePrivacy: (Int, PrivacyOption) -> Unit,
    onFetchBlocked: suspend () -> List<BlockedUserUi>,
    onUnblock: (Long) -> Unit
) {
    var lastSeen by remember { mutableStateOf(PrivacyOption.EVERYBODY) }
    var phone by remember { mutableStateOf(PrivacyOption.CONTACTS) }
    var photo by remember { mutableStateOf(PrivacyOption.EVERYBODY) }
    var blocked by remember { mutableStateOf<List<BlockedUserUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val p = onFetchPrivacy()
        lastSeen = p.first
        phone = p.second
        photo = p.third
        blocked = onFetchBlocked()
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
                item {
                    PrivacyOptionSelector("Последняя активность", lastSeen, strings) { opt ->
                        lastSeen = opt
                        onUpdatePrivacy(0, opt)
                    }
                }
                item {
                    PrivacyOptionSelector("Номер телефона", phone, strings) { opt ->
                        phone = opt
                        onUpdatePrivacy(1, opt)
                    }
                }
                item {
                    PrivacyOptionSelector("Фотография профиля", photo, strings) { opt ->
                        photo = opt
                        onUpdatePrivacy(2, opt)
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(strings.blockedUsers, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                if (blocked.isEmpty()) {
                    item {
                        Text(
                            text = "Нет заблокированных пользователей",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(blocked, key = { it.userId }) { b ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FluxAvatar(title = b.fullName, localPath = b.avatarPath, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(b.fullName, style = MaterialTheme.typography.bodyLarge)
                            }
                            TextButton(onClick = {
                                onUnblock(b.userId)
                                blocked = blocked.filterNot { it.userId == b.userId }
                            }) {
                                Text(strings.unblock)
                            }
                        }
                    }
                }
            }
        }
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    PrivacyOption.EVERYBODY to strings.everybody,
                    PrivacyOption.CONTACTS to strings.myContacts,
                    PrivacyOption.NOBODY to strings.nobody
                ).forEach { (opt, text) ->
                    val selected = current == opt
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelect(opt) }
                    ) {
                        Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(text, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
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
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FluxLogo(size = 90.dp)
            Text("flux v1.0", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                text = if (isAbout) {
                    "Лёгкий и плавный клиент Макс на базе общего ядра Kotlin Multiplatform (Android & iOS). Токен сессии, чаты и оформление хранятся локально на устройстве без сторонних серверов."
                } else {
                    "• Для входа используйте номер телефона с СМС или QR-код Макс.\n• Долгое нажатие на чат открывает закрепление, беззвучный режим, архив и удаление.\n• Долгое нажатие на сообщение открывает реакции, ответ, редактирование и пересылку.\n• Боковая полоса и свайп переключают между «Чатами и сообществами» и «Настройками»."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
