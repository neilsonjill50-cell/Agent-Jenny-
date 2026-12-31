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
import com.example.voice.WakeState

data class SettingsUiState(
    val settings: AgentSettings,
    val accessibilityEnabled: Boolean,
    val overlayPermissionGranted: Boolean,
    val overlayPinned: Boolean,
    val selectedVoiceLabel: String,
    val availableVoices: List<VoiceOption>,
    val isSpeaking: Boolean,
    val wakeState: WakeState,
    val lastWakeTranscript: String,
    val modelCount: Int,
    val keySource: KeySource,
    val connectionTest: ConnectionTestState,
    val installedApps: List<InstalledAppInfo>,
    val deviceSummary: String,
    val errorLogText: String
)

data class SettingsActions(
    val getStoredKey: (AiProvider) -> String,
    val onSelectProvider: (AiProvider) -> Unit,
    val onModelChange: (String) -> Unit,
    val onOpenModelPicker: () -> Unit,
    val onBaseUrlChange: (String) -> Unit,
    val onSaveApiKey: (AiProvider, String) -> Unit,
    val onTestConnection: () -> Unit,
    val onOpenAccessibilitySettings: () -> Unit,
    val onOpenOverlaySettings: () -> Unit,
    val onSetHoverOverlayEnabled: (Boolean) -> Unit,
    val onTogglePinnedOverlay: () -> Unit,
    val onOpenInspector: () -> Unit,
    val onLoadInstalledApps: () -> Unit,
    val onPreviewVoice: () -> Unit,
    val onStopVoice: () -> Unit,
    val onSetAutoSpeak: (Boolean) -> Unit,
    val onSetSpeakSteps: (Boolean) -> Unit,
    val onToggleWakeWord: (Boolean) -> Unit,
    val onSetWakeInBackground: (Boolean) -> Unit,
    val onSetSpeakWakeGreeting: (Boolean) -> Unit,
    val onSelectVoice: (String) -> Unit,
    val onSetVoicePitch: (Float) -> Unit,
    val onSetVoiceRate: (Float) -> Unit,
    val onSetThemeMode: (ThemeMode) -> Unit,
    val onSetMaxSteps: (Int) -> Unit,
    val onSetAttachScreenshots: (Boolean) -> Unit,
    val onUpdateRisk: (Boolean?, Boolean?, Boolean?, Boolean?, Boolean?) -> Unit,
    val onRefreshErrorLog: () -> Unit,
    val onClearErrorLog: () -> Unit,
    val onShareErrorLog: () -> Unit
)

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showAppsSheet by remember { mutableStateOf(false) }
    var showErrorLogDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
    ) {
        SettingsHeader()
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "voice_section") {
                VoiceSettingsSection(
                    state = state,
                    actions = actions,
                    onOpenVoices = { showVoiceSheet = true }
                )
            }
            item(key = "permissions_section") {
                PermissionsSettingsSection(
                    state = state,
                    actions = actions,
                    onOpenApps = {
                        actions.onLoadInstalledApps()
                        showAppsSheet = true
                    }
                )
            }
            item(key = "provider_section") {
                ProviderSettingsSection(
                    state = state,
                    actions = actions
                )
            }
            item(key = "riskguard_section") {
                RiskGuardSettingsSection(
                    settings = state.settings,
                    actions = actions
                )
            }
            item(key = "appearance_section") {
                AppearanceSettingsSection(
                    selectedMode = state.settings.themeMode,
                    onSelectMode = actions.onSetThemeMode
                )
            }
            item(key = "diagnostics_section") {
                DiagnosticsSettingsSection(
                    deviceSummary = state.deviceSummary,
                    errorLogText = state.errorLogText,
                    onViewLog = {
                        actions.onRefreshErrorLog()
                        showErrorLogDialog = true
                    },
                    onCopyLog = {
                        actions.onRefreshErrorLog()
                        val text = state.errorLogText.ifBlank {
                            "Device: ${state.deviceSummary}\nNo errors recorded."
                        }
                        clipboard.setText(AnnotatedString(text))
                    },
                    onClearLog = actions.onClearErrorLog,
                    onShareLog = actions.onShareErrorLog
                )
            }
        }
    }

    if (showErrorLogDialog) {
        ErrorLogDialog(
            deviceSummary = state.deviceSummary,
            errorLogText = state.errorLogText,
            onShare = actions.onShareErrorLog,
            onClear = actions.onClearErrorLog,
            onDismiss = { showErrorLogDialog = false }
        )
    }

    if (showVoiceSheet) {
        VoicePickerSheet(
            selectedVoiceName = state.settings.voiceName,
            availableVoices = state.availableVoices,
            onSelectVoice = { name ->
                actions.onSelectVoice(name)
                actions.onPreviewVoice()
            },
            onDismiss = { showVoiceSheet = false }
        )
    }

    if (showAppsSheet) {
        InstalledAppsSheet(
            installedApps = state.installedApps,
            onDismiss = { showAppsSheet = false }
        )
    }
}

