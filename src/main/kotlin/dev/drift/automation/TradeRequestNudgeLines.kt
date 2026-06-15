package dev.drift.automation

import dev.drift.config.ConfigManager

/** Fixed public-chat lines asking a visitor to open trade — never LLM-generated. */
object TradeRequestNudgeLines {
    private const val DEFAULT_TEMPLATE = "trade me"
    private const val MAX_LEN = 48

    private val BANNED_SUBSTRINGS = listOf(
        "minion", "snow", "dye", "sell", "buying", "visit me", "lowballing",
        "for the ", "for a ", "lf ", "looking for",
    )

    fun build(visitorName: String): String {
        val template = ConfigManager.config.islandLowball.tradeRequestNudgeTemplate
            .trim()
            .ifBlank { DEFAULT_TEMPLATE }
        val raw = template.replace("{player}", visitorName, ignoreCase = false)
        return sanitize(raw)
    }

    private fun sanitize(line: String): String {
        val trimmed = PlayerFacingChat.sanitize(line).ifBlank { DEFAULT_TEMPLATE }
        if (trimmed.length > MAX_LEN) return DEFAULT_TEMPLATE
        val lower = trimmed.lowercase()
        if (BANNED_SUBSTRINGS.any { lower.contains(it) }) return DEFAULT_TEMPLATE
        return trimmed
    }
}
