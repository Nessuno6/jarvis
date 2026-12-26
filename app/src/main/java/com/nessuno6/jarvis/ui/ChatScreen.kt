package com.nessuno6.jarvis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nessuno6.jarvis.R
import com.nessuno6.jarvis.ai.GoogleGeminiClient
import com.nessuno6.jarvis.data.ChatSession
import com.nessuno6.jarvis.data.JarvisAction
import com.nessuno6.jarvis.data.JarvisActionType
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiAction
import com.nessuno6.jarvis.oneui.OneUiBottomEdgeVeil
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiCardGroup
import com.nessuno6.jarvis.oneui.OneUiDimens
import com.nessuno6.jarvis.oneui.OneUiGray
import com.nessuno6.jarvis.oneui.OneUiListRow
import com.nessuno6.jarvis.oneui.OneUiShapes
import com.nessuno6.jarvis.oneui.OneUiTopActionPill
import com.nessuno6.jarvis.oneui.OneUiTopEdgeVeil
import com.nessuno6.jarvis.oneui.RecoilKind
import com.nessuno6.jarvis.oneui.oneUiGlass
import com.nessuno6.jarvis.oneui.recoilClickable
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun ChatScreen(
    state: JarvisUiState,
    vm: JarvisViewModel,
    isWide: Boolean,
    isExpanded: Boolean,
    isShortHeight: Boolean,
    hazeState: HazeState,
    bottomBar: (@Composable (Modifier) -> Unit)?,
    onToggleVoiceInput: () -> Unit,
) {
    val c = OneUi.colors
    var showSessionsDialog by rememberSaveable { mutableStateOf(false) }

    Row(Modifier.fillMaxSize()) {
        // Expanded tablet / DeX list-detail: persistent sessions pane alongside chat
        if (isExpanded) {
            SessionsSidebarPane(
                sessions = state.sessions,
                activeSessionId = state.activeSessionId,
                isEphemeral = state.isEphemeralSession,
                onSelect = vm::openSession,
                onDelete = vm::deleteSession,
                onNewChat = { vm.startNewSession(ephemeral = false) },
                onPrivateChat = { vm.startNewSession(ephemeral = true) },
            )
        }

        val listState = rememberLazyListState()
        LaunchedEffect(state.messages.size, state.isThinking) {
            if (state.messages.isNotEmpty()) {
                listState.animateScrollToItem((state.messages.size - 1).coerceAtLeast(0))
            }
        }

        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val composerBottomPadding = if (bottomBar != null) {
            OneUiDimens.BottomNavHeight + OneUiDimens.BottomNavOffset + 12.dp
        } else {
            16.dp
        }
        val listBottomClearance = navBottom + composerBottomPadding + 84.dp

        Box(Modifier.weight(1f).fillMaxHeight()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().hazeSource(hazeState),
                contentPadding = PaddingValues(
                    start = OneUiDimens.PageMargin,
                    end = OneUiDimens.PageMargin,
                    top = if (isShortHeight) 68.dp else 96.dp,
                    bottom = listBottomClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (state.messages.isEmpty()) {
                    item(key = "jarvis-hero-empty") {
                        JarvisEmptyHero(
                            state = state,
                            isShortHeight = isShortHeight,
                            onPromptClick = { vm.sendMessage(it) },
                            onOpenPrivacy = { vm.selectTab(2) },
                            onOpenApps = { vm.selectTab(1) },
                        )
                    }
                } else {
                    items(state.messages, key = { it.id }) { msg ->
                        ChatBubbleItem(
                            message = msg,
                            onInspectAudit = { vm.inspectMessageAudit(msg) },
                            onExecuteAction = vm::executeAction,
                        )
                    }
                    if (state.isThinking) {
                        item(key = "jarvis-thinking") {
                            ThinkingCard(
                                label = if (state.privacyMode == PrivacyMode.ON_DEVICE_ONLY) {
                                    "Jarvis is thinking on-device..."
                                } else {
                                    "Jarvis is filtering context & reasoning..."
                                },
                            )
                        }
                    }
                }
            }

            // Progressive edge veils
            OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))
            OneUiBottomEdgeVeil(
                hazeState = hazeState,
                modifier = Modifier.align(Alignment.BottomCenter),
                height = if (bottomBar != null) 156.dp else 110.dp,
            )

            // Top bar: Left privacy pill + Right One UI 48dp glass action pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(top = OneUiDimens.TopPillTopOffset, start = 12.dp)
                    .height(OneUiDimens.TopPillHeight)
                    .oneUiGlass(hazeState, CircleShape)
                    .recoilClickable(RecoilKind.Button, CircleShape) { vm.selectTab(2) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painterResource(R.drawable.oui_tw_ic_ai_assistant),
                    contentDescription = "Jarvis",
                    tint = if (state.isEphemeralSession) c.positive else c.accent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = if (state.isEphemeralSession) "Jarvis · Private" else "Jarvis",
                    style = OneUi.type.button,
                    color = c.onSurface,
                )
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(
                            if (state.privacyMode == PrivacyMode.ON_DEVICE_ONLY) c.positive.copy(alpha = 0.16f)
                            else c.accent.copy(alpha = 0.14f),
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = state.privacyMode.shortLabel,
                        style = OneUi.type.caption,
                        color = if (state.privacyMode == PrivacyMode.ON_DEVICE_ONLY) c.positive else c.accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            val topActions = buildList {
                if (!isExpanded && state.sessions.isNotEmpty()) {
                    add(
                        OneUiAction(
                            // ONEUI-FALLBACK: search
                            icon = painterResource(R.drawable.jrv_ic_search),
                            label = "History",
                            onClick = { showSessionsDialog = true },
                        ),
                    )
                }
                add(
                    OneUiAction(
                        // ONEUI-FALLBACK: lock
                        icon = painterResource(R.drawable.jrv_ic_lock),
                        label = if (state.isEphemeralSession) "Exit private session" else "Start private session",
                        onClick = vm::toggleEphemeralSession,
                    ),
                )
                add(
                    OneUiAction(
                        icon = painterResource(R.drawable.oui_tw_ic_ab_edit_mtrl),
                        label = "New chat",
                        onClick = { vm.startNewSession(ephemeral = false) },
                    ),
                )
            }
            OneUiTopActionPill(
                actions = topActions,
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = OneUiDimens.TopPillTopOffset, end = OneUiDimens.TopPillEndMargin),
            )

            // Thumb-zone floating glass composer + floating bottom navigation capsule
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                JarvisComposerPill(
                    draft = state.inputDraft,
                    isListening = state.isListeningVoice,
                    isThinking = state.isThinking,
                    isEphemeral = state.isEphemeralSession,
                    hazeState = hazeState,
                    onDraftChange = vm::updateDraft,
                    onToggleVoice = onToggleVoiceInput,
                    onSendOnDevice = { vm.sendMessage(forceOnDevice = true) },
                    onSend = { vm.sendMessage(forceOnDevice = false) },
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                if (bottomBar != null) {
                    bottomBar(Modifier.padding(bottom = OneUiDimens.BottomNavOffset))
                } else {
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showSessionsDialog) {
        SessionsModalDialog(
            sessions = state.sessions,
            activeSessionId = state.activeSessionId,
            onSelect = {
                vm.openSession(it)
                showSessionsDialog = false
            },
            onDelete = vm::deleteSession,
            onDismiss = { showSessionsDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JarvisEmptyHero(
    state: JarvisUiState,
    isShortHeight: Boolean,
    onPromptClick: (String) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenApps: () -> Unit,
) {
    val c = OneUi.colors
    val connectedCount = state.ecosystemApps.count { it.connected }
    val activeKeyReady = state.apiKeys.any { it.enabled } || state.siAiConfig?.hasApiKeys == true
    val modelLabel = GoogleGeminiClient.displayNameFor(state.selectedModel)

    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(top = if (isShortHeight) 8.dp else 36.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (isShortHeight) 52.dp else 72.dp)
                .clip(CircleShape)
                .background(c.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.oui_tw_ic_ai_assistant),
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(if (isShortHeight) 28.dp else 38.dp),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (state.isEphemeralSession) "Private Session" else "Hi, I'm Jarvis",
                style = if (isShortHeight) OneUi.type.toolbarTitle else OneUi.type.hero,
                color = c.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (state.isEphemeralSession) {
                    "Zero disk history · FLAG_SECURE active · PII redaction enabled"
                } else {
                    "Your privacy-first assistant linked with $connectedCount of your apps"
                },
                style = OneUi.type.heroSubtitle,
                color = c.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusPillChip(
                text = if (activeKeyReady) "$modelLabel · store=false" else "Add Google API key",
                accent = if (activeKeyReady) c.accent else c.warning,
                onClick = onOpenPrivacy,
            )
            StatusPillChip(
                text = "${state.privacyMode.label} · PII ${if (state.redactPiiBeforeCloud) "Redacted" else "Off"}",
                accent = c.positive,
                onClick = onOpenPrivacy,
            )
            StatusPillChip(
                text = "$connectedCount linked apps",
                accent = c.onSurfaceVariant,
                onClick = onOpenApps,
            )
        }

        OneUiCardGroup {
            val suggestions = listOf(
                "What's on my calendar today?" to "Checked strictly on-device via System Intelligence",
                "Check my paired devices battery" to "Reads Better Ecosystem Services locally",
                "Open NowBrief and summarize my day" to "Links directly to NowBrief & local calendar",
                "Draft a clean shopping list and save it to My Collection" to "Creates a one-tap Save to My Collection action",
            )
            suggestions.forEachIndexed { i, (prompt, hint) ->
                OneUiListRow(
                    title = prompt,
                    summary = hint,
                    leadingIcon = painterResource(
                        when (i) {
                            // ONEUI-FALLBACK: calendar_today
                            0 -> R.drawable.jrv_ic_calendar
                            1 -> R.drawable.oui_list_ic_mobile
                            2 -> R.drawable.oui_ic_news
                            else -> R.drawable.oui_tw_ic_ab_edit_mtrl
                        },
                    ),
                    showDivider = i < suggestions.lastIndex,
                    onClick = { onPromptClick(prompt) },
                )
            }
        }
    }
}

@Composable
private fun StatusPillChip(text: String, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(OneUi.colors.surface)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text = text, style = OneUi.type.caption, color = accent, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ChatBubbleItem(
    message: JarvisMessage,
    onInspectAudit: () -> Unit,
    onExecuteAction: (JarvisAction) -> Unit,
) {
    val c = OneUi.colors
    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start,
    ) {
        if (message.isUser) {
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .clip(OneUiShapes.Card)
                    .background(c.accent)
                    .padding(horizontal = 18.dp, vertical = 13.dp),
            ) {
                Text(
                    text = message.text,
                    style = OneUi.type.body,
                    color = OneUiGray.G01,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(OneUiShapes.Card)
                    .background(c.surface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            painterResource(R.drawable.oui_tw_ic_ai_assistant),
                            contentDescription = null,
                            tint = if (message.isPrivateOnDevice) c.positive else c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Jarvis",
                            style = OneUi.type.sectionLabel,
                            color = c.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (message.isPrivateOnDevice) c.positive.copy(alpha = 0.14f)
                                else c.accent.copy(alpha = 0.14f),
                            )
                            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onInspectAudit)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (message.isPrivateOnDevice) "On-device · Audit" else "Cloud · Audit",
                            style = OneUi.type.caption,
                            color = if (message.isPrivateOnDevice) c.positive else c.accent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Text(
                    text = message.text,
                    style = OneUi.type.body,
                    color = c.onSurface,
                )

                if (message.privacyBadge.isNotBlank()) {
                    Text(
                        text = message.privacyBadge,
                        style = OneUi.type.caption,
                        color = c.onSurfaceVariant,
                    )
                }

                if (message.actions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        message.actions.forEach { action ->
                            ActionChipPill(action = action, onClick = { onExecuteAction(action) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionChipPill(action: JarvisAction, onClick: () -> Unit) {
    val c = OneUi.colors
    val iconRes = when (action.type) {
        JarvisActionType.OPEN_APP -> R.drawable.oui_subscreen_notification_icon_open_app
        JarvisActionType.SAVE_TO_MY_COLLECTION -> R.drawable.oui_tw_ic_ab_edit_mtrl
        JarvisActionType.SAVE_TO_SAMSUNG_NOTES -> R.drawable.oui_tw_ic_ab_edit_mtrl
        // ONEUI-FALLBACK: calendar_today
        JarvisActionType.ADD_CALENDAR_EVENT -> R.drawable.jrv_ic_calendar
        JarvisActionType.PROPOSE_SI_ACTION -> R.drawable.oui_ic_summarize_notification
        JarvisActionType.SET_ALARM, JarvisActionType.SET_TIMER -> R.drawable.oui_tw_ic_audio_alarm_mtrl
        JarvisActionType.OPEN_NOW_BRIEF -> R.drawable.oui_ic_news
        // ONEUI-FALLBACK: link
        JarvisActionType.OPEN_URL, JarvisActionType.OPEN_MAPS -> R.drawable.jrv_ic_link
        JarvisActionType.CALL_PHONE -> R.drawable.oui_ic_audio_call
        // ONEUI-FALLBACK: share
        JarvisActionType.SEND_EMAIL -> R.drawable.jrv_ic_share
        JarvisActionType.PLAY_SPOTIFY -> R.drawable.oui_ic_audio_media_note_solid
        // ONEUI-FALLBACK: content_copy
        JarvisActionType.COPY_TEXT -> R.drawable.jrv_ic_copy
    }
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(c.surfaceContainer)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = c.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = action.label,
            style = OneUi.type.chip,
            color = c.onSurface,
            maxLines = 1,
        )
    }
}


@Composable
private fun ThinkingCard(label: String) {
    val c = OneUi.colors
    Row(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .clip(OneUiShapes.Card)
            .background(c.surface)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painterResource(R.drawable.oui_tw_ic_ai_assistant),
            contentDescription = null,
            tint = c.accent,
            modifier = Modifier.size(20.dp),
        )
        Text(text = label, style = OneUi.type.body, color = c.onSurfaceVariant)
    }
}

@Composable
private fun JarvisComposerPill(
    draft: String,
    isListening: Boolean,
    isThinking: Boolean,
    isEphemeral: Boolean,
    hazeState: HazeState,
    onDraftChange: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onSendOnDevice: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .oneUiGlass(hazeState, shape)
            .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (draft.isEmpty()) {
                Text(
                    text = when {
                        isListening -> "Listening on-device..."
                        isEphemeral -> "Ask Jarvis privately..."
                        else -> "Ask Jarvis anything..."
                    },
                    style = OneUi.type.body,
                    color = if (isListening) c.accent else c.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = OneUi.type.body.copy(color = c.onSurface),
                cursorBrush = SolidColor(c.accent),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (draft.isNotBlank() && !isThinking) onSend() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Voice button
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isListening) c.negative.copy(alpha = 0.16f) else Color.Transparent)
                .recoilClickable(RecoilKind.Button, CircleShape, onClick = onToggleVoice),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(
                    if (isListening) {
                        // ONEUI-FALLBACK: stop
                        R.drawable.jrv_ic_stop
                    } else {
                        R.drawable.oui_ic_foldable_voice
                    },
                ),
                contentDescription = if (isListening) "Stop voice input" else "Voice input",
                tint = if (isListening) c.negative else c.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }

        if (draft.isNotBlank() && !isThinking) {
            // Force strictly on-device send for this single message
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .recoilClickable(RecoilKind.Button, CircleShape, onClick = onSendOnDevice),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    // ONEUI-FALLBACK: lock
                    painterResource(R.drawable.jrv_ic_lock),
                    contentDescription = "Send strictly on-device",
                    tint = c.positive,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Send button
        val canSend = draft.isNotBlank() && !isThinking
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (canSend) c.accent else c.surfaceContainer)
                .recoilClickable(RecoilKind.Button, CircleShape, enabled = canSend, onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.oui_ic_foldable_send),
                contentDescription = "Send",
                tint = if (canSend) Color.White else c.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SessionsSidebarPane(
    sessions: List<ChatSession>,
    activeSessionId: String,
    isEphemeral: Boolean,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNewChat: () -> Unit,
    onPrivateChat: () -> Unit,
) {
    val c = OneUi.colors
    Column(
        modifier = Modifier
            .width(268.dp)
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 6.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OneUiCapsuleButton(text = "New", modifier = Modifier.weight(1f), onClick = onNewChat)
            OneUiCapsuleButton(
                text = if (isEphemeral) "Private ●" else "Private",
                modifier = Modifier.weight(1f),
                onClick = onPrivateChat,
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(sessions, key = { it.id }) { s ->
                val selected = s.id == activeSessionId && !isEphemeral
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) c.surface else Color.Transparent)
                        .recoilClickable(RecoilKind.List, RoundedCornerShape(16.dp)) { onSelect(s.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.title.ifBlank { "Conversation" },
                        style = OneUi.type.body,
                        color = if (selected) c.accent else c.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .recoilClickable(RecoilKind.Button, CircleShape) { onDelete(s.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            // ONEUI-FALLBACK: delete
                            painterResource(R.drawable.jrv_ic_trash),
                            contentDescription = "Delete session",
                            tint = c.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionsModalDialog(
    sessions: List<ChatSession>,
    activeSessionId: String,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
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
                .heightIn(max = 480.dp)
                .clip(OneUiShapes.Panel)
                .background(c.surface)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Local conversations", style = OneUi.type.sectionHeader, color = c.onSurface)
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(sessions, key = { it.id }) { s ->
                    OneUiListRow(
                        title = s.title.ifBlank { "Conversation" },
                        summary = "${s.messageCount} messages · Stored locally only",
                        value = if (s.id == activeSessionId) "Active" else null,
                        showDivider = true,
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .recoilClickable(RecoilKind.Button, CircleShape) { onDelete(s.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    // ONEUI-FALLBACK: delete
                                    painterResource(R.drawable.jrv_ic_trash),
                                    contentDescription = "Delete",
                                    tint = c.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                        onClick = { onSelect(s.id) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OneUiCapsuleButton(text = "Close", onClick = onDismiss)
            }
        }
    }
}
