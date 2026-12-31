package com.example.data.ai

import com.example.data.prefs.AgentSettings
import com.example.data.prefs.AiProvider
import com.example.data.security.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiRequest(
    val systemPrompt: String,
    val userPrompt: String,
    val screenshotBase64: String? = null,
    val expectJson: Boolean = false
)

enum class KeySource { SECRET_BOX, BUILD_CONFIG, NONE }

/**
 * Pure OkHttp multi-provider AI client modeled after OpenPhoneUse (no Firebase required).
 * Supports Gemini, OpenAI, Anthropic Claude, xAI Grok, and custom OpenAI-compatible servers (Ollama/LM Studio).
 */
class AiModelClient(private val secretBox: SecretBox) {
    private val client = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 4
            maxRequestsPerHost = 2
        })
        .connectionPool(ConnectionPool(2, 30, TimeUnit.SECONDS))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun evictIdleConnections() {
        runCatching { client.connectionPool.evictAll() }
    }

    fun resolveKeyAndSource(provider: AiProvider): Pair<String, KeySource> {
        val stored = secretBox.getSecret(provider.secretKeyName).trim()
        if (stored.isNotEmpty()) return stored to KeySource.SECRET_BOX
        if (provider == AiProvider.GEMINI) {
            val buildKey = readOptionalBuildConfigGeminiKey()
            if (buildKey.isNotEmpty() && buildKey != "MY_GEMINI_API_KEY") {
                return buildKey to KeySource.BUILD_CONFIG
            }
        }
        return "" to KeySource.NONE
    }

    private fun readOptionalBuildConfigGeminiKey(): String =
        runCatching {
            val buildConfigClass = Class.forName("com.example.BuildConfig")
            val field = buildConfigClass.getField("GEMINI_API_KEY")
            (field.get(null) as? String).orEmpty().trim()
        }.getOrDefault("")

    fun isConfigured(settings: AgentSettings): Boolean {
        val (key, _) = resolveKeyAndSource(settings.provider)
        return if (settings.provider.requiresKey) {
            key.isNotBlank()
        } else {
            settings.baseUrl.isNotBlank()
        }
    }

    suspend fun complete(settings: AgentSettings, request: AiRequest): Result<String> =
        withContext(Dispatchers.IO) {
            val (apiKey, _) = resolveKeyAndSource(settings.provider)
            if (settings.provider.requiresKey && apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("No API key configured for ${settings.provider.displayName}. Open Settings to add one.")
                )
            }
            val model = settings.modelName.ifBlank { settings.provider.defaultModel }
            val baseUrl = settings.baseUrl.ifBlank { settings.provider.defaultBaseUrl }.trimEnd('/')

            runCatching {
                when (settings.provider) {
                    AiProvider.GEMINI -> callGemini(baseUrl, model, apiKey, request)
                    AiProvider.ANTHROPIC -> callAnthropic(baseUrl, model, apiKey, request)
                    AiProvider.OPENAI, AiProvider.GROK, AiProvider.CUSTOM ->
                        callOpenAiCompatible(baseUrl, model, apiKey, request)
                }
            }
        }

    suspend fun testConnection(settings: AgentSettings): Result<String> {
        val res = complete(
            settings = settings,
            request = AiRequest(
                systemPrompt = "You are Agent Jenny. Reply with one short sentence confirming you are online.",
                userPrompt = "Say hello as Agent Jenny.",
                expectJson = false
            )
        )
        return res.map { it.trim().take(120).ifBlank { "Connected successfully." } }
    }

    suspend fun fetchAvailableModels(settings: AgentSettings): Result<List<com.example.data.prefs.ModelInfo>> =
        withContext(Dispatchers.IO) {
            val (apiKey, _) = resolveKeyAndSource(settings.provider)
            val baseUrl = settings.baseUrl.ifBlank { settings.provider.defaultBaseUrl }.trimEnd('/')
            runCatching {
                when (settings.provider) {
                    AiProvider.GEMINI -> {
                        if (apiKey.isBlank()) {
                            error("Add a Gemini API key first to fetch live models.")
                        }
                        val req = Request.Builder()
                            .url("$baseUrl/models?pageSize=100&key=$apiKey")
                            .get()
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                            val models = JSONObject(raw).optJSONArray("models") ?: JSONArray()
                            buildList {
                                for (i in 0 until models.length()) {
                                    val m = models.getJSONObject(i)
                                    val methods = m.optJSONArray("supportedGenerationMethods")
                                    val supportsGenerate = if (methods == null) true else {
                                        (0 until methods.length()).any {
                                            methods.optString(it) == "generateContent"
                                        }
                                    }
                                    if (!supportsGenerate) continue
                                    val id = m.optString("name").removePrefix("models/").trim()
                                    if (id.isBlank()) continue
                                    val label = m.optString("displayName", id).ifBlank { id }
                                    val desc = m.optString("description", "").take(90)
                                    val group = when {
                                        id.startsWith("gemini-4") -> "Gemini 4"
                                        id.startsWith("gemini-3") -> "Gemini 3"
                                        id.startsWith("gemini-2.5") -> "Gemini 2.5"
                                        id.startsWith("gemini-2.0") -> "Gemini 2.0"
                                        id.contains("latest") -> "Aliases"
                                        else -> "Live API"
                                    }
                                    add(
                                        com.example.data.prefs.ModelInfo(
                                            id = id,
                                            displayName = label,
                                            group = group,
                                            badge = "Live",
                                            description = desc
                                        )
                                    )
                                }
                            }.sortedWith(compareBy({ groupOrder(it.group) }, { it.id }))
                        }
                    }
                    AiProvider.OPENAI, AiProvider.GROK, AiProvider.CUSTOM -> {
                        val url = "$baseUrl/models"
                        val builder = Request.Builder().url(url).get()
                        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
                        client.newCall(builder.build()).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                            val data = JSONObject(raw).optJSONArray("data") ?: JSONArray()
                            buildList {
                                for (i in 0 until data.length()) {
                                    val id = data.getJSONObject(i).optString("id").trim()
                                    if (id.isNotBlank()) {
                                        add(
                                            com.example.data.prefs.ModelInfo(
                                                id = id,
                                                displayName = id,
                                                group = settings.provider.displayName,
                                                badge = "Live"
                                            )
                                        )
                                    }
                                }
                            }.sortedBy { it.id }
                        }
                    }
                    AiProvider.ANTHROPIC -> settings.provider.catalog
                }
            }
        }

    private fun groupOrder(group: String): Int = when (group) {
        "Gemini 4" -> 0
        "Gemini 3" -> 1
        "Aliases" -> 2
        "Gemini 2.5" -> 3
        "Gemini 2.0" -> 4
        else -> 5
    }

    private fun callGemini(
        baseUrl: String,
        model: String,
        apiKey: String,
        req: AiRequest
    ): String {
        val cleanModel = model.removePrefix("models/")
        val url = "$baseUrl/models/$cleanModel:generateContent?key=$apiKey"
        val parts = JSONArray().apply {
            put(JSONObject().put("text", req.userPrompt))
            if (!req.screenshotBase64.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", req.screenshotBase64)
                    )
                )
            }
        }
        val genConfig = JSONObject().apply {
            put("temperature", 0.25)
            put("maxOutputTokens", 1400)
            if (req.expectJson) {
                put("responseMimeType", "application/json")
            }
        }
        val bodyObj = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", req.systemPrompt)))
            )
            put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            put("generationConfig", genConfig)
        }
        val httpReq = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody(jsonMedia))
            .build()
        return executeAndParse(httpReq) { raw ->
            val root = JSONObject(raw)
            val candidates = root.optJSONArray("candidates")
                ?: error("Gemini returned no candidates.")
            val contentParts = candidates.getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
            buildString {
                for (i in 0 until contentParts.length()) {
                    append(contentParts.getJSONObject(i).optString("text", ""))
                }
            }.trim()
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        model: String,
        apiKey: String,
        req: AiRequest
    ): String {
        val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", req.systemPrompt))
            if (!req.screenshotBase64.isNullOrBlank()) {
                val userContent = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", req.userPrompt))
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put(
                                "image_url",
                                JSONObject().put("url", "data:image/jpeg;base64,${req.screenshotBase64}")
                            )
                    )
                }
                put(JSONObject().put("role", "user").put("content", userContent))
            } else {
                put(JSONObject().put("role", "user").put("content", req.userPrompt))
            }
        }
        val bodyObj = JSONObject().apply {
            put("model", model)
            put("messages", messages)
            put("temperature", 0.25)
            if (req.expectJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }
        val builder = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        return executeAndParse(builder.build()) { raw ->
            val root = JSONObject(raw)
            root.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .optString("content", "")
                .trim()
        }
    }

    private fun callAnthropic(
        baseUrl: String,
        model: String,
        apiKey: String,
        req: AiRequest
    ): String {
        val url = if (baseUrl.endsWith("/messages")) baseUrl else "$baseUrl/messages"
        val contentArr = JSONArray().apply {
            if (!req.screenshotBase64.isNullOrBlank()) {
                put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", req.screenshotBase64)
                        )
                )
            }
            put(JSONObject().put("type", "text").put("text", req.userPrompt))
        }
        val bodyObj = JSONObject().apply {
            put("model", model)
            put("max_tokens", 1400)
            put("system", req.systemPrompt)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
        }
        val httpReq = Request.Builder()
            .url(url)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(bodyObj.toString().toRequestBody(jsonMedia))
            .build()
        return executeAndParse(httpReq) { raw ->
            val root = JSONObject(raw)
            val content = root.getJSONArray("content")
            buildString {
                for (i in 0 until content.length()) {
                    val block = content.getJSONObject(i)
                    if (block.optString("type") == "text") {
                        append(block.optString("text", ""))
                    }
                }
            }.trim()
        }
    }

    private fun executeAndParse(request: Request, parser: (String) -> String): String {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val cleanErr = runCatching {
                    val j = JSONObject(body)
                    j.optJSONObject("error")?.optString("message")
                        ?: j.optString("message")
                        ?: body.take(220)
                }.getOrDefault(body.take(220))
                error("HTTP ${response.code}: ${cleanErr.ifBlank { response.message }}")
            }
            return parser(body)
        }
    }
}
