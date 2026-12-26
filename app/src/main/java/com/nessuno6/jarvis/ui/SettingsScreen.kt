package com.nessuno6.jarvis.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.nessuno6.jarvis.data.ThinkingLevel
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiCardGroup
import com.nessuno6.jarvis.oneui.OneUiChip
import com.nessuno6.jarvis.oneui.OneUiDimens
import com.nessuno6.jarvis.oneui.OneUiDuration
import com.nessuno6.jarvis.oneui.OneUiEasing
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SettingsCategory(val title: String) {
    GOOGLE_API("Google Gemini API"),
    PRIVACY("Privacy & security"),
    APPS("Connected apps"),
    NOW_BAR_VOICE("Now Bar & voice"),
    UPDATES("App updates"),
}

/**
 * Categorized One UI 9 Settings:
 * - Compact (<600dp): clean Settings hub pushing into dedicated sub-pages.
 * - Medium/Expanded (>=600dp): Samsung Settings list-detail split pane (1/3 categories, 2/3 detail).
 */
@Composable
fun SettingsScreen(
    state: JarvisUiState,
    vm: JarvisViewModel,
    isWide: Boolean,
    hazeState: HazeState,
    onBack: () -> Unit,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
    onToggleNowBarLive: (Boolean) -> Unit,
) {
    val c = OneUi.colors
    var activeCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    var showAddKeyDialog by rememberSaveable { mutableStateOf(false) }
    var showWipeDialog by rememberSaveable { mutableStateOf(false) }

    // On phones, system back pops from sub-page back to Settings hub first
    BackHandler(enabled = !isWide && activeCategory != null) {
        activeCategory = null
    }

    if (isWide) {
        val selected = activeCategory ?: SettingsCategory.GOOGLE_API
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(c.background),
        ) {
            // Left 1/3 categories pane
            Box(Modifier.weight(0.38f).fillMaxHeight()) {
                SettingsCategoryList(
                    state = state,
                    selected = selected,
                    hazeState = hazeState,
                    onBack = onBack,
                    onSelect = { activeCategory = it },
                )
            }
            // Right 2/3 detail pane
            Box(Modifier.weight(0.62f).fillMaxHeight()) {
                SettingsCategoryDetail(
                    category = selected,
                    state = state,
                    vm = vm,
                    showBackButton = false,
                    hazeState = hazeState,
                    onBack = { activeCategory = null },
                    onAddKey = { showAddKeyDialog = true },
                    onWipe = { showWipeDialog = true },
                    onRequestSiPermission = onRequestSiPermission,
                    onRequestBesConnection = onRequestBesConnection,
                    onToggleNowBarLive = onToggleNowBarLive,
                )
            }
        }
    } else {
        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally(tween(OneUiDuration.PushEnter, easing = OneUiEasing.Push)) { it } +
                        fadeIn(tween(OneUiDuration.Short))) togetherWith
                        (slideOutHorizontally(tween(OneUiDuration.PushEnter, easing = OneUiEasing.Push)) { -it / 3 } +
                            fadeOut(tween(OneUiDuration.PushExitFade)))
                } else {
                    (slideInHorizontally(tween(OneUiDuration.PopEnter, easing = OneUiEasing.Default)) { -it / 3 } +
                        fadeIn(tween(OneUiDuration.PushExitFade))) togetherWith
                        (slideOutHorizontally(tween(OneUiDuration.PopExit, easing = OneUiEasing.Default)) { it } +
                            fadeOut(tween(OneUiDuration.Short)))
                }
            },
            label = "settings_subpage_nav",
        ) { category ->
            if (category == null) {
                SettingsCategoryList(
                    state = state,
                    selected = null,
                    hazeState = hazeState,
                    onBack = onBack,
                    onSelect = { activeCategory = it },
                )
            } else {
                SettingsCategoryDetail(
                    category = category,
                    state = state,
                    vm = vm,
                    showBackButton = true,
                    hazeState = hazeState,
                    onBack = { activeCategory = null },
                    onAddKey = { showAddKeyDialog = true },
                    onWipe = { showWipeDialog = true },
                    onRequestSiPermission = onRequestSiPermission,
                    onRequestBesConnection = onRequestBesConnection,
                    onToggleNowBarLive = onToggleNowBarLive,
                )
            }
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
private fun SettingsCategoryList(
    state: JarvisUiState,
    selected: SettingsCategory?,
    hazeState: HazeState,
    onBack: () -> Unit,
    onSelect: (SettingsCategory) -> Unit,
) {
    val c = OneUi.colors
    val enabledKeys = state.apiKeys.count { it.enabled }
    val connectedApps = state.ecosystemApps.count { it.connected }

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
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "cat-group-ai") {
                OneUiCardGroup {
                    SettingsCategoryRow(
                        category = SettingsCategory.GOOGLE_API,
                        summary = "${GoogleGeminiClient.displayNameFor(state.selectedModel)} · " +
                            if (enabledKeys > 0) "$enabledKeys key(s)" else "SI Vault / Add key",
                        // ONEUI-FALLBACK: key
                        iconRes = R.drawable.jrv_ic_key,
                        circleColor = c.accent,
                        selected = selected == SettingsCategory.GOOGLE_API,
                        showDivider = true,
                        onClick = { onSelect(SettingsCategory.GOOGLE_API) },
                    )
                    SettingsCategoryRow(
                        category = SettingsCategory.PRIVACY,
                        summary = "${state.privacyMode.label} · PII ${if (state.redactPiiBeforeCloud) "redacted" else "off"}",
                        // ONEUI-FALLBACK: lock
                        iconRes = R.drawable.jrv_ic_lock,
                        circleColor = c.positive,
                        selected = selected == SettingsCategory.PRIVACY,
                        showDivider = false,
                        onClick = { onSelect(SettingsCategory.PRIVACY) },
                    )
                }
            }

            item(key = "cat-group-ecosystem") {
                OneUiCardGroup {
                    SettingsCategoryRow(
                        category = SettingsCategory.APPS,
                        summary = "$connectedApps linked · System Intelligence, BES, My Collection",
                        // ONEUI-FALLBACK: grid_view
                        iconRes = R.drawable.jrv_ic_all_grid,
                        circleColor = Color(0xFF387AFF), // ONEUI-OK: Samsung Settings category colour
                        selected = selected == SettingsCategory.APPS,
                        showDivider = true,
                        onClick = { onSelect(SettingsCategory.APPS) },
                    )
                    SettingsCategoryRow(
                        category = SettingsCategory.NOW_BAR_VOICE,
                        summary = if (state.nowBarLiveEnabled) "Now Bar live pill ON" else "Now Bar pill, voice & TTS",
                        iconRes = R.drawable.oui_ic_foldable_voice,
                        circleColor = Color(0xFF7C4DFF), // ONEUI-OK: Samsung Settings category colour
                        selected = selected == SettingsCategory.NOW_BAR_VOICE,
                        showDivider = false,
                        onClick = { onSelect(SettingsCategory.NOW_BAR_VOICE) },
                    )
                }
            }

            item(key = "cat-group-updates") {
                OneUiCardGroup {
                    SettingsCategoryRow(
                        category = SettingsCategory.UPDATES,
                        summary = if (state.updateInfo?.hasUpdate == true) {
                            "Update v${state.updateInfo.latestVersion} available"
                        } else {
                            "v${BuildConfig.VERSION_NAME} · GitHub Releases"
                        },
                        // ONEUI-FALLBACK: sync
                        iconRes = R.drawable.jrv_ic_sync,
                        circleColor = c.onSurfaceVariant,
                        selected = selected == SettingsCategory.UPDATES,
                        showDivider = false,
                        onClick = { onSelect(SettingsCategory.UPDATES) },
                    )
                }
            }
        }

        OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))
        SubpageHeaderBar(title = "Settings", showBack = true, onBack = onBack)
    }
}

