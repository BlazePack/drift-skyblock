package dev.drift.compat

import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.chat.Component

/**
 * 26.x removed Player.displayClientMessage. Single shim so call sites stay unchanged.
 * overlay=false prints to the local chat (client-side only, never sent to the server).
 */
fun LocalPlayer.displayClientMessage(message: Component, overlay: Boolean) {
    if (overlay) {
        net.minecraft.client.Minecraft.getInstance().gui.hud.setOverlayMessage(message, false)
    } else {
        sendSystemMessage(message)
    }
}
