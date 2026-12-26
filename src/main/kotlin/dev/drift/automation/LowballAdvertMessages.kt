package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.config.IslandLowballSettings
import java.util.Locale
import kotlin.math.floor
import kotlin.random.Random

/** Hub advert wording: the player's own lines (`/drift lowball msg`) plus built-in ways to say the same. */
object LowballAdvertMessages {
    /** `{purse}` = 80M, 1.1B. `{coins}` = 80 million, 1.1 bill. */
    private const val PURSE_SHORT = "{purse}"
    private const val PURSE_LONG = "{coins}"
    private const val PURSE_LEGACY = "%PURSE%"

    val BUILT_IN = listOf(
        "lowballing with {coins} coins, visit me",
        "LB {purse} coins, visit",
        "Lowballing {purse}, visit me!!",
        "lowballing, got {coins} on me, come visit",
        "{purse} purse lowballing, /visit me",
        "buying your items for quick coins, {purse} purse, visit me",
        "LB with {purse}, visit my island",
        "anyone selling? lowballing with {purse}",
        "lowballer here with {coins} coins, visit",
        "visit me to sell your stuff fast, {purse} budget",
        "need coins fast? lowballing {purse}, visit me",
        "LB {coins}, visit me",
        "lowballing up to {purse}, come to my island",
        "got {purse} to spend, lowballing, visit",
        "visit me, lowballing {coins}",
        "lowballing most items, {purse} purse, visit me",
        "{coins} coins ready, lowballing at my island",
        "selling something? visit me, LB {purse}",
        "LB {purse}!! visit me for instant coins",
        "lowballing rn with {purse}, come visit",
        "doing lowballs, {coins} in purse, visit me",
        "visit for quick lowballs, {purse} coins",
        "instant coins for your items, lowballing {purse}",
        "LB at my island, {coins} coins, visit",
    )

    private val rotation = AdvertRotation()

    fun setRawMessage(raw: String) {
        ConfigManager.config.islandLowball.lowballAdvertMessage = raw.trim()
        ConfigManager.save()
    }

    fun templateCount(): Int = parseTemplates(ConfigManager.config.islandLowball.lowballAdvertMessage).size

    fun parseTemplates(raw: String): List<String> =
        raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }

    fun nextLine(purse: Double): String {
        val cfg = ConfigManager.config.islandLowball
        return rotation.next(templates(cfg.lowballAdvertMessage, cfg.varyAdvertMessages), purse)
    }

    internal fun templates(raw: String, vary: Boolean): List<String> {
        val own = parseTemplates(raw).ifEmpty { listOf(IslandLowballSettings.DEFAULT_ADVERT) }
        return if (vary) (own + BUILT_IN).distinctBy { it.lowercase() } else own
    }

    fun fill(template: String, purse: Double): String {
        val rounded = roundPurse(purse)
        return template
            .replace(PURSE_SHORT, shortLabel(rounded), ignoreCase = true)
            .replace(PURSE_LEGACY, shortLabel(rounded), ignoreCase = true)
            .replace(PURSE_LONG, longLabel(rounded), ignoreCase = true)
    }

    /**
     * Nearest 10M up to 500M, nearest 50M up to 1B, nearest 100M above that. Under 5M (where 10M
     * steps would give 0) it is the nearest 1M.
     */
    fun roundPurse(coins: Double): Double {
        val step = when {
            coins < 5 * MILLION -> MILLION
            coins < 500 * MILLION -> 10 * MILLION
            coins < 1_000 * MILLION -> 50 * MILLION
            else -> 100 * MILLION
        }
        return (floor(coins / step + 0.5) * step).coerceAtLeast(MILLION)
    }

    private fun shortLabel(rounded: Double): String =
        if (rounded >= 1_000 * MILLION) "${billions(rounded)}B" else "${(rounded / MILLION).toLong()}M"

    private fun longLabel(rounded: Double): String =
        if (rounded >= 1_000 * MILLION) "${billions(rounded)} bill" else "${(rounded / MILLION).toLong()} million"

    private fun billions(rounded: Double): String =
        String.format(Locale.ROOT, "%.1f", rounded / (1_000 * MILLION)).removeSuffix(".0")

    private const val MILLION = 1_000_000.0
}

/**
 * Picks adverts in random order, using every wording once before any comes back, and never the same
 * text twice in a row: Hypixel blocks that. Keeps its place across hub switches and island visits.
 */
class AdvertRotation(private val random: Random = Random.Default) {
    private val waiting = ArrayDeque<String>()
    private var pool = emptyList<String>()
    private var lastLine = ""
    private var endingIndex = 0

    fun next(templates: List<String>, purse: Double): String {
        if (templates != pool) {
            pool = templates
            waiting.clear()
        }
        if (waiting.isEmpty()) waiting += templates.shuffled(random)
        var line = LowballAdvertMessages.fill(waiting.removeFirst(), purse)
        if (line.equals(lastLine, ignoreCase = true)) {
            if (waiting.isNotEmpty()) {
                line = LowballAdvertMessages.fill(waiting.removeFirst(), purse)
            }
        }
        if (line.equals(lastLine, ignoreCase = true)) {
            // Only one wording to work with, so change the ending.
            line += ENDINGS[endingIndex++ % ENDINGS.size]
        }
        lastLine = line
        return line
    }

    private companion object {
        val ENDINGS = listOf(" rn", " pls", " asap", " :)")
    }
}
