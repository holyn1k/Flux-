package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.AuthUiState
import com.example.localization.stringsFor
import com.example.notifications.FluxNotificationHelper
import com.example.notifications.MaxBackgroundService
import com.example.notifications.MaxSyncWorker
import com.example.ui.FluxViewModel
import com.example.ui.screens.AccountsSettingsScreen
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.BusinessToolsScreen
import com.example.ui.screens.CallOverlay
import com.example.ui.screens.CallsHistoryScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.CodeAuthScreen
import com.example.ui.screens.DiscoveryAndQrScreen
import com.example.ui.screens.GroupCallBottomSheet
import com.example.ui.screens.HelpAboutScreen
import com.example.ui.screens.LanguageSettingsScreen
import com.example.ui.screens.NotificationsSettingsScreen
import com.example.ui.screens.PasscodeLockOverlay
import com.example.ui.screens.PasswordAuthScreen
import com.example.ui.screens.PhoneAuthScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.ProfileDetailScreen
import com.example.ui.screens.ProfileEditScreen
import com.example.ui.screens.QrAuthScreen
import com.example.ui.screens.RegistrationAuthScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsSection
import com.example.ui.screens.SharedMediaScreen
import com.example.ui.screens.StorageCacheSettingsScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.screens.BlockedUsersScreen
import com.example.ui.screens.FluxBannedScreen
import com.example.ui.screens.FluxBottomNavigationPill
import com.example.ui.screens.FluxContactsTabScreen
import com.example.ui.screens.FluxPasscodeLockScreen
import com.example.ui.screens.PermissionsSettingsScreen
import com.example.ui.screens.PostLoginSetupWizardScreen
import com.example.ui.screens.TwoFactorSettingsScreen
import com.example.ui.components.FluxInAppNotificationBanner
import com.example.ui.components.FluxInAppNotifier
import com.example.ui.components.LocalFluxBadgesSnapshot
import com.example.ui.components.LocalFluxInAppNotifier
import com.example.ui.components.MiniAppWebViewDialog
import com.example.ui.theme.FluxTheme
import com.example.ui.theme.FluxVisualConfig
import com.example.ui.theme.NavigationBarStyle
import com.flux.shared.badges.FluxBadgesService
import kotlinx.coroutines.launch

const val ROUTE_LOADING = "loading"
const val ROUTE_WELCOME = "welcome"
const val ROUTE_PHONE = "phone"
const val ROUTE_CODE = "code"
const val ROUTE_QR_AUTH = "qr_auth"
const val ROUTE_PASSWORD = "password"
const val ROUTE_REGISTER = "register"
const val ROUTE_CHATS = "chats"
const val ROUTE_CONTACTS = "contacts"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_CHAT_DETAIL = "chat/{chatId}?jumpMsgId={jumpMsgId}"
const val ROUTE_PROFILE = "profile/{chatId}"
const val ROUTE_USER_PROFILE = "user_profile/{userId}"
const val ROUTE_SETTINGS_SUB = "settings_sub/{section}"
const val ROUTE_CALLS = "calls"
const val ROUTE_DISCOVERY = "discovery"
const val ROUTE_SHARED_MEDIA = "shared_media/{chatId}"

