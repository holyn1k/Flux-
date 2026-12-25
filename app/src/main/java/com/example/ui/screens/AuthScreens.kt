package com.example.ui.screens

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.AuthUiState
import com.example.data.ConnectionUiState
import com.example.data.CountryCatalog
import com.example.data.CountryItem
import com.example.localization.AppLanguage
import com.example.localization.FluxStrings
import com.example.ui.components.FluxFlowEntrance
import com.example.ui.components.FluxLogo
import com.example.ui.components.FluxSearchBar
import com.example.ui.theme.LocalFluxVisualConfig
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

@Composable
fun PhoneAuthScreen(
    strings: FluxStrings,
    language: AppLanguage,
    connectionState: ConnectionUiState,
    busy: Boolean,
    error: String?,
    onSubmitPhone: (String) -> Unit,
    onRequestQrLogin: () -> Unit,
    onClearError: () -> Unit,
    vpnBypassEnabled: Boolean = true,
    networkRouteLabel: String = "",
    onToggleVpnBypass: (Boolean) -> Unit = {}
) {
    var selectedCountry by remember { mutableStateOf(CountryCatalog.defaultRussia) }
    var phoneDigits by remember { mutableStateOf("") }
    var countrySearch by remember { mutableStateOf("") }

    val filteredCountries = remember(countrySearch, language) {
        val q = countrySearch.trim().lowercase()
        if (q.isEmpty()) {
            CountryCatalog.countries
        } else {
            CountryCatalog.countries.filter {
                it.nameRu.lowercase().contains(q) ||
                    it.nameEn.lowercase().contains(q) ||
                    it.dialCode.contains(q)
            }
        }
    }

    val normalizedDigits = remember(phoneDigits, selectedCountry) {
        val raw = phoneDigits.filter { it.isDigit() }
        if (selectedCountry.dialCode == "+7" && raw.length == 11 && (raw.startsWith("8") || raw.startsWith("7"))) {
            raw.drop(1)
        } else {
            raw
        }
    }

    val submit = {
        if (normalizedDigits.length >= 4 && !busy) {
            onSubmitPhone("${selectedCountry.dialCode}$normalizedDigits")
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    val statusLabel = when (connectionState) {
                        ConnectionUiState.READY -> strings.connected
                        ConnectionUiState.CONNECTING -> strings.connecting
                        ConnectionUiState.UPDATING -> strings.updating
                        ConnectionUiState.WAITING_FOR_NETWORK -> strings.waitingNetwork
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (connectionState == ConnectionUiState.READY)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    FluxLogo(
                        size = 42.dp,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.enterPhoneNumber,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = onRequestQrLogin,
                                enabled = !busy,
                                modifier = Modifier.testTag("qr_login_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = strings.qrLoginTitle,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("QR MAX", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Text(
                            text = strings.selectCountry,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(text = selectedCountry.flag, fontSize = 18.sp)
                                    Text(
                                        text = selectedCountry.dialCode,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = phoneDigits,
                                onValueChange = { raw ->
                                    phoneDigits = raw.filter { it.isDigit() }.take(15)
                                    if (error != null) onClearError()
                                },
                                placeholder = { Text(strings.phoneHint) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submit() }),
                                trailingIcon = {
                                    if (busy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else if (normalizedDigits.length >= 4) {
                                        IconButton(
                                            onClick = submit,
                                            modifier = Modifier.testTag("submit_phone_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = strings.continueAction,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("phone_number_input")
                            )
                        }

                        if (!error.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("country_list")
                    ) {
                        items(filteredCountries, key = { it.iso }) { country ->
                            CountryRow(
                                country = country,
                                language = language,
                                isSelected = country.iso == selectedCountry.iso,
                                onClick = { selectedCountry = country }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (normalizedDigits.length >= 4) {
                    Button(
                        onClick = submit,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("continue_phone_button"),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Text(
                            text = "${strings.continueAction} (${selectedCountry.dialCode}$normalizedDigits)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                FluxSearchBar(
                    query = countrySearch,
                    onQueryChange = { countrySearch = it },
                    placeholder = strings.searchCountry,
                    testTag = "country_search_input"
                )
            }
        }
    }
}

@Composable
private fun CountryRow(
    country: CountryItem,
    language: AppLanguage,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val label = if (language == AppLanguage.RU) country.nameRu else country.nameEn
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(text = country.flag, fontSize = 18.sp)
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = country.dialCode,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
        }
    }
}

@Composable
fun CodeAuthScreen(
    state: AuthUiState.WaitCode,
    strings: FluxStrings,
    busy: Boolean,
    error: String?,
    onSubmitCode: (String) -> Unit,
    onResendCode: () -> Unit,
    onRequestQrLogin: () -> Unit,
    onChangeNumber: () -> Unit,
    onClearError: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var code by remember(state.phoneNumber) { mutableStateOf("") }
    var remaining by remember(state.phoneNumber) { mutableIntStateOf(60) }
    var clipboardSuggestedCode by remember(state.phoneNumber) { mutableStateOf<String?>(null) }

    LaunchedEffect(state.phoneNumber) {
        while (remaining > 0) {
            delay(1000)
            remaining--
        }
    }

    val expectedLength = (if (state.codeLength > 0) state.codeLength else 6).coerceIn(4, 8)

    fun extractOtpCode(rawText: String, targetLen: Int): String? {
        if (rawText.isBlank()) return null
        val exactMatch = Regex("(?<!\\d)\\d{$targetLen}(?!\\d)").find(rawText)?.value
        if (exactMatch != null) return exactMatch
        return Regex("(?<!\\d)\\d{4,8}(?!\\d)").find(rawText)?.value?.take(targetLen)
    }

    fun applyAutoFilledCode(digits: String) {
        val clean = digits.filter { it.isDigit() }.take(expectedLength)
        if (clean.length < 4) return
        code = clean
        clipboardSuggestedCode = null
        if (error != null) onClearError()
        if (clean.length == expectedLength && !busy) {
            onSubmitCode(clean)
        }
    }

    // Layer 1: Zero-permission Google Play Services SMS User Consent API
    // (Gracefully no-ops on non-GMS Huawei/HarmonyOS devices without crashing)
    val smsConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val smsBody = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE).orEmpty()
            extractOtpCode(smsBody, expectedLength)?.let { extracted ->
                applyAutoFilledCode(extracted)
            }
        }
    }

    DisposableEffect(context, state.phoneNumber, expectedLength) {
        runCatching {
            SmsRetriever.getClient(context).startSmsUserConsent(null)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != SmsRetriever.SMS_RETRIEVED_ACTION) return
                val extras = intent.extras ?: return
                val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(SmsRetriever.EXTRA_STATUS, Status::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras.getParcelable(SmsRetriever.EXTRA_STATUS)
                }
                if (status?.statusCode == CommonStatusCodes.SUCCESS) {
                    val consentIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        extras.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        extras.getParcelable(SmsRetriever.EXTRA_CONSENT_INTENT)
                    }
                    if (consentIntent != null) {
                        runCatching { smsConsentLauncher.launch(consentIntent) }
                    }
                }
            }
        }
        val registered = runCatching {
            val filter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                SmsRetriever.SEND_PERMISSION,
                null,
                ContextCompat.RECEIVER_EXPORTED
            )
            true
        }.getOrDefault(false)

        onDispose {
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    // Layer 3: Smart clipboard OTP suggestion on resume (great instant helper on Huawei/HarmonyOS)
    DisposableEffect(lifecycleOwner, expectedLength) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val clipText = runCatching { clipboard.getText()?.text.orEmpty() }.getOrDefault("")
                val candidate = extractOtpCode(clipText, expectedLength)
                if (candidate != null && candidate != code) {
                    clipboardSuggestedCode = candidate
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            FluxFlowEntrance(delayMs = 80, offsetYDp = 28f) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .padding(20.dp)
                ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sms,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(16.dp)
                                .size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = strings.verificationCodeTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "${strings.codeSentTo} ${state.phoneNumber}\n(${state.codeTypeHint})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    SegmentedOtpInput(
                        code = code,
                        length = expectedLength,
                        hasError = !error.isNullOrBlank(),
                        enabled = !busy,
                        onCodeChange = { digits ->
                            code = digits
                            if (error != null) onClearError()
                            if (digits.length == expectedLength && !busy) {
                                onSubmitCode(digits)
                            }
                        },
                        onDone = {
                            if (code.length >= 4 && !busy) onSubmitCode(code)
                        }
                    )

                    if (!clipboardSuggestedCode.isNullOrBlank() && clipboardSuggestedCode != code) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FilterChip(
                            selected = true,
                            onClick = { clipboardSuggestedCode?.let { applyAutoFilledCode(it) } },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Вставить код: $clipboardSuggestedCode") },
                            modifier = Modifier.testTag("paste_otp_code_chip")
                        )
                    }

                    if (!error.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { onSubmitCode(code) },
                        enabled = code.length >= 4 && !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_code_button"),
                        shape = RoundedCornerShape(25.dp)
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(strings.continueAction)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onChangeNumber) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(" ${strings.changeNumber}")
                        }

                        TextButton(
                            onClick = {
                                remaining = 60
                                runCatching { SmsRetriever.getClient(context).startSmsUserConsent(null) }
                                onResendCode()
                            },
                            enabled = remaining == 0 && !busy,
                            modifier = Modifier.testTag("resend_code_button")
                        ) {
                            Text(
                                if (remaining > 0) "${strings.resendCode} (${remaining}с)"
                                else strings.resendCode
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onRequestQrLogin,
                        enabled = !busy,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.qrLoginTitle)
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SegmentedOtpInput(
    code: String,
    length: Int,
    hasError: Boolean,
    enabled: Boolean,
    onCodeChange: (String) -> Unit,
    onDone: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val autofill = LocalAutofill.current
    val autofillTree = LocalAutofillTree.current

    // Layer 2: Native Android & Huawei HarmonyOS System Autofill (zero SMS permissions!)
    val autofillNode = remember(length) {
        AutofillNode(
            autofillTypes = listOf(AutofillType.SmsOtpCode),
            onFill = { filled ->
                val digits = filled.filter { it.isDigit() }.take(length)
                if (digits.isNotEmpty()) {
                    onCodeChange(digits)
                }
            }
        )
    }

    DisposableEffect(autofillNode) {
        autofillTree += autofillNode
        onDispose { autofillTree.children.remove(autofillNode.id) }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val fieldValue = TextFieldValue(
        text = code,
        selection = TextRange(code.length)
    )

    BasicTextField(
        value = fieldValue,
        onValueChange = { tfv ->
            val digits = tfv.text.filter { it.isDigit() }.take(length)
            if (digits != code) {
                onCodeChange(digits)
            }
        },
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent, fontSize = 16.sp),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                autofillNode.boundingBox = coords.boundsInWindow()
            }
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    autofill?.requestAutofillForNode(autofillNode)
                } else {
                    autofill?.cancelAutofillForNode(autofillNode)
                }
            }
            .focusRequester(focusRequester)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusRequester.requestFocus()
                keyboardController?.show()
                autofill?.requestAutofillForNode(autofillNode)
            }
            .testTag("auth_code_input"),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.Center) {
                // Full-width transparent input layer so Android/HarmonyOS Autofill & keyboard OTP chips attach reliably
                Box(modifier = Modifier.matchParentSize()) {
                    innerTextField()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeIndex = code.length.coerceAtMost(length - 1)
                    for (idx in 0 until length) {
                        val char = code.getOrNull(idx)?.toString().orEmpty()
                        val isActive = idx == activeIndex && code.length < length
                        val isFilled = char.isNotEmpty()
                        val visual = LocalFluxVisualConfig.current
                        val borderColor by animateColorAsState(
                            targetValue = when {
                                hasError -> MaterialTheme.colorScheme.error
                                isActive -> MaterialTheme.colorScheme.primary
                                isFilled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = (visual.animationDurationMillis * 0.65f).toInt()
                            ),
                            label = "otp_border_$idx"
                        )
                        val boxBg by animateColorAsState(
                            targetValue = when {
                                isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                                isFilled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = (visual.animationDurationMillis * 0.65f).toInt()
                            ),
                            label = "otp_bg_$idx"
                        )
                        val cellScale by animateFloatAsState(
                            targetValue = if (isActive) 1.07f else 1f,
                            animationSpec = spring(
                                dampingRatio = visual.springDamping,
                                stiffness = visual.springStiffness
                            ),
                            label = "otp_scale_$idx"
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = boxBg,
                            border = BorderStroke(if (isActive) 2.dp else 1.2.dp, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .scale(cellScale)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (char.isNotEmpty()) char else if (isActive) "•" else "",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (char.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun QrAuthScreen(
    state: AuthUiState.WaitQrConfirmation,
    strings: FluxStrings,
    onRefreshQr: () -> Unit,
    onBackToPhone: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val qrBitmap = remember(state.link) {
        try {
            val size = 512
            val bits = QRCodeWriter().encode(state.link, BarcodeFormat.QR_CODE, size, size)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(x, y, if (bits[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            FluxFlowEntrance(delayMs = 80, offsetYDp = 28f) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .padding(20.dp)
                ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FluxLogo(size = 64.dp)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = strings.qrLoginTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.qrLoginHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))

                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "MAX Login QR",
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(220.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.link)))
                            } catch (_: Exception) {
                                clipboard.setText(AnnotatedString(state.link))
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Открыть в приложении Макс")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(state.link)) },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.copy)
                        }
                        OutlinedButton(
                            onClick = onRefreshQr,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Обновить QR")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TextButton(onClick = onBackToPhone) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Войти по номеру телефона")
                    }
                }
            }
            }
        }
    }
}

