package com.nessuno6.jarvis.ai

import android.content.Context
import com.nessuno6.jarvis.apps.BesDevicesBridge
import com.nessuno6.jarvis.apps.EcosystemAppHub
import com.nessuno6.jarvis.apps.SystemIntelligenceBridge
import com.nessuno6.jarvis.data.ApiKeyRoute
import com.nessuno6.jarvis.data.BesDeviceBattery
import com.nessuno6.jarvis.data.JarvisAction
import com.nessuno6.jarvis.data.JarvisActionType
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.data.JarvisPreferences
import com.nessuno6.jarvis.data.MediaPick
import com.nessuno6.jarvis.data.PrivacyAuditEntry
import com.nessuno6.jarvis.data.SiAiConfig
import com.nessuno6.jarvis.data.SiIndexedItem
import com.nessuno6.jarvis.privacy.JarvisPrivacyEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

/**
 * End-to-end privacy-enforced orchestrator for Jarvis.
 * Coordinates narrow on-device context retrieval across System Intelligence, BES, My Collection,
 * and NowBrief, enforces the user's strict privacy firewall, and routes inference cleanly between
 * on-device local AI and Google Gemini API (with store=false + PII redaction).
 */
class JarvisOrchestrator(
    private val context: Context,
    private val prefs: JarvisPreferences,
    private val geminiClient: GoogleGeminiClient,
    private val siBridge: SystemIntelligenceBridge,
    private val besBridge: BesDevicesBridge,
) {

    sealed interface AskResult {
        data class Completed(
            val assistantMessage: JarvisMessage,
            val auditEntry: PrivacyAuditEntry,
        ) : AskResult

        data class NeedsCloudConfirmation(
            val targetModel: String,
            val routeLabel: String,
            val sharedSources: List<String>,
            val redactedCount: Int,
            val redactedPreview: String,
            val prepared: PreparedCloudTurn,
        ) : AskResult
    }

    data class PreparedCloudTurn(
        val sessionId: String,
        val rawQuestion: String,
        val systemInstruction: String,
        val userPayload: String,
        val plan: JarvisPrivacyEngine.ScopedContextPlan,
        val useDirectGoogle: Boolean,
        val targetModelDisplay: String,
        val redactedCount: Int,
        val sharedSources: List<String>,
    )

    suspend fun resolveEffectivePolicy(siConfig: SiAiConfig?): JarvisPrivacyEngine.EffectivePrivacyPolicy {
        return if (siConfig != null && prefs.syncPolicyFromSystemIntelligence) {
            JarvisPrivacyEngine.EffectivePrivacyPolicy(
                mode = siConfig.privacyMode,
                allowCalendarInCloud = siConfig.allowCalendarInCloud,
                allowNotifContactsInCloud = siConfig.allowNotifContactsInCloud,
                allowPhotosFilesInCloud = siConfig.allowPhotosFilesInCloud,
                allowDevicesInCloud = prefs.allowDevicesInCloud,
                allowMediaInCloud = prefs.allowMediaInCloud,
                redactPiiBeforeCloud = siConfig.redactPii,
                confirmBeforeCloudSend = siConfig.confirmBeforeSend || prefs.confirmBeforeCloudSend,
            )
        } else {
            JarvisPrivacyEngine.EffectivePrivacyPolicy(
                mode = prefs.privacyMode,
                allowCalendarInCloud = prefs.allowCalendarInCloud,
                allowNotifContactsInCloud = prefs.allowNotifContactsInCloud,
                allowPhotosFilesInCloud = prefs.allowPhotosFilesInCloud,
                allowDevicesInCloud = prefs.allowDevicesInCloud,
                allowMediaInCloud = prefs.allowMediaInCloud,
                redactPiiBeforeCloud = prefs.redactPiiBeforeCloud,
                confirmBeforeCloudSend = prefs.confirmBeforeCloudSend,
            )
        }
    }

    suspend fun ask(
        sessionId: String,
        question: String,
        history: List<JarvisMessage>,
        forceOnDevice: Boolean = false,
    ): AskResult = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val scope = JarvisPrivacyEngine.analyzeQuery(question, nowMs)
        val siConfig = siBridge.fetchAiConfig()
        val policy = resolveEffectivePolicy(siConfig)

        // 1. Narrow on-device context retrieval — ONLY query what the user actually asked about!
        val matchedSi = fetchScopedSiItems(scope)
        val matchedDevices = if (scope.isDevicesBatteryIntent) {
            besBridge.fetchPairedDevices(userConsentGranted = prefs.besConsentGranted).devices
        } else {
            emptyList()
        }
        val matchedMedia = if (scope.isMediaIntent) {
            siBridge.fetchMediaPicks()
        } else {
            emptyList()
        }

        // 2. Determine available Google Gemini route
        val directAvailable = geminiClient.hasEnabledKeys()
        val siBrokerAvailable = siConfig?.hasApiKeys == true
        val useDirectGoogle = when (prefs.apiKeyRoute) {
            ApiKeyRoute.DIRECT_GOOGLE_KEY -> directAvailable
            ApiKeyRoute.SYSTEM_INTELLIGENCE_BROKER -> false
            ApiKeyRoute.AUTO -> directAvailable
        }
        val hasCloudApi = when (prefs.apiKeyRoute) {
            ApiKeyRoute.DIRECT_GOOGLE_KEY -> directAvailable
            ApiKeyRoute.SYSTEM_INTELLIGENCE_BROKER -> siBrokerAvailable
            ApiKeyRoute.AUTO -> directAvailable || siBrokerAvailable
        }

        val plan = JarvisPrivacyEngine.buildContextPlan(
            scope = scope,
            matchedSi = matchedSi,
            matchedDevices = matchedDevices,
            matchedMedia = matchedMedia,
            policy = policy,
            hasCloudApiAvailable = hasCloudApi && !forceOnDevice,
        )

        // 3. Strictly on-device path when privacy firewall blocks cloud or no key is configured
        if (plan.shouldAnswerStrictlyOnDevice || forceOnDevice) {
            return@withContext executeOnDeviceTurn(sessionId, question, plan)
        }

        // 4. Cloud path: apply PII redaction & isolate private conversation history
        var totalRedactions = 0
        fun sanitize(raw: String, maxLen: Int): String {
            val clipped = raw.take(maxLen)
            if (!policy.redactPiiBeforeCloud) return clipped
            val r = JarvisPrivacyEngine.redactForCloud(clipped)
            totalRedactions += r.redactionCount
            return r.text
        }

        val safeHistory = JarvisPrivacyEngine.filterCloudSafeHistory(history, maxTurns = 6)
        val historyBlock = safeHistory.joinToString("\n") { msg ->
            "${if (msg.isUser) "User" else "Jarvis"}: ${sanitize(msg.text, 280)}"
        }

        val contextLines = buildList {
            plan.cloudSiItems.take(6).forEach { si ->
                val detail = si.shortDescription.ifBlank { si.subtitle.ifBlank { si.bodyText.take(180) } }
                add("[${si.type}] ${sanitize(si.title, 100)} — ${sanitize(detail, 200)}")
            }
            plan.cloudDevices.forEach { d ->
                val state = if (d.charging) "charging" else "on battery"
                add("[DEVICE] ${sanitize(d.deviceName, 60)}: ${d.percent}% ($state)")
            }
            plan.cloudMedia.forEach { m ->
                add("[${m.source}] ${sanitize(m.title, 100)} — ${sanitize(m.subtitle, 80)}")
            }
        }

        val sanitizedQuestion = sanitize(question, 2000)

        val systemInstruction = """
            You are Jarvis, a concise, capable, privacy-first personal Android assistant running on a Samsung Galaxy device.
            You are linked with the user's apps: System Intelligence, My Collection, NowBrief, Better Ecosystem Services, Spotlight, Photo Guesser, OpenNudge, ChromaRef, Samsung Notes, Calendar, Clock, and Spotify.
            Only minimal, pre-filtered, PII-redacted snippets are shared with you when allowed by the user's privacy rules. Never fabricate personal data that was not provided.
            Return ONLY valid JSON matching this exact schema:
            {
              "answer": "Clear, helpful, conversational answer in plain text",
              "actions": [
                {
                  "type": "OPEN_APP | SAVE_TO_MY_COLLECTION | SAVE_TO_SAMSUNG_NOTES | ADD_CALENDAR_EVENT | PROPOSE_SI_ACTION | SET_ALARM | SET_TIMER | OPEN_NOW_BRIEF | OPEN_URL | OPEN_MAPS | CALL_PHONE | SEND_EMAIL | PLAY_SPOTIFY | COPY_TEXT",
                  "label": "Short button label (2-5 words)",
                  "value": "App name, title, URL, address, alarm HH:mm, timer duration, or text to copy",
                  "extra": "Optional body text for notes/collection, ISO date YYYY-MM-DD HH:mm for calendar, or alarm label"
                }
              ]
            }
            Only include actions that directly help the user complete what they asked. If no app action is needed, return an empty actions array.
        """.trimIndent()

        val userPayload = buildString {
            if (historyBlock.isNotBlank()) {
                appendLine("Recent cloud-safe conversation:")
                appendLine(historyBlock)
                appendLine()
            }
            if (contextLines.isNotEmpty()) {
                appendLine("Allowed device context (pre-filtered & redacted):")
                contextLines.forEach { appendLine("- $it") }
                appendLine()
            }
            appendLine("User request:")
            append(sanitizedQuestion)
        }

        val targetModelDisplay = if (useDirectGoogle) {
            GoogleGeminiClient.displayNameFor(prefs.geminiModel)
        } else {
            siConfig?.geminiModelDisplay?.ifBlank { "Gemini" } ?: "Gemini"
        }
        val routeLabel = if (useDirectGoogle) {
            "Google Gemini Interactions API (store=false)"
        } else {
            "System Intelligence Encrypted Broker"
        }
        val sharedSources = plan.cloudSharedSourceLabels

        val prepared = PreparedCloudTurn(
            sessionId = sessionId,
            rawQuestion = question,
            systemInstruction = systemInstruction,
            userPayload = userPayload,
            plan = plan,
            useDirectGoogle = useDirectGoogle,
            targetModelDisplay = targetModelDisplay,
            redactedCount = totalRedactions,
            sharedSources = sharedSources,
        )

        if (policy.confirmBeforeCloudSend) {
            return@withContext AskResult.NeedsCloudConfirmation(
                targetModel = targetModelDisplay,
                routeLabel = routeLabel,
                sharedSources = sharedSources,
                redactedCount = totalRedactions,
                redactedPreview = userPayload.take(1000),
                prepared = prepared,
            )
        }

        executePreparedCloudTurn(prepared)
    }

    suspend fun executePreparedCloudTurn(prepared: PreparedCloudTurn): AskResult.Completed =
        withContext(Dispatchers.IO) {
            val apiResult = if (prepared.useDirectGoogle) {
                geminiClient.generateReply(
                    systemInstruction = prepared.systemInstruction,
                    input = prepared.userPayload,
                    maxOutputTokens = 2048,
                )
            } else {
                val combinedPrompt = "${prepared.systemInstruction}\n\n${prepared.userPayload}"
                siBridge.runCloudGeminiBroker(combinedPrompt, maxOutputTokens = 2048)
            }

            if (apiResult.isFailure) {
                // Privacy-safe fallback: if cloud fails, try local AI on-device before showing error
                val errMsg = apiResult.exceptionOrNull()?.message.orEmpty().ifBlank { "Cloud request failed" }
                val localAttempt = siBridge.runLocalLlm(
                    system = "You are Jarvis, an on-device privacy-first assistant. Answer concisely in plain text.",
                    prompt = prepared.rawQuestion,
                    preferPeerOffload = prefs.preferPeerOffloadForLocalAi,
                )
                if (localAttempt.isSuccess) {
                    val (reply, localModel) = localAttempt.getOrThrow()
                    val clean = stripThinkTags(reply)
                    val actions = deriveDeterministicActions(prepared.plan, clean)
                    val msg = JarvisMessage(
                        id = UUID.randomUUID().toString(),
                        sessionId = prepared.sessionId,
                        isUser = false,
                        text = clean,
                        isPrivateOnDevice = true,
                        engineLabel = "$localModel (fallback)",
                        privacyBadge = "On-device fallback · Cloud error: ${errMsg.take(48)}",
                        actions = actions,
                    )
                    val audit = PrivacyAuditEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMs = msg.timestampMs,
                        destination = "On-device fallback",
                        engineLabel = localModel,
                        isOnDevice = true,
                        sharedSources = emptyList(),
                        redactedCount = 0,
                        preview = "Fallback after cloud error: ${errMsg.take(120)}",
                    )
                    return@withContext AskResult.Completed(msg, audit)
                }

                val failMsg = JarvisMessage(
                    id = UUID.randomUUID().toString(),
                    sessionId = prepared.sessionId,
                    isUser = false,
                    text = "I couldn't reach Google Gemini ($errMsg). Check your API key in the Privacy tab or connect System Intelligence for on-device AI.",
                    isPrivateOnDevice = true,
                    engineLabel = "Error",
                    privacyBadge = "Not sent · No data retained",
                )
                val audit = PrivacyAuditEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = failMsg.timestampMs,
                    destination = "Failed",
                    engineLabel = prepared.targetModelDisplay,
                    isOnDevice = true,
                    sharedSources = emptyList(),
                    redactedCount = prepared.redactedCount,
                    preview = errMsg.take(160),
                )
                return@withContext AskResult.Completed(failMsg, audit)
            }

            val (rawText, engineLabel) = apiResult.getOrThrow()
            val (parsedAnswer, parsedActions) = parseAssistantJson(rawText)
            val finalActions = (parsedActions + deriveDeterministicActions(prepared.plan, parsedAnswer))
                .distinctBy { it.type to it.value }
                .take(5)

            val badge = buildString {
                append("Cloud · $engineLabel · store=false")
                if (prepared.redactedCount > 0) append(" · ${prepared.redactedCount} PII redacted")
                if (prepared.sharedSources.isEmpty()) append(" · 0 personal sources")
                else append(" · ${prepared.sharedSources.joinToString(", ")}")
            }

            val msg = JarvisMessage(
                id = UUID.randomUUID().toString(),
                sessionId = prepared.sessionId,
                isUser = false,
                text = parsedAnswer,
                isPrivateOnDevice = false,
                engineLabel = engineLabel,
                privacyBadge = badge,
                redactedCount = prepared.redactedCount,
                sharedSources = prepared.sharedSources,
                actions = finalActions,
                auditPayloadPreview = prepared.userPayload.take(1000),
            )
            val audit = PrivacyAuditEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = msg.timestampMs,
                destination = if (prepared.useDirectGoogle) "Google Gemini (store=false)" else "System Intelligence Broker",
                engineLabel = engineLabel,
                isOnDevice = false,
                sharedSources = prepared.sharedSources,
                redactedCount = prepared.redactedCount,
                preview = prepared.userPayload.take(260),
            )
            AskResult.Completed(msg, audit)
        }

    suspend fun executeOnDeviceTurn(
        sessionId: String,
        question: String,
        plan: JarvisPrivacyEngine.ScopedContextPlan,
    ): AskResult.Completed = withContext(Dispatchers.IO) {
        val localContext = buildString {
            if (plan.matchedSiItems.isNotEmpty()) {
                appendLine("On-device matched records:")
                plan.matchedSiItems.take(6).forEach { si ->
                    val detail = si.shortDescription.ifBlank { si.subtitle.ifBlank { si.bodyText.take(160) } }
                    appendLine("- [${si.type}] ${si.title}: $detail")
                }
            }
            if (plan.matchedDevices.isNotEmpty()) {
                appendLine("Connected devices (BES):")
                plan.matchedDevices.forEach { d ->
                    val state = if (d.charging) "charging" else "on battery"
                    appendLine("- ${d.deviceName}: ${d.percent}% ($state)")
                }
            }
            if (plan.matchedMedia.isNotEmpty()) {
                appendLine("Media picks:")
                plan.matchedMedia.take(3).forEach { m ->
                    appendLine("- [${m.source}] ${m.title} — ${m.subtitle}")
                }
            }
        }

        val llmRes = siBridge.runLocalLlm(
            system = "You are Jarvis, a concise privacy-first Android assistant running strictly on-device. Answer directly using only the provided on-device context when referencing personal info.",
            prompt = if (localContext.isNotBlank()) "$localContext\nUser question: $question" else question,
            preferPeerOffload = prefs.preferPeerOffloadForLocalAi,
        )

        val (answerText, engineLabel) = if (llmRes.isSuccess) {
            val (raw, model) = llmRes.getOrThrow()
            stripThinkTags(raw) to model
        } else {
            val deterministic = JarvisPrivacyEngine.buildDeterministicOnDeviceAnswer(
                scope = plan.scope,
                siItems = plan.matchedSiItems,
                devices = plan.matchedDevices,
                media = plan.matchedMedia,
            )
            deterministic to "On-device rules"
        }

        val actions = deriveDeterministicActions(plan, answerText)
        val badge = buildString {
            append("On-device · $engineLabel")
            if (plan.blockedReason.isNotBlank()) append(" · ${plan.blockedReason}")
        }

        val msg = JarvisMessage(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            isUser = false,
            text = answerText,
            isPrivateOnDevice = true,
            engineLabel = engineLabel,
            privacyBadge = badge,
            actions = actions,
            auditPayloadPreview = "Strictly on-device (0 bytes sent to cloud).\nReason: ${plan.blockedReason.ifBlank { "Local processing" }}",
        )
        val audit = PrivacyAuditEntry(
            id = UUID.randomUUID().toString(),
            timestampMs = msg.timestampMs,
            destination = "Strictly on-device",
            engineLabel = engineLabel,
            isOnDevice = true,
            sharedSources = emptyList(),
            redactedCount = 0,
            preview = plan.blockedReason.ifBlank { "Processed locally with zero cloud transmission" },
        )
        AskResult.Completed(msg, audit)
    }

    private suspend fun fetchScopedSiItems(scope: JarvisPrivacyEngine.QueryScope): List<SiIndexedItem> {
        if (!siBridge.isInstalled() || !siBridge.hasRuntimePermission()) return emptyList()
        val rawHits = mutableListOf<SiIndexedItem>()

        if (scope.isCalendarIntent) {
            if (scope.keywords.isNotEmpty() || scope.dateHintToken != null) {
                rawHits += siBridge.search(scope.narrowSearchQuery, type = "CALENDAR", semantic = true, limit = 12)
            }
            if (rawHits.isEmpty() && scope.dateWindow != null) {
                rawHits += siBridge.fetchRecentByType("CALENDAR", limit = 20)
            }
        }
        if (scope.isNotificationContactIntent) {
            if (scope.keywords.isNotEmpty()) {
                rawHits += siBridge.search(scope.narrowSearchQuery, type = "NOTIFICATION", semantic = true, limit = 8)
                rawHits += siBridge.search(scope.narrowSearchQuery, type = "CONTACT", semantic = false, limit = 8)
            } else {
                rawHits += siBridge.fetchRecentByType("NOTIFICATION", limit = 8)
            }
        }
        if (scope.isFilesPhotosIntent && scope.keywords.isNotEmpty()) {
            rawHits += siBridge.search(scope.narrowSearchQuery, type = null, semantic = true, limit = 10)
        }
        if (scope.isNowBriefIntent) {
            rawHits += siBridge.fetchRecentByType("CALENDAR", limit = 8)
            rawHits += siBridge.fetchRecentByType("NOTIFICATION", limit = 6)
        }

        return JarvisPrivacyEngine.filterSiHits(rawHits.distinctBy { it.id }, scope)
    }

    private fun deriveDeterministicActions(
        plan: JarvisPrivacyEngine.ScopedContextPlan,
        answerText: String,
    ): List<JarvisAction> {
        val actions = mutableListOf<JarvisAction>()
        val lower = plan.scope.rawQuestion.lowercase()

        if (plan.scope.isNowBriefIntent && EcosystemAppHub.isInstalled(context, EcosystemAppHub.PKG_NOW_BRIEF)) {
            actions += JarvisAction(
                type = JarvisActionType.OPEN_NOW_BRIEF,
                label = "Open NowBrief",
                value = EcosystemAppHub.PKG_NOW_BRIEF,
            )
        }
        if (plan.scope.isDevicesBatteryIntent && EcosystemAppHub.isInstalled(context, EcosystemAppHub.PKG_BES)) {
            actions += JarvisAction(
                type = JarvisActionType.OPEN_APP,
                label = "Open BES",
                value = EcosystemAppHub.PKG_BES,
            )
        }
        plan.matchedMedia.firstOrNull()?.let { pick ->
            if (pick.source.equals("Spotify", true) && pick.url.isNotBlank()) {
                actions += JarvisAction(
                    type = JarvisActionType.PLAY_SPOTIFY,
                    label = "Play on Spotify",
                    value = pick.url,
                )
            } else if (pick.url.isNotBlank()) {
                actions += JarvisAction(
                    type = JarvisActionType.OPEN_URL,
                    label = "Open on ${pick.source}",
                    value = pick.url,
                )
            }
        }
        if (lower.startsWith("open ") && lower.length in 6..40) {
            val target = plan.scope.rawQuestion.substring(5).trim()
            if (target.isNotBlank()) {
                actions += JarvisAction(
                    type = JarvisActionType.OPEN_APP,
                    label = "Open $target",
                    value = target,
                )
            }
        }
        if (answerText.length >= 60 && EcosystemAppHub.isInstalled(context, EcosystemAppHub.PKG_MY_COLLECTION)) {
            actions += JarvisAction(
                type = JarvisActionType.SAVE_TO_MY_COLLECTION,
                label = "Save to My Collection",
                value = plan.scope.rawQuestion.take(60),
                extra = answerText,
            )
        }
        return actions
    }

    private fun parseAssistantJson(rawText: String): Pair<String, List<JarvisAction>> {
        val cleaned = stripCodeFence(stripThinkTags(rawText))
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val slice = cleaned.substring(start, end + 1)
            val parsed = runCatching {
                val obj = JSONObject(slice)
                val answer = obj.optString("answer").trim()
                val actions = mutableListOf<JarvisAction>()
                obj.optJSONArray("actions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val aObj = arr.optJSONObject(i) ?: continue
                        val rawType = aObj.optString("type").trim().uppercase()
                        val type = runCatching { JarvisActionType.valueOf(rawType) }.getOrNull() ?: continue
                        val value = aObj.optString("value").trim()
                        if (value.isBlank()) continue
                        val label = aObj.optString("label").trim().ifBlank { defaultActionLabel(type) }
                        val extra = aObj.optString("extra").trim()
                        actions += JarvisAction(type = type, label = label, value = value, extra = extra)
                    }
                }
                if (answer.isNotBlank()) answer to actions else null
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return cleaned to emptyList()
    }

    private fun defaultActionLabel(type: JarvisActionType): String = when (type) {
        JarvisActionType.OPEN_APP -> "Open app"
        JarvisActionType.SAVE_TO_MY_COLLECTION -> "Save to My Collection"
        JarvisActionType.SAVE_TO_SAMSUNG_NOTES -> "Save to Notes"
        JarvisActionType.ADD_CALENDAR_EVENT -> "Add to Calendar"
        JarvisActionType.PROPOSE_SI_ACTION -> "Queue in SI"
        JarvisActionType.SET_ALARM -> "Set alarm"
        JarvisActionType.SET_TIMER -> "Set timer"
        JarvisActionType.OPEN_NOW_BRIEF -> "Open NowBrief"
        JarvisActionType.OPEN_URL -> "Open link"
        JarvisActionType.OPEN_MAPS -> "Open Maps"
        JarvisActionType.CALL_PHONE -> "Call"
        JarvisActionType.SEND_EMAIL -> "Send email"
        JarvisActionType.PLAY_SPOTIFY -> "Play on Spotify"
        JarvisActionType.COPY_TEXT -> "Copy"
    }

    private fun stripThinkTags(raw: String): String =
        raw.replace(Regex("<think>[\\s\\S]*?</think>"), "").trim()

    private fun stripCodeFence(raw: String): String {
        val t = raw.trim()
        if (!t.startsWith("```")) return t
        val nl = t.indexOf('\n')
        val body = if (nl >= 0) t.substring(nl + 1) else t.removePrefix("```")
        return body.removeSuffix("```").trim()
    }
}
