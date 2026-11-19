package dev.drift.config.gui

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics

/** Shared drawing helpers for Athen-style Drift screens. */
object DriftUi {
    fun panelLeft(screenWidth: Int): Int = (screenWidth - DriftTheme.PANEL_W) / 2

    fun panelTop(screenHeight: Int): Int =
        ((screenHeight - DriftTheme.PANEL_H) / 2).coerceAtLeast(16)

    fun fillPanel(context: GuiGraphics, x: Int, y: Int, w: Int, h: Int, fill: Int = DriftTheme.PANEL_FILL) {
        context.fill(x, y, x + w, y + h, fill)
        outline(context, x, y, w, h, DriftTheme.OUTLINE)
    }

    fun outline(context: GuiGraphics, x: Int, y: Int, w: Int, h: Int, color: Int) {
        context.fill(x, y, x + w, y + 1, color)
        context.fill(x, y + h - 1, x + w, y + h, color)
        context.fill(x, y, x + 1, y + h, color)
        context.fill(x + w - 1, y, x + w, y + h, color)
    }

    fun drawBrand(context: GuiGraphics, font: Font, x: Int, y: Int, w: Int, h: Int) {
        fillPanel(context, x, y, w, h)
        val label = "Drift"
        val tw = font.width(label)
        context.drawString(font, label, x + (w - tw) / 2, y + (h - 8) / 2, DriftTheme.LAVENDER, false)
    }

    fun drawSearchBar(
        context: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        query: String,
        focused: Boolean,
    ) {
        fillPanel(context, x, y, w, h)
        val boxX = x + 8
        val boxY = y + (h - 18) / 2
        val boxW = 180
        context.fill(boxX, boxY, boxX + boxW, boxY + 18, DriftTheme.INPUT_BG)
        outline(context, boxX, boxY, boxW, 18, if (focused) DriftTheme.OUTLINE_STRONG else DriftTheme.OUTLINE)
        val shown = if (query.isEmpty() && !focused) "Search..." else query + if (focused) "_" else ""
        val color = if (query.isEmpty() && !focused) DriftTheme.OVERLAY0 else DriftTheme.TEXT
        context.drawString(font, shown.take(28), boxX + 6, boxY + 5, color, false)
    }

    fun drawCategoryRow(
        context: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        label: String,
        selected: Boolean,
        hovered: Boolean,
    ) {
        val bg = when {
            selected -> DriftTheme.SELECTED_BG
            hovered -> DriftTheme.HOVER_BG
            else -> 0
        }
        if (bg != 0) {
            context.fill(x, y, x + w, y + h, bg)
            if (selected) outline(context, x, y, w, h, DriftTheme.OUTLINE_STRONG)
        }
        val color = if (selected) DriftTheme.LAVENDER else DriftTheme.SUBTEXT0
        context.drawString(font, label, x + 8, y + (h - 8) / 2, color, false)
    }

    fun drawModuleRow(
        context: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        name: String,
        selected: Boolean,
        enabled: Boolean?,
        hovered: Boolean,
    ) {
        val bg = when {
            selected -> DriftTheme.SELECTED_BG
            hovered -> DriftTheme.HOVER_BG
            else -> 0
        }
        if (bg != 0) {
            context.fill(x, y, x + w, y + h, bg)
            if (selected) outline(context, x, y, w, h, DriftTheme.OUTLINE_STRONG)
        }
        context.drawString(font, name, x + 8, y + (h - 8) / 2, DriftTheme.TEXT, false)
        if (enabled != null) {
            drawSwitch(context, x + w - DriftTheme.SWITCH_W - 8, y + (h - DriftTheme.SWITCH_H) / 2, enabled)
        }
    }

    fun drawSwitch(context: GuiGraphics, x: Int, y: Int, on: Boolean) {
        val track = if (on) DriftTheme.LAVENDER else DriftTheme.SURFACE0
        context.fill(x, y, x + DriftTheme.SWITCH_W, y + DriftTheme.SWITCH_H, track)
        outline(context, x, y, DriftTheme.SWITCH_W, DriftTheme.SWITCH_H, DriftTheme.SURFACE1)
        val knobX = if (on) x + DriftTheme.SWITCH_W - 12 else x + 2
        context.fill(knobX, y + 2, knobX + 10, y + DriftTheme.SWITCH_H - 2, DriftTheme.TEXT)
    }

    fun drawSettingRow(
        context: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        label: String,
        value: String,
        hovered: Boolean,
    ) {
        if (hovered) {
            context.fill(x, y, x + w, y + DriftTheme.ROW_H, DriftTheme.HOVER_BG)
        }
        context.drawString(font, label, x + 8, y + 7, DriftTheme.SUBTEXT1, false)
        val vw = font.width(value)
        context.drawString(font, value, x + w - vw - 8, y + 7, DriftTheme.TEXT, false)
    }

    fun drawInfoCard(
        context: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        title: String,
        lines: List<String>,
    ) {
        context.fill(x, y, x + w, y + h, DriftTheme.INPUT_BG)
        outline(context, x, y, w, h, DriftTheme.OUTLINE)
        context.drawString(font, title, x + 14, y + 12, DriftTheme.TEXT, false)
        var ty = y + 32
        for (line in lines) {
            context.drawString(font, line, x + 14, ty, DriftTheme.SUBTEXT0, false)
            ty += 14
        }
    }

    fun hit(mx: Double, my: Double, x: Int, y: Int, w: Int, h: Int): Boolean =
        mx >= x && mx < x + w && my >= y && my < y + h
}