@Composable
fun PasswordAuthScreen(
    state: AuthUiState.WaitPassword,
    strings: FluxStrings,
    busy: Boolean,
    error: String?,
    onSubmitPassword: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            FluxFlowEntrance(delayMs = 80, offsetYDp = 28f) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .padding(20.dp)
                ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .padding(16.dp)
                                .size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = strings.twoFaTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (state.hint.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${strings.passwordHintPrefix} ${state.hint}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.enterPassword) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(
                                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (password.isNotEmpty() && !busy) onSubmitPassword(password)
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_input")
                    )

                    if (!error.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { onSubmitPassword(password) },
                        enabled = password.isNotEmpty() && !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("submit_password_button"),
                        shape = RoundedCornerShape(25.dp)
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(strings.signIn)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
fun RegistrationAuthScreen(
    strings: FluxStrings,
    busy: Boolean,
    error: String?,
    onRegister: (String, String) -> Unit
) {
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            FluxFlowEntrance(delayMs = 80, offsetYDp = 28f) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .padding(20.dp)
                ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(16.dp)
                                .size(36.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = strings.registrationTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    OutlinedTextField(
                        value = firstName,
                        onValueChange = { firstName = it },
                        label = { Text(strings.firstName) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_first_name")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = lastName,
                        onValueChange = { lastName = it },
                        label = { Text(strings.lastName) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_last_name")
                    )

                    if (!error.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = { onRegister(firstName, lastName) },
                        enabled = firstName.isNotBlank() && !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("register_submit_button"),
                        shape = RoundedCornerShape(25.dp)
                    ) {
                        Text(strings.continueAction)
                    }
                }
            }
            }
        }
    }
}
