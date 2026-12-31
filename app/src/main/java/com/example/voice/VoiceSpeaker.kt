package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.diagnostics.CrashLogger
import com.example.diagnostics.MemoryProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceOption(
    val name: String,
    val label: String,
    val localeTag: String,
    val isLikelyFemale: Boolean,
    val isHighQuality: Boolean
)

/**
 * On-device Text-to-Speech controller for Agent Jenny.
 * Automatically discovers and selects the highest-quality female voice matching the device locale.
 */
class VoiceSpeaker(context: Context) {
    private val appContext = context.applicationContext
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var isInitialized = false

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceLabel = MutableStateFlow("Selecting female voice…")
    val selectedVoiceLabel: StateFlow<String> = _selectedVoiceLabel.asStateFlow()

    @Volatile
    private var desiredVoiceName: String = ""
    @Volatile
    private var desiredPitch: Float = 1.06f
    @Volatile
    private var desiredRate: Float = 1.0f

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                try {
                    if (status == TextToSpeech.SUCCESS) {
                        isInitialized = true
                        _isReady.value = true
                        attachListener()
                        refreshVoicesAndApply()
                    } else {
                        _selectedVoiceLabel.value = "Voice engine unavailable"
                    }
                } catch (t: Throwable) {
                    CrashLogger.logError("VoiceSpeaker", "TTS init callback failed", t)
                    _selectedVoiceLabel.value = "Voice engine unavailable"
                }
            }
        } catch (t: Throwable) {
            CrashLogger.logError("VoiceSpeaker", "Failed to initialize TextToSpeech", t)
            _selectedVoiceLabel.value = "Voice engine unavailable"
        }
    }

    private fun attachListener() {
        try {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                }
            })
        } catch (t: Throwable) {
            CrashLogger.logError("VoiceSpeaker", "Failed to attach TTS listener", t)
        }
    }

    fun applyConfig(voiceName: String, pitch: Float, rate: Float) {
        desiredVoiceName = voiceName
        desiredPitch = pitch.coerceIn(0.75f, 1.4f)
        desiredRate = rate.coerceIn(0.65f, 1.6f)
        if (isInitialized) {
            refreshVoicesAndApply()
        }
    }

    private fun refreshVoicesAndApply() {
        val engine = tts ?: return
        try {
            val deviceLocale = Locale.getDefault() ?: Locale.US
            val rawVoices = try {
                engine.voices?.filterNotNull().orEmpty().filter { v ->
                    try {
                        v.locale != null && !v.name.isNullOrBlank()
                    } catch (_: Throwable) {
                        false
                    }
                }
            } catch (t: Throwable) {
                CrashLogger.logError("VoiceSpeaker", "Failed to query TTS voices", t)
                emptyList()
            }

            // Filter to voices matching current language (fallback to English / all if none)
            val langVoices = rawVoices.filter { v ->
                v.locale?.language.equals(deviceLocale.language, ignoreCase = true)
            }.ifEmpty {
                rawVoices.filter { v -> v.locale?.language.equals("en", ignoreCase = true) }
            }.ifEmpty {
                rawVoices
            }

            val sortedVoices = langVoices.sortedWith(
                compareByDescending<Voice> { scoreFemaleVoice(it, deviceLocale) }
                    .thenByDescending { it.quality }
                    .thenBy { it.name.orEmpty() }
            )

            val maxVoices = MemoryProfile.get(appContext).maxVoicesListed
            _availableVoices.value = sortedVoices.take(maxVoices).mapNotNull { voice ->
                try {
                    val vName = voice.name ?: return@mapNotNull null
                    val vLocale = voice.locale ?: deviceLocale
                    VoiceOption(
                        name = vName,
                        label = formatVoiceLabel(voice, deviceLocale),
                        localeTag = vLocale.toLanguageTag().orEmpty().ifBlank { "en-US" },
                        isLikelyFemale = isFemaleVoice(voice),
                        isHighQuality = voice.quality >= Voice.QUALITY_HIGH
                    )
                } catch (_: Throwable) {
                    null
                }
            }

            val chosen = if (desiredVoiceName.isNotBlank()) {
                rawVoices.firstOrNull { it.name == desiredVoiceName } ?: sortedVoices.firstOrNull()
            } else {
                sortedVoices.firstOrNull()
            }

            if (chosen != null) {
                try {
                    engine.voice = chosen
                    chosen.locale?.let { engine.language = it }
                } catch (t: Throwable) {
                    CrashLogger.logError("VoiceSpeaker", "Failed to apply selected TTS voice", t)
                }
                val femaleTag = if (isFemaleVoice(chosen)) "Female" else "Tuned"
                _selectedVoiceLabel.value = "${formatVoiceLabel(chosen, deviceLocale)} · $femaleTag"
            } else {
                try {
                    engine.language = deviceLocale
                } catch (_: Throwable) {
                }
                _selectedVoiceLabel.value = "Default female-tuned voice"
            }

            // Apply slight warmth lift if the selected voice doesn't explicitly identify as female
            val effectivePitch = if (chosen != null && !isFemaleVoice(chosen) && desiredPitch == 1.06f) {
                1.14f
            } else {
                desiredPitch
            }
            try {
                engine.setPitch(effectivePitch)
                engine.setSpeechRate(desiredRate)
            } catch (t: Throwable) {
                CrashLogger.logError("VoiceSpeaker", "Failed to set TTS pitch/rate", t)
            }
        } catch (t: Throwable) {
            CrashLogger.logError("VoiceSpeaker", "refreshVoicesAndApply crashed", t)
            _selectedVoiceLabel.value = "Default female-tuned voice"
        }
    }

    fun speak(text: String, flush: Boolean = true) {
        val engine = tts ?: return
        if (!isInitialized) return
        val cleaned = sanitizeForSpeech(text)
        if (cleaned.isBlank()) return
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = UUID.randomUUID().toString()
        try {
            engine.speak(cleaned, queueMode, null, utteranceId)
        } catch (t: Throwable) {
            CrashLogger.logError("VoiceSpeaker", "TTS speak failed", t)
            _isSpeaking.value = false
        }
    }

    fun preview() {
        speak(
            "Hi, I'm Agent Jenny. I can read your screen, plan your tasks, and keep sensitive actions safe with RiskGuard.",
            flush = true
        )
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        _isSpeaking.value = false
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        isInitialized = false
        _isSpeaking.value = false
        _isReady.value = false
    }

    private fun sanitizeForSpeech(text: String): String = text
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("[*_`#>\\[\\]]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(500)

    private fun isFemaleVoice(voice: Voice): Boolean {
        val n = voice.name.orEmpty().lowercase(Locale.ROOT)
        val features = try {
            voice.features?.filterNotNull()?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Throwable) {
            ""
        }
        if (FEMALE_TOKENS.any { n.contains(it) || features.contains(it) }) return true
        if (MALE_ONLY_TOKENS.any { n.contains(it) }) return false
        return false
    }

    private fun scoreFemaleVoice(voice: Voice, deviceLocale: Locale): Int {
        var score = 0
        if (isFemaleVoice(voice)) score += 100
        val vLocale = voice.locale
        if (vLocale != null) {
            if (vLocale.country.equals(deviceLocale.country, ignoreCase = true)) score += 20
            if (vLocale.language.equals("en", ignoreCase = true) &&
                vLocale.country.equals("US", ignoreCase = true)
            ) score += 10
        }
        if (!voice.isNetworkConnectionRequired) score += 15 // reliable offline latency
        score += (voice.quality / 50)
        return score
    }

    private fun formatVoiceLabel(voice: Voice, fallbackLocale: Locale): String {
        val vLocale = voice.locale ?: fallbackLocale
        val region = vLocale.displayCountry.orEmpty()
            .ifBlank { vLocale.language.orEmpty().uppercase(Locale.ROOT) }
            .ifBlank { "EN" }
        val shortName = voice.name.orEmpty()
            .removePrefix("en-us-x-")
            .removePrefix("en-gb-x-")
            .removePrefix("en-US-")
            .removePrefix("en-GB-")
            .replace("-local", "")
            .replace("-network", " HD")
            .uppercase(Locale.ROOT)
            .ifBlank { "VOICE" }
        return "$shortName ($region)"
    }

    companion object {
        // Common Android / Google / Samsung / Microsoft female voice identifiers
        private val FEMALE_TOKENS = listOf(
            "female", "woman", "jenny", "aria", "samantha", "karen", "victoria",
            "zira", "moira", "tessa", "fiona", "susan", "allison", "ava", "emma",
            "sfg", "tpc", "tpd", "tpf", "iom", "iob", "iog", "fis", "rjs",
            "ena", "enc", "ene", "eng", "gba", "gbc", "aud", "auc", "sfp"
        )
        private val MALE_ONLY_TOKENS = listOf(
            "-male", "_male", " david", " mark", " george", " daniel", " rishi",
            "iol", "iom-male", "sfb", "tpa"
        )
    }
}
