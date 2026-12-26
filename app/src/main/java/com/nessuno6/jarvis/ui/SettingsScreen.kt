package com.nessuno6.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nessuno6.jarvis.BuildConfig
import com.nessuno6.jarvis.R
import com.nessuno6.jarvis.ai.GoogleGeminiClient
import com.nessuno6.jarvis.apps.EcosystemAppHub
import com.nessuno6.jarvis.data.ApiKeyRoute
import com.nessuno6.jarvis.data.BesConnectionStatus
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.data.SiConnectionStatus
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiCardGroup
import com.nessuno6.jarvis.oneui.OneUiChip
import com.nessuno6.jarvis.oneui.OneUiDimens
import com.nessuno6.jarvis.oneui.OneUiGray
import com.nessuno6.jarvis.oneui.OneUiListRow
import com.nessuno6.jarvis.oneui.OneUiSectionLabel
import com.nessuno6.jarvis.oneui.OneUiShapes
import com.nessuno6.jarvis.oneui.OneUiTextButton
import com.nessuno6.jarvis.oneui.OneUiTopEdgeVeil
import com.nessuno6.jarvis.oneui.RecoilKind
import com.nessuno6.jarvis.oneui.recoilClickable
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * Single clean One UI 9 Settings sub-page consolidating Google API keys,
 * Now Bar live notification, Strict Privacy firewall, and Connected Apps.
 */
@Composable
fun SettingsScreen(
    state: JarvisUiState,
    vm: JarvisViewModel,
    isExpanded: Boolean,
    hazeState: HazeState,
    onBack: () -> Unit,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
    onToggleNowBarLive: (Boolean) -> Unit,
) {
    val c = OneUi.colors
    val context = LocalContext.current
    var showAddKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showWipeDialog by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(c.background)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = OneUiDimens.PageMargin,
                end = OneUiDimens.PageMargin,
                top = 84.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (isExpanded) {
                item(key = "settings-2col") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            GoogleAndNowBarCards(state, vm, onAddKey = { showAddKeyDialog = true }, onToggleNowBarLive = onToggleNowBarLive)
                            PrivacyFirewallCards(state, vm, onWipe = { showWipeDialog = true })
                        }
                        Column(Modifier.weight(1f)) {
                            ConnectedAppsCard(state, vm, context, onRequestSiPermission, onRequestBesConnection)
                            AppUpdatesCard(state, vm)
                        }
                    }
                }
            } else {
                item(key = "google-and-nowbar") {
                    GoogleAndNowBarCards(state, vm, onAddKey = { showAddKeyDialog = true }, onToggleNowBarLive = onToggleNowBarLive)
                }
                item(key = "privacy-cards") {
                    PrivacyFirewallCards(state, vm, onWipe = { showWipeDialog = true })
                }
                item(key = "connected-apps") {
                    ConnectedAppsCard(state, vm, context, onRequestSiPermission, onRequestBesConnection)
                }
                item(key = "app-updates") {
                    AppUpdatesCard(state, vm)
                }
            }
        }

        OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))

        // Clean One UI sub-page header: < Settings
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .height(OneUiDimens.ToolbarHeight)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    // ONEUI-FALLBACK: arrow_back_ios_new
                    painterResource(R.drawable.jrv_ic_back),
                    contentDescription = "Back",
                    tint = c.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Text("Settings", style = OneUi.type.subpageTitle, color = c.onSurface)
        }
    }

    if (showAddKeyDialog) {
        AddKeyModal(
            isTesting = state.isTestingKey,
            onDismiss = { showAddKeyDialog = false },
            onSave = { label, key ->
                vm.addApiKey(label, key, testFirst = true)
                showAddKeyDialog = false
            },
        )
    }

    if (showWipeDialog) {
        Dialog(onDismissRequest = { showWipeDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(OneUiShapes.Panel)
                    .background(c.surface)
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Wipe local data?", style = OneUi.type.sectionHeader, color = c.onSurface)
                Text(
                    "Clears local chats, audit logs, and encrypted API keys.",
                    style = OneUi.type.body,
                    color = c.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OneUiTextButton("Cancel") { showWipeDialog = false }
                    OneUiCapsuleButton("Wipe") {
                        vm.wipeAllLocalData()
                        showWipeDialog = false
                    }
                }
            }
        }
    }
}

