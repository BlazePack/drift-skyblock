package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.data.pricing.LowballCalculator

/** Parses `/drift lowball msg` templates and builds chat lines (incl. {purse} / %PURSE%). */
object LowballAdvertMessages {
    private const val PURSE_PLACEHOLDER = "{purse}"
    private const val PURSE_LEGACY = "%PURSE%"

    fun setRawMessage(raw: String) {
        ConfigManager.config.islandLowball.lowballAdvertMessage = raw.trim()
        ConfigManager.save()
    }

    fun rawMessage(): String = ConfigManager.config.islandLowball.lowballAdvertMessage

    fun templateCount(): Int = parseTemplates(rawMessage()).size

    fun parseTemplates(raw: String): List<String> =
        raw.split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** Purse rounded to nearest 100M, shown as e.g. 2.2B (one decimal, truncated style). */
    fun formatPurseLabel(purseCoins: Double): String {
        val rounded = LowballCalculator.roundPurseTo100m(purseCoins)
        val billions = rounded / 1_000_000_000.0
        if (billions >= 1.0) {
            return String.format("%.1fB", billions)
        }
        val millions = rounded / 1_000_000.0
        if (millions >= 1.0) {
            return String.format("%.0fM", millions)
        }
        return dev.drift.util.CoinFormat.formatPlain(rounded)
    }

    fun applyPurse(template: String, purse: Double): String {
        val label = formatPurseLabel(purse)
        return template
            .replace(PURSE_PLACEHOLDER, label, ignoreCase = true)
            .replace(PURSE_LEGACY, label, ignoreCase = true)
    }

    fun buildLine(parts: List<String>, purse: Double): String =
        parts.joinToString(" ") { applyPurse(it, purse) }
}
