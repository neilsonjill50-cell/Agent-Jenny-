package com.example.agent

import com.example.data.prefs.AgentSettings
import java.util.Locale

enum class RiskLevel(val label: String, val requiresAlwaysHandoff: Boolean = false) {
    NONE("Safe"),
    CHANGE("Change"),
    SEND("Send"),
    DELETE("Delete"),
    MONEY("Money"),
    SECURITY("Security"),
    PASSWORD("Password", requiresAlwaysHandoff = true);

    companion object {
        fun fromString(raw: String?): RiskLevel = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "money", "payment", "pay", "purchase" -> MONEY
            "security", "permission", "account" -> SECURITY
            "delete", "remove", "erase" -> DELETE
            "send", "post", "submit", "message" -> SEND
            "change", "edit", "modify", "settings" -> CHANGE
            "password", "pin", "otp", "2fa" -> PASSWORD
            else -> NONE
        }
    }
}

data class RiskAssessment(
    val level: RiskLevel,
    val reason: String,
    val matchedKeyword: String? = null
) {
    val isHighRisk: Boolean get() = level != RiskLevel.NONE
}

/**
 * Safety gate modeled after OpenPhoneUse's RiskGuard.
 * Combines keyword heuristics with model inline risk judgments.
 */
object RiskGuard {
    private val PASSWORD_KEYWORDS = listOf(
        "password", "passcode", "pin code", "otp", "2fa", "verification code",
        "cvv", "cvc", "secret key", "seed phrase", "비밀번호", "인증번호", "보안코드"
    )
    private val MONEY_KEYWORDS = listOf(
        "pay", "purchase", "buy now", "checkout", "transfer", "wire", "place order",
        "subscribe", "confirm payment", "send money", "billing", "invoice",
        "결제", "송금", "구매", "주문하기", "이체"
    )
    private val SECURITY_KEYWORDS = listOf(
        "factory reset", "revoke", "uninstall", "disable protection", "grant access",
        "admin", "developer options", "accessibility", "sign out", "logout",
        "초기화", "권한", "삭제 및 해제", "로그아웃"
    )
    private val DELETE_KEYWORDS = listOf(
        "delete", "remove", "erase", "clear all", "trash", "discard", "wipe", "purge",
        "삭제", "지우기", "비우기"
    )
    private val SEND_KEYWORDS = listOf(
        "send", "post", "publish", "reply", "forward", "submit", "tweet", "email",
        "sms", "call", "dial", "보내기", "전송", "게시", "발송"
    )
    private val CHANGE_KEYWORDS = listOf(
        "save changes", "overwrite", "replace", "update profile", "toggle",
        "변경", "저장"
    )

    fun assess(
        actionName: String,
        targetLabel: String,
        textInput: String = "",
        modelSuggestedRisk: String? = null,
        isPasswordNode: Boolean = false
    ): RiskAssessment {
        if (isPasswordNode) {
            return RiskAssessment(
                level = RiskLevel.PASSWORD,
                reason = "Agent Jenny never enters passwords or PINs automatically. Please complete this field yourself.",
                matchedKeyword = "password_field"
            )
        }

        val combined = "$actionName $targetLabel $textInput".lowercase(Locale.ROOT)
        val modelRisk = RiskLevel.fromString(modelSuggestedRisk)

        val heuristic = when {
            findMatch(combined, PASSWORD_KEYWORDS) != null && actionName == "type_text" ->
                RiskAssessment(RiskLevel.PASSWORD, "Sensitive credential field detected.", findMatch(combined, PASSWORD_KEYWORDS))
            findMatch(combined, MONEY_KEYWORDS) != null ->
                RiskAssessment(RiskLevel.MONEY, "Action appears to involve a payment, purchase, or transfer.", findMatch(combined, MONEY_KEYWORDS))
            findMatch(combined, SECURITY_KEYWORDS) != null ->
                RiskAssessment(RiskLevel.SECURITY, "Action affects device security, permissions, or accounts.", findMatch(combined, SECURITY_KEYWORDS))
            findMatch(combined, DELETE_KEYWORDS) != null ->
                RiskAssessment(RiskLevel.DELETE, "Action may permanently delete or clear data.", findMatch(combined, DELETE_KEYWORDS))
            findMatch(combined, SEND_KEYWORDS) != null && actionName in setOf("tap", "tap_node", "open_url") ->
                RiskAssessment(RiskLevel.SEND, "Action may send a message, email, or public post.", findMatch(combined, SEND_KEYWORDS))
            findMatch(combined, CHANGE_KEYWORDS) != null ->
                RiskAssessment(RiskLevel.CHANGE, "Action modifies saved state or settings.", findMatch(combined, CHANGE_KEYWORDS))
            else -> RiskAssessment(RiskLevel.NONE, "Safe action.")
        }

        // Take the higher severity between heuristic and model judgment
        return if (modelRisk.ordinal > heuristic.level.ordinal) {
            RiskAssessment(
                level = modelRisk,
                reason = "Flagged by Agent Jenny's inline safety check (${modelRisk.label}).",
                matchedKeyword = null
            )
        } else {
            heuristic
        }
    }

    fun requiresConfirmation(assessment: RiskAssessment, settings: AgentSettings): Boolean =
        when (assessment.level) {
            RiskLevel.PASSWORD -> true
            RiskLevel.MONEY -> settings.confirmMoney
            RiskLevel.SECURITY -> settings.confirmSecurity
            RiskLevel.DELETE -> settings.confirmDelete
            RiskLevel.SEND -> settings.confirmSend
            RiskLevel.CHANGE -> settings.confirmChange
            RiskLevel.NONE -> false
        }

    private fun findMatch(haystack: String, keywords: List<String>): String? =
        keywords.firstOrNull { haystack.contains(it) }
}
