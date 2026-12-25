package dev.drift.features.welcome

import dev.drift.compat.displayClientMessage
import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import dev.drift.core.feature.GameplayFeature
import dev.drift.hypixel.SkyBlockDetector
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component

object WelcomeFeature : GameplayFeature() {
    override val id = "welcome_message"
    override val displayName = "Welcome Message"
    override val description = "Sends a one-time chat message when you join a world."

    /** Carried over by a live update so the greeting is not repeated. */
    var greetedThisSession = false

    override fun isEnabled(): Boolean = ConfigManager.isFeatureEnabled(id)

    override fun onEnable() {
        greetedThisSession = false
    }

    override fun onClientTick() {
        if (greetedThisSession) return
        val player = Minecraft.getInstance().player ?: return
        if (SkyBlockDetector.isSkyblockOnlyMode() && !SkyBlockDetector.inSkyBlock) return

        player.displayClientMessage(
            Component.literal("§a${ModConstants.MOD_NAME} §7is active. Use §e/drift §7for commands."),
            false,
        )
        greetedThisSession = true
    }
}
