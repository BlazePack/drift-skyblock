package dev.drift.features.trading

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.DriftContainerLayout

object TradeOverlayHooks {
    fun render(screen: AbstractContainerScreen<*>, graphics: GuiGraphicsExtractor) {
        if (!TradeOverlayUi.shouldDraw()) return
        val x = DriftContainerLayout.rightOf(screen)
        val y = DriftContainerLayout.top(screen)
        TradeOverlayUi.drawBesideTradeScreen(graphics, Minecraft.getInstance().font, screen, x, y)
    }

    fun onRemoved() {
        if (!TradeSessionFeature.isInTrade()) LowballTradePanelState.clear()
    }
}
