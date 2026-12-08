package dev.drift.config.gui

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

object DriftUi {
    data class Badge(val label: String, val on: Boolean, val tone: Tone = Tone.NEUTRAL) {
        enum class Tone { NEUTRAL, WARN, GOOD }
    }

    fun panelLeft(screenWidth: Int): Int = (screenWidth - DriftTheme.PANEL_WIDTH) / 2

    fun panelTop(screenHeight: Int, panelHeight: Int): Int =
        ((screenHeight - panelHeight) / 2).coerceAtLeast(24)

    fun drawMainCard(context: GuiGraphicsExtractor, left: Int, top: Int, height: Int) {
        context.fill(left, top, left + DriftTheme.PANEL_WIDTH, top + height, DriftTheme.CARD_BG)
        context.fill(left, top, left + DriftTheme.PANEL_WIDTH, top + 2, DriftTheme.ACCENT)
    }

    fun drawHeader(
        context: GuiGraphicsExtractor,
        font: Font,
        left: Int,
        top: Int,
        title: String,
        subtitle: String,
        badges: List<Badge> = emptyList(),
    ) {
        context.text(font, title, left + DriftTheme.CONTENT_PAD, top + 12, DriftTheme.TEXT)
        context.text(font, subtitle, left + DriftTheme.CONTENT_PAD, top + 26, DriftTheme.TEXT_DIM)
        var badgeX = left + DriftTheme.PANEL_WIDTH - DriftTheme.CONTENT_PAD
        for (badge in badges.asReversed()) {
            val color = when {
                badge.on && badge.tone == Badge.Tone.GOOD -> 0xFF22C55E.toInt()
                badge.tone == Badge.Tone.WARN -> 0xFFEAB308.toInt()
                else -> DriftTheme.MUTED
            }
            val w = font.width(badge.label) + 12
            badgeX -= w
            context.fill(badgeX, top + 10, badgeX + w, top + 24, DriftTheme.INPUT_BG)
            context.text(font, badge.label, badgeX + 6, top + 14, color)
            badgeX -= 6
        }
    }

    fun drawSectionShell(
        context: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        title: String,
    ) {
        context.fill(x, y, x + width, y + height, DriftTheme.INPUT_BG)
        context.fill(x, y, x + width, y + 1, DriftTheme.BORDER)
        context.text(font, title, x + 10, y + 10, DriftTheme.TEXT)
        context.text(font, "No settings wired yet", x + 10, y + 28, DriftTheme.MUTED)
    }

    fun drawFooter(
        context: GuiGraphicsExtractor,
        font: Font,
        left: Int,
        top: Int,
        panelHeight: Int,
        leftText: String = "",
        rightText: String = "",
    ) {
        val y = top + panelHeight - DriftTheme.FOOTER_H + 10
        if (leftText.isNotBlank()) {
            context.text(font, leftText, left + DriftTheme.CONTENT_PAD, y, DriftTheme.MUTED)
        }
        if (rightText.isNotBlank()) {
            val w = font.width(rightText)
            context.text(font, rightText, left + DriftTheme.PANEL_WIDTH - DriftTheme.CONTENT_PAD - w, y, DriftTheme.MUTED)
        }
    }
}
