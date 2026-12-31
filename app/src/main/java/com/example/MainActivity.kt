package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.diagnostics.CrashLogger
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
    private var viewModel: JennyViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogger.install(this)
        CrashLogger.step("MainActivity.onCreate:start")

        runCatching { enableEdgeToEdge() }

        val vm = try {
            CrashLogger.step("MainActivity.viewModel:create")
            ViewModelProvider(this)[JennyViewModel::class.java]
        } catch (t: Throwable) {
            val report = CrashLogger.recordFatalAndReturn(this, "STARTUP CRASH (ViewModel)", t)
            CrashReportActivity.launch(this, report)
            showNativeCrashFallback(report)
            return
        }
        viewModel = vm

        try {
            CrashLogger.step("MainActivity.setContent")
            setContent {
                val settings by vm.settings.collectAsStateWithLifecycle()
                PhoneAgentTheme(themeMode = settings.themeMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AgentJennyApp(viewModel = vm)
                    }
                }
            }
        } catch (t: Throwable) {
            val report = CrashLogger.recordFatalAndReturn(this, "STARTUP CRASH (Compose)", t)
            CrashReportActivity.launch(this, report)
            showNativeCrashFallback(report)
        }
    }

    override fun onResume() {
        super.onResume()
        runCatching { viewModel?.refreshSystemStatus() }
    }

    private fun showNativeCrashFallback(report: String) {
        fun dp(v: Int): Int = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v.toFloat(),
            resources.displayMetrics
        ).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0B0E"))
            setPadding(dp(18), dp(28), dp(18), dp(20))
        }
        val title = TextView(this).apply {
            text = "Agent Jenny Error Log"
            setTextColor(Color.parseColor("#F87171"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        root.addView(title)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(12) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#14141A"))
            }
        }
        val trace = TextView(this).apply {
            text = report
            setTextColor(Color.parseColor("#F4F4F6"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll.addView(trace)
        root.addView(scroll)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        val copyBtn = Button(this).apply {
            text = "Copy Log"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Agent Jenny Crash Log", report))
                Toast.makeText(this@MainActivity, "Copied! Paste it in chat.", Toast.LENGTH_LONG).show()
            }
        }
        val shareBtn = Button(this).apply {
            text = "Share Log"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) }
            setOnClickListener {
                sharePlainText(this@MainActivity, report)
            }
        }
        row.addView(copyBtn)
        row.addView(shareBtn)
        root.addView(row)
        setContentView(root)
    }
}

private fun sharePlainText(context: Context, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Agent Jenny Error Log")
            putExtra(Intent.EXTRA_TEXT, text.take(120_000))
        }
        context.startActivity(Intent.createChooser(intent, "Share error log"))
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
    val context = LocalContext.current

    var showInspector by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val shareErrorLog: () -> Unit = {
        viewModel.refreshErrorLog()
        val text = errorLogText.ifBlank { "Device: ${viewModel.deviceSummary}\nNo errors recorded." }
        sharePlainText(context, text)
    }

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
                                pendingPrompt = pendingPrompt,
                                hasErrorLog = errorLogText.isNotBlank()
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
                                onRunLocalTool = viewModel::runLocalTool,
                                onOpenErrorLog = {
                                    viewModel.refreshErrorLog()
                                    CrashReportActivity.launch(
                                        context,
                                        errorLogText.ifBlank {
                                            "Device: ${viewModel.deviceSummary}\nNo errors recorded."
                                        }
                                    )
                                }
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
                                onClearErrorLog = viewModel::clearErrorLog,
                                onShareErrorLog = shareErrorLog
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { sharePlainText(context, crashText) },
                        modifier = Modifier.testTag("crash_dialog_share_button")
                    ) {
                        Text("Share")
                    }
                    TextButton(
                        onClick = { clipboard.setText(AnnotatedString(crashText)) },
                        modifier = Modifier.testTag("crash_dialog_copy_button")
                    ) {
                        Text("Copy log")
                    }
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