@Composable
private fun SettingsCategoryRow(
    category: SettingsCategory,
    summary: String,
    iconRes: Int,
    circleColor: Color,
    selected: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) OneUi.colors.selectedCapsule else Color.Transparent
    Box(Modifier.fillMaxWidth().background(bg)) {
        OneUiListRow(
            title = category.title,
            summary = summary,
            leadingIcon = painterResource(iconRes),
            leadingCircleColor = circleColor,
            showDivider = showDivider,
            onClick = onClick,
        )
    }
}

@Composable
private fun SettingsCategoryDetail(
    category: SettingsCategory,
    state: JarvisUiState,
    vm: JarvisViewModel,
    showBackButton: Boolean,
    hazeState: HazeState,
    onBack: () -> Unit,
    onAddKey: () -> Unit,
    onWipe: () -> Unit,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
    onToggleNowBarLive: (Boolean) -> Unit,
) {
    val c = OneUi.colors
    val context = LocalContext.current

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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (category) {
                SettingsCategory.GOOGLE_API -> {
                    item(key = "api-route-card") {
                        OneUiSectionLabel("Key routing & zero retention")
                        OneUiCardGroup {
                            OneUiListRow(
                                title = "Interactions API · store=false",
                                summary = "Encrypted locally with Android Keystore AES-256-GCM; zero server-side history retention.",
                                // ONEUI-FALLBACK: lock
                                leadingIcon = painterResource(R.drawable.jrv_ic_lock),
                                leadingCircleColor = c.positive,
                            )
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text(state.apiKeyRoute.summary, style = OneUi.type.caption, color = c.onSurfaceVariant)
                            }
                        }
                    }

                    item(key = "api-keys-card") {
                        OneUiSectionLabel("Stored Google API keys")
                        OneUiCardGroup {
                            state.apiKeys.forEach { entry ->
                                OneUiListRow(
                                    title = entry.label,
                                    value = entry.maskedKey(),
                                    summary = entry.lastError.ifBlank { if (entry.enabled) "Active · AES-256-GCM" else "Paused" },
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
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OneUiCapsuleButton("Add Google API key", onClick = onAddKey)
                                if (state.apiKeys.any { it.enabled }) {
                                    OneUiTextButton("Fetch models", onClick = vm::refreshModelsFromGoogle)
                                }
                            }
                        }
                    }

                    item(key = "api-model-card") {
                        OneUiSectionLabel("Model & thinking")
                        OneUiCardGroup {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                }

                SettingsCategory.PRIVACY -> {
                    item(key = "priv-mode") {
                        OneUiSectionLabel("Privacy mode")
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
                                title = "Sync policy from System Intelligence",
                                checked = state.syncPolicyFromSi,
                                onCheckedChange = vm::setSyncPolicyFromSi,
                            )
                            CompactSwitchRow(
                                title = "Redact PII before cloud",
                                summary = "Strips emails, phones, IBANs, IDs & file paths",
                                checked = state.redactPiiBeforeCloud,
                                onCheckedChange = vm::setRedactPii,
                            )
                            CompactSwitchRow(
                                title = "Confirm before cloud send",
                                summary = "Inspect exact redacted prompt before sending",
                                checked = state.confirmBeforeCloudSend,
                                showDivider = false,
                                onCheckedChange = vm::setConfirmBeforeCloudSend,
                            )
                        }
                    }

                    item(key = "priv-sources") {
                        OneUiSectionLabel("Cloud source firewall (default-deny)")
                        OneUiCardGroup {
                            CompactSwitchRow("Calendar events", state.allowCalendarInCloud, onCheckedChange = vm::setAllowCalendarInCloud)
                            CompactSwitchRow("Notifications & contacts", state.allowNotifContactsInCloud, onCheckedChange = vm::setAllowNotifContactsInCloud)
                            CompactSwitchRow("Photos & files", state.allowPhotosFilesInCloud, onCheckedChange = vm::setAllowPhotosFilesInCloud)
                            CompactSwitchRow("Paired BES devices", state.allowDevicesInCloud, onCheckedChange = vm::setAllowDevicesInCloud)
                            CompactSwitchRow("Media picks (Spotify / YouTube)", state.allowMediaInCloud, showDivider = false, onCheckedChange = vm::setAllowMediaInCloud)
                        }
                    }

                    item(key = "priv-device") {
                        OneUiSectionLabel("Device security")
                        OneUiCardGroup {
                            CompactSwitchRow(
                                title = "Private session (zero disk + FLAG_SECURE)",
                                checked = state.isEphemeralSession,
                                onCheckedChange = { vm.startNewSession(ephemeral = it) },
                            )
                            CompactSwitchRow(
                                title = "Always block screenshots (FLAG_SECURE)",
                                checked = state.screenPrivacyFlagSecure,
                                onCheckedChange = vm::setScreenPrivacyFlagSecure,
                            )
                            CompactSwitchRow(
                                title = "Biometric app lock",
                                checked = state.biometricLockEnabled,
                                onCheckedChange = vm::setBiometricLock,
                            )
                            OneUiListRow(
                                title = "Wipe all local chats, logs & keys",
                                // ONEUI-FALLBACK: delete
                                leadingIcon = painterResource(R.drawable.jrv_ic_trash),
                                leadingCircleColor = c.negative,
                                showDivider = false,
                                onClick = onWipe,
                            )
                        }
                    }

                    if (state.auditLog.isNotEmpty()) {
                        item(key = "priv-audit") {
                            val fmt = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())
                            OneUiSectionLabel("Recent privacy audit (${state.auditLog.size})")
                            OneUiCardGroup {
                                state.auditLog.take(8).forEachIndexed { idx, entry ->
                                    OneUiListRow(
                                        title = "${entry.destination} · ${entry.engineLabel}",
                                        value = fmt.format(Date(entry.timestampMs)) +
                                            if (entry.redactedCount > 0) " · ${entry.redactedCount} redacted" else "",
                                        summary = entry.preview,
                                        showDivider = idx < state.auditLog.take(8).lastIndex,
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsCategory.APPS -> {
                    item(key = "apps-core") {
                        OneUiSectionLabel("Core ecosystem hubs")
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
                                showDivider = false,
                                trailing = {
                                    if (state.besConsentGranted) {
                                        OneUiTextButton("Disconnect", onClick = vm::revokeBesConsent)
                                    } else if (state.besSnapshot.status != BesConnectionStatus.NOT_INSTALLED) {
                                        OneUiCapsuleButton("Connect", onClick = onRequestBesConnection)
                                    }
                                },
                                onClick = { vm.besBridge.openBesApp() },
                            )
                        }
                    }

                    item(key = "apps-linked") {
                        val otherApps = state.ecosystemApps.filterNot { it.id == "system_intelligence" || it.id == "bes" }
                        OneUiSectionLabel("Linked personal apps")
                        OneUiCardGroup {
                            otherApps.forEachIndexed { idx, app ->
                                OneUiListRow(
                                    title = app.name,
                                    value = if (app.installed) "Linked" else null,
                                    summary = if (app.installed) app.role else "Not installed",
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
                }

                SettingsCategory.NOW_BAR_VOICE -> {
                    item(key = "nowbar-voice-card") {
                        OneUiSectionLabel("Now Bar & audio")
                        OneUiCardGroup {
                            CompactSwitchRow(
                                title = "Live notification in Now Bar",
                                summary = "Shows a live orange Jarvis pill in Samsung Now Bar & Android 16/17 Live Updates",
                                checked = state.nowBarLiveEnabled,
                                onCheckedChange = onToggleNowBarLive,
                            )
                            CompactSwitchRow(
                                title = "Speak replies aloud (on-device TTS)",
                                summary = "Reads Jarvis replies offline using Android TextToSpeech",
                                checked = state.speakReplies,
                                onCheckedChange = vm::setSpeakReplies,
                            )
                            CompactSwitchRow(
                                title = "Prefer BES charging peer offload",
                                summary = "Routes private local AI to your charging tablet or Windows PC GPU",
                                checked = state.preferPeerOffload,
                                showDivider = false,
                                onCheckedChange = vm::setPreferPeerOffload,
                            )
                        }
                    }
                }

                SettingsCategory.UPDATES -> {
                    item(key = "updates-card") {
                        val info = state.updateInfo
                        val progress = state.updateDownloadProgress
                        OneUiSectionLabel("GitHub Releases")
                        OneUiCardGroup {
                            CompactSwitchRow(
                                title = "Auto-check daily",
                                summary = "Checks Nessuno6/jarvis every 24h in the background",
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
                                    else -> "Tap to check"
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
                }
            }
        }

        OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))
        SubpageHeaderBar(title = category.title, showBack = showBackButton, onBack = onBack)
    }
}

@Composable
private fun SubpageHeaderBar(title: String, showBack: Boolean, onBack: () -> Unit) {
    val c = OneUi.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(OneUiDimens.ToolbarHeight)
            .padding(horizontal = if (showBack) 8.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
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
        }
        Text(title, style = OneUi.type.subpageTitle, color = c.onSurface)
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
