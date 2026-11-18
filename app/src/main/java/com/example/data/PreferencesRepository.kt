package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.FluxWallpaperPreset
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
    val glassHeaderEnabled: Boolean = true,
    val backgroundSyncEnabled: Boolean = true,
    val chatTextSizeSp: Float = 15f,
    val language: AppLanguage = AppLanguage.RU,
    val passcodeEnabled: Boolean = false,
    val passcodePin: String = "",
    val quickReplies: List<String> = emptyList(),
    val activeAccountId: String = "default",
    val accounts: List<AccountSlotUi> = listOf(AccountSlotUi("default", "max_default", "Основной аккаунт", "")),
    val notifPrivateMuted: Boolean = false,
    val notifPrivatePreview: Boolean = true,
    val notifGroupMuted: Boolean = false,
    val notifGroupPreview: Boolean = true,
    val notifChannelMuted: Boolean = false,
    val notifChannelPreview: Boolean = true,
    val privacyLastSeen: Int = 0,
    val privacyPhone: Int = 1,
    val privacyPhoto: Int = 0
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
        val GLASS_HEADER_ENABLED = booleanPreferencesKey("glass_header_enabled")
        val BACKGROUND_SYNC_ENABLED = booleanPreferencesKey("background_sync_enabled")
        val CHAT_TEXT_SIZE = floatPreferencesKey("chat_text_size")
        val LANGUAGE = stringPreferencesKey("language")
        val PASSCODE_ENABLED = booleanPreferencesKey("passcode_enabled")
        val PASSCODE_PIN = stringPreferencesKey("passcode_pin")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies")
        val ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_account_id")
        val ACCOUNTS_DATA = stringPreferencesKey("accounts_data")
        val NOTIF_PRIV_MUTED = booleanPreferencesKey("notif_priv_muted")
        val NOTIF_PRIV_PREVIEW = booleanPreferencesKey("notif_priv_preview")
        val NOTIF_GRP_MUTED = booleanPreferencesKey("notif_grp_muted")
        val NOTIF_GRP_PREVIEW = booleanPreferencesKey("notif_grp_preview")
        val NOTIF_CH_MUTED = booleanPreferencesKey("notif_ch_muted")
        val NOTIF_CH_PREVIEW = booleanPreferencesKey("notif_ch_preview")
        val PRIVACY_LAST_SEEN = intPreferencesKey("privacy_last_seen")
        val PRIVACY_PHONE = intPreferencesKey("privacy_phone")
        val PRIVACY_PHOTO = intPreferencesKey("privacy_photo")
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

        UserAppPreferences(
            acceptedTerms = prefs[Keys.ACCEPTED_TERMS] ?: false,
            themeMode = theme,
            accentPreset = accent,
            wallpaperPreset = wallpaper,
            bubbleCornerDp = prefs[Keys.BUBBLE_CORNER_DP] ?: 20f,
            compactMode = prefs[Keys.COMPACT_MODE] ?: false,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            glassHeaderEnabled = prefs[Keys.GLASS_HEADER_ENABLED] ?: true,
            backgroundSyncEnabled = prefs[Keys.BACKGROUND_SYNC_ENABLED] ?: true,
            chatTextSizeSp = prefs[Keys.CHAT_TEXT_SIZE] ?: 15f,
            language = lang,
            passcodeEnabled = prefs[Keys.PASSCODE_ENABLED] ?: false,
            passcodePin = prefs[Keys.PASSCODE_PIN] ?: "",
            quickReplies = quickReplies,
            activeAccountId = activeAcc,
            accounts = accounts,
            notifPrivateMuted = prefs[Keys.NOTIF_PRIV_MUTED] ?: false,
            notifPrivatePreview = prefs[Keys.NOTIF_PRIV_PREVIEW] ?: true,
            notifGroupMuted = prefs[Keys.NOTIF_GRP_MUTED] ?: false,
            notifGroupPreview = prefs[Keys.NOTIF_GRP_PREVIEW] ?: true,
            notifChannelMuted = prefs[Keys.NOTIF_CH_MUTED] ?: false,
            notifChannelPreview = prefs[Keys.NOTIF_CH_PREVIEW] ?: true,
            privacyLastSeen = prefs[Keys.PRIVACY_LAST_SEEN] ?: 0,
            privacyPhone = prefs[Keys.PRIVACY_PHONE] ?: 1,
            privacyPhoto = prefs[Keys.PRIVACY_PHOTO] ?: 0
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

    suspend fun setGlassHeaderEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.GLASS_HEADER_ENABLED] = enabled }
    }

    suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.BACKGROUND_SYNC_ENABLED] = enabled }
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

    suspend fun setPrivacySetting(index: Int, optionOrdinal: Int) {
        context.fluxDataStore.edit {
            when (index) {
                0 -> it[Keys.PRIVACY_LAST_SEEN] = optionOrdinal
                1 -> it[Keys.PRIVACY_PHONE] = optionOrdinal
                else -> it[Keys.PRIVACY_PHOTO] = optionOrdinal
            }
        }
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
}
