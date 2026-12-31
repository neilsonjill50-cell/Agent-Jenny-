package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.diagnostics.CrashLogger
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "agent_jenny_prefs")

data class ModelInfo(
    val id: String,
    val displayName: String,
    val group: String,
    val badge: String = "",
    val description: String = ""
)

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val requiresKey: Boolean,
    val secretKeyName: String,
    val catalog: List<ModelInfo>
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-4-hydrogen",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        requiresKey = true,
        secretKeyName = "api_key_gemini",
        catalog = listOf(
            // Gemini 4 Generation
            ModelInfo("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Gemini 4", "Default", "Fast flagship efficiency model for everyday phone tasks"),
            ModelInfo("gemini-4-argon", "Gemini 4 Argon", "Gemini 4", "Reasoning", "Efficient frontier reasoning for multi-step planning"),
            ModelInfo("gemini-4-neon", "Gemini 4 Neon", "Gemini 4", "Frontier", "Maximum capability for complex agent workflows"),
            // Gemini 3 Generation
            ModelInfo("gemini-3.8-flash", "Gemini 3.8 Flash", "Gemini 3", "Fast", "High-performance flash model with extended context"),
            ModelInfo("gemini-3.8-live", "Gemini 3.8 Live", "Gemini 3", "Live", "Low-latency conversational audio/voice variant"),
            ModelInfo("gemini-3.5-flash", "Gemini 3.5 Flash", "Gemini 3", "Multimodal", "Balanced multimodal vision and tool calling"),
            ModelInfo("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Gemini 3", "Lite", "Ultra-fast, cost-efficient high-volume model"),
            ModelInfo("gemini-3.1-pro-preview", "Gemini 3.1 Pro Preview", "Gemini 3", "Preview", "Advanced reasoning preview for deep analysis"),
            ModelInfo("gemini-3.1-flash-lite", "Gemini 3.1 Flash-Lite", "Gemini 3", "Lite", "Lightweight low-latency automation model"),
            // Dynamic Aliases
            ModelInfo("gemini-flash-latest", "Gemini Flash Latest", "Aliases", "Auto", "Always routes to newest Gemini Flash release"),
            ModelInfo("gemini-flash-lite-latest", "Gemini Flash-Lite Latest", "Aliases", "Auto", "Always routes to newest Flash-Lite release"),
            ModelInfo("gemini-pro-latest", "Gemini Pro Latest", "Aliases", "Auto", "Always routes to newest Gemini Pro release"),
            // Gemini 2.5 Generation (Legacy)
            ModelInfo("gemini-2.5-pro", "Gemini 2.5 Pro", "Gemini 2.5", "Legacy", "Long-context reasoning and workflow model"),
            ModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash", "Gemini 2.5", "Legacy", "Balanced multimodal workhorse"),
            ModelInfo("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "Gemini 2.5", "Legacy", "Compact high-frequency task handler")
        )
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        requiresKey = true,
        secretKeyName = "api_key_openai",
        catalog = listOf(
            ModelInfo("gpt-4o-mini", "GPT-4o mini", "OpenAI", "Default", "Fast multimodal model"),
            ModelInfo("gpt-4o", "GPT-4o", "OpenAI", "Flagship", "Strong vision and reasoning"),
            ModelInfo("o3-mini", "o3-mini", "OpenAI", "Reasoning", "Compact reasoning model")
        )
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude",
        defaultModel = "claude-3-5-sonnet-20241022",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        requiresKey = true,
        secretKeyName = "api_key_anthropic",
        catalog = listOf(
            ModelInfo("claude-3-5-sonnet-20241022", "Claude 3.5 Sonnet", "Claude", "Default", "Strong agent planning & screen reading"),
            ModelInfo("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", "Claude", "Fast", "Quick low-latency responses")
        )
    ),
    GROK(
        displayName = "xAI Grok",
        defaultModel = "grok-2-latest",
        defaultBaseUrl = "https://api.x.ai/v1",
        requiresKey = true,
        secretKeyName = "api_key_grok",
        catalog = listOf(
            ModelInfo("grok-2-latest", "Grok 2 Latest", "xAI", "Default", "General-purpose fast chat & planning"),
            ModelInfo("grok-2-vision-1212", "Grok 2 Vision", "xAI", "Vision", "Supports screenshot analysis")
        )
    ),
    CUSTOM(
        displayName = "Custom / Ollama",
        defaultModel = "llama3.2",
        defaultBaseUrl = "http://10.0.2.2:11434/v1",
        requiresKey = false,
        secretKeyName = "api_key_custom",
        catalog = listOf(
            ModelInfo("llama3.2", "Llama 3.2", "Local", "Ollama", "Balanced local model"),
            ModelInfo("qwen2.5:7b", "Qwen 2.5 7B", "Local", "Ollama", "Strong tool calling"),
            ModelInfo("deepseek-r1:8b", "DeepSeek R1 8B", "Local", "Ollama", "Local reasoning model")
        )
    );

    val suggestedModels: List<String> get() = catalog.map { it.id }
}

