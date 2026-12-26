package com.nessuno6.jarvis.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nessuno6.jarvis.R
import com.nessuno6.jarvis.apps.EcosystemAppHub
import com.nessuno6.jarvis.data.BesConnectionStatus
import com.nessuno6.jarvis.data.EcosystemAppInfo
import com.nessuno6.jarvis.data.JarvisAction
import com.nessuno6.jarvis.data.JarvisActionType
import com.nessuno6.jarvis.data.SiConnectionStatus
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiAction
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiCardGroup
import com.nessuno6.jarvis.oneui.OneUiHeroScaffold
import com.nessuno6.jarvis.oneui.OneUiListRow
import com.nessuno6.jarvis.oneui.OneUiSectionLabel
import com.nessuno6.jarvis.oneui.OneUiStatTile
import com.nessuno6.jarvis.oneui.OneUiTextButton
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsHubScreen(
    state: JarvisUiState,
    vm: JarvisViewModel,
    isWide: Boolean,
    hazeState: HazeState,
    bottomBar: (@Composable (Modifier) -> Unit)?,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
) {
    val c = OneUi.colors
    val context = LocalContext.current
    val installedCount = state.ecosystemApps.count { it.installed }
    val connectedCount = state.ecosystemApps.count { it.connected }

    OneUiHeroScaffold(
        title = "Connected Apps",
        subtitle = "$connectedCount linked · $installedCount installed on this device",
        actions = listOf(
            OneUiAction(
                // ONEUI-FALLBACK: sync
                icon = painterResource(R.drawable.jrv_ic_sync),
                label = "Refresh apps",
                onClick = {
                    vm.refreshEcosystemStatus(triggerBesRefresh = true)
                    vm.showToast("Refreshed connected apps")
                },
            ),
            OneUiAction(
                icon = painterResource(R.drawable.oui_tw_ic_ab_setting_mtrl),
                label = "Privacy & API keys",
                onClick = { vm.selectTab(2) },
            ),
        ),
        // ONEUI-FALLBACK: expand_less
        upIcon = painterResource(R.drawable.jrv_ic_chevron_up),
        hazeState = hazeState,
        bottomBar = bottomBar,
    ) {
        // Overview stat tiles
        item(key = "ecosystem-stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OneUiStatTile(
                    caption = "System Intelligence",
                    value = "${state.siStats?.totalItems ?: 0}",
                    status = when (state.siStatus) {
                        SiConnectionStatus.CONNECTED -> "Connected"
                        SiConnectionStatus.LOCKED_IN_SI -> "Approve in SI"
                        SiConnectionStatus.PERMISSION_REQUIRED -> "Permission needed"
                        SiConnectionStatus.NOT_INSTALLED -> "Not installed"
                    },
                    statusColor = if (state.siStatus == SiConnectionStatus.CONNECTED) c.positive else c.warning,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        when (state.siStatus) {
                            SiConnectionStatus.PERMISSION_REQUIRED -> onRequestSiPermission()
                            else -> vm.siBridge.openSystemIntelligenceApp()
                        }
                    },
                )
                OneUiStatTile(
                    caption = "Paired Devices",
                    value = "${state.besSnapshot.devices.size}",
                    status = when (state.besSnapshot.status) {
                        BesConnectionStatus.CONNECTED -> "${state.besSnapshot.onlinePeerCount} peer online"
                        BesConnectionStatus.PERMISSION_REQUIRED -> "Tap to connect"
                        BesConnectionStatus.SETUP_REQUIRED_IN_BES -> "Pair in BES"
                        BesConnectionStatus.PAUSED -> "Paused"
                        BesConnectionStatus.NOT_INSTALLED -> "Not installed"
                    },
                    statusColor = if (state.besSnapshot.status == BesConnectionStatus.CONNECTED) c.positive else c.warning,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (state.besSnapshot.status == BesConnectionStatus.PERMISSION_REQUIRED) {
                            onRequestBesConnection()
                        } else {
                            vm.besBridge.openBesApp()
                        }
                    },
                )
            }
        }

        // Core Zero-Trust Hubs (System Intelligence + BES)
        item(key = "hub-label") { OneUiSectionLabel("Zero-Trust Intelligence & Devices") }
        item(key = "hub-card") {
            OneUiCardGroup {
                OneUiListRow(
                    title = "System Intelligence",
                    value = when (state.siStatus) {
                        SiConnectionStatus.CONNECTED -> "Connected · ${state.siAiConfig?.localLlmName?.ifBlank { "On-device index ready" } ?: "Index ready"}"
                        SiConnectionStatus.PERMISSION_REQUIRED -> "Grant Access indexed files"
                        SiConnectionStatus.LOCKED_IN_SI -> "Blocked by Zero-Trust allowlist"
                        SiConnectionStatus.NOT_INSTALLED -> "Not installed"
                    },
                    summary = "Provides semantic search, on-device AI (Gemini Nano / Qwen), Whisper STT, media picks, and central API key broker.",
                    leadingIcon = painterResource(R.drawable.oui_tw_ic_ai_assistant),
                    leadingCircleColor = c.accent,
                    trailing = {
                        when (state.siStatus) {
                            SiConnectionStatus.PERMISSION_REQUIRED ->
                                OneUiCapsuleButton("Connect", onClick = onRequestSiPermission)
                            SiConnectionStatus.LOCKED_IN_SI ->
                                OneUiTextButton("Approve") { vm.siBridge.openSystemIntelligenceApp() }
                            SiConnectionStatus.CONNECTED ->
                                OneUiTextButton("AI Settings") { vm.siBridge.openAiSettings() }
                            SiConnectionStatus.NOT_INSTALLED -> Unit
                        }
                    },
                    onClick = { vm.siBridge.openSystemIntelligenceApp() },
                )

                OneUiListRow(
                    title = "Better Ecosystem Services",
                    value = when (state.besSnapshot.status) {
                        BesConnectionStatus.CONNECTED -> "Connected · ${state.besSnapshot.devices.size} device(s)"
                        BesConnectionStatus.PERMISSION_REQUIRED -> "Consent required"
                        BesConnectionStatus.SETUP_REQUIRED_IN_BES -> "Pair a device in BES"
                        BesConnectionStatus.PAUSED -> "Sharing paused"
                        BesConnectionStatus.NOT_INSTALLED -> "Not installed"
                    },
                    summary = "Live battery levels, charging state, and encrypted peer AI offload across your Galaxy devices & PC.",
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

        // Live Paired Devices (BES)
        if (state.besSnapshot.devices.isNotEmpty()) {
            item(key = "bes-devices-label") { OneUiSectionLabel("Live Paired Devices") }
            item(key = "bes-devices-card") {
                OneUiCardGroup {
                    state.besSnapshot.devices.forEachIndexed { idx, d ->
                        val iconRes = when {
                            d.kind.contains("tablet", true) -> R.drawable.oui_list_ic_tablet
                            d.kind.contains("pc", true) || d.kind.contains("laptop", true) || d.kind.contains("windows", true) -> R.drawable.oui_list_ic_laptop
                            d.kind.contains("watch", true) || d.kind.contains("wear", true) -> R.drawable.oui_list_ic_wearable
                            d.kind.contains("phone", true) -> R.drawable.oui_list_ic_mobile
                            else -> R.drawable.oui_list_ic_general_device
                        }
                        val chargeTxt = if (d.charging) "Charging" else "On battery"
                        val caseTxt = if (d.casePercent in 0..100) " · Case ${d.casePercent}%" else ""
                        OneUiListRow(
                            title = d.deviceName,
                            value = "${d.percent}% · $chargeTxt$caseTxt",
                            summary = listOfNotNull(
                                if (d.isSelf) "This device" else d.via.ifBlank { null },
                                d.kind.ifBlank { null },
                            ).joinToString(" · ").ifBlank { null },
                            leadingIcon = painterResource(iconRes),
                            showDivider = idx < state.besSnapshot.devices.lastIndex,
                        )
                    }
                }
            }
        }

        // Personalized Media Picks from System Intelligence
        if (state.mediaPicks.isNotEmpty()) {
            item(key = "media-picks-label") { OneUiSectionLabel("Connected Media Picks") }
            item(key = "media-picks-card") {
                OneUiCardGroup {
                    state.mediaPicks.forEachIndexed { idx, pick ->
                        OneUiListRow(
                            title = pick.title,
                            value = pick.source,
                            summary = pick.subtitle.ifBlank { null },
                            leadingIcon = painterResource(
                                if (pick.source.equals("Spotify", true)) R.drawable.oui_ic_audio_media_note_solid
                                else R.drawable.oui_ic_news,
                            ),
                            showDivider = idx < state.mediaPicks.lastIndex,
                            onClick = {
                                val type = if (pick.source.equals("Spotify", true)) {
                                    JarvisActionType.PLAY_SPOTIFY
                                } else {
                                    JarvisActionType.OPEN_URL
                                }
                                vm.executeAction(JarvisAction(type, pick.title, pick.url))
                            },
                        )
                    }
                }
            }
        }

        // All User Ecosystem Apps (Adaptive 1-col on compact, 2-col on >=600dp)
        item(key = "all-apps-label") { OneUiSectionLabel("All Linked Personal Apps") }
        val otherApps = state.ecosystemApps.filterNot { it.id == "system_intelligence" || it.id == "bes" }
        if (isWide) {
            val rows = otherApps.chunked(2)
            items(rows.size, key = { "apps-grid-row-$it" }) { rowIndex ->
                val pair = rows[rowIndex]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { app ->
                        EcosystemAppCard(
                            app = app,
                            modifier = Modifier.weight(1f),
                            onOpen = {
                                val ok = if (app.id == "now_brief") {
                                    EcosystemAppHub.openNowBrief(context)
                                } else {
                                    EcosystemAppHub.launchPackage(context, app.packageName)
                                }
                                if (!ok) vm.showToast("${app.name} is not installed")
                            },
                            onSecondary = if (app.id == "my_collection" && app.installed) {
                                { EcosystemAppHub.openMyCollectionVoiceOverlay(context) }
                            } else {
                                null
                            },
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            item(key = "all-apps-card") {
                OneUiCardGroup {
                    otherApps.forEachIndexed { idx, app ->
                        OneUiListRow(
                            title = app.name,
                            value = app.statusSummary,
                            summary = app.role,
                            leadingIcon = painterResource(iconForApp(app.id)),
                            showDivider = idx < otherApps.lastIndex,
                            trailing = {
                                if (app.installed) {
                                    OneUiTextButton("Open") {
                                        if (app.id == "now_brief") {
                                            EcosystemAppHub.openNowBrief(context)
                                        } else {
                                            EcosystemAppHub.launchPackage(context, app.packageName)
                                        }
                                    }
                                }
                            },
                            onClick = if (app.installed) {
                                {
                                    if (app.id == "now_brief") {
                                        EcosystemAppHub.openNowBrief(context)
                                    } else {
                                        EcosystemAppHub.launchPackage(context, app.packageName)
                                    }
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EcosystemAppCard(
    app: EcosystemAppInfo,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onSecondary: (() -> Unit)? = null,
) {
    val c = OneUi.colors
    OneUiCardGroup(modifier = modifier) {
        OneUiListRow(
            title = app.name,
            value = app.statusSummary,
            summary = app.role,
            leadingIcon = painterResource(iconForApp(app.id)),
            showDivider = false,
            onClick = if (app.installed) onOpen else null,
        )
        if (app.installed) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    app.capabilities.forEach { cap ->
                        AuditBadgeChip(text = cap, color = c.accent)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OneUiCapsuleButton("Open", onClick = onOpen)
                    if (onSecondary != null) {
                        OneUiTextButton("Voice overlay", onClick = onSecondary)
                    }
                }
            }
        }
    }
}

private fun iconForApp(id: String): Int = when (id) {
    "my_collection" -> R.drawable.oui_tw_ic_ab_edit_mtrl
    "now_brief" -> R.drawable.oui_ic_news
    // ONEUI-FALLBACK: search
    "spotlight" -> R.drawable.jrv_ic_search
    "collection_capture" -> R.drawable.oui_ic_summarize_notification
    // ONEUI-FALLBACK: grid_view
    "photo_guesser" -> R.drawable.jrv_ic_all_grid
    // ONEUI-FALLBACK: lock
    "open_nudge" -> R.drawable.jrv_ic_lock
    else -> R.drawable.oui_list_ic_general_device
}
