package com.example.agent

import org.json.JSONArray
import org.json.JSONObject

data class AgentTurn(
    val thought: String,
    val say: String,
    val plan: List<String>,
    val action: String,
    val args: JSONObject,
    val risk: String
)

data class PendingRiskPrompt(
    val id: Long,
    val actionName: String,
    val targetSummary: String,
    val assessment: RiskAssessment,
    val isHandoff: Boolean = false
)

enum class RiskDecision { ALLOW, DENY, STOP }

data class DraftedRoutine(
    val name: String,
    val prompt: String,
    val triggerType: String,
    val triggerValue: String
)

object AgentJsonParser {
    fun extractJsonObject(raw: String): JSONObject? {
        val trimmed = raw.trim()
        runCatching { return JSONObject(trimmed) }
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching { return JSONObject(trimmed.substring(start, end + 1)) }
        }
        return null
    }

    fun parseTurn(raw: String): AgentTurn {
        val obj = extractJsonObject(raw)
        if (obj == null) {
            // Treat plain text as a direct spoken finish response
            return AgentTurn(
                thought = "",
                say = raw.trim().ifBlank { "I didn't get a clear response." },
                plan = emptyList(),
                action = "finish",
                args = JSONObject(),
                risk = "none"
            )
        }
        val planArr = obj.optJSONArray("plan") ?: JSONArray()
        val plan = (0 until planArr.length()).mapNotNull {
            planArr.optString(it).takeIf { s -> s.isNotBlank() }
        }
        return AgentTurn(
            thought = obj.optString("thought", "").trim(),
            say = obj.optString("say", "").trim(),
            plan = plan,
            action = obj.optString("action", "finish").trim().lowercase(),
            args = obj.optJSONObject("args") ?: JSONObject(),
            risk = obj.optString("risk", "none").trim().lowercase()
        )
    }

    fun parseDraftRoutine(raw: String, fallbackInput: String): DraftedRoutine {
        val obj = extractJsonObject(raw)
        val validTriggers = setOf("TIME", "LOCATION", "NOTIFICATION", "DEVICE", "MANUAL")
        if (obj == null) {
            return DraftedRoutine(
                name = fallbackInput.take(36),
                prompt = fallbackInput,
                triggerType = "MANUAL",
                triggerValue = "Manual run"
            )
        }
        val trig = obj.optString("triggerType", "MANUAL").uppercase()
        return DraftedRoutine(
            name = obj.optString("name", fallbackInput.take(36)).ifBlank { fallbackInput.take(36) },
            prompt = obj.optString("prompt", fallbackInput).ifBlank { fallbackInput },
            triggerType = if (trig in validTriggers) trig else "MANUAL",
            triggerValue = obj.optString("triggerValue", "When triggered").ifBlank { "When triggered" }
        )
    }

    fun parseSuggestedRoutines(raw: String): List<DraftedRoutine> {
        val obj = extractJsonObject(raw) ?: return emptyList()
        val arr = obj.optJSONArray("routines") ?: return emptyList()
        val validTriggers = setOf("TIME", "LOCATION", "NOTIFICATION", "DEVICE", "MANUAL")
        return (0 until arr.length()).mapNotNull { i ->
            val r = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = r.optString("name").trim()
            val prompt = r.optString("prompt").trim()
            if (name.isBlank() || prompt.isBlank()) return@mapNotNull null
            val trig = r.optString("triggerType", "MANUAL").uppercase()
            DraftedRoutine(
                name = name,
                prompt = prompt,
                triggerType = if (trig in validTriggers) trig else "MANUAL",
                triggerValue = r.optString("triggerValue", "Custom trigger").ifBlank { "Custom trigger" }
            )
        }
    }
}
