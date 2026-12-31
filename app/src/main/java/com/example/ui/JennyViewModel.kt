package com.example.ui

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.agent.AgentAccessibilityService
import com.example.agent.AgentRunner
import com.example.agent.DraftedRoutine
import com.example.agent.InstalledAppInfo
import com.example.agent.PendingRiskPrompt
import com.example.agent.PhoneTools
import com.example.agent.RiskDecision
import com.example.agent.ScreenSnapshot
import com.example.data.ai.AiModelClient
import com.example.data.ai.KeySource
import com.example.data.db.AgentRepository
import com.example.data.db.AppDatabase
import com.example.data.db.ChatMessageEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.RoutineEntity
import com.example.data.prefs.AgentSettings
import com.example.data.prefs.AiProvider
import com.example.data.prefs.ModelInfo
import com.example.data.prefs.SettingsStore
import com.example.JennyApplication
import com.example.data.security.SecretBox
import com.example.diagnostics.CrashLogger
import com.example.diagnostics.MemoryProfile
import com.example.overlay.JennyOverlayService
import com.example.ui.theme.ThemeMode
import com.example.voice.JennyVoiceService
import com.example.voice.VoiceOption
import com.example.voice.VoiceSpeaker
import com.example.voice.WakeState
import com.example.voice.WakeWordController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab { CHAT, ROUTINES, MEMORY, SETTINGS }

