package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.agent.InstalledAppInfo
import com.example.data.ai.KeySource
import com.example.data.prefs.AgentSettings
import com.example.data.prefs.AiProvider
import com.example.ui.ConnectionTestState
import com.example.ui.components.SectionLabel
import com.example.ui.components.StatusDot
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.ThemeMode
import com.example.voice.VoiceOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AgentSettings,
    accessibilityEnabled: Boolean,
    overlayPermissionGranted: Boolean,
    overlayPinned: Boolean,
    selectedVoiceLabel: String,
    availableVoices: List<VoiceOption>,
    isSpeaking: Boolean,
    wakeState: com.example.voice.WakeState,
    lastWakeTranscript: String,
    modelCount: Int,
    keySource: KeySource,
    connectionTest: ConnectionTestState,
    installedApps: List<InstalledAppInfo>,
    getStoredKey: (AiProvider) -> String,
    onSelectProvider: (AiProvider) -> Unit,
    onModelChange: (String) -> Unit,
    onOpenModelPicker: () -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onSaveApiKey: (AiProvider, String) -> Unit,
    onTestConnection: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onSetHoverOverlayEnabled: (Boolean) -> Unit,
    onTogglePinnedOverlay: () -> Unit,
    onOpenInspector: () -> Unit,
    onLoadInstalledApps: () -> Unit,
    onPreviewVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetSpeakSteps: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onSetWakeInBackground: (Boolean) -> Unit,
    onSetSpeakWakeGreeting: (Boolean) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSetVoicePitch: (Float) -> Unit,
    onSetVoiceRate: (Float) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetMaxSteps: (Int) -> Unit,
    onSetAttachScreenshots: (Boolean) -> Unit,
    onUpdateRisk: (Boolean?, Boolean?, Boolean?, Boolean?, Boolean?) -> Unit,
    deviceSummary: String,
    errorLogText: String,
    onRefreshErrorLog: () -> Unit,
    onClearErrorLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val clipboard = LocalClipboardManager.current
    var apiKeyDraft by remember(settings.provider) {
        mutableStateOf(getStoredKey(settings.provider))
    }
    var modelDraft by remember(settings.provider, settings.modelName) {
        mutableStateOf(settings.modelName)
    }
    var baseUrlDraft by remember(settings.provider, settings.baseUrl) {
        mutableStateOf(settings.baseUrl)
    }
    var showKey by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showAppsSheet by remember { mutableStateOf(false) }
    var showErrorLogDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.provider) {
        apiKeyDraft = getStoredKey(settings.provider)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.settings_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Agent Jenny Female Voice
            item(key = "voice_section") {
                Column {
                    SectionLabel("Agent Jenny Voice")
                    SettingsCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RecordVoiceOver,
                                contentDescription = null,
                                tint = sem.connected,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Female Voice Profile",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = selectedVoiceLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { if (isSpeaking) onStopVoice() else onPreviewVoice() },
                                modifier = Modifier.testTag("settings_voice_preview_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSpeaking) "Stop" else "Test")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showVoiceSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_voice_picker_button")
                        ) {
                            Text("Choose installed voice (${availableVoices.size})")
                        }
                        SettingsDivider()
                        SwitchRow("Auto-speak replies aloud", settings.autoSpeakReplies, onSetAutoSpeak)
                        SwitchRow("Speak live step updates", settings.speakStepUpdates, onSetSpeakSteps)
                        SettingsDivider()
                        SwitchRow(
                            "Wake on \"Hey Jenny\" / \"Hy Jenny\"",
                            settings.wakeWordEnabled,
                            onToggleWakeWord
                        )
                        SwitchRow(
                            "Keep listening in background",
                            settings.wakeInBackground,
                            onSetWakeInBackground
                        )
                        SwitchRow(
                            "Say \"Yes, I'm listening?\" on wake",
                            settings.speakWakeGreeting,
                            onSetSpeakWakeGreeting
                        )
                        Text(
                            text = when (wakeState) {
                                com.example.voice.WakeState.STANDBY_LISTENING -> "Status: Listening for \"Hey Jenny\"…"
                                com.example.voice.WakeState.AWAKE_LISTENING_COMMAND -> "Status: Awake — speak your command!"
                                com.example.voice.WakeState.PAUSED_SPEAKING -> "Status: Paused while speaking"
                                com.example.voice.WakeState.PERMISSION_REQUIRED -> "Status: Microphone permission required"
                                com.example.voice.WakeState.UNAVAILABLE -> "Status: Speech recognizer unavailable"
                                com.example.voice.WakeState.OFF -> "Status: Off"
                            } + if (lastWakeTranscript.isNotBlank()) " (last: \"$lastWakeTranscript\")" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (wakeState == com.example.voice.WakeState.STANDBY_LISTENING ||
                                wakeState == com.example.voice.WakeState.AWAKE_LISTENING_COMMAND
                            ) sem.connected else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Pitch: ${"%.2f".format(settings.voicePitch)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = settings.voicePitch,
                            onValueChange = onSetVoicePitch,
                            valueRange = 0.8f..1.35f
                        )
                        Text(
                            text = "Speed: ${"%.2f".format(settings.voiceRate)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = settings.voiceRate,
                            onValueChange = onSetVoiceRate,
                            valueRange = 0.7f..1.5f
                        )
                    }
                }
            }

            // 2. Permissions & On-Device Control
            item(key = "permissions_section") {
                Column {
                    SectionLabel("Screen Control & Device")
                    SettingsCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessibilityNew,
                                contentDescription = null,
                                tint = if (accessibilityEnabled) sem.connected else sem.risk
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Accessibility Service", style = MaterialTheme.typography.titleSmall)
                                    StatusDot(color = if (accessibilityEnabled) sem.connected else sem.risk)
                                }
                                Text(
                                    text = if (accessibilityEnabled) "Connected · Tap, type & scroll enabled"
                                    else "Off · Enable to control other apps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenAccessibilitySettings,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_a11y_button")
                            ) {
                                Text(if (accessibilityEnabled) "Manage" else "Enable")
                            }
                            OutlinedButton(
                                onClick = onOpenInspector,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.AccountTree, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Inspect")
                            }
                        }
                        SettingsDivider()
                        SwitchRow(
                            "Floating hover overlay during tasks",
                            settings.hoverOverlayEnabled,
                            onSetHoverOverlayEnabled
                        )
                        Text(
                            text = if (overlayPermissionGranted) {
                                "Permission granted · Draggable pill shows live steps & accepts new instructions over any app."
                            } else {
                                "Requires \"Display over other apps\" permission to hover like Gemini."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (overlayPermissionGranted) sem.connected else sem.risk
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenOverlaySettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_overlay_permission_button")
                            ) {
                                Text(if (overlayPermissionGranted) "Overlay perms" else "Allow hover")
                            }
                            Button(
                                onClick = onTogglePinnedOverlay,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_pin_overlay_button")
                            ) {
                                Text(if (overlayPinned) "Hide bubble" else "Show bubble")
                            }
                        }
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onLoadInstalledApps()
                                    showAppsSheet = true
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.Apps, null, Modifier.size(20.dp))
                            Text(
                                text = "View discoverable installed apps",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 3. AI Provider & Encrypted SecretBox
            item(key = "provider_section") {
                Column {
                    SectionLabel("AI Provider · No Firebase")
                    SettingsCard {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AiProvider.entries) { provider ->
                                FilterChip(
                                    selected = settings.provider == provider,
                                    onClick = { onSelectProvider(provider) },
                                    label = { Text(provider.displayName) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = when (keySource) {
                                    KeySource.SECRET_BOX -> "Key encrypted in Android Keystore (SecretBox)"
                                    KeySource.BUILD_CONFIG -> "Using build-time GEMINI_API_KEY from Secrets"
                                    KeySource.NONE -> if (settings.provider.requiresKey) "No key saved yet" else "Local endpoint (key optional)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (keySource != KeySource.NONE || !settings.provider.requiresKey) {
                                    sem.connected
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            label = { Text("${settings.provider.displayName} API key") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = if (showKey) "Hide key" else "Show key"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_api_key_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = modelDraft,
                            onValueChange = {
                                modelDraft = it
                                onModelChange(it)
                            },
                            label = { Text("Model ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenModelPicker,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_browse_models_button")
                        ) {
                            Text("Browse all ${settings.provider.displayName} models ($modelCount)")
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(settings.provider.suggestedModels) { m ->
                                FilterChip(
                                    selected = modelDraft == m,
                                    onClick = {
                                        modelDraft = m
                                        onModelChange(m)
                                    },
                                    label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = baseUrlDraft,
                            onValueChange = {
                                baseUrlDraft = it
                                onBaseUrlChange(it)
                            },
                            label = { Text("Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSaveApiKey(settings.provider, apiKeyDraft) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_save_key_button")
                            ) {
                                Text("Save key")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSaveApiKey(settings.provider, apiKeyDraft)
                                    onTestConnection()
                                },
                                enabled = !connectionTest.isTesting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_test_connection_button")
                            ) {
                                if (connectionTest.isTesting) {
                                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Test")
                                }
                            }
                        }
                        connectionTest.message?.let { msg ->
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (connectionTest.isError) sem.dangerContainer else sem.connectedContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (connectionTest.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = if (connectionTest.isError) sem.danger else sem.connected,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. RiskGuard Safety & Execution
            item(key = "riskguard_section") {
                Column {
                    SectionLabel("RiskGuard Safeguards")
                    SettingsCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, null, tint = sem.connected, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Password & PIN blocking is always active",
                                style = MaterialTheme.typography.labelLarge,
                                color = sem.connected
                            )
                        }
                        SettingsDivider()
                        SwitchRow("Confirm payments & money", settings.confirmMoney) {
                            onUpdateRisk(it, null, null, null, null)
                        }
                        SwitchRow("Confirm security & accounts", settings.confirmSecurity) {
                            onUpdateRisk(null, it, null, null, null)
                        }
                        SwitchRow("Confirm deletions", settings.confirmDelete) {
                            onUpdateRisk(null, null, it, null, null)
                        }
                        SwitchRow("Confirm sending messages", settings.confirmSend) {
                            onUpdateRisk(null, null, null, it, null)
                        }
                        SwitchRow("Confirm setting changes", settings.confirmChange) {
                            onUpdateRisk(null, null, null, null, it)
                        }
                        SettingsDivider()
                        SwitchRow("Attach screenshots (API 30+)", settings.attachScreenshots, onSetAttachScreenshots)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Max steps per run: ${settings.maxStepsPerRun}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = settings.maxStepsPerRun.toFloat(),
                            onValueChange = { onSetMaxSteps(it.toInt()) },
                            valueRange = 3f..30f
                        )
                    }
                }
            }

            // 5. Appearance
            item(key = "appearance_section") {
                Column {
                    SectionLabel("Appearance")
                    SettingsCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Diagnostics & Error / Crash Log
            item(key = "diagnostics_section") {
                Column {
                    SectionLabel("Diagnostics & Error Log")
                    SettingsCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BugReport,
                                contentDescription = null,
                                tint = if (errorLogText.isNotBlank()) sem.risk else sem.connected,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (errorLogText.isNotBlank()) "Crash / error log recorded" else "No crashes recorded",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = deviceSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onRefreshErrorLog()
                                    showErrorLogDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_view_error_log_button")
                            ) {
                                Text("View log")
                            }
                            OutlinedButton(
                                onClick = {
                                    onRefreshErrorLog()
                                    val text = errorLogText.ifBlank { "Device: $deviceSummary\nNo errors recorded." }
                                    clipboard.setText(AnnotatedString(text))
                                },
                                modifier = Modifier.testTag("settings_copy_error_log_button")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy log", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy")
                            }
                            OutlinedButton(
                                onClick = onClearErrorLog,
                                enabled = errorLogText.isNotBlank(),
                                modifier = Modifier.testTag("settings_clear_error_log_button")
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear log", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showErrorLogDialog) {
        AlertDialog(
            onDismissRequest = { showErrorLogDialog = false },
            title = { Text("Error & Crash Log") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = deviceSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 340.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = errorLogText.ifBlank { "No crashes or runtime errors have been logged yet." },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = errorLogText.ifBlank { "Device: $deviceSummary\nNo errors recorded." }
                        clipboard.setText(AnnotatedString(text))
                    },
                    modifier = Modifier.testTag("error_log_dialog_copy_button")
                ) {
                    Text("Copy")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (errorLogText.isNotBlank()) {
                        TextButton(onClick = onClearErrorLog) {
                            Text("Clear")
                        }
                    }
                    TextButton(onClick = { showErrorLogDialog = false }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (showVoiceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVoiceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select Agent Jenny's Voice", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Female-matching voices are ranked first. Install additional voices in Android TTS Settings if needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(availableVoices, key = { it.name }) { voice ->
                        val selected = settings.voiceName == voice.name
                        Surface(
                            onClick = {
                                onSelectVoice(voice.name)
                                onPreviewVoice()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) sem.connectedContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(voice.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = buildString {
                                            append(voice.localeTag)
                                            if (voice.isLikelyFemale) append(" · Female")
                                            if (voice.isHighQuality) append(" · HD")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (voice.isLikelyFemale) sem.connected else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = sem.connected)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAppsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Installed Apps (${installedApps.size})", style = MaterialTheme.typography.titleLarge)
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(installedApps, key = { it.packageName }) { app ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}
