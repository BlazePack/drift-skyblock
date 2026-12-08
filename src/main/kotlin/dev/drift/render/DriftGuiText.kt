package dev.drift.render

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

/** Draws legacy §-colored strings the same way as other Drift HUD panels. */
object DriftGuiText {
    fun lineHeight(font: Font): Int = font.lineHeight + 2

    fun drawLine(graphics: GuiGraphicsExtractor, font: Font, x: Int, y: Int, text: String, defaultColor: Int = 0xFFFFFF) {
        graphics.text(font, text, x, y, defaultColor, true)
    }

    fun drawLabelValue(
        graphics: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        label: String,
        value: String,
        labelColor: Int = 0xFFAAAAAA.toInt(),
        valueColor: Int = 0xFFFFFFFF.toInt(),
    ) {
        graphics.text(font, label, x, y, labelColor, true)
        graphics.text(font, value, x + font.width(label), y, valueColor, true)
    }

}
