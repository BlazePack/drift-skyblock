package dev.drift.data.pricing

import dev.drift.config.ConfigManager

/** Item name / chat terms the bot will not buy (`/drift lowball exclude`). */
object LowballExcludeList {
    fun terms(): List<String> = ConfigManager.config.lowball.excludedItemTerms

    fun declineLine(): String =
        ConfigManager.config.lowball.noPriceDeclineLine.ifBlank { "nty" }

    fun matchesText(text: String): Boolean {
        val lower = text.lowercase()
        return terms().any { term ->
            term.isNotBlank() && lower.contains(term.trim().lowercase())
        }
    }

    fun matchesItemName(displayName: String): Boolean = matchesText(displayName)

    fun promptSection(): String {
        val list = terms().filter { it.isNotBlank() }
        if (list.isEmpty()) return ""
        return "excluded_items (never buy; reply ${declineLine()} only): ${list.joinToString(", ")}\n" +
            "If the visitor asks whether you take/buy/want any excluded item, or offers one, " +
            "say ${declineLine()} and use action decline. Do not negotiate excluded items."
    }

    fun parseTermsInput(raw: String): List<String> =
        raw.split(',', ';')
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()

    fun setTerms(newTerms: List<String>) {
        ConfigManager.config.lowball.excludedItemTerms = newTerms.toMutableList()
    }

    fun resetToDefaults() {
        setTerms(defaultTerms().toMutableList())
    }

    fun defaultTerms(): List<String> = listOf(
        "minion",
        "minions",
        "slime minion",
        "rev minion",
        "snow minion",
        "clay minion",
        "dye",
        "dyes",
        "armor dye",
        "ink sack",
    )
}
