package com.nessuno6.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nessuno6.jarvis.R
import com.nessuno6.jarvis.ai.GoogleGeminiClient
import com.nessuno6.jarvis.data.ApiKeyRoute
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.data.ThinkingLevel
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiAction
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiCardGroup
import com.nessuno6.jarvis.oneui.OneUiChip
import com.nessuno6.jarvis.oneui.OneUiGray
import com.nessuno6.jarvis.oneui.OneUiHeroScaffold
import com.nessuno6.jarvis.oneui.OneUiListRow
import com.nessuno6.jarvis.oneui.OneUiSectionLabel
import com.nessuno6.jarvis.oneui.OneUiShapes
import com.nessuno6.jarvis.oneui.OneUiTextButton
import com.nessuno6.jarvis.oneui.RecoilKind
import com.nessuno6.jarvis.oneui.recoilClickable
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PrivacyVaultScreen(
    state: JarvisUiState,
    vm: JarvisViewModel,
    isExpanded: Boolean,
    hazeState: HazeState,
    bottomBar: (@Composable (Modifier) -> Unit)?,
) {
    val c = OneUi.colors
    var showAddKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showWipeConfirm by rememberSaveable { mutableStateOf(false) }

    val enabledKeys = state.apiKeys.count { it.enabled }
    val subtitle = buildString {
        append(state.privacyMode.label)
        append(" · ")
        append(if (enabledKeys > 0) "$enabledKeys Google key(s) encrypted" else "No local key yet")
    }

    OneUiHeroScaffold(
        title = "Privacy & Google API",
        subtitle = subtitle,
        actions = listOf(
            OneUiAction(
                // ONEUI-FALLBACK: add
                icon = painterResource(R.drawable.jrv_ic_add),
                label = "Add Google API key",
                onClick = { showAddKeyDialog = true },
            ),
            OneUiAction(
                // ONEUI-FALLBACK: delete
                icon = painterResource(R.drawable.jrv_ic_trash),
                label = "Wipe all data",
                onClick = { showWipeConfirm = true },
            ),
        ),
        // ONEUI-FALLBACK: expand_less
        upIcon = painterResource(R.drawable.jrv_ic_chevron_up),
        hazeState = hazeState,
        bottomBar = bottomBar,
    ) {
        if (isExpanded) {
            item(key = "privacy-expanded-grid") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        PrivacyPolicySection(state, vm)
                    }
                    Column(Modifier.weight(1f)) {
                        GoogleApiVaultSection(state, vm, onAddKey = { showAddKeyDialog = true })
                    }
                }
            }
        } else {
            item(key = "privacy-policy-section") {
                PrivacyPolicySection(state, vm)
            }
            item(key = "google-api-section") {
                GoogleApiVaultSection(state, vm, onAddKey = { showAddKeyDialog = true })
            }
        }

        // Security & Voice
        item(key = "security-label") { OneUiSectionLabel("Device Security & Voice") }
        item(key = "security-card") {
            OneUiCardGroup {
                PrivacySwitchRow(
                    title = "Screen privacy (FLAG_SECURE)",
                    summary = "Blocks screenshots, screen recording, and recents previews across all Jarvis tabs.",
                    checked = state.screenPrivacyFlagSecure,
                    onCheckedChange = vm::setScreenPrivacyFlagSecure,
                )
                PrivacySwitchRow(
                    title = "Biometric app lock",
                    summary = "Require fingerprint, face, or PIN whenever returning to Jarvis.",
                    checked = state.biometricLockEnabled,
                    onCheckedChange = vm::setBiometricLock,
                )
                PrivacySwitchRow(
                    title = "BES charging peer offload",
                    summary = "Prefer your charging paired tablet or Windows PC GPU for private local AI.",
                    checked = state.preferPeerOffload,
                    onCheckedChange = vm::setPreferPeerOffload,
                )
                PrivacySwitchRow(
                    title = "Speak replies aloud (on-device TTS)",
                    summary = "Reads Jarvis answers using Android's offline TextToSpeech engine.",
                    checked = state.speakReplies,
                    showDivider = false,
                    onCheckedChange = vm::setSpeakReplies,
                )
            }
        }

        // Live Audit Log
        item(key = "audit-label") { OneUiSectionLabel("Local Privacy Audit Log (${state.auditLog.size})") }
        item(key = "audit-card") {
            OneUiCardGroup {
                if (state.auditLog.isEmpty()) {
                    OneUiListRow(
                        title = "No requests recorded yet",
                        summary = "Every on-device and Google API turn is logged locally with destination, redactions, and attached sources.",
                        leadingIcon = painterResource(R.drawable.oui_ic_info),
                        showDivider = false,
                    )
                } else {
                    val fmt = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())
                    state.auditLog.take(10).forEachIndexed { idx, entry ->
                        OneUiListRow(
                            title = "${entry.destination} · ${entry.engineLabel}",
                            value = buildString {
                                append(fmt.format(Date(entry.timestampMs)))
                                if (entry.redactedCount > 0) append(" · ${entry.redactedCount} PII redacted")
                                if (entry.sharedSources.isNotEmpty()) append(" · ${entry.sharedSources.joinToString(", ")}")
                            },
                            summary = entry.preview,
                            leadingIcon = painterResource(
                                if (entry.isOnDevice) R.drawable.jrv_ic_lock else R.drawable.oui_tw_ic_ai_assistant,
                            ),
                            showDivider = idx < state.auditLog.take(10).lastIndex,
                        )
                    }
                }
            }
        }

        // Danger zone: Wipe
        item(key = "wipe-section") {
            Spacer(Modifier.height(16.dp))
            OneUiCardGroup {
                OneUiListRow(
                    title = "Wipe all local chats, logs & keys",
                    summary = "Permanently erases local SQLite history, audit log, and Keystore-encrypted API keys.",
                    // ONEUI-FALLBACK: delete
                    leadingIcon = painterResource(R.drawable.jrv_ic_trash),
                    leadingCircleColor = c.negative,
                    showDivider = false,
                    onClick = { showWipeConfirm = true },
                )
            }
        }
    }

    if (showAddKeyDialog) {
        AddGoogleApiKeyDialog(
            isTesting = state.isTestingKey,
            onDismiss = { showAddKeyDialog = false },
            onSave = { label, key ->
                vm.addApiKey(label, key, testFirst = true)
                showAddKeyDialog = false
            },
        )
    }

    if (showWipeConfirm) {
        Dialog(onDismissRequest = { showWipeConfirm = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(OneUiShapes.Panel)
                    .background(c.surface)
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Wipe all Jarvis data?", style = OneUi.type.sectionHeader, color = c.onSurface)
                Text(
                    "This deletes all local conversations, the privacy audit log, and every stored Google Gemini API key from Android Keystore.",
                    style = OneUi.type.body,
                    color = c.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OneUiTextButton("Cancel") { showWipeConfirm = false }
                    OneUiCapsuleButton("Wipe everything") {
                        vm.wipeAllLocalData()
                        showWipeConfirm = false
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyPolicySection(state: JarvisUiState, vm: JarvisViewModel) {
    val c = OneUi.colors
    OneUiSectionLabel("Strict Privacy Firewall")
    OneUiCardGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PrivacyMode.entries.forEach { mode ->
                    OneUiChip(
                        text = mode.shortLabel,
                        selected = state.privacyMode == mode,
                        onClick = { vm.setPrivacyMode(mode) },
                    )
                }
            }
            Text(
                text = state.privacyMode.summary,
                style = OneUi.type.listSecondary,
                color = c.onSurfaceVariant,
            )
        }
        PrivacySwitchRow(
            title = "Sync policy from System Intelligence",
            summary = if (state.siAiConfig != null) {
                "Linked · Mirroring System Intelligence (${state.siAiConfig.privacyMode.label})"
            } else {
                "Connect System Intelligence to mirror global privacy rules automatically"
            },
            checked = state.syncPolicyFromSi,
            onCheckedChange = vm::setSyncPolicyFromSi,
        )
        PrivacySwitchRow(
            title = "On-device PII redaction",
            summary = "Automatically strips emails, phone numbers, IBANs, 12-20 digit IDs, and local paths before any cloud call.",
            checked = state.redactPiiBeforeCloud,
            onCheckedChange = vm::setRedactPii,
        )
        PrivacySwitchRow(
            title = "Inspect & confirm before cloud send",
            summary = "Shows the exact redacted prompt & attached sources before sending anything to Google.",
            checked = state.confirmBeforeCloudSend,
            showDivider = false,
            onCheckedChange = vm::setConfirmBeforeCloudSend,
        )
    }

    OneUiSectionLabel("Per-Source Cloud Gates (Default-Deny)")
    OneUiCardGroup {
        PrivacySwitchRow(
            title = "Calendar events",
            summary = "OFF keeps calendar queries strictly on-device (never dumps full calendar).",
            checked = state.allowCalendarInCloud,
            onCheckedChange = vm::setAllowCalendarInCloud,
        )
        PrivacySwitchRow(
            title = "Notifications & contacts",
            summary = "OFF keeps incoming chats and contact info strictly on-device.",
            checked = state.allowNotifContactsInCloud,
            onCheckedChange = vm::setAllowNotifContactsInCloud,
        )
        PrivacySwitchRow(
            title = "Photos, screenshots & files",
            summary = "OFF keeps indexed local documents and media strictly on-device.",
            checked = state.allowPhotosFilesInCloud,
            onCheckedChange = vm::setAllowPhotosFilesInCloud,
        )
        PrivacySwitchRow(
            title = "Connected BES devices & batteries",
            summary = "OFF keeps paired device telemetry strictly on-device.",
            checked = state.allowDevicesInCloud,
            onCheckedChange = vm::setAllowDevicesInCloud,
        )
        PrivacySwitchRow(
            title = "Spotify & YouTube media picks",
            summary = "Allows sharing personalized song/video titles when asked.",
            checked = state.allowMediaInCloud,
            showDivider = false,
            onCheckedChange = vm::setAllowMediaInCloud,
        )
    }
}

@Composable
private fun GoogleApiVaultSection(
    state: JarvisUiState,
    vm: JarvisViewModel,
    onAddKey: () -> Unit,
) {
    val c = OneUi.colors
    OneUiSectionLabel("Google Gemini API Key Vault")
    OneUiCardGroup {
        OneUiListRow(
            title = "Zero server-side retention",
            value = "Interactions API · store=false · HTTPS-only",
            summary = "Direct Google API keys are encrypted with Android Keystore AES-256-GCM and excluded from cloud backups.",
            leadingIcon = painterResource(R.drawable.oui_ic_category_security_privacy),
            showDivider = true,
        )

        // Route selection
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Key routing", style = OneUi.type.sectionLabel, color = c.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ApiKeyRoute.entries.forEach { route ->
                    OneUiChip(
                        text = when (route) {
                            ApiKeyRoute.AUTO -> "Auto"
                            ApiKeyRoute.DIRECT_GOOGLE_KEY -> "Jarvis Vault"
                            ApiKeyRoute.SYSTEM_INTELLIGENCE_BROKER -> "SI Broker"
                        },
                        selected = state.apiKeyRoute == route,
                        onClick = { vm.setApiKeyRoute(route) },
                    )
                }
            }
            Text(state.apiKeyRoute.summary, style = OneUi.type.caption, color = c.onSurfaceVariant)
        }

        // Stored keys list
        state.apiKeys.forEach { entry ->
            OneUiListRow(
                title = entry.label,
                value = entry.maskedKey(),
                summary = entry.lastError.ifBlank { if (entry.enabled) "Active · AES-256-GCM encrypted" else "Paused" },
                // ONEUI-FALLBACK: key
                leadingIcon = painterResource(R.drawable.jrv_ic_key),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OneUiTextButton("Test") { vm.testExistingKey(entry.id) }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .recoilClickable(RecoilKind.Button, CircleShape) { vm.deleteApiKey(entry.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                // ONEUI-FALLBACK: delete
                                painterResource(R.drawable.jrv_ic_trash),
                                contentDescription = "Remove key",
                                tint = c.negative,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                onClick = { vm.toggleApiKey(entry.id) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OneUiCapsuleButton(text = "Add Google API key", onClick = onAddKey)
            if (state.apiKeys.any { it.enabled }) {
                OneUiTextButton("Fetch models", onClick = vm::refreshModelsFromGoogle)
            }
        }
    }

    OneUiSectionLabel("Gemini Model & Thinking")
    OneUiCardGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Active model: ${GoogleGeminiClient.displayNameFor(state.selectedModel)}",
                style = OneUi.type.listPrimary,
                color = c.onSurface,
                fontWeight = FontWeight.Medium,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.availableModels.forEach { modelId ->
                    OneUiChip(
                        text = GoogleGeminiClient.displayNameFor(modelId),
                        selected = state.selectedModel == modelId,
                        onClick = { vm.setGeminiModel(modelId) },
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("Thinking level", style = OneUi.type.sectionLabel, color = c.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ThinkingLevel.entries.forEach { lvl ->
                    OneUiChip(
                        text = lvl.label,
                        selected = state.selectedThinking == lvl,
                        onClick = { vm.setThinkingLevel(lvl) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacySwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    showDivider: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = OneUi.colors
    OneUiListRow(
        title = title,
        summary = summary,
        showDivider = showDivider,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OneUiGray.G01,
                    checkedTrackColor = c.accent,
                    uncheckedThumbColor = OneUiGray.G01,
                    uncheckedTrackColor = c.surfaceContainerHigh,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        },
        onClick = { onCheckedChange(!checked) },
    )
}

@Composable
private fun AddGoogleApiKeyDialog(
    isTesting: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val c = OneUi.colors
    var label by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(OneUiShapes.Panel)
                .background(c.surface)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Add Google Gemini API key", style = OneUi.type.sectionHeader, color = c.onSurface)
            Text(
                "Encrypted locally using Android Keystore AES-256-GCM. Calls Google Gemini Interactions API with store=false.",
                style = OneUi.type.listSecondary,
                color = c.onSurfaceVariant,
            )

            StyledOneUiField(
                value = label,
                placeholder = "Label (e.g. Personal AI Studio key)",
                onValueChange = { label = it },
            )
            StyledOneUiField(
                value = apiKey,
                placeholder = "Paste Google AI Studio API key (AIza...)",
                isSecret = true,
                onValueChange = { apiKey = it },
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OneUiTextButton("Cancel", onClick = onDismiss)
                OneUiCapsuleButton(
                    text = if (isTesting) "Verifying..." else "Encrypt & verify",
                    enabled = apiKey.trim().length >= 15 && !isTesting,
                    onClick = { onSave(label, apiKey) },
                )
            }
        }
    }
}

@Composable
private fun StyledOneUiField(
    value: String,
    placeholder: String,
    isSecret: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    val c = OneUi.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OneUiShapes.TileSmall)
            .background(c.background)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, style = OneUi.type.body, color = c.onSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = OneUi.type.body.copy(color = c.onSurface),
            cursorBrush = SolidColor(c.accent),
            singleLine = true,
            visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
