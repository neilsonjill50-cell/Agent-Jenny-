package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppTab
import com.example.ui.JennyViewModel
import com.example.ui.components.ModelPickerSheet
import com.example.ui.components.ScreenInspectorSheet
import com.example.ui.screens.ChatActions
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ChatUiState
import com.example.ui.screens.MemoryActions
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.RoutinesActions
import com.example.ui.screens.RoutinesScreen
import com.example.ui.screens.SettingsActions
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsUiState
import com.example.ui.theme.PhoneAgentTheme

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val NAV_ITEMS = listOf(
    NavItem(AppTab.CHAT, R.string.tab_chat, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
    NavItem(AppTab.ROUTINES, R.string.tab_routines, Icons.Filled.Schedule, Icons.Outlined.Schedule, "nav_routines"),
    NavItem(AppTab.MEMORY, R.string.tab_memory, Icons.Filled.Psychology, Icons.Outlined.Psychology, "nav_memory"),
    NavItem(AppTab.SETTINGS, R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

class MainActivity : ComponentActivity() {
    private val viewModel: JennyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            PhoneAgentTheme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AgentJennyApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemStatus()
    }
}

@Composable
private fun AgentJennyApp(viewModel: JennyViewModel) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsStateWithLifecycle()
    val overlayPermissionGranted by viewModel.overlayPermissionGranted.collectAsStateWithLifecycle()
    val overlayPinned by viewModel.overlayPinned.collectAsStateWithLifecycle()
    val isRunning by viewModel.isRunning.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val wakeState by viewModel.wakeState.collectAsStateWithLifecycle()
    val lastWakeTranscript by viewModel.lastWakeTranscript.collectAsStateWithLifecycle()
    val statusLine by viewModel.statusLine.collectAsStateWithLifecycle()
    val activePlan by viewModel.activePlan.collectAsStateWithLifecycle()
    val pendingPrompt by viewModel.pendingPrompt.collectAsStateWithLifecycle()
    val isAiConfigured by viewModel.isAiConfigured.collectAsStateWithLifecycle()
    val keySource by viewModel.activeKeySource.collectAsStateWithLifecycle()
    val connectionTest by viewModel.connectionTest.collectAsStateWithLifecycle()
    val inspectedSnapshot by viewModel.inspectedSnapshot.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val availableModels by viewModel.availableModels.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()
    val modelFetchError by viewModel.modelFetchError.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val selectedVoiceLabel by viewModel.selectedVoiceLabel.collectAsStateWithLifecycle()
    val routineBusy by viewModel.routineBusy.collectAsStateWithLifecycle()
    val suggestedRoutines by viewModel.suggestedRoutines.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val unseenCrashReport by viewModel.unseenCrashReport.collectAsStateWithLifecycle()
    val errorLogText by viewModel.errorLogText.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var showInspector by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onAudioPermissionResult(granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setWakeInBackground(granted)
    }

    val toggleWakeWordWithPermission: (Boolean) -> Unit = { enable ->
        if (enable && !viewModel.hasAudioPermission()) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.setWakeWordEnabled(enable)
        }
    }

    val toggleBackgroundWakeWithPermission: (Boolean) -> Unit = { enable ->
        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setWakeInBackground(enable)
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = activeTab != AppTab.CHAT) {
        viewModel.selectTab(AppTab.CHAT)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = activeTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                alwaysShowLabel = false,
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                alwaysShowLabel = false,
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (activeTab) {
                        AppTab.CHAT -> ChatScreen(
                            state = ChatUiState(
                                messages = messages,
                                settings = settings,
                                isConfigured = isAiConfigured,
                                accessibilityEnabled = accessibilityEnabled,
                                isRunning = isRunning,
                                isSpeaking = isSpeaking,
                                wakeState = wakeState,
                                lastWakeTranscript = lastWakeTranscript,
                                statusLine = statusLine,
                                activePlan = activePlan,
                                pendingPrompt = pendingPrompt
                            ),
                            actions = ChatActions(
                                onSendGoal = viewModel::sendGoal,
                                onStop = viewModel::stopAgent,
                                onRespondRisk = viewModel::respondToRisk,
                                onToggleAutoSpeak = viewModel::setAutoSpeakReplies,
                                onToggleWakeWord = toggleWakeWordWithPermission,
                                onTriggerManualWake = viewModel::triggerManualWake,
                                onOpenModelPicker = { showModelPicker = true },
                                onSpeakText = viewModel::speakMessage,
                                onStopSpeaking = viewModel::stopSpeaking,
                                onClearChat = viewModel::clearChat,
                                onOpenInspector = {
                                    viewModel.inspectCurrentScreen()
                                    showInspector = true
                                },
                                onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                onRunLocalTool = viewModel::runLocalTool
                            )
                        )

                        AppTab.ROUTINES -> RoutinesScreen(
                            routines = routines,
                            suggestedRoutines = suggestedRoutines,
                            isBusy = routineBusy,
                            actions = RoutinesActions(
                                onAddRoutine = viewModel::addRoutine,
                                onUpdateRoutine = viewModel::updateRoutine,
                                onDeleteRoutine = viewModel::deleteRoutine,
                                onToggleRoutine = viewModel::toggleRoutine,
                                onRunNow = viewModel::runRoutineNow,
                                onDraftWithAi = viewModel::draftRoutineWithAi,
                                onSuggestWithAi = viewModel::suggestRoutinesWithAi,
                                onAcceptSuggestion = viewModel::acceptSuggestion,
                                onDismissSuggestions = viewModel::dismissSuggestions
                            )
                        )

                        AppTab.MEMORY -> MemoryScreen(
                            memories = memories,
                            settings = settings,
                            actions = MemoryActions(
                                onSetUseMemory = viewModel::setUseMemory,
                                onSetAutoRemember = viewModel::setAutoRemember,
                                onAddMemory = viewModel::addMemory,
                                onUpdateMemory = viewModel::updateMemory,
                                onDeleteMemory = viewModel::deleteMemory,
                                onToggleConfirmed = viewModel::toggleMemoryConfirmed
                            )
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            state = SettingsUiState(
                                settings = settings,
                                accessibilityEnabled = accessibilityEnabled,
                                overlayPermissionGranted = overlayPermissionGranted,
                                overlayPinned = overlayPinned,
                                selectedVoiceLabel = selectedVoiceLabel,
                                availableVoices = availableVoices,
                                isSpeaking = isSpeaking,
                                wakeState = wakeState,
                                lastWakeTranscript = lastWakeTranscript,
                                modelCount = availableModels.size,
                                keySource = keySource,
                                connectionTest = connectionTest,
                                installedApps = installedApps,
                                deviceSummary = viewModel.deviceSummary,
                                errorLogText = errorLogText
                            ),
                            actions = SettingsActions(
                                getStoredKey = viewModel::getStoredKeyFor,
                                onSelectProvider = viewModel::selectProvider,
                                onModelChange = viewModel::setModelName,
                                onOpenModelPicker = { showModelPicker = true },
                                onBaseUrlChange = viewModel::setBaseUrl,
                                onSaveApiKey = viewModel::saveApiKey,
                                onTestConnection = viewModel::testProviderConnection,
                                onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                                onOpenOverlaySettings = viewModel::openOverlayPermissionSettings,
                                onSetHoverOverlayEnabled = viewModel::setHoverOverlayEnabled,
                                onTogglePinnedOverlay = viewModel::togglePinnedOverlay,
                                onOpenInspector = {
                                    viewModel.inspectCurrentScreen()
                                    showInspector = true
                                },
                                onLoadInstalledApps = viewModel::loadInstalledApps,
                                onPreviewVoice = viewModel::previewVoice,
                                onStopVoice = viewModel::stopSpeaking,
                                onSetAutoSpeak = viewModel::setAutoSpeakReplies,
                                onSetSpeakSteps = viewModel::setSpeakStepUpdates,
                                onToggleWakeWord = toggleWakeWordWithPermission,
                                onSetWakeInBackground = toggleBackgroundWakeWithPermission,
                                onSetSpeakWakeGreeting = viewModel::setSpeakWakeGreeting,
                                onSelectVoice = viewModel::setVoiceName,
                                onSetVoicePitch = viewModel::setVoicePitch,
                                onSetVoiceRate = viewModel::setVoiceRate,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetMaxSteps = viewModel::setMaxSteps,
                                onSetAttachScreenshots = viewModel::setAttachScreenshots,
                                onUpdateRisk = viewModel::updateRiskToggle,
                                onRefreshErrorLog = viewModel::refreshErrorLog,
                                onClearErrorLog = viewModel::clearErrorLog
                            )
                        )
                    }
                }
            }
        }
    }

    if (showInspector) {
        ScreenInspectorSheet(
            snapshot = inspectedSnapshot,
            accessibilityEnabled = accessibilityEnabled,
            onRefresh = viewModel::inspectCurrentScreen,
            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
            onDismiss = { showInspector = false }
        )
    }

    if (showModelPicker) {
        ModelPickerSheet(
            providerName = settings.provider.displayName,
            selectedModelId = settings.modelName,
            models = availableModels,
            isFetching = isFetchingModels,
            fetchError = modelFetchError,
            onSelectModel = viewModel::setModelName,
            onFetchLiveModels = viewModel::fetchLiveModels,
            onDismiss = { showModelPicker = false }
        )
    }

    unseenCrashReport?.let { crashText ->
        AlertDialog(
            onDismissRequest = viewModel::dismissUnseenCrash,
            title = { Text("Previous crash detected") },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 320.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = crashText,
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
            },
            confirmButton = {
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(crashText)) },
                    modifier = Modifier.testTag("crash_dialog_copy_button")
                ) {
                    Text("Copy log")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissUnseenCrash,
                    modifier = Modifier.testTag("crash_dialog_dismiss_button")
                ) {
                    Text("Dismiss")
                }
            }
        )
    }
}
