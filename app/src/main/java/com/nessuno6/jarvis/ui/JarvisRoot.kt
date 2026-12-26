package com.nessuno6.jarvis.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nessuno6.jarvis.R
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.data.PendingCloudApproval
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiDimens
import com.nessuno6.jarvis.oneui.OneUiDuration
import com.nessuno6.jarvis.oneui.OneUiEasing
import com.nessuno6.jarvis.oneui.OneUiFloatingBottomBar
import com.nessuno6.jarvis.oneui.OneUiNavIconMotion
import com.nessuno6.jarvis.oneui.OneUiNavItem
import com.nessuno6.jarvis.oneui.OneUiShapes
import com.nessuno6.jarvis.oneui.OneUiTextButton
import com.nessuno6.jarvis.oneui.RecoilKind
import com.nessuno6.jarvis.oneui.recoilClickable
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Composable
fun JarvisRoot(
    vm: JarvisViewModel,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
    onToggleVoiceInput: () -> Unit,
    onRequestBiometricUnlock: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = OneUi.colors
    val scope = rememberCoroutineScope()

    if (!state.isUnlocked && state.biometricLockEnabled) {
        BiometricLockOverlay(onUnlock = onRequestBiometricUnlock)
        return
    }

    val navItems = listOf(
        OneUiNavItem(
            label = "Jarvis",
            icon = painterResource(R.drawable.oui_tw_ic_ai_assistant),
            selectedIcon = painterResource(R.drawable.oui_tw_ic_ai_assistant),
            iconMotion = OneUiNavIconMotion.Pop,
        ),
        OneUiNavItem(
            label = "Apps",
            // ONEUI-FALLBACK: grid_view
            icon = painterResource(R.drawable.jrv_ic_all_grid),
            // ONEUI-FALLBACK: grid_view
            selectedIcon = painterResource(R.drawable.jrv_ic_all_grid),
            iconMotion = OneUiNavIconMotion.Tilt,
        ),
        OneUiNavItem(
            label = "Privacy",
            // ONEUI-FALLBACK: lock
            icon = painterResource(R.drawable.jrv_ic_lock),
            // ONEUI-FALLBACK: lock
            selectedIcon = painterResource(R.drawable.jrv_ic_lock),
            iconMotion = OneUiNavIconMotion.Rotate,
        ),
    )

    var drawerCollapsed by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
    ) {
        val isWide = maxWidth >= 600.dp
        val isExpanded = maxWidth >= 840.dp
        val isShortHeight = maxHeight < 480.dp
        val hazeState = remember { HazeState() }

        val bottomBarComposable: (@Composable (Modifier) -> Unit)? = if (isWide) {
            null
        } else {
            { mod ->
                OneUiFloatingBottomBar(
                    items = navItems,
                    selectedIndex = state.selectedTab,
                    onSelect = vm::selectTab,
                    hazeState = hazeState,
                    modifier = mod,
                )
            }
        }

        Row(Modifier.fillMaxSize()) {
            // Rule 09 §2: >=600dp transforms bottom floating pill into a left One UI navigation drawer/rail
            if (isWide) {
                OneUiSideDrawer(
                    items = navItems,
                    selectedIndex = state.selectedTab,
                    collapsed = drawerCollapsed || !isExpanded,
                    isEphemeral = state.isEphemeralSession,
                    onToggleCollapse = { drawerCollapsed = !drawerCollapsed },
                    onSelect = vm::selectTab,
                    onNewChat = { vm.startNewSession(ephemeral = false) },
                )
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (state.selectedTab) {
                    0 -> ChatScreen(
                        state = state,
                        vm = vm,
                        isWide = isWide,
                        isExpanded = isExpanded,
                        isShortHeight = isShortHeight,
                        hazeState = hazeState,
                        bottomBar = bottomBarComposable,
                        onToggleVoiceInput = onToggleVoiceInput,
                    )
                    1 -> AppsHubScreen(
                        state = state,
                        vm = vm,
                        isWide = isWide,
                        hazeState = hazeState,
                        bottomBar = bottomBarComposable,
                        onRequestSiPermission = onRequestSiPermission,
                        onRequestBesConnection = onRequestBesConnection,
                    )
                    else -> PrivacyVaultScreen(
                        state = state,
                        vm = vm,
                        isExpanded = isExpanded,
                        hazeState = hazeState,
                        bottomBar = bottomBarComposable,
                    )
                }
            }
        }

        // One UI floating toast pill
        AnimatedVisibility(
            visible = state.toastMessage != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isWide) 24.dp else 88.dp, start = 20.dp, end = 20.dp),
            enter = fadeIn(tween(OneUiDuration.Short, easing = OneUiEasing.Default)) +
                scaleIn(tween(OneUiDuration.Short, easing = OneUiEasing.Default), 0.92f),
            exit = fadeOut(tween(OneUiDuration.PopupExit, easing = OneUiEasing.Exit)) +
                scaleOut(tween(OneUiDuration.PopupExit, easing = OneUiEasing.Exit), 0.92f),
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(c.toast)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = state.toastMessage.orEmpty(),
                    style = OneUi.type.body,
                    color = c.onToast,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Explicit Cloud Payload Confirmation Dialog (strict privacy rule)
        state.pendingCloudApproval?.let { approval ->
            CloudConfirmationDialog(
                approval = approval,
                onDismiss = vm::dismissPendingCloudApproval,
                onConfirmCloud = { scope.launch { approval.onConfirmCloud() } },
                onForceOnDevice = { scope.launch { approval.onForceOnDevice() } },
            )
        }

        // Message Privacy Audit Inspector Dialog
        state.inspectingMessage?.let { msg ->
            MessageAuditDialog(
                message = msg,
                onDismiss = { vm.inspectMessageAudit(null) },
            )
        }
    }
}

