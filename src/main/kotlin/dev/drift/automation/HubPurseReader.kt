package dev.drift.automation

import dev.drift.hypixel.SkyBlockScoreboard

/** Read purse / piggy from the SkyBlock scoreboard sidebar. */
object HubPurseReader {
    /** First number only: right after a sale the line reads "Purse: 78,123,456 (+5,000)". */
    private val purseLine = Regex("""(?:purse|piggy)\s*:\s*([\d,]+)""", RegexOption.IGNORE_CASE)

    fun readPurse(): Double? = SkyBlockScoreboard.sidebarLines().firstNotNullOfOrNull(::parseLine)

    internal fun parseLine(line: String): Double? =
        purseLine.find(line)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
}
