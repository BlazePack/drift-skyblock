package dev.drift.features.lowball

import dev.drift.automation.IslandVisitorTracker
import dev.drift.automation.LowballStartLoop
import dev.drift.config.ConfigManager
import dev.drift.core.feature.HudRenderContext
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

/** Top-right: guest count vs target while lowball is running. */
object LowballGuestHud {
    private const val PANEL_WIDTH = 72
    private const val PAD = 6
    private const val LINE = 10
    private const val BG = 0xCC0A1628.toInt()
    private const val BORDER = 0xFF22C55E.toInt()
    private const val COUNT_COLOR = 0xFF4ADE80.toInt()

    fun render(context: HudRenderContext) {
        if (!LowballStartLoop.isRunning()) return

        val count = IslandVisitorTracker.visitorCount()
        val target = ConfigManager.config.islandLowball.targetVisitorCount
        val lines = listOf(
            "Island",
            "$count / $target",
        )

        val height = PAD * 2 + lines.size * LINE
        val x = context.screenWidth - PANEL_WIDTH - 4
        val y = 4

        drawPanel(context.graphics, Minecraft.getInstance().font, x, y, lines, height)
    }

    private fun drawPanel(graphics: GuiGraphicsExtractor, font: Font, x: Int, y: Int, lines: List<String>, height: Int) {
        graphics.fill(x, y, x + PANEL_WIDTH, y + height, BG)
        graphics.fill(x, y, x + PANEL_WIDTH, y + 1, BORDER)

        var textY = y + PAD
        for ((i, line) in lines.withIndex()) {
            val color = if (i == 1) COUNT_COLOR else 0xFFFFFF
            graphics.text(font, line, x + PAD, textY, color, true)
            textY += LINE
        }
    }
}