data class AgentSettings(
    val provider: AiProvider = AiProvider.GEMINI,
    val modelName: String = AiProvider.GEMINI.defaultModel,
    val baseUrl: String = AiProvider.GEMINI.defaultBaseUrl,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val maxStepsPerRun: Int = 12,
    val attachScreenshots: Boolean = true,
    // Memory
    val useMemory: Boolean = true,
    val autoRemember: Boolean = true,
    // RiskGuard
    val confirmMoney: Boolean = true,
    val confirmSecurity: Boolean = true,
    val confirmDelete: Boolean = true,
    val confirmSend: Boolean = true,
    val confirmChange: Boolean = false,
    // Agent Jenny female voice settings
    val autoSpeakReplies: Boolean = true,
    val speakStepUpdates: Boolean = false,
    val voiceName: String = "",
    val voicePitch: Float = 1.06f,
    val voiceRate: Float = 1.0f,
    // Wake word ("Hey Jenny" / "Hy Jenny")
    val wakeWordEnabled: Boolean = false,
    val wakeInBackground: Boolean = false,
    val speakWakeGreeting: Boolean = true,
    // Floating hover overlay (Gemini-style over-app HUD)
    val hoverOverlayEnabled: Boolean = true
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val PROVIDER = stringPreferencesKey("provider")
        val MODEL_NAME = stringPreferencesKey("model_name")
        val BASE_URL = stringPreferencesKey("base_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAX_STEPS = intPreferencesKey("max_steps")
        val ATTACH_SCREENSHOTS = booleanPreferencesKey("attach_screenshots")
        val USE_MEMORY = booleanPreferencesKey("use_memory")
        val AUTO_REMEMBER = booleanPreferencesKey("auto_remember")
        val CONFIRM_MONEY = booleanPreferencesKey("confirm_money")
        val CONFIRM_SECURITY = booleanPreferencesKey("confirm_security")
        val CONFIRM_DELETE = booleanPreferencesKey("confirm_delete")
        val CONFIRM_SEND = booleanPreferencesKey("confirm_send")
        val CONFIRM_CHANGE = booleanPreferencesKey("confirm_change")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val SPEAK_STEPS = booleanPreferencesKey("speak_steps")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_IN_BACKGROUND = booleanPreferencesKey("wake_in_background")
        val SPEAK_WAKE_GREETING = booleanPreferencesKey("speak_wake_greeting")
        val HOVER_OVERLAY_ENABLED = booleanPreferencesKey("hover_overlay_enabled")
    }

    val settings: Flow<AgentSettings> = context.applicationContext.dataStore.data
        .catch { err ->
            CrashLogger.logError("SettingsStore", "DataStore read failed; using defaults", err)
            emit(emptyPreferences())
        }
        .map { p ->
        val provider = runCatching {
            AiProvider.valueOf(p[Keys.PROVIDER] ?: AiProvider.GEMINI.name)
        }.getOrDefault(AiProvider.GEMINI)
        val theme = runCatching {
            ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)

        AgentSettings(
            provider = provider,
            modelName = p[Keys.MODEL_NAME] ?: provider.defaultModel,
            baseUrl = p[Keys.BASE_URL] ?: provider.defaultBaseUrl,
            themeMode = theme,
            maxStepsPerRun = (p[Keys.MAX_STEPS] ?: 12).coerceIn(3, 30),
            attachScreenshots = p[Keys.ATTACH_SCREENSHOTS] ?: true,
            useMemory = p[Keys.USE_MEMORY] ?: true,
            autoRemember = p[Keys.AUTO_REMEMBER] ?: true,
            confirmMoney = p[Keys.CONFIRM_MONEY] ?: true,
            confirmSecurity = p[Keys.CONFIRM_SECURITY] ?: true,
            confirmDelete = p[Keys.CONFIRM_DELETE] ?: true,
            confirmSend = p[Keys.CONFIRM_SEND] ?: true,
            confirmChange = p[Keys.CONFIRM_CHANGE] ?: false,
            autoSpeakReplies = p[Keys.AUTO_SPEAK] ?: true,
            speakStepUpdates = p[Keys.SPEAK_STEPS] ?: false,
            voiceName = p[Keys.VOICE_NAME] ?: "",
            voicePitch = (p[Keys.VOICE_PITCH] ?: 1.06f).coerceIn(0.75f, 1.4f),
            voiceRate = (p[Keys.VOICE_RATE] ?: 1.0f).coerceIn(0.65f, 1.6f),
            wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeInBackground = p[Keys.WAKE_IN_BACKGROUND] ?: false,
            speakWakeGreeting = p[Keys.SPEAK_WAKE_GREETING] ?: true,
            hoverOverlayEnabled = p[Keys.HOVER_OVERLAY_ENABLED] ?: true
        )
    }

    suspend fun setProvider(provider: AiProvider) {
        context.applicationContext.dataStore.edit { p ->
            p[Keys.PROVIDER] = provider.name
            p[Keys.MODEL_NAME] = provider.defaultModel
            p[Keys.BASE_URL] = provider.defaultBaseUrl
        }
    }

    suspend fun setModelName(model: String) {
        context.applicationContext.dataStore.edit { it[Keys.MODEL_NAME] = model.trim() }
    }

    suspend fun setBaseUrl(url: String) {
        context.applicationContext.dataStore.edit { it[Keys.BASE_URL] = url.trim().trimEnd('/') }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.applicationContext.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setMaxSteps(steps: Int) {
        context.applicationContext.dataStore.edit { it[Keys.MAX_STEPS] = steps.coerceIn(3, 30) }
    }

    suspend fun setAttachScreenshots(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.ATTACH_SCREENSHOTS] = enabled }
    }

    suspend fun setUseMemory(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.USE_MEMORY] = enabled }
    }

    suspend fun setAutoRemember(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.AUTO_REMEMBER] = enabled }
    }

    suspend fun setRiskToggle(
        money: Boolean? = null,
        security: Boolean? = null,
        delete: Boolean? = null,
        send: Boolean? = null,
        change: Boolean? = null
    ) {
        context.applicationContext.dataStore.edit { p ->
            money?.let { p[Keys.CONFIRM_MONEY] = it }
            security?.let { p[Keys.CONFIRM_SECURITY] = it }
            delete?.let { p[Keys.CONFIRM_DELETE] = it }
            send?.let { p[Keys.CONFIRM_SEND] = it }
            change?.let { p[Keys.CONFIRM_CHANGE] = it }
        }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setSpeakStepUpdates(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.SPEAK_STEPS] = enabled }
    }

    suspend fun setVoiceName(name: String) {
        context.applicationContext.dataStore.edit { it[Keys.VOICE_NAME] = name }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.applicationContext.dataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.75f, 1.4f) }
    }

    suspend fun setVoiceRate(rate: Float) {
        context.applicationContext.dataStore.edit { it[Keys.VOICE_RATE] = rate.coerceIn(0.65f, 1.6f) }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setWakeInBackground(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.WAKE_IN_BACKGROUND] = enabled }
    }

    suspend fun setSpeakWakeGreeting(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.SPEAK_WAKE_GREETING] = enabled }
    }

    suspend fun setHoverOverlayEnabled(enabled: Boolean) {
        context.applicationContext.dataStore.edit { it[Keys.HOVER_OVERLAY_ENABLED] = enabled }
    }
}
