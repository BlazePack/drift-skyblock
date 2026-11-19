package dev.drift.config.gui

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.network.chat.Component

/** Compact Athen-styled action button for secondary screens. */
class DriftActionButton(
    x: Int,
    y: Int,
    label: String,
    onPress: () -> Unit,
) : Button(
    x,
    y,
    72,
    20,
    Component.literal(label),
    { onPress() },
    DEFAULT_NARRATION,
) {
    override fun renderWidget(graphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val bg = if (isHoveredOrFocused) DriftTheme.HOVER_BG else DriftTheme.INPUT_BG
        graphics.fill(getX(), getY(), getX() + width, getY() + height, bg)
        DriftUi.outline(graphics, getX(), getY(), width, height, DriftTheme.OUTLINE)
        val font = Minecraft.getInstance().font
        val tw = font.width(message)
        graphics.drawString(
            font,
            message,
            getX() + (width - tw) / 2,
            getY() + (height - 8) / 2,
            DriftTheme.LAVENDER,
            false,
        )
    }
}
