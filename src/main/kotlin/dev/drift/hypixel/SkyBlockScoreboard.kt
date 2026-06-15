package dev.drift.hypixel

import dev.drift.data.pricing.ItemAnalyzer
import net.minecraft.client.Minecraft
import net.minecraft.world.scores.DisplaySlot

/** Reads Hypixel SkyBlock sidebar scoreboard lines. */
object SkyBlockScoreboard {
    fun sidebarLines(): List<String> {
        val level = Minecraft.getInstance().level ?: return emptyList()
        val scoreboard = level.scoreboard
        val objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) ?: return emptyList()
        return scoreboard.trackedPlayers.mapNotNull { holder ->
            val team = scoreboard.getPlayersTeam(holder.scoreboardName)
            val prefix = team?.playerPrefix?.string ?: ""
            val suffix = team?.playerSuffix?.string ?: ""
            val raw = prefix + holder.scoreboardName + suffix
            ItemAnalyzer.stripColor(raw).trim().takeIf { it.isNotEmpty() }
        }
    }

    fun sidebarTextLowercase(): String = sidebarLines().joinToString(" ").lowercase()
}
