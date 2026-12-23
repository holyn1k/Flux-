package com.example.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.PersonAddDisabled
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.localization.FluxStrings
import com.example.data.BlockedUserUi
import com.example.data.UserProfileUi
import com.example.ui.components.FluxAvatar
import com.flux.shared.max.MaxProfilePhoto
import com.flux.shared.max.MaxTwoFactorEmailStepResult
import com.flux.shared.max.MaxTwoFactorStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Native Android BiometricPrompt helper (API 28+, no extra Gradle dependency needed).
 */
object BiometricAuthHelper {
    fun isBiometricAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val res = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            res == BiometricManager.BIOMETRIC_SUCCESS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            @Suppress("DEPRECATION")
            bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        }
    }

    fun promptBiometricUnlock(
        context: Context,
        title: String = "Разблокировка Flux",
        subtitle: String = "Используйте отпечаток пальца или лицо для входа",
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Биометрия не поддерживается на этой версии Android")
            return
        }
        runCatching {
            val executor = context.mainExecutor
            val cancelSignal = CancellationSignal()
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Ввести PIN", executor) { _, _ -> }
                .build()
            prompt.authenticate(
                cancelSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED &&
                            errorCode != 13
                        ) {
                            onError(errString?.toString().orEmpty())
                        }
                    }
                }
            )
        }.onFailure { err ->
            onError(err.message ?: "Не удалось запустить биометрическую проверку")
        }
    }
}