@Composable
private fun SettingsHeader() {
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
}

@Composable
private fun VoiceSettingsSection(
    state: SettingsUiState,
    actions: SettingsActions,
    onOpenVoices: () -> Unit
) {
    val sem = LocalSemanticColors.current
    val settings = state.settings
    Column {
        SectionLabel("Agent Jenny Voice")
        SettingsCard {
            VoiceProfileHeader(
                selectedVoiceLabel = state.selectedVoiceLabel,
                isSpeaking = state.isSpeaking,
                onTogglePreview = {
                    if (state.isSpeaking) actions.onStopVoice() else actions.onPreviewVoice()
                }
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenVoices,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_voice_picker_button")
            ) {
                Text("Choose installed voice (${state.availableVoices.size})")
            }
            SettingsDivider()
            SwitchRow("Auto-speak replies aloud", settings.autoSpeakReplies, actions.onSetAutoSpeak)
            SwitchRow("Speak live step updates", settings.speakStepUpdates, actions.onSetSpeakSteps)
            SettingsDivider()
            SwitchRow(
                "Wake on \"Hey Jenny\" / \"Hy Jenny\"",
                settings.wakeWordEnabled,
                actions.onToggleWakeWord
            )
            SwitchRow(
                "Keep listening in background",
                settings.wakeInBackground,
                actions.onSetWakeInBackground
            )
            SwitchRow(
                "Say \"Yes, I'm listening?\" on wake",
                settings.speakWakeGreeting,
                actions.onSetSpeakWakeGreeting
            )
            WakeStatusLabel(
                wakeState = state.wakeState,
                lastWakeTranscript = state.lastWakeTranscript,
                connectedColor = sem.connected
            )
            Spacer(Modifier.height(6.dp))
            VoiceSliders(
                pitch = settings.voicePitch,
                rate = settings.voiceRate,
                onPitchChange = actions.onSetVoicePitch,
                onRateChange = actions.onSetVoiceRate
            )
        }
    }
}

@Composable
private fun VoiceProfileHeader(
    selectedVoiceLabel: String,
    isSpeaking: Boolean,
    onTogglePreview: () -> Unit
) {
    val sem = LocalSemanticColors.current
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
            onClick = onTogglePreview,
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
}

