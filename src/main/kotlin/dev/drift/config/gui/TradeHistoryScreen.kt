package dev.drift.config.gui

import dev.drift.core.ModConstants
import dev.drift.data.pricing.TradeAutomationDatabase
import dev.drift.data.pricing.VisitorOfferRow
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import kotlin.math.max
import kotlin.math.min

/** Visitor offers logged from island trades. */
class TradeHistoryScreen(parent: Screen? = null) : Screen(Component.literal("Visitor Offers")) {
    private val parentScreen = parent
    private var scrollOffset = 0
    private var rows: List<VisitorOfferRow> = emptyList()

    private val rowHeight = 44
    private val panelHeight get() = min(height - 48, 460)

    private fun panelLeft(): Int = DriftUi.panelLeft(width)

    private fun panelTop(): Int = DriftUi.panelTop(height, panelHeight)

    override fun init() {
        TradeAutomationDatabase.init()
        rows = TradeAutomationDatabase.recentVisitorOffers(50)
        scrollOffset = scrollOffset.coerceIn(0, maxScroll())

        val panelLeft = panelLeft()
        val panelTop = panelTop()
        val panelH = panelHeight
        val btnY = panelTop + panelH - DriftTheme.FOOTER_H - 4

        clearWidgets()
        DriftActionButton(panelLeft + DriftTheme.CONTENT_PAD, btnY, "Back") { onClose() }
            .also { addRenderableWidget(it) }
        DriftActionButton(panelLeft + DriftTheme.PANEL_WIDTH - DriftTheme.CONTENT_PAD - 72, btnY, "Refresh") {
            rows = TradeAutomationDatabase.recentVisitorOffers(50)
            scrollOffset = 0
            init()
        }.also { addRenderableWidget(it) }
    }

    private fun maxScroll(): Int {
        val viewH = panelHeight - DriftTheme.HEADER_H - DriftTheme.FOOTER_H - 16
        val total = rows.size * rowHeight
        return max(0, total - viewH)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val panelLeft = panelLeft()
        if (mouseX < panelLeft || mouseX > panelLeft + DriftTheme.PANEL_WIDTH) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        }
        scrollOffset = (scrollOffset - scrollY.toInt() * 14).coerceIn(0, maxScroll())
        return true
    }

    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        context.fill(0, 0, width, height, DriftTheme.BACKDROP)
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        extractBackground(context, mouseX, mouseY, partialTick)

        val panelLeft = panelLeft()
        val panelTop = panelTop()
        val panelH = panelHeight

        DriftUi.drawMainCard(context, panelLeft, panelTop, panelH)
        DriftUi.drawHeader(
            context,
            font,
            panelLeft,
            panelTop,
            "${ModConstants.MOD_NAME} · Visitor Offers",
            "${rows.size} saved",
        )

        val listTop = panelTop + DriftTheme.HEADER_H + 8
        val listBottom = panelTop + panelH - DriftTheme.FOOTER_H - 8
        context.enableScissor(panelLeft + 1, listTop, panelLeft + DriftTheme.PANEL_WIDTH - 1, listBottom)

        if (rows.isEmpty()) {
            context.drawCenteredString(
                font,
                "No offers saved yet",
                panelLeft + DriftTheme.PANEL_WIDTH / 2,
                panelTop + panelH / 2 - 6,
                DriftTheme.MUTED,
            )
        } else {
            var y = listTop - scrollOffset
            val contentLeft = panelLeft + DriftTheme.CONTENT_PAD
            val contentWidth = DriftTheme.PANEL_WIDTH - DriftTheme.CONTENT_PAD * 2
            for (row in rows) {
                if (y + rowHeight >= listTop && y <= listBottom) {
                    drawRow(context, contentLeft, y, contentWidth, row)
                }
                y += rowHeight
            }
        }
        context.disableScissor()

        super.extractRenderState(context, mouseX, mouseY, partialTick)

        DriftUi.drawFooter(context, font, panelLeft, panelTop, panelH, "Scroll to browse saved offers")
    }

    private fun drawRow(context: GuiGraphicsExtractor, x: Int, y: Int, width: Int, row: VisitorOfferRow) {
        context.fill(x, y, x + width, y + rowHeight - 4, DriftTheme.INPUT_BG)
        context.fill(x, y, x + width, y + 1, DriftTheme.BORDER)
        context.text(font, row.itemName, x + 8, y + 6, DriftTheme.TEXT)
        val compLine = formatComps(row)
        if (compLine.isNotBlank()) {
            context.text(font, compLine, x + 8, y + 18, 0xFF93C5FD.toInt())
        }
        val attrs = truncate(font, row.attributesSummary, width - 16)
        context.text(font, attrs, x + 8, y + 30, DriftTheme.TEXT_DIM)
    }

    private fun formatComps(row: VisitorOfferRow): String = ""

    private fun formatCoins(v: Double): String = when {
        v >= 1_000_000 -> String.format("%.1fM", v / 1_000_000.0)
        v >= 1_000 -> String.format("%.0fk", v / 1_000.0)
        else -> v.toLong().toString()
    }

    private fun truncate(font: net.minecraft.client.gui.Font, text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var s = text
        while (s.length > 3 && font.width("$s…") > maxWidth) {
            s = s.dropLast(1)
        }
        return "$s…"
    }

    override fun onClose() {
        minecraft?.gui?.setScreen(parentScreen)
    }
}
