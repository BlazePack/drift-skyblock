package dev.drift.config.gui

import dev.drift.config.ConfigManager
import kotlin.reflect.KMutableProperty1

/** Whether a setting does something today. */
enum class SettingStatus { ACTIVE, PLANNED, UNUSED }

sealed class SettingItem

/** Small heading inside a tab. */
class SectionItem(val title: String) : SettingItem()

/**
 * One row in the settings screen. Reads and writes [ConfigManager.config] directly,
 * so chat commands, the automation and the screen always agree. Every change is saved at once.
 */
sealed class Setting<T>(
    val title: String,
    val description: String,
    val status: SettingStatus,
    val default: T,
    private val getter: () -> T,
    private val setter: (T) -> Unit,
) : SettingItem() {
    fun get(): T = getter()

    fun set(value: T) {
        setter(value)
        ConfigManager.save()
    }

    open fun isDefault(): Boolean = get() == default

    fun reset() = set(default)

    fun matches(query: String): Boolean =
        title.contains(query, ignoreCase = true) || description.contains(query, ignoreCase = true)
}

class ToggleSetting(title: String, desc: String, status: SettingStatus, default: Boolean, get: () -> Boolean, set: (Boolean) -> Unit) :
    Setting<Boolean>(title, desc, status, default, get, set)

class SliderSetting(
    title: String, desc: String, status: SettingStatus, default: Int, get: () -> Int, set: (Int) -> Unit,
    val min: Int, val max: Int, val suffix: String,
) : Setting<Int>(title, desc, status, default, get, set)

class DecimalSetting(
    title: String, desc: String, status: SettingStatus, default: Double, get: () -> Double, set: (Double) -> Unit,
    val min: Double, val max: Double, val step: Double,
) : Setting<Double>(title, desc, status, default, get, set)

/** Whole number typed into a box. [coins] = accepts 5m / 1.2b and shows coin format. */
class NumberSetting(
    title: String, desc: String, status: SettingStatus, default: Long, get: () -> Long, set: (Long) -> Unit,
    val min: Long, val max: Long, val coins: Boolean, val suffix: String,
) : Setting<Long>(title, desc, status, default, get, set)

class TextSetting(title: String, desc: String, status: SettingStatus, default: String, get: () -> String, set: (String) -> Unit) :
    Setting<String>(title, desc, status, default, get, set)

/** List edited as one line, items separated by `;`. */
class ListSetting(title: String, desc: String, status: SettingStatus, default: List<String>, get: () -> List<String>, set: (List<String>) -> Unit) :
    Setting<List<String>>(title, desc, status, default, get, set) {
    override fun isDefault(): Boolean = get().toList() == default.toList()
}

class ChoiceSetting(
    title: String, desc: String, status: SettingStatus, default: String, get: () -> String, set: (String) -> Unit,
    val options: List<String>,
) : Setting<String>(title, desc, status, default, get, set)

/** Minecraft `InputConstants.KEY_*` code. */
class KeySetting(title: String, desc: String, status: SettingStatus, default: Int, get: () -> Int, set: (Int) -> Unit) :
    Setting<Int>(title, desc, status, default, get, set)

/** Where a group of settings lives in [ConfigManager.config], plus a fresh copy for defaults. */
class Owner<S>(val current: () -> S, val defaults: S)

/** One tab in the sidebar. */
class SettingsTab(
    val title: String,
    val icon: String,
    val color: Int,
    val description: String,
) {
    val items = mutableListOf<SettingItem>()

    fun section(title: String) {
        items += SectionItem(title)
    }

    fun <S> toggle(o: Owner<S>, p: KMutableProperty1<S, Boolean>, title: String, desc: String, status: SettingStatus = SettingStatus.ACTIVE) {
        items += ToggleSetting(title, desc, status, p.get(o.defaults), { p.get(o.current()) }, { p.set(o.current(), it) })
    }

    fun toggle(title: String, desc: String, default: Boolean, get: () -> Boolean, set: (Boolean) -> Unit) {
        items += ToggleSetting(title, desc, SettingStatus.ACTIVE, default, get, set)
    }

    fun <S> slider(
        o: Owner<S>, p: KMutableProperty1<S, Int>, min: Int, max: Int, title: String, desc: String,
        suffix: String = "", status: SettingStatus = SettingStatus.ACTIVE,
    ) {
        items += SliderSetting(title, desc, status, p.get(o.defaults), { p.get(o.current()) }, { p.set(o.current(), it) }, min, max, suffix)
    }

    fun slider(title: String, desc: String, default: Int, min: Int, max: Int, suffix: String, get: () -> Int, set: (Int) -> Unit) {
        items += SliderSetting(title, desc, SettingStatus.ACTIVE, default, get, set, min, max, suffix)
    }

    fun <S> decimal(
        o: Owner<S>, p: KMutableProperty1<S, Double>, min: Double, max: Double, step: Double, title: String, desc: String,
        status: SettingStatus = SettingStatus.ACTIVE,
    ) {
        items += DecimalSetting(title, desc, status, p.get(o.defaults), { p.get(o.current()) }, { p.set(o.current(), it) }, min, max, step)
    }

    fun <S> number(
        o: Owner<S>, p: KMutableProperty1<S, Long>, min: Long, max: Long, title: String, desc: String,
        coins: Boolean = false, suffix: String = "", status: SettingStatus = SettingStatus.ACTIVE,
    ) {
        items += NumberSetting(title, desc, status, p.get(o.defaults), { p.get(o.current()) }, { p.set(o.current(), it) }, min, max, coins, suffix)
    }

    fun <S> intNumber(
        o: Owner<S>, p: KMutableProperty1<S, Int>, min: Int, max: Int, title: String, desc: String,
        suffix: String = "", status: SettingStatus = SettingStatus.ACTIVE,
    ) {
        items += NumberSetting(
            title, desc, status, p.get(o.defaults).toLong(),
            { p.get(o.current()).toLong() }, { p.set(o.current(), it.toInt()) },
            min.toLong(), max.toLong(), false, suffix,
        )
    }

    fun <S> text(o: Owner<S>, p: KMutableProperty1<S, String>, title: String, desc: String, status: SettingStatus = SettingStatus.ACTIVE) {
        items += TextSetting(title, desc, status, p.get(o.defaults), { p.get(o.current()) }, { p.set(o.current(), it) })
    }

    fun <S> list(o: Owner<S>, p: KMutableProperty1<S, MutableList<String>>, title: String, desc: String, status: SettingStatus = SettingStatus.ACTIVE) {
        items += ListSetting(
            title, desc, status, p.get(o.defaults).toList(),
            { p.get(o.current()).toList() },
            { p.set(o.current(), it.toMutableList()) },
        )
    }

    fun choice(title: String, desc: String, default: String, options: List<String>, get: () -> String, set: (String) -> Unit) {
        items += ChoiceSetting(title, desc, SettingStatus.ACTIVE, default, get, set, options)
    }

    fun <S> key(o: Owner<S>, p: KMutableProperty1<S, Int>, title: String, desc: String, status: SettingStatus = SettingStatus.ACTIVE) {
        items += KeySetting(title, desc, status, p.get(o.defaults), { p.get(o.current()) }, { p.set(o.current(), it) })
    }
}