@Composable
fun FluxPasscodeLockScreen(
    strings: FluxStrings,
    biometricEnabled: Boolean,
    onUnlockPinAttempt: (String) -> Boolean,
    onBiometricSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canBiometric = remember(context, biometricEnabled) {
        biometricEnabled && BiometricAuthHelper.isBiometricAvailable(context)
    }
    var enteredPin by remember { mutableStateOf("") }
    var wrongPin by remember { mutableStateOf(false) }
    var bioError by remember { mutableStateOf<String?>(null) }

    fun triggerBiometric() {
        bioError = null
        BiometricAuthHelper.promptBiometricUnlock(
            context = context,
            onSuccess = onBiometricSuccess,
            onError = { if (it.isNotBlank()) bioError = it }
        )
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric) {
            delay(250)
            triggerBiometric()
        }
    }

    fun appendDigit(d: String) {
        if (enteredPin.length >= 4) return
        wrongPin = false
        bioError = null
        val next = enteredPin + d
        enteredPin = next
        if (next.length == 4) {
            if (!onUnlockPinAttempt(next)) {
                wrongPin = true
                scope.launch {
                    delay(450)
                    enteredPin = ""
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .width(340.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = strings.passcodeLock,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Введите код-пароль",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    wrongPin -> "Неверный код-пароль"
                    !bioError.isNullOrBlank() -> bioError!!
                    else -> "Введите 4-значный код-пароль"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (wrongPin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))

            // 4 PIN Dots
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(4) { idx ->
                    val filled = idx < enteredPin.length
                    val dotColor by animateColorAsState(
                        targetValue = when {
                            wrongPin -> MaterialTheme.colorScheme.error
                            filled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                        label = "pin_dot_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(34.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        row.forEach { digit ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .clickable { appendDigit(digit) }
                                    .testTag("pin_key_$digit")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = digit,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    if (canBiometric) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable { triggerBiometric() }
                                .testTag("pin_biometric_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = "Биометрия",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.size(72.dp))
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable { appendDigit("0") }
                            .testTag("pin_key_0")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "0",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (enteredPin.isNotEmpty()) {
                                    enteredPin = enteredPin.dropLast(1)
                                    wrongPin = false
                                }
                            }
                            .testTag("pin_backspace_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "Стереть",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlockedUsersScreen(
    strings: FluxStrings,
    blockedUsers: List<BlockedUserUi>,
    contacts: List<UserProfileUi>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onBlockUser: (Long) -> Unit,
    onUnblockUser: (Long) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val filtered = remember(blockedUsers, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) blockedUsers
        else blockedUsers.filter {
            it.fullName.lowercase().contains(q) ||
                it.username.lowercase().contains(q) ||
                it.userId.toString().contains(q)
        }
    }

    SettingsSubScaffold(
        title = "Чёрный список",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("blacklist_add_button")
            ) {
                Icon(Icons.Rounded.PersonAddDisabled, contentDescription = "Заблокировать контакт")
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("blacklist_refresh_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Заблокированные пользователи не смогут писать вам сообщения и звонить в MAX.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (blockedUsers.isNotEmpty()) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Поиск по чёрному списку") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blacklist_search_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (blockedUsers.isEmpty()) "Чёрный список пуст" else "Никого не найдено",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Нажмите кнопку вверху, чтобы заблокировать пользователя",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.userId }) { user ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FluxAvatar(
                                        title = user.fullName,
                                        localPath = user.avatarPath,
                                        size = 44.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = user.fullName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (user.username.isNotBlank()) "@${user.username}" else "ID: ${user.userId}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { onUnblockUser(user.userId) },
                                    modifier = Modifier.testTag("unblock_user_${user.userId}")
                                ) {
                                    Text(strings.unblock, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val blockedIds = remember(blockedUsers) { blockedUsers.map { it.userId }.toSet() }
        val candidates = remember(contacts, blockedIds) {
            contacts.filter { it.id > 0L && it.id !in blockedIds }
        }
        var contactQuery by remember { mutableStateOf("") }
        val filteredCandidates = remember(candidates, contactQuery) {
            val q = contactQuery.trim().lowercase()
            if (q.isEmpty()) candidates
            else candidates.filter {
                it.fullName.lowercase().contains(q) ||
                    it.phoneNumber.contains(q) ||
                    it.username.lowercase().contains(q)
            }
        }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Заблокировать контакт") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = contactQuery,
                        onValueChange = { contactQuery = it },
                        placeholder = { Text("Имя или номер") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredCandidates.isEmpty()) {
                        Text(
                            text = "Нет доступных контактов",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredCandidates, key = { it.id }) { contact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onBlockUser(contact.id)
                                            showAddDialog = false
                                        }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FluxAvatar(
                                        title = contact.fullName,
                                        localPath = contact.avatarLocalPath,
                                        size = 38.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (contact.phoneNumber.isNotBlank()) {
                                            Text(
                                                text = contact.phoneNumber,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TwoFactorSettingsScreen(
    strings: FluxStrings,
    status: MaxTwoFactorStatus,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSetPassword: suspend (password: String, hint: String, email: String) -> String?,
    onStartPasswordSetup: suspend (password: String, hint: String, email: String) -> MaxTwoFactorEmailStepResult = { p, h, e ->
        val err = onSetPassword(p, h, e)
        MaxTwoFactorEmailStepResult(ok = err == null, requiresEmailCode = false, errorMessage = err)
    },
    onVerifyEmailCode: suspend (trackId: String, code: String, password: String, hint: String, email: String) -> String? = { _, _, _, _, _ -> null },
    onChangePassword: suspend (currentPassword: String, newPassword: String, hint: String) -> String?,
    onUpdateHint: suspend (currentPassword: String, newHint: String) -> String?,
    onRemovePassword: suspend (currentPassword: String, forceReset: Boolean) -> String?
) {
    val scope = rememberCoroutineScope()
    var showSetupWizard by remember { mutableStateOf(false) }
    var activeDialog by remember { mutableStateOf<String?>(null) } // "change", "hint", "disable", "reset"
    var showRestrictionSheet by remember { mutableStateOf(false) }
    var restrictionDetail by remember { mutableStateOf<String?>(null) }
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var hintInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun isMaxTempRestriction(err: String?): Boolean {
        val low = err.orEmpty().lowercase()
        return low.contains("огранич") ||
            low.contains("24") ||
            low.contains("temporar") ||
            low.contains("fresh") ||
            low.contains("session") ||
            low.contains("сеанс") ||
            low.contains("flood") ||
            low.contains("limit")
    }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    if (showSetupWizard) {
        CloudPasswordSetupScreen(
            minPasswordLength = status.minPasswordLength.coerceAtLeast(6),
            initialEmail = status.email,
            onBack = { showSetupWizard = false },
            onStartSetup = onStartPasswordSetup,
            onVerifyEmailCode = onVerifyEmailCode,
            onFinished = {
                showSetupWizard = false
                onRefresh()
            }
        )
        return
    }

    fun openDialog(kind: String) {
        currentPass = ""
        newPass = ""
        confirmPass = ""
        hintInput = status.hint
        emailInput = status.email
        errorMsg = null
        showPasswords = false
        activeDialog = kind
    }

    SettingsSubScaffold(
        title = "Облачный пароль (2FA)",
        onBack = onBack,
        actions = {
            IconButton(
                onClick = {
                    restrictionDetail = null
                    showRestrictionSheet = true
                },
                modifier = Modifier.testTag("twofa_restriction_info_button")
            ) {
                Icon(Icons.Rounded.Info, contentDescription = "О временных ограничениях MAX")
            }
            IconButton(onClick = onRefresh, modifier = Modifier.testTag("twofa_refresh_button")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить статус 2FA")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (status.isEnabled) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
                border = BorderStroke(
                    1.dp,
                    if (status.isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (status.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (status.isEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
                                contentDescription = null,
                                tint = if (status.isEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (status.isEnabled) "Двухфакторная защита включена" else "Облачный пароль не задан",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Дополнительный облачный пароль MAX запрашивается при каждом входе с нового устройства поверх SMS-кода.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (status.isEnabled && status.hint.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                        ) {
                            Text(
                                text = "Подсказка: ${status.hint}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (status.isEnabled && status.email.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Почта восстановления: ${status.email}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!status.isEnabled) {
                Button(
                    onClick = { showSetupWizard = true },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("twofa_enable_button")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Установить облачный пароль", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openDialog("change") }
                                .padding(16.dp)
                                .testTag("twofa_change_password_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Сменить пароль", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text("Задать новый облачный пароль 2FA", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openDialog("hint") }
                                .padding(16.dp)
                                .testTag("twofa_change_hint_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Изменить подсказку", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (status.hint.isNotBlank()) "Текущая: ${status.hint}" else "Подсказка не задана",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openDialog("disable") }
                                .padding(16.dp)
                                .testTag("twofa_disable_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Отключить облачный пароль", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                                Text("Удалить защиту 2FA по текущему паролю", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { openDialog("reset") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("twofa_reset_button")
                ) {
                    Icon(Icons.Rounded.LockReset, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Забыли пароль? Сбросить 2FA")
                }
            }
        }
    }

    val dialog = activeDialog
    if (dialog != null) {
        val visual = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()
        AlertDialog(
            onDismissRequest = { if (!busy) activeDialog = null },
            title = {
                Text(
                    when (dialog) {
                        "enable" -> "Новый облачный пароль"
                        "change" -> "Смена облачного пароля"
                        "hint" -> "Подсказка пароля 2FA"
                        "disable" -> "Отключить 2FA"
                        else -> "Сброс облачного пароля"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (dialog == "reset") {
                        Text(
                            text = "Сброс 2FA отправит запрос на сервер MAX. В целях безопасности сервер может применить задержку перед удалением пароля.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (dialog == "change" || dialog == "hint" || dialog == "disable") {
                            OutlinedTextField(
                                value = currentPass,
                                onValueChange = { currentPass = it; errorMsg = null },
                                label = { Text("Текущий пароль") },
                                singleLine = true,
                                visualTransformation = visual,
                                trailingIcon = {
                                    IconButton(onClick = { showPasswords = !showPasswords }) {
                                        Icon(
                                            if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (dialog == "enable" || dialog == "change") {
                            OutlinedTextField(
                                value = newPass,
                                onValueChange = { newPass = it; errorMsg = null },
                                label = { Text("Новый пароль (мин. ${status.minPasswordLength} симв.)") },
                                singleLine = true,
                                visualTransformation = visual,
                                trailingIcon = if (dialog == "enable") {
                                    {
                                        IconButton(onClick = { showPasswords = !showPasswords }) {
                                            Icon(
                                                if (showPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    }
                                } else null,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = confirmPass,
                                onValueChange = { confirmPass = it; errorMsg = null },
                                label = { Text("Повторите пароль") },
                                singleLine = true,
                                visualTransformation = visual,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (dialog == "enable" || dialog == "change" || dialog == "hint") {
                            OutlinedTextField(
                                value = hintInput,
                                onValueChange = { hintInput = it },
                                label = { Text("Подсказка (необязательно)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (dialog == "enable") {
                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Email для восстановления (необяз.)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        if ((dialog == "enable" || dialog == "change") && newPass != confirmPass) {
                            errorMsg = "Пароли не совпадают"
                            return@Button
                        }
                        scope.launch {
                            busy = true
                            errorMsg = null
                            val err = when (dialog) {
                                "enable" -> onSetPassword(newPass, hintInput, emailInput)
                                "change" -> onChangePassword(currentPass, newPass, hintInput)
                                "hint" -> onUpdateHint(currentPass, hintInput)
                                "disable" -> onRemovePassword(currentPass, false)
                                else -> onRemovePassword("", true)
                            }
                            busy = false
                            if (err == null) {
                                activeDialog = null
                            } else if (isMaxTempRestriction(err)) {
                                activeDialog = null
                                restrictionDetail = err
                                showRestrictionSheet = true
                            } else {
                                errorMsg = err
                            }
                        }
                    }
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text(
                            when (dialog) {
                                "disable" -> "Отключить"
                                "reset" -> "Сбросить 2FA"
                                else -> strings.save
                            }
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { activeDialog = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showRestrictionSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showRestrictionSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.LockClock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
                Text(
                    text = "Аккаунт временно ограничен",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = restrictionDetail?.takeIf { it.isNotBlank() }
                        ?: "После входа на новом устройстве сервер MAX вводит временную защиту (обычно до 24 часов).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Password,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp).size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Двухфакторная аутентификация",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Нельзя установить или снять пароль для входа.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp).size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Завершение сеансов",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Нельзя завершить все сеансы сразу.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "Это ограничения от сервера MAX. Flux на них не влияет.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Button(
                    onClick = { showRestrictionSheet = false },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("account_restriction_ok_button")
                ) {
                    Text("Понятно", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private enum class CloudPasswordWizardStep(val index: Int, val title: String) {
    PASSWORD(0, "Новый пароль"),
    CONFIRM_PASSWORD(1, "Повторите пароль"),
    HINT(2, "Подсказка"),
    EMAIL(3, "Почта восстановления"),
    EMAIL_CODE(4, "Код с почты")
}

@Composable
private fun CloudPasswordSetupScreen(
    minPasswordLength: Int,
    initialEmail: String,
    onBack: () -> Unit,
    onStartSetup: suspend (password: String, hint: String, email: String) -> MaxTwoFactorEmailStepResult,
    onVerifyEmailCode: suspend (trackId: String, code: String, password: String, hint: String, email: String) -> String?,
    onFinished: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(CloudPasswordWizardStep.PASSWORD) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(initialEmail) }
    var emailCode by remember { mutableStateOf("") }
    var pendingTrackId by remember { mutableStateOf("") }
    var expectedCodeLength by remember { mutableStateOf(6) }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var resendCooldownSec by remember { mutableStateOf(0) }

    LaunchedEffect(resendCooldownSec) {
        if (resendCooldownSec > 0) {
            delay(1000L)
            resendCooldownSec -= 1
        }
    }

    fun navigateStepBack() {
        if (busy) return
        errorMsg = null
        step = when (step) {
            CloudPasswordWizardStep.PASSWORD -> {
                onBack()
                return
            }
            CloudPasswordWizardStep.CONFIRM_PASSWORD -> CloudPasswordWizardStep.PASSWORD
            CloudPasswordWizardStep.HINT -> CloudPasswordWizardStep.CONFIRM_PASSWORD
            CloudPasswordWizardStep.EMAIL -> CloudPasswordWizardStep.HINT
            CloudPasswordWizardStep.EMAIL_CODE -> CloudPasswordWizardStep.EMAIL
        }
    }

    BackHandler {
        navigateStepBack()
    }

    fun submitEmailStep(emailToSend: String) {
        if (busy) return
        val trimmedEmail = emailToSend.trim()
        if (trimmedEmail.isNotEmpty() && (!trimmedEmail.contains("@") || !trimmedEmail.contains("."))) {
            errorMsg = "Введите корректный адрес электронной почты"
            return
        }
        scope.launch {
            busy = true
            errorMsg = null
            val result = runCatching {
                onStartSetup(password, hint.trim(), trimmedEmail)
            }.getOrElse {
                MaxTwoFactorEmailStepResult(ok = false, errorMessage = it.message ?: "Ошибка сети")
            }
            busy = false
            if (!result.ok) {
                errorMsg = result.errorMessage ?: "Не удалось установить облачный пароль"
            } else if (result.requiresEmailCode) {
                pendingTrackId = result.trackId
                expectedCodeLength = result.codeLength.coerceIn(4, 8)
                email = result.email.ifBlank { trimmedEmail }
                emailCode = ""
                resendCooldownSec = 60
                step = CloudPasswordWizardStep.EMAIL_CODE
            } else {
                onFinished()
            }
        }
    }

    SettingsSubScaffold(
        title = "Облачный пароль",
        onBack = { navigateStepBack() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Segmented 5-step progress indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CloudPasswordWizardStep.entries.forEach { s ->
                    val active = s.index <= step.index
                    val barColor by animateColorAsState(
                        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        label = "twofa_step_bar"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
            Text(
                text = "Шаг ${step.index + 1} из ${CloudPasswordWizardStep.entries.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 20.dp)
            )

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "cloud_password_wizard_step",
                modifier = Modifier.fillMaxWidth()
            ) { currentStep ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val icon = when (currentStep) {
                        CloudPasswordWizardStep.PASSWORD -> Icons.Rounded.Lock
                        CloudPasswordWizardStep.CONFIRM_PASSWORD -> Icons.Rounded.Key
                        CloudPasswordWizardStep.HINT -> Icons.Rounded.Edit
                        CloudPasswordWizardStep.EMAIL -> Icons.Rounded.MarkEmailRead
                        CloudPasswordWizardStep.EMAIL_CODE -> Icons.Rounded.Security
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    val headline = when (currentStep) {
                        CloudPasswordWizardStep.PASSWORD -> "Придумайте облачный пароль"
                        CloudPasswordWizardStep.CONFIRM_PASSWORD -> "Повторите пароль"
                        CloudPasswordWizardStep.HINT -> "Подсказка для пароля"
                        CloudPasswordWizardStep.EMAIL -> "Почта для восстановления"
                        CloudPasswordWizardStep.EMAIL_CODE -> "Введите код с почты"
                    }
                    val subtitle = when (currentStep) {
                        CloudPasswordWizardStep.PASSWORD ->
                            "Пароль будет запрашиваться при входе в ваш аккаунт MAX с нового устройства. Минимум $minPasswordLength символов."
                        CloudPasswordWizardStep.CONFIRM_PASSWORD ->
                            "Введите придуманный облачный пароль ещё раз, чтобы исключить опечатку."
                        CloudPasswordWizardStep.HINT ->
                            "Подсказка поможет вспомнить пароль, если вы его забудете. Не указывайте сам пароль."
                        CloudPasswordWizardStep.EMAIL ->
                            "Мы отправим код подтверждения на указанный адрес. Почта понадобится для сброса пароля при утере."
                        CloudPasswordWizardStep.EMAIL_CODE ->
                            "Мы отправили $expectedCodeLength-значный код подтверждения на ${email.ifBlank { "вашу почту" }}."
                    }

                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Spacer(modifier = Modifier.height(24.dp))

                    val visual = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()

                    when (currentStep) {
                        CloudPasswordWizardStep.PASSWORD -> {
                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    errorMsg = null
                                },
                                label = { Text("Облачный пароль") },
                                singleLine = true,
                                visualTransformation = visual,
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword) "Скрыть пароль" else "Показать пароль"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("twofa_wizard_password_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Символов: ${password.length} / мин. $minPasswordLength",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (password.length >= minPasswordLength) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CloudPasswordWizardStep.CONFIRM_PASSWORD -> {
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = {
                                    confirmPassword = it
                                    errorMsg = null
                                },
                                label = { Text("Повторите пароль") },
                                singleLine = true,
                                visualTransformation = visual,
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword) "Скрыть пароль" else "Показать пароль"
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("twofa_wizard_confirm_input")
                            )
                        }

                        CloudPasswordWizardStep.HINT -> {
                            OutlinedTextField(
                                value = hint,
                                onValueChange = {
                                    hint = it
                                    errorMsg = null
                                },
                                label = { Text("Подсказка (необязательно)") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("twofa_wizard_hint_input")
                            )
                        }

                        CloudPasswordWizardStep.EMAIL -> {
                            OutlinedTextField(
                                value = email,
                                onValueChange = {
                                    email = it
                                    errorMsg = null
                                },
                                label = { Text("Электронная почта") },
                                placeholder = { Text("name@example.com") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("twofa_wizard_email_input")
                            )
                        }

                        CloudPasswordWizardStep.EMAIL_CODE -> {
                            OutlinedTextField(
                                value = emailCode,
                                onValueChange = { raw ->
                                    emailCode = raw.filter { it.isDigit() }.take(expectedCodeLength)
                                    errorMsg = null
                                },
                                label = { Text("Код подтверждения") },
                                placeholder = { Text("0".repeat(expectedCodeLength)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.headlineSmall.copy(
                                    textAlign = TextAlign.Center,
                                    letterSpacing = 6.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("twofa_wizard_code_input")
                            )
                        }
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    when (currentStep) {
                        CloudPasswordWizardStep.PASSWORD -> {
                            Button(
                                onClick = {
                                    if (password.length < minPasswordLength) {
                                        errorMsg = "Пароль должен содержать минимум $minPasswordLength символов"
                                        return@Button
                                    }
                                    confirmPassword = ""
                                    errorMsg = null
                                    step = CloudPasswordWizardStep.CONFIRM_PASSWORD
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("twofa_wizard_next_button")
                            ) {
                                Text("Продолжить", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        CloudPasswordWizardStep.CONFIRM_PASSWORD -> {
                            Button(
                                onClick = {
                                    if (confirmPassword != password) {
                                        errorMsg = "Пароли не совпадают"
                                        return@Button
                                    }
                                    errorMsg = null
                                    step = CloudPasswordWizardStep.HINT
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("twofa_wizard_confirm_button")
                            ) {
                                Text("Продолжить", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        CloudPasswordWizardStep.HINT -> {
                            Button(
                                onClick = {
                                    if (hint.isNotBlank() && hint.trim() == password) {
                                        errorMsg = "Подсказка не должна совпадать с паролем"
                                        return@Button
                                    }
                                    errorMsg = null
                                    step = CloudPasswordWizardStep.EMAIL
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("twofa_wizard_hint_next_button")
                            ) {
                                Text("Продолжить", fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = {
                                    hint = ""
                                    errorMsg = null
                                    step = CloudPasswordWizardStep.EMAIL
                                },
                                modifier = Modifier.testTag("twofa_wizard_hint_skip_button")
                            ) {
                                Text("Пропустить")
                            }
                        }

                        CloudPasswordWizardStep.EMAIL -> {
                            Button(
                                enabled = !busy,
                                onClick = {
                                    if (email.isBlank()) {
                                        errorMsg = "Укажите почту или нажмите «Установить без почты»"
                                        return@Button
                                    }
                                    submitEmailStep(email)
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("twofa_wizard_send_email_button")
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text("Отправить код на почту", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                enabled = !busy,
                                onClick = { submitEmailStep("") },
                                modifier = Modifier.testTag("twofa_wizard_skip_email_button")
                            ) {
                                Text("Установить без почты")
                            }
                        }

                        CloudPasswordWizardStep.EMAIL_CODE -> {
                            Button(
                                enabled = !busy && emailCode.length >= 4,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorMsg = null
                                        val err = runCatching {
                                            onVerifyEmailCode(
                                                pendingTrackId,
                                                emailCode.trim(),
                                                password,
                                                hint.trim(),
                                                email.trim()
                                            )
                                        }.getOrElse { it.message ?: "Ошибка подтверждения" }
                                        busy = false
                                        if (err == null) {
                                            onFinished()
                                        } else {
                                            errorMsg = err
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("twofa_wizard_verify_code_button")
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text("Подтвердить и включить 2FA", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                enabled = !busy && resendCooldownSec == 0,
                                onClick = { submitEmailStep(email) },
                                modifier = Modifier.testTag("twofa_wizard_resend_code_button")
                            ) {
                                Text(
                                    if (resendCooldownSec > 0) {
                                        "Отправить код повторно (${resendCooldownSec}с)"
                                    } else {
                                        "Отправить код повторно"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilePhotosManageDialog(
    photos: List<MaxProfilePhoto>,
    onDismiss: () -> Unit,
    onAddNewPhoto: () -> Unit,
    onDeletePhoto: suspend (photoId: Long, url: String) -> String?,
    onSavePhoto: suspend (String) -> Boolean = { false }
) {
    val scope = rememberCoroutineScope()
    var previewPhoto by remember { mutableStateOf<MaxProfilePhoto?>(null) }
    var deletingUrl by remember { mutableStateOf<String?>(null) }
    var confirmDeletePhoto by remember { mutableStateOf<MaxProfilePhoto?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .height(540.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Фото профиля (${photos.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row {
                        IconButton(onClick = onAddNewPhoto, modifier = Modifier.testTag("profile_photos_add_btn")) {
                            Icon(Icons.Rounded.AddAPhoto, contentDescription = "Добавить фото")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (photos.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Нет загруженных фото профиля",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onAddNewPhoto) {
                                Text("Загрузить фото")
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(photos, key = { "${it.photoId}_${it.url}" }) { photo ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { previewPhoto = photo }
                            ) {
                                AsyncImage(
                                    model = photo.url,
                                    contentDescription = "Фото профиля",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (photo.isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                    ) {
                                        Text(
                                            text = "Текущее",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.62f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(28.dp)
                                        .clickable(enabled = deletingUrl == null) {
                                            confirmDeletePhoto = photo
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (deletingUrl == photo.url) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Удалить фото",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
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

    previewPhoto?.let { photo ->
        Dialog(
            onDismissRequest = { previewPhoto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { previewPhoto = null }
            ) {
                AsyncImage(
                    model = photo.url,
                    contentDescription = "Просмотр фото профиля",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { previewPhoto = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { scope.launch { onSavePhoto(photo.url) } },
                            modifier = Modifier.testTag("own_profile_photo_download")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Сохранить в галерею",
                                tint = Color.White
                            )
                        }
                        TextButton(
                            onClick = {
                                confirmDeletePhoto = photo
                                previewPhoto = null
                            }
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFFF6B6B))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Удалить", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    confirmDeletePhoto?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeletePhoto = null },
            title = { Text("Удалить фотографию?") },
            text = {
                Text(
                    if (target.isCurrent) "Это ваше текущее фото профиля. После удаления установится предыдущее фото или инициалы."
                    else "Удалить это старое фото профиля из аккаунта MAX?"
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmDeletePhoto = null
                        scope.launch {
                            deletingUrl = target.url
                            errorText = onDeletePhoto(target.photoId, target.url)
                            deletingUrl = null
                        }
                    }
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePhoto = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}
