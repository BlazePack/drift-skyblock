package dev.drift.features.trading

import dev.drift.features.trading.TradeSessionFeature
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.DriftContainerLayout
import net.minecraft.resources.ResourceLocation

object TradeOverlayHooks {
    private var registered = false

    fun register() {
        if (registered) return
        registered = true

        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is AbstractContainerScreen<*>) return@register

            ScreenEvents.afterRender(screen).register(
                ResourceLocation.fromNamespaceAndPath("drift", "lowball_trade_overlay"),
            ) { _, graphics, _, _, _ ->
                if (!TradeOverlayUi.shouldDraw()) return@register

                val client = Minecraft.getInstance()
                val container = client.screen as? AbstractContainerScreen<*> ?: return@register
                val x = DriftContainerLayout.rightOf(container)
                val y = DriftContainerLayout.top(container)
                TradeOverlayUi.drawBesideTradeScreen(graphics, client.font, container, x, y)
            }

            ScreenEvents.remove(screen).register(
                ResourceLocation.fromNamespaceAndPath("drift", "lowball_trade_overlay_reset"),
            ) {
                if (!TradeSessionFeature.isInTrade()) {
                    LowballTradePanelState.clear()
                }
            }
        }
    }
}
