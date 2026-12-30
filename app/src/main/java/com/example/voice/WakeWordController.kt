package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class WakeState {
    OFF,
    PERMISSION_REQUIRED,
    UNAVAILABLE,
    PAUSED_SPEAKING,
    STANDBY_LISTENING,      // Waiting quietly for "Hey Jenny" / "Hy Jenny"
    AWAKE_LISTENING_COMMAND // Heard wake phrase; listening for the user's command
}

/**
 * On-device continuous SpeechRecognizer wake-word engine for Agent Jenny.
 * Detects "Hey Jenny" / "Hy Jenny" / "Hi Jenny" (one-shot or two-step) and emits commands directly.
 */
class WakeWordController(
    context: Context,
    private val onWakeDetected: () -> Unit,
    private val onCommandCaptured: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(WakeState.OFF)
    val state: StateFlow<WakeState> = _state.asStateFlow()

    private val _lastHeard = MutableStateFlow("")
    val lastHeard: StateFlow<String> = _lastHeard.asStateFlow()

    private var enabled = false
    private var suspendedForSpeech = false
    private var awaitingCommand = false
    private var commandWindowExpiry = 0L
    private var restartRunnable: Runnable? = null

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    fun start() {
        mainHandler.post {
            enabled = true
            if (!hasAudioPermission()) {
                _state.value = WakeState.PERMISSION_REQUIRED
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = WakeState.UNAVAILABLE
                return@post
            }
            awaitingCommand = false
            if (!suspendedForSpeech) {
                _state.value = WakeState.STANDBY_LISTENING
                beginListeningSession()
            } else {
                _state.value = WakeState.PAUSED_SPEAKING
            }
        }
    }

    fun stop() {
        mainHandler.post {
            enabled = false
            awaitingCommand = false
            cancelRestart()
            destroyRecognizer()
            _state.value = WakeState.OFF
            _lastHeard.value = ""
        }
    }

    /** Pause mic briefly while Agent Jenny speaks so she never wakes herself up. */
    fun setPausedForTts(paused: Boolean) {
        mainHandler.post {
            if (suspendedForSpeech == paused) return@post
            suspendedForSpeech = paused
            if (!enabled) return@post
            if (paused) {
                cancelRestart()
                destroyRecognizer()
                _state.value = WakeState.PAUSED_SPEAKING
            } else {
                if (awaitingCommand && System.currentTimeMillis() > commandWindowExpiry) {
                    awaitingCommand = false
                }
                _state.value = if (awaitingCommand) {
                    WakeState.AWAKE_LISTENING_COMMAND
                } else {
                    WakeState.STANDBY_LISTENING
                }
                scheduleRestart(220L)
            }
        }
    }

    /** Immediately wake Jenny manually (e.g., tapping the Wake pill). */
    fun triggerManualWake() {
        mainHandler.post {
            if (!hasAudioPermission()) {
                _state.value = WakeState.PERMISSION_REQUIRED
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = WakeState.UNAVAILABLE
                return@post
            }
            enabled = true
            awaitingCommand = true
            commandWindowExpiry = System.currentTimeMillis() + COMMAND_WINDOW_MS
            _state.value = WakeState.AWAKE_LISTENING_COMMAND
            onWakeDetected()
            if (!suspendedForSpeech) {
                cancelRestart()
                destroyRecognizer()
                scheduleRestart(350L)
            }
        }
    }

    private fun beginListeningSession() {
        if (!enabled || suspendedForSpeech || !hasAudioPermission()) return
        cancelRestart()
        destroyRecognizer()

        runCatching {
            val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = sr
            sr.setRecognitionListener(listener)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                if (awaitingCommand) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                } else {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                }
            }
            sr.startListening(intent)
        }.onFailure {
            scheduleRestart(1200L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelRestart()
        val task = Runnable { beginListeningSession() }
        restartRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val top = matches.firstOrNull()?.trim().orEmpty()
            if (top.isNotBlank()) {
                _lastHeard.value = top
                if (!awaitingCommand && matchWakePhrase(top) != null) {
                    // Wait for final utterance if it already looks like a one-shot command
                    _state.value = WakeState.AWAKE_LISTENING_COMMAND
                }
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val text = matches.firstOrNull()?.trim().orEmpty()
            if (text.isNotBlank()) {
                _lastHeard.value = text
                handleTranscript(matches)
            }
            if (enabled && !suspendedForSpeech) {
                val nextDelay = if (awaitingCommand) 280L else 380L
                scheduleRestart(nextDelay)
            }
        }

        override fun onError(error: Int) {
            if (awaitingCommand && System.currentTimeMillis() > commandWindowExpiry) {
                awaitingCommand = false
                if (enabled) _state.value = WakeState.STANDBY_LISTENING
            }
            val delay = when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    _state.value = WakeState.PERMISSION_REQUIRED
                    return
                }
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 320L
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1100L
                else -> 900L
            }
            if (enabled && !suspendedForSpeech) {
                scheduleRestart(delay)
            }
        }
    }

    private fun handleTranscript(candidates: List<String>) {
        if (awaitingCommand) {
            if (System.currentTimeMillis() <= commandWindowExpiry) {
                val command = candidates.firstOrNull()?.trim().orEmpty()
                // Strip accidental repeated wake phrase
                val cleaned = matchWakePhrase(command)?.second?.ifBlank { null } ?: command
                awaitingCommand = false
                _state.value = WakeState.STANDBY_LISTENING
                if (cleaned.isNotBlank()) {
                    onCommandCaptured(cleaned)
                }
                return
            } else {
                awaitingCommand = false
                _state.value = WakeState.STANDBY_LISTENING
            }
        }

        for (candidate in candidates) {
            val hit = matchWakePhrase(candidate)
            if (hit != null) {
                val trailingCommand = hit.second.trim()
                if (trailingCommand.length >= 2) {
                    // One-shot: "Hey Jenny, open Settings"
                    awaitingCommand = false
                    _state.value = WakeState.STANDBY_LISTENING
                    onCommandCaptured(trailingCommand)
                } else {
                    // Two-step: "Hey Jenny" -> wait for next spoken command
                    awaitingCommand = true
                    commandWindowExpiry = System.currentTimeMillis() + COMMAND_WINDOW_MS
                    _state.value = WakeState.AWAKE_LISTENING_COMMAND
                    onWakeDetected()
                }
                return
            }
        }
    }

    private fun matchWakePhrase(raw: String): Pair<String, String>? {
        val normalized = raw.trim()
        val lower = normalized.lowercase(Locale.ROOT)
        for (regex in WAKE_REGEXES) {
            val m = regex.find(lower)
            if (m != null) {
                val after = normalized.substring(m.range.last + 1)
                    .trimStart(',', '.', '!', '?', ':', ';', ' ')
                return m.value to after
            }
        }
        return null
    }

    companion object {
        private const val COMMAND_WINDOW_MS = 12_000L

        private val WAKE_REGEXES = listOf(
            Regex("\\b(hey|hy|hi|hello|ok|okay|yo|a)\\s+(jenny|jenni|jennie|genie|jeannie|jany|jheny)\\b"),
            Regex("\\bjenny\\b")
        )
    }
}
