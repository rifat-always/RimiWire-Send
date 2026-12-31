package com.example.sharedrop.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.sharedrop.domain.AppSettings
import com.example.sharedrop.domain.SettingsRepository
import com.example.sharedrop.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.shareDropPrefs: DataStore<Preferences> by preferencesDataStore(name = "sharedrop_settings")

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {

    private object Keys {
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_FOLDER = stringPreferencesKey("default_folder_label")
        val CUSTOM_SAVE_FOLDER_URI = stringPreferencesKey("custom_save_folder_uri")
        val AUTO_ACCEPT_TRUSTED = booleanPreferencesKey("auto_accept_trusted")
        val TRANSFER_NOTIFICATIONS = booleanPreferencesKey("transfer_notifications")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_transfers")
        val WEB_SHARE_TIMEOUT = intPreferencesKey("web_share_timeout_minutes")
        val WEB_SHARE_PIN_ENABLED = booleanPreferencesKey("web_share_pin_enabled")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback_enabled")
        val TRANSFER_SOUND = booleanPreferencesKey("transfer_sound_enabled")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
    }

    private fun defaultDeviceName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        return if (model.isNotEmpty()) model else "RimiWire Send Android"
    }

    override val settings: Flow<AppSettings> = context.shareDropPrefs.data.map { prefs ->
        AppSettings(
            deviceName = prefs[Keys.DEVICE_NAME] ?: defaultDeviceName(),
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            defaultFolderLabel = prefs[Keys.DEFAULT_FOLDER] ?: "Gallery & Downloads/ShareDrop",
            customSaveFolderUri = prefs[Keys.CUSTOM_SAVE_FOLDER_URI],
            autoAcceptTrusted = prefs[Keys.AUTO_ACCEPT_TRUSTED] ?: false,
            transferNotifications = prefs[Keys.TRANSFER_NOTIFICATIONS] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            maxConcurrentTransfers = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 5),
            webShareTimeoutMinutes = (prefs[Keys.WEB_SHARE_TIMEOUT] ?: 10).coerceIn(2, 60),
            webSharePinEnabled = prefs[Keys.WEB_SHARE_PIN_ENABLED] ?: false,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            transferSoundEnabled = prefs[Keys.TRANSFER_SOUND] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            skippedUpdateVersion = prefs[Keys.SKIPPED_UPDATE_VERSION]
        )
    }

    override suspend fun updateTheme(mode: ThemeMode) {
        context.shareDropPrefs.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun updateDeviceName(name: String) {
        val clean = name.trim().take(36).ifBlank { defaultDeviceName() }
        context.shareDropPrefs.edit { it[Keys.DEVICE_NAME] = clean }
    }

    override suspend fun updateDefaultFolder(label: String) {
        context.shareDropPrefs.edit { it[Keys.DEFAULT_FOLDER] = label.trim().take(80) }
    }

    override suspend fun updateCustomSaveFolder(uri: String?, label: String?) {
        context.shareDropPrefs.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_SAVE_FOLDER_URI)
                prefs[Keys.DEFAULT_FOLDER] = "Gallery & Downloads/ShareDrop"
            } else {
                prefs[Keys.CUSTOM_SAVE_FOLDER_URI] = uri
                prefs[Keys.DEFAULT_FOLDER] = label?.trim()?.take(80)?.ifBlank { "Custom folder" } ?: "Custom folder"
            }
        }
    }

    override suspend fun updateAutoAcceptTrusted(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.AUTO_ACCEPT_TRUSTED] = enabled }
    }

    override suspend fun updateTransferNotifications(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.TRANSFER_NOTIFICATIONS] = enabled }
    }

    override suspend fun updateAutoReconnect(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    override suspend fun updateMaxConcurrentTransfers(limit: Int) {
        context.shareDropPrefs.edit { it[Keys.MAX_CONCURRENT] = limit.coerceIn(1, 5) }
    }

    override suspend fun updateWebShareTimeout(minutes: Int) {
        context.shareDropPrefs.edit { it[Keys.WEB_SHARE_TIMEOUT] = minutes.coerceIn(2, 60) }
    }

    override suspend fun updateWebSharePinEnabled(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.WEB_SHARE_PIN_ENABLED] = enabled }
    }

    override suspend fun updateHapticFeedback(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    override suspend fun updateTransferSound(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.TRANSFER_SOUND] = enabled }
    }

    override suspend fun markOnboardingCompleted() {
        context.shareDropPrefs.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    override suspend fun updateAutoCheckUpdates(enabled: Boolean) {
        context.shareDropPrefs.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    override suspend fun updateSkippedUpdateVersion(version: String?) {
        context.shareDropPrefs.edit { prefs ->
            if (version.isNullOrBlank()) prefs.remove(Keys.SKIPPED_UPDATE_VERSION)
            else prefs[Keys.SKIPPED_UPDATE_VERSION] = version.trim()
        }
    }
}
