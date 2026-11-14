package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.AuthUiState
import com.example.localization.stringsFor
import com.example.notifications.FluxNotificationHelper
import com.example.ui.FluxViewModel
import com.example.ui.screens.AccountsSettingsScreen
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.BusinessToolsScreen
import com.example.ui.screens.CallOverlay
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.CodeAuthScreen
import com.example.ui.screens.GiftsSettingsScreen
import com.example.ui.screens.GroupCallBottomSheet
import com.example.ui.screens.HelpAboutScreen
import com.example.ui.screens.LanguageSettingsScreen
import com.example.ui.screens.MissingCredentialsScreen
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
import com.example.ui.screens.VpnSettingsScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.FluxTheme
import kotlinx.coroutines.launch

const val ROUTE_LOADING = "loading"
const val ROUTE_WELCOME = "welcome"
const val ROUTE_MISSING_SECRETS = "missing_secrets"
const val ROUTE_PHONE = "phone"
const val ROUTE_CODE = "code"
const val ROUTE_QR_AUTH = "qr_auth"
const val ROUTE_PASSWORD = "password"
const val ROUTE_REGISTER = "register"
const val ROUTE_CHATS = "chats"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_CHAT_DETAIL = "chat/{chatId}"
const val ROUTE_PROFILE = "profile/{chatId}"
const val ROUTE_SETTINGS_SUB = "settings_sub/{section}"

