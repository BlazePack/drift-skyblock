package dev.drift.render

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** Draws legacy §-colored strings the same way as other Drift HUD panels. */
object DriftGuiText {
    fun lineHeight(font: Font): Int = font.lineHeight + 2

    fun drawLine(graphics: GuiGraphics, font: Font, x: Int, y: Int, text: String, defaultColor: Int = 0xFFFFFF) {
        graphics.drawString(font, text, x, y, defaultColor, true)
    }

    fun drawLabelValue(
        graphics: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        label: String,
        value: String,
        labelColor: Int = 0xFFAAAAAA.toInt(),
        valueColor: Int = 0xFFFFFFFF.toInt(),
    ) {
        graphics.drawString(font, label, x, y, labelColor, true)
        graphics.drawString(font, value, x + font.width(label), y, valueColor, true)
    }

}
