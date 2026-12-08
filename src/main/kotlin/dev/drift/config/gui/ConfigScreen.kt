package dev.drift.config.gui

import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import kotlin.math.max

/**
 * In-game settings shell matching Lovable [DriftSettingsPage].
 * Structure only — sections are empty until settings are wired in during development.
 */
class ConfigScreen(parent: Screen? = null) : Screen(Component.literal("${ModConstants.MOD_NAME} Settings")) {
    private val parentScreen = parent
    private var scrollOffset = 0

    private val panelHeight get() = DriftSettingsLayout.panelHeight()
    private val panelLeft get() = DriftUi.panelLeft(width)
    private val panelTop get() = DriftUi.panelTop(height, panelHeight)

    private val contentTop get() = panelTop + DriftTheme.HEADER_H + DriftTheme.CONTENT_PAD
    private val contentBottom get() = panelTop + panelHeight - DriftTheme.FOOTER_H - DriftTheme.CONTENT_PAD

    override fun init() {
        // Barebones: no widgets yet. Controls will be added per section as features ship.
    }

    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        context.fill(0, 0, width, height, DriftTheme.BACKDROP)
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        extractBackground(context, mouseX, mouseY, partialTick)

        val left = panelLeft
        val top = panelTop

        DriftUi.drawMainCard(context, left, top, panelHeight)

        DriftUi.drawHeader(
            context = context,
            font = font,
            left = left,
            top = top,
            title = DriftSettingsLayout.TITLE,
            subtitle = DriftSettingsLayout.SUBTITLE,
            badges = listOf(
                DriftUi.Badge("Auto OFF", on = false),
                DriftUi.Badge("Test OFF", on = false, tone = DriftUi.Badge.Tone.WARN),
            ),
        )

        val contentHeight = contentBottom - contentTop
        val totalContent = panelHeight - DriftTheme.HEADER_H - DriftTheme.FOOTER_H - DriftTheme.CONTENT_PAD * 2
        val maxScroll = max(0, totalContent - contentHeight)
        scrollOffset = scrollOffset.coerceIn(0, maxScroll)

        context.enableScissor(
            left + 1,
            contentTop,
            left + DriftTheme.PANEL_WIDTH - 1,
            contentBottom,
        )

        var sectionY = contentTop - scrollOffset
        val sectionW = DriftTheme.PANEL_WIDTH - DriftTheme.CONTENT_PAD * 2
        val sectionX = left + DriftTheme.CONTENT_PAD

        DriftSettingsLayout.sectionTitles.forEachIndexed { index, title ->
            val isStatus = index == DriftSettingsLayout.sectionTitles.lastIndex
            val sectionH = DriftSettingsLayout.sectionHeight(0, isStatus)

            DriftUi.drawSectionShell(
                context = context,
                font = font,
                x = sectionX,
                y = sectionY,
                width = sectionW,
                height = sectionH,
                title = title,
            )

            sectionY += sectionH
            if (index < DriftSettingsLayout.sectionTitles.lastIndex) {
                sectionY += DriftTheme.SECTION_GAP
            }
        }

        context.disableScissor()

        DriftUi.drawFooter(
            context = context,
            font = font,
            left = left,
            top = top,
            panelHeight = panelHeight,
            leftText = DriftSettingsLayout.FOOTER_LEFT,
            rightText = DriftSettingsLayout.FOOTER_RIGHT,
        )

        super.extractRenderState(context, mouseX, mouseY, partialTick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (mouseX >= panelLeft && mouseX <= panelLeft + DriftTheme.PANEL_WIDTH &&
            mouseY >= panelTop && mouseY <= panelTop + panelHeight
        ) {
            val contentHeight = contentBottom - contentTop
            val totalContent = panelHeight - DriftTheme.HEADER_H - DriftTheme.FOOTER_H - DriftTheme.CONTENT_PAD * 2
            val maxScroll = max(0, totalContent - contentHeight)
            scrollOffset = (scrollOffset - scrollY * 16).toInt().coerceIn(0, maxScroll)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun isPauseScreen(): Boolean = false

    override fun onClose() {
        ConfigManager.save()
        minecraft?.gui?.setScreen(parentScreen)
    }
}
