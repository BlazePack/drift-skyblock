package dev.drift.config.gui

import com.mojang.blaze3d.platform.InputConstants
import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import dev.drift.util.CoinFormat
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Drift's own settings screen: tabs on the left, setting rows on the right, search across all tabs.
 * Values are read from and written to ConfigManager.config on every change.
 */
class DriftSettingsScreen(private val parent: Screen?) : Screen(Component.literal("${ModConstants.MOD_NAME} Settings")) {

    private object C {
        const val BACKDROP = 0xC0030712.toInt()
        const val PANEL = 0xF50A1020.toInt()
        const val HEADER = 0xFF0D1528.toInt()
        const val SIDEBAR = 0xFF080D1A.toInt()
        const val ROW = 0xFF0F1729.toInt()
        const val ROW_HOVER = 0xFF15213A.toInt()
        const val FIELD = 0xFF070C18.toInt()
        const val BORDER = 0xFF1F2B44.toInt()
        const val TEXT = 0xFFE7EEF8.toInt()
        const val TEXT_DIM = 0xFF93A3BC.toInt()
        const val MUTED = 0xFF5A6A84.toInt()
        const val CYAN = 0xFF22D3EE.toInt()
        const val VIOLET = 0xFFA78BFA.toInt()
        const val GREEN = 0xFF34D399.toInt()
        const val AMBER = 0xFFFBBF24.toInt()
        const val RED = 0xFFF87171.toInt()
        const val KNOB = 0xFFF8FAFC.toInt()
    }

    private companion object {
        const val HEADER_H = 30
        const val FOOTER_H = 14
        const val SIDE_W = 118
        const val TAB_H = 18
        const val SECTION_H = 18
        const val ROW_H = 26
        const val RESET_W = 12
        var lastTab = 0
    }

    private class Row(val item: SettingItem, val offset: Int, val height: Int, val color: Int)

    private val tabs = DriftSettings.tabs
    private var tabIndex = lastTab.coerceIn(0, tabs.lastIndex)
    private var query = ""
    private var rows: List<Row> = emptyList()
    private var contentHeight = 0

    private var scroll = 0.0
    private var scrollTarget = 0.0

    private var searchBox: EditBox? = null
    private val fields = LinkedHashMap<Setting<*>, EditBox>()
    private val invalid = HashSet<Setting<*>>()
    private val toggleAnim = HashMap<ToggleSetting, Float>()
    private var dragging: Setting<*>? = null
    private var capturing: KeySetting? = null

    // Layout (recomputed in init)
    private var pw = 0
    private var ph = 0
    private var px = 0
    private var py = 0
    private val contentX get() = px + SIDE_W + 10
    private val contentW get() = pw - SIDE_W - 20
    private val listTop get() = py + HEADER_H + 30
    private val listBottom get() = py + ph - FOOTER_H - 4
    private val ctrlW get() = min(130, contentW * 42 / 100)
    private val ctrlX get() = contentX + contentW - 8 - RESET_W - ctrlW

    // ---------------------------------------------------------------- setup

    override fun init() {
        pw = min(width - 16, 640)
        ph = min(height - 12, 380)
        px = (width - pw) / 2
        py = (height - ph) / 2

        val box = EditBox(font, px + 22, py + HEADER_H + 11, SIDE_W - 36, 10, Component.literal("Search"))
        box.setBordered(false)
        box.setMaxLength(50)
        box.setTextColor(C.TEXT)
        box.value = query
        box.setResponder {
            if (it != query) {
                query = it
                scrollTarget = 0.0
                scroll = 0.0
                rebuildRows()
            }
        }
        searchBox = box
        addRenderableWidget(box)
        rebuildRows()
    }

