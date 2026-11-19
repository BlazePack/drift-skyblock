package dev.drift.config.gui

import dev.drift.core.ModConstants
import dev.drift.data.pricing.TradeAutomationDatabase
import dev.drift.data.pricing.VisitorOfferRow
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import kotlin.math.max
import kotlin.math.min

/** Visitor offers log — Athen-styled panel using DriftTheme. */
class TradeHistoryScreen(parent: Screen? = null) : Screen(Component.literal("Visitor Offers")) {
    private val parentScreen = parent
    private var scrollOffset = 0
    private var rows: List<VisitorOfferRow> = emptyList()

    private val rowHeight = 44
    private val panelW = DriftTheme.PANEL_W
    private val panelH get() = min(height - 48, 460)

    private fun panelLeft(): Int = (width - panelW) / 2
    private fun panelTop(): Int = ((height - panelH) / 2).coerceAtLeast(16)

    override fun init() {
        TradeAutomationDatabase.init()
        rows = TradeAutomationDatabase.recentVisitorOffers(50)
        scrollOffset = scrollOffset.coerceIn(0, maxScroll())
        clearWidgets()

        val left = panelLeft()
        val top = panelTop()
        val btnY = top + panelH - 28

        DriftActionButton(left + DriftTheme.CONTENT_PAD, btnY, "Back") { onClose() }
            .also { addRenderableWidget(it) }
        DriftActionButton(left + panelW - DriftTheme.CONTENT_PAD - 72, btnY, "Refresh") {
            rows = TradeAutomationDatabase.recentVisitorOffers(50)
            scrollOffset = 0
            init()
        }.also { addRenderableWidget(it) }
    }

    private fun maxScroll(): Int {
        val viewH = panelH - DriftTheme.TOP_H - 40 - 16
        val total = rows.size * rowHeight
        return max(0, total - viewH)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val left = panelLeft()
        if (mouseX < left || mouseX > left + panelW) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        }
        scrollOffset = (scrollOffset - scrollY.toInt() * 14).coerceIn(0, maxScroll())
        return true
    }

    override fun renderBackground(context: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        context.fill(0, 0, width, height, DriftTheme.BACKDROP)
    }

    override fun render(context: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        renderBackground(context, mouseX, mouseY, partialTick)

        val left = panelLeft()
        val top = panelTop()
        val h = panelH

        DriftUi.fillPanel(context, left, top, panelW, h)
        context.drawString(font, "${ModConstants.MOD_NAME} · Visitor Offers", left + 12, top + 10, DriftTheme.TEXT, false)
        context.drawString(font, "${rows.size} saved", left + 12, top + 22, DriftTheme.SUBTEXT0, false)

        val listTop = top + DriftTheme.TOP_H + 12
        val listBottom = top + h - 36
        context.enableScissor(left + 1, listTop, left + panelW - 1, listBottom)

        if (rows.isEmpty()) {
            context.drawString(
                font,
                "No visitor offers logged yet.",
                left + panelW / 2 - font.width("No visitor offers logged yet.") / 2,
                listTop + 20,
                DriftTheme.OVERLAY0,
                false,
            )
        } else {
            val contentLeft = left + DriftTheme.CONTENT_PAD
            val contentWidth = panelW - DriftTheme.CONTENT_PAD * 2
            var y = listTop - scrollOffset
            for (row in rows) {
                if (y + rowHeight >= listTop && y <= listBottom) {
                    drawRow(context, contentLeft, y, contentWidth, row)
                }
                y += rowHeight
            }
        }
        context.disableScissor()

        context.drawString(font, "Scroll to browse · Esc to close", left + 12, top + h - 14, DriftTheme.OVERLAY0, false)
        super.render(context, mouseX, mouseY, partialTick)
    }

    private fun drawRow(context: GuiGraphics, x: Int, y: Int, width: Int, row: VisitorOfferRow) {
        context.fill(x, y, x + width, y + rowHeight - 4, DriftTheme.INPUT_BG)
        DriftUi.outline(context, x, y, width, rowHeight - 4, DriftTheme.OUTLINE)
        context.drawString(font, row.itemName, x + 8, y + 6, DriftTheme.TEXT, false)
        val attrs = truncate(row.attributesSummary, width - 16)
        if (attrs.isNotBlank()) {
            context.drawString(font, attrs, x + 8, y + 22, DriftTheme.SUBTEXT0, false)
        }
    }

    private fun truncate(text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var s = text
        while (s.length > 3 && font.width("$s…") > maxWidth) {
            s = s.dropLast(1)
        }
        return "$s…"
    }

    override fun isPauseScreen(): Boolean = false

    override fun onClose() {
        minecraft?.setScreen(parentScreen)
    }
}
