package com.nessuno6.jarvis.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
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
import com.nessuno6.jarvis.oneui.OneUiDuration
import com.nessuno6.jarvis.oneui.OneUiEasing
import com.nessuno6.jarvis.oneui.OneUiShapes
import com.nessuno6.jarvis.oneui.OneUiTextButton
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Composable
fun JarvisRoot(
    vm: JarvisViewModel,
    onRequestSiPermission: () -> Unit,
    onRequestBesConnection: () -> Unit,
    onToggleVoiceInput: () -> Unit,
    onToggleNowBarLive: (Boolean) -> Unit,
    onRequestBiometricUnlock: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val c = OneUi.colors
    val scope = rememberCoroutineScope()

    if (!state.isUnlocked && state.biometricLockEnabled) {
        BiometricLockOverlay(onUnlock = onRequestBiometricUnlock)
        return
    }

    BackHandler(enabled = state.isSettingsOpen) {
        vm.setSettingsOpen(false)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
    ) {
        val isWide = maxWidth >= 600.dp
        val isExpanded = maxWidth >= 840.dp
        val isShortHeight = maxHeight < 480.dp
        val hazeState = remember { HazeState() }

        AnimatedContent(
            targetState = state.isSettingsOpen,
            transitionSpec = {
                if (targetState) {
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
            label = "jarvis_screen_nav",
        ) { settingsOpen ->
            if (!settingsOpen) {
                ChatScreen(
                    state = state,
                    vm = vm,
                    isExpanded = isExpanded,
                    isShortHeight = isShortHeight,
                    hazeState = hazeState,
                    onOpenSettings = { vm.setSettingsOpen(true) },
                    onToggleVoiceInput = onToggleVoiceInput,
                )
            } else {
                SettingsScreen(
                    state = state,
                    vm = vm,
                    isWide = isWide,
                    hazeState = hazeState,
                    onBack = { vm.setSettingsOpen(false) },
                    onRequestSiPermission = onRequestSiPermission,
                    onRequestBesConnection = onRequestBesConnection,
                    onToggleNowBarLive = onToggleNowBarLive,
                )
            }
        }

        // One UI floating toast pill
        AnimatedVisibility(
            visible = state.toastMessage != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 92.dp, start = 20.dp, end = 20.dp),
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

        state.pendingCloudApproval?.let { approval ->
            CloudConfirmationDialog(
                approval = approval,
                onDismiss = vm::dismissPendingCloudApproval,
                onConfirmCloud = { scope.launch { approval.onConfirmCloud() } },
                onForceOnDevice = { scope.launch { approval.onForceOnDevice() } },
            )
        }

        state.inspectingMessage?.let { msg ->
            MessageAuditDialog(
                message = msg,
                onDismiss = { vm.inspectMessageAudit(null) },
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
                painterResource(R.drawable.ic_jarvis_nowbar),
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(44.dp),
            )
            Text("Jarvis is locked", style = OneUi.type.toolbarTitle, color = c.onSurface)
            Text(
                "Verify your identity to continue.",
                style = OneUi.type.body,
                color = c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OneUiCapsuleButton(text = "Unlock", onClick = onUnlock)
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
                .heightIn(max = 520.dp)
                .clip(OneUiShapes.Panel)
                .background(c.surface)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Send to Google Gemini?", style = OneUi.type.sectionHeader, color = c.onSurface)
            Text("${approval.targetModel} · store=false", style = OneUi.type.caption, color = c.accent)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AuditBadgeChip(
                    text = if (approval.redactedCount > 0) "${approval.redactedCount} PII redacted" else "0 PII",
                    color = c.positive,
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
                    .heightIn(max = 200.dp)
                    .clip(OneUiShapes.TileSmall)
                    .background(c.background)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                Text(text = approval.redactedPreview, style = OneUi.type.caption, color = c.onSurface)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OneUiTextButton(text = "On-device", onClick = onForceOnDevice)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OneUiTextButton(text = "Cancel", onClick = onDismiss)
                    OneUiCapsuleButton(text = "Send", onClick = onConfirmCloud)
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
                    .heightIn(max = 240.dp)
                    .clip(OneUiShapes.TileSmall)
                    .background(c.background)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
            ) {
                Text(
                    text = message.auditPayloadPreview.ifBlank { "Zero data left this device." },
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
