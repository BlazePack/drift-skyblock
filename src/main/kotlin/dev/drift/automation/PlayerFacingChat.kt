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