@Composable
private fun WakeStatusLabel(
    wakeState: WakeState,
    lastWakeTranscript: String,
    connectedColor: androidx.compose.ui.graphics.Color
) {
    val statusText = when (wakeState) {
        WakeState.STANDBY_LISTENING -> "Status: Listening for \"Hey Jenny\"…"
        WakeState.AWAKE_LISTENING_COMMAND -> "Status: Awake — speak your command!"
        WakeState.PAUSED_SPEAKING -> "Status: Paused while speaking"
        WakeState.PERMISSION_REQUIRED -> "Status: Microphone permission required"
        WakeState.UNAVAILABLE -> "Status: Speech recognizer unavailable"
        WakeState.OFF -> "Status: Off"
    }
    val fullText = if (lastWakeTranscript.isNotBlank()) {
        "$statusText (last: \"$lastWakeTranscript\")"
    } else {
        statusText
    }
    val isActive = wakeState == WakeState.STANDBY_LISTENING ||
        wakeState == WakeState.AWAKE_LISTENING_COMMAND
    Text(
        text = fullText,
        style = MaterialTheme.typography.labelSmall,
        color = if (isActive) connectedColor else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun VoiceSliders(
    pitch: Float,
    rate: Float,
    onPitchChange: (Float) -> Unit,
    onRateChange: (Float) -> Unit
) {
    Text(
        text = "Pitch: ${"%.2f".format(pitch)}x",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Slider(
        value = pitch,
        onValueChange = onPitchChange,
        valueRange = 0.8f..1.35f
    )
    Text(
        text = "Speed: ${"%.2f".format(rate)}x",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Slider(
        value = rate,
        onValueChange = onRateChange,
        valueRange = 0.7f..1.5f
    )
}

@Composable
private fun PermissionsSettingsSection(
    state: SettingsUiState,
    actions: SettingsActions,
    onOpenApps: () -> Unit
) {
    val sem = LocalSemanticColors.current
    Column {
        SectionLabel("Screen Control & Device")
        SettingsCard {
            AccessibilityStatusBlock(
                enabled = state.accessibilityEnabled,
                onManage = actions.onOpenAccessibilitySettings,
                onInspect = actions.onOpenInspector
            )
            SettingsDivider()
            OverlayStatusBlock(
                hoverEnabled = state.settings.hoverOverlayEnabled,
                permissionGranted = state.overlayPermissionGranted,
                pinned = state.overlayPinned,
                onToggleHover = actions.onSetHoverOverlayEnabled,
                onOpenSettings = actions.onOpenOverlaySettings,
                onTogglePin = actions.onTogglePinnedOverlay
            )
            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenApps)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Outlined.Apps, null, Modifier.size(20.dp), tint = sem.connected)
                Text(
                    text = "View discoverable installed apps",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AccessibilityStatusBlock(
    enabled: Boolean,
    onManage: () -> Unit,
    onInspect: () -> Unit
) {
    val sem = LocalSemanticColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.AccessibilityNew,
            contentDescription = null,
            tint = if (enabled) sem.connected else sem.risk
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Accessibility Service", style = MaterialTheme.typography.titleSmall)
                StatusDot(color = if (enabled) sem.connected else sem.risk)
            }
            Text(
                text = if (enabled) "Connected · Tap, type & scroll enabled"
                else "Off · Enable to control other apps",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onManage,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("settings_open_a11y_button")
        ) {
            Text(if (enabled) "Manage" else "Enable")
        }
        OutlinedButton(
            onClick = onInspect,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Outlined.AccountTree, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Inspect")
        }
    }
}

@Composable
private fun OverlayStatusBlock(
    hoverEnabled: Boolean,
    permissionGranted: Boolean,
    pinned: Boolean,
    onToggleHover: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePin: () -> Unit
) {
    val sem = LocalSemanticColors.current
    SwitchRow("Floating hover overlay during tasks", hoverEnabled, onToggleHover)
    Text(
        text = if (permissionGranted) {
            "Permission granted · Draggable pill shows live steps & accepts new instructions over any app."
        } else {
            "Requires \"Display over other apps\" permission to hover like Gemini."
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (permissionGranted) sem.connected else sem.risk
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .weight(1f)
                .testTag("settings_overlay_permission_button")
        ) {
            Text(if (permissionGranted) "Overlay perms" else "Allow hover")
        }
        Button(
            onClick = onTogglePin,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("settings_pin_overlay_button")
        ) {
            Text(if (pinned) "Hide bubble" else "Show bubble")
        }
    }
}

@Composable
private fun ProviderSettingsSection(
    state: SettingsUiState,
    actions: SettingsActions
) {
    val sem = LocalSemanticColors.current
    val settings = state.settings
    var apiKeyDraft by remember(settings.provider) {
        mutableStateOf(actions.getStoredKey(settings.provider))
    }
    var modelDraft by remember(settings.provider, settings.modelName) {
        mutableStateOf(settings.modelName)
    }
    var baseUrlDraft by remember(settings.provider, settings.baseUrl) {
        mutableStateOf(settings.baseUrl)
    }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(settings.provider) {
        apiKeyDraft = actions.getStoredKey(settings.provider)
    }

    Column {
        SectionLabel("AI Provider · No Firebase")
        SettingsCard {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AiProvider.entries) { provider ->
                    FilterChip(
                        selected = settings.provider == provider,
                        onClick = { actions.onSelectProvider(provider) },
                        label = { Text(provider.displayName) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            KeySourceLabel(
                keySource = state.keySource,
                requiresKey = settings.provider.requiresKey,
                connectedColor = sem.connected
            )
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
                    actions.onModelChange(it)
                },
                label = { Text("Model ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = actions.onOpenModelPicker,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_browse_models_button")
            ) {
                Text("Browse all ${settings.provider.displayName} models (${state.modelCount})")
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(settings.provider.suggestedModels) { model ->
                    FilterChip(
                        selected = modelDraft == model,
                        onClick = {
                            modelDraft = model
                            actions.onModelChange(model)
                        },
                        label = { Text(model, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = baseUrlDraft,
                onValueChange = {
                    baseUrlDraft = it
                    actions.onBaseUrlChange(it)
                },
                label = { Text("Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            ProviderActionRow(
                isTesting = state.connectionTest.isTesting,
                onSave = { actions.onSaveApiKey(settings.provider, apiKeyDraft) },
                onTest = {
                    actions.onSaveApiKey(settings.provider, apiKeyDraft)
                    actions.onTestConnection()
                }
            )
            ConnectionTestBanner(state.connectionTest)
        }
    }
}

@Composable
private fun KeySourceLabel(
    keySource: KeySource,
    requiresKey: Boolean,
    connectedColor: androidx.compose.ui.graphics.Color
) {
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
                KeySource.NONE -> if (requiresKey) "No key saved yet" else "Local endpoint (key optional)"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (keySource != KeySource.NONE || !requiresKey) {
                connectedColor
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ProviderActionRow(
    isTesting: Boolean,
    onSave: () -> Unit,
    onTest: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onSave,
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
            onClick = onTest,
            enabled = !isTesting,
            modifier = Modifier
                .weight(1f)
                .testTag("settings_test_connection_button")
        ) {
            if (isTesting) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            } else {
                Text("Test")
            }
        }
    }
}

@Composable
private fun ConnectionTestBanner(connectionTest: ConnectionTestState) {
    val sem = LocalSemanticColors.current
    val msg = connectionTest.message ?: return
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

@Composable
private fun RiskGuardSettingsSection(
    settings: AgentSettings,
    actions: SettingsActions
) {
    val sem = LocalSemanticColors.current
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
                actions.onUpdateRisk(it, null, null, null, null)
            }
            SwitchRow("Confirm security & accounts", settings.confirmSecurity) {
                actions.onUpdateRisk(null, it, null, null, null)
            }
            SwitchRow("Confirm deletions", settings.confirmDelete) {
                actions.onUpdateRisk(null, null, it, null, null)
            }
            SwitchRow("Confirm sending messages", settings.confirmSend) {
                actions.onUpdateRisk(null, null, null, it, null)
            }
            SwitchRow("Confirm setting changes", settings.confirmChange) {
                actions.onUpdateRisk(null, null, null, null, it)
            }
            SettingsDivider()
            SwitchRow("Attach screenshots (API 30+)", settings.attachScreenshots, actions.onSetAttachScreenshots)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Max steps per run: ${settings.maxStepsPerRun}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = settings.maxStepsPerRun.toFloat(),
                onValueChange = { actions.onSetMaxSteps(it.toInt()) },
                valueRange = 3f..30f
            )
        }
    }
}

@Composable
private fun AppearanceSettingsSection(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit
) {
    Column {
        SectionLabel("Appearance")
        SettingsCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSettingsSection(
    deviceSummary: String,
    errorLogText: String,
    onViewLog: () -> Unit,
    onCopyLog: () -> Unit,
    onClearLog: () -> Unit,
    onShareLog: () -> Unit
) {
    val sem = LocalSemanticColors.current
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
                    onClick = onViewLog,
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
                    onClick = onCopyLog,
                    modifier = Modifier.testTag("settings_copy_error_log_button")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy log", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = onShareLog,
                    modifier = Modifier.testTag("settings_share_error_log_button")
                ) {
                    Text("Share")
                }
                OutlinedButton(
                    onClick = onClearLog,
                    enabled = errorLogText.isNotBlank(),
                    modifier = Modifier.testTag("settings_clear_error_log_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear log", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ErrorLogDialog(
    deviceSummary: String,
    errorLogText: String,
    onShare: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("error_log_dialog_share_button")
                ) {
                    Text("Share")
                }
                TextButton(
                    onClick = {
                        val text = errorLogText.ifBlank { "Device: $deviceSummary\nNo errors recorded." }
                        clipboard.setText(AnnotatedString(text))
                    },
                    modifier = Modifier.testTag("error_log_dialog_copy_button")
                ) {
                    Text("Copy")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (errorLogText.isNotBlank()) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoicePickerSheet(
    selectedVoiceName: String,
    availableVoices: List<VoiceOption>,
    onSelectVoice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sem = LocalSemanticColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                    VoiceOptionRow(
                        voice = voice,
                        selected = selectedVoiceName == voice.name,
                        connectedColor = sem.connected,
                        selectedBg = sem.connectedContainer,
                        onClick = { onSelectVoice(voice.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceOptionRow(
    voice: VoiceOption,
    selected: Boolean,
    connectedColor: androidx.compose.ui.graphics.Color,
    selectedBg: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) selectedBg else MaterialTheme.colorScheme.surfaceContainer,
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
                    color = if (voice.isLikelyFemale) connectedColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, null, tint = connectedColor)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstalledAppsSheet(
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
