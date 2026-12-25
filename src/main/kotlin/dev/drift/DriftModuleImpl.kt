package dev.drift

import com.mojang.brigadier.CommandDispatcher
import dev.drift.automation.ClientActions
import dev.drift.automation.IslandChatMonitor
import dev.drift.automation.IslandNegotiationChat
import dev.drift.automation.IslandTradeCompletion
import dev.drift.automation.IslandTradeRequestNudge
import dev.drift.automation.IslandTradeSessionManager
import dev.drift.automation.LowballStartLoop
import dev.drift.automation.PlayerMovementController
import dev.drift.automation.TradeGuiAutomation
import dev.drift.boot.DriftModule
import dev.drift.command.DriftCommand
import dev.drift.compat.displayClientMessage
import dev.drift.config.ConfigManager
import dev.drift.config.gui.SettingsScreenOpener
import dev.drift.core.FeatureRegistry
import dev.drift.core.ModConstants
import dev.drift.core.feature.HudRenderContext
import dev.drift.data.pricing.TradeAutomationDatabase
import dev.drift.features.lowball.LowballGuestHud
import dev.drift.features.trading.TradeOverlayHooks
import dev.drift.features.trading.TradeSessionFeature
import dev.drift.features.welcome.WelcomeFeature
import dev.drift.hypixel.SkyBlockDetector
import dev.drift.hypixel.SkyBlockLocationDetector
import dev.drift.inventory.OtherInventoryData
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.client.DeltaTracker
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.player.KeyboardInput
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket
import org.slf4j.LoggerFactory

/**
 * Drift itself. The loader (`boot`) creates this at startup and again from the new jar on
 * `/drift update`, so never register anything with Fabric or Minecraft from here: add an event to
 * [DriftModule] and forward it from `Boot` instead.
 */
class DriftModuleImpl : DriftModule {
    private val log = LoggerFactory.getLogger(ModConstants.MOD_ID)
    private val commands = CommandDispatcher<FabricClientCommandSource>()
    private var clientTick = 0L

    override fun start(version: String) {
        log.info("Loading {} {}", ModConstants.MOD_NAME, version)
        ConfigManager.load()
        TradeAutomationDatabase.init()
        FeatureRegistry.register(WelcomeFeature)
        DriftCommand.register(commands)
        FeatureRegistry.initEnabledFeatures()
        log.info("{} ready ({} features registered)", ModConstants.MOD_NAME, FeatureRegistry.allFeatures().size)
    }

    override fun stop() {
        // First, so nothing the steps below or late background work trigger can reach the server.
        ClientActions.shutDown()
        haltAutomation()
        IslandNegotiationChat.shutDown()
        IslandTradeRequestNudge.shutDown()
    }

    override fun busyReason(): String? = when {
        TradeGuiAutomation.isTradeOpen() || IslandTradeCompletion.isBusy() -> "a trade is open"
        IslandTradeSessionManager.activeSession != null -> "Drift is in the middle of a negotiation"
        else -> null
    }

    override fun exportState(): Map<String, String> = mapOf(
        STATE_LOWBALL_RUNNING to LowballStartLoop.isRunning().toString(),
        STATE_GREETED to WelcomeFeature.greetedThisSession.toString(),
    )

    override fun importState(state: Map<String, String>) {
        WelcomeFeature.greetedThisSession = state[STATE_GREETED].toBoolean()
        // Not restarted by itself: new code should only start trading when the player says so.
        if (state[STATE_LOWBALL_RUNNING].toBoolean()) {
            tell("§eLowballing was stopped for the update. Run §f/drift lowball start§e to continue.")
        }
    }

    override fun onClientTick() {
        try {
            TradeSessionFeature.tick()
            FeatureRegistry.tick()
            SkyBlockLocationDetector.tick(++clientTick)
            LowballStartLoop.tick()
            ClientActions.tick()
            SettingsScreenOpener.tick(Minecraft.getInstance())
        } catch (e: Exception) {
            // The loader keeps the game alive after an error, but automation must not carry on half-broken.
            if (LowballStartLoop.isRunning()) {
                haltAutomation()
                tell("§cDrift hit an error and stopped lowballing. Details are in the game log.")
            }
            throw e
        }
    }

    override fun onGameMessage(message: Component, overlay: Boolean) {
        if (!overlay && LowballStartLoop.isRunning()) IslandChatMonitor.onGameMessage(message)
    }

    override fun onOpenScreen(packet: ClientboundOpenScreenPacket) = OtherInventoryData.onOpenScreen(packet)
    override fun onContainerSetSlot(packet: ClientboundContainerSetSlotPacket) = OtherInventoryData.onContainerSetSlot(packet)
    override fun onContainerClose(packet: ClientboundContainerClosePacket) = OtherInventoryData.onContainerClose(packet)

    override fun onKeyboardInput(input: KeyboardInput) = PlayerMovementController.applyAfterKeyboardTick(input)

    override fun renderHud(graphics: GuiGraphicsExtractor, delta: DeltaTracker) {
        if (!SkyBlockDetector.shouldRunFeatures()) return
        val window = Minecraft.getInstance().window
        val context = HudRenderContext(
            graphics,
            delta.getGameTimeDeltaPartialTick(false),
            window.guiScaledWidth,
            window.guiScaledHeight,
        )
        FeatureRegistry.renderHud(context)
        LowballGuestHud.render(context)
    }

    override fun renderContainerScreen(screen: AbstractContainerScreen<*>, graphics: GuiGraphicsExtractor) =
        TradeOverlayHooks.render(screen, graphics)

    override fun onContainerScreenRemoved(screen: AbstractContainerScreen<*>) = TradeOverlayHooks.onRemoved()

    override fun commands(): CommandDispatcher<FabricClientCommandSource> = commands

    private fun haltAutomation() {
        runCatching { LowballStartLoop.stop() }.onFailure { log.error("Lowball did not stop cleanly", it) }
        val player = Minecraft.getInstance().player
        if (player != null) PlayerMovementController.clearInput(player) else PlayerMovementController.stopWalk()
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.displayClientMessage(Component.literal(text), false)
    }

    private companion object {
        const val STATE_LOWBALL_RUNNING = "lowballRunning"
        const val STATE_GREETED = "greeted"
    }
}
