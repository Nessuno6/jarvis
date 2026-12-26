package com.nessuno6.jarvis.data

import kotlinx.serialization.Serializable

enum class PrivacyMode(
    val key: String,
    val label: String,
    val shortLabel: String,
    val summary: String,
) {
    ON_DEVICE_ONLY(
        key = "ON_DEVICE_ONLY",
        label = "On-device only",
        shortLabel = "On-device",
        summary = "Zero cloud calls. Routes strictly through System Intelligence local AI or paired device offload.",
    ),
    PRIVATE_HYBRID(
        key = "PRIVATE_HYBRID",
        label = "Private hybrid",
        shortLabel = "Private",
        summary = "Calendar, notifications, contacts & paired devices stay strictly on-device; cloud sees only minimal redacted snippets.",
    ),
    CLOUD_SCOPED(
        key = "CLOUD_SCOPED",
        label = "Scoped cloud",
        shortLabel = "Scoped",
        summary = "Uses your Google Gemini API key with strict per-source gates, PII redaction, and store=false.",
    ),
    ;

    companion object {
        fun fromKey(raw: String?): PrivacyMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: PRIVATE_HYBRID
    }
}

enum class ApiKeyRoute(val key: String, val label: String, val summary: String) {
    AUTO(
        key = "AUTO",
        label = "Auto (Jarvis key or System Intelligence)",
        summary = "Uses Jarvis's encrypted Google API key if added, otherwise brokers through System Intelligence's vault.",
    ),
    DIRECT_GOOGLE_KEY(
        key = "DIRECT_GOOGLE_KEY",
        label = "Jarvis Google API key vault",
        summary = "Calls Google Gemini Interactions API directly (store=false) using keys encrypted in Jarvis.",
    ),
    SYSTEM_INTELLIGENCE_BROKER(
        key = "SYSTEM_INTELLIGENCE_BROKER",
        label = "System Intelligence central vault",
        summary = "Zero raw keys in Jarvis — routes cloud calls through System Intelligence's encrypted key broker.",
    ),
    ;

    companion object {
        fun fromKey(raw: String?): ApiKeyRoute =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class ThinkingLevel(val apiValue: String?, val label: String) {
    AUTO(null, "Auto"),
    MINIMAL("minimal", "Minimal"),
    LOW("low", "Low"),
    MEDIUM("medium", "Medium"),
    HIGH("high", "High"),
    XHIGH("xhigh", "XHigh"),
    ;

    companion object {
        fun fromName(raw: String?): ThinkingLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

@Serializable
data class GeminiApiKeyEntry(
    val id: String,
    val label: String,
    val apiKey: String,
    val enabled: Boolean = true,
    val lastError: String = "",
    val lastUsedMs: Long = 0L,
) {
    fun maskedKey(): String {
        val clean = apiKey.trim()
        if (clean.length <= 10) return "••••••"
        return "${clean.take(6)}••••${clean.takeLast(4)}"
    }
}

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val tier: String,
    val supportsThinking: Boolean = true,
    val supportsMinimal: Boolean = false,
    val supportsXHigh: Boolean = false,
    val defaultThinking: ThinkingLevel = ThinkingLevel.MEDIUM,
)

@Serializable
enum class JarvisActionType {
    OPEN_APP,
    SAVE_TO_MY_COLLECTION,
    SAVE_TO_SAMSUNG_NOTES,
    ADD_CALENDAR_EVENT,
    PROPOSE_SI_ACTION,
    SET_ALARM,
    SET_TIMER,
    OPEN_NOW_BRIEF,
    OPEN_URL,
    OPEN_MAPS,
    CALL_PHONE,
    SEND_EMAIL,
    PLAY_SPOTIFY,
    COPY_TEXT,
}

@Serializable
data class JarvisAction(
    val type: JarvisActionType,
    val label: String,
    val value: String,
    val extra: String = "",
)

@Serializable
data class JarvisMessage(
    val id: String,
    val sessionId: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isPrivateOnDevice: Boolean = true,
    val engineLabel: String = "",
    val privacyBadge: String = "",
    val redactedCount: Int = 0,
    val sharedSources: List<String> = emptyList(),
    val actions: List<JarvisAction> = emptyList(),
    val auditPayloadPreview: String = "",
)

@Serializable
data class ChatSession(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val messageCount: Int = 0,
    val isEphemeral: Boolean = false,
)

@Serializable
data class PrivacyAuditEntry(
    val id: String,
    val timestampMs: Long,
    val destination: String,
    val engineLabel: String,
    val isOnDevice: Boolean,
    val sharedSources: List<String>,
    val redactedCount: Int,
    val preview: String,
)

data class PendingCloudApproval(
    val question: String,
    val targetModel: String,
    val routeLabel: String,
    val sharedSources: List<String>,
    val redactedCount: Int,
    val redactedPreview: String,
    val onConfirmCloud: suspend () -> Unit,
    val onForceOnDevice: suspend () -> Unit,
)

enum class SiConnectionStatus {
    NOT_INSTALLED,
    PERMISSION_REQUIRED,
    LOCKED_IN_SI,
    CONNECTED,
}

data class SiStats(
    val totalItems: Int = 0,
    val embeddedItems: Int = 0,
    val lastRunMs: Long = 0L,
    val lastRunSummary: String = "",
    val modelSignature: String = "",
)

data class SiIndexedItem(
    val id: String,
    val type: String,
    val title: String,
    val subtitle: String = "",
    val shortDescription: String = "",
    val bodyText: String = "",
    val tags: String = "",
    val uri: String = "",
    val mimeType: String = "",
    val path: String = "",
    val sizeBytes: Long = 0L,
    val timestampMs: Long = 0L,
    val score: Double = 0.5,
    val matchSource: String = "",
)

data class SiAiConfig(
    val hasApiKeys: Boolean = false,
    val activeKeyCount: Int = 0,
    val geminiModel: String = "gemini-helium",
    val geminiModelDisplay: String = "Gemini Helium",
    val thinkingLevel: String = "HIGH",
    val thinkingLabel: String = "High",
    val privacyMode: PrivacyMode = PrivacyMode.PRIVATE_HYBRID,
    val allowCollectionInCloud: Boolean = true,
    val allowCalendarInCloud: Boolean = false,
    val allowNotifContactsInCloud: Boolean = false,
    val allowPhotosFilesInCloud: Boolean = false,
    val redactPii: Boolean = true,
    val confirmBeforeSend: Boolean = false,
    val localLlmReady: Boolean = false,
    val localLlmName: String = "",
)

enum class BesConnectionStatus {
    NOT_INSTALLED,
    PERMISSION_REQUIRED,
    SETUP_REQUIRED_IN_BES,
    PAUSED,
    CONNECTED,
}

data class BesDeviceBattery(
    val peerId: String,
    val peerName: String,
    val deviceName: String,
    val kind: String,
    val percent: Int,
    val charging: Boolean,
    val isSelf: Boolean,
    val via: String,
    val casePercent: Int = -1,
    val updatedAtMs: Long = 0L,
)

data class BesDevicesSnapshot(
    val status: BesConnectionStatus = BesConnectionStatus.NOT_INSTALLED,
    val devices: List<BesDeviceBattery> = emptyList(),
    val onlinePeerCount: Int = 0,
    val sharingEnabled: Boolean = false,
)

data class MediaPick(
    val source: String,
    val title: String,
    val subtitle: String,
    val url: String,
)

data class EcosystemAppInfo(
    val id: String,
    val name: String,
    val packageName: String,
    val role: String,
    val installed: Boolean,
    val connected: Boolean,
    val statusSummary: String,
    val capabilities: List<String>,
)
