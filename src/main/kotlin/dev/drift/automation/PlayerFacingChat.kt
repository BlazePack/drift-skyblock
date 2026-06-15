package dev.drift.automation

/**
 * Outbound chat to other players — never expose mod/AI internals.
 */
object PlayerFacingChat {
    private val forbiddenTerms = Regex(
        """\b(agent\s*[12]?|agents?|llm|gpt|openai|chatgpt|api\s*key|orchestrator|negotiator|pricing\s*llm|ai\s*pricing|vector\s*embed(?:ding)?s?|automation|bot|coflnet)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Safe text for public chat or /msg body (not the command prefix). */
    fun sanitize(message: String): String {
        var text = message.trim()
        if (text.isEmpty()) return text
        text = forbiddenTerms.replace(text, "")
        text = text.replace(Regex("""\s{2,}"""), " ").trim()
        text = text.trim(' ', '-', '—', ',', '.')
        return text
    }

    /** Short decline line for visitors; [internalReason] is logged/HUD only. */
    fun declineMessage(internalReason: String?): String {
        val reason = internalReason?.lowercase() ?: return "no thank you"
        return when {
            reason.contains("bazaar") -> "sorry i only buy ah items"
            reason.contains("soulbound") -> "cant buy soulbound sorry"
            reason.contains("no ah") || reason.contains("no auction") -> "not sure on price for that sorry"
            reason.contains("no item") || reason.contains("identify") -> "cant tell what that is sorry"
            reason.contains("below min") || reason.contains("too low") -> "too low for me sorry"
            else -> "no thank you"
        }
    }

    /** Sanitized chat body only (no command prefix). */
    fun publicLineBody(body: String): String =
        sanitize(body).ifBlank { "no thank you" }

    fun msgCommand(playerName: String, body: String): String {
        val safe = ChatLineVariator.nextSendable(sanitize(body).ifBlank { "no thank you" })
        return "/msg $playerName $safe"
    }

    fun publicLine(body: String): String =
        ChatLineVariator.nextSendable(publicLineBody(body))
}