class MainActivity : ComponentActivity() {
    private var openChatIdState = mutableStateOf<Long?>(null)
    private var deepLinkUrlState = mutableStateOf<String?>(null)
    private var sharedPayloadState = mutableStateOf<com.example.ui.screens.PendingSharedPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            val pendingOpenChatId by openChatIdState
            val pendingDeepLink by deepLinkUrlState
            val pendingShared by sharedPayloadState
            FluxRootApp(
                pendingOpenChatId = pendingOpenChatId,
                onConsumedOpenChatId = { openChatIdState.value = null },
                pendingDeepLink = pendingDeepLink,
                onConsumedDeepLink = { deepLinkUrlState.value = null },
                pendingSharedPayload = pendingShared,
                onConsumedSharedPayload = { sharedPayloadState.value = null }
            )
        }
    }

    private var lifecycleResumeTick = mutableStateOf(0)
    private var lifecycleBackgroundTick = mutableStateOf(0)

    private fun isActivityVisiblyInteractive(): Boolean {
        val pm = getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        val km = getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val interactive = runCatching { pm?.isInteractive != false }.getOrDefault(true)
        val locked = runCatching { km?.isKeyguardLocked == true }.getOrDefault(false)
        return interactive && !locked
    }

    override fun onStart() {
        super.onStart()
        val visiblyActive = isActivityVisiblyInteractive()
        (applicationContext as? FluxApp)?.let { fluxApp ->
            fluxApp.isUiInForeground = visiblyActive
            fluxApp.maxEngine.setAppInForeground(visiblyActive)
        }
        lifecycleResumeTick.value++
    }

    override fun onResume() {
        super.onResume()
        val visiblyActive = isActivityVisiblyInteractive()
        (applicationContext as? FluxApp)?.let { fluxApp ->
            fluxApp.isUiInForeground = visiblyActive
            fluxApp.maxEngine.setAppInForeground(visiblyActive)
        }
    }

    override fun onPause() {
        super.onPause()
        if (!isActivityVisiblyInteractive()) {
            (applicationContext as? FluxApp)?.let { fluxApp ->
                fluxApp.isUiInForeground = false
                fluxApp.maxEngine.setAppInForeground(false)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (applicationContext as? FluxApp)?.let { fluxApp ->
            fluxApp.isUiInForeground = false
            fluxApp.maxEngine.setAppInForeground(false)
            if (fluxApp.maxEngine.hasSavedAuthToken() && MaxBackgroundService.shouldBackgroundSync(this)) {
                MaxBackgroundService.scheduleKeepAliveAlarm(this, delayMs = 45_000L)
                MaxSyncWorker.schedule(this)
            }
        }
        lifecycleBackgroundTick.value++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    fun applyCallLockScreenFlags(enabled: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(enabled)
                setTurnScreenOn(enabled)
            } else {
                @Suppress("DEPRECATION")
                val flags = android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                if (enabled) window.addFlags(flags) else window.clearFlags(flags)
            }
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val km = getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                if (km?.isKeyguardLocked == true) {
                    km.requestDismissKeyguard(this, null)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(FluxNotificationHelper.EXTRA_INCOMING_CALL, false) == true) {
            applyCallLockScreenFlags(true)
            intent.removeExtra(FluxNotificationHelper.EXTRA_INCOMING_CALL)
        }
        val cid = intent?.getLongExtra(FluxNotificationHelper.EXTRA_OPEN_CHAT_ID, 0L) ?: 0L
        if (cid != 0L) {
            openChatIdState.value = cid
            intent?.removeExtra(FluxNotificationHelper.EXTRA_OPEN_CHAT_ID)
        }
        when (intent?.action) {
            Intent.ACTION_VIEW -> {
                val dataUrl = intent.dataString
                if (!dataUrl.isNullOrBlank()) {
                    deepLinkUrlState.value = dataUrl
                }
            }
            Intent.ACTION_SEND -> {
                val mime = intent.type.orEmpty().ifBlank { "*/*" }
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val streamUri: android.net.Uri? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val uris = listOfNotNull(streamUri)
                if (sharedText.isNotBlank() || uris.isNotEmpty()) {
                    sharedPayloadState.value = com.example.ui.screens.PendingSharedPayload(
                        text = sharedText,
                        uris = uris,
                        mimeType = mime
                    )
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val mime = intent.type.orEmpty().ifBlank { "*/*" }
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val uris: List<android.net.Uri> = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java).orEmpty()
                } else {
                    intent.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
                if (sharedText.isNotBlank() || uris.isNotEmpty()) {
                    sharedPayloadState.value = com.example.ui.screens.PendingSharedPayload(
                        text = sharedText,
                        uris = uris,
                        mimeType = mime
                    )
                }
            }
        }
    }
}

@Composable
fun FluxRootApp(
    viewModel: FluxViewModel = viewModel(),
    pendingOpenChatId: Long? = null,
    onConsumedOpenChatId: () -> Unit = {},
    pendingDeepLink: String? = null,
    onConsumedDeepLink: () -> Unit = {},
    pendingSharedPayload: com.example.ui.screens.PendingSharedPayload? = null,
    onConsumedSharedPayload: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val isLocked by viewModel.isPasscodeLocked.collectAsStateWithLifecycle()
    val currentUserGlobal by viewModel.currentUser.collectAsStateWithLifecycle()
    val badgesSnapshot by FluxBadgesService.snapshot.collectAsStateWithLifecycle()
    val termsConsent by FluxBadgesService.termsConsent.collectAsStateWithLifecycle()
    val showOnlineTerms = FluxBadgesService.shouldShowOnlineTerms(badgesSnapshot, termsConsent)

    val currentUserIdStr = currentUserGlobal?.id?.takeIf { it != 0L }?.toString()
    val isCurrentUserBanned = authState is AuthUiState.Ready &&
        currentUserIdStr != null &&
        badgesSnapshot.users[currentUserIdStr]?.banned == true
    val isCurrentUserOwner = currentUserIdStr != null &&
        badgesSnapshot.users[currentUserIdStr]?.isOwner == true

    var showGroupCallSheet by remember { mutableStateOf(false) }
    var globalMiniAppState by remember { mutableStateOf<MiniAppLaunchTarget?>(null) }
    var storyFullErrorText by remember { mutableStateOf<String?>(null) }
    var bannedSupportChatId by remember { mutableStateOf<Long?>(null) }
    var checkingBanStatus by remember { mutableStateOf(false) }
    val connectionProtocolMode by viewModel.connectionProtocolMode.collectAsStateWithLifecycle()
    val connectionDiagnostics by viewModel.connectionDiagnostics.collectAsStateWithLifecycle()

    val strings = remember(prefs.language) { stringsFor(prefs.language) }
    val navController = rememberNavController()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val inAppNotifier = remember { FluxInAppNotifier() }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            inAppNotifier.show(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.storyFullErrorDialog.collect { fullErr ->
            storyFullErrorText = fullErr
        }
    }

    LaunchedEffect(authState) {
        if (authState is AuthUiState.Ready && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(authState, prefs.backgroundSyncEnabled, prefs.showBackgroundNotification) {
        MaxBackgroundService.saveKeepAlivePrefs(
            context,
            prefs.backgroundSyncEnabled,
            prefs.showBackgroundNotification
        )
        when {
            authState is AuthUiState.Ready && prefs.backgroundSyncEnabled -> {
                MaxSyncWorker.schedule(context)
                MaxBackgroundService.scheduleKeepAliveAlarm(context, delayMs = 60_000L)
                if (prefs.showBackgroundNotification) {
                    MaxBackgroundService.start(context)
                } else {
                    MaxBackgroundService.stop(context)
                }
            }
            authState is AuthUiState.Loading -> {
                // Do not stop an already-running foreground service while auth state initializes
            }
            else -> {
                if (!prefs.backgroundSyncEnabled ||
                    authState is AuthUiState.WaitPhoneNumber ||
                    authState is AuthUiState.WaitCode ||
                    authState is AuthUiState.LoggingOut
                ) {
                    MaxBackgroundService.cancelKeepAliveAlarm(context)
                    MaxBackgroundService.stop(context)
                }
            }
        }
    }

    LaunchedEffect(prefs.privacyBlockScreenshots) {
        val activity = context as? ComponentActivity ?: return@LaunchedEffect
        if (prefs.privacyBlockScreenshots) {
            activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                androidx.lifecycle.Lifecycle.Event.ON_START -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(authState, prefs.acceptedTerms) {
        val target = when {
            !prefs.acceptedTerms && authState !is AuthUiState.Ready -> ROUTE_WELCOME
            authState is AuthUiState.Loading -> ROUTE_LOADING
            authState is AuthUiState.WaitPhoneNumber -> ROUTE_PHONE
            authState is AuthUiState.WaitCode -> ROUTE_CODE
            authState is AuthUiState.WaitQrConfirmation -> ROUTE_QR_AUTH
            authState is AuthUiState.WaitPassword -> ROUTE_PASSWORD
            authState is AuthUiState.WaitRegistration -> ROUTE_REGISTER
            authState is AuthUiState.Ready -> ROUTE_CHATS
            else -> ROUTE_LOADING
        }
        val currentRoute = navController.currentDestination?.route
        val isInAuthorizedSection = currentRoute == ROUTE_CHATS ||
            currentRoute == ROUTE_CONTACTS ||
            currentRoute == ROUTE_SETTINGS ||
            currentRoute == ROUTE_CHAT_DETAIL ||
            currentRoute == ROUTE_PROFILE ||
            currentRoute == ROUTE_USER_PROFILE ||
            currentRoute == ROUTE_SETTINGS_SUB ||
            currentRoute == ROUTE_CALLS ||
            currentRoute == ROUTE_DISCOVERY ||
            currentRoute == ROUTE_SHARED_MEDIA

        if (target == ROUTE_CHATS && isInAuthorizedSection) {
            return@LaunchedEffect
        }
        if (currentRoute != target) {
            navController.navigate(target) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(pendingOpenChatId, authState) {
        val cid = pendingOpenChatId
        if (cid != null && cid != 0L && authState is AuthUiState.Ready) {
            navController.navigate("chat/$cid") {
                launchSingleTop = true
            }
            onConsumedOpenChatId()
        }
    }

    val openLinkInFlux: (String) -> Unit = remember(navController, context) {
        { rawUrl ->
            scope.launch {
                val trimmedUrl = rawUrl.trim()
                val resolved = viewModel.handleIncomingDeepLink(trimmedUrl)
                when {
                    resolved?.kind == "CHAT" && resolved.chatId != null -> {
                        navController.navigate("chat/${resolved.chatId}") { launchSingleTop = true }
                    }
                    resolved?.kind == "QR" -> {
                        val err = viewModel.approveQrLogin(resolved.url.ifBlank { trimmedUrl })
                        inAppNotifier.show(err ?: strings.qrApprovedSuccess)
                    }
                    resolved?.kind == "CALL_LINK" -> {
                        val callUrl = resolved.url.ifBlank { trimmedUrl }
                        viewModel.joinCallByLink(callUrl, isVideo = true)
                        showGroupCallSheet = true
                    }
                    resolved?.kind == "APP_ROUTE" -> {
                        val routeKey = resolved.title
                        when {
                            routeKey == "chats" -> {
                                navController.navigate(ROUTE_CHATS) { launchSingleTop = true }
                            }
                            routeKey == "calls" -> {
                                navController.navigate(ROUTE_CALLS) { launchSingleTop = true }
                            }
                            routeKey == "contacts" -> {
                                navController.navigate(ROUTE_CONTACTS) { launchSingleTop = true }
                            }
                            routeKey == "contacts_invite" -> {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Присоединяйся ко мне в MAX через Flux: https://max.ru/channel_flux_mod"
                                    )
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Пригласить в MAX"))
                                }
                            }
                            routeKey == "discovery" -> {
                                navController.navigate(ROUTE_DISCOVERY) { launchSingleTop = true }
                            }
                            routeKey == "settings" -> {
                                navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                            }
                            routeKey.startsWith("settings:") -> {
                                val sec = routeKey.substringAfter("settings:")
                                navController.navigate("settings_sub/$sec") { launchSingleTop = true }
                            }
                            else -> {
                                navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                            }
                        }
                    }
                    resolved?.kind == "WEB_APP" -> {
                        val targetUrl = resolved.url.ifBlank { trimmedUrl }
                        globalMiniAppState = MiniAppLaunchTarget(
                            title = resolved.title.ifBlank { strings.openMiniApp },
                            url = targetUrl,
                            botUserId = resolved.userId ?: 0L,
                            chatId = resolved.chatId ?: 0L
                        )
                    }
                    resolved?.kind == "MAX_UNRESOLVED" -> {
                        val cid = resolved.chatId
                        val uid = resolved.userId
                        when {
                            cid != null && cid != 0L -> {
                                navController.navigate("chat/$cid") { launchSingleTop = true }
                            }
                            uid != null && uid > 0L -> {
                                navController.navigate("user_profile/$uid") { launchSingleTop = true }
                            }
                            else -> {
                                inAppNotifier.show("Чат, канал или бот в MAX не найден")
                            }
                        }
                    }
                    else -> {
                        val normalized = when {
                            trimmedUrl.startsWith("https://", ignoreCase = true) -> trimmedUrl
                            trimmedUrl.startsWith("http://", ignoreCase = true) -> trimmedUrl
                            !trimmedUrl.startsWith("tel:", ignoreCase = true) &&
                                !trimmedUrl.startsWith("mailto:", ignoreCase = true) &&
                                !trimmedUrl.startsWith("tg:", ignoreCase = true) &&
                                !trimmedUrl.contains("://") &&
                                !trimmedUrl.contains(" ") &&
                                "." in trimmedUrl.substringBefore("/") -> "https://$trimmedUrl"
                            else -> trimmedUrl
                        }
                        if (normalized.startsWith("https://", ignoreCase = true) ||
                            normalized.startsWith("http://", ignoreCase = true)
                        ) {
                            val host = runCatching { Uri.parse(normalized).host.orEmpty() }.getOrDefault("")
                            globalMiniAppState = MiniAppLaunchTarget(
                                title = host.ifBlank { "Браузер Flux" },
                                url = normalized
                            )
                        } else {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trimmedUrl)))
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(pendingDeepLink, authState) {
        val link = pendingDeepLink
        if (!link.isNullOrBlank() && authState is AuthUiState.Ready) {
            onConsumedDeepLink()
            openLinkInFlux(link)
        }
    }

    val visualConfig = remember(
        prefs.wallpaperPreset,
        prefs.bubbleCornerDp,
        prefs.compactMode,
        prefs.animationsEnabled,
        prefs.glassHeaderEnabled,
        prefs.animationSpeed,
        prefs.material3Expressive,
        prefs.customColorsEnabled,
        prefs.customPrimaryHex,
        prefs.customOutgoingBubbleHex,
        prefs.customIncomingBubbleHex,
        prefs.customWallpaperTopHex,
        prefs.customWallpaperBottomHex,
        prefs.chatDesignStyle,
        prefs.glassInterfaceEnabled,
        prefs.ultraOptimizationEnabled,
        viewModel.isLowEndDevice
    ) {
        FluxVisualConfig(
            wallpaper = prefs.wallpaperPreset,
            bubbleCornerDp = prefs.bubbleCornerDp,
            compactMode = prefs.compactMode,
            animationsEnabled = prefs.animationsEnabled,
            glassHeaderEnabled = prefs.glassHeaderEnabled,
            animationSpeed = prefs.animationSpeed,
            material3Expressive = prefs.material3Expressive,
            customColorsEnabled = prefs.customColorsEnabled,
            customPrimaryHex = prefs.customPrimaryHex,
            customOutgoingBubbleHex = prefs.customOutgoingBubbleHex,
            customIncomingBubbleHex = prefs.customIncomingBubbleHex,
            customWallpaperTopHex = prefs.customWallpaperTopHex,
            customWallpaperBottomHex = prefs.customWallpaperBottomHex,
            lowPerformanceMode = viewModel.isLowEndDevice || prefs.ultraOptimizationEnabled,
            ultraOptimizationEnabled = prefs.ultraOptimizationEnabled,
            chatDesignStyle = prefs.chatDesignStyle,
            glassInterfaceEnabled = prefs.glassInterfaceEnabled
        )
    }
    val navAnimMs = when {
        visualConfig.isUltraLite -> 0
        visualConfig.lowPerformanceMode -> visualConfig.animationDurationMillis.coerceAtMost(180)
        else -> visualConfig.animationDurationMillis
    }
    val navExitMs = if (visualConfig.isUltraLite) 0 else (navAnimMs * 0.85f).toInt()

    CompositionLocalProvider(
        LocalFluxBadgesSnapshot provides badgesSnapshot,
        LocalFluxInAppNotifier provides inAppNotifier
    ) {
    FluxTheme(
        themeMode = prefs.themeMode,
        accentPreset = prefs.accentPreset,
        visualConfig = visualConfig
    ) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val activeRoute = navBackStackEntry?.destination?.route
        val useBottomBar = prefs.navigationBarStyle == NavigationBarStyle.BOTTOM_BAR
        val railPagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
        val bottomPagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
        val showLiveHomeUnderlay = authState is AuthUiState.Ready &&
            !isCurrentUserBanned &&
            !isLocked &&
            !showOnlineTerms &&
            activeRoute != null &&
            activeRoute != ROUTE_LOADING &&
            activeRoute != ROUTE_WELCOME &&
            activeRoute != ROUTE_PHONE &&
            activeRoute != ROUTE_CODE &&
            activeRoute != ROUTE_QR_AUTH &&
            activeRoute != ROUTE_PASSWORD &&
            activeRoute != ROUTE_REGISTER

        // Preload contacts in background immediately on entry so all 3 united screens are ready for instant swiping
        LaunchedEffect(authState) {
            if (authState is AuthUiState.Ready) {
                viewModel.ensureContactsLoaded()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (showLiveHomeUnderlay) {
                val chats by viewModel.chats.collectAsStateWithLifecycle()
                val contacts by viewModel.contacts.collectAsStateWithLifecycle()
                val storyStatuses by viewModel.storyStatuses.collectAsStateWithLifecycle()
                val chatFolders by viewModel.chatFolders.collectAsStateWithLifecycle()
                val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
                val playingAudio by viewModel.playingAudio.collectAsStateWithLifecycle()
                val activeGroupCall by viewModel.activeGroupCall.collectAsStateWithLifecycle()
                val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
                val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
                val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                val globalSearchResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
                val isGlobalSearching by viewModel.isGlobalSearching.collectAsStateWithLifecycle()
                val messageSearchResults by viewModel.messageSearchResults.collectAsStateWithLifecycle()
                val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                val totalUnread = remember(chats) { chats.sumOf { if (it.isMuted) 0 else it.unreadCount } }

                LaunchedEffect(useBottomBar, bottomPagerState.currentPage, authState) {
                    if (authState is AuthUiState.Ready && useBottomBar && bottomPagerState.currentPage == 1) {
                        viewModel.refreshCallHistory()
                    }
                }

                BackHandler(
                    enabled = activeRoute == ROUTE_CHATS &&
                        (if (useBottomBar) bottomPagerState.currentPage != 0 else railPagerState.currentPage != 0)
                ) {
                    if (useBottomBar) {
                        scope.launch {
                            bottomPagerState.animateScrollToPage(
                                0,
                                animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                            )
                        }
                    } else {
                        scope.launch {
                            railPagerState.animateScrollToPage(
                                0,
                                animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                            )
                        }
                    }
                }

                val openChatsContent: @Composable () -> Unit = {
                    ChatsScreen(
                        strings = strings,
                        chats = chats,
                        storyStatuses = storyStatuses,
                        chatFolders = chatFolders,
                        selectedFolderId = selectedFolderId,
                        playingAudio = playingAudio,
                        activeGroupCall = activeGroupCall,
                        accounts = prefs.accounts,
                        activeAccountId = prefs.activeAccountId,
                        connectionState = connectionState,
                        connectionProtocolMode = connectionProtocolMode,
                        connectionDiagnostics = connectionDiagnostics,
                        onSelectConnectionProtocol = { viewModel.setConnectionProtocolMode(it) },
                        onRetryConnection = { viewModel.retryConnection() },
                        selectedTab = selectedTab,
                        searchQuery = searchQuery,
                        globalSearchResults = globalSearchResults,
                        isGlobalSearching = isGlobalSearching,
                        messageSearchResults = messageSearchResults,
                        showEdgeRail = !useBottomBar,
                        onSelectTab = { viewModel.selectTab(it) },
                        onSelectFolder = { viewModel.selectFolder(it) },
                        onCreateFolder = { t, grp, ch, cnt, bots -> viewModel.createChatFolder(t, grp, ch, cnt, bots) },
                        onPostPhotoStory = { path, cap -> viewModel.postPhotoStoryFile(path, cap) },
                        onPostVideoStory = { path, dur, cap -> viewModel.postVideoStoryFile(path, dur, cap) },
                        onTogglePlayPauseAudio = { viewModel.togglePlayPauseAudio() },
                        onStopAudioPlayer = { viewModel.stopAudioPlayer() },
                        onOpenGroupCallSheet = { showGroupCallSheet = true },
                        onToggleGroupCallMute = { id, mute -> viewModel.toggleGroupCallMyMute(id, mute) },
                        onLeaveGroupCall = { id -> viewModel.leaveGroupCall(id) },
                        onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                        onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                        onOpenChat = { chatId ->
                            navController.navigate("chat/$chatId") { launchSingleTop = true }
                        },
                        onOpenSearchResult = { resultChat ->
                            scope.launch {
                                val openedId = viewModel.openGlobalSearchResult(resultChat)
                                if (openedId != null && (openedId != 0L || resultChat.kind == com.example.data.ChatKind.SAVED_MESSAGES)) {
                                    navController.navigate("chat/$openedId") { launchSingleTop = true }
                                } else {
                                    val peerUid = resultChat.peerUserId
                                    if (peerUid != null && peerUid > 0L) {
                                        navController.navigate("user_profile/$peerUid") { launchSingleTop = true }
                                    }
                                }
                            }
                        },
                        onOpenChatAtMessage = { cid, mid ->
                            navController.navigate("chat/$cid?jumpMsgId=$mid") { launchSingleTop = true }
                        },
                        onOpenContacts = {
                            if (useBottomBar) {
                                scope.launch {
                                    bottomPagerState.animateScrollToPage(
                                        2,
                                        animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                    )
                                }
                            } else {
                                navController.navigate(ROUTE_CONTACTS) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOpenSettings = {
                            if (useBottomBar) {
                                scope.launch {
                                    bottomPagerState.animateScrollToPage(
                                        3,
                                        animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                    )
                                }
                            } else {
                                scope.launch {
                                    railPagerState.animateScrollToPage(
                                        1,
                                        animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                    )
                                }
                            }
                        },
                        onOpenCalls = {
                            if (useBottomBar) {
                                scope.launch {
                                    bottomPagerState.animateScrollToPage(
                                        1,
                                        animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                    )
                                }
                            } else {
                                navController.navigate(ROUTE_CALLS)
                            }
                        },
                        onOpenDiscovery = { navController.navigate(ROUTE_DISCOVERY) },
                        onTogglePin = { id, pin -> viewModel.toggleChatPin(id, pin) },
                        onToggleMute = { id, mute -> viewModel.toggleChatMute(id, mute) },
                        onToggleArchive = { id, archive -> viewModel.toggleArchiveChat(id, archive) },
                        onMarkRead = { id -> viewModel.markChatRead(id) },
                        onMarkAllRead = { viewModel.markAllChatsRead() },
                        onLeaveOrDelete = { id -> viewModel.leaveOrDeleteChat(id) },
                        onLoadMoreChats = { viewModel.loadMoreChats() },
                        onFetchContacts = { viewModel.fetchContacts() },
                        onImportPhoneContacts = { phones -> viewModel.importPhoneContacts(phones) },
                        onCreatePrivateChat = { uid -> viewModel.openPrivateChat(uid) },
                        onOpenSavedMessages = { viewModel.openSavedMessages() },
                        onCreateGroup = { title, ids -> viewModel.createGroup(title, ids) },
                        onCreateChannel = { title, desc -> viewModel.createChannel(title, desc) },
                        onCreateGroupOrChannelWizard = { title, desc, isCh, isPub, link, ids, uri ->
                            viewModel.createGroupOrChannelWizard(title, desc, isCh, isPub, link, ids, uri)
                        },
                        currentUserId = currentUser?.id ?: 0L,
                        onLoadStory = { cid, sid -> viewModel.loadStory(cid, sid) },
                        onFetchStoryStats = { sid, oid -> viewModel.fetchStoryStats(sid, oid) },
                        onEditStoryCaption = { sid, caption, oid -> viewModel.editStoryCaption(sid, caption, oid) },
                        onDeleteStory = { sid -> viewModel.deleteStory(sid) },
                        onRefreshStories = { viewModel.refreshStories() },
                        onReactToStory = { sid, oid, emoji -> viewModel.reactToStory(sid, oid, emoji) }
                    )
                }

                val openSettingsContent: @Composable () -> Unit = {
                    SettingsScreen(
                        strings = strings,
                        currentUser = currentUser,
                        accounts = prefs.accounts,
                        activeAccountId = prefs.activeAccountId,
                        showEdgeRail = !useBottomBar,
                        onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                        onBackToChats = {
                            if (useBottomBar) {
                                scope.launch {
                                    bottomPagerState.animateScrollToPage(
                                        0,
                                        animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                    )
                                }
                            } else {
                                scope.launch {
                                    railPagerState.animateScrollToPage(
                                        0,
                                        animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                    )
                                }
                            }
                        },
                        onOpenSection = { section ->
                            navController.navigate("settings_sub/${section.name}")
                        },
                        onOpenDigitalId = {
                            inAppNotifier.show("Открываем Цифровой ID…")
                            scope.launch {
                                val resolved = runCatching { viewModel.resolveOfficialDigitalIdMiniAppUrl() }.getOrNull()
                                val targetUrl = resolved?.url?.takeIf { it.isNotBlank() }
                                if (targetUrl != null) {
                                    globalMiniAppState = MiniAppLaunchTarget(
                                        title = resolved.title.ifBlank { "Цифровой ID" },
                                        url = targetUrl,
                                        botUserId = resolved.userId ?: 0L,
                                        chatId = resolved.chatId ?: 0L
                                    )
                                } else {
                                    inAppNotifier.show("Цифровой ID сейчас недоступен")
                                }
                            }
                        },
                        onLogOut = { viewModel.logOut() }
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (useBottomBar) {
                        val callHistoryForTab by viewModel.callHistory.collectAsStateWithLifecycle()
                        val liveBottomPagePos by remember {
                            derivedStateOf {
                                (bottomPagerState.currentPage + bottomPagerState.currentPageOffsetFraction)
                                    .coerceIn(0f, 3f)
                            }
                        }

                        // All 4 primary screens remain permanently mounted in memory (beyondViewportPageCount = 3)
                        // while smoothly following finger swipes and bottom-pill drags 1:1.
                        HorizontalPager(
                            state = bottomPagerState,
                            beyondViewportPageCount = 3,
                            userScrollEnabled = activeRoute == ROUTE_CHATS,
                            key = { it },
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            when (page) {
                                0 -> openChatsContent()
                                1 -> CallsHistoryScreen(
                                    strings = strings,
                                    callHistory = callHistoryForTab,
                                    onBack = null,
                                    onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                                    onClearHistory = { viewModel.clearCallHistory() },
                                    onCreateCallLink = { title, isVideo ->
                                        viewModel.createCallJoinLink(title = title, isVideo = isVideo)
                                        showGroupCallSheet = true
                                    },
                                    onJoinCallByLink = { link ->
                                        viewModel.joinCallByLink(link = link, isVideo = true)
                                        showGroupCallSheet = true
                                    },
                                    onRefreshCalls = { viewModel.refreshCallHistory() }
                                )
                                2 -> FluxContactsTabScreen(
                                    contacts = contacts,
                                    onEnsureContactsLoaded = { viewModel.ensureContactsLoaded() },
                                    onSyncPhoneContacts = { phones -> viewModel.syncPhoneBookContacts(phones) },
                                    onFindUserById = { q -> viewModel.findUserByIdQuery(q) },
                                    onOpenUserChat = { uid ->
                                        val cid = viewModel.openPrivateChat(uid)
                                        if (cid != null) {
                                            navController.navigate("chat/$cid") { launchSingleTop = true }
                                        } else {
                                            navController.navigate("user_profile/$uid") { launchSingleTop = true }
                                        }
                                    },
                                    onOpenUserProfile = { uid ->
                                        navController.navigate("user_profile/$uid") {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                                else -> openSettingsContent()
                            }
                        }

                        FluxBottomNavigationPill(
                            selectedPage = bottomPagerState.currentPage,
                            pagePosition = liveBottomPagePos,
                            unreadCount = totalUnread,
                            onScrubPage = { frac ->
                                val clamped = frac.coerceIn(0f, 3f)
                                val basePage = clamped.roundToInt().coerceIn(0, 3)
                                val offsetFrac = (clamped - basePage).coerceIn(-0.5f, 0.5f)
                                scope.launch {
                                    bottomPagerState.scrollToPage(basePage, offsetFrac)
                                }
                            },
                            onSelectPage = { targetPage ->
                                val target = targetPage.coerceIn(0, 3)
                                scope.launch {
                                    if (visualConfig.isUltraLite || navAnimMs <= 0) {
                                        bottomPagerState.scrollToPage(target)
                                    } else {
                                        bottomPagerState.animateScrollToPage(
                                            target,
                                            animationSpec = tween(navAnimMs.coerceIn(180, 260), easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(10f)
                        )
                    } else {
                        HorizontalPager(
                            state = railPagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = activeRoute == ROUTE_CHATS,
                            key = { it },
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            when (page) {
                                0 -> openChatsContent()
                                else -> openSettingsContent()
                            }
                        }
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = ROUTE_LOADING,
                enterTransition = {
                    if (visualConfig.isUltraLite || navAnimMs <= 0) {
                        androidx.compose.animation.EnterTransition.None
                    } else {
                        fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                            )
                    }
                },
                exitTransition = {
                    if (visualConfig.isUltraLite || navExitMs <= 0) {
                        androidx.compose.animation.ExitTransition.None
                    } else {
                        fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)) +
                            scaleOut(
                                targetScale = 1.02f,
                                animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                            )
                    }
                }
            ) {
                composable(ROUTE_LOADING) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                composable(ROUTE_WELCOME) {
                    WelcomeScreen(
                        strings = strings,
                        onAcceptAndContinue = { viewModel.acceptTerms() }
                    )
                }

                composable(ROUTE_PHONE) {
                    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
                    val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
                    val authError by viewModel.authError.collectAsStateWithLifecycle()
                    PhoneAuthScreen(
                        strings = strings,
                        language = prefs.language,
                        connectionState = connectionState,
                        busy = authBusy,
                        error = authError,
                        onSubmitPhone = { viewModel.submitPhoneNumber(it) },
                        onRequestQrLogin = { viewModel.requestQrLogin() },
                        onClearError = { viewModel.clearAuthError() },
                        vpnBypassEnabled = prefs.vpnBypassEnabled,
                        networkRouteLabel = viewModel.networkRouteLabel(),
                        onToggleVpnBypass = { viewModel.setVpnBypassEnabled(it) }
                    )
                }

                composable(ROUTE_CODE) {
                    val codeState = authState as? AuthUiState.WaitCode
                    if (codeState != null) {
                        val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
                        val authError by viewModel.authError.collectAsStateWithLifecycle()
                        CodeAuthScreen(
                            state = codeState,
                            strings = strings,
                            busy = authBusy,
                            error = authError,
                            onSubmitCode = { viewModel.submitAuthCode(it) },
                            onResendCode = { viewModel.resendAuthCode() },
                            onRequestQrLogin = { viewModel.requestQrLogin() },
                            onChangeNumber = { viewModel.resetToPhoneAuth() },
                            onClearError = { viewModel.clearAuthError() }
                        )
                    }
                }

                composable(ROUTE_QR_AUTH) {
                    val qrState = authState as? AuthUiState.WaitQrConfirmation
                    if (qrState != null) {
                        QrAuthScreen(
                            state = qrState,
                            strings = strings,
                            onRefreshQr = { viewModel.requestQrLogin() },
                            onBackToPhone = { viewModel.resetToPhoneAuth() }
                        )
                    }
                }

                composable(ROUTE_PASSWORD) {
                    val pwdState = authState as? AuthUiState.WaitPassword
                    if (pwdState != null) {
                        val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
                        val authError by viewModel.authError.collectAsStateWithLifecycle()
                        PasswordAuthScreen(
                            state = pwdState,
                            strings = strings,
                            busy = authBusy,
                            error = authError,
                            onSubmitPassword = { viewModel.submitPassword(it) }
                        )
                    }
                }

                composable(ROUTE_REGISTER) {
                    val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
                    val authError by viewModel.authError.collectAsStateWithLifecycle()
                    RegistrationAuthScreen(
                        strings = strings,
                        busy = authBusy,
                        error = authError,
                        onRegister = { first, last -> viewModel.registerAccount(first, last) }
                    )
                }

                composable(
                    route = ROUTE_CHATS,
                    exitTransition = { androidx.compose.animation.ExitTransition.None },
                    popEnterTransition = { androidx.compose.animation.EnterTransition.None }
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }

                composable(route = ROUTE_SETTINGS) {
                    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                    SettingsScreen(
                        strings = strings,
                        currentUser = currentUser,
                        accounts = prefs.accounts,
                        activeAccountId = prefs.activeAccountId,
                        onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                        onBackToChats = { navController.popBackStack() },
                        onOpenSection = { section ->
                            navController.navigate("settings_sub/${section.name}")
                        },
                        onOpenDigitalId = {
                            inAppNotifier.show("Открываем Цифровой ID…")
                            scope.launch {
                                val resolved = runCatching { viewModel.resolveOfficialDigitalIdMiniAppUrl() }.getOrNull()
                                val targetUrl = resolved?.url?.takeIf { it.isNotBlank() }
                                if (targetUrl != null) {
                                    globalMiniAppState = MiniAppLaunchTarget(
                                        title = resolved.title.ifBlank { "Цифровой ID" },
                                        url = targetUrl,
                                        botUserId = resolved.userId ?: 0L,
                                        chatId = resolved.chatId ?: 0L
                                    )
                                } else {
                                    inAppNotifier.show("Цифровой ID сейчас недоступен")
                                }
                            }
                        },
                        onLogOut = { viewModel.logOut() }
                    )
                }

                composable(
                    route = ROUTE_CHAT_DETAIL,
                    arguments = listOf(
                        navArgument("chatId") { type = NavType.LongType },
                        navArgument("jumpMsgId") {
                            type = NavType.LongType
                            defaultValue = 0L
                        }
                    ),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    }
                ) { backStackEntry ->
                    val chatId = backStackEntry.arguments?.getLong("chatId") ?: 0L
                    val jumpMsgId = backStackEntry.arguments?.getLong("jumpMsgId") ?: 0L
                    val chats by viewModel.chats.collectAsStateWithLifecycle()
                    val activeMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
                    val activeGroupCall by viewModel.activeGroupCall.collectAsStateWithLifecycle()
                    val playingAudio by viewModel.playingAudio.collectAsStateWithLifecycle()
                    val fileDownloads by viewModel.fileDownloads.collectAsStateWithLifecycle()
                    val uploadProgressByMsgId by viewModel.uploadProgressByMsgId.collectAsStateWithLifecycle()
                    val voiceTranscriptions by viewModel.voiceTranscriptions.collectAsStateWithLifecycle()
                    val transcribingMessageIds by viewModel.transcribingMessageIds.collectAsStateWithLifecycle()
                    val draftsByChat by viewModel.draftsByChat.collectAsStateWithLifecycle()
                    val scheduledMessagesByChat by viewModel.scheduledMessagesByChat.collectAsStateWithLifecycle()
                    val activeLiveLocations by viewModel.activeLiveLocations.collectAsStateWithLifecycle()
                    val botCommandsByChat by viewModel.botCommandsByChat.collectAsStateWithLifecycle()
                    val animojiSets by viewModel.animojiSets.collectAsStateWithLifecycle()
                    val pinnedMessagesByChat by viewModel.pinnedMessagesByChat.collectAsStateWithLifecycle()
                    var lastKnownChat by remember(chatId) { mutableStateOf<com.example.data.ChatItemUi?>(null) }
                    val liveChat = remember(chats, chatId) {
                        chats.firstOrNull { it.id == chatId } ?: viewModel.getChatById(chatId)
                    }
                    LaunchedEffect(liveChat) {
                        if (liveChat != null) {
                            lastKnownChat = liveChat
                        }
                    }
                    val chat = liveChat ?: lastKnownChat
                    val msgs = activeMessages[chatId].orEmpty()

                    val animojiIndex = remember(animojiSets) {
                        com.example.ui.components.FluxAnimojiIndex.fromSets(animojiSets)
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.example.ui.components.LocalFluxAnimojiIndex provides animojiIndex
                    ) {
                    ChatDetailScreen(
                        chatId = chatId,
                        chat = chat,
                        allChats = chats,
                        messages = msgs,
                        extraPinnedMessages = pinnedMessagesByChat[chatId].orEmpty(),
                        quickReplies = prefs.quickReplies,
                        textSizeSp = prefs.chatTextSizeSp,
                        strings = strings,
                        activeGroupCall = activeGroupCall,
                        playingAudio = playingAudio,
                        onBack = { navController.popBackStack() },
                        onWatchChat = { viewModel.watchChat(it) },
                        onCloseChatWatch = { viewModel.closeChatWatch(it) },
                        onLoadOlder = { cid, oldest -> viewModel.loadOlderMessages(cid, oldest) },
                        onLoadMessagesAround = { cid, mid, ts -> viewModel.loadMessagesAround(cid, mid, ts) },
                        onMarkVisible = { cid, ids -> viewModel.markMessagesVisible(cid, ids) },
                        onTyping = { viewModel.sendTyping(it) },
                        onTypingAction = { cid, action -> viewModel.sendTyping(cid, action) },
                        onSendText = { cid, txt, reply -> viewModel.sendTextMessage(cid, txt, reply) },
                        onSendFormatted = { cid, txt, ents, rep, silent, sched, online, topicId, threadId ->
                            viewModel.sendFormattedMessage(cid, txt, ents, rep, silent, sched, online, topicId, threadId)
                        },
                        onSendPhotoUri = { cid, uri -> viewModel.sendPhotoUri(cid, uri) },
                        onSendMediaAlbumUris = { cid, uris, cap, replyId ->
                            viewModel.sendMediaAlbumUris(cid, uris, cap, replyId)
                        },
                        onSendEditedPhotoFile = { cid, path, cap, spoiler, topicId ->
                            viewModel.sendEditedPhotoFile(cid, path, cap, spoiler, forumTopicId = topicId)
                        },
                        onSendEditedVideoFile = { cid, path, cap, spoiler, dur, topicId ->
                            viewModel.sendEditedVideoFile(cid, path, cap, spoiler, dur, forumTopicId = topicId)
                        },
                        onSendVideoNoteFile = { cid, path, dur, topicId ->
                            viewModel.sendVideoNoteFile(cid, path, dur, topicId)
                        },
                        onSendAudioUri = { cid, uri, topicId -> viewModel.sendAudioUri(cid, uri, topicId) },
                        onSendLocation = { cid, lat, lon, acc, topicId ->
                            viewModel.sendLocation(cid, lat, lon, acc, topicId)
                        },
                        onSendContact = { cid, user, topicId -> viewModel.sendContact(cid, user, topicId) },
                        onPostPhotoStory = { path, cap -> viewModel.postPhotoStoryFile(path, cap) },
                        onPostVideoStory = { path, dur, cap -> viewModel.postVideoStoryFile(path, dur, cap) },
                        onFetchSavedGifs = { viewModel.fetchSavedGifs() },
                        onSearchGifs = { cid, q -> viewModel.searchGifs(cid, q) },
                        onSendGif = { cid, gif -> viewModel.sendGif(cid, gif) },
                        onFetchForumTopics = { cid -> viewModel.fetchForumTopics(cid) },
                        onCreateForumTopic = { cid, name -> viewModel.createForumTopic(cid, name) },
                        onFetchTopicMessages = { cid, tid -> viewModel.fetchForumTopicMessages(cid, tid) },
                        onFetchThreadComments = { cid, mid -> viewModel.fetchThreadComments(cid, mid) },
                        onSetAutoDeleteTime = { cid, sec -> viewModel.setChatAutoDeleteTime(cid, sec) },
                        onStartOrJoinVoiceChat = { cid, t ->
                            viewModel.startOrJoinVoiceChat(cid, t, isVideo = true)
                            showGroupCallSheet = true
                        },
                        onOpenGroupCallSheet = { showGroupCallSheet = true },
                        onToggleGroupCallMute = { id, mute -> viewModel.toggleGroupCallMyMute(id, mute) },
                        onLeaveGroupCall = { id -> viewModel.leaveGroupCall(id) },
                        onTriggerCallback = { cid, mid, data -> viewModel.triggerInlineCallback(cid, mid, data) },
                        onOpenMiniApp = { cid, bid, url -> viewModel.openMiniApp(cid, bid, url) },
                        onOpenMiniAppWithStartParam = { cid, bid, url, sp -> viewModel.openMiniApp(cid, bid, url, sp) },
                        onBuildMiniAppBridgeConfig = { bid, cid, url, dark, prim, bg, secBg, txt ->
                            viewModel.buildMiniAppBridgeConfig(bid, cid, url, dark, prim, bg, secBg, txt)
                        },
                        onTranslateMessage = { cid, mid -> viewModel.translateMessage(cid, mid) },
                        onOpenUserChat = { uid ->
                            val targetCid = viewModel.openPrivateChat(uid)
                            if (targetCid != null) {
                                navController.navigate("chat/$targetCid") {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onPlayAudioTrack = { p, t, perf -> viewModel.playAudioTrack(p, t, perf) },
                        onTogglePlayPauseAudio = { viewModel.togglePlayPauseAudio() },
                        onStopAudioPlayer = { viewModel.stopAudioPlayer() },
                        onSendDocumentUri = { cid, uri -> viewModel.sendDocumentUri(cid, uri) },
                        onSendVoiceFile = { cid, path, dur -> viewModel.sendVoiceFile(cid, path, dur) },
                        onSendSticker = { cid, path, w, h, emoji, sid, rUrl ->
                            viewModel.sendSticker(cid, path, w, h, emoji, sid, rUrl)
                        },
                        onSendPoll = { cid, q, opts, anon, multi -> viewModel.sendPoll(cid, q, opts, anon, multi) },
                        onVotePoll = { cid, mid, ids -> viewModel.votePoll(cid, mid, ids) },
                        onFetchStickerSets = { viewModel.fetchInstalledStickerSets() },
                        onFetchContacts = { viewModel.fetchContacts() },
                        onEditMessage = { cid, mid, txt -> viewModel.editMessage(cid, mid, txt) },
                        onEditFormattedMessage = { cid, mid, txt, ents -> viewModel.editFormattedMessage(cid, mid, txt, ents) },
                        onDeleteMessage = { cid, mid, forAll -> viewModel.deleteMessage(cid, mid, forAll) },
                        onForwardMessage = { to, from, mid -> viewModel.forwardMessage(to, from, mid) },
                        onPinMessage = { cid, mid -> viewModel.pinMessage(cid, mid) },
                        onUnpinAllMessages = { cid -> viewModel.unpinAllMessages(cid) },
                        onToggleReaction = { cid, mid, emoji, chosen -> viewModel.toggleReaction(cid, mid, emoji, chosen) },
                        onRequestFileDownload = { fid -> viewModel.requestFileDownload(fid) },
                        onToggleMute = { cid, mute -> viewModel.toggleChatMute(cid, mute) },
                        onOpenProfile = { cid -> navController.navigate("profile/$cid") },
                        onOpenSharedMedia = { cid -> navController.navigate("shared_media/$cid") },
                        onClearChatHistory = { cid, forAll -> viewModel.clearChatHistory(cid, forAll) },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onSearchMessages = { cid, q -> viewModel.searchChatMessages(cid, q) },
                        onResolveMediaUrl = { cid, mid, media -> viewModel.resolveMediaUrl(cid, mid, media) },
                        fileDownloads = fileDownloads,
                        onDownloadOrOpenDocument = { cid, mid, media, onReady ->
                            viewModel.downloadOrOpenDocument(cid, mid, media, onReady)
                        },
                        onEnsureVoiceLocalFile = { mid, src -> viewModel.ensureVoiceLocalFile(mid, src) },
                        onOpenInAppLink = openLinkInFlux,
                        voiceTranscriptions = voiceTranscriptions,
                        transcribingMessageIds = transcribingMessageIds,
                        onRequestVoiceTranscription = { cid, mid, mediaId ->
                            viewModel.requestVoiceTranscription(cid, mid, mediaId)
                        },
                        initialDraft = draftsByChat[chatId] ?: chat?.draftText.orEmpty(),
                        onSaveDraft = { cid, txt -> viewModel.saveChatDraft(cid, txt) },
                        onFetchChatMembers = { cid -> viewModel.fetchChatMembers(cid) },
                        onFetchMessageReadStatus = { cid, tsMs, sid ->
                            viewModel.fetchMessageReadStatus(cid, tsMs, sid)
                        },
                        onFetchMessageReactions = { cid, mid ->
                            viewModel.fetchMessageDetailedReactions(cid, mid)
                        },
                        onOpenUserProfile = { uid ->
                            if (uid > 0L) {
                                navController.navigate("user_profile/$uid") {
                                    launchSingleTop = true
                                }
                            }
                        },
                        initialJumpMessageId = jumpMsgId,
                        isCurrentUserOwner = isCurrentUserOwner,
                        onForwardMessages = { to, from, ids, hideAuthor ->
                            viewModel.forwardMessages(to, from, ids, hideAuthor)
                        },
                        onCancelPollVote = { cid, mid -> viewModel.cancelPollVote(cid, mid) },
                        onDeleteMessageForFlux = { cid, msg -> viewModel.deleteMessageForFlux(cid, msg) },
                        onRefreshStickerSets = { viewModel.fetchInstalledStickerSets(forceRefresh = true) },
                        onFetchStickerSetForPreview = { sid, stId -> viewModel.fetchStickerSetForPreview(sid, stId) },
                        onIsStickerSetSaved = { sid -> viewModel.isStickerSetSaved(sid) },
                        onSaveStickerSet = { pack -> viewModel.saveStickerSet(pack) },
                        onRemoveStickerSet = { sid -> viewModel.removeStickerSet(sid) },
                        onSendThreadComment = { chId, postId, threadCid, txt ->
                            viewModel.sendThreadComment(chId, postId, threadCid, txt)
                        },
                        onExportMessageFileToUri = { cid, msg, destUri ->
                            viewModel.exportMessageToUri(cid, msg, destUri)
                        },
                        onSaveMessageToDownloads = { cid, msg ->
                            viewModel.saveMessageFileToDownloads(cid, msg)
                        },
                        onSaveUrlMedia = { url, isVideo ->
                            viewModel.saveUrlToGalleryOrDownloads(url, isVideo)
                        },
                        uploadProgressByMsgId = uploadProgressByMsgId,
                        scheduledMessages = scheduledMessagesByChat[chatId].orEmpty(),
                        activeLiveLocation = activeLiveLocations[chatId],
                        botCommands = botCommandsByChat[chatId].orEmpty(),
                        animojiSets = animojiSets,
                        onFetchTrendingStickerSets = { viewModel.fetchTrendingStickerSets() },
                        onSearchStickerSets = { q -> viewModel.searchStickerSets(q) },
                        onRefreshScheduledMessages = { cid -> viewModel.refreshScheduledMessages(cid) },
                        onEditScheduledMessage = { cid, mid, txt, timeMs ->
                            viewModel.editScheduledMessage(cid, mid, txt, timeMs)
                        },
                        onCancelScheduledMessage = { cid, mid -> viewModel.cancelScheduledMessage(cid, mid) },
                        onSendScheduledMessageNow = { cid, mid -> viewModel.sendScheduledMessageNow(cid, mid) },
                        onFetchBotCommands = { cid -> viewModel.fetchBotCommands(cid) },
                        onSendLiveLocation = { cid, lat, lon, mins, acc, addr ->
                            viewModel.sendLiveLocation(cid, lat, lon, mins, acc, addr)
                        },
                        onStopLiveLocation = { cid -> viewModel.stopLiveLocation(cid) },
                        onTriggerCallbackWithIntent = { cid, mid, data, intent ->
                            viewModel.triggerInlineCallback(cid, mid, data, intent)
                        },
                        onDownloadMediaForMessage = { cid, mid, media, onReady ->
                            viewModel.downloadMediaForMessage(cid, mid, media, onReady)
                        },
                        onCancelMediaDownload = { mid -> viewModel.cancelMediaDownload(mid) },
                        onSubscribeChannel = { cid -> viewModel.subscribeToChannel(cid) },
                        onUnsubscribeChannel = { cid -> viewModel.unsubscribeFromChannel(cid) },
                        onRetryFailedMessage = { cid, mid -> viewModel.retryFailedMessage(cid, mid) },
                        onCancelFailedMessage = { cid, mid -> viewModel.cancelFailedMessage(cid, mid) }
                    )
                    }
                }

                composable(
                    route = ROUTE_PROFILE,
                    arguments = listOf(navArgument("chatId") { type = NavType.LongType }),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    }
                ) { backStackEntry ->
                    val chatId = backStackEntry.arguments?.getLong("chatId") ?: 0L
                    ProfileDetailScreen(
                        chatId = chatId,
                        strings = strings,
                        onBack = { navController.popBackStack() },
                        onOpenChat = { targetChatId ->
                            navController.navigate("chat/$targetChatId") {
                                launchSingleTop = true
                            }
                        },
                        onCreatePrivateChat = { uid -> viewModel.openPrivateChat(uid) },
                        onFetchChatProfile = { cid -> viewModel.fetchChatFullProfile(cid) },
                        onFetchUserProfile = { uid -> viewModel.fetchUserFullProfile(uid) },
                        onFetchCommonGroups = { uid -> viewModel.fetchCommonGroups(uid) },
                        onFetchChatMembers = { cid -> viewModel.fetchChatMembers(cid) },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onToggleMute = { cid, mute -> viewModel.toggleChatMute(cid, mute) },
                        onLeaveOrDelete = { cid -> viewModel.leaveOrDeleteChat(cid) },
                        onAddOrEditContact = { uid, f, l, ph -> viewModel.addOrEditContact(uid, f, l, ph) },
                        onSetBlocked = { uid, blocked -> viewModel.setUserBlocked(uid, blocked) },
                        onStartOrJoinVoiceChat = { cid, t -> viewModel.startOrJoinVoiceChat(cid, t) },
                        onUpdateChatDetails = { cid, t, d -> viewModel.updateChatDetails(cid, t, d) },
                        onFetchContacts = { viewModel.fetchContacts() },
                        onAddChatMember = { cid, uid -> viewModel.addChatMember(cid, uid) },
                        onRemoveChatMember = { cid, uid -> viewModel.removeChatMember(cid, uid) },
                        onSetChatMemberAdmin = { cid, uid, makeAdmin -> viewModel.setChatMemberAdmin(cid, uid, makeAdmin) },
                        onUpdateChatMemberAdminPermissions = { cid, uid, isAdmin, perms ->
                            viewModel.updateChatMemberAdminPermissions(cid, uid, isAdmin, perms)
                        },
                        onFetchChatBannedMembers = { cid -> viewModel.fetchChatBannedMembers(cid) },
                        onBanChatMember = { cid, uid, ban -> viewModel.banChatMember(cid, uid, ban) },
                        onFetchChatJoinRequests = { cid -> viewModel.fetchChatJoinRequests(cid) },
                        onHandleChatJoinRequest = { cid, uid, approve -> viewModel.handleChatJoinRequest(cid, uid, approve) },
                        onRevokeInviteLink = { cid -> viewModel.revokeChatInviteLink(cid) },
                        onSetChatNoForwards = { cid, enabled -> viewModel.setChatNoForwards(cid, enabled) },
                        onSavePhoto = { url -> viewModel.saveUrlToGalleryOrDownloads(url, isVideo = false) },
                        onShowToast = { msg -> inAppNotifier.show(msg) },
                        onSubscribeChannel = { cid, link -> viewModel.subscribeToChannel(cid, link) },
                        onUnsubscribeChannel = { cid -> viewModel.unsubscribeFromChannel(cid) },
                        onFetchChatMedia = { cid, type -> viewModel.fetchChatMedia(cid, type) },
                        storyArchiveEnabled = prefs.storyArchiveEnabled,
                        onOpenMediaMessage = { cid, mid ->
                            navController.navigate("chat/$cid?jumpMsgId=$mid") {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(
                    route = ROUTE_USER_PROFILE,
                    arguments = listOf(navArgument("userId") { type = NavType.LongType }),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    }
                ) { backStackEntry ->
                    val targetUserId = backStackEntry.arguments?.getLong("userId") ?: 0L
                    val directChatId = remember(targetUserId) {
                        viewModel.findDirectChatIdForUser(targetUserId)
                    }
                    ProfileDetailScreen(
                        chatId = directChatId,
                        initialUserId = targetUserId,
                        strings = strings,
                        onBack = { navController.popBackStack() },
                        onOpenChat = { targetChatId ->
                            navController.navigate("chat/$targetChatId") {
                                launchSingleTop = true
                            }
                        },
                        onCreatePrivateChat = { uid -> viewModel.openPrivateChat(uid) },
                        onFetchChatProfile = { cid -> viewModel.fetchChatFullProfile(cid) },
                        onFetchUserProfile = { uid -> viewModel.fetchUserFullProfile(uid) },
                        onFetchCommonGroups = { uid -> viewModel.fetchCommonGroups(uid) },
                        onFetchChatMembers = { cid -> viewModel.fetchChatMembers(cid) },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onToggleMute = { cid, mute -> viewModel.toggleChatMute(cid, mute) },
                        onLeaveOrDelete = { cid -> viewModel.leaveOrDeleteChat(cid) },
                        onAddOrEditContact = { uid, f, l, ph -> viewModel.addOrEditContact(uid, f, l, ph) },
                        onSetBlocked = { uid, blocked -> viewModel.setUserBlocked(uid, blocked) },
                        onStartOrJoinVoiceChat = { cid, t -> viewModel.startOrJoinVoiceChat(cid, t) },
                        onUpdateChatDetails = { cid, t, d -> viewModel.updateChatDetails(cid, t, d) },
                        onFetchContacts = { viewModel.fetchContacts() },
                        onAddChatMember = { cid, uid -> viewModel.addChatMember(cid, uid) },
                        onRemoveChatMember = { cid, uid -> viewModel.removeChatMember(cid, uid) },
                        onSetChatMemberAdmin = { cid, uid, makeAdmin -> viewModel.setChatMemberAdmin(cid, uid, makeAdmin) },
                        onUpdateChatMemberAdminPermissions = { cid, uid, isAdmin, perms ->
                            viewModel.updateChatMemberAdminPermissions(cid, uid, isAdmin, perms)
                        },
                        onFetchChatBannedMembers = { cid -> viewModel.fetchChatBannedMembers(cid) },
                        onBanChatMember = { cid, uid, ban -> viewModel.banChatMember(cid, uid, ban) },
                        onFetchChatJoinRequests = { cid -> viewModel.fetchChatJoinRequests(cid) },
                        onHandleChatJoinRequest = { cid, uid, approve -> viewModel.handleChatJoinRequest(cid, uid, approve) },
                        onRevokeInviteLink = { cid -> viewModel.revokeChatInviteLink(cid) },
                        onSetChatNoForwards = { cid, enabled -> viewModel.setChatNoForwards(cid, enabled) },
                        onSavePhoto = { url -> viewModel.saveUrlToGalleryOrDownloads(url, isVideo = false) },
                        onShowToast = { msg -> inAppNotifier.show(msg) },
                        onSubscribeChannel = { cid, link -> viewModel.subscribeToChannel(cid, link) },
                        onUnsubscribeChannel = { cid -> viewModel.unsubscribeFromChannel(cid) },
                        onFetchChatMedia = { cid, type -> viewModel.fetchChatMedia(cid, type) },
                        storyArchiveEnabled = prefs.storyArchiveEnabled,
                        onOpenMediaMessage = { cid, mid ->
                            navController.navigate("chat/$cid?jumpMsgId=$mid") {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(
                    route = ROUTE_SETTINGS_SUB,
                    arguments = listOf(navArgument("section") { type = NavType.StringType }),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    }
                ) { backStackEntry ->
                    val name = backStackEntry.arguments?.getString("section") ?: SettingsSection.ABOUT.name
                    val section = SettingsSection.entries.firstOrNull { it.name == name } ?: SettingsSection.ABOUT
                    val onBack: () -> Unit = { navController.popBackStack() }

                    when (section) {
                        SettingsSection.PROFILE -> {
                            val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                            val ownPhotos by viewModel.ownProfilePhotos.collectAsStateWithLifecycle()
                            ProfileEditScreen(
                                strings = strings,
                                user = currentUser,
                                profilePhotos = ownPhotos,
                                onBack = onBack,
                                onSaveProfile = { f, l, b, u -> viewModel.updateProfile(f, l, b, u) },
                                onSaveBirthdate = { d, m, y -> viewModel.setMyBirthdate(d, m, y) },
                                onUpdatePhotoUri = { uri -> viewModel.updateProfilePhotoUri(uri) },
                                onLoadProfilePhotos = { viewModel.loadOwnProfilePhotos() },
                                onDeleteProfilePhoto = { pid, url -> viewModel.deleteOwnProfilePhoto(pid, url) },
                                onSaveProfilePhoto = { url -> viewModel.saveUrlToGalleryOrDownloads(url, isVideo = false) },
                                onLogOut = { viewModel.logOut() }
                            )
                        }

                        SettingsSection.ACCOUNTS -> AccountsSettingsScreen(
                            strings = strings,
                            accounts = prefs.accounts,
                            activeAccountId = prefs.activeAccountId,
                            onBack = onBack,
                            onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                            onAddAccount = { viewModel.addNewAccount() },
                            onRemoveAccount = { accId -> viewModel.removeAccount(accId) }
                        )

                        SettingsSection.SECURITY -> {
                            val twoFa by viewModel.twoFactorStatus.collectAsStateWithLifecycle()
                            val blockedList by viewModel.blockedUsers.collectAsStateWithLifecycle()
                            LaunchedEffect(Unit) {
                                viewModel.loadTwoFactorStatus()
                                viewModel.refreshBlockedUsers()
                            }
                            val realtimeSyncState by viewModel.realtimeSyncState.collectAsStateWithLifecycle()
                            val pmsConfig by viewModel.pmsConfig.collectAsStateWithLifecycle()
                            SecuritySettingsScreen(
                                strings = strings,
                                prefs = prefs,
                                twoFactorStatus = twoFa,
                                blockedCount = blockedList.size,
                                onBack = onBack,
                                onSetPasscode = { enabled, pin -> viewModel.setPasscode(enabled, pin) },
                                onSetBiometricUnlock = { viewModel.setBiometricUnlockEnabled(it) },
                                onAutoLockMinutesChange = { mins -> viewModel.setAutoLockMinutes(mins) },
                                onOpenTwoFactor = { navController.navigate("settings_sub/${SettingsSection.TWO_FACTOR.name}") },
                                onOpenBlacklist = { navController.navigate("settings_sub/${SettingsSection.BLOCKED.name}") },
                                onFetchSessions = { viewModel.fetchSessions() },
                                onTerminateSession = { sid -> viewModel.terminateSession(sid) },
                                onTerminateAllOtherSessions = { viewModel.terminateAllOtherSessions() },
                                isVpnActive = viewModel.isVpnActive(),
                                networkRouteLabel = viewModel.networkRouteLabel(),
                                onToggleVpnBypass = { viewModel.setVpnBypassEnabled(it) },
                                connectionProtocolMode = connectionProtocolMode,
                                connectionDiagnostics = connectionDiagnostics,
                                realtimeSyncState = realtimeSyncState,
                                pmsConfig = pmsConfig,
                                onSelectConnectionProtocol = { viewModel.setConnectionProtocolMode(it) },
                                onRetryConnection = { viewModel.retryConnection() },
                                onForceRealtimeSync = { viewModel.forceRealtimeSync() }
                            )
                        }

                        SettingsSection.TWO_FACTOR -> {
                            val twoFa by viewModel.twoFactorStatus.collectAsStateWithLifecycle()
                            TwoFactorSettingsScreen(
                                strings = strings,
                                status = twoFa,
                                onBack = onBack,
                                onRefresh = { viewModel.loadTwoFactorStatus() },
                                onSetPassword = { p, h, e -> viewModel.setTwoFactorPassword(p, h, e) },
                                onStartPasswordSetup = { p, h, e -> viewModel.startTwoFactorSetup(p, h, e) },
                                onVerifyEmailCode = { tr, c, p, h, e -> viewModel.verifyTwoFactorEmailCode(tr, c, p, h, e) },
                                onChangePassword = { cur, nw, h -> viewModel.changeTwoFactorPassword(cur, nw, h) },
                                onUpdateHint = { cur, h -> viewModel.updateTwoFactorHint(cur, h) },
                                onRemovePassword = { cur, reset -> viewModel.removeTwoFactorPassword(cur, reset) }
                            )
                        }

                        SettingsSection.APPEARANCE -> AppearanceSettingsScreen(
                            strings = strings,
                            prefs = prefs,
                            onBack = onBack,
                            onThemeModeChange = { viewModel.setThemeMode(it) },
                            onAccentChange = { viewModel.setAccentPreset(it) },
                            onTextSizeChange = { viewModel.setChatTextSize(it) },
                            onWallpaperChange = { viewModel.setWallpaperPreset(it) },
                            onBubbleCornerChange = { viewModel.setBubbleCornerDp(it) },
                            onCompactModeChange = { viewModel.setCompactMode(it) },
                            onAnimationsChange = { viewModel.setAnimationsEnabled(it) },
                            onGlassHeaderChange = { viewModel.setGlassHeaderEnabled(it) },
                            onAnimationSpeedChange = { viewModel.setAnimationSpeed(it) },
                            onMaterial3ExpressiveChange = { viewModel.setMaterial3Expressive(it) },
                            onCustomColorsEnabledChange = { viewModel.setCustomColorsEnabled(it) },
                            onCustomColorHexChange = { slot, hex -> viewModel.setCustomColorHex(slot, hex) },
                            onResetCustomColors = { viewModel.resetCustomColors() },
                            onChatDesignChange = { viewModel.setChatDesignStyle(it) },
                            onGlassInterfaceChange = { viewModel.setGlassInterfaceEnabled(it) },
                            onNavStyleChange = { viewModel.setNavigationBarStyle(it) },
                            onUltraOptimizationChange = { viewModel.setUltraOptimizationEnabled(it) }
                        )

                        SettingsSection.NOTIFICATIONS -> {
                            val bgRunning by viewModel.isBackgroundServiceRunning.collectAsStateWithLifecycle()
                            val notifChats by viewModel.chats.collectAsStateWithLifecycle()
                            NotificationsSettingsScreen(
                                strings = strings,
                                prefs = prefs,
                                mutedChats = notifChats.filter { it.isMuted },
                                onBack = onBack,
                                onFetchScopes = { viewModel.fetchNotificationScopes() },
                                onUpdateScope = { idx, muted, preview -> viewModel.updateNotificationScope(idx, muted, preview) },
                                onUpdateNotifToggle = { k, v -> viewModel.updateNotificationToggle(k, v) },
                                onUnmuteChat = { cid -> viewModel.toggleChatMute(cid, false) },
                                onResetNotifications = { viewModel.resetNotificationSettings() },
                                backgroundSyncEnabled = prefs.backgroundSyncEnabled,
                                onToggleBackgroundSync = { viewModel.setBackgroundSyncEnabled(it) },
                                showBackgroundNotification = prefs.showBackgroundNotification,
                                onToggleShowBackgroundNotification = { viewModel.setShowBackgroundNotification(it) },
                                isBackgroundServiceRunning = bgRunning
                            )
                        }

                        SettingsSection.PERMISSIONS -> {
                            PermissionsSettingsScreen(
                                onBack = onBack,
                                onNotify = { msg -> viewModel.showToast(msg) }
                            )
                        }

                        SettingsSection.PRIVACY -> {
                            val blockedList by viewModel.blockedUsers.collectAsStateWithLifecycle()
                            PrivacySettingsScreen(
                                strings = strings,
                                prefs = prefs,
                                onBack = onBack,
                                onFetchPrivacy = { viewModel.fetchPrivacySettings() },
                                onUpdatePrivacy = { idx, opt -> viewModel.updatePrivacySetting(idx, opt) },
                                onUpdatePrivacyToggle = { key, enabled -> viewModel.updatePrivacyToggle(key, enabled) },
                                onAutoLockMinutesChange = { mins -> viewModel.setAutoLockMinutes(mins) },
                                blockedCount = blockedList.size,
                                onOpenBlacklist = { navController.navigate("settings_sub/${SettingsSection.BLOCKED.name}") },
                                onFetchBlocked = { viewModel.fetchBlockedUsers() },
                                onUnblock = { uid -> viewModel.unblockUser(uid) }
                            )
                        }

                        SettingsSection.BLOCKED -> {
                            val blockedList by viewModel.blockedUsers.collectAsStateWithLifecycle()
                            var contactsForBlock by remember { mutableStateOf<List<com.example.data.UserProfileUi>>(emptyList()) }
                            LaunchedEffect(Unit) {
                                contactsForBlock = viewModel.fetchContacts()
                            }
                            BlockedUsersScreen(
                                strings = strings,
                                blockedUsers = blockedList,
                                contacts = contactsForBlock,
                                onBack = onBack,
                                onRefresh = { viewModel.refreshBlockedUsers() },
                                onBlockUser = { uid -> viewModel.blockUser(uid) },
                                onUnblockUser = { uid -> viewModel.unblockUser(uid) }
                            )
                        }

                        SettingsSection.STORAGE -> StorageCacheSettingsScreen(
                            strings = strings,
                            prefs = prefs,
                            onBack = onBack,
                            onMeasureCache = { viewModel.measureCacheStats() },
                            onClearCache = { onDone -> viewModel.clearAppCache(onDone) },
                            onClearCacheCategories = { cats, onDone -> viewModel.clearAppCacheCategories(cats, onDone) },
                            onToggleAutoClean = { viewModel.setCacheAutoClean(it) },
                            onSelectMaxCacheMb = { viewModel.setCacheMaxSizeMb(it) }
                        )

                        SettingsSection.LANGUAGE -> LanguageSettingsScreen(
                            strings = strings,
                            currentLanguage = prefs.language,
                            onBack = onBack,
                            onSelectLanguage = { viewModel.setLanguage(it) }
                        )

                        SettingsSection.BUSINESS -> {
                            val chatFolders by viewModel.chatFolders.collectAsStateWithLifecycle()
                            BusinessToolsScreen(
                                strings = strings,
                                folders = chatFolders,
                                quickReplies = prefs.quickReplies,
                                onBack = onBack,
                                onSaveQuickReplies = { viewModel.saveQuickReplies(it) },
                                onCreateFolder = { t, grp, ch, cnt, bots -> viewModel.createChatFolder(t, grp, ch, cnt, bots) },
                                onOpenSavedMessages = {
                                    scope.launch {
                                        val cid = viewModel.openSavedMessages()
                                        if (cid != null) {
                                            navController.navigate("chat/$cid") { launchSingleTop = true }
                                        }
                                    }
                                }
                            )
                        }

                        SettingsSection.HELP -> HelpAboutScreen(
                            isAbout = false,
                            strings = strings,
                            onBack = onBack
                        )

                        SettingsSection.ABOUT -> HelpAboutScreen(
                            isAbout = true,
                            strings = strings,
                            onBack = onBack
                        )
                    }
                }

                composable(
                    route = ROUTE_CONTACTS,
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(navAnimMs, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(navExitMs, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(navExitMs, easing = FastOutSlowInEasing))
                    }
                ) {
                    val contactsList by viewModel.contacts.collectAsStateWithLifecycle()
                    FluxContactsTabScreen(
                        contacts = contactsList,
                        onEnsureContactsLoaded = { viewModel.ensureContactsLoaded() },
                        onSyncPhoneContacts = { phones -> viewModel.syncPhoneBookContacts(phones) },
                        onFindUserById = { q -> viewModel.findUserByIdQuery(q) },
                        onOpenUserChat = { uid ->
                            val cid = viewModel.openPrivateChat(uid)
                            if (cid != null) {
                                navController.navigate("chat/$cid") { launchSingleTop = true }
                            } else {
                                navController.navigate("user_profile/$uid") { launchSingleTop = true }
                            }
                        },
                        onOpenUserProfile = { uid ->
                            navController.navigate("user_profile/$uid") {
                                launchSingleTop = true
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(route = ROUTE_CALLS) {
                    val callHistory by viewModel.callHistory.collectAsStateWithLifecycle()
                    CallsHistoryScreen(
                        strings = strings,
                        callHistory = callHistory,
                        onBack = { navController.popBackStack() },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onClearHistory = { viewModel.clearCallHistory() },
                        onCreateCallLink = { title, isVideo ->
                            viewModel.createCallJoinLink(title = title, isVideo = isVideo)
                            showGroupCallSheet = true
                        },
                        onJoinCallByLink = { link ->
                            viewModel.joinCallByLink(link = link, isVideo = true)
                            showGroupCallSheet = true
                        },
                        onRefreshCalls = { viewModel.refreshCallHistory() }
                    )
                }

                composable(route = ROUTE_DISCOVERY) {
                    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
                    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
                    val globalSearchResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
                    DiscoveryAndQrScreen(
                        strings = strings,
                        currentUser = currentUser,
                        globalSearchQuery = searchQuery,
                        globalSearchResults = globalSearchResults,
                        onBack = { navController.popBackStack() },
                        onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                        onFindByPhone = { phone -> viewModel.findUserByPhone(phone) },
                        onOpenUserChat = { uid -> viewModel.openPrivateChat(uid) },
                        onOpenChat = { cid -> navController.navigate("chat/$cid") { launchSingleTop = true } },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onApproveQrLogin = { link -> viewModel.approveQrLogin(link) }
                    )
                }

                composable(
                    route = ROUTE_SHARED_MEDIA,
                    arguments = listOf(navArgument("chatId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val cid = backStackEntry.arguments?.getLong("chatId") ?: 0L
                    val chats by viewModel.chats.collectAsStateWithLifecycle()
                    val activeMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
                    val chat = remember(chats, cid) {
                        chats.firstOrNull { it.id == cid } ?: viewModel.getChatById(cid)
                    }
                    val msgs = activeMessages[cid].orEmpty()
                    SharedMediaScreen(
                        chatId = cid,
                        chatTitle = chat?.title.orEmpty(),
                        messages = msgs,
                        strings = strings,
                        onBack = { navController.popBackStack() },
                        onFetchChatMedia = { id, type -> viewModel.fetchChatMedia(id, type) },
                        onSetAutoDeleteTime = { id, sec -> viewModel.setChatAutoDeleteTime(id, sec) },
                        onClearChatHistory = { id, forAll -> viewModel.clearChatHistory(id, forAll) }
                    )
                }
            }

            FluxCallOverlaysHost(
                viewModel = viewModel,
                strings = strings,
                showGroupCallSheet = showGroupCallSheet,
                onDismissGroupCallSheet = { showGroupCallSheet = false }
            )

            globalMiniAppState?.let { target ->
                val cs = androidx.compose.material3.MaterialTheme.colorScheme
                val isDarkScheme = (cs.background.red + cs.background.green + cs.background.blue) < 1.5f
                fun colorToHex(c: androidx.compose.ui.graphics.Color): String {
                    val r = (c.red * 255f).toInt().coerceIn(0, 255)
                    val g = (c.green * 255f).toInt().coerceIn(0, 255)
                    val b = (c.blue * 255f).toInt().coerceIn(0, 255)
                    return "#%02X%02X%02X".format(r, g, b)
                }
                MiniAppWebViewDialog(
                    title = target.title,
                    url = target.url,
                    strings = strings,
                    bridgeConfigJson = viewModel.buildMiniAppBridgeConfig(
                        botUserId = target.botUserId,
                        chatId = target.chatId,
                        url = target.url,
                        isDark = isDarkScheme,
                        primaryHex = colorToHex(cs.primary),
                        bgHex = colorToHex(cs.background),
                        secondaryBgHex = colorToHex(cs.surfaceVariant),
                        textHex = colorToHex(cs.onBackground)
                    ),
                    onOpenInAppLink = openLinkInFlux,
                    onDismiss = { globalMiniAppState = null }
                )
            }

            storyFullErrorText?.let { fullError ->
                val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { storyFullErrorText = null },
                    title = {
                        androidx.compose.material3.Text(
                            text = "Ошибка публикации истории",
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    text = {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 380.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                androidx.compose.material3.Text(
                                    text = fullError,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                clipboardManager.setText(
                                    androidx.compose.ui.text.AnnotatedString(fullError)
                                )
                                inAppNotifier.show("Текст ошибки скопирован")
                            }
                        ) {
                            androidx.compose.material3.Text("Скопировать")
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(
                            onClick = { storyFullErrorText = null }
                        ) {
                            androidx.compose.material3.Text("Закрыть")
                        }
                    }
                )
            }

            if (isCurrentUserBanned) {
                val supportCid = bannedSupportChatId
                if (supportCid != null) {
                    BackHandler(enabled = true) {
                        bannedSupportChatId = null
                    }
                    val allChatsNow by viewModel.chats.collectAsStateWithLifecycle()
                    val activeMessagesNow by viewModel.activeChatMessages.collectAsStateWithLifecycle()
                    val supportChat = remember(allChatsNow, supportCid) {
                        allChatsNow.firstOrNull { it.id == supportCid } ?: viewModel.getChatById(supportCid)
                    }
                    ChatDetailScreen(
                        chatId = supportCid,
                        chat = supportChat,
                        allChats = allChatsNow,
                        messages = activeMessagesNow[supportCid].orEmpty(),
                        quickReplies = emptyList(),
                        textSizeSp = prefs.chatTextSizeSp,
                        strings = strings,
                        onBack = { bannedSupportChatId = null },
                        onWatchChat = { viewModel.watchChat(it) },
                        onCloseChatWatch = { viewModel.closeChatWatch(it) },
                        onLoadOlder = { cid, oldest -> viewModel.loadOlderMessages(cid, oldest) },
                        onMarkVisible = { cid, ids -> viewModel.markMessagesVisible(cid, ids) },
                        onTyping = { viewModel.sendTyping(it) },
                        onTypingAction = { cid, action -> viewModel.sendTyping(cid, action) },
                        onSendText = { cid, txt, reply -> viewModel.sendTextMessage(cid, txt, reply) },
                        onSendPhotoUri = { cid, uri -> viewModel.sendPhotoUri(cid, uri) },
                        onSendDocumentUri = { cid, uri -> viewModel.sendDocumentUri(cid, uri) },
                        onSendVoiceFile = { cid, path, dur -> viewModel.sendVoiceFile(cid, path, dur) },
                        onSendSticker = { cid, path, w, h, emoji, sid, rUrl -> viewModel.sendSticker(cid, path, w, h, emoji, sid, rUrl) },
                        onSendPoll = { cid, q, opts, anon, multi -> viewModel.sendPoll(cid, q, opts, anon, multi) },
                        onVotePoll = { cid, mid, ids -> viewModel.votePoll(cid, mid, ids) },
                        onFetchStickerSets = { viewModel.fetchInstalledStickerSets() },
                        onFetchContacts = { emptyList() },
                        onEditMessage = { cid, mid, txt -> viewModel.editMessage(cid, mid, txt) },
                        onDeleteMessage = { cid, mid, forAll -> viewModel.deleteMessage(cid, mid, forAll) },
                        onForwardMessage = { _, _, _ -> },
                        onPinMessage = { _, _ -> },
                        onToggleReaction = { cid, mid, emoji, chosen -> viewModel.toggleReaction(cid, mid, emoji, chosen) },
                        onRequestFileDownload = { fid -> viewModel.requestFileDownload(fid) },
                        onToggleMute = { _, _ -> },
                        onOpenProfile = {},
                        onStartCall = { _, _ -> },
                        onSearchMessages = { _, _ -> emptyList() },
                        isSupportOnlyBannedMode = true,
                        onRetryFailedMessage = { cid, mid -> viewModel.retryFailedMessage(cid, mid) },
                        onCancelFailedMessage = { cid, mid -> viewModel.cancelFailedMessage(cid, mid) }
                    )
                } else {
                    FluxBannedScreen(
                        onOpenSupportChat = {
                            val cid = viewModel.openSupportChat()
                            if (cid != null) {
                                bannedSupportChatId = cid
                                true
                            } else {
                                false
                            }
                        },
                        onCheckStatus = {
                            checkingBanStatus = true
                            viewModel.refreshBanAndBadgesStatus()
                            checkingBanStatus = false
                            currentUserIdStr != null &&
                                FluxBadgesService.snapshot.value.users[currentUserIdStr]?.banned == true
                        },
                        onShowToast = { msg ->
                            inAppNotifier.show(msg)
                        }
                    )
                }
            } else if (authState is AuthUiState.Ready && !prefs.postLoginSetupCompleted) {
                PostLoginSetupWizardScreen(
                    currentDesign = prefs.chatDesignStyle,
                    currentNavStyle = prefs.navigationBarStyle,
                    backgroundSyncEnabled = prefs.backgroundSyncEnabled,
                    onSelectDesign = { viewModel.setChatDesignStyle(it) },
                    onSelectNavStyle = { viewModel.setNavigationBarStyle(it) },
                    onToggleBackgroundSync = { enabled ->
                        viewModel.setBackgroundSyncEnabled(enabled)
                        viewModel.setShowBackgroundNotification(enabled)
                    },
                    onComplete = { viewModel.completePostLoginSetup() }
                )
            }

            if (authState is AuthUiState.Ready && pendingSharedPayload != null && !isCurrentUserBanned && !isLocked) {
                val allChatsForShare by viewModel.chats.collectAsStateWithLifecycle()
                com.example.ui.screens.FluxShareTargetSheet(
                    payload = pendingSharedPayload,
                    chats = allChatsForShare,
                    onDismiss = onConsumedSharedPayload,
                    onShareToChat = { targetChatId, caption ->
                        viewModel.shareIncomingPayloadToChat(targetChatId, pendingSharedPayload, caption)
                        onConsumedSharedPayload()
                        navController.navigate("chat/$targetChatId") {
                            launchSingleTop = true
                        }
                    }
                )
            }

            if (showOnlineTerms && !isCurrentUserBanned && !isLocked) {
                val termsSettings = badgesSnapshot.settings
                com.example.ui.screens.FluxOnlineTermsOverlay(
                    title = termsSettings.termsTitle,
                    bodyText = termsSettings.termsText,
                    onAccept = { viewModel.acceptOnlineTerms(termsSettings.termsVersion) },
                    onDecline = { viewModel.declineOnlineTerms(termsSettings.termsVersion) }
                )
            }

            if (isLocked) {
                FluxPasscodeLockScreen(
                    strings = strings,
                    biometricEnabled = prefs.biometricUnlockEnabled,
                    onUnlockPinAttempt = { viewModel.unlockWithPin(it) },
                    onBiometricSuccess = { viewModel.unlockWithBiometrics() }
                )
            }

            FluxInAppNotificationBanner(
                notifier = inAppNotifier,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(200f)
            )
        }
    }
    }
}

@Composable
private fun FluxCallOverlaysHost(
    viewModel: FluxViewModel,
    strings: com.example.localization.FluxStrings,
    showGroupCallSheet: Boolean,
    onDismissGroupCallSheet: () -> Unit
) {
    val activeGroupCall by viewModel.activeGroupCall.collectAsStateWithLifecycle()
    if (showGroupCallSheet) {
        val gc = activeGroupCall
        if (gc != null) {
            GroupCallBottomSheet(
                groupCall = gc,
                strings = strings,
                onDismiss = onDismissGroupCallSheet,
                onToggleMyMute = { muted -> viewModel.toggleGroupCallMyMute(gc.callId, muted) },
                onToggleCamera = { enabled -> viewModel.toggleGroupCallCamera(enabled) },
                onToggleScreenShare = { enabled -> viewModel.toggleGroupCallScreenShare(enabled) },
                onToggleNoiseSuppression = { enabled -> viewModel.toggleGroupCallNoiseSuppression(enabled) },
                onRefreshMembers = { viewModel.refreshGroupCallMembers() },
                onLeave = {
                    viewModel.leaveGroupCall(gc.callId)
                    onDismissGroupCallSheet()
                },
                onEndCall = {
                    viewModel.endGroupCall(gc.callId)
                    onDismissGroupCallSheet()
                }
            )
        }
    }

    val context = LocalContext.current
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    var hadCallSession by remember { mutableStateOf(false) }
    var showLockScreenCallPermDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeCall?.callId, activeCall?.phase) {
        val call = activeCall
        val mainAct = context as? MainActivity
        if (call != null && call.phase != com.example.data.CallUiPhase.ENDED) {
            hadCallSession = true
            mainAct?.applyCallLockScreenFlags(true)
            if (call.phase != com.example.data.CallUiPhase.INCOMING_RINGING) {
                FluxNotificationHelper.cancelIncomingCallNotification(context)
            }
        } else {
            mainAct?.applyCallLockScreenFlags(false)
            FluxNotificationHelper.cancelIncomingCallNotification(context)
            if (hadCallSession && !FluxNotificationHelper.canUseFullScreenCallIntent(context)) {
                hadCallSession = false
                showLockScreenCallPermDialog = true
            }
        }
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("flux_call_perms", android.content.Context.MODE_PRIVATE)
        if (!prefs.getBoolean("asked_full_screen_call_v1", false) &&
            !FluxNotificationHelper.canUseFullScreenCallIntent(context)
        ) {
            prefs.edit().putBoolean("asked_full_screen_call_v1", true).apply()
            showLockScreenCallPermDialog = true
        }
    }

    if (showLockScreenCallPermDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showLockScreenCallPermDialog = false },
            title = { androidx.compose.material3.Text("Звонки на экране блокировки") },
            text = {
                androidx.compose.material3.Text(
                    "Разрешите Flux показывать входящие звонки поверх заблокированного экрана, чтобы вы сразу видели звонок и могли ответить."
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        showLockScreenCallPermDialog = false
                        runCatching {
                            context.startActivity(FluxNotificationHelper.createFullScreenIntentSettingsIntent(context))
                        }
                    }
                ) {
                    androidx.compose.material3.Text("Разрешить")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { showLockScreenCallPermDialog = false }
                ) {
                    androidx.compose.material3.Text("Позже")
                }
            }
        )
    }

    activeCall?.let { call ->
        val callMediaConnected by viewModel.callMediaConnected.collectAsStateWithLifecycle()
        val callHasRemoteVideo by viewModel.callHasRemoteVideo.collectAsStateWithLifecycle()
        val callIsScreenSharing by viewModel.callIsScreenSharing.collectAsStateWithLifecycle()
        val callIsFrontCamera by viewModel.callIsFrontCamera.collectAsStateWithLifecycle()
        val callTransportStatus by viewModel.callTransportStatus.collectAsStateWithLifecycle()
        CallOverlay(
            call = call,
            strings = strings,
            isMediaConnected = callMediaConnected,
            hasRemoteVideo = callHasRemoteVideo,
            isScreenSharing = callIsScreenSharing,
            isFrontCamera = callIsFrontCamera,
            transportStatus = callTransportStatus,
            eglContext = viewModel.getCallEglContext(),
            onAttachVideoSinks = { local, remote -> viewModel.attachCallVideoSinks(local, remote) },
            onToggleMicMuted = { muted -> viewModel.setCallMicMuted(muted) },
            onToggleVideo = { enabled -> viewModel.toggleCallVideo(enabled) },
            onSwitchCamera = { viewModel.switchCallCamera() },
            onStartScreenShare = { data -> viewModel.startCallScreenShare(data) },
            onStopScreenShare = { viewModel.stopCallScreenShare() },
            onPermissionsGranted = { viewModel.onCallPermissionsGranted() },
            onAccept = { callId -> viewModel.acceptCall(callId) },
            onHangup = { callId, dur, isVid -> viewModel.discardCall(callId, dur, isVid) },
            onRateCall = { callId, stars, comment -> viewModel.sendCallRating(callId, stars, comment) },
            onDismissEnded = { viewModel.dismissEndedCall() }
        )
    }
}

private data class MiniAppLaunchTarget(
    val title: String,
    val url: String,
    val botUserId: Long = 0L,
    val chatId: Long = 0L
)

