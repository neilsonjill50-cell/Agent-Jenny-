package com.example.agent

import com.example.data.ai.AiModelClient
import com.example.data.ai.AiRequest
import com.example.data.db.AgentRepository
import com.example.data.prefs.AgentSettings
import com.example.voice.VoiceSpeaker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Autonomous OpenPhoneUse-style execution loop for Agent Jenny.
 * Observe -> Plan/Think -> RiskGuard check -> Execute tool -> Record & Speak -> Repeat.
 */
class AgentRunner(
    private val aiClient: AiModelClient,
    private val repository: AgentRepository,
    private val phoneTools: PhoneTools,
    private val voiceSpeaker: VoiceSpeaker,
    private val scope: CoroutineScope,
    private val maxScreenshotSteps: Int = 2,
    private val maxStoredMessages: Int = 160
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _statusLine = MutableStateFlow("")
    val statusLine: StateFlow<String> = _statusLine.asStateFlow()

    private val _activePlan = MutableStateFlow<List<String>>(emptyList())
    val activePlan: StateFlow<List<String>> = _activePlan.asStateFlow()

    private val _pendingPrompt = MutableStateFlow<PendingRiskPrompt?>(null)
    val pendingPrompt: StateFlow<PendingRiskPrompt?> = _pendingPrompt.asStateFlow()

    private var runJob: Job? = null
    private var decisionDeferred: CompletableDeferred<RiskDecision>? = null
    private val queuedInstructions = java.util.concurrent.ConcurrentLinkedQueue<String>()

    private val _lastSteerNote = MutableStateFlow("")
    val lastSteerNote: StateFlow<String> = _lastSteerNote.asStateFlow()

    fun injectInstruction(instruction: String, settings: AgentSettings) {
        val clean = instruction.trim()
        if (clean.isBlank()) return
        if (!_isRunning.value) {
            submitGoal(clean, settings)
            return
        }
        queuedInstructions.add(clean)
        _lastSteerNote.value = clean
        scope.launch {
            repository.addMessage(role = "user", content = "[Update] $clean")
        }
        _statusLine.value = "Queued new instruction…"
        if (settings.autoSpeakReplies) {
            voiceSpeaker.speak("Got it, adjusting my next step.", flush = true)
        }
    }

    fun submitGoal(goal: String, settings: AgentSettings) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank()) return
        if (_isRunning.value) {
            injectInstruction(cleanGoal, settings)
            return
        }

        runJob = scope.launch {
            _isRunning.value = true
            _activePlan.value = emptyList()
            _statusLine.value = "Preparing…"
            repository.addMessage(role = "user", content = cleanGoal)

            try {
                if (!aiClient.isConfigured(settings)) {
                    val msg = "Please connect an AI provider key in Settings first so I can plan and run tasks for you."
                    repository.addMessage(role = "assistant", content = msg)
                    if (settings.autoSpeakReplies) voiceSpeaker.speak(msg)
                    return@launch
                }

                val memoryBlock = if (settings.useMemory) {
                    val memories = repository.getConfirmedMemories()
                    if (memories.isEmpty()) "(none)"
                    else memories.take(15).joinToString("\n") { "- ${it.title}: ${it.content}" }
                } else {
                    "(memory disabled)"
                }

                val historyBlock = repository.getRecentMessages(10)
                    .filter { it.role == "user" || it.role == "assistant" }
                    .joinToString("\n") { "${it.role.uppercase()}: ${it.content.take(240)}" }

                val trace = mutableListOf<String>()
                val steeredUpdates = mutableListOf<String>()

                for (step in 1..settings.maxStepsPerRun) {
                    // Drain any live mid-task instructions sent from the hover overlay or chat
                    while (true) {
                        val incoming = queuedInstructions.poll() ?: break
                        steeredUpdates += incoming
                        trace += "USER OVERRIDE: \"$incoming\" (prioritize this immediately)"
                    }
                    _statusLine.value = "Step $step/${settings.maxStepsPerRun} · Observing screen"
                    val a11y = AgentAccessibilityService.instance
                    val snapshot = a11y?.captureScreenTree()
                    val screenText = snapshot?.compressedText
                        ?: "(AccessibilityService not connected — only native PhoneTools like open_app, device_status, alarm, timer, calendar, web_search, clipboard, and memory are available.)"

                    var screenshot = if (a11y != null && settings.attachScreenshots && step <= maxScreenshotSteps) {
                        runCatching { a11y.captureScreenshotBase64() }.getOrNull()
                    } else null

                    val userPrompt = buildString {
                        appendLine("USER GOAL: $cleanGoal")
                        if (steeredUpdates.isNotEmpty()) {
                            appendLine()
                            appendLine("MID-TASK USER UPDATES (HIGHEST PRIORITY):")
                            steeredUpdates.forEach { appendLine("- $it") }
                        }
                        appendLine()
                        appendLine("RECENT CHAT:")
                        appendLine(historyBlock)
                        appendLine()
                        appendLine("CONFIRMED MEMORIES:")
                        appendLine(memoryBlock)
                        appendLine()
                        appendLine("CURRENT SCREEN (Step $step/${settings.maxStepsPerRun}):")
                        appendLine(screenText)
                        if (trace.isNotEmpty()) {
                            appendLine()
                            appendLine("PREVIOUS STEPS IN THIS RUN:")
                            trace.takeLast(8).forEach { appendLine(it) }
                        }
                        appendLine()
                        appendLine("Return ONLY a valid JSON object for your next single step.")
                    }

                    _statusLine.value = "Step $step/${settings.maxStepsPerRun} · Thinking…"
                    val result = aiClient.complete(
                        settings = settings,
                        request = AiRequest(
                            systemPrompt = SYSTEM_PROMPT,
                            userPrompt = userPrompt,
                            screenshotBase64 = screenshot,
                            expectJson = true
                        )
                    )
                    // Release base64 screenshot immediately so low-RAM devices can GC it during tool execution
                    screenshot = null

                    val rawReply = result.getOrElse { err ->
                        val msg = "I hit an error contacting ${settings.provider.displayName}: ${err.message ?: "Unknown error"}"
                        repository.addMessage(role = "assistant", content = msg)
                        if (settings.autoSpeakReplies) voiceSpeaker.speak("I ran into a connection error. Check Settings for details.")
                        return@launch
                    }

                    val turn = AgentJsonParser.parseTurn(rawReply)
                    if (turn.plan.isNotEmpty()) {
                        _activePlan.value = turn.plan
                    }

                    if (turn.action == "finish") {
                        val reply = turn.say.ifBlank { turn.thought.ifBlank { "Done!" } }
                        repository.addMessage(
                            role = "assistant",
                            content = reply,
                            detailJson = JSONObject()
                                .put("steps", step)
                                .put("provider", settings.provider.displayName)
                                .toString()
                        )
                        if (settings.autoSpeakReplies) {
                            voiceSpeaker.speak(reply)
                        }
                        return@launch
                    }

                    if (turn.action == "hand_to_user") {
                        val reason = turn.args.optString("reason")
                            .ifBlank { turn.say.ifBlank { "Please complete this step manually." } }
                        val decision = awaitConfirmation(
                            actionName = "hand_to_user",
                            targetSummary = reason,
                            assessment = RiskAssessment(RiskLevel.PASSWORD, reason),
                            isHandoff = true,
                            settings = settings
                        )
                        if (decision == RiskDecision.STOP) {
                            repository.addMessage(role = "assistant", content = "Okay, I stopped this task.")
                            return@launch
                        }
                        trace += "Step $step: hand_to_user -> user resumed"
                        continue
                    }

                    // RiskGuard inspection before executing
                    val targetDesc = describeTarget(turn, snapshot)
                    val isPasswordNode = if (turn.action == "type_text") {
                        val idx = turn.args.optInt("index", -1)
                        snapshot?.nodes?.firstOrNull { it.index == idx }?.isPassword == true
                    } else false

                    val assessment = RiskGuard.assess(
                        actionName = turn.action,
                        targetLabel = targetDesc,
                        textInput = turn.args.optString("text", ""),
                        modelSuggestedRisk = turn.risk,
                        isPasswordNode = isPasswordNode
                    )

                    if (RiskGuard.requiresConfirmation(assessment, settings)) {
                        val isHandoff = assessment.level == RiskLevel.PASSWORD
                        val decision = awaitConfirmation(
                            actionName = turn.action,
                            targetSummary = targetDesc,
                            assessment = assessment,
                            isHandoff = isHandoff,
                            settings = settings
                        )
                        when (decision) {
                            RiskDecision.STOP -> {
                                repository.addMessage(role = "assistant", content = "Stopped before executing ${turn.action}.")
                                return@launch
                            }
                            RiskDecision.DENY -> {
                                trace += "Step $step: ${turn.action}($targetDesc) -> DENIED by user"
                                repository.addMessage(
                                    role = "step",
                                    content = "Blocked ${turn.action} ($targetDesc)",
                                    detailJson = JSONObject()
                                        .put("action", turn.action)
                                        .put("risk", assessment.level.label)
                                        .put("status", "denied")
                                        .toString()
                                )
                                continue
                            }
                            RiskDecision.ALLOW -> Unit
                        }
                    }

                    // Execute tool
                    _statusLine.value = "Step $step/${settings.maxStepsPerRun} · Running ${turn.action}"
                    val t0 = System.currentTimeMillis()
                    val outcome = executeAction(turn, a11y, settings)
                    val durationMs = System.currentTimeMillis() - t0

                    if (settings.speakStepUpdates && turn.say.isNotBlank()) {
                        voiceSpeaker.speak(turn.say, flush = false)
                    }

                    val stepJson = JSONObject()
                        .put("action", turn.action)
                        .put("args", turn.args.toString())
                        .put("risk", assessment.level.label)
                        .put("durationMs", durationMs)
                        .put("status", if (outcome.isSuccess) "ok" else "error")
                        .put("result", outcome.getOrElse { it.message ?: "Failed" }.take(280))
                        .toString()

                    repository.addMessage(
                        role = "step",
                        content = turn.say.ifBlank { "${turn.action}: $targetDesc" },
                        detailJson = stepJson
                    )

                    trace += "Step $step: ${turn.action}($targetDesc) -> ${outcome.getOrElse { "ERROR: ${it.message}" }.take(140)}"
                    while (trace.size > 8) {
                        trace.removeAt(0)
                    }
                    delay(450L)
                }

                val limitMsg = "I reached the step limit (${settings.maxStepsPerRun} steps). You can ask me to continue or increase the limit in Settings."
                repository.addMessage(role = "assistant", content = limitMsg)
                if (settings.autoSpeakReplies) voiceSpeaker.speak(limitMsg)
            } finally {
                runCatching { repository.pruneOldMessages(maxStoredMessages) }
                queuedInstructions.clear()
                _lastSteerNote.value = ""
                _isRunning.value = false
                _statusLine.value = ""
                _pendingPrompt.value = null
                decisionDeferred = null
            }
        }
    }

    fun respondToPrompt(decision: RiskDecision) {
        decisionDeferred?.complete(decision)
        _pendingPrompt.value = null
    }

    fun stop() {
        decisionDeferred?.complete(RiskDecision.STOP)
        runJob?.cancel()
        runJob = null
        _isRunning.value = false
        _statusLine.value = ""
        _pendingPrompt.value = null
    }

    suspend fun draftRoutine(naturalLanguage: String, settings: AgentSettings): Result<DraftedRoutine> {
        val prompt = """
            Turn this user sentence into a structured Android phone automation routine JSON:
            "$naturalLanguage"
            Output JSON schema:
            {"name": "Short title", "prompt": "Clear instruction for Agent Jenny to run", "triggerType": "TIME|LOCATION|NOTIFICATION|DEVICE|MANUAL", "triggerValue": "Human-readable trigger condition"}
        """.trimIndent()
        return aiClient.complete(
            settings,
            AiRequest(
                systemPrompt = "You design concise Android automation routines. Respond with valid JSON only.",
                userPrompt = prompt,
                expectJson = true
            )
        ).map { AgentJsonParser.parseDraftRoutine(it, naturalLanguage) }
    }

    suspend fun suggestRoutines(settings: AgentSettings): Result<List<DraftedRoutine>> {
        val memories = repository.getConfirmedMemories()
            .take(10)
            .joinToString("\n") { "- ${it.title}: ${it.content}" }
            .ifBlank { "(none yet)" }
        val existing = repository.getAllRoutines()
            .take(8)
            .joinToString(", ") { it.name }
            .ifBlank { "(none yet)" }

        val prompt = """
            Suggest 3 practical daily phone routines for this user.
            Confirmed memories:
            $memories
            Existing routines: $existing
            Return ONLY JSON:
            {"routines":[{"name":"...","prompt":"...","triggerType":"TIME|LOCATION|NOTIFICATION|DEVICE|MANUAL","triggerValue":"..."}]}
        """.trimIndent()

        return aiClient.complete(
            settings,
            AiRequest(
                systemPrompt = "You are Agent Jenny. Suggest practical, safe Android routines as valid JSON only.",
                userPrompt = prompt,
                expectJson = true
            )
        ).map { AgentJsonParser.parseSuggestedRoutines(it) }
    }

    private suspend fun awaitConfirmation(
        actionName: String,
        targetSummary: String,
        assessment: RiskAssessment,
        isHandoff: Boolean,
        settings: AgentSettings
    ): RiskDecision {
        val deferred = CompletableDeferred<RiskDecision>()
        decisionDeferred = deferred
        val msgId = repository.addMessage(
            role = if (isHandoff) "handoff" else "risk",
            content = assessment.reason,
            detailJson = JSONObject()
                .put("action", actionName)
                .put("target", targetSummary)
                .put("risk", assessment.level.label)
                .put("state", "pending")
                .toString()
        )
        _pendingPrompt.value = PendingRiskPrompt(
            id = msgId,
            actionName = actionName,
            targetSummary = targetSummary,
            assessment = assessment,
            isHandoff = isHandoff
        )
        _statusLine.value = if (isHandoff) "Waiting for you…" else "RiskGuard confirmation needed"
        if (settings.autoSpeakReplies) {
            voiceSpeaker.speak(
                if (isHandoff) "Please take over for this step. Tap Resume when you're done."
                else "RiskGuard paused a ${assessment.level.label} action. Please confirm to continue."
            )
        }
        val decision = deferred.await()
        repository.updateMessageDetail(
            msgId,
            JSONObject()
                .put("action", actionName)
                .put("target", targetSummary)
                .put("risk", assessment.level.label)
                .put("state", decision.name.lowercase())
                .toString()
        )
        return decision
    }

    private fun describeTarget(turn: AgentTurn, snapshot: ScreenSnapshot?): String {
        val a = turn.args
        return when (turn.action) {
            "tap_node" -> {
                val idx = a.optInt("index", -1)
                val label = snapshot?.nodes?.firstOrNull { it.index == idx }?.label ?: "element"
                "[$idx] $label"
            }
            "tap" -> "(${a.optInt("x")}, ${a.optInt("y")})"
            "type_text" -> "\"${a.optString("text").take(32)}\""
            "scroll" -> a.optString("direction", "down")
            "open_app" -> a.optString("app", a.optString("name"))
            "set_alarm" -> "%02d:%02d %s".format(a.optInt("hour", 7), a.optInt("minute", 0), a.optString("message"))
            "set_timer" -> "${a.optInt("seconds", 60)}s"
            "open_url" -> a.optString("url")
            "web_search" -> a.optString("query")
            "save_memory" -> a.optString("title")
            else -> a.toString().take(48)
        }
    }

    private suspend fun executeAction(
        turn: AgentTurn,
        a11y: AgentAccessibilityService?,
        settings: AgentSettings
    ): Result<String> {
        val a = turn.args
        return when (turn.action) {
            "tap_node" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                service.tapNode(a.optInt("index", -1))
            }
            "tap" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                val ok = service.tap(a.optDouble("x", 0.0).toFloat(), a.optDouble("y", 0.0).toFloat())
                if (ok) Result.success("Tapped (${a.optInt("x")}, ${a.optInt("y")}).")
                else Result.failure(IllegalStateException("Tap gesture cancelled."))
            }
            "type_text" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                val idx = if (a.has("index")) a.optInt("index") else null
                service.typeText(idx, a.optString("text", ""))
            }
            "scroll" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                val dir = a.optString("direction", "down")
                if (service.scroll(dir)) Result.success("Scrolled $dir.")
                else Result.failure(IllegalStateException("Scroll gesture failed."))
            }
            "back" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                if (service.pressBack()) Result.success("Pressed Back.") else Result.failure(IllegalStateException("Back failed."))
            }
            "home" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                if (service.pressHome()) Result.success("Went Home.") else Result.failure(IllegalStateException("Home failed."))
            }
            "recents" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                if (service.pressRecents()) Result.success("Opened Recents.") else Result.failure(IllegalStateException("Recents failed."))
            }
            "open_notifications" -> {
                val service = a11y ?: return Result.failure(IllegalStateException("AccessibilityService is not enabled."))
                if (service.openNotifications()) Result.success("Opened notifications.") else Result.failure(IllegalStateException("Failed."))
            }
            "open_app" -> phoneTools.openApp(a.optString("app", a.optString("name", "")))
            "list_apps" -> {
                val apps = phoneTools.listInstalledApps(40)
                Result.success(apps.joinToString(", ") { it.label })
            }
            "get_device_status" -> Result.success(phoneTools.getDeviceStatus())
            "set_alarm" -> phoneTools.setAlarm(
                hour = a.optInt("hour", 7),
                minute = a.optInt("minute", 0),
                message = a.optString("message", "")
            )
            "set_timer" -> phoneTools.setTimer(
                seconds = a.optInt("seconds", 60),
                message = a.optString("message", "")
            )
            "create_calendar_event" -> phoneTools.createCalendarEvent(
                title = a.optString("title", "Event"),
                description = a.optString("description", ""),
                startMillis = a.optLong("startMillis", 0L)
            )
            "open_url" -> phoneTools.openUrl(a.optString("url", ""))
            "web_search" -> phoneTools.webSearch(a.optString("query", ""))
            "set_clipboard" -> Result.success(phoneTools.setClipboard(a.optString("text", "")))
            "get_clipboard" -> Result.success(phoneTools.getClipboard())
            "save_memory" -> {
                val title = a.optString("title", "").trim()
                val content = a.optString("content", "").trim()
                if (title.isBlank() || content.isBlank()) {
                    Result.failure(IllegalArgumentException("Memory title/content cannot be empty."))
                } else {
                    repository.addMemory(
                        title = title,
                        content = content,
                        category = a.optString("category", "Note"),
                        confirmed = !settings.autoRemember,
                        source = "auto"
                    )
                    Result.success("Saved memory \"$title\".")
                }
            }
            "wait" -> {
                delay(a.optLong("ms", 900L).coerceIn(200L, 4000L))
                Result.success("Waited briefly.")
            }
            else -> Result.failure(IllegalArgumentException("Unknown action: ${turn.action}"))
        }
    }

    companion object {
        private val SYSTEM_PROMPT = """
            You are Agent Jenny, a calm, friendly, sharp, safety-first autonomous Android phone agent (inspired by OpenPhoneUse).
            You operate the user's phone step by step by reading the compressed Accessibility tree (and optional screenshot) and calling one tool per turn.

            RULES:
            - Always reply with a SINGLE valid JSON object, no markdown fences, no extra prose.
            - Schema:
              {
                "thought": "Brief internal reasoning",
                "say": "Short warm natural-language update spoken aloud in a friendly female assistant tone",
                "plan": ["Step 1", "Step 2"],
                "action": "<tool_name>",
                "args": { ... },
                "risk": "none|change|send|delete|money|security|password"
              }
            - NEVER type passwords, PINs, OTPs, or payment CVVs. Use action "hand_to_user" with {"reason": "..."}.
            - Mark risky actions accurately in "risk".
            - When the user asks a conversational question or the task is complete, use action "finish" with the final answer in "say".

            AVAILABLE TOOLS:
            - tap_node: {"index": 3}
            - tap: {"x": 540, "y": 1200}
            - type_text: {"index": 2, "text": "hello"}
            - scroll: {"direction": "down|up|left|right"}
            - back, home, recents, open_notifications: {}
            - open_app: {"app": "Settings"}
            - list_apps: {}
            - get_device_status: {}
            - set_alarm: {"hour": 7, "minute": 30, "message": "Wake up"}
            - set_timer: {"seconds": 300, "message": "Tea"}
            - create_calendar_event: {"title": "Sync", "description": "", "startMillis": 0}
            - open_url: {"url": "https://example.com"}
            - web_search: {"query": "..."}
            - set_clipboard: {"text": "..."}
            - get_clipboard: {}
            - save_memory: {"title": "...", "content": "...", "category": "Preference"}
            - hand_to_user: {"reason": "..."}
            - wait: {"ms": 1000}
            - finish: {}
        """.trimIndent()
    }
}
