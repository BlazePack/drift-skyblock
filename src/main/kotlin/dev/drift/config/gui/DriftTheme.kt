package dev.drift.config.gui

/**
 * Catppuccin Mocha palette and layout metrics, adapted from Athen's config UI
 * (skies-starred/Athen) for Drift's vanilla GuiGraphics renderer.
 */
object DriftTheme {
    // Layout (Athen panel ~650×350)
    const val PANEL_W = 650
    const val PANEL_H = 350
    const val SIDEBAR_W = 140
    const val TOP_H = 32
    const val GAP = 8
    const val MODULES_W = 205
    const val CONTENT_PAD = 10
    const val ROW_H = 22
    const val SWITCH_W = 28
    const val SWITCH_H = 14

    // Catppuccin Mocha (ARGB)
    const val CRUST = 0xFF11111B.toInt()
    const val MANTLE = 0xE0181825.toInt()
    const val BASE = 0xFF1E1E2E.toInt()
    const val SURFACE0 = 0xFF313244.toInt()
    const val SURFACE1 = 0xFF45475A.toInt()
    const val OVERLAY0 = 0xFF6C7086.toInt()
    const val OVERLAY1 = 0xFF7F849C.toInt()
    const val SUBTEXT0 = 0xFFA6ADC8.toInt()
    const val SUBTEXT1 = 0xFFBAC2DE.toInt()
    const val TEXT = 0xFFCDD6F4.toInt()
    const val LAVENDER = 0xFFB4BEFE.toInt()
    const val MAUVE = 0xFFCBA6F7.toInt()
    const val GREEN = 0xFFA6E3A1.toInt()
    const val YELLOW = 0xFFF9E2AF.toInt()
    const val RED = 0xFFF38BA8.toInt()
    const val PEACH = 0xFFFAB387.toInt()
    const val SKY = 0xFF89DCEB.toInt()

    const val BACKDROP = 0x40000000
    const val PANEL_FILL = 0xE0181825.toInt()
    const val OUTLINE = 0x2EB4BEFE
    const val OUTLINE_STRONG = 0x80B4BEFE.toInt()
    const val SELECTED_BG = 0x4DB4BEFE
    const val HOVER_BG = 0x33B4BEFE
    const val DIVIDER = 0x5945475A
    const val INPUT_BG = 0x73313244
}
