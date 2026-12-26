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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nessuno6.jarvis.R
import com.nessuno6.jarvis.data.ChatSession
import com.nessuno6.jarvis.data.JarvisAction
import com.nessuno6.jarvis.data.JarvisActionType
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.oneui.OneUi
import com.nessuno6.jarvis.oneui.OneUiAction
import com.nessuno6.jarvis.oneui.OneUiCapsuleButton
import com.nessuno6.jarvis.oneui.OneUiDimens
import com.nessuno6.jarvis.oneui.OneUiGray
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
    isExpanded: Boolean,
    isShortHeight: Boolean,
    hazeState: HazeState,
    onOpenSettings: () -> Unit,
    onToggleVoiceInput: () -> Unit,
) {
    val c = OneUi.colors

    Box(Modifier.fillMaxSize().background(c.background)) {
        // Full-screen U-shaped ambient orange aura (copied from My Collection audio recorder)
        JarvisOrangeAuraBackground(
            isListening = state.isListeningVoice,
            isThinking = state.isThinking,
            rmsLevel = state.voiceRmsLevel,
        )

        Row(Modifier.fillMaxSize()) {
            // Expanded tablet / DeX: subtle left history rail
            if (isExpanded && state.sessions.isNotEmpty()) {
                SimpleSessionsRail(
                    sessions = state.sessions,
                    activeSessionId = state.activeSessionId,
                    isEphemeral = state.isEphemeralSession,
                    onSelect = vm::openSession,
                    onDelete = vm::deleteSession,
                    onNewChat = { vm.startNewSession(ephemeral = false) },
                )
            }

            val listState = rememberLazyListState()
            LaunchedEffect(state.messages.size, state.isThinking) {
                if (state.messages.isNotEmpty()) {
                    listState.animateScrollToItem((state.messages.size - 1).coerceAtLeast(0))
                }
            }

            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

            Box(Modifier.weight(1f).fillMaxHeight()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().hazeSource(hazeState),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = if (isShortHeight) 64.dp else 88.dp,
                        bottom = navBottom + 112.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (state.messages.isEmpty()) {
                        item(key = "jarvis-calm-hero") {
                            CalmJarvisHero(
                                isEphemeral = state.isEphemeralSession,
                                isListening = state.isListeningVoice,
                                isShortHeight = isShortHeight,
                                onPromptClick = { vm.sendMessage(it) },
                            )
                        }
                    } else {
                        items(state.messages, key = { it.id }) { msg ->
                            SimpleChatBubble(
                                message = msg,
                                onInspectAudit = { vm.inspectMessageAudit(msg) },
                                onExecuteAction = vm::executeAction,
                            )
                        }
                        if (state.isThinking) {
                            item(key = "jarvis-thinking") {
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = 640.dp)
                                        .fillMaxWidth()
                                        .clip(OneUiShapes.Card)
                                        .background(c.surface.copy(alpha = 0.92f))
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    JarvisOrangeEqualizerBars(active = true, rmsLevel = 0.55f)
                                    Text("Thinking...", style = OneUi.type.body, color = c.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                OneUiTopEdgeVeil(hazeState, Modifier.align(Alignment.TopCenter))

                // Minimal top-left wordmark (clean, zero clutter)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(top = OneUiDimens.TopPillTopOffset + 8.dp, start = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_jarvis_nowbar),
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = if (state.isEphemeralSession) "Jarvis · Private" else "Jarvis",
                        style = OneUi.type.toolbarTitle,
                        color = c.onSurface,
                    )
                }

                // Minimal top-right 48dp glass pill: just New chat + Settings
                OneUiTopActionPill(
                    actions = listOf(
                        OneUiAction(
                            icon = painterResource(R.drawable.oui_tw_ic_ab_edit_mtrl),
                            label = "New chat",
                            onClick = { vm.startNewSession(ephemeral = false) },
                        ),
                        OneUiAction(
                            icon = painterResource(R.drawable.oui_tw_ic_ab_setting_mtrl),
                            label = "Settings",
                            onClick = onOpenSettings,
                        ),
                    ),
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = OneUiDimens.TopPillTopOffset, end = OneUiDimens.TopPillEndMargin),
                )

                // Iconic floating Bixby/My Collection style orange capsule in the thumb zone
                JarvisFloatingVoiceComposer(
                    draft = state.inputDraft,
                    isListening = state.isListeningVoice,
                    isThinking = state.isThinking,
                    isEphemeral = state.isEphemeralSession,
                    rmsLevel = state.voiceRmsLevel,
                    hazeState = hazeState,
                    onDraftChange = vm::updateDraft,
                    onToggleVoice = onToggleVoiceInput,
                    onSend = { vm.sendMessage(forceOnDevice = false) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalmJarvisHero(
    isEphemeral: Boolean,
    isListening: Boolean,
    isShortHeight: Boolean,
    onPromptClick: (String) -> Unit,
) {
    val c = OneUi.colors
    Column(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(top = if (isShortHeight) 16.dp else 110.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Luminous J.A.R.V.I.S. orange core emblem
        Box(
            modifier = Modifier
                .size(if (isShortHeight) 54.dp else 72.dp)
                .clip(CircleShape)
                .background(JarvisBrand.OrangeGradient),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_jarvis_nowbar),
                contentDescription = null,
                tint = OneUiGray.G01,
                modifier = Modifier.size(if (isShortHeight) 30.dp else 40.dp),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = when {
                    isListening -> "Listening..."
                    isEphemeral -> "Private session"
                    else -> "How can I help?"
                },
                style = if (isShortHeight) OneUi.type.toolbarTitle else OneUi.type.hero,
                color = c.onSurface,
                textAlign = TextAlign.Center,
            )
        }

        // Just 3 ultra-clean quick pills — no clutter
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickPromptPill("Calendar today") { onPromptClick("What's on my calendar today?") }
            QuickPromptPill("Device batteries") { onPromptClick("Check my paired devices battery") }
            QuickPromptPill("Open NowBrief") { onPromptClick("Open NowBrief") }
        }
    }
}

@Composable
private fun QuickPromptPill(label: String, onClick: () -> Unit) {
    val c = OneUi.colors
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(c.surface.copy(alpha = 0.88f))
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(text = label, style = OneUi.type.chip, color = c.onSurface)
    }
}

@Composable
private fun SimpleChatBubble(
    message: JarvisMessage,
    onInspectAudit: () -> Unit,
    onExecuteAction: (JarvisAction) -> Unit,
) {
    val c = OneUi.colors
    Column(
        modifier = Modifier
            .widthIn(max = 620.dp)
            .fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start,
    ) {
        if (message.isUser) {
            Box(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .clip(OneUiShapes.Card)
                    .background(JarvisBrand.OrangePillGradient)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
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
                    .background(c.surface.copy(alpha = 0.94f))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = message.text,
                    style = OneUi.type.body,
                    color = c.onSurface,
                )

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

                // Minimal 1-line engine/privacy footer (tap to inspect full audit)
                Text(
                    text = if (message.isPrivateOnDevice) {
                        "On-device · ${message.engineLabel.ifBlank { "Private" }}"
                    } else {
                        "${message.engineLabel.ifBlank { "Gemini" }} · store=false"
                    },
                    style = OneUi.type.caption,
                    color = if (message.isPrivateOnDevice) c.positive else c.onSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onInspectAudit)
                        .padding(vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ActionChipPill(action: JarvisAction, onClick: () -> Unit) {
    val c = OneUi.colors
    val iconRes = when (action.type) {
        JarvisActionType.OPEN_APP -> R.drawable.oui_subscreen_notification_icon_open_app
        JarvisActionType.SAVE_TO_MY_COLLECTION, JarvisActionType.SAVE_TO_SAMSUNG_NOTES -> R.drawable.oui_tw_ic_ab_edit_mtrl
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
            .height(34.dp)
            .clip(CircleShape)
            .background(c.surfaceContainer)
            .recoilClickable(RecoilKind.Button, CircleShape, onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(iconRes), null, tint = c.accent, modifier = Modifier.size(15.dp))
        Text(text = action.label, style = OneUi.type.chip, color = c.onSurface, maxLines = 1)
    }
}

/**
 * Floating bottom capsule modeled directly after My Collection's `VoiceCaptureOverlayActivity` pill:
 * glowing J.A.R.V.I.S. badge · clean input · live 4-bar orange equalizer / send button.
 */
@Composable
private fun JarvisFloatingVoiceComposer(
    draft: String,
    isListening: Boolean,
    isThinking: Boolean,
    isEphemeral: Boolean,
    rmsLevel: Float,
    hazeState: HazeState,
    onDraftChange: (String) -> Unit,
    onToggleVoice: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OneUi.colors
    val pillShape = RoundedCornerShape(28.dp)

    Column(
        modifier = modifier
            .shadow(
                elevation = if (c.isDark) 0.dp else 10.dp,
                shape = pillShape,
                ambientColor = JarvisBrand.VibrantOrange.copy(alpha = 0.22f),
                spotColor = JarvisBrand.VibrantOrange.copy(alpha = 0.22f),
            )
            .oneUiGlass(hazeState, pillShape)
            .padding(top = 6.dp, bottom = 8.dp, start = 14.dp, end = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Subtle top grab handle matching My Collection's floating voice recorder pill
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(c.divider),
        )
        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(JarvisBrand.OrangeGradient),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_jarvis_nowbar),
                    contentDescription = null,
                    tint = OneUiGray.G01,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.width(12.dp))

            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) {
                    Text(
                        text = when {
                            isListening -> "Listening..."
                            isEphemeral -> "Ask privately..."
                            else -> "Ask Jarvis"
                        },
                        style = OneUi.type.listPrimary.copy(fontWeight = FontWeight.Medium),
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

            Spacer(Modifier.width(8.dp))

            if (isListening) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onToggleVoice),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        // ONEUI-FALLBACK: close
                        painterResource(R.drawable.jrv_ic_close),
                        contentDescription = "Stop listening",
                        tint = c.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
            }

            if (draft.isNotBlank() && !isListening) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(JarvisBrand.OrangeGradient)
                        .recoilClickable(RecoilKind.Button, CircleShape, enabled = !isThinking, onClick = onSend),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.oui_ic_foldable_send),
                        contentDescription = "Send",
                        tint = OneUiGray.G01,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                // Live 4-bar animated orange equalizer button (copied from My Collection recorder)
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .recoilClickable(RecoilKind.Button, CircleShape, onClick = onToggleVoice)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    JarvisOrangeEqualizerBars(
                        active = isListening || isThinking,
                        rmsLevel = if (isThinking) 0.55f else rmsLevel,
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleSessionsRail(
    sessions: List<ChatSession>,
    activeSessionId: String,
    isEphemeral: Boolean,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNewChat: () -> Unit,
) {
    val c = OneUi.colors
    Column(
        modifier = Modifier
            .width(240.dp)
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OneUiCapsuleButton(text = "New chat", modifier = Modifier.fillMaxWidth(), onClick = onNewChat)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(sessions, key = { it.id }) { s ->
                val selected = s.id == activeSessionId && !isEphemeral
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(OneUiShapes.TileSmall)
                        .background(if (selected) c.surface.copy(alpha = 0.9f) else Color.Transparent)
                        .recoilClickable(RecoilKind.List, OneUiShapes.TileSmall) { onSelect(s.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = s.title.ifBlank { "Chat" },
                        style = OneUi.type.body,
                        color = if (selected) c.accent else c.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .recoilClickable(RecoilKind.Button, CircleShape) { onDelete(s.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            // ONEUI-FALLBACK: delete
                            painterResource(R.drawable.jrv_ic_trash),
                            contentDescription = "Delete",
                            tint = c.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