    private fun rebuildRows() {
        fields.values.forEach { removeWidget(it) }
        fields.clear()
        invalid.clear()

        val out = ArrayList<Row>()
        var y = 0
        fun add(item: SettingItem, color: Int) {
            val h = if (item is SectionItem) SECTION_H else ROW_H
            out += Row(item, y, h, color)
            y += h
        }
        val q = query.trim()
        if (q.isEmpty()) {
            val tab = tabs[tabIndex]
            tab.items.forEach { add(it, tab.color) }
        } else {
            for (tab in tabs) {
                val hits = tab.items.filterIsInstance<Setting<*>>().filter { it.matches(q) || tab.title.contains(q, true) }
                if (hits.isEmpty()) continue
                add(SectionItem(tab.title), tab.color)
                hits.forEach { add(it, tab.color) }
            }
        }
        rows = out
        contentHeight = y

        for (row in rows) {
            val s = row.item as? Setting<*> ?: continue
            if (s is NumberSetting || s is TextSetting || s is ListSetting) {
                val box = EditBox(font, 0, 0, fieldWidth(s), 10, Component.literal(s.title))
                box.setBordered(false)
                box.setMaxLength(4000)
                box.setTextColor(C.TEXT)
                box.value = display(s)
                box.setResponder { onFieldEdit(s, it) }
                box.visible = false
                fields[s] = box
                addRenderableWidget(box)
            }
        }
    }

    private fun fieldWidth(s: Setting<*>): Int {
        val suffix = (s as? NumberSetting)?.suffix.orEmpty()
        return ctrlW - 10 - if (suffix.isEmpty()) 0 else font.width(suffix) + 3
    }

    // ---------------------------------------------------------------- values

    private fun display(s: Setting<*>): String = when (s) {
        is NumberSetting -> if (s.coins) compactCoins(s.get()) else s.get().toString()
        is TextSetting -> s.get()
        is ListSetting -> s.get().joinToString("; ")
        else -> ""
    }

    private fun onFieldEdit(s: Setting<*>, text: String) {
        when (s) {
            is NumberSetting -> {
                val parsed = CoinFormat.parse(text)?.roundToLong()
                if (parsed != null && parsed in s.min..s.max) {
                    invalid.remove(s)
                    if (parsed != s.get()) s.set(parsed)
                } else {
                    invalid.add(s)
                }
            }
            is TextSetting -> if (text != s.get()) s.set(text)
            is ListSetting -> {
                val list = text.split(';').map { it.trim() }.filter { it.isNotEmpty() }
                if (list != s.get()) s.set(list)
            }
            else -> {}
        }
    }

    private fun compactCoins(v: Long): String {
        fun fmt(x: Double, unit: String): String {
            val r = (x * 100).roundToLong() / 100.0
            val s = if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString().trimEnd('0').trimEnd('.')
            return s + unit
        }
        val a = abs(v)
        return when {
            a >= 1_000_000_000L -> fmt(v / 1_000_000_000.0, "b")
            a >= 1_000_000L -> fmt(v / 1_000_000.0, "m")
            a >= 1_000L -> fmt(v / 1_000.0, "k")
            else -> v.toString()
        }
    }

    private fun decimalText(s: DecimalSetting, v: Double): String {
        val places = when {
            s.step >= 1.0 -> 0
            s.step >= 0.1 -> 1
            else -> 2
        }
        return String.format("%.${places}f", v)
    }

    private fun keyName(code: Int): String = when {
        code <= 0 -> "None"
        code == InputConstants.KEY_SPACE -> "Space"
        code == InputConstants.KEY_LSHIFT -> "L-Shift"
        code == InputConstants.KEY_RSHIFT -> "R-Shift"
        code == InputConstants.KEY_LCONTROL -> "L-Ctrl"
        code == InputConstants.KEY_RCONTROL -> "R-Ctrl"
        code == InputConstants.KEY_LALT -> "L-Alt"
        code == InputConstants.KEY_RALT -> "R-Alt"
        code == InputConstants.KEY_TAB -> "Tab"
        code == InputConstants.KEY_RETURN -> "Enter"
        code == InputConstants.KEY_BACKSPACE -> "Backspace"
        code == InputConstants.KEY_DELETE -> "Delete"
        code == InputConstants.KEY_HOME -> "Home"
        code == InputConstants.KEY_END -> "End"
        code == InputConstants.KEY_INSERT -> "Insert"
        code == InputConstants.KEY_PAGEUP -> "Page Up"
        code == InputConstants.KEY_PAGEDOWN -> "Page Down"
        code == InputConstants.KEY_UP -> "Up"
        code == InputConstants.KEY_DOWN -> "Down"
        code == InputConstants.KEY_LEFT -> "Left"
        code == InputConstants.KEY_RIGHT -> "Right"
        else -> InputConstants.Type.KEYBOARD.getOrCreate(code).displayName.string
    }

