package com.nessuno6.jarvis.data

import android.content.Context
import com.nessuno6.jarvis.ai.GoogleGeminiClient

/**
 * Local privacy-first settings store for Jarvis.
 * Excluded from Android cloud backup & device transfer via `data_extraction_rules.xml`.
 */
class JarvisPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var privacyMode: PrivacyMode
        get() = PrivacyMode.fromKey(prefs.getString(KEY_PRIVACY_MODE, PrivacyMode.PRIVATE_HYBRID.key))
        set(value) = prefs.edit().putString(KEY_PRIVACY_MODE, value.key).apply()

    var syncPolicyFromSystemIntelligence: Boolean
        get() = prefs.getBoolean(KEY_SYNC_SI_POLICY, true)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_SI_POLICY, value).apply()

    var apiKeyRoute: ApiKeyRoute
        get() = ApiKeyRoute.fromKey(prefs.getString(KEY_API_ROUTE, ApiKeyRoute.AUTO.key))
        set(value) = prefs.edit().putString(KEY_API_ROUTE, value.key).apply()

    var geminiModel: String
        get() = prefs.getString(KEY_GEMINI_MODEL, GoogleGeminiClient.DEFAULT_MODEL)
            ?.takeIf { it.isNotBlank() } ?: GoogleGeminiClient.DEFAULT_MODEL
        set(value) = prefs.edit().putString(KEY_GEMINI_MODEL, value.trim()).apply()

    fun getThinkingLevel(model: String = geminiModel): ThinkingLevel {
        val stored = prefs.getString("thinking_$model", null)
        if (!stored.isNullOrBlank()) return ThinkingLevel.fromName(stored)
        return GoogleGeminiClient.MODEL_CATALOG.firstOrNull { it.id == model }?.defaultThinking
            ?: ThinkingLevel.MEDIUM
    }

    fun setThinkingLevel(model: String, level: ThinkingLevel) {
        prefs.edit().putString("thinking_$model", level.name).apply()
    }

    var activeKeyCursor: Int
        get() = prefs.getInt(KEY_ACTIVE_KEY_CURSOR, 0)
        set(value) = prefs.edit().putInt(KEY_ACTIVE_KEY_CURSOR, value.coerceAtLeast(0)).apply()

    // Strict per-source cloud gates (all sensitive device sources default to FALSE)
    var allowCalendarInCloud: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_CALENDAR_CLOUD, false)
        set(value) = prefs.edit().putBoolean(KEY_ALLOW_CALENDAR_CLOUD, value).apply()

    var allowNotifContactsInCloud: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_NOTIF_CONTACTS_CLOUD, false)
        set(value) = prefs.edit().putBoolean(KEY_ALLOW_NOTIF_CONTACTS_CLOUD, value).apply()

    var allowPhotosFilesInCloud: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_PHOTOS_FILES_CLOUD, false)
        set(value) = prefs.edit().putBoolean(KEY_ALLOW_PHOTOS_FILES_CLOUD, value).apply()

    var allowDevicesInCloud: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_DEVICES_CLOUD, false)
        set(value) = prefs.edit().putBoolean(KEY_ALLOW_DEVICES_CLOUD, value).apply()

    var allowMediaInCloud: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_MEDIA_CLOUD, true)
        set(value) = prefs.edit().putBoolean(KEY_ALLOW_MEDIA_CLOUD, value).apply()

    var redactPiiBeforeCloud: Boolean
        get() = prefs.getBoolean(KEY_REDACT_PII, true)
        set(value) = prefs.edit().putBoolean(KEY_REDACT_PII, value).apply()

    var confirmBeforeCloudSend: Boolean
        get() = prefs.getBoolean(KEY_CONFIRM_CLOUD_SEND, false)
        set(value) = prefs.edit().putBoolean(KEY_CONFIRM_CLOUD_SEND, value).apply()

    var preferPeerOffloadForLocalAi: Boolean
        get() = prefs.getBoolean(KEY_PREFER_PEER_OFFLOAD, true)
        set(value) = prefs.edit().putBoolean(KEY_PREFER_PEER_OFFLOAD, value).apply()

    var besConsentGranted: Boolean
        get() = prefs.getBoolean(KEY_BES_CONSENT, false)
        set(value) = prefs.edit().putBoolean(KEY_BES_CONSENT, value).apply()

    var speakReplies: Boolean
        get() = prefs.getBoolean(KEY_SPEAK_REPLIES, false)
        set(value) = prefs.edit().putBoolean(KEY_SPEAK_REPLIES, value).apply()

    var screenPrivacyFlagSecure: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_SECURE, false)
        set(value) = prefs.edit().putBoolean(KEY_SCREEN_SECURE, value).apply()

    var biometricLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, value).apply()

    var nowBarLiveEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOW_BAR_LIVE, false)
        set(value) = prefs.edit().putBoolean(KEY_NOW_BAR_LIVE, value).apply()

    var autoCheckUpdatesEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, value).apply()

    var lastUpdateCheckMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, value).apply()

    fun resetPrivacyDefaults() {
        prefs.edit()
            .putString(KEY_PRIVACY_MODE, PrivacyMode.PRIVATE_HYBRID.key)
            .putBoolean(KEY_ALLOW_CALENDAR_CLOUD, false)
            .putBoolean(KEY_ALLOW_NOTIF_CONTACTS_CLOUD, false)
            .putBoolean(KEY_ALLOW_PHOTOS_FILES_CLOUD, false)
            .putBoolean(KEY_ALLOW_DEVICES_CLOUD, false)
            .putBoolean(KEY_REDACT_PII, true)
            .putBoolean(KEY_CONFIRM_CLOUD_SEND, false)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "jarvis_privacy_prefs"
        private const val KEY_PRIVACY_MODE = "privacy_mode"
        private const val KEY_SYNC_SI_POLICY = "sync_si_policy"
        private const val KEY_API_ROUTE = "api_route"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_ACTIVE_KEY_CURSOR = "active_key_cursor"
        private const val KEY_ALLOW_CALENDAR_CLOUD = "allow_calendar_cloud"
        private const val KEY_ALLOW_NOTIF_CONTACTS_CLOUD = "allow_notif_contacts_cloud"
        private const val KEY_ALLOW_PHOTOS_FILES_CLOUD = "allow_photos_files_cloud"
        private const val KEY_ALLOW_DEVICES_CLOUD = "allow_devices_cloud"
        private const val KEY_ALLOW_MEDIA_CLOUD = "allow_media_cloud"
        private const val KEY_REDACT_PII = "redact_pii"
        private const val KEY_CONFIRM_CLOUD_SEND = "confirm_cloud_send"
        private const val KEY_PREFER_PEER_OFFLOAD = "prefer_peer_offload"
        private const val KEY_BES_CONSENT = "bes_consent"
        private const val KEY_SPEAK_REPLIES = "speak_replies"
        private const val KEY_SCREEN_SECURE = "screen_secure"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_NOW_BAR_LIVE = "now_bar_live"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
    }
}
