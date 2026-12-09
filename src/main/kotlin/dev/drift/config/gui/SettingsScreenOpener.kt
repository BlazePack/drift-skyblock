package dev.drift.config.gui

import com.teamresourceful.resourcefulconfig.api.client.ResourcefulConfigScreen
import dev.drift.core.ModConstants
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
            DriftSettings.setup()
            // Show what config.json holds now (chat commands may have changed it since last time).
            SettingsBinding.pullAll()
            client.gui.setScreen(ResourcefulConfigScreen.getFactory(ModConstants.MOD_ID).apply(null))
        }.onFailure {
            log.error("Could not open settings screen", it)
            client.player?.displayClientMessage(Component.literal("§cDrift settings screen failed to open: ${it.message}"), false)
        }
    }
}