data class ConnectionTestState(
    val isTesting: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

class JennyViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val memoryLimits = MemoryProfile.get(appContext)
    private val db = AppDatabase.getInstance(appContext)
    private val repository = AgentRepository(db, visibleMessageLimit = memoryLimits.maxVisibleMessages)
    private val secretBox = SecretBox(appContext)
    private val settingsStore = SettingsStore(appContext)
    val phoneTools = PhoneTools(appContext)
    private val aiClient = AiModelClient(secretBox)
    val voiceSpeaker = VoiceSpeaker(appContext)

    private val runner = AgentRunner(
        aiClient = aiClient,
        repository = repository,
        phoneTools = phoneTools,
        voiceSpeaker = voiceSpeaker,
        scope = viewModelScope,
        maxScreenshotSteps = memoryLimits.maxScreenshotSteps,
        maxStoredMessages = memoryLimits.maxStoredMessages
    )

    private val wakeWordController = WakeWordController(
        context = appContext,
        onWakeDetected = {
            if (settings.value.speakWakeGreeting) {
                voiceSpeaker.speak("Yes, I'm listening?", flush = true)
            }
            _snackbarMessage.value = "Listening for your voice command…"
        },
        onCommandCaptured = { spokenCommand ->
            viewModelScope.launch {
                _activeTab.value = AppTab.CHAT
                _snackbarMessage.value = "Heard: \"$spokenCommand\""
                runner.submitGoal(spokenCommand, settings.value)
            }
        }
    )

    val settings: StateFlow<AgentSettings> = settingsStore.settings
        .catch { err ->
            CrashLogger.logError("JennyViewModel", "Settings flow error", err)
            emit(AgentSettings())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AgentSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = repository.messages
        .catch { err ->
            CrashLogger.logError("JennyViewModel", "Messages DB flow error", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val routines: StateFlow<List<RoutineEntity>> = repository.routines
        .catch { err ->
            CrashLogger.logError("JennyViewModel", "Routines DB flow error", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repository.memories
        .catch { err ->
            CrashLogger.logError("JennyViewModel", "Memories DB flow error", err)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isRunning: StateFlow<Boolean> = runner.isRunning
    val statusLine: StateFlow<String> = runner.statusLine
    val activePlan: StateFlow<List<String>> = runner.activePlan
    val pendingPrompt: StateFlow<PendingRiskPrompt?> = runner.pendingPrompt

    val isSpeaking: StateFlow<Boolean> = voiceSpeaker.isSpeaking
    val availableVoices: StateFlow<List<VoiceOption>> = voiceSpeaker.availableVoices
    val selectedVoiceLabel: StateFlow<String> = voiceSpeaker.selectedVoiceLabel

    val wakeState: StateFlow<WakeState> = wakeWordController.state
    val lastWakeTranscript: StateFlow<String> = wakeWordController.lastHeard

    private val _activeTab = MutableStateFlow(AppTab.CHAT)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _accessibilityEnabled = MutableStateFlow(false)
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    private val _overlayPermissionGranted = MutableStateFlow(false)
    val overlayPermissionGranted: StateFlow<Boolean> = _overlayPermissionGranted.asStateFlow()

    private val _overlayPinned = MutableStateFlow(false)
    val overlayPinned: StateFlow<Boolean> = _overlayPinned.asStateFlow()

    private val _inspectedSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
    val inspectedSnapshot: StateFlow<ScreenSnapshot?> = _inspectedSnapshot.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _liveModelsByProvider = MutableStateFlow<Map<AiProvider, List<ModelInfo>>>(emptyMap())
    val availableModels: StateFlow<List<ModelInfo>> = combine(settings, _liveModelsByProvider) { s, liveMap ->
        val live = liveMap[s.provider].orEmpty()
        if (live.isEmpty()) s.provider.catalog
        else (s.provider.catalog + live).distinctBy { it.id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AiProvider.GEMINI.catalog)

    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    private val _modelFetchError = MutableStateFlow<String?>(null)
    val modelFetchError: StateFlow<String?> = _modelFetchError.asStateFlow()

    private val _keyVersion = MutableStateFlow(0)
    val isAiConfigured: StateFlow<Boolean> = combine(settings, _keyVersion) { s, _ ->
        aiClient.isConfigured(s)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val activeKeySource: StateFlow<KeySource> = combine(settings, _keyVersion) { s, _ ->
        aiClient.resolveKeyAndSource(s.provider).second
    }.stateIn(viewModelScope, SharingStarted.Eagerly, KeySource.NONE)

    private val _connectionTest = MutableStateFlow(ConnectionTestState())
    val connectionTest: StateFlow<ConnectionTestState> = _connectionTest.asStateFlow()

    private val _routineBusy = MutableStateFlow(false)
    val routineBusy: StateFlow<Boolean> = _routineBusy.asStateFlow()

    private val _suggestedRoutines = MutableStateFlow<List<DraftedRoutine>>(emptyList())
    val suggestedRoutines: StateFlow<List<DraftedRoutine>> = _suggestedRoutines.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val deviceSummary: String = CrashLogger.buildDeviceSummary(appContext)

    private val _unseenCrashReport = MutableStateFlow<String?>(null)
    val unseenCrashReport: StateFlow<String?> = _unseenCrashReport.asStateFlow()

    private val _errorLogText = MutableStateFlow("")
    val errorLogText: StateFlow<String> = _errorLogText.asStateFlow()

    private val trimMemoryCallback: () -> Unit = {
        _installedApps.value = emptyList()
        _inspectedSnapshot.value = null
        _liveModelsByProvider.value = emptyMap()
        _suggestedRoutines.value = emptyList()
        aiClient.evictIdleConnections()
    }

    init {
        CrashLogger.install(appContext)
        CrashLogger.step("ViewModel.init:start")
        (appContext as? JennyApplication)?.registerTrimListener(trimMemoryCallback)
        _unseenCrashReport.value = CrashLogger.getUnseenCrash(appContext)
        _errorLogText.value = CrashLogger.readLog(appContext)
        refreshSystemStatus()
        JennyVoiceService.onStopRequested = {
            setWakeWordEnabled(false)
        }
        viewModelScope.launch {
            settingsStore.settings.catch { err ->
                CrashLogger.logError("JennyViewModel", "Settings flow collector error", err)
                emit(AgentSettings())
            }.collect { s ->
                try {
                    CrashLogger.step("ViewModel.settings:apply")
                    voiceSpeaker.applyConfig(
                        voiceName = s.voiceName,
                        pitch = s.voicePitch,
                        rate = s.voiceRate
                    )
                    if (s.wakeWordEnabled) {
                        wakeWordController.start()
                        if (s.wakeInBackground && wakeWordController.hasAudioPermission()) {
                            JennyVoiceService.start(appContext)
                        } else {
                            JennyVoiceService.stop(appContext)
                        }
                    } else {
                        wakeWordController.stop()
                    }
                } catch (t: Throwable) {
                    CrashLogger.logError("JennyViewModel", "Applying settings failed", t)
                }
            }
        }
        // Echo protection: pause wake-word mic while Agent Jenny is speaking aloud
        viewModelScope.launch {
            voiceSpeaker.isSpeaking.collect { speaking ->
                runCatching { wakeWordController.setPausedForTts(speaking) }
                    .onFailure { CrashLogger.logError("JennyViewModel", "TTS wake pause failed", it) }
            }
        }
        // Wire Gemini-style floating hover overlay callbacks
        JennyOverlayService.onInstructionSubmitted = { update ->
            runner.injectInstruction(update, settings.value)
        }
        JennyOverlayService.onStopRequested = {
            stopAgent()
        }
        JennyOverlayService.onVoiceTrigger = {
            triggerManualWake()
        }
        JennyOverlayService.onRiskDecision = { decision ->
            respondToRisk(decision)
        }
        var overlayShownOnce = false
        viewModelScope.launch {
            combine(isRunning, statusLine, pendingPrompt, settings) { running, status, risk, s ->
                Triple(running, status, risk) to s
            }.catch { err ->
                CrashLogger.logError("JennyViewModel", "Overlay state combine failed", err)
            }.collect { (state, s) ->
                try {
                    val (running, status, risk) = state
                    JennyOverlayService.pushState(status = status, isRunning = running, riskPrompt = risk)
                    val shouldShow = JennyOverlayService.canDrawOverlays(appContext) &&
                        ((running && s.hoverOverlayEnabled) || _overlayPinned.value)
                    if (shouldShow) {
                        overlayShownOnce = true
                        JennyOverlayService.show(appContext)
                    } else if (overlayShownOnce && !running && !_overlayPinned.value) {
                        overlayShownOnce = false
                        JennyOverlayService.hide(appContext)
                    }
                } catch (t: Throwable) {
                    CrashLogger.logError("JennyViewModel", "Overlay state update failed", t)
                }
            }
        }
        CrashLogger.step("ViewModel.init:done")
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun refreshErrorLog() {
        _errorLogText.value = CrashLogger.readLog(appContext)
    }

    fun dismissUnseenCrash() {
        CrashLogger.markCrashSeen(appContext)
        _unseenCrashReport.value = null
    }

    fun clearErrorLog() {
        CrashLogger.clearLog(appContext)
        _errorLogText.value = ""
        _unseenCrashReport.value = null
        _snackbarMessage.value = "Error log cleared."
    }

    fun refreshSystemStatus() {
        try {
            _accessibilityEnabled.value =
                AgentAccessibilityService.instance != null ||
                    AgentAccessibilityService.isEnabledInSettings(appContext)
            _overlayPermissionGranted.value = JennyOverlayService.canDrawOverlays(appContext)
            if (settings.value.wakeWordEnabled && wakeWordController.hasAudioPermission()) {
                wakeWordController.start()
            }
        } catch (t: Throwable) {
            CrashLogger.logError("JennyViewModel", "refreshSystemStatus failed", t)
        }
    }

    fun openOverlayPermissionSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            _snackbarMessage.value = "Could not open overlay permission settings."
        }
    }

    fun setHoverOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setHoverOverlayEnabled(enabled)
            if (enabled && !JennyOverlayService.canDrawOverlays(appContext)) {
                _snackbarMessage.value = "Grant \"Display over other apps\" permission to enable the hover bubble."
            } else if (!enabled && !_overlayPinned.value) {
                JennyOverlayService.hide(appContext)
            }
        }
    }

    fun togglePinnedOverlay() {
        if (!JennyOverlayService.canDrawOverlays(appContext)) {
            openOverlayPermissionSettings()
            return
        }
        val next = !_overlayPinned.value
        _overlayPinned.value = next
        if (next) {
            JennyOverlayService.show(appContext)
            JennyOverlayService.pushState(statusLine.value, isRunning.value, pendingPrompt.value)
        } else if (!isRunning.value) {
            JennyOverlayService.hide(appContext)
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = phoneTools.listInstalledApps(memoryLimits.maxInstalledApps)
        }
    }

    fun inspectCurrentScreen() {
        refreshSystemStatus()
        val a11y = AgentAccessibilityService.instance
        if (a11y != null) {
            _inspectedSnapshot.value = a11y.captureScreenTree()
        } else {
            _inspectedSnapshot.value = ScreenSnapshot(
                packageName = appContext.packageName,
                nodes = emptyList()
            )
            _snackbarMessage.value = "Enable Agent Jenny in Accessibility Settings to inspect live screens."
        }
    }

    fun openAccessibilitySettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            _snackbarMessage.value = "Could not open Accessibility Settings."
        }
    }

    // --- Wake Word ("Hey Jenny" / "Hy Jenny") ---
    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setWakeWordEnabled(enabled)
            if (enabled) {
                wakeWordController.start()
                if (wakeWordController.hasAudioPermission()) {
                    _snackbarMessage.value = "Say \"Hey Jenny\" followed by your command."
                }
            } else {
                wakeWordController.stop()
                JennyVoiceService.stop(appContext)
            }
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        if (granted) {
            setWakeWordEnabled(true)
        } else {
            _snackbarMessage.value = "Microphone permission is needed for \"Hey Jenny\" wake word."
            viewModelScope.launch { settingsStore.setWakeWordEnabled(false) }
        }
    }

    fun setWakeInBackground(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setWakeInBackground(enabled)
            if (enabled && settings.value.wakeWordEnabled && wakeWordController.hasAudioPermission()) {
                JennyVoiceService.start(appContext)
            } else {
                JennyVoiceService.stop(appContext)
            }
        }
    }

    fun setSpeakWakeGreeting(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSpeakWakeGreeting(enabled) }
    }

    fun triggerManualWake() {
        wakeWordController.triggerManualWake()
    }

    fun hasAudioPermission(): Boolean = wakeWordController.hasAudioPermission()

    // --- Live Model Discovery ---
    fun fetchLiveModels() {
        viewModelScope.launch {
            _isFetchingModels.value = true
            _modelFetchError.value = null
            val res = aiClient.fetchAvailableModels(settings.value)
            _isFetchingModels.value = false
            res.onSuccess { list ->
                _liveModelsByProvider.value = _liveModelsByProvider.value + (settings.value.provider to list)
                _snackbarMessage.value = "Loaded ${list.size} models from ${settings.value.provider.displayName}."
            }.onFailure { err ->
                _modelFetchError.value = err.message ?: "Failed to fetch live models."
            }
        }
    }

    // --- Chat & Agent Execution ---
    fun sendGoal(text: String) {
        _activeTab.value = AppTab.CHAT
        runner.submitGoal(text, settings.value)
    }

    fun stopAgent() {
        runner.stop()
        voiceSpeaker.stop()
    }

    fun respondToRisk(decision: RiskDecision) {
        runner.respondToPrompt(decision)
    }

    fun clearChat() {
        viewModelScope.launch {
            runner.stop()
            voiceSpeaker.stop()
            repository.clearMessages()
        }
    }

    fun runLocalTool(toolName: String) {
        viewModelScope.launch {
            val output = when (toolName) {
                "device_status" -> phoneTools.getDeviceStatus()
                "list_apps" -> {
                    val apps = phoneTools.listInstalledApps(25)
                    if (apps.isEmpty()) "No launchable external apps found."
                    else "Found ${apps.size} apps: " + apps.joinToString(", ") { it.label }
                }
                "clipboard" -> "Clipboard: ${phoneTools.getClipboard()}"
                else -> "Ready."
            }
            repository.addMessage(role = "assistant", content = output)
            if (settings.value.autoSpeakReplies) {
                voiceSpeaker.speak(output)
            }
            _activeTab.value = AppTab.CHAT
        }
    }

    // --- Voice ---
    fun speakMessage(text: String) {
        voiceSpeaker.speak(text, flush = true)
    }

    fun stopSpeaking() {
        voiceSpeaker.stop()
    }

    fun previewVoice() {
        voiceSpeaker.preview()
    }

    fun setAutoSpeakReplies(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoSpeakReplies(enabled)
            if (!enabled) voiceSpeaker.stop()
        }
    }

    fun setSpeakStepUpdates(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSpeakStepUpdates(enabled) }
    }

    fun setVoiceName(name: String) {
        viewModelScope.launch { settingsStore.setVoiceName(name) }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch { settingsStore.setVoicePitch(pitch) }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch { settingsStore.setVoiceRate(rate) }
    }

    // --- Routines ---
    fun addRoutine(name: String, prompt: String, triggerType: String, triggerValue: String) {
        if (name.isBlank() || prompt.isBlank()) return
        viewModelScope.launch {
            repository.addRoutine(name, prompt, triggerType, triggerValue)
            _snackbarMessage.value = "Routine saved."
        }
    }

    fun updateRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repository.updateRoutine(routine) }
    }

    fun deleteRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repository.deleteRoutine(routine) }
    }

    fun toggleRoutine(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setRoutineEnabled(id, enabled) }
    }

    fun runRoutineNow(routine: RoutineEntity) {
        viewModelScope.launch {
            repository.markRoutineRun(routine.id)
            _activeTab.value = AppTab.CHAT
            runner.submitGoal(routine.prompt, settings.value)
        }
    }

    fun draftRoutineWithAi(sentence: String, onDrafted: (DraftedRoutine) -> Unit) {
        if (sentence.isBlank()) return
        if (!aiClient.isConfigured(settings.value)) {
            _snackbarMessage.value = "Add an AI key in Settings to draft routines automatically."
            return
        }
        viewModelScope.launch {
            _routineBusy.value = true
            val res = runner.draftRoutine(sentence, settings.value)
            _routineBusy.value = false
            res.onSuccess { onDrafted(it) }
                .onFailure { _snackbarMessage.value = it.message ?: "Could not draft routine." }
        }
    }

    fun suggestRoutinesWithAi() {
        if (!aiClient.isConfigured(settings.value)) {
            _snackbarMessage.value = "Add an AI key in Settings for personalized routine suggestions."
            return
        }
        viewModelScope.launch {
            _routineBusy.value = true
            val res = runner.suggestRoutines(settings.value)
            _routineBusy.value = false
            res.onSuccess { list ->
                _suggestedRoutines.value = list
                if (list.isEmpty()) _snackbarMessage.value = "No suggestions returned."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Could not fetch suggestions."
            }
        }
    }

    fun acceptSuggestion(draft: DraftedRoutine) {
        addRoutine(draft.name, draft.prompt, draft.triggerType, draft.triggerValue)
        _suggestedRoutines.value = _suggestedRoutines.value.filterNot { it == draft }
    }

    fun dismissSuggestions() {
        _suggestedRoutines.value = emptyList()
    }

    // --- Memory ---
    fun setUseMemory(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setUseMemory(enabled) }
    }

    fun setAutoRemember(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoRemember(enabled) }
    }

    fun addMemory(title: String, content: String, category: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repository.addMemory(title, content, category, confirmed = true, source = "manual")
            _snackbarMessage.value = "Memory saved."
        }
    }

    fun updateMemory(memory: MemoryEntity) {
        viewModelScope.launch { repository.updateMemory(memory) }
    }

    fun deleteMemory(memory: MemoryEntity) {
        viewModelScope.launch { repository.deleteMemory(memory) }
    }

    fun toggleMemoryConfirmed(id: Long, confirmed: Boolean) {
        viewModelScope.launch { repository.setMemoryConfirmed(id, confirmed) }
    }

    // --- Provider & Settings ---
    fun selectProvider(provider: AiProvider) {
        viewModelScope.launch {
            settingsStore.setProvider(provider)
            _connectionTest.value = ConnectionTestState()
            _modelFetchError.value = null
        }
    }

    fun setModelName(model: String) {
        viewModelScope.launch { settingsStore.setModelName(model) }
    }

    fun setBaseUrl(url: String) {
        viewModelScope.launch { settingsStore.setBaseUrl(url) }
    }

    fun getStoredKeyFor(provider: AiProvider): String =
        secretBox.getSecret(provider.secretKeyName)

    fun saveApiKey(provider: AiProvider, key: String) {
        secretBox.putSecret(provider.secretKeyName, key.trim())
        _keyVersion.value += 1
        _connectionTest.value = ConnectionTestState()
        _snackbarMessage.value = if (key.isBlank()) {
            "Cleared ${provider.displayName} key from Keystore."
        } else {
            "Encrypted ${provider.displayName} key saved in Android Keystore."
        }
    }

    fun testProviderConnection() {
        viewModelScope.launch {
            _connectionTest.value = ConnectionTestState(isTesting = true)
            val res = aiClient.testConnection(settings.value)
            _connectionTest.value = res.fold(
                onSuccess = { reply ->
                    if (settings.value.autoSpeakReplies) voiceSpeaker.speak(reply)
                    ConnectionTestState(isTesting = false, message = reply, isError = false)
                },
                onFailure = { err ->
                    ConnectionTestState(
                        isTesting = false,
                        message = err.message ?: "Connection failed.",
                        isError = true
                    )
                }
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setMaxSteps(steps: Int) {
        viewModelScope.launch { settingsStore.setMaxSteps(steps) }
    }

    fun setAttachScreenshots(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAttachScreenshots(enabled) }
    }

    fun updateRiskToggle(
        money: Boolean? = null,
        security: Boolean? = null,
        delete: Boolean? = null,
        send: Boolean? = null,
        change: Boolean? = null
    ) {
        viewModelScope.launch {
            settingsStore.setRiskToggle(money, security, delete, send, change)
        }
    }

    override fun onCleared() {
        (appContext as? JennyApplication)?.unregisterTrimListener(trimMemoryCallback)
        aiClient.evictIdleConnections()
        JennyVoiceService.onStopRequested = null
        JennyOverlayService.onInstructionSubmitted = null
        JennyOverlayService.onStopRequested = null
        JennyOverlayService.onVoiceTrigger = null
        JennyOverlayService.onRiskDecision = null
        wakeWordController.stop()
        voiceSpeaker.release()
        super.onCleared()
    }
}
