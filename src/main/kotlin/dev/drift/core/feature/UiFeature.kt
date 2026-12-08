package dev.drift.core.feature

import net.minecraft.client.gui.GuiGraphicsExtractor

/**
 * Features that draw on screen (HUD, world overlays, GUIs).
 */
abstract class UiFeature : ModFeature {
    /** Called each frame when enabled and [dev.drift.hypixel.SkyBlockDetector.shouldRunFeatures] is true. */
    open fun onHudRender(context: HudRenderContext) {}
}

data class HudRenderContext(
    val graphics: GuiGraphicsExtractor,
    val tickDelta: Float,
    val screenWidth: Int,
    val screenHeight: Int,
)
