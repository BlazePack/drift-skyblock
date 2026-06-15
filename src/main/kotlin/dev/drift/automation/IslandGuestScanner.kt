package dev.drift.automation

import dev.drift.hypixel.SkyBlockLocationDetector
import net.minecraft.client.Minecraft
import net.minecraft.client.player.AbstractClientPlayer

/** Counts other real players in the world while on your private island. */
object IslandGuestScanner {
    fun scanPlayersOnIsland(): List<String> {
        if (!SkyBlockLocationDetector.isOnPrivateIsland()) return emptyList()

        val client = Minecraft.getInstance()
        val self = client.player ?: return emptyList()
        val level = client.level ?: return emptyList()
        val selfName = self.gameProfile.name

        return level.players()
            .filterIsInstance<AbstractClientPlayer>()
            .mapNotNull { player ->
                val name = PlayerNameSanitizer.sanitize(player.gameProfile.name) ?: return@mapNotNull null
                if (isGuestPlayer(name, selfName)) name else null
            }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    private fun isGuestPlayer(name: String, selfName: String): Boolean {
        if (name.isBlank()) return false
        if (name.equals(selfName, ignoreCase = true)) return false
        return true
    }
}
