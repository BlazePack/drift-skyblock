package dev.drift.automation

import net.minecraft.network.chat.Component

/** Forwards game chat to [IslandChatMonitor] (Agent 1). */
object IslandChatBridge {
    fun onGameMessage(message: Component) {
        IslandChatMonitor.onGameMessage(message)
    }
}
