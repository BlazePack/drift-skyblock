package dev.drift.config.gui

import dev.drift.compat.displayClientMessage
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory

/** Opens the settings screen on the next client tick (a chat command would otherwise close it right away). */
object SettingsScreenOpener {
    private val log = LoggerFactory.getLogger("drift-settings")

    @Volatile
    private var pending = false

    fun requestOpen() {
        pending = true
    }

    fun tick(client: Minecraft) {
        if (!pending) return
        pending = false
        runCatching {
            client.gui.setScreen(DriftSettingsScreen(null))
        }.onFailure {
            log.error("Could not open settings screen", it)
            client.player?.displayClientMessage(Component.literal("§cDrift settings screen failed to open: ${it.message}"), false)
        }
    }
}