@Composable
private fun GoogleAndNowBarCards(
    state: JarvisUiState,
    vm: JarvisViewModel,
    onAddKey: () -> Unit,
    onToggleNowBarLive: (Boolean) -> Unit,
) {
    val c = OneUi.colors

    OneUiSectionLabel("Now Bar & Voice")
    OneUiCardGroup {
        CompactSwitchRow(
            title = "Live notification in Now Bar",
            summary = "Shows a live orange Jarvis pill in Samsung Now Bar & Live Updates",
            checked = state.nowBarLiveEnabled,
            onCheckedChange = onToggleNowBarLive,
        )
        CompactSwitchRow(
            title = "Private session",
            summary = "Zero disk history and FLAG_SECURE screen protection",
            checked = state.isEphemeralSession,
            onCheckedChange = { vm.startNewSession(ephemeral = it) },
        )
        CompactSwitchRow(
            title = "Speak replies (on-device TTS)",
            checked = state.speakReplies,
            showDivider = false,
            onCheckedChange = vm::setSpeakReplies,
        )
    }

    OneUiSectionLabel("Google Gemini API")
    OneUiCardGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ApiKeyRoute.entries.forEach { route ->
                    OneUiChip(
                        text = when (route) {
                            ApiKeyRoute.AUTO -> "Auto"
                            ApiKeyRoute.DIRECT_GOOGLE_KEY -> "Google Key"
                            ApiKeyRoute.SYSTEM_INTELLIGENCE_BROKER -> "SI Vault"
                        },
                        selected = state.apiKeyRoute == route,
                        onClick = { vm.setApiKeyRoute(route) },
                    )
                }
            }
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
        }

        state.apiKeys.forEach { entry ->
            OneUiListRow(
                title = entry.label,
                value = "${entry.maskedKey()} · store=false",
                summary = entry.lastError.ifBlank { if (entry.enabled) "AES-256-GCM encrypted" else "Paused" },
                // ONEUI-FALLBACK: key
                leadingIcon = painterResource(R.drawable.jrv_ic_key),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OneUiTextButton("Test") { vm.testExistingKey(entry.id) }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .recoilClickable(RecoilKind.Button, CircleShape) { vm.deleteApiKey(entry.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                // ONEUI-FALLBACK: delete
                                painterResource(R.drawable.jrv_ic_trash),
                                contentDescription = "Remove",
                                tint = c.negative,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                },
                onClick = { vm.toggleApiKey(entry.id) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OneUiCapsuleButton("Add Google API key", onClick = onAddKey)
        }
    }
}

@Composable
private fun PrivacyFirewallCards(
    state: JarvisUiState,
    vm: JarvisViewModel,
    onWipe: () -> Unit,
) {
    val c = OneUi.colors
    OneUiSectionLabel("Strict Privacy Rules")
    OneUiCardGroup {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Text(state.privacyMode.summary, style = OneUi.type.caption, color = c.onSurfaceVariant)
        }
        CompactSwitchRow(
            title = "Redact PII before cloud",
            summary = "Strips emails, phones, IBANs, IDs & paths",
            checked = state.redactPiiBeforeCloud,
            onCheckedChange = vm::setRedactPii,
        )
        CompactSwitchRow(
            title = "Confirm before cloud send",
            checked = state.confirmBeforeCloudSend,
            onCheckedChange = vm::setConfirmBeforeCloudSend,
        )
        CompactSwitchRow(
            title = "Allow Calendar in cloud",
            checked = state.allowCalendarInCloud,
            onCheckedChange = vm::setAllowCalendarInCloud,
        )
        CompactSwitchRow(
            title = "Allow Notifications & Contacts",
            checked = state.allowNotifContactsInCloud,
            onCheckedChange = vm::setAllowNotifContactsInCloud,
        )
        CompactSwitchRow(
            title = "Allow Photos & Files",
            checked = state.allowPhotosFilesInCloud,
            onCheckedChange = vm::setAllowPhotosFilesInCloud,
        )
        CompactSwitchRow(
            title = "Allow Paired Devices",
            checked = state.allowDevicesInCloud,
            onCheckedChange = vm::setAllowDevicesInCloud,
        )
        CompactSwitchRow(
            title = "Biometric app lock",
            checked = state.biometricLockEnabled,
            onCheckedChange = vm::setBiometricLock,
        )
        OneUiListRow(
            title = "Wipe all local data & keys",
            // ONEUI-FALLBACK: delete
            leadingIcon = painterResource(R.drawable.jrv_ic_trash),
            leadingCircleColor = c.negative,
            showDivider = false,
            onClick = onWipe,
        )
    }
}

