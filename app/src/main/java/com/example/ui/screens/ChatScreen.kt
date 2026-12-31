package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.PendingRiskPrompt
import com.example.agent.RiskDecision
import com.example.data.db.ChatMessageEntity
import com.example.data.prefs.AgentSettings
import com.example.ui.components.RiskBadge
import com.example.ui.components.StatusDot
import com.example.ui.components.VoiceEqualizerBars
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoFontFamily
import org.json.JSONObject
import java.util.Locale

@Composable
fun ChatScreen(
    messages: List<ChatMessageEntity>,
    settings: AgentSettings,
    isConfigured: Boolean,
    accessibilityEnabled: Boolean,
    isRunning: Boolean,
    isSpeaking: Boolean,
    wakeState: com.example.voice.WakeState,
    lastWakeTranscript: String,
    statusLine: String,
    activePlan: List<String>,
    pendingPrompt: PendingRiskPrompt?,
    onSendGoal: (String) -> Unit,
    onStop: () -> Unit,
    onRespondRisk: (RiskDecision) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onTriggerManualWake: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearChat: () -> Unit,
    onOpenInspector: () -> Unit,
    onOpenSettings: () -> Unit,
    onRunLocalTool: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var composerText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotBlank()) {
                composerText = spoken
                onSendGoal(spoken)
                composerText = ""
            }
        }
    }

    LaunchedEffect(messages.size, pendingPrompt?.id) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
    ) {
        // Header Bar
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chat_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (isSpeaking) {
                                VoiceEqualizerBars(active = true)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusDot(
                                color = if (accessibilityEnabled) sem.connected else sem.risk,
                                pulse = isRunning
                            )
                            Text(
                                text = when {
                                    isRunning && statusLine.isNotBlank() -> statusLine
                                    accessibilityEnabled -> "Screen control ready"
                                    else -> "Tools ready · A11y off"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Voice mute / auto-speak toggle
                    IconButton(
                        onClick = {
                            if (isSpeaking) onStopSpeaking()
                            else onToggleAutoSpeak(!settings.autoSpeakReplies)
                        },
                        modifier = Modifier.testTag("chat_voice_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (settings.autoSpeakReplies) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = if (settings.autoSpeakReplies) "Mute voice replies" else "Enable voice replies",
                            tint = if (settings.autoSpeakReplies) sem.connected else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenInspector,
                        modifier = Modifier.testTag("chat_inspect_screen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountTree,
                            contentDescription = stringResource(R.string.chat_inspect_screen),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("chat_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = stringResource(R.string.chat_new_session),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
                // Quick Wake Word & Model selector pill strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isWakeOn = wakeState == com.example.voice.WakeState.STANDBY_LISTENING ||
                        wakeState == com.example.voice.WakeState.AWAKE_LISTENING_COMMAND ||
                        wakeState == com.example.voice.WakeState.PAUSED_SPEAKING
                    val isAwake = wakeState == com.example.voice.WakeState.AWAKE_LISTENING_COMMAND
                    Surface(
                        onClick = {
                            if (isAwake) onStop() else onToggleWakeWord(!settings.wakeWordEnabled)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isAwake -> sem.riskContainer
                            isWakeOn -> sem.connectedContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isAwake -> sem.risk.copy(alpha = 0.5f)
                                isWakeOn -> sem.connected.copy(alpha = 0.4f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("chat_wake_pill_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusDot(
                                color = when {
                                    isAwake -> sem.risk
                                    isWakeOn -> sem.connected
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                pulse = isWakeOn
                            )
                            Text(
                                text = when (wakeState) {
                                    com.example.voice.WakeState.AWAKE_LISTENING_COMMAND -> "Listening for command…"
                                    com.example.voice.WakeState.PAUSED_SPEAKING -> "Speaking…"
                                    com.example.voice.WakeState.STANDBY_LISTENING -> "\"Hey Jenny\" active"
                                    com.example.voice.WakeState.PERMISSION_REQUIRED -> "Allow mic"
                                    com.example.voice.WakeState.UNAVAILABLE -> "Speech unavailable"
                                    com.example.voice.WakeState.OFF -> "Enable \"Hey Jenny\""
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    isAwake -> sem.risk
                                    isWakeOn -> sem.connected
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenModelPicker,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("chat_model_chip_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = settings.modelName,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "Select model",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (wakeState == com.example.voice.WakeState.AWAKE_LISTENING_COMMAND && lastWakeTranscript.isNotBlank()) {
                    Text(
                        text = "Heard: \"$lastWakeTranscript\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.risk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 8.dp)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Main stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item(key = "welcome_hero") {
                    JennyWelcomeState(
                        isConfigured = isConfigured,
                        providerLabel = "${settings.provider.displayName} · ${settings.modelName}",
                        onOpenSettings = onOpenSettings,
                        onPromptSelected = { prompt -> onSendGoal(prompt) },
                        onRunLocalTool = onRunLocalTool
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    when (msg.role) {
                        "user" -> UserMessageBubble(msg.content)
                        "assistant" -> AssistantMessageBubble(
                            content = msg.content,
                            detailJson = msg.detailJson,
                            onSpeak = { onSpeakText(msg.content) }
                        )
                        "step" -> StepTraceCard(
                            content = msg.content,
                            detailJson = msg.detailJson
                        )
                        "risk", "handoff" -> RiskLogCard(
                            content = msg.content,
                            detailJson = msg.detailJson,
                            isHandoff = msg.role == "handoff"
                        )
                        else -> AssistantMessageBubble(
                            content = msg.content,
                            detailJson = msg.detailJson,
                            onSpeak = { onSpeakText(msg.content) }
                        )
                    }
                }
            }

            if (activePlan.isNotEmpty() && isRunning) {
                item(key = "active_plan") {
                    ActivePlanCard(steps = activePlan)
                }
            }
        }

        // RiskGuard / hand_to_user interactive gate
        AnimatedVisibility(
            visible = pendingPrompt != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            pendingPrompt?.let { prompt ->
                PendingConfirmationCard(
                    prompt = prompt,
                    onAllow = { onRespondRisk(RiskDecision.ALLOW) },
                    onDeny = { onRespondRisk(RiskDecision.DENY) },
                    onStop = { onRespondRisk(RiskDecision.STOP) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        // Composer
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Agent Jenny")
                            }
                            runCatching { speechLauncher.launch(intent) }
                        },
                        modifier = Modifier.testTag("chat_voice_input_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = stringResource(R.string.chat_voice_input),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    OutlinedTextField(
                        value = composerText,
                        onValueChange = { composerText = it },
                        placeholder = {
                            Text(
                                text = if (isRunning) "Send new instruction mid-task…" else stringResource(R.string.chat_input_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (composerText.isNotBlank()) {
                                    onSendGoal(composerText)
                                    composerText = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    if (isRunning && composerText.isBlank()) {
                        Surface(
                            onClick = onStop,
                            shape = CircleShape,
                            color = sem.danger,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_stop_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stringResource(R.string.chat_stop),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        val canSend = composerText.isNotBlank()
                        Surface(
                            onClick = {
                                if (canSend) {
                                    onSendGoal(composerText)
                                    composerText = ""
                                }
                            },
                            enabled = canSend,
                            shape = CircleShape,
                            color = if (canSend) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (isRunning) "Send mid-task update" else stringResource(R.string.chat_send),
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JennyWelcomeState(
    isConfigured: Boolean,
    providerLabel: String,
    onOpenSettings: () -> Unit,
    onPromptSelected: (String) -> Unit,
    onRunLocalTool: (String) -> Unit
) {
    val sem = LocalSemanticColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial hero card with compact bundled illustration
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF111113),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                Image(
                    painter = painterResource(R.drawable.img_agent_hero_1798189790034),
                    contentDescription = "Agent Jenny visual interface banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color(0xB8111113),
                                    Color(0xF0111113)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chat_empty_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFF4F4F6)
                    )
                    Text(
                        text = stringResource(R.string.chat_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB4B4C2)
                    )
                }
            }
        }

        // Provider setup callout if no key is configured yet
        if (!isConfigured) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, sem.risk.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = sem.risk,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.chat_setup_banner_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.chat_setup_banner_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("chat_open_settings_banner_button")
                    ) {
                        Text(stringResource(R.string.chat_open_settings))
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = sem.connectedContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusDot(color = sem.connected)
                    Text(
                        text = "Connected: $providerLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = sem.connected,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Offline instant tools (work with zero API key!)
        Text(
            text = "INSTANT ON-DEVICE TOOLS",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickChip("Battery & status", Icons.Outlined.PlayArrow) {
                onRunLocalTool("device_status")
            }
            QuickChip("List apps", Icons.Outlined.PlayArrow) {
                onRunLocalTool("list_apps")
            }
            QuickChip("Read clipboard", Icons.Outlined.PlayArrow) {
                onRunLocalTool("clipboard")
            }
        }

        // Quick AI task prompts
        Text(
            text = "TRY ASKING JENNY",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Set an alarm for 7:30 AM labeled Morning Run",
                "Check my battery and network status and read it aloud",
                "Search the web for today's top tech news",
                "Open Settings and help me inspect battery usage"
            ).forEach { suggestion ->
                Surface(
                    onClick = { onPromptSelected(suggestion) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun UserMessageBubble(content: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
            )
        }
    }
}

@Composable
private fun AssistantMessageBubble(
    content: String,
    detailJson: String,
    onSpeak: () -> Unit
) {
    val meta = remember(detailJson) {
        runCatching { if (detailJson.isNotBlank()) JSONObject(detailJson) else null }.getOrNull()
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Column(modifier = Modifier.padding(start = 15.dp, end = 6.dp, top = 11.dp, bottom = 6.dp)) {
                Text(
                    text = content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 9.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append("Jenny")
                            val steps = meta?.optInt("steps", 0) ?: 0
                            if (steps > 0) append(" · $steps step${if (steps == 1) "" else "s"}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = onSpeak) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read aloud with Agent Jenny's voice",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepTraceCard(
    content: String,
    detailJson: String
) {
    val sem = LocalSemanticColors.current
    var expanded by remember { mutableStateOf(false) }
    val json = remember(detailJson) {
        runCatching { if (detailJson.isNotBlank()) JSONObject(detailJson) else null }.getOrNull()
    }
    val action = json?.optString("action", "step").orEmpty()
    val status = json?.optString("status", "ok").orEmpty()
    val risk = json?.optString("risk", "Safe").orEmpty()
    val durationMs = json?.optLong("durationMs", 0L) ?: 0L
    val resultText = json?.optString("result", "").orEmpty()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = sem.codeSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (status == "ok") Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (status == "ok") sem.connected else sem.danger,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = action,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (risk.isNotBlank() && !risk.equals("Safe", ignoreCase = true)) {
                    RiskBadge(label = risk)
                }
                Spacer(Modifier.weight(1f))
                if (durationMs > 0) {
                    Text(
                        text = "${durationMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse step" else "Expand step",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) 10 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (expanded && resultText.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = resultText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun RiskLogCard(
    content: String,
    detailJson: String,
    isHandoff: Boolean
) {
    val sem = LocalSemanticColors.current
    val json = remember(detailJson) {
        runCatching { if (detailJson.isNotBlank()) JSONObject(detailJson) else null }.getOrNull()
    }
    val risk = json?.optString("risk", if (isHandoff) "Password" else "Risk").orEmpty()
    val state = json?.optString("state", "pending").orEmpty()
    val accent = if (isHandoff) sem.danger else sem.risk
    val bg = if (isHandoff) sem.dangerContainer else sem.riskContainer

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isHandoff) Icons.Rounded.PanTool else Icons.Rounded.Shield,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isHandoff) "Handed to user" else "RiskGuard · $risk",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent
                )
                Text(
                    text = content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (state != "pending") {
                Text(
                    text = state.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun ActivePlanCard(steps: List<String>) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "ACTIVE PLAN",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            steps.forEachIndexed { i, step ->
                Text(
                    text = "${i + 1}. $step",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun PendingConfirmationCard(
    prompt: PendingRiskPrompt,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val accent = if (prompt.isHandoff) sem.danger else sem.risk
    val bg = if (prompt.isHandoff) sem.dangerContainer else sem.riskContainer

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth()
    ) {
        PendingConfirmationContent(
            prompt = prompt,
            accent = accent,
            onAllow = onAllow,
            onDeny = onDeny,
            onStop = onStop
        )
    }
}

@Composable
private fun PendingConfirmationContent(
    prompt: PendingRiskPrompt,
    accent: Color,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PendingConfirmationHeader(prompt = prompt, accent = accent)
        Text(
            text = "${prompt.actionName}: ${prompt.targetSummary}",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = prompt.assessment.reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        PendingConfirmationActions(
            isHandoff = prompt.isHandoff,
            onAllow = onAllow,
            onDeny = onDeny,
            onStop = onStop
        )
    }
}

@Composable
private fun PendingConfirmationHeader(
    prompt: PendingRiskPrompt,
    accent: Color
) {
    val icon = if (prompt.isHandoff) Icons.Rounded.PanTool else Icons.Rounded.Shield
    val title = if (prompt.isHandoff) "Your turn — handoff active" else "RiskGuard paused this action"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = accent
        )
        Spacer(Modifier.weight(1f))
        RiskBadge(label = prompt.assessment.level.label)
    }
}

@Composable
private fun PendingConfirmationActions(
    isHandoff: Boolean,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
    onStop: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onAllow,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("risk_allow_button")
        ) {
            Text(if (isHandoff) "Resume" else "Allow once")
        }
        if (!isHandoff) {
            OutlinedButton(
                onClick = onDeny,
                modifier = Modifier.testTag("risk_deny_button")
            ) {
                Text("Deny")
            }
        }
        OutlinedButton(
            onClick = onStop,
            modifier = Modifier.testTag("risk_stop_button")
        ) {
            Text("Stop")
        }
    }
}
