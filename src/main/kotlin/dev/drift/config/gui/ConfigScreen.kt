package dev.drift.config.gui

import com.mojang.blaze3d.platform.InputConstants
import dev.drift.config.ConfigManager
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/**
 * Athen-inspired config UI: brand bar, search, category sidebar, modules + settings.
 * Vanilla GuiGraphics port of Athen's Cascade ConfigUI layout language.
 */
class ConfigScreen(parent: Screen? = null) : Screen(Component.literal("Config UI [Drift]")) {
    private val parentScreen = parent

    private var category: ConfigCategory = ConfigCategory.INFO
    private var activeModule: ConfigModules.Module? = null
    private var searchQuery = ""
    private var searchFocused = false
    private var modulesScroll = 0
    private var settingsScroll = 0
    private var infoScroll = 0

    private val left get() = DriftUi.panelLeft(width)
    private val top get() = DriftUi.panelTop(height)

    private val brandX get() = left
    private val brandY get() = top
    private val brandW get() = DriftTheme.SIDEBAR_W
    private val brandH get() = DriftTheme.TOP_H

    private val searchX get() = left + DriftTheme.SIDEBAR_W + DriftTheme.GAP
    private val searchY get() = top
    private val searchW get() = DriftTheme.PANEL_W - DriftTheme.SIDEBAR_W - DriftTheme.GAP
    private val searchH get() = DriftTheme.TOP_H

    private val sideX get() = left
    private val sideY get() = top + DriftTheme.TOP_H + DriftTheme.GAP
    private val sideW get() = DriftTheme.SIDEBAR_W
    private val sideH get() = DriftTheme.PANEL_H - DriftTheme.TOP_H - DriftTheme.GAP

    private val bodyX get() = left + DriftTheme.SIDEBAR_W + DriftTheme.GAP
    private val bodyY get() = sideY
    private val bodyW get() = searchW
    private val bodyH get() = sideH

    override fun init() {
        // Widgets are custom-drawn; no vanilla Button children.
    }

    override fun renderBackground(context: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        context.fill(0, 0, width, height, DriftTheme.BACKDROP)
    }

    override fun render(context: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        renderBackground(context, mouseX, mouseY, partialTick)

        DriftUi.drawBrand(context, font, brandX, brandY, brandW, brandH)
        DriftUi.drawSearchBar(context, font, searchX, searchY, searchW, searchH, searchQuery, searchFocused)
        DriftUi.fillPanel(context, sideX, sideY, sideW, sideH)
        DriftUi.fillPanel(context, bodyX, bodyY, bodyW, bodyH)

        drawCategories(context, mouseX, mouseY)

        if (category == ConfigCategory.INFO) {
            drawInfoPage(context, mouseX, mouseY)
        } else {
            drawModulesAndSettings(context, mouseX, mouseY)
        }

        super.render(context, mouseX, mouseY, partialTick)
    }

