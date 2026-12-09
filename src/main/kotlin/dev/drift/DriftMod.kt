package dev.drift

import dev.drift.automation.ClientActions
import dev.drift.automation.IslandChatListener
import dev.drift.automation.LowballStartLoop
import dev.drift.data.pricing.TradeAutomationDatabase
import dev.drift.features.trading.TradeOverlayHooks
import dev.drift.features.trading.TradeSessionFeature
import dev.drift.command.DriftCommand
import dev.drift.config.ConfigManager
import dev.drift.config.gui.DriftSettings
import dev.drift.config.gui.SettingsScreenOpener
import dev.drift.core.FeatureRegistry
import dev.drift.core.ModConstants
import dev.drift.core.feature.HudRenderContext
import dev.drift.features.lowball.LowballGuestHud
import dev.drift.features.welcome.WelcomeFeature
import dev.drift.hypixel.SkyBlockDetector
import dev.drift.hypixel.SkyBlockLocationDetector
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.minecraft.resources.Identifier
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

class DriftMod : ClientModInitializer {
    override fun onInitializeClient() {
        log.info("Loading {} {}", ModConstants.MOD_NAME, ModConstants.VERSION)

        ConfigManager.load()
        runCatching { DriftSettings.setup() }
            .onFailure { log.error("Settings screen failed to register", it) }
        TradeAutomationDatabase.init()
        TradeSessionFeature.init()
        TradeOverlayHooks.register()
        IslandChatListener.register()
        registerFeatures()
        DriftCommand.register()
        FeatureRegistry.initEnabledFeatures()
        registerLowballGuestHud()

        var clientTick = 0L
        ClientTickEvents.END_CLIENT_TICK.register {
            clientTick++
            // SkyBlockDetector.update() already ran this tick in FeatureRegistry's tick hook (registered first).
            SkyBlockLocationDetector.tick(clientTick)
            LowballStartLoop.tick()
            ClientActions.tick()
            SettingsScreenOpener.tick(it)
        }

        log.info("{} ready ({} features registered)", ModConstants.MOD_NAME, FeatureRegistry.allFeatures().size)
    }

    private fun registerFeatures() {
        FeatureRegistry.register(WelcomeFeature)
    }

    private fun registerLowballGuestHud() {
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("drift", "lowball_guest_hud"),
            ) { graphics, tickCounter ->
            if (!SkyBlockDetector.shouldRunFeatures()) return@attachElementBefore
            val client = Minecraft.getInstance()
            val window = client.window
            LowballGuestHud.render(
                HudRenderContext(
                    graphics,
                    tickCounter.getGameTimeDeltaPartialTick(false),
                    window.guiScaledWidth,
                    window.guiScaledHeight,
                ),
            )
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(ModConstants.MOD_ID)
    }
}