@Composable
private fun OneUiSideDrawer(
    items: List<OneUiNavItem>,
    selectedIndex: Int,
    collapsed: Boolean,
    isEphemeral: Boolean,
    onToggleCollapse: () -> Unit,
    onSelect: (Int) -> Unit,
    onNewChat: () -> Unit,
) {
    val c = OneUi.colors
    val drawerWidth = if (collapsed) 76.dp else 248.dp

    Column(
        modifier = Modifier
            .width(drawerWidth)
            .fillMaxHeight()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
        ) {
            if (!collapsed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        painterResource(R.drawable.oui_tw_ic_ai_assistant),
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = if (isEphemeral) "Jarvis · Private" else "Jarvis",
                        style = OneUi.type.toolbarTitle,
                        color = c.onSurface,
                        maxLines = 1,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onToggleCollapse),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.oui_tw_ic_ab_edit_mtrl),
                    contentDescription = "New chat",
                    tint = c.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        items.forEachIndexed { idx, item ->
            val selected = idx == selectedIndex
            val rowShape = RoundedCornerShape(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(rowShape)
                    .background(if (selected) c.selectedCapsule else Color.Transparent)
                    .recoilClickable(RecoilKind.Button, rowShape, role = Role.Tab) { onSelect(idx) }
                    .padding(horizontal = if (collapsed) 0.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.Start,
            ) {
                Icon(
                    painter = if (selected) item.selectedIcon else item.icon,
                    contentDescription = item.label,
                    tint = if (selected) c.accent else c.onSurface,
                    modifier = Modifier.size(OneUiDimens.IconSize),
                )
                if (!collapsed) {
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = item.label,
                        style = OneUi.type.listPrimary.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (selected) c.accent else c.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        if (!collapsed) {
            OneUiCapsuleButton(
                text = "New chat",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                onClick = onNewChat,
            )
        }
    }
}

@Composable
private fun BiometricLockOverlay(onUnlock: () -> Unit) {
    val c = OneUi.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(OneUiShapes.Card)
                .background(c.surface)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                painterResource(R.drawable.oui_ic_category_security_privacy),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(44.dp),
            )
            Text("Jarvis is locked", style = OneUi.type.toolbarTitle, color = c.onSurface)
            Text(
                "Biometric lock is enabled to protect your private assistant and API keys.",
                style = OneUi.type.body,
                color = c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OneUiCapsuleButton(text = "Unlock with biometrics", onClick = onUnlock)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudConfirmationDialog(
    approval: PendingCloudApproval,
    onDismiss: () -> Unit,
    onConfirmCloud: () -> Unit,
    onForceOnDevice: () -> Unit,
) {
    val c = OneUi.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 560.dp)
                .clip(OneUiShapes.Panel)
                .background(c.surface)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    painterResource(R.drawable.oui_ic_category_security_privacy),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(28.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text("Inspect cloud payload", style = OneUi.type.sectionHeader, color = c.onSurface)
                    Text("${approval.targetModel} · ${approval.routeLabel}", style = OneUi.type.caption, color = c.accent)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AuditBadgeChip(text = "store=false", color = c.positive)
                AuditBadgeChip(
                    text = if (approval.redactedCount > 0) "${approval.redactedCount} PII redacted" else "0 PII detected",
                    color = c.accent,
                )
                if (approval.sharedSources.isEmpty()) {
                    AuditBadgeChip(text = "0 personal sources", color = c.positive)
                } else {
                    approval.sharedSources.forEach { src ->
                        AuditBadgeChip(text = src, color = c.warning)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 220.dp)
                    .clip(OneUiShapes.TileSmall)
                    .background(c.background)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                Text(
                    text = approval.redactedPreview,
                    style = OneUi.type.caption,
                    color = c.onSurface,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OneUiTextButton(text = "On-device instead", onClick = onForceOnDevice)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OneUiTextButton(text = "Cancel", onClick = onDismiss)
                    OneUiCapsuleButton(text = "Send to Google", onClick = onConfirmCloud)
                }
            }
        }
    }
}

@Composable
private fun MessageAuditDialog(
    message: JarvisMessage,
    onDismiss: () -> Unit,
) {
    val c = OneUi.colors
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
            Text("Privacy audit", style = OneUi.type.sectionHeader, color = c.onSurface)
            Text(
                text = message.privacyBadge.ifBlank { if (message.isPrivateOnDevice) "Strictly on-device" else "Cloud Gemini" },
                style = OneUi.type.listSecondary,
                color = if (message.isPrivateOnDevice) c.positive else c.accent,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .clip(OneUiShapes.TileSmall)
                    .background(c.background)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                Text(
                    text = message.auditPayloadPreview.ifBlank { "No payload left this device." },
                    style = OneUi.type.caption,
                    color = c.onSurface,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OneUiCapsuleButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
internal fun AuditBadgeChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text = text, style = OneUi.type.caption, color = color, fontWeight = FontWeight.Medium)
    }
}
