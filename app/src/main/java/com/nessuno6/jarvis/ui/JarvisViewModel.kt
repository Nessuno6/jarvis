package com.nessuno6.jarvis.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nessuno6.jarvis.ai.EncryptedApiKeyStore
import com.nessuno6.jarvis.ai.GoogleGeminiClient
import com.nessuno6.jarvis.ai.JarvisOrchestrator
import com.nessuno6.jarvis.apps.BesDevicesBridge
import com.nessuno6.jarvis.apps.EcosystemAppHub
import com.nessuno6.jarvis.apps.SystemIntelligenceBridge
import com.nessuno6.jarvis.data.ApiKeyRoute
import com.nessuno6.jarvis.data.BesDevicesSnapshot
import com.nessuno6.jarvis.data.ChatSession
import com.nessuno6.jarvis.data.EcosystemAppInfo
import com.nessuno6.jarvis.data.GeminiApiKeyEntry
import com.nessuno6.jarvis.data.JarvisAction
import com.nessuno6.jarvis.data.JarvisDatabase
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.data.JarvisPreferences
import com.nessuno6.jarvis.data.MediaPick
import com.nessuno6.jarvis.data.PendingCloudApproval
import com.nessuno6.jarvis.data.PrivacyAuditEntry
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.data.SiAiConfig
import com.nessuno6.jarvis.data.SiConnectionStatus
import com.nessuno6.jarvis.data.SiStats
import com.nessuno6.jarvis.data.ThinkingLevel
import com.nessuno6.jarvis.updater.GitHubUpdater
import com.nessuno6.jarvis.updater.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class JarvisUiState(
    val selectedTab: Int = 0,
    val activeSessionId: String = "",
    val isEphemeralSession: Boolean = false,
    val sessions: List<ChatSession> = emptyList(),
    val messages: List<JarvisMessage> = emptyList(),
    val inputDraft: String = "",
    val isThinking: Boolean = false,
    val isListeningVoice: Boolean = false,
    val voiceRmsLevel: Float = 0.22f,
    val isSettingsOpen: Boolean = false,
    val isUnlocked: Boolean = true,
    val toastMessage: String? = null,
    // Privacy & API settings
    val privacyMode: PrivacyMode = PrivacyMode.PRIVATE_HYBRID,
    val syncPolicyFromSi: Boolean = true,
    val apiKeyRoute: ApiKeyRoute = ApiKeyRoute.AUTO,
    val selectedModel: String = GoogleGeminiClient.DEFAULT_MODEL,
    val selectedThinking: ThinkingLevel = ThinkingLevel.MEDIUM,
    val availableModels: List<String> = GoogleGeminiClient.MODEL_CATALOG.map { it.id },
    val apiKeys: List<GeminiApiKeyEntry> = emptyList(),
    val isTestingKey: Boolean = false,
    val allowCalendarInCloud: Boolean = false,
    val allowNotifContactsInCloud: Boolean = false,
    val allowPhotosFilesInCloud: Boolean = false,
    val allowDevicesInCloud: Boolean = false,
    val allowMediaInCloud: Boolean = true,
    val redactPiiBeforeCloud: Boolean = true,
    val confirmBeforeCloudSend: Boolean = false,
    val preferPeerOffload: Boolean = true,
    val speakReplies: Boolean = false,
    val screenPrivacyFlagSecure: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val nowBarLiveEnabled: Boolean = false,
    val autoCheckUpdatesEnabled: Boolean = true,
    val updateInfo: UpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val updateDownloadProgress: Float? = null,
    // Connected ecosystem state
    val siStatus: SiConnectionStatus = SiConnectionStatus.NOT_INSTALLED,
    val siStats: SiStats? = null,
    val siAiConfig: SiAiConfig? = null,
    val besConsentGranted: Boolean = false,
    val besSnapshot: BesDevicesSnapshot = BesDevicesSnapshot(),
    val ecosystemApps: List<EcosystemAppInfo> = emptyList(),
    val mediaPicks: List<MediaPick> = emptyList(),
    // Audit & confirmation modals
    val auditLog: List<PrivacyAuditEntry> = emptyList(),
    val pendingCloudApproval: PendingCloudApproval? = null,
    val inspectingMessage: JarvisMessage? = null,
    val lastSpokenReply: String? = null,
)

class JarvisViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx = app.applicationContext
    val prefs = JarvisPreferences(ctx)
    private val db = JarvisDatabase.getInstance(ctx)
    private val keyStore = EncryptedApiKeyStore(ctx)
    val geminiClient = GoogleGeminiClient(ctx)
    val siBridge = SystemIntelligenceBridge(ctx)
    val besBridge = BesDevicesBridge(ctx)
    private val orchestrator = JarvisOrchestrator(ctx, prefs, geminiClient, siBridge, besBridge)

    private val _state = MutableStateFlow(
        JarvisUiState(
            isUnlocked = !prefs.biometricLockEnabled,
        ),
    )
    val state: StateFlow<JarvisUiState> = _state.asStateFlow()

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        viewModelScope.launch {
            val sessions = withContext(Dispatchers.IO) { db.getSessions() }
            val activeId = sessions.firstOrNull()?.id ?: UUID.randomUUID().toString()
            val msgs = if (sessions.isNotEmpty()) {
                withContext(Dispatchers.IO) { db.getMessages(activeId) }
            } else {
                emptyList()
            }
            val audit = withContext(Dispatchers.IO) { db.getAuditLog() }
            val keys = withContext(Dispatchers.IO) { keyStore.loadKeys() }
            val model = prefs.geminiModel

            _state.update {
                it.copy(
                    activeSessionId = activeId,
                    sessions = sessions,
                    messages = msgs,
                    auditLog = audit,
                    apiKeys = keys,
                    privacyMode = prefs.privacyMode,
                    syncPolicyFromSi = prefs.syncPolicyFromSystemIntelligence,
                    apiKeyRoute = prefs.apiKeyRoute,
                    selectedModel = model,
                    selectedThinking = prefs.getThinkingLevel(model),
                    allowCalendarInCloud = prefs.allowCalendarInCloud,
                    allowNotifContactsInCloud = prefs.allowNotifContactsInCloud,
                    allowPhotosFilesInCloud = prefs.allowPhotosFilesInCloud,
                    allowDevicesInCloud = prefs.allowDevicesInCloud,
                    allowMediaInCloud = prefs.allowMediaInCloud,
                    redactPiiBeforeCloud = prefs.redactPiiBeforeCloud,
                    confirmBeforeCloudSend = prefs.confirmBeforeCloudSend,
                    preferPeerOffload = prefs.preferPeerOffloadForLocalAi,
                    besConsentGranted = prefs.besConsentGranted,
                    speakReplies = prefs.speakReplies,
                    screenPrivacyFlagSecure = prefs.screenPrivacyFlagSecure,
                    biometricLockEnabled = prefs.biometricLockEnabled,
                    nowBarLiveEnabled = prefs.nowBarLiveEnabled,
                    autoCheckUpdatesEnabled = prefs.autoCheckUpdatesEnabled,
                )
            }
            refreshEcosystemStatus()
            val twelveHoursMs = 12L * 60L * 60L * 1000L
            if (prefs.autoCheckUpdatesEnabled && System.currentTimeMillis() - prefs.lastUpdateCheckMs >= twelveHoursMs) {
                checkForUpdates(silent = true)
            }
        }
    }

    fun selectTab(index: Int) {
        _state.update { it.copy(selectedTab = index.coerceIn(0, 2)) }
        if (index == 1 || index == 2) {
            refreshEcosystemStatus()
        }
    }

    fun updateDraft(text: String) {
        _state.update { it.copy(inputDraft = text) }
    }

    fun setVoiceListening(listening: Boolean) {
        _state.update {
            it.copy(
                isListeningVoice = listening,
                voiceRmsLevel = if (listening) 0.32f else 0.22f,
            )
        }
        syncNowBarNotification()
    }

    fun updateVoiceRms(rmsdB: Float) {
        val norm = ((rmsdB + 2f) / 12f).coerceIn(0.20f, 1f)
        _state.update {
            it.copy(voiceRmsLevel = it.voiceRmsLevel * 0.45f + norm * 0.55f)
        }
    }

    fun setSettingsOpen(open: Boolean) {
        _state.update { it.copy(isSettingsOpen = open) }
        if (open) refreshEcosystemStatus()
    }

    fun setUnlocked(unlocked: Boolean) {
        _state.update { it.copy(isUnlocked = unlocked) }
    }

    fun consumeSpokenReply() {
        _state.update { it.copy(lastSpokenReply = null) }
    }

    fun showToast(message: String) {
        _state.update { it.copy(toastMessage = message) }
        viewModelScope.launch {
            delay(2600)
            _state.update { if (it.toastMessage == message) it.copy(toastMessage = null) else it }
        }
    }

    fun startNewSession(ephemeral: Boolean = false) {
        val newId = UUID.randomUUID().toString()
        _state.update {
            it.copy(
                activeSessionId = newId,
                isEphemeralSession = ephemeral,
                messages = emptyList(),
                selectedTab = 0,
                pendingCloudApproval = null,
            )
        }
        showToast(if (ephemeral) "Started ephemeral private session (zero disk storage)" else "New conversation")
    }

    fun toggleEphemeralSession() {
        val next = !_state.value.isEphemeralSession
        startNewSession(ephemeral = next)
    }

    fun openSession(sessionId: String) {
        viewModelScope.launch {
            val msgs = withContext(Dispatchers.IO) { db.getMessages(sessionId) }
            _state.update {
                it.copy(
                    activeSessionId = sessionId,
                    isEphemeralSession = false,
                    messages = msgs,
                    selectedTab = 0,
                )
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.deleteSession(sessionId) }
            val updated = withContext(Dispatchers.IO) { db.getSessions() }
            if (_state.value.activeSessionId == sessionId) {
                val nextId = updated.firstOrNull()?.id ?: UUID.randomUUID().toString()
                val nextMsgs = if (updated.isNotEmpty()) withContext(Dispatchers.IO) { db.getMessages(nextId) } else emptyList()
                _state.update { it.copy(sessions = updated, activeSessionId = nextId, messages = nextMsgs) }
            } else {
                _state.update { it.copy(sessions = updated) }
            }
        }
    }

    fun inspectMessageAudit(msg: JarvisMessage?) {
        _state.update { it.copy(inspectingMessage = msg) }
    }

    fun dismissPendingCloudApproval() {
        _state.update { it.copy(pendingCloudApproval = null, isThinking = false) }
    }

    fun sendMessage(rawText: String = _state.value.inputDraft, forceOnDevice: Boolean = false) {
        val clean = rawText.trim()
        if (clean.isBlank() || _state.value.isThinking) return

        val cur = _state.value
        val sessionId = cur.activeSessionId.ifBlank { UUID.randomUUID().toString() }
        val isEphemeral = cur.isEphemeralSession
        val userMsg = JarvisMessage(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            isUser = true,
            text = clean,
            isPrivateOnDevice = true,
        )
        val historyBefore = cur.messages

        _state.update {
            it.copy(
                activeSessionId = sessionId,
                inputDraft = "",
                messages = it.messages + userMsg,
                isThinking = true,
                pendingCloudApproval = null,
            )
        }
        syncNowBarNotification()

        viewModelScope.launch {
            if (!isEphemeral) {
                withContext(Dispatchers.IO) {
                    val title = historyBefore.firstOrNull { it.isUser }?.text?.take(42) ?: clean.take(42)
                    db.upsertSession(ChatSession(sessionId, title, userMsg.timestampMs))
                    db.insertMessage(userMsg)
                }
            }

            when (val res = orchestrator.ask(sessionId, clean, historyBefore, forceOnDevice)) {
                is JarvisOrchestrator.AskResult.Completed -> {
                    finishTurn(res, isEphemeral)
                }
                is JarvisOrchestrator.AskResult.NeedsCloudConfirmation -> {
                    val approval = PendingCloudApproval(
                        question = clean,
                        targetModel = res.targetModel,
                        routeLabel = res.routeLabel,
                        sharedSources = res.sharedSources,
                        redactedCount = res.redactedCount,
                        redactedPreview = res.redactedPreview,
                        onConfirmCloud = {
                            _state.update { it.copy(pendingCloudApproval = null, isThinking = true) }
                            val completed = orchestrator.executePreparedCloudTurn(res.prepared)
                            finishTurn(completed, isEphemeral)
                        },
                        onForceOnDevice = {
                            _state.update { it.copy(pendingCloudApproval = null, isThinking = true) }
                            val completed = orchestrator.executeOnDeviceTurn(sessionId, clean, res.prepared.plan)
                            finishTurn(completed, isEphemeral)
                        },
                    )
                    _state.update { it.copy(pendingCloudApproval = approval, isThinking = false) }
                }
            }
        }
    }

    private suspend fun finishTurn(completed: JarvisOrchestrator.AskResult.Completed, isEphemeral: Boolean) {
        if (!isEphemeral) {
            withContext(Dispatchers.IO) {
                db.insertMessage(completed.assistantMessage)
                db.recordAudit(completed.auditEntry)
            }
        }
        val sessions = withContext(Dispatchers.IO) { db.getSessions() }
        val audit = withContext(Dispatchers.IO) { db.getAuditLog() }
        val keys = withContext(Dispatchers.IO) { keyStore.loadKeys() }

        _state.update { st ->
            st.copy(
                messages = st.messages + completed.assistantMessage,
                sessions = sessions,
                auditLog = if (isEphemeral) st.auditLog else audit,
                apiKeys = keys,
                isThinking = false,
                lastSpokenReply = if (st.speakReplies) completed.assistantMessage.text else null,
            )
        }
        syncNowBarNotification()
    }

    fun executeAction(action: JarvisAction) {
        viewModelScope.launch {
            val feedback = EcosystemAppHub.executeAction(ctx, action, siBridge)
            showToast(feedback)
        }
    }

    fun refreshEcosystemStatus(triggerBesRefresh: Boolean = false) {
        viewModelScope.launch {
            val (siStatus, siStats) = siBridge.probeStatusAndStats()
            val siConfig = if (siStatus == SiConnectionStatus.CONNECTED) siBridge.fetchAiConfig() else null
            val besSnap = besBridge.fetchPairedDevices(
                userConsentGranted = prefs.besConsentGranted,
                triggerRefresh = triggerBesRefresh,
            )
            val picks = if (siStatus == SiConnectionStatus.CONNECTED) siBridge.fetchMediaPicks() else emptyList()
            val apps = EcosystemAppHub.discoverEcosystemApps(ctx, siStatus, siStats, siConfig, besSnap)

            _state.update {
                it.copy(
                    siStatus = siStatus,
                    siStats = siStats,
                    siAiConfig = siConfig,
                    besConsentGranted = prefs.besConsentGranted,
                    besSnapshot = besSnap,
                    ecosystemApps = apps,
                    mediaPicks = picks,
                )
            }
        }
    }

    fun grantBesConsent() {
        prefs.besConsentGranted = true
        _state.update { it.copy(besConsentGranted = true) }
        refreshEcosystemStatus(triggerBesRefresh = true)
        showToast("Connected Better Ecosystem Services")
    }

    fun revokeBesConsent() {
        prefs.besConsentGranted = false
        _state.update { it.copy(besConsentGranted = false) }
        refreshEcosystemStatus()
        showToast("Disconnected Better Ecosystem Services")
    }

    // --- API Key Vault CRUD ---
    fun addApiKey(label: String, rawKey: String, testFirst: Boolean = true) {
        val cleanKey = rawKey.trim()
        if (cleanKey.length < 15) {
            showToast("Please enter a valid Google Gemini API key")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isTestingKey = true) }
            var testError = ""
            if (testFirst) {
                val res = geminiClient.testApiKey(cleanKey, prefs.geminiModel)
                if (res.isFailure) {
                    testError = res.exceptionOrNull()?.message.orEmpty().take(120)
                }
            }
            val entry = GeminiApiKeyEntry(
                id = UUID.randomUUID().toString(),
                label = label.trim().ifBlank { "Google API Key #${_state.value.apiKeys.size + 1}" },
                apiKey = cleanKey,
                enabled = true,
                lastError = testError,
                lastUsedMs = if (testError.isBlank()) System.currentTimeMillis() else 0L,
            )
            val updated = _state.value.apiKeys + entry
            withContext(Dispatchers.IO) { keyStore.saveKeys(updated) }
            _state.update { it.copy(apiKeys = updated, isTestingKey = false) }
            showToast(
                if (testError.isBlank()) "Encrypted & verified Google Gemini API key"
                else "Saved key (test warning: $testError)",
            )
        }
    }

    fun toggleApiKey(id: String) {
        val updated = _state.value.apiKeys.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { keyStore.saveKeys(updated) }
            _state.update { it.copy(apiKeys = updated) }
        }
    }

    fun deleteApiKey(id: String) {
        val updated = _state.value.apiKeys.filterNot { it.id == id }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { keyStore.saveKeys(updated) }
            _state.update { it.copy(apiKeys = updated) }
            showToast("Removed API key from vault")
        }
    }

    fun testExistingKey(id: String) {
        val entry = _state.value.apiKeys.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            _state.update { it.copy(isTestingKey = true) }
            val res = geminiClient.testApiKey(entry.apiKey, prefs.geminiModel)
            val err = res.exceptionOrNull()?.message.orEmpty().take(120)
            val updated = _state.value.apiKeys.map {
                if (it.id == id) it.copy(lastError = err, lastUsedMs = System.currentTimeMillis()) else it
            }
            withContext(Dispatchers.IO) { keyStore.saveKeys(updated) }
            _state.update { it.copy(apiKeys = updated, isTestingKey = false) }
            showToast(if (res.isSuccess) "Verified · ${GoogleGeminiClient.displayNameFor(prefs.geminiModel)}" else "Failed: $err")
        }
    }

    fun refreshModelsFromGoogle() {
        viewModelScope.launch {
            val res = geminiClient.fetchAvailableModels()
            res.onSuccess { list ->
                if (list.isNotEmpty()) {
                    val merged = (GoogleGeminiClient.MODEL_CATALOG.map { it.id } + list).distinct()
                    _state.update { it.copy(availableModels = merged) }
                    showToast("Loaded ${list.size} Gemini models")
                }
            }.onFailure { err ->
                showToast(err.message ?: "Unable to fetch models")
            }
        }
    }

    // --- Privacy & Model preferences ---
    fun setPrivacyMode(mode: PrivacyMode) {
        prefs.privacyMode = mode
        prefs.syncPolicyFromSystemIntelligence = false
        _state.update { it.copy(privacyMode = mode, syncPolicyFromSi = false) }
    }

    fun setSyncPolicyFromSi(sync: Boolean) {
        prefs.syncPolicyFromSystemIntelligence = sync
        _state.update { it.copy(syncPolicyFromSi = sync) }
    }

    fun setApiKeyRoute(route: ApiKeyRoute) {
        prefs.apiKeyRoute = route
        _state.update { it.copy(apiKeyRoute = route) }
    }

    fun setGeminiModel(model: String) {
        prefs.geminiModel = model
        _state.update { it.copy(selectedModel = model, selectedThinking = prefs.getThinkingLevel(model)) }
    }

    fun setThinkingLevel(level: ThinkingLevel) {
        val model = _state.value.selectedModel
        prefs.setThinkingLevel(model, level)
        _state.update { it.copy(selectedThinking = level) }
    }

    fun setAllowCalendarInCloud(allow: Boolean) {
        prefs.allowCalendarInCloud = allow
        prefs.syncPolicyFromSystemIntelligence = false
        _state.update { it.copy(allowCalendarInCloud = allow, syncPolicyFromSi = false) }
    }

    fun setAllowNotifContactsInCloud(allow: Boolean) {
        prefs.allowNotifContactsInCloud = allow
        prefs.syncPolicyFromSystemIntelligence = false
        _state.update { it.copy(allowNotifContactsInCloud = allow, syncPolicyFromSi = false) }
    }

    fun setAllowPhotosFilesInCloud(allow: Boolean) {
        prefs.allowPhotosFilesInCloud = allow
        prefs.syncPolicyFromSystemIntelligence = false
        _state.update { it.copy(allowPhotosFilesInCloud = allow, syncPolicyFromSi = false) }
    }

    fun setAllowDevicesInCloud(allow: Boolean) {
        prefs.allowDevicesInCloud = allow
        _state.update { it.copy(allowDevicesInCloud = allow) }
    }

    fun setAllowMediaInCloud(allow: Boolean) {
        prefs.allowMediaInCloud = allow
        _state.update { it.copy(allowMediaInCloud = allow) }
    }

    fun setRedactPii(redact: Boolean) {
        prefs.redactPiiBeforeCloud = redact
        prefs.syncPolicyFromSystemIntelligence = false
        _state.update { it.copy(redactPiiBeforeCloud = redact, syncPolicyFromSi = false) }
    }

    fun setConfirmBeforeCloudSend(confirm: Boolean) {
        prefs.confirmBeforeCloudSend = confirm
        _state.update { it.copy(confirmBeforeCloudSend = confirm) }
    }

    fun setPreferPeerOffload(prefer: Boolean) {
        prefs.preferPeerOffloadForLocalAi = prefer
        _state.update { it.copy(preferPeerOffload = prefer) }
    }

    fun setSpeakReplies(speak: Boolean) {
        prefs.speakReplies = speak
        _state.update { it.copy(speakReplies = speak) }
    }

    fun setScreenPrivacyFlagSecure(secure: Boolean) {
        prefs.screenPrivacyFlagSecure = secure
        _state.update { it.copy(screenPrivacyFlagSecure = secure) }
    }

    fun setBiometricLock(enabled: Boolean) {
        prefs.biometricLockEnabled = enabled
        _state.update { it.copy(biometricLockEnabled = enabled) }
    }

    fun setNowBarLiveEnabled(enabled: Boolean) {
        prefs.nowBarLiveEnabled = enabled
        _state.update { it.copy(nowBarLiveEnabled = enabled) }
        if (enabled) {
            syncNowBarNotification()
            showToast("Jarvis Now Bar live notification enabled")
        } else {
            com.nessuno6.jarvis.JarvisLiveService.stop(ctx)
            showToast("Now Bar live notification turned off")
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.autoCheckUpdatesEnabled = enabled
        _state.update { it.copy(autoCheckUpdatesEnabled = enabled) }
        if (enabled) {
            GitHubUpdater.scheduleDailyUpdateCheck(ctx)
        } else {
            GitHubUpdater.cancelDailyUpdateCheck(ctx)
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_state.value.isCheckingUpdate) return
        viewModelScope.launch {
            _state.update { it.copy(isCheckingUpdate = true) }
            val res = GitHubUpdater.checkForUpdate(ctx)
            res.onSuccess { info ->
                _state.update { it.copy(updateInfo = info, isCheckingUpdate = false) }
                if (!silent) {
                    showToast(
                        if (info.hasUpdate) "Update v${info.latestVersion} available"
                        else "Jarvis v${info.currentVersion} is up to date",
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(isCheckingUpdate = false) }
                if (!silent) showToast(err.message ?: "Update check failed")
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val url = _state.value.updateInfo?.apkDownloadUrl
        if (url.isNullOrBlank()) {
            showToast("No APK asset attached to this release")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(updateDownloadProgress = 0.01f) }
            val res = GitHubUpdater.downloadAndInstallApk(ctx, url) { p ->
                _state.update { it.copy(updateDownloadProgress = p) }
            }
            _state.update { it.copy(updateDownloadProgress = null) }
            res.onFailure { err ->
                showToast(err.message ?: "Failed to download update")
            }
        }
    }

    fun syncNowBarNotification() {
        val st = _state.value
        if (!prefs.nowBarLiveEnabled) return
        val (status, detail, chip) = when {
            st.isListeningVoice -> Triple("Listening", "Speak to Jarvis...", "Listen")
            st.isThinking -> Triple("Thinking", "Processing privately...", "Think")
            st.isEphemeralSession -> Triple("Private", "Ephemeral session active", "Private")
            else -> Triple(st.privacyMode.shortLabel, "Tap to ask Jarvis", "Jarvis")
        }
        com.nessuno6.jarvis.JarvisLiveService.update(ctx, status, detail, chip)
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                db.wipeAllData()
                keyStore.clearAllKeys()
                prefs.resetPrivacyDefaults()
            }
            val newId = UUID.randomUUID().toString()
            _state.update {
                it.copy(
                    activeSessionId = newId,
                    isEphemeralSession = false,
                    sessions = emptyList(),
                    messages = emptyList(),
                    auditLog = emptyList(),
                    apiKeys = emptyList(),
                    privacyMode = PrivacyMode.PRIVATE_HYBRID,
                    allowCalendarInCloud = false,
                    allowNotifContactsInCloud = false,
                    allowPhotosFilesInCloud = false,
                    allowDevicesInCloud = false,
                    redactPiiBeforeCloud = true,
                    confirmBeforeCloudSend = false,
                )
            }
            showToast("Wiped all local chats, audit logs, and encrypted keys")
        }
    }
}
