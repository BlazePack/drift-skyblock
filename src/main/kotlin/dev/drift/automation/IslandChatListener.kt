package dev.drift.automation

import dev.drift.config.ConfigManager
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.network.chat.Component

object IslandChatListener {
    private var registered = false

    fun register() {
        if (registered) return
        registered = true
        ClientReceiveMessageEvents.ALLOW_GAME.register { message: Component, overlay: Boolean ->
            if (!overlay && shouldMonitorChat()) {
                IslandChatBridge.onGameMessage(message)
            }
            true
        }
    }

    private fun shouldMonitorChat(): Boolean =
        LowballStartLoop.isRunning()
}
