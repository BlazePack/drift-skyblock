package dev.drift.hypixel

import dev.drift.config.ConfigManager
import net.minecraft.client.Minecraft

/**
 * Detects Hypixel SkyBlock. When [ConfigManager.config.skyblockOnly] is false, features run everywhere.
 */
object SkyBlockDetector {
    var onHypixel: Boolean = false
        private set

    var inSkyBlock: Boolean = false
        private set

    var inSingleplayer: Boolean = false
        private set

    /** When true, gameplay/UI feature hooks only run on Hypixel SkyBlock. */
    fun isSkyblockOnlyMode(): Boolean = ConfigManager.config.skyblockOnly

    /** When true, gameplay/UI feature hooks run this tick. */
    fun shouldRunFeatures(): Boolean {
        if (!isSkyblockOnlyMode()) return true
        return inSkyBlock
    }

    fun update() {
        val client = Minecraft.getInstance()
        inSingleplayer = client.isLocalServer

        val serverData = client.currentServer
        if (serverData == null) {
            onHypixel = false
            inSkyBlock = false
            return
        }

        val address = serverData.ip.lowercase()
        onHypixel = address.contains("hypixel.net") || address.contains("hypixel.io")

        // Scoreboard title check — expanded later with tab list / location APIs.
        inSkyBlock = onHypixel && hasSkyBlockScoreboard(client)
    }

    private fun hasSkyBlockScoreboard(client: Minecraft): Boolean {
        val scoreboard = client.level?.scoreboard ?: return false
        val objective = scoreboard.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR) ?: return false
        val title = objective.displayName.string.lowercase()
        return title.contains("skyblock") || title.contains("skiblock")
    }
}
