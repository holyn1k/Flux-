package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.ui.theme.FluxAccentPreset
import com.example.ui.theme.ThemeMode
import com.example.vpn.DEFAULT_VPN_SUBSCRIPTION_URL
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
    val chatTextSizeSp: Float = 15f,
    val language: AppLanguage = AppLanguage.RU,
    val passcodeEnabled: Boolean = false,
    val passcodePin: String = "",
    val quickReplies: List<String> = emptyList(),
    val autoVpnBypass: Boolean = true,
    val vpnSubscriptionUrl: String = DEFAULT_VPN_SUBSCRIPTION_URL,
    val activeAccountId: String = "default",
    val accounts: List<AccountSlotUi> = listOf(AccountSlotUi("default", "tdlib", "Основной аккаунт", ""))
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ACCEPTED_TERMS = booleanPreferencesKey("accepted_terms")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CHAT_TEXT_SIZE = floatPreferencesKey("chat_text_size")
        val LANGUAGE = stringPreferencesKey("language")
        val PASSCODE_ENABLED = booleanPreferencesKey("passcode_enabled")
        val PASSCODE_PIN = stringPreferencesKey("passcode_pin")
        val QUICK_REPLIES = stringPreferencesKey("quick_replies")
        val AUTO_VPN_BYPASS = booleanPreferencesKey("auto_vpn_bypass")
        val VPN_SUBSCRIPTION_URL = stringPreferencesKey("vpn_subscription_url")
        val ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_account_id")
        val ACCOUNTS_DATA = stringPreferencesKey("accounts_data")
    }

    private fun parseAccounts(raw: String?): List<AccountSlotUi> {
        if (raw.isNullOrBlank()) {
            return listOf(AccountSlotUi("default", "tdlib", "Аккаунт 1", ""))
        }
        val parsed = raw.split("\u001E").mapNotNull { entry ->
            val parts = entry.split("\u001F")
            if (parts.size >= 2) {
                AccountSlotUi(
                    id = parts[0],
                    dbDirName = parts[1],
                    displayName = parts.getOrElse(2) { "" },
                    phone = parts.getOrElse(3) { "" }
                )
            } else null
        }
        return parsed.ifEmpty { listOf(AccountSlotUi("default", "tdlib", "Аккаунт 1", "")) }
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
            chatTextSizeSp = prefs[Keys.CHAT_TEXT_SIZE] ?: 15f,
            language = lang,
            passcodeEnabled = prefs[Keys.PASSCODE_ENABLED] ?: false,
            passcodePin = prefs[Keys.PASSCODE_PIN] ?: "",
            quickReplies = quickReplies,
            autoVpnBypass = prefs[Keys.AUTO_VPN_BYPASS] ?: true,
            vpnSubscriptionUrl = prefs[Keys.VPN_SUBSCRIPTION_URL]?.takeIf { it.isNotBlank() }
                ?: DEFAULT_VPN_SUBSCRIPTION_URL,
            activeAccountId = activeAcc,
            accounts = accounts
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

    suspend fun setAutoVpnBypass(enabled: Boolean) {
        context.fluxDataStore.edit { it[Keys.AUTO_VPN_BYPASS] = enabled }
    }

    suspend fun setVpnSubscriptionUrl(url: String) {
        context.fluxDataStore.edit { it[Keys.VPN_SUBSCRIPTION_URL] = url }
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
            val safe = current.ifEmpty { listOf(AccountSlotUi("default", "tdlib", "Аккаунт 1", "")) }
            prefs[Keys.ACCOUNTS_DATA] = serializeAccounts(safe)
            if (prefs[Keys.ACTIVE_ACCOUNT_ID] == accountId) {
                prefs[Keys.ACTIVE_ACCOUNT_ID] = safe.first().id
            }
        }
    }
}