    private fun drawCategories(context: GuiGraphics, mouseX: Int, mouseY: Int) {
        var y = sideY + 8
        for (cat in ConfigCategory.entries) {
            val selected = category == cat
            val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), sideX + 8, y, sideW - 16, DriftTheme.ROW_H)
            DriftUi.drawCategoryRow(context, font, sideX + 8, y, sideW - 16, DriftTheme.ROW_H, cat.displayName, selected, hovered)
            y += DriftTheme.ROW_H + if (cat == ConfigCategory.INFO) 6 else 4
        }
    }

    private fun drawInfoPage(context: GuiGraphics, mouseX: Int, mouseY: Int) {
        val pad = DriftTheme.CONTENT_PAD
        var y = bodyY + pad - infoScroll

        // Link buttons row (Athen Info page pattern)
        val links = listOf(
            "Commands" to "help",
            "Visitor Offers" to "history",
            "Close" to "close",
        )
        val btnW = (bodyW - pad * 2 - 20) / 3
        var bx = bodyX + pad
        for ((label, _) in links) {
            val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), bx, y, btnW, 28)
            context.fill(bx, y, bx + btnW, y + 28, if (hovered) DriftTheme.HOVER_BG else DriftTheme.INPUT_BG)
            DriftUi.outline(context, bx, y, btnW, 28, DriftTheme.OUTLINE)
            val tw = font.width(label)
            context.drawString(font, label, bx + (btnW - tw) / 2, y + 10, DriftTheme.LAVENDER, false)
            bx += btnW + 10
        }
        y += 38

        DriftUi.drawInfoCard(
            context,
            font,
            bodyX + pad,
            y,
            bodyW - pad * 2,
            96,
            "Drift Configuration",
            listOf(
                "- Run /drift help to view all commands",
                "- Run /drift config to reopen this menu",
                "- Run /drift lowball start to begin the loop",
                "- Esc closes · settings save automatically",
            ),
        )
        y += 106

        DriftUi.drawInfoCard(
            context,
            font,
            bodyX + pad,
            y,
            bodyW - pad * 2,
            80,
            "Quick tips",
            listOf(
                "- Categories on the left mirror Athen's layout",
                "- Search filters modules in other tabs",
                "- Toggle switches flip features instantly",
            ),
        )
    }

    private fun drawModulesAndSettings(context: GuiGraphics, mouseX: Int, mouseY: Int) {
        val modules = ConfigModules.forCategory(category, searchQuery)
        if (activeModule == null || activeModule !in modules) {
            activeModule = modules.firstOrNull()
        }

        val listX = bodyX
        val listY = bodyY
        val listW = DriftTheme.MODULES_W
        val listH = bodyH

        // Module list
        context.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1)
        var y = listY + 6 - modulesScroll
        for (mod in modules) {
            val selected = activeModule?.id == mod.id
            val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), listX + 6, y, listW - 12, DriftTheme.ROW_H)
            val enabled = ConfigModules.featureEnabled(mod)
            DriftUi.drawModuleRow(context, font, listX + 6, y, listW - 12, DriftTheme.ROW_H, mod.name, selected, enabled, hovered)
            y += DriftTheme.ROW_H + 4
        }
        if (modules.isEmpty()) {
            context.drawString(font, "No modules match.", listX + 10, listY + 14, DriftTheme.OVERLAY0, false)
        }
        context.disableScissor()

        // Divider
        val divX = bodyX + DriftTheme.MODULES_W
        context.fill(divX, bodyY + 6, divX + 1, bodyY + bodyH - 6, DriftTheme.DIVIDER)

        // Settings pane
        val setX = divX + 1
        val setW = bodyW - DriftTheme.MODULES_W - 1
        context.enableScissor(setX + 1, bodyY + 1, bodyX + bodyW - 1, bodyY + bodyH - 1)

        val mod = activeModule
        if (mod == null) {
            context.drawString(font, "Select a module", setX + 12, bodyY + 14, DriftTheme.OVERLAY0, false)
        } else {
            var sy = bodyY + 10 - settingsScroll
            context.drawString(font, mod.name, setX + 12, sy, DriftTheme.TEXT, false)
            sy += 14
            context.drawString(font, mod.description.take(42), setX + 12, sy, DriftTheme.SUBTEXT0, false)
            sy += 20

            if (mod.featureToggleId != null) {
                val on = ConfigModules.featureEnabled(mod) == true
                val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), setX + 8, sy, setW - 16, DriftTheme.ROW_H)
                DriftUi.drawSettingRow(context, font, setX + 8, sy, setW - 16, "Enabled", if (on) "ON" else "OFF", hovered)
                DriftUi.drawSwitch(context, setX + setW - DriftTheme.SWITCH_W - 20, sy + 4, on)
                sy += DriftTheme.ROW_H + 6
            }

            for (setting in effectiveSettings(mod)) {
                when (setting) {
                    is ConfigModules.Setting.Toggle -> {
                        val on = setting.get()
                        val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), setX + 8, sy, setW - 16, DriftTheme.ROW_H)
                        DriftUi.drawSettingRow(context, font, setX + 8, sy, setW - 16, setting.label, if (on) "ON" else "OFF", hovered)
                        DriftUi.drawSwitch(context, setX + setW - DriftTheme.SWITCH_W - 20, sy + 4, on)
                    }
                    is ConfigModules.Setting.IntValue -> {
                        val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), setX + 8, sy, setW - 16, DriftTheme.ROW_H)
                        DriftUi.drawSettingRow(context, font, setX + 8, sy, setW - 16, setting.label, "${setting.get()}  ‹ ›", hovered)
                    }
                    is ConfigModules.Setting.LongValue -> {
                        val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), setX + 8, sy, setW - 16, DriftTheme.ROW_H)
                        DriftUi.drawSettingRow(context, font, setX + 8, sy, setW - 16, setting.label, "${setting.get()}  ‹ ›", hovered)
                    }
                    is ConfigModules.Setting.Choice -> {
                        val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), setX + 8, sy, setW - 16, DriftTheme.ROW_H)
                        DriftUi.drawSettingRow(context, font, setX + 8, sy, setW - 16, setting.label, "${setting.get()}  ‹ ›", hovered)
                    }
                    is ConfigModules.Setting.ReadOnly -> {
                        DriftUi.drawSettingRow(context, font, setX + 8, sy, setW - 16, setting.label, setting.get(), false)
                    }
                    is ConfigModules.Setting.Action -> {
                        val btnW = 56
                        val btnX = setX + setW - btnW - 16
                        val hovered = DriftUi.hit(mouseX.toDouble(), mouseY.toDouble(), btnX, sy, btnW, DriftTheme.ROW_H)
                        context.drawString(font, setting.label, setX + 8, sy + 7, DriftTheme.SUBTEXT1, false)
                        context.fill(btnX, sy + 2, btnX + btnW, sy + DriftTheme.ROW_H - 2, if (hovered) DriftTheme.HOVER_BG else DriftTheme.INPUT_BG)
                        DriftUi.outline(context, btnX, sy + 2, btnW, DriftTheme.ROW_H - 4, DriftTheme.OUTLINE)
                        val tw = font.width(setting.button)
                        context.drawString(font, setting.button, btnX + (btnW - tw) / 2, sy + 7, DriftTheme.LAVENDER, false)
                    }
                }
                sy += DriftTheme.ROW_H + 4
            }
        }
        context.disableScissor()
    }

    private fun effectiveSettings(mod: ConfigModules.Module): List<ConfigModules.Setting> =
        mod.settings.map { setting ->
            if (setting is ConfigModules.Setting.Action && setting.id == "open_history") {
                setting.copy(run = { openTradeHistory() })
            } else {
                setting
            }
        }

    private fun openTradeHistory() {
        Minecraft.getInstance().setScreen(TradeHistoryScreen(this))
    }

    override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubled)

        val mouseX = event.x()
        val mouseY = event.y()
        searchFocused = DriftUi.hit(mouseX, mouseY, searchX, searchY, searchW, searchH)

        // Categories
        var y = sideY + 8
        for (cat in ConfigCategory.entries) {
            if (DriftUi.hit(mouseX, mouseY, sideX + 8, y, sideW - 16, DriftTheme.ROW_H)) {
                category = cat
                activeModule = null
                modulesScroll = 0
                settingsScroll = 0
                infoScroll = 0
                return true
            }
            y += DriftTheme.ROW_H + if (cat == ConfigCategory.INFO) 6 else 4
        }

        if (category == ConfigCategory.INFO) {
            val pad = DriftTheme.CONTENT_PAD
            val linkY = bodyY + pad - infoScroll
            val links = listOf("help", "history", "close")
            val btnW = (bodyW - pad * 2 - 20) / 3
            var bx = bodyX + pad
            for (id in links) {
                if (DriftUi.hit(mouseX, mouseY, bx, linkY, btnW, 28)) {
                    when (id) {
                        "help" -> {
                            Minecraft.getInstance().player?.displayClientMessage(
                                Component.literal("§7Run §f/drift help §7in chat for the full command list."),
                                false,
                            )
                        }
                        "history" -> openTradeHistory()
                        "close" -> onClose()
                    }
                    return true
                }
                bx += btnW + 10
            }
            return super.mouseClicked(event, doubled)
        }

        // Module list clicks
        val modules = ConfigModules.forCategory(category, searchQuery)
        var my = bodyY + 6 - modulesScroll
        for (mod in modules) {
            val rowX = bodyX + 6
            val rowW = DriftTheme.MODULES_W - 12
            if (DriftUi.hit(mouseX, mouseY, rowX, my, rowW, DriftTheme.ROW_H)) {
                if (mod.featureToggleId != null &&
                    DriftUi.hit(mouseX, mouseY, rowX + rowW - DriftTheme.SWITCH_W - 8, my, DriftTheme.SWITCH_W + 8, DriftTheme.ROW_H)
                ) {
                    val on = ConfigModules.featureEnabled(mod) != true
                    ConfigModules.setFeatureEnabled(mod, on)
                } else {
                    activeModule = mod
                    settingsScroll = 0
                }
                return true
            }
            my += DriftTheme.ROW_H + 4
        }

        // Settings clicks
        val mod = activeModule ?: return super.mouseClicked(event, doubled)
        val setX = bodyX + DriftTheme.MODULES_W + 1
        val setW = bodyW - DriftTheme.MODULES_W - 1
        var sy = bodyY + 10 - settingsScroll + 14 + 20

        if (mod.featureToggleId != null) {
            if (DriftUi.hit(mouseX, mouseY, setX + 8, sy, setW - 16, DriftTheme.ROW_H)) {
                val on = ConfigModules.featureEnabled(mod) != true
                ConfigModules.setFeatureEnabled(mod, on)
                return true
            }
            sy += DriftTheme.ROW_H + 6
        }

        for (setting in effectiveSettings(mod)) {
            if (DriftUi.hit(mouseX, mouseY, setX + 8, sy, setW - 16, DriftTheme.ROW_H)) {
                when (setting) {
                    is ConfigModules.Setting.Toggle -> {
                        setting.set(!setting.get())
                    }
                    is ConfigModules.Setting.IntValue -> {
                        val mid = setX + setW / 2
                        val next = if (mouseX < mid) setting.get() - setting.step else setting.get() + setting.step
                        setting.set(next.coerceIn(setting.min, setting.max))
                    }
                    is ConfigModules.Setting.LongValue -> {
                        val mid = setX + setW / 2
                        val next = if (mouseX < mid) setting.get() - setting.step else setting.get() + setting.step
                        setting.set(next.coerceIn(setting.min, setting.max))
                    }
                    is ConfigModules.Setting.Choice -> {
                        val opts = setting.options
                        val idx = opts.indexOf(setting.get()).let { if (it < 0) 0 else it }
                        val mid = setX + setW / 2
                        val next = if (mouseX < mid) (idx - 1 + opts.size) % opts.size else (idx + 1) % opts.size
                        setting.set(opts[next])
                    }
                    is ConfigModules.Setting.Action -> setting.run()
                    is ConfigModules.Setting.ReadOnly -> Unit
                }
                return true
            }
            sy += DriftTheme.ROW_H + 4
        }

        return super.mouseClicked(event, doubled)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val delta = (-scrollY * 14).toInt()
        if (category == ConfigCategory.INFO && DriftUi.hit(mouseX, mouseY, bodyX, bodyY, bodyW, bodyH)) {
            infoScroll = (infoScroll + delta).coerceAtLeast(0)
            return true
        }
        if (DriftUi.hit(mouseX, mouseY, bodyX, bodyY, DriftTheme.MODULES_W, bodyH)) {
            modulesScroll = (modulesScroll + delta).coerceAtLeast(0)
            return true
        }
        if (DriftUi.hit(mouseX, mouseY, bodyX + DriftTheme.MODULES_W, bodyY, bodyW - DriftTheme.MODULES_W, bodyH)) {
            settingsScroll = (settingsScroll + delta).coerceAtLeast(0)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (searchFocused) {
            when (event.key()) {
                InputConstants.KEY_ESCAPE -> {
                    searchFocused = false
                    return true
                }
                InputConstants.KEY_BACKSPACE -> {
                    if (searchQuery.isNotEmpty()) {
                        searchQuery = searchQuery.dropLast(1)
                        activeModule = null
                    }
                    return true
                }
            }
        }
        return super.keyPressed(event)
    }

    override fun charTyped(event: CharacterEvent): Boolean {
        if (searchFocused) {
            val text = event.codepointAsString()
            if (text.isNotEmpty() && !text[0].isISOControl() && searchQuery.length < 40) {
                searchQuery += text
                activeModule = null
                return true
            }
        }
        return super.charTyped(event)
    }

    override fun isPauseScreen(): Boolean = false

    override fun onClose() {
        ConfigManager.save()
        searchFocused = false
        minecraft?.setScreen(parentScreen)
    }
}
