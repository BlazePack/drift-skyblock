package dev.drift.automation

import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.util.CoinFormat
import net.minecraft.client.Minecraft
import net.minecraft.world.scores.DisplaySlot

/** Read purse / piggy from the SkyBlock scoreboard sidebar. */
object HubPurseReader {
    fun readPurse(): Double? {
        val level = Minecraft.getInstance().level ?: return null
        val scoreboard = level.scoreboard
        val objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) ?: return null
        for (holder in scoreboard.trackedPlayers) {
            val team = scoreboard.getPlayersTeam(holder.scoreboardName)
            val prefix = team?.playerPrefix?.string ?: ""
            val suffix = team?.playerSuffix?.string ?: ""
            val line = ItemAnalyzer.stripColor(prefix + holder.scoreboardName + suffix).lowercase()
            if (!line.contains("purse") && !line.contains("piggy")) continue
            return CoinFormat.parse(line.replace(Regex("[^0-9.kmb]"), ""))
        }
        return null
    }
}