class MainActivity : ComponentActivity() {
    private var openChatIdState = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)
        setContent {
            val pendingOpenChatId by openChatIdState
            FluxRootApp(
                pendingOpenChatId = pendingOpenChatId,
                onConsumedOpenChatId = { openChatIdState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val cid = intent?.getLongExtra(FluxNotificationHelper.EXTRA_OPEN_CHAT_ID, 0L) ?: 0L
        if (cid != 0L) {
            openChatIdState.value = cid
            intent?.removeExtra(FluxNotificationHelper.EXTRA_OPEN_CHAT_ID)
        }
    }
}

@Composable
fun FluxRootApp(
    viewModel: FluxViewModel = viewModel(),
    pendingOpenChatId: Long? = null,
    onConsumedOpenChatId: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val storyStatuses by viewModel.storyStatuses.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val chatFolders by viewModel.chatFolders.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val globalSearchResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
    val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val isLocked by viewModel.isPasscodeLocked.collectAsStateWithLifecycle()
    val vpnState by viewModel.vpnState.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val activeGroupCall by viewModel.activeGroupCall.collectAsStateWithLifecycle()
    val callMediaConnected by viewModel.callMediaConnected.collectAsStateWithLifecycle()
    val callHasRemoteVideo by viewModel.callHasRemoteVideo.collectAsStateWithLifecycle()
    val callTransportStatus by viewModel.callTransportStatus.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val playingAudio by viewModel.playingAudio.collectAsStateWithLifecycle()

    var showGroupCallSheet by remember { mutableStateOf(false) }

    val strings = stringsFor(prefs.language)
    val navController = rememberNavController()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onVpnPermissionGranted()
        } else {
            viewModel.onVpnPermissionDenied()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.vpnPermissionRequest.collect { intent ->
            vpnPermissionLauncher.launch(intent)
        }
    }

    // Request POST_NOTIFICATIONS on Android 13+ when signed in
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

    // Drive top-level routing reactively from TDLib auth state + onboarding preference
    LaunchedEffect(authState, prefs.acceptedTerms) {
        val target = when {
            authState is AuthUiState.MissingApiCredentials -> ROUTE_MISSING_SECRETS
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
            currentRoute == ROUTE_SETTINGS ||
            currentRoute == ROUTE_CHAT_DETAIL ||
            currentRoute == ROUTE_PROFILE ||
            currentRoute == ROUTE_SETTINGS_SUB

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

    FluxTheme(
        themeMode = prefs.themeMode,
        accentPreset = prefs.accentPreset
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_LOADING,
                enterTransition = { fadeIn(animationSpec = tween(220)) },
                exitTransition = { fadeOut(animationSpec = tween(180)) }
            ) {
                composable(ROUTE_LOADING) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                composable(ROUTE_MISSING_SECRETS) {
                    MissingCredentialsScreen(strings = strings)
                }

                composable(ROUTE_WELCOME) {
                    WelcomeScreen(
                        strings = strings,
                        onAcceptAndContinue = { viewModel.acceptTerms() }
                    )
                }

                composable(ROUTE_PHONE) {
                    PhoneAuthScreen(
                        strings = strings,
                        language = prefs.language,
                        connectionState = connectionState,
                        vpnState = vpnState,
                        busy = authBusy,
                        error = authError,
                        onSubmitPhone = { viewModel.submitPhoneNumber(it) },
                        onRequestQrLogin = { viewModel.requestQrLogin() },
                        onToggleVpn = {
                            if (vpnState.enabled) viewModel.disconnectVpn()
                            else viewModel.connectBestVpn()
                        },
                        onClearError = { viewModel.clearAuthError() }
                    )
                }

                composable(ROUTE_CODE) {
                    val codeState = authState as? AuthUiState.WaitCode
                    if (codeState != null) {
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
                            onBackToPhone = { viewModel.resetToPhoneAuth() }
                        )
                    }
                }

                composable(ROUTE_PASSWORD) {
                    val pwdState = authState as? AuthUiState.WaitPassword
                    if (pwdState != null) {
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
                    RegistrationAuthScreen(
                        strings = strings,
                        busy = authBusy,
                        error = authError,
                        onRegister = { first, last -> viewModel.registerAccount(first, last) }
                    )
                }

                composable(route = ROUTE_CHATS) {
                    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
                    BackHandler(enabled = pagerState.currentPage == 1) {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                0,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        if (page == 0) {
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
                                vpnState = vpnState,
                                selectedTab = selectedTab,
                                searchQuery = searchQuery,
                                globalSearchResults = globalSearchResults,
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
                                onOpenChat = { chatId -> navController.navigate("chat/$chatId") },
                                onOpenSettings = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            1,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        )
                                    }
                                },
                                onToggleVpn = {
                                    if (vpnState.enabled) {
                                        navController.navigate("settings_sub/${SettingsSection.VPN.name}")
                                    } else {
                                        viewModel.connectBestVpn()
                                    }
                                },
                                onTogglePin = { id, pin -> viewModel.toggleChatPin(id, pin) },
                                onToggleMute = { id, mute -> viewModel.toggleChatMute(id, mute) },
                                onToggleArchive = { id, archive -> viewModel.toggleArchiveChat(id, archive) },
                                onMarkRead = { id -> viewModel.markChatRead(id) },
                                onLeaveOrDelete = { id -> viewModel.leaveOrDeleteChat(id) },
                                onLoadMoreChats = { viewModel.loadMoreChats() },
                                onFetchContacts = { viewModel.fetchContacts() },
                                onCreatePrivateChat = { uid -> viewModel.openPrivateChat(uid) },
                                onOpenSavedMessages = { viewModel.openSavedMessages() },
                                onCreateGroup = { title, ids -> viewModel.createGroup(title, ids) },
                                onCreateChannel = { title, desc -> viewModel.createChannel(title, desc) },
                                onLoadStory = { cid, sid -> viewModel.loadStory(cid, sid) }
                            )
                        } else {
                            SettingsScreen(
                                strings = strings,
                                currentUser = currentUser,
                                accounts = prefs.accounts,
                                activeAccountId = prefs.activeAccountId,
                                onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                                onBackToChats = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            0,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        )
                                    }
                                },
                                onOpenSection = { section ->
                                    navController.navigate("settings_sub/${section.name}")
                                }
                            )
                        }
                    }
                }

                composable(route = ROUTE_SETTINGS) {
                    SettingsScreen(
                        strings = strings,
                        currentUser = currentUser,
                        accounts = prefs.accounts,
                        activeAccountId = prefs.activeAccountId,
                        onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                        onBackToChats = { navController.popBackStack() },
                        onOpenSection = { section ->
                            navController.navigate("settings_sub/${section.name}")
                        }
                    )
                }

                composable(
                    route = ROUTE_CHAT_DETAIL,
                    arguments = listOf(navArgument("chatId") { type = NavType.LongType }),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(260)
                        ) + fadeIn(animationSpec = tween(220))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(240)
                        ) + fadeOut(animationSpec = tween(180))
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(240)
                        ) + fadeIn(animationSpec = tween(220))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(260)
                        ) + fadeOut(animationSpec = tween(180))
                    }
                ) { backStackEntry ->
                    val chatId = backStackEntry.arguments?.getLong("chatId") ?: 0L
                    val chat = chats.firstOrNull { it.id == chatId } ?: viewModel.getChatById(chatId)
                    val msgs = activeMessages[chatId].orEmpty()

                    ChatDetailScreen(
                        chatId = chatId,
                        chat = chat,
                        allChats = chats,
                        messages = msgs,
                        quickReplies = prefs.quickReplies,
                        textSizeSp = prefs.chatTextSizeSp,
                        strings = strings,
                        activeGroupCall = activeGroupCall,
                        playingAudio = playingAudio,
                        onBack = { navController.popBackStack() },
                        onWatchChat = { viewModel.watchChat(it) },
                        onCloseChatWatch = { viewModel.closeChatWatch(it) },
                        onLoadOlder = { cid, oldest -> viewModel.loadOlderMessages(cid, oldest) },
                        onMarkVisible = { cid, ids -> viewModel.markMessagesVisible(cid, ids) },
                        onTyping = { viewModel.sendTyping(it) },
                        onSendText = { cid, txt, reply -> viewModel.sendTextMessage(cid, txt, reply) },
                        onSendFormatted = { cid, txt, ents, rep, silent, sched, online, topicId, threadId ->
                            viewModel.sendFormattedMessage(cid, txt, ents, rep, silent, sched, online, topicId, threadId)
                        },
                        onSendPhotoUri = { cid, uri -> viewModel.sendPhotoUri(cid, uri) },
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
                        onStartOrJoinVoiceChat = { cid, t -> viewModel.startOrJoinVoiceChat(cid, t) },
                        onOpenGroupCallSheet = { showGroupCallSheet = true },
                        onToggleGroupCallMute = { id, mute -> viewModel.toggleGroupCallMyMute(id, mute) },
                        onLeaveGroupCall = { id -> viewModel.leaveGroupCall(id) },
                        onTriggerCallback = { cid, mid, data -> viewModel.triggerInlineCallback(cid, mid, data) },
                        onOpenMiniApp = { cid, bid, url -> viewModel.openMiniApp(cid, bid, url) },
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
                        onSendSticker = { cid, path, w, h, emoji -> viewModel.sendSticker(cid, path, w, h, emoji) },
                        onSendPoll = { cid, q, opts, anon, multi -> viewModel.sendPoll(cid, q, opts, anon, multi) },
                        onVotePoll = { cid, mid, ids -> viewModel.votePoll(cid, mid, ids) },
                        onFetchStickerSets = { viewModel.fetchInstalledStickerSets() },
                        onFetchAvailableGifts = { viewModel.fetchAvailableGifts() },
                        onFetchContacts = { viewModel.fetchContacts() },
                        onSendGift = { gid, uid, msg, priv -> viewModel.sendGift(gid, uid, msg, priv) },
                        onEditMessage = { cid, mid, txt -> viewModel.editMessage(cid, mid, txt) },
                        onDeleteMessage = { cid, mid, forAll -> viewModel.deleteMessage(cid, mid, forAll) },
                        onForwardMessage = { to, from, mid -> viewModel.forwardMessage(to, from, mid) },
                        onPinMessage = { cid, mid -> viewModel.pinMessage(cid, mid) },
                        onToggleReaction = { cid, mid, emoji, chosen -> viewModel.toggleReaction(cid, mid, emoji, chosen) },
                        onRequestFileDownload = { fid -> viewModel.requestFileDownload(fid) },
                        onToggleMute = { cid, mute -> viewModel.toggleChatMute(cid, mute) },
                        onOpenProfile = { cid -> navController.navigate("profile/$cid") },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onSearchMessages = { cid, q -> viewModel.searchChatMessages(cid, q) }
                    )
                }

                composable(
                    route = ROUTE_PROFILE,
                    arguments = listOf(navArgument("chatId") { type = NavType.LongType }),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(250)
                        ) + fadeIn(animationSpec = tween(200))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(230)
                        ) + fadeOut(animationSpec = tween(180))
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
                        onFetchUserGifts = { uid -> viewModel.fetchReceivedGifts(uid) },
                        onFetchAvailableGifts = { viewModel.fetchAvailableGifts() },
                        onSendGift = { gid, uid, msg, priv -> viewModel.sendGift(gid, uid, msg, priv) },
                        onStartCall = { uid, isVideo -> viewModel.startCall(uid, isVideo) },
                        onToggleMute = { cid, mute -> viewModel.toggleChatMute(cid, mute) },
                        onLeaveOrDelete = { cid -> viewModel.leaveOrDeleteChat(cid) },
                        onAddOrEditContact = { uid, f, l, ph -> viewModel.addOrEditContact(uid, f, l, ph) },
                        onSetBlocked = { uid, blocked -> viewModel.setUserBlocked(uid, blocked) },
                        onStartSecretChat = { uid -> viewModel.startSecretChat(uid) },
                        onStartOrJoinVoiceChat = { cid, t -> viewModel.startOrJoinVoiceChat(cid, t) },
                        onShowToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                    )
                }

                composable(
                    route = ROUTE_SETTINGS_SUB,
                    arguments = listOf(navArgument("section") { type = NavType.StringType }),
                    enterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Left,
                            animationSpec = tween(250)
                        ) + fadeIn(animationSpec = tween(200))
                    },
                    exitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(230)
                        ) + fadeOut(animationSpec = tween(180))
                    },
                    popEnterTransition = {
                        slideIntoContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(230)
                        ) + fadeIn(animationSpec = tween(200))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            AnimatedContentTransitionScope.SlideDirection.Right,
                            animationSpec = tween(250)
                        ) + fadeOut(animationSpec = tween(180))
                    }
                ) { backStackEntry ->
                    val name = backStackEntry.arguments?.getString("section") ?: SettingsSection.ABOUT.name
                    val section = SettingsSection.entries.firstOrNull { it.name == name } ?: SettingsSection.ABOUT
                    val onBack: () -> Unit = { navController.popBackStack() }

                    when (section) {
                        SettingsSection.PROFILE -> ProfileEditScreen(
                            strings = strings,
                            user = currentUser,
                            onBack = onBack,
                            onSaveProfile = { f, l, b, u -> viewModel.updateProfile(f, l, b, u) },
                            onSaveBirthdate = { d, m, y -> viewModel.setMyBirthdate(d, m, y) },
                            onUpdatePhotoUri = { uri -> viewModel.updateProfilePhotoUri(uri) },
                            onLogOut = { viewModel.logOut() }
                        )

                        SettingsSection.ACCOUNTS -> AccountsSettingsScreen(
                            strings = strings,
                            accounts = prefs.accounts,
                            activeAccountId = prefs.activeAccountId,
                            onBack = onBack,
                            onSwitchAccount = { accId -> viewModel.switchAccount(accId) },
                            onAddAccount = { viewModel.addNewAccount() },
                            onRemoveAccount = { accId -> viewModel.removeAccount(accId) }
                        )

                        SettingsSection.SECURITY -> SecuritySettingsScreen(
                            strings = strings,
                            prefs = prefs,
                            onBack = onBack,
                            onSetPasscode = { enabled, pin -> viewModel.setPasscode(enabled, pin) },
                            onFetchSessions = { viewModel.fetchSessions() },
                            onTerminateSession = { sid -> viewModel.terminateSession(sid) }
                        )

                        SettingsSection.APPEARANCE -> AppearanceSettingsScreen(
                            strings = strings,
                            prefs = prefs,
                            onBack = onBack,
                            onThemeModeChange = { viewModel.setThemeMode(it) },
                            onAccentChange = { viewModel.setAccentPreset(it) },
                            onTextSizeChange = { viewModel.setChatTextSize(it) }
                        )

                        SettingsSection.NOTIFICATIONS -> NotificationsSettingsScreen(
                            strings = strings,
                            onBack = onBack,
                            onFetchScopes = { viewModel.fetchNotificationScopes() },
                            onUpdateScope = { idx, muted, preview -> viewModel.updateNotificationScope(idx, muted, preview) }
                        )

                        SettingsSection.PRIVACY -> PrivacySettingsScreen(
                            strings = strings,
                            onBack = onBack,
                            onFetchPrivacy = { viewModel.fetchPrivacySettings() },
                            onUpdatePrivacy = { idx, opt -> viewModel.updatePrivacySetting(idx, opt) },
                            onFetchBlocked = { viewModel.fetchBlockedUsers() },
                            onUnblock = { uid -> viewModel.unblockUser(uid) }
                        )

                        SettingsSection.LANGUAGE -> LanguageSettingsScreen(
                            strings = strings,
                            currentLanguage = prefs.language,
                            onBack = onBack,
                            onSelectLanguage = { viewModel.setLanguage(it) }
                        )

                        SettingsSection.BUSINESS -> BusinessToolsScreen(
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
                                        navController.navigate("chat/$cid")
                                    }
                                }
                            }
                        )

                        SettingsSection.VPN -> VpnSettingsScreen(
                            strings = strings,
                            vpnState = vpnState,
                            onBack = onBack,
                            onConnectBest = { viewModel.connectBestVpn() },
                            onDisconnect = { viewModel.disconnectVpn() },
                            onRefreshServers = { viewModel.refreshVpnServers() },
                            onSelectServer = { id -> viewModel.connectBestVpn(serverId = id) },
                            onSetAutoBypass = { viewModel.setAutoVpnBypass(it) },
                            onSaveSubscriptionUrl = { url -> viewModel.updateVpnSubscriptionUrl(url) }
                        )

                        SettingsSection.GIFTS -> GiftsSettingsScreen(
                            strings = strings,
                            onBack = onBack,
                            onFetchStarBalance = { viewModel.fetchStarBalance() },
                            onFetchReceivedGifts = { viewModel.fetchReceivedGifts() },
                            onFetchAvailableGifts = { viewModel.fetchAvailableGifts() },
                            onFetchContacts = { viewModel.fetchContacts() },
                            onSendGift = { gid, uid, msg, priv -> viewModel.sendGift(gid, uid, msg, priv) },
                            onToggleGiftSaved = { id, saved -> viewModel.toggleGiftSaved(id, saved) },
                            onSellGift = { id -> viewModel.sellGift(id) }
                        )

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
            }

            if (showGroupCallSheet) {
                val gc = activeGroupCall
                if (gc != null) {
                    GroupCallBottomSheet(
                        groupCall = gc,
                        strings = strings,
                        onDismiss = { showGroupCallSheet = false },
                        onToggleMyMute = { muted -> viewModel.toggleGroupCallMyMute(gc.callId, muted) },
                        onLeave = {
                            viewModel.leaveGroupCall(gc.callId)
                            showGroupCallSheet = false
                        },
                        onEndCall = {
                            viewModel.endGroupCall(gc.callId)
                            showGroupCallSheet = false
                        }
                    )
                } else {
                    showGroupCallSheet = false
                }
            }

            activeCall?.let { call ->
                CallOverlay(
                    call = call,
                    strings = strings,
                    isMediaConnected = callMediaConnected,
                    hasRemoteVideo = callHasRemoteVideo,
                    transportStatus = callTransportStatus,
                    eglContext = viewModel.getCallEglContext(),
                    onAttachVideoSinks = { local, remote -> viewModel.attachCallVideoSinks(local, remote) },
                    onToggleMicMuted = { muted -> viewModel.setCallMicMuted(muted) },
                    onToggleVideo = { enabled -> viewModel.toggleCallVideo(enabled) },
                    onSwitchCamera = { viewModel.switchCallCamera() },
                    onAccept = { callId -> viewModel.acceptCall(callId) },
                    onHangup = { callId, dur, isVid -> viewModel.discardCall(callId, dur, isVid) },
                    onRateCall = { callId, stars, comment -> viewModel.sendCallRating(callId, stars, comment) },
                    onDismissEnded = { viewModel.dismissEndedCall() }
                )
            }

            if (isLocked) {
                PasscodeLockOverlay(
                    strings = strings,
                    onUnlockAttempt = { viewModel.unlockWithPin(it) }
                )
            }
        }
    }
}