@Composable
private fun ConnectedAppsCard(
    state: JarvisUiState,
    vm: JarvisViewModel,
    context: android.content.Context,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
) {
    val c = OneUi.colors
    OneUiSectionLabel("Connected Apps")
    OneUiCardGroup {
        OneUiListRow(
            title = "System Intelligence",
            value = when (state.siStatus) {
                SiConnectionStatus.CONNECTED -> "Connected · ${state.siStats?.totalItems ?: 0} items"
                SiConnectionStatus.PERMISSION_REQUIRED -> "Permission required"
                SiConnectionStatus.LOCKED_IN_SI -> "Approve in SI → Privacy"
                SiConnectionStatus.NOT_INSTALLED -> "Not installed"
            },
            leadingIcon = painterResource(R.drawable.oui_tw_ic_ai_assistant),
            leadingCircleColor = c.accent,
            trailing = {
                when (state.siStatus) {
                    SiConnectionStatus.PERMISSION_REQUIRED -> OneUiCapsuleButton("Connect", onClick = onRequestSiPermission)
                    SiConnectionStatus.LOCKED_IN_SI -> OneUiTextButton("Open") { vm.siBridge.openSystemIntelligenceApp() }
                    SiConnectionStatus.CONNECTED -> OneUiTextButton("Open") { vm.siBridge.openAiSettings() }
                    SiConnectionStatus.NOT_INSTALLED -> Unit
                }
            },
            onClick = { vm.siBridge.openSystemIntelligenceApp() },
        )

        OneUiListRow(
            title = "Better Ecosystem Services",
            value = when (state.besSnapshot.status) {
                BesConnectionStatus.CONNECTED -> state.besSnapshot.devices
                    .joinToString(" · ") { "${it.deviceName} ${it.percent}%" }
                    .ifBlank { "Connected" }
                BesConnectionStatus.PERMISSION_REQUIRED -> "Tap to connect"
                BesConnectionStatus.SETUP_REQUIRED_IN_BES -> "Pair in BES"
                BesConnectionStatus.PAUSED -> "Paused"
                BesConnectionStatus.NOT_INSTALLED -> "Not installed"
            },
            leadingIcon = painterResource(R.drawable.oui_list_ic_mobile),
            leadingCircleColor = c.positive,
            trailing = {
                if (state.besConsentGranted) {
                    OneUiTextButton("Disconnect", onClick = vm::revokeBesConsent)
                } else if (state.besSnapshot.status != BesConnectionStatus.NOT_INSTALLED) {
                    OneUiCapsuleButton("Connect", onClick = onRequestBesConnection)
                }
            },
            onClick = { vm.besBridge.openBesApp() },
        )

        val otherApps = state.ecosystemApps.filterNot { it.id == "system_intelligence" || it.id == "bes" }
        otherApps.forEachIndexed { idx, app ->
            OneUiListRow(
                title = app.name,
                summary = if (app.installed) "Linked" else "Not installed",
                showDivider = idx < otherApps.lastIndex,
                trailing = {
                    if (app.installed) {
                        OneUiTextButton("Open") {
                            if (app.id == "now_brief") EcosystemAppHub.openNowBrief(context)
                            else EcosystemAppHub.launchPackage(context, app.packageName)
                        }
                    }
                },
                onClick = if (app.installed) {
                    {
                        if (app.id == "now_brief") EcosystemAppHub.openNowBrief(context)
                        else EcosystemAppHub.launchPackage(context, app.packageName)
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun AppUpdatesCard(state: JarvisUiState, vm: JarvisViewModel) {
    val info = state.updateInfo
    val progress = state.updateDownloadProgress

    OneUiSectionLabel("App Updates")
    OneUiCardGroup {
        CompactSwitchRow(
            title = "Auto-check GitHub Releases",
            summary = "Checks Nessuno6/jarvis daily in the background",
            checked = state.autoCheckUpdatesEnabled,
            onCheckedChange = vm::setAutoCheckUpdates,
        )
        OneUiListRow(
            title = "Jarvis v${BuildConfig.VERSION_NAME}",
            value = when {
                progress != null -> "Downloading ${(progress * 100).toInt()}%..."
                state.isCheckingUpdate -> "Checking GitHub..."
                info?.hasUpdate == true -> "Update v${info.latestVersion} available"
                info != null -> "Up to date"
                else -> "GitHub Releases"
            },
            summary = if (info?.hasUpdate == true) info.releaseNotes.lineSequence().firstOrNull() else null,
            // ONEUI-FALLBACK: sync
            leadingIcon = painterResource(R.drawable.jrv_ic_sync),
            showDivider = false,
            trailing = {
                if (info?.hasUpdate == true && !info.apkDownloadUrl.isNullOrBlank()) {
                    OneUiCapsuleButton(
                        text = if (progress != null) "${(progress * 100).toInt()}%" else "Install",
                        enabled = progress == null,
                        onClick = vm::downloadAndInstallUpdate,
                    )
                } else {
                    OneUiTextButton("Check") { vm.checkForUpdates(silent = false) }
                }
            },
            onClick = { vm.checkForUpdates(silent = false) },
        )
    }
}

@Composable
private fun CompactSwitchRow(
    title: String,
    checked: Boolean,
    summary: String? = null,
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
private fun AddKeyModal(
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
            Text("Google Gemini API key", style = OneUi.type.sectionHeader, color = c.onSurface)
            ModalInputField(label, "Label (optional)") { label = it }
            ModalInputField(apiKey, "Paste AIza... key", secret = true) { apiKey = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OneUiTextButton("Cancel", onClick = onDismiss)
                OneUiCapsuleButton(
                    text = if (isTesting) "Verifying..." else "Save",
                    enabled = apiKey.trim().length >= 15 && !isTesting,
                    onClick = { onSave(label, apiKey) },
                )
            }
        }
    }
}

@Composable
private fun ModalInputField(
    value: String,
    placeholder: String,
    secret: Boolean = false,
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
        if (value.isEmpty()) Text(placeholder, style = OneUi.type.body, color = c.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = OneUi.type.body.copy(color = c.onSurface),
            cursorBrush = SolidColor(c.accent),
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