    // ---------------------------------------------------------------- drawing helpers

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF
            val y = (b shr shift) and 0xFF
            return ((x + (y - x) * tt).roundToInt() and 0xFF) shl shift
        }
        return ch(24) or ch(16) or ch(8) or ch(0)
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (alpha shl 24) or (color and 0xFFFFFF)

    private fun round(c: GuiGraphicsExtractor, x1: Int, y1: Int, x2: Int, y2: Int, color: Int) {
        if (x2 - x1 < 3 || y2 - y1 < 3) {
            c.fill(x1, y1, x2, y2, color)
            return
        }
        c.fill(x1 + 1, y1, x2 - 1, y2, color)
        c.fill(x1, y1 + 1, x1 + 1, y2 - 1, color)
        c.fill(x2 - 1, y1 + 1, x2, y2 - 1, color)
    }

    private fun outline(c: GuiGraphicsExtractor, x1: Int, y1: Int, x2: Int, y2: Int, color: Int) {
        c.fill(x1 + 1, y1, x2 - 1, y1 + 1, color)
        c.fill(x1 + 1, y2 - 1, x2 - 1, y2, color)
        c.fill(x1, y1 + 1, x1 + 1, y2 - 1, color)
        c.fill(x2 - 1, y1 + 1, x2, y2 - 1, color)
    }

    private fun hGradient(c: GuiGraphicsExtractor, x1: Int, y1: Int, x2: Int, y2: Int, from: Int, to: Int) {
        val w = x2 - x1
        if (w <= 0) return
        var x = x1
        while (x < x2) {
            val nx = min(x + 2, x2)
            c.fill(x, y1, nx, y2, lerpColor(from, to, (x - x1).toFloat() / w))
            x = nx
        }
    }

    private fun text(c: GuiGraphicsExtractor, s: String, x: Int, y: Int, color: Int) = c.text(font, s, x, y, color, false)

    private fun truncate(s: String, maxW: Int): String {
        if (maxW <= 0) return ""
        if (font.width(s) <= maxW) return s
        var t = s
        while (t.isNotEmpty() && font.width("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }

    private fun wrap(s: String, maxW: Int): List<String> {
        val lines = ArrayList<String>()
        for (para in s.split('\n')) {
            var line = ""
            for (word in para.split(' ')) {
                val next = if (line.isEmpty()) word else "$line $word"
                if (font.width(next) > maxW && line.isNotEmpty()) {
                    lines += line
                    line = word
                } else {
                    line = next
                }
            }
            lines += line
        }
        return lines
    }

    private fun chip(c: GuiGraphicsExtractor, label: String, x: Int, y: Int, color: Int): Int {
        val w = font.width(label) + 8
        round(c, x, y, x + w, y + 11, withAlpha(color, 0x33))
        text(c, label, x + 4, y + 2, color)
        return w
    }

    // ---------------------------------------------------------------- render

    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        context.fill(0, 0, width, height, C.BACKDROP)
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) {
        scroll += (scrollTarget - scroll) * 0.35
        if (abs(scrollTarget - scroll) < 0.5) scroll = scrollTarget

        drawPanel(context)
        drawHeader(context)
        drawSidebar(context, mouseX, mouseY)
        drawContentHeader(context)
        val hovered = drawRows(context, mouseX, mouseY)
        drawFooter(context)
        placeFields()

        super.extractRenderState(context, mouseX, mouseY, partialTick)

        drawSearchPlaceholder(context)
        if (hovered != null && dragging == null) drawTooltip(context, hovered, mouseX, mouseY)
    }

    private fun drawPanel(c: GuiGraphicsExtractor) {
        round(c, px - 1, py - 1, px + pw + 1, py + ph + 1, withAlpha(C.CYAN, 0x30))
        round(c, px, py, px + pw, py + ph, C.PANEL)
    }

    private fun drawHeader(c: GuiGraphicsExtractor) {
        c.fill(px + 1, py + 1, px + pw - 1, py + HEADER_H, C.HEADER)
        hGradient(c, px + 1, py + HEADER_H - 1, px + pw - 1, py + HEADER_H + 1, C.CYAN, C.VIOLET)

        // Logo: wave mark + gradient wordmark
        var x = px + 10
        val y = py + 11
        text(c, "≋", x, y, C.CYAN)
        x += font.width("≋") + 5
        val word = "DRIFT"
        word.forEachIndexed { i, ch ->
            val s = "§l$ch"
            text(c, s, x, y, lerpColor(C.CYAN, C.VIOLET, i / (word.length - 1f)))
            x += font.width(s) + 1
        }
        x += 6
        text(c, "Settings", x, y, C.TEXT_DIM)
        x += font.width("Settings") + 6
        chip(c, "v${ModConstants.VERSION}", x, y - 2, C.MUTED)

        // Live status pills on the right
        val island = ConfigManager.config.islandLowball
        val live = island.isLiveTradeMode()
        val auto = island.autoAcceptTrade
        var rx = px + pw - 10
        val autoLabel = if (auto) "AUTO-ACCEPT ON" else "AUTO-ACCEPT OFF"
        rx -= font.width(autoLabel) + 8
        chip(c, autoLabel, rx, y - 2, if (auto) C.GREEN else C.MUTED)
        val modeLabel = if (live) "● LIVE" else "● TEST"
        rx -= font.width(modeLabel) + 8 + 4
        chip(c, modeLabel, rx, y - 2, if (live) C.RED else C.AMBER)
    }

    private fun drawSidebar(c: GuiGraphicsExtractor, mx: Int, my: Int) {
        val top = py + HEADER_H + 1
        c.fill(px + 1, top, px + SIDE_W, py + ph - 1, C.SIDEBAR)
        c.fill(px + SIDE_W, top, px + SIDE_W + 1, py + ph - 1, C.BORDER)

        // Search field
        val sx1 = px + 8
        val sy1 = py + HEADER_H + 7
        val focused = searchBox?.isFocused == true
        round(c, sx1, sy1, px + SIDE_W - 8, sy1 + 16, C.FIELD)
        outline(c, sx1, sy1, px + SIDE_W - 8, sy1 + 16, if (focused) C.CYAN else C.BORDER)
        text(c, "⌕", sx1 + 4, sy1 + 4, if (focused) C.CYAN else C.MUTED)

        val searching = query.isNotBlank()
        tabs.forEachIndexed { i, tab ->
            val ty = tabY(i)
            val selected = i == tabIndex && !searching
            val hover = mx in (px + 4) until (px + SIDE_W - 4) && my in ty until ty + TAB_H
            if (selected) {
                round(c, px + 4, ty, px + SIDE_W - 4, ty + TAB_H, withAlpha(tab.color, 0x2A))
                c.fill(px + 4, ty + 3, px + 6, ty + TAB_H - 3, tab.color)
            } else if (hover) {
                round(c, px + 4, ty, px + SIDE_W - 4, ty + TAB_H, C.ROW_HOVER)
            }
            text(c, tab.icon, px + 12, ty + 5, if (selected || hover) tab.color else withAlpha(tab.color, 0xA0))
            text(c, truncate(tab.title, SIDE_W - 36), px + 26, ty + 5, if (selected) C.TEXT else C.TEXT_DIM)
        }
    }

    private fun tabY(i: Int) = py + HEADER_H + 30 + i * TAB_H

    private fun drawContentHeader(c: GuiGraphicsExtractor) {
        val x = contentX
        val y = py + HEADER_H + 7
        if (query.isNotBlank()) {
            val count = rows.count { it.item is Setting<*> }
            text(c, "§lSearch", x, y, C.TEXT)
            text(c, truncate("$count result${if (count == 1) "" else "s"} for \"${query.trim()}\"", contentW), x, y + 11, C.TEXT_DIM)
        } else {
            val tab = tabs[tabIndex]
            text(c, tab.icon, x, y, tab.color)
            text(c, "§l${tab.title}", x + 12, y, C.TEXT)
            text(c, truncate(tab.description, contentW), x, y + 11, C.TEXT_DIM)
        }
        c.fill(contentX, listTop - 4, contentX + contentW, listTop - 3, C.BORDER)
    }

    /** Draws the list; returns the setting under the mouse text (for the tooltip). */
    private fun drawRows(c: GuiGraphicsExtractor, mx: Int, my: Int): Setting<*>? {
        val maxScroll = max(0, contentHeight - (listBottom - listTop))
        scrollTarget = scrollTarget.coerceIn(0.0, maxScroll.toDouble())
        var hovered: Setting<*>? = null

        c.enableScissor(contentX - 2, listTop, contentX + contentW + 6, listBottom)
        if (rows.isEmpty()) {
            text(c, "Nothing matches \"${query.trim()}\"", contentX + 8, listTop + 8, C.MUTED)
        }
        for (row in rows) {
            val y = listTop + row.offset - scroll.roundToInt()
            if (y + row.height < listTop || y > listBottom) continue
            when (val item = row.item) {
                is SectionItem -> {
                    val label = "§l" + item.title.uppercase()
                    text(c, label, contentX + 2, y + 7, row.color)
                    val lx = contentX + 8 + font.width(label)
                    c.fill(lx, y + 11, contentX + contentW, y + 12, C.BORDER)
                }
                is Setting<*> -> {
                    val inList = my in listTop until listBottom
                    val rowHover = inList && mx in contentX until contentX + contentW && my in y until y + row.height
                    round(c, contentX, y + 1, contentX + contentW, y + row.height - 1, if (rowHover) C.ROW_HOVER else C.ROW)
                    if (rowHover) c.fill(contentX, y + 5, contentX + 1, y + row.height - 5, row.color)
                    drawSettingText(c, item, y)
                    drawControl(c, item, y, row.color, mx, my, inList)
                    val textRight = ctrlX - 8
                    if (rowHover && mx < textRight) hovered = item
                }
            }
        }
        c.disableScissor()

        // Scrollbar
        if (maxScroll > 0) {
            val trackH = listBottom - listTop
            val thumbH = max(16, trackH * trackH / contentHeight)
            val thumbY = listTop + ((trackH - thumbH) * (scroll / maxScroll)).roundToInt()
            val sx = contentX + contentW + 3
            c.fill(sx, listTop, sx + 2, listBottom, withAlpha(C.BORDER, 0x80))
            c.fill(sx, thumbY, sx + 2, thumbY + thumbH, C.CYAN)
        }
        return hovered
    }

    private fun drawSettingText(c: GuiGraphicsExtractor, s: Setting<*>, y: Int) {
        val x = contentX + 8
        val maxW = ctrlX - 8 - x
        val dim = s.status != SettingStatus.ACTIVE
        val chipLabel = when (s.status) {
            SettingStatus.PLANNED -> "SOON"
            SettingStatus.UNUSED -> "UNUSED"
            SettingStatus.ACTIVE -> null
        }
        val chipW = chipLabel?.let { font.width(it) + 12 } ?: 0
        val title = truncate(s.title, maxW - chipW)
        text(c, title, x, y + 4, if (dim) C.TEXT_DIM else C.TEXT)
        if (chipLabel != null) {
            chip(c, chipLabel, x + font.width(title) + 4, y + 2, if (s.status == SettingStatus.PLANNED) C.VIOLET else C.MUTED)
        }
        text(c, truncate(s.description, maxW), x, y + 15, C.MUTED)
    }

    private fun drawControl(c: GuiGraphicsExtractor, s: Setting<*>, y: Int, accent: Int, mx: Int, my: Int, inList: Boolean) {
        val cy = y + ROW_H / 2
        val x1 = ctrlX
        val x2 = ctrlX + ctrlW
        val hoverCtrl = inList && mx in x1 until x2 && my in (cy - 7) until (cy + 7)

        when (s) {
            is ToggleSetting -> {
                val on = s.get()
                val cur = toggleAnim.getOrPut(s) { if (on) 1f else 0f }
                val next = cur + ((if (on) 1f else 0f) - cur) * 0.3f
                toggleAnim[s] = next
                val sx1 = x2 - 24
                round(c, sx1, cy - 6, x2, cy + 6, lerpColor(C.BORDER, accent, next))
                val kx = sx1 + 2 + ((24 - 12) * next).roundToInt()
                round(c, kx, cy - 4, kx + 8, cy + 4, if (hoverCtrl) C.KNOB else lerpColor(C.TEXT_DIM, C.KNOB, next))
                val label = if (on) "ON" else "OFF"
                text(c, label, sx1 - 4 - font.width(label), cy - 4, if (on) accent else C.MUTED)
            }
            is SliderSetting, is DecimalSetting -> {
                val (t, label) = when (s) {
                    is SliderSetting -> {
                        val v = s.get()
                        (v - s.min).toFloat() / max(1, s.max - s.min) to "$v${s.suffix}"
                    }
                    is DecimalSetting -> {
                        val v = s.get()
                        ((v - s.min) / (s.max - s.min)).toFloat() to decimalText(s, v)
                    }
                    else -> 0f to ""
                }
                val (tx1, tx2) = sliderTrack()
                val kx = tx1 + ((tx2 - tx1) * t.coerceIn(0f, 1f)).roundToInt()
                c.fill(tx1, cy - 1, tx2, cy + 1, C.BORDER)
                hGradient(c, tx1, cy - 1, kx, cy + 1, withAlpha(accent, 0x90), accent)
                val active = dragging == s || (inList && mx in tx1 - 3 until tx2 + 3 && my in (cy - 7) until (cy + 7))
                round(c, kx - 2, cy - 5, kx + 3, cy + 5, if (active) accent else C.KNOB)
                text(c, label, x2 - font.width(label), cy - 4, if (active) accent else C.TEXT)
            }
            is NumberSetting, is TextSetting, is ListSetting -> {
                val focused = fields[s]?.isFocused == true
                val border = when {
                    s in invalid -> C.RED
                    focused -> accent
                    hoverCtrl -> withAlpha(accent, 0x90)
                    else -> C.BORDER
                }
                round(c, x1, cy - 7, x2, cy + 7, C.FIELD)
                outline(c, x1, cy - 7, x2, cy + 7, border)
                if (s is NumberSetting && s.suffix.isNotEmpty()) {
                    text(c, s.suffix, x2 - 5 - font.width(s.suffix), cy - 4, C.MUTED)
                }
            }
            is ChoiceSetting -> {
                val n = s.options.size
                val segW = ctrlW / n
                round(c, x1, cy - 7, x1 + segW * n, cy + 7, C.FIELD)
                s.options.forEachIndexed { i, opt ->
                    val sx = x1 + i * segW
                    val selected = s.get() == opt
                    val color = when (opt) {
                        "LIVE" -> C.RED
                        "TEST" -> C.AMBER
                        else -> accent
                    }
                    val hover = inList && mx in sx until sx + segW && my in (cy - 7) until (cy + 7)
                    if (selected) {
                        round(c, sx + 1, cy - 6, sx + segW - 1, cy + 6, withAlpha(color, 0x40))
                        outline(c, sx + 1, cy - 6, sx + segW - 1, cy + 6, color)
                    } else if (hover) {
                        round(c, sx + 1, cy - 6, sx + segW - 1, cy + 6, C.ROW_HOVER)
                    }
                    val w = font.width(opt)
                    text(c, opt, sx + (segW - w) / 2, cy - 4, if (selected) color else C.TEXT_DIM)
                }
            }
            is KeySetting -> {
                val listening = capturing == s
                round(c, x1, cy - 7, x2, cy + 7, C.FIELD)
                outline(c, x1, cy - 7, x2, cy + 7, if (listening) accent else if (hoverCtrl) withAlpha(accent, 0x90) else C.BORDER)
                val label = if (listening) "> press a key <" else keyName(s.get())
                val pulse = if (listening) lerpColor(accent, C.KNOB, ((System.currentTimeMillis() / 400) % 2).toFloat()) else C.TEXT
                text(c, label, x1 + (ctrlW - font.width(label)) / 2, cy - 4, pulse)
            }
        }

        if (!s.isDefault()) {
            val rx = contentX + contentW - 8 - 7
            val hover = inList && mx in rx - 2 until rx + 9 && my in (cy - 6) until (cy + 6)
            text(c, "↺", rx, cy - 4, if (hover) accent else C.MUTED)
        }
    }

    private fun sliderTrack(): Pair<Int, Int> = (ctrlX + 4) to (ctrlX + ctrlW - 34)

    private fun placeFields() {
        for (row in rows) {
            val s = row.item as? Setting<*> ?: continue
            val box = fields[s] ?: continue
            val y = listTop + row.offset - scroll.roundToInt()
            val cy = y + ROW_H / 2
            box.x = ctrlX + 5
            box.y = cy - 4
            box.visible = y >= listTop && y + ROW_H <= listBottom
            if (!box.isFocused && s !in invalid) {
                val want = display(s)
                if (box.value != want) box.value = want
            }
        }
    }

    private fun drawSearchPlaceholder(c: GuiGraphicsExtractor) {
        val box = searchBox ?: return
        if (box.value.isEmpty() && !box.isFocused) {
            text(c, "Search settings…", px + 22, py + HEADER_H + 11, C.MUTED)
        }
    }

    private fun drawFooter(c: GuiGraphicsExtractor) {
        val y = py + ph - FOOTER_H + 2
        text(c, "✔ Saves automatically", contentX, y, withAlpha(C.GREEN, 0xC0))
        val right = "Esc to close"
        text(c, right, contentX + contentW - font.width(right), y, C.MUTED)
    }

    private fun drawTooltip(c: GuiGraphicsExtractor, s: Setting<*>, mx: Int, my: Int) {
        val extra = when (s.status) {
            SettingStatus.PLANNED -> "Coming soon: saved now, used by an upcoming feature."
            SettingStatus.UNUSED -> "No longer used: kept for old configs."
            SettingStatus.ACTIVE -> null
        }
        val maxW = 190
        val lines = ArrayList<Pair<String, Int>>()
        lines += s.title to C.TEXT
        wrap(s.description, maxW).forEach { lines += it to C.TEXT_DIM }
        if (s !is ToggleSetting && s !is ChoiceSetting && s !is KeySetting) {
            val def = when (s) {
                is NumberSetting -> if (s.coins) compactCoins(s.default) else "${s.default}${s.suffix}"
                is SliderSetting -> "${s.default}${s.suffix}"
                is DecimalSetting -> decimalText(s, s.default)
                is ListSetting -> s.default.joinToString("; ").ifEmpty { "(empty)" }
                is TextSetting -> s.default.ifEmpty { "(empty)" }
                else -> ""
            }
            wrap("Default: $def", maxW).forEach { lines += it to C.MUTED }
        }
        extra?.let { wrap(it, maxW).forEach { l -> lines += l to C.VIOLET } }

        val w = lines.maxOf { font.width(it.first) } + 12
        val h = lines.size * 10 + 8
        var tx = mx + 10
        var ty = my + 10
        if (tx + w > width - 4) tx = mx - w - 6
        if (ty + h > height - 4) ty = height - 4 - h
        round(c, tx, ty, tx + w, ty + h, 0xF4060A14.toInt())
        outline(c, tx, ty, tx + w, ty + h, withAlpha(C.CYAN, 0x70))
        lines.forEachIndexed { i, (line, color) -> text(c, line, tx + 6, ty + 5 + i * 10, color) }
    }

    // ---------------------------------------------------------------- input

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val mx = event.x()
        val my = event.y()
        if (capturing != null) {
            capturing = null
            return true
        }
        if (super.mouseClicked(event, doubleClick)) return true
        focused = null
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false

        // Sidebar tabs
        if (mx >= px && mx < px + SIDE_W) {
            tabs.indices.forEach { i ->
                val ty = tabY(i)
                if (my >= ty && my < ty + TAB_H) {
                    selectTab(i)
                    return true
                }
            }
            return false
        }

        if (my < listTop || my >= listBottom) return false
        for (row in rows) {
            val s = row.item as? Setting<*> ?: continue
            val y = listTop + row.offset - scroll.roundToInt()
            if (my < y || my >= y + row.height) continue
            val cy = y + ROW_H / 2

            val rx = contentX + contentW - 8 - 7
            if (!s.isDefault() && mx >= rx - 2 && mx < rx + 9) {
                s.reset()
                invalid.remove(s)
                fields[s]?.value = display(s)
                return true
            }
            val inCtrlY = my >= cy - 7 && my < cy + 7
            when (s) {
                is ToggleSetting -> {
                    // Whole row toggles.
                    s.set(!s.get())
                    return true
                }
                is SliderSetting, is DecimalSetting -> if (inCtrlY && mx >= ctrlX && mx < ctrlX + ctrlW) {
                    dragging = s
                    dragTo(mx)
                    return true
                }
                is ChoiceSetting -> if (inCtrlY && mx >= ctrlX && mx < ctrlX + ctrlW) {
                    val segW = ctrlW / s.options.size
                    val i = ((mx - ctrlX) / segW).toInt().coerceIn(0, s.options.lastIndex)
                    s.set(s.options[i])
                    return true
                }
                is KeySetting -> if (inCtrlY && mx >= ctrlX && mx < ctrlX + ctrlW) {
                    capturing = s
                    return true
                }
                else -> {}
            }
            return false
        }
        return false
    }

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        if (dragging != null) {
            dragTo(event.x())
            return true
        }
        return super.mouseDragged(event, dragX, dragY)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (dragging != null) {
            dragging = null
            return true
        }
        return super.mouseReleased(event)
    }

    private fun dragTo(mx: Double) {
        val (tx1, tx2) = sliderTrack()
        val t = ((mx - tx1) / (tx2 - tx1)).coerceIn(0.0, 1.0)
        when (val s = dragging) {
            is SliderSetting -> {
                val v = (s.min + t * (s.max - s.min)).roundToInt()
                if (v != s.get()) s.set(v)
            }
            is DecimalSetting -> {
                val steps = ((t * (s.max - s.min)) / s.step).roundToLong()
                val v = ((s.min + steps * s.step) * 10_000).roundToLong() / 10_000.0
                if (v != s.get()) s.set(v.coerceIn(s.min, s.max))
            }
            else -> {}
        }
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (mouseX >= contentX && mouseX < contentX + contentW + 6) {
            val maxScroll = max(0, contentHeight - (listBottom - listTop)).toDouble()
            scrollTarget = (scrollTarget - scrollY * 22).coerceIn(0.0, maxScroll)
            return true
        }
        if (mouseX >= px && mouseX < px + SIDE_W && query.isBlank()) {
            val next = (tabIndex - scrollY.toInt().coerceIn(-1, 1)).coerceIn(0, tabs.lastIndex)
            if (next != tabIndex) selectTab(next)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
        capturing?.let { s ->
            if (key != InputConstants.KEY_ESCAPE) s.set(key)
            capturing = null
            return true
        }
        if (key == InputConstants.KEY_ESCAPE && searchBox?.isFocused == true && query.isNotEmpty()) {
            searchBox?.value = ""
            return true
        }
        return super.keyPressed(event)
    }

    private fun selectTab(i: Int) {
        tabIndex = i
        lastTab = i
        if (query.isNotEmpty()) {
            query = ""
            searchBox?.value = ""
        }
        scroll = 0.0
        scrollTarget = 0.0
        rebuildRows()
    }

    override fun onClose() {
        lastTab = tabIndex
        minecraft?.gui?.setScreen(parent)
    }
}
