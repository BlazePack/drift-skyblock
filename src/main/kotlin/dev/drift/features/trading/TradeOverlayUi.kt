package dev.drift.features.trading

import dev.drift.automation.LowballStartLoop
import dev.drift.automation.TradeOtherItemPicker
import dev.drift.config.ConfigManager
import dev.drift.features.trading.LowballTradePanelState.PricingState
import dev.drift.render.DriftGuiText
import dev.drift.features.trading.TradeSessionFeature
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen

/** Pricing panel beside trade GUI: item name(s) + first / max / sell only. */
object TradeOverlayUi {
    private const val PANEL_WIDTH = 228
    private const val PAD = 8
    private const val BG = 0xF00D1528.toInt()
    private const val BORDER = 0xFF3B82F6.toInt()

    fun shouldDraw(): Boolean =
        ConfigManager.config.islandLowball.showTradeOverlay &&
            LowballStartLoop.isRunning() &&
            LowballStartLoop.phase == LowballStartLoop.Phase.ON_ISLAND &&
            TradeSessionFeature.isInTrade()

    fun drawBesideTradeScreen(
        graphics: GuiGraphicsExtractor,
        font: Font,
        @Suppress("UNUSED_PARAMETER") screen: AbstractContainerScreen<*>,
        panelX: Int,
        panelY: Int,
    ) {
        if (!shouldDraw()) return

        val stacks = TradeOtherItemPicker.pickAllOtherPlayerItems()
        val panel = LowballTradePanelState.current

        val firstOffer = panel?.firstOffer ?: "—"
        val maxOffer = panel?.maxOffer ?: "—"
        val sellPrice = panel?.sellPrice ?: "—"
        val anchorPrice = panel?.anchorPrice ?: "—"
        val anchorDetail = panel?.anchorDetail.orEmpty()
        val offerDetail = panel?.offerDetail.orEmpty()
        val anchorRank = ConfigManager.config.lowball.anchorPriceRank

        val lines = buildList {
            if (stacks.isEmpty()) {
                add(OverlayLine.Plain("Waiting for item…", 0xFFEAB308.toInt()))
            } else {
                for (stack in stacks) {
                    add(OverlayLine.Plain(TradeOtherItemPicker.displayName(stack), 0xFFFFFFFF.toInt()))
                }
            }
            val anchorLabel = when (anchorRank) {
                1 -> "1st cheapest"
                2 -> "2nd cheapest"
                3 -> "3rd cheapest"
                else -> "${anchorRank}th cheapest"
            }
            add(OverlayLine.LabelValue("Anchor ($anchorLabel): ", anchorPrice))
            if (anchorDetail.isNotBlank()) {
                add(OverlayLine.Plain(anchorDetail, 0xFF94A3B8.toInt()))
            }
            add(OverlayLine.LabelValue("First offer: ", firstOffer))
            add(OverlayLine.LabelValue("Max offer: ", maxOffer))
            add(OverlayLine.LabelValue("Sell at: ", sellPrice))
            if (offerDetail.isNotBlank()) {
                add(OverlayLine.Plain(offerDetail, 0xFF64748B.toInt()))
            }
            if (panel?.pricingState == PricingState.READY) {
                add(OverlayLine.Plain("See chat for 3 comps", 0xFF64748B.toInt()))
            }
        }

        val lineH = DriftGuiText.lineHeight(font)
        val height = PAD * 2 + lines.sumOf { it.height(lineH) }
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + height, BG)
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 2, BORDER)

        var textY = panelY + PAD
        for (line in lines) {
            textY += line.draw(graphics, font, panelX + PAD, textY, lineH)
        }
    }

    private sealed interface OverlayLine {
        fun height(lineH: Int): Int
        fun draw(graphics: GuiGraphicsExtractor, font: Font, x: Int, y: Int, lineH: Int): Int

        data class Plain(val text: String, val color: Int) : OverlayLine {
            override fun height(lineH: Int) = lineH
            override fun draw(graphics: GuiGraphicsExtractor, font: Font, x: Int, y: Int, lineH: Int): Int {
                DriftGuiText.drawLine(graphics, font, x, y, text, color)
                return lineH
            }
        }

        data class LabelValue(val label: String, val value: String) : OverlayLine {
            override fun height(lineH: Int) = lineH
            override fun draw(graphics: GuiGraphicsExtractor, font: Font, x: Int, y: Int, lineH: Int): Int {
                DriftGuiText.drawLabelValue(graphics, font, x, y, label, value)
                return lineH
            }
        }
    }
}
