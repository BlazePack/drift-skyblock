package dev.drift.boot

import com.mojang.brigadier.CommandDispatcher
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.client.DeltaTracker
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.player.KeyboardInput
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket

/**
 * The line between the loader (this `boot` package and the mixins, loaded once by Fabric) and
 * Drift itself (everything else, swappable while the game runs with `/drift update`).
 *
 * The loader owns every Fabric registration and forwards each event to the current module, so a
 * new module can replace the old one without anything left pointing at old code.
 *
 * Changing this interface, anything else in `boot`, the mixins or fabric.mod.json makes the next
 * update a restart-only one (see [ShellCheck]). Keep it small and stable.
 */
interface DriftModule {
    /** Load config and data. Called once, before any event. */
    fun start(version: String)

    /** Stop all automation and background work. No more events arrive after this. */
    fun stop()

    /** Why Drift can't be replaced right now (such as an open trade), or null if it can. */
    fun busyReason(): String?

    /** A little state to hand to the next module on a live update. */
    fun exportState(): Map<String, String>
    fun importState(state: Map<String, String>)

    fun onClientTick()
    fun onGameMessage(message: Component, overlay: Boolean)

    fun onOpenScreen(packet: ClientboundOpenScreenPacket)
    fun onContainerSetSlot(packet: ClientboundContainerSetSlotPacket)
    fun onContainerClose(packet: ClientboundContainerClosePacket)

    /** After the game turned the physical keys into movement for this tick. */
    fun onKeyboardInput(input: KeyboardInput)

    fun renderHud(graphics: GuiGraphicsExtractor, delta: DeltaTracker)

    /** After a chest-like screen was drawn. */
    fun renderContainerScreen(screen: AbstractContainerScreen<*>, graphics: GuiGraphicsExtractor)
    fun onContainerScreenRemoved(screen: AbstractContainerScreen<*>)

    /** The module's own `/drift ...` command tree, rooted at the literal "drift". */
    fun commands(): CommandDispatcher<FabricClientCommandSource>
}
