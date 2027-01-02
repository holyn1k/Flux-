package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.ui.theme.AnimationSpeedMode
import com.example.ui.theme.ChatDesignStyle
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.FluxWallpaperPreset
import com.example.ui.theme.NavigationBarStyle
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.fluxDataStore: DataStore<Preferences> by preferencesDataStore(name = "flux_prefs")

data class AccountSlotUi(
    val id: String,
    val dbDirName: String,
    val displayName: String,
    val phone: String
)

data class UserAppPreferences(
    val acceptedTerms: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: FluxAccentPreset = FluxAccentPreset.FLUX_PASTEL,
    val wallpaperPreset: FluxWallpaperPreset = FluxWallpaperPreset.PASTEL_BREEZE,
    val bubbleCornerDp: Float = 20f,
    val compactMode: Boolean = false,
    val animationsEnabled: Boolean = true,
    val animationSpeed: AnimationSpeedMode = AnimationSpeedMode.SLOW_SMOOTH,
    val glassHeaderEnabled: Boolean = true,
    val chatDesignStyle: ChatDesignStyle = ChatDesignStyle.NEW,
    val navigationBarStyle: NavigationBarStyle = NavigationBarStyle.BOTTOM_BAR,
    val glassInterfaceEnabled: Boolean = false,
    val postLoginSetupCompleted: Boolean = false,
    val backgroundSyncEnabled: Boolean = true,
    val showBackgroundNotification: Boolean = true,
    val vpnBypassEnabled: Boolean = true,
    val material3Expressive: Boolean = false,
    val customColorsEnabled: Boolean = false,
    val customPrimaryHex: Long = 0xFF1A73E8,
    val customOutgoingBubbleHex: Long = 0xFFD9ECFF,
    val customIncomingBubbleHex: Long = 0xFFFFFFFF,
    val customWallpaperTopHex: Long = 0xFFF8FBFF,
    val customWallpaperBottomHex: Long = 0xFFEEF5FF,
    val chatTextSizeSp: Float = 15f,
    val language: AppLanguage = AppLanguage.RU,
    val passcodeEnabled: Boolean = false,
    val passcodePin: String = "",
    val biometricUnlockEnabled: Boolean = false,
    val autoLockMinutes: Int = 0,
    val quickReplies: List<String> = emptyList(),
    val activeAccountId: String = "default",
    val accounts: List<AccountSlotUi> = listOf(AccountSlotUi("default", "max_default", "Основной аккаунт", "")),
    val notificationsMasterEnabled: Boolean = true,
    val notifPrivateMuted: Boolean = false,
    val notifPrivatePreview: Boolean = true,
    val notifPrivateSound: Boolean = true,
    val notifPrivateVibrate: Boolean = true,
    val notifGroupMuted: Boolean = false,
    val notifGroupPreview: Boolean = true,
    val notifGroupSound: Boolean = true,
    val notifGroupVibrate: Boolean = true,
    val notifChannelMuted: Boolean = false,
    val notifChannelPreview: Boolean = true,
    val notifChannelSound: Boolean = false,
    val notifChannelVibrate: Boolean = false,
    val notifCallsEnabled: Boolean = true,
    val notifCallsVibrate: Boolean = true,
    val notifMentionsReplies: Boolean = true,
    val notifReactions: Boolean = true,
    val notifInAppSound: Boolean = true,
    val notifInAppVibrate: Boolean = true,
    val notifBadgeCount: Boolean = true,
    val privacyLastSeen: Int = 0,
    val privacyPhone: Int = 1,
    val privacyPhoto: Int = 0,
    val privacyCalls: Int = 0,
    val privacyGroups: Int = 1,
    val privacyForwards: Int = 0,
    val privacyFindByPhone: Boolean = true,
    val privacyHideTyping: Boolean = false,
    val privacyGhostRead: Boolean = false,
    val privacyAntiStoryView: Boolean = false,
    val privacyKeepDeletedMessages: Boolean = false,
    val privacyKeepEditHistory: Boolean = false,
    val privacyBlockScreenshots: Boolean = false,
    val privacyLockScreenHidePreview: Boolean = true,
    val privacyTrackOnline: Boolean = false,
    val storyArchiveEnabled: Boolean = false,
    val cacheAutoCleanEnabled: Boolean = true,
    val cacheMaxSizeMb: Int = 100,
    val ultraOptimizationEnabled: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ACCEPTED_TERMS = booleanPreferencesKey("accepted_terms")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val WALLPAPER_PRESET = stringPreferencesKey("wallpaper_preset")
        val BUBBLE_CORNER_DP = floatPreferencesKey("bubble_corner_dp")
        val COMPACT_MODE = booleanPreferencesKey("compact_mode")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        val GLASS_HEADER_ENABLED = booleanPreferencesKey("glass_header_enabled")
        val CHAT_DESIGN_STYLE = stringPreferencesKey("chat_design_style")
        val NAV_BAR_STYLE = stringPreferencesKey("nav_bar_style")
        val GLASS_INTERFACE_ENABLED = booleanPreferencesKey("glass_interface_enabled")
        val POST_LOGIN_SETUP_DONE = booleanPreferencesKey("post_login_setup_done")
        val BACKGROUND_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val SHOW_BG_NOTIFICATION = booleanPreferencesKey("show_bg_notification")
        val VPN_BYPASS_ENABLED = booleanPreferencesKey("vpn_bypass_enabled")
        val MATERIAL3_EXPRESSIVE = booleanPreferencesKey("material3_expressive")
        val CUSTOM_COLORS_ENABLED = booleanPreferencesKey("custom_colors_enabled")
        val CUSTOM_PRIMARY_HEX = longPreferencesKey("custom_primary_hex")
        val CUSTOM_OUTGOING_HEX = longPreferencesKey("custom_outgoing_hex")
        val CUSTOM_INCOMING_HEX = longPreferencesKey("custom_incoming_hex")
        val CUSTOM_WALLPAPER_TOP_HEX = longPreferencesKey("custom_wallpaper_top_hex")
        val CUSTOM_WALLPAPER_BOTTOM_HEX = longPreferencesKey("custom_wallpaper_bottom_hex")
        val CHAT_TEXT_SIZE = floatPreferencesKey("chat_text_size")
        val LANGUAGE = stringPreferencesKey("language")
        val PASSCODE_ENABLED = booleanPreferencesKey("passcode_enabled")
        val PASSCODE_PIN = stringPreferencesKey("passcode_pin")
        val BIOMETRIC_UNLOCK_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
        val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies")
        val ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_account_id")
        val ACCOUNTS_DATA = stringPreferencesKey("accounts_data")
        val NOTIF_MASTER_ENABLED = booleanPreferencesKey("notif_master_enabled")
        val NOTIF_PRIV_MUTED = booleanPreferencesKey("notif_priv_muted")
        val NOTIF_PRIV_PREVIEW = booleanPreferencesKey("notif_priv_preview")
        val NOTIF_PRIV_SOUND = booleanPreferencesKey("notif_priv_sound")
        val NOTIF_PRIV_VIBRATE = booleanPreferencesKey("notif_priv_vibrate")
        val NOTIF_GRP_MUTED = booleanPreferencesKey("notif_grp_muted")
        val NOTIF_GRP_PREVIEW = booleanPreferencesKey("notif_grp_preview")
        val NOTIF_GRP_SOUND = booleanPreferencesKey("notif_grp_sound")
        val NOTIF_GRP_VIBRATE = booleanPreferencesKey("notif_grp_vibrate")
        val NOTIF_CH_MUTED = booleanPreferencesKey("notif_ch_muted")
        val NOTIF_CH_PREVIEW = booleanPreferencesKey("notif_ch_preview")
        val NOTIF_CH_SOUND = booleanPreferencesKey("notif_ch_sound")
        val NOTIF_CH_VIBRATE = booleanPreferencesKey("notif_ch_vibrate")
        val NOTIF_CALLS_ENABLED = booleanPreferencesKey("notif_calls_enabled")
        val NOTIF_CALLS_VIBRATE = booleanPreferencesKey("notif_calls_vibrate")
        val NOTIF_MENTIONS_REPLIES = booleanPreferencesKey("notif_mentions_replies")
        val NOTIF_REACTIONS = booleanPreferencesKey("notif_reactions")
        val NOTIF_IN_APP_SOUND = booleanPreferencesKey("notif_in_app_sound")
        val NOTIF_IN_APP_VIBRATE = booleanPreferencesKey("notif_in_app_vibrate")
        val NOTIF_BADGE_COUNT = booleanPreferencesKey("notif_badge_count")
        val PRIVACY_LAST_SEEN = intPreferencesKey("privacy_last_seen")
        val PRIVACY_PHONE = intPreferencesKey("privacy_phone")
        val PRIVACY_PHOTO = intPreferencesKey("privacy_photo")
        val PRIVACY_CALLS = intPreferencesKey("privacy_calls")
        val PRIVACY_GROUPS = intPreferencesKey("privacy_groups")
        val PRIVACY_FORWARDS = intPreferencesKey("privacy_forwards")
        val PRIVACY_FIND_BY_PHONE = booleanPreferencesKey("privacy_find_by_phone")
        val PRIVACY_HIDE_TYPING = booleanPreferencesKey("privacy_hide_typing")
        val PRIVACY_GHOST_READ = booleanPreferencesKey("privacy_ghost_read")
        val PRIVACY_ANTI_STORY_VIEW = booleanPreferencesKey("privacy_anti_story_view")
        val PRIVACY_KEEP_DELETED = booleanPreferencesKey("privacy_keep_deleted")
        val PRIVACY_KEEP_EDIT_HISTORY = booleanPreferencesKey("privacy_keep_edit_history")
        val PRIVACY_BLOCK_SCREENSHOTS = booleanPreferencesKey("privacy_block_screenshots")
        val PRIVACY_LOCK_HIDE_PREVIEW = booleanPreferencesKey("privacy_lock_hide_preview")
        val PRIVACY_TRACK_ONLINE = booleanPreferencesKey("privacy_track_online")
        val STORY_ARCHIVE_ENABLED = booleanPreferencesKey("story_archive_enabled")
        val CACHE_AUTO_CLEAN = booleanPreferencesKey("cache_auto_clean")
        val CACHE_MAX_SIZE_MB = intPreferencesKey("cache_max_size_mb")
        val ULTRA_OPTIMIZATION = booleanPreferencesKey("ultra_optimization_enabled")
    }

    private fun parseAccounts(raw: String?): List<AccountSlotUi> {
        if (raw.isNullOrBlank()) {
            return listOf(AccountSlotUi("default", "max_default", "Аккаунт 1", ""))
        }
        val parsed = raw.split("\u001E").mapNotNull { entry ->
            val parts = entry.split("\u001F")
            if (parts.size >= 2) {
                AccountSlotUi(
                    id = parts[0],
                    dbDirName = parts[1].ifBlank { "max_default" },
                    displayName = parts.getOrElse(2) { "" },
                    phone = parts.getOrElse(3) { "" }
                )
            } else null
        }
        return parsed.ifEmpty { listOf(AccountSlotUi("default", "max_default", "Аккаунт 1", "")) }
    }

    private fun serializeAccounts(accounts: List<AccountSlotUi>): String =
        accounts.joinToString("\u001E") { acc ->
            listOf(
                acc.id.replace("\u001F", "").replace("\u001E", ""),
                acc.dbDirName.replace("\u001F", "").replace("\u001E", ""),
                acc.displayName.replace("\u001F", " ").replace("\u001E", " "),
                acc.phone.replace("\u001F", "").replace("\u001E", "")
            ).joinToString("\u001F")
        }

    val preferencesFlow: Flow<UserAppPreferences> = context.fluxDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM

        val accent = prefs[Keys.ACCENT_PRESET]?.let { id ->
            FluxAccentPreset.entries.firstOrNull { it.id == id }
        } ?: FluxAccentPreset.FLUX_PASTEL

        val wallpaper = prefs[Keys.WALLPAPER_PRESET]?.let { id ->
            FluxWallpaperPreset.entries.firstOrNull { it.id == id }
        } ?: FluxWallpaperPreset.PASTEL_BREEZE

        val lang = prefs[Keys.LANGUAGE]?.let { code ->
            AppLanguage.entries.firstOrNull { it.code == code }
        } ?: AppLanguage.RU

        val quickRepliesRaw = prefs[Keys.QUICK_REPLIES].orEmpty()
        val quickReplies = if (quickRepliesRaw.isBlank()) {
            emptyList()
        } else {
            quickRepliesRaw.split("\u001F").filter { it.isNotBlank() }
        }

        val accounts = parseAccounts(prefs[Keys.ACCOUNTS_DATA])
        val activeAcc = prefs[Keys.ACTIVE_ACCOUNT_ID]?.takeIf { id ->
            accounts.any { it.id == id }
        } ?: accounts.first().id

        val animSpeed = prefs[Keys.ANIMATION_SPEED]?.let { id ->
            AnimationSpeedMode.entries.firstOrNull { it.id == id }
        } ?: AnimationSpeedMode.SLOW_SMOOTH

        val chatDesign = when (prefs[Keys.CHAT_DESIGN_STYLE]) {
            ChatDesignStyle.OLD.id, "modern" -> ChatDesignStyle.OLD
            ChatDesignStyle.NEW.id, "glass", null -> ChatDesignStyle.NEW
            else -> ChatDesignStyle.NEW
        }

        val navStyle = prefs[Keys.NAV_BAR_STYLE]?.let { id ->
            NavigationBarStyle.entries.firstOrNull { it.id == id }
        } ?: NavigationBarStyle.BOTTOM_BAR

        UserAppPreferences(
            acceptedTerms = prefs[Keys.ACCEPTED_TERMS] ?: false,
            themeMode = theme,
            accentPreset = accent,
            wallpaperPreset = wallpaper,
            bubbleCornerDp = prefs[Keys.BUBBLE_CORNER_DP] ?: 20f,
            compactMode = prefs[Keys.COMPACT_MODE] ?: false,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            animationSpeed = animSpeed,
            glassHeaderEnabled = prefs[Keys.GLASS_HEADER_ENABLED] ?: true,
            chatDesignStyle = chatDesign,
            navigationBarStyle = navStyle,
            glassInterfaceEnabled = false,
            postLoginSetupCompleted = prefs[Keys.POST_LOGIN_SETUP_DONE] ?: false,
            backgroundSyncEnabled = prefs[Keys.BACKGROUND_SYNC_ENABLED] ?: true,
            showBackgroundNotification = prefs[Keys.SHOW_BG_NOTIFICATION] ?: true,
            vpnBypassEnabled = prefs[Keys.VPN_BYPASS_ENABLED] ?: true,
            material3Expressive = prefs[Keys.MATERIAL3_EXPRESSIVE] ?: false,
            customColorsEnabled = prefs[Keys.CUSTOM_COLORS_ENABLED] ?: false,
            customPrimaryHex = prefs[Keys.CUSTOM_PRIMARY_HEX] ?: 0xFF1A73E8,
            customOutgoingBubbleHex = prefs[Keys.CUSTOM_OUTGOING_HEX] ?: 0xFFD9ECFF,
            customIncomingBubbleHex = prefs[Keys.CUSTOM_INCOMING_HEX] ?: 0xFFFFFFFF,
            customWallpaperTopHex = prefs[Keys.CUSTOM_WALLPAPER_TOP_HEX] ?: 0xFFF8FBFF,
            customWallpaperBottomHex = prefs[Keys.CUSTOM_WALLPAPER_BOTTOM_HEX] ?: 0xFFEEF5FF,
            chatTextSizeSp = prefs[Keys.CHAT_TEXT_SIZE] ?: 15f,
            language = lang,
            passcodeEnabled = prefs[Keys.PASSCODE_ENABLED] ?: false,
            passcodePin = prefs[Keys.PASSCODE_PIN] ?: "",
            biometricUnlockEnabled = prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] ?: false,
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MINUTES] ?: 0,
            quickReplies = quickReplies,
            activeAccountId = activeAcc,
            accounts = accounts,
            notificationsMasterEnabled = prefs[Keys.NOTIF_MASTER_ENABLED] ?: true,
            notifPrivateMuted = prefs[Keys.NOTIF_PRIV_MUTED] ?: false,
            notifPrivatePreview = prefs[Keys.NOTIF_PRIV_PREVIEW] ?: true,
            notifPrivateSound = prefs[Keys.NOTIF_PRIV_SOUND] ?: true,
            notifPrivateVibrate = prefs[Keys.NOTIF_PRIV_VIBRATE] ?: true,
            notifGroupMuted = prefs[Keys.NOTIF_GRP_MUTED] ?: false,
            notifGroupPreview = prefs[Keys.NOTIF_GRP_PREVIEW] ?: true,
            notifGroupSound = prefs[Keys.NOTIF_GRP_SOUND] ?: true,
            notifGroupVibrate = prefs[Keys.NOTIF_GRP_VIBRATE] ?: true,
            notifChannelMuted = prefs[Keys.NOTIF_CH_MUTED] ?: false,
            notifChannelPreview = prefs[Keys.NOTIF_CH_PREVIEW] ?: true,
            notifChannelSound = prefs[Keys.NOTIF_CH_SOUND] ?: false,
            notifChannelVibrate = prefs[Keys.NOTIF_CH_VIBRATE] ?: false,
            notifCallsEnabled = prefs[Keys.NOTIF_CALLS_ENABLED] ?: true,
            notifCallsVibrate = prefs[Keys.NOTIF_CALLS_VIBRATE] ?: true,
            notifMentionsReplies = prefs[Keys.NOTIF_MENTIONS_REPLIES] ?: true,
            notifReactions = prefs[Keys.NOTIF_REACTIONS] ?: true,
            notifInAppSound = prefs[Keys.NOTIF_IN_APP_SOUND] ?: true,
            notifInAppVibrate = prefs[Keys.NOTIF_IN_APP_VIBRATE] ?: true,
            notifBadgeCount = prefs[Keys.NOTIF_BADGE_COUNT] ?: true,
            privacyLastSeen = prefs[Keys.PRIVACY_LAST_SEEN] ?: 0,
            privacyPhone = prefs[Keys.PRIVACY_PHONE] ?: 1,
            privacyPhoto = prefs[Keys.PRIVACY_PHOTO] ?: 0,
            privacyCalls = prefs[Keys.PRIVACY_CALLS] ?: 0,
            privacyGroups = prefs[Keys.PRIVACY_GROUPS] ?: 1,
            privacyForwards = prefs[Keys.PRIVACY_FORWARDS] ?: 0,
            privacyFindByPhone = prefs[Keys.PRIVACY_FIND_BY_PHONE] ?: true,
            privacyHideTyping = prefs[Keys.PRIVACY_HIDE_TYPING] ?: false,
            privacyGhostRead = prefs[Keys.PRIVACY_GHOST_READ] ?: false,
            privacyAntiStoryView = prefs[Keys.PRIVACY_ANTI_STORY_VIEW] ?: false,
            privacyKeepDeletedMessages = prefs[Keys.PRIVACY_KEEP_DELETED] ?: false,
            privacyKeepEditHistory = prefs[Keys.PRIVACY_KEEP_EDIT_HISTORY] ?: false,
            privacyBlockScreenshots = prefs[Keys.PRIVACY_BLOCK_SCREENSHOTS] ?: false,
            privacyLockScreenHidePreview = prefs[Keys.PRIVACY_LOCK_HIDE_PREVIEW] ?: true,
            privacyTrackOnline = prefs[Keys.PRIVACY_TRACK_ONLINE] ?: false,
            storyArchiveEnabled = prefs[Keys.STORY_ARCHIVE_ENABLED] ?: false,
            cacheAutoCleanEnabled = prefs[Keys.CACHE_AUTO_CLEAN] ?: true,
            cacheMaxSizeMb = prefs[Keys.CACHE_MAX_SIZE_MB] ?: 100,
            ultraOptimizationEnabled = prefs[Keys.ULTRA_OPTIMIZATION] ?: false
        )
    }

    suspend fun setAcceptedTerms(accepted: Boolean) {
        context.fluxDataStore.edit { it[Keys.ACCEPTED_TERMS] = accepted }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.fluxDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: FluxAccentPreset) {
        context.fluxDataStore.edit { it[Keys.ACCENT_PRESET] = preset.id }
    }

    suspend fun setWallpaperPreset(preset: FluxWallpaperPreset) {
        context.fluxDataStore.edit { it[Keys.WALLPAPER_PRESET] = preset.id }
    }

    suspend fun setBubbleCornerDp(cornerDp: Float) {
        context.fluxDataStore.edit { it[Keys.BUBBLE_CORNER_DP] = cornerDp.coerceIn(10f, 26f) }
    }

    suspend fun setCompactMode(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.COMPACT_MODE] = enabled }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.ANIMATIONS_ENABLED] = enabled }
    }

    suspend fun setAnimationSpeed(speed: AnimationSpeedMode) {
        context.fluxDataStore.edit {
            it[Keys.ANIMATION_SPEED] = speed.id
            it[Keys.ANIMATIONS_ENABLED] = (speed != AnimationSpeedMode.OFF)
        }
    }

    suspend fun setGlassHeaderEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.GLASS_HEADER_ENABLED] = enabled }
    }

    suspend fun setChatDesignStyle(style: ChatDesignStyle) {
        context.fluxDataStore.edit {
            it[Keys.CHAT_DESIGN_STYLE] = style.id
            it[Keys.GLASS_INTERFACE_ENABLED] = false
        }
    }

    suspend fun setGlassInterfaceEnabled(enabled: Boolean) {
        context.fluxDataStore.edit {
            it[Keys.GLASS_INTERFACE_ENABLED] = false
            it[Keys.CHAT_DESIGN_STYLE] = if (enabled) ChatDesignStyle.NEW.id else ChatDesignStyle.OLD.id
        }
    }

    suspend fun setNavigationBarStyle(style: NavigationBarStyle) {
        context.fluxDataStore.edit { it[Keys.NAV_BAR_STYLE] = style.id }
    }

    suspend fun setPostLoginSetupCompleted(completed: Boolean) {
        context.fluxDataStore.edit { it[Keys.POST_LOGIN_SETUP_DONE] = completed }
    }

    suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.BACKGROUND_SYNC_ENABLED] = enabled }
    }

    suspend fun setShowBackgroundNotification(show: Boolean) {
        context.fluxDataStore.edit { it[Keys.SHOW_BG_NOTIFICATION] = show }
    }

    suspend fun setVpnBypassEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.VPN_BYPASS_ENABLED] = enabled }
    }

    suspend fun setMaterial3Expressive(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.MATERIAL3_EXPRESSIVE] = enabled }
    }

    suspend fun setCustomColorsEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.CUSTOM_COLORS_ENABLED] = enabled }
    }

    suspend fun setCustomColorHex(slot: String, hex: Long) {
        context.fluxDataStore.edit {
            it[Keys.CUSTOM_COLORS_ENABLED] = true
            when (slot) {
                "primary" -> it[Keys.CUSTOM_PRIMARY_HEX] = hex
                "outgoing" -> it[Keys.CUSTOM_OUTGOING_HEX] = hex
                "incoming" -> it[Keys.CUSTOM_INCOMING_HEX] = hex
                "wallpaper_top" -> it[Keys.CUSTOM_WALLPAPER_TOP_HEX] = hex
                "wallpaper_bottom" -> it[Keys.CUSTOM_WALLPAPER_BOTTOM_HEX] = hex
            }
        }
    }

    suspend fun resetCustomColors() {
        context.fluxDataStore.edit {
            it[Keys.CUSTOM_COLORS_ENABLED] = false
            it[Keys.CUSTOM_PRIMARY_HEX] = 0xFF1A73E8
            it[Keys.CUSTOM_OUTGOING_HEX] = 0xFFD9ECFF
            it[Keys.CUSTOM_INCOMING_HEX] = 0xFFFFFFFF
            it[Keys.CUSTOM_WALLPAPER_TOP_HEX] = 0xFFF8FBFF
            it[Keys.CUSTOM_WALLPAPER_BOTTOM_HEX] = 0xFFEEF5FF
        }
    }

    suspend fun setNotificationScope(scopeIndex: Int, muted: Boolean, preview: Boolean) {
        context.fluxDataStore.edit {
            when (scopeIndex) {
                0 -> {
                    it[Keys.NOTIF_PRIV_MUTED] = muted
                    it[Keys.NOTIF_PRIV_PREVIEW] = preview
                }
                1 -> {
                    it[Keys.NOTIF_GRP_MUTED] = muted
                    it[Keys.NOTIF_GRP_PREVIEW] = preview
                }
                else -> {
                    it[Keys.NOTIF_CH_MUTED] = muted
                    it[Keys.NOTIF_CH_PREVIEW] = preview
                }
            }
        }
    }

    suspend fun setNotificationToggle(key: String, enabled: Boolean) {
        context.fluxDataStore.edit {
            when (key) {
                "master" -> it[Keys.NOTIF_MASTER_ENABLED] = enabled
                "priv_sound" -> it[Keys.NOTIF_PRIV_SOUND] = enabled
                "priv_vibrate" -> it[Keys.NOTIF_PRIV_VIBRATE] = enabled
                "grp_sound" -> it[Keys.NOTIF_GRP_SOUND] = enabled
                "grp_vibrate" -> it[Keys.NOTIF_GRP_VIBRATE] = enabled
                "ch_sound" -> it[Keys.NOTIF_CH_SOUND] = enabled
                "ch_vibrate" -> it[Keys.NOTIF_CH_VIBRATE] = enabled
                "calls_enabled" -> it[Keys.NOTIF_CALLS_ENABLED] = enabled
                "calls_vibrate" -> it[Keys.NOTIF_CALLS_VIBRATE] = enabled
                "mentions_replies" -> it[Keys.NOTIF_MENTIONS_REPLIES] = enabled
                "reactions" -> it[Keys.NOTIF_REACTIONS] = enabled
                "in_app_sound" -> it[Keys.NOTIF_IN_APP_SOUND] = enabled
                "in_app_vibrate" -> it[Keys.NOTIF_IN_APP_VIBRATE] = enabled
                "badge_count" -> it[Keys.NOTIF_BADGE_COUNT] = enabled
                "lock_hide_preview" -> it[Keys.PRIVACY_LOCK_HIDE_PREVIEW] = enabled
            }
        }
    }

    suspend fun resetNotificationSettings() {
        context.fluxDataStore.edit {
            it[Keys.NOTIF_MASTER_ENABLED] = true
            it[Keys.NOTIF_PRIV_MUTED] = false
            it[Keys.NOTIF_PRIV_PREVIEW] = true
            it[Keys.NOTIF_PRIV_SOUND] = true
            it[Keys.NOTIF_PRIV_VIBRATE] = true
            it[Keys.NOTIF_GRP_MUTED] = false
            it[Keys.NOTIF_GRP_PREVIEW] = true
            it[Keys.NOTIF_GRP_SOUND] = true
            it[Keys.NOTIF_GRP_VIBRATE] = true
            it[Keys.NOTIF_CH_MUTED] = false
            it[Keys.NOTIF_CH_PREVIEW] = true
            it[Keys.NOTIF_CH_SOUND] = false
            it[Keys.NOTIF_CH_VIBRATE] = false
            it[Keys.NOTIF_CALLS_ENABLED] = true
            it[Keys.NOTIF_CALLS_VIBRATE] = true
            it[Keys.NOTIF_MENTIONS_REPLIES] = true
            it[Keys.NOTIF_REACTIONS] = true
            it[Keys.NOTIF_IN_APP_SOUND] = true
            it[Keys.NOTIF_IN_APP_VIBRATE] = true
            it[Keys.NOTIF_BADGE_COUNT] = true
            it[Keys.PRIVACY_LOCK_HIDE_PREVIEW] = false
        }
    }

    suspend fun setPrivacySetting(index: Int, optionOrdinal: Int) {
        context.fluxDataStore.edit {
            when (index) {
                0 -> it[Keys.PRIVACY_LAST_SEEN] = optionOrdinal
                1 -> it[Keys.PRIVACY_PHONE] = optionOrdinal
                2 -> it[Keys.PRIVACY_PHOTO] = optionOrdinal
                3 -> it[Keys.PRIVACY_CALLS] = optionOrdinal
                4 -> it[Keys.PRIVACY_GROUPS] = optionOrdinal
                else -> it[Keys.PRIVACY_FORWARDS] = optionOrdinal
            }
        }
    }

    suspend fun setPrivacyToggle(key: String, enabled: Boolean) {
        context.fluxDataStore.edit {
            when (key) {
                "find_by_phone" -> it[Keys.PRIVACY_FIND_BY_PHONE] = enabled
                "hide_typing" -> it[Keys.PRIVACY_HIDE_TYPING] = enabled
                "ghost_read" -> it[Keys.PRIVACY_GHOST_READ] = enabled
                "anti_story_view" -> it[Keys.PRIVACY_ANTI_STORY_VIEW] = enabled
                "keep_deleted" -> it[Keys.PRIVACY_KEEP_DELETED] = enabled
                "keep_edit_history" -> it[Keys.PRIVACY_KEEP_EDIT_HISTORY] = enabled
                "block_screenshots" -> it[Keys.PRIVACY_BLOCK_SCREENSHOTS] = enabled
                "lock_hide_preview" -> it[Keys.PRIVACY_LOCK_HIDE_PREVIEW] = enabled
                "track_online" -> it[Keys.PRIVACY_TRACK_ONLINE] = enabled
                "story_archive" -> it[Keys.STORY_ARCHIVE_ENABLED] = enabled
            }
        }
    }

    suspend fun setCacheAutoClean(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.CACHE_AUTO_CLEAN] = enabled }
    }

    suspend fun setCacheMaxSizeMb(maxMb: Int) {
        context.fluxDataStore.edit { it[Keys.CACHE_MAX_SIZE_MB] = maxMb.coerceIn(30, 500) }
    }

    suspend fun setAutoLockMinutes(minutes: Int) {
        context.fluxDataStore.edit { it[Keys.AUTO_LOCK_MINUTES] = minutes.coerceIn(-1, 60) }
    }

    suspend fun setChatTextSize(sizeSp: Float) {
        context.fluxDataStore.edit { it[Keys.CHAT_TEXT_SIZE] = sizeSp.coerceIn(13f, 22f) }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.fluxDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setPasscode(enabled: Boolean, pin: String) {
        context.fluxDataStore.edit {
            it[Keys.PASSCODE_ENABLED] = enabled
            it[Keys.PASSCODE_PIN] = pin
            if (!enabled) {
                it[Keys.BIOMETRIC_UNLOCK_ENABLED] = false
            }
        }
    }

    suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.BIOMETRIC_UNLOCK_ENABLED] = enabled }
    }

    suspend fun syncServerPrivacy(
        lastSeenMode: Int,
        phoneMode: Int,
        callsMode: Int,
        groupsMode: Int,
        findByPhone: Boolean
    ) {
        context.fluxDataStore.edit {
            it[Keys.PRIVACY_LAST_SEEN] = lastSeenMode.coerceIn(0, 2)
            it[Keys.PRIVACY_PHONE] = phoneMode.coerceIn(0, 2)
            it[Keys.PRIVACY_CALLS] = callsMode.coerceIn(0, 2)
            it[Keys.PRIVACY_GROUPS] = groupsMode.coerceIn(0, 2)
            it[Keys.PRIVACY_FIND_BY_PHONE] = findByPhone
        }
    }

    suspend fun setQuickReplies(replies: List<String>) {
        context.fluxDataStore.edit {
            it[Keys.QUICK_REPLIES] = replies.joinToString("\u001F")
        }
    }

    suspend fun setActiveAccount(accountId: String) {
        context.fluxDataStore.edit { it[Keys.ACTIVE_ACCOUNT_ID] = accountId }
    }

    suspend fun upsertAccountSlot(slot: AccountSlotUi) {
        context.fluxDataStore.edit { prefs ->
            val current = parseAccounts(prefs[Keys.ACCOUNTS_DATA]).toMutableList()
            val idx = current.indexOfFirst { it.id == slot.id }
            if (idx >= 0) current[idx] = slot else current.add(slot)
            prefs[Keys.ACCOUNTS_DATA] = serializeAccounts(current)
        }
    }

    suspend fun removeAccountSlot(accountId: String) {
        context.fluxDataStore.edit { prefs ->
            val current = parseAccounts(prefs[Keys.ACCOUNTS_DATA]).filterNot { it.id == accountId }
            val safe = current.ifEmpty { listOf(AccountSlotUi("default", "max_default", "Аккаунт 1", "")) }
            prefs[Keys.ACCOUNTS_DATA] = serializeAccounts(safe)
            if (prefs[Keys.ACTIVE_ACCOUNT_ID] == accountId) {
                prefs[Keys.ACTIVE_ACCOUNT_ID] = safe.first().id
            }
        }
    }

    suspend fun setUltraOptimizationEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.ULTRA_OPTIMIZATION] = enabled }
    }
}
