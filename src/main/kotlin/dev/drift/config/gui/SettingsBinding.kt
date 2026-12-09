package dev.drift.config.gui

import com.teamresourceful.resourcefulconfigkt.api.ConfigDelegateProvider
import com.teamresourceful.resourcefulconfigkt.api.RConfigKtEntry
import com.teamresourceful.resourcefulconfigkt.api.builders.EntriesBuilder
import com.teamresourceful.resourcefulconfigkt.api.builders.TypeBuilder
import com.teamresourceful.resourcefulconfig.api.types.options.TranslatableValue
import dev.drift.config.ConfigManager
import kotlin.reflect.KProperty

/**
 * Links settings-screen entries to [ConfigManager.config], which stays the single source of truth
 * (chat commands and the automation read and write it directly).
 *
 * - Screen edit → value is written into [ConfigManager.config] and saved.
 * - [pullAll] copies the current [ConfigManager.config] values into the screen entries
 *   (run after loading and every time the screen opens, so command changes show up).
 */
object SettingsBinding {
    private val pulls = mutableListOf<() -> Unit>()

    /** True while values are copied into the screen, so those copies are not written back. */
    private var syncing = false

    fun <T> bind(
        entry: ConfigDelegateProvider<RConfigKtEntry<T>>,
        get: () -> T,
        set: (T) -> Unit,
    ): ConfigDelegateProvider<RConfigKtEntry<T>> = object : ConfigDelegateProvider<RConfigKtEntry<T>> {
        override operator fun provideDelegate(entries: EntriesBuilder, prop: KProperty<*>): RConfigKtEntry<T> {
            val delegate = entry.provideDelegate(entries, prop)
            delegate.onChange = { _, new ->
                if (!syncing) {
                    set(new)
                    ConfigManager.save()
                }
            }
            pulls += { delegate.set(get()) }
            return delegate
        }
    }

    /** Runs [block] (e.g. loading the screen library's own file) without writing anything back. */
    fun <R> quietly(block: () -> R): R {
        val was = syncing
        syncing = true
        try {
            return block()
        } finally {
            syncing = was
        }
    }

    fun pullAll() = quietly { pulls.forEach { runCatching(it) } }
}

fun literal(text: String): TranslatableValue = TranslatableValue(text, "")

/** Sets the label and hover text shown in the settings screen. */
fun TypeBuilder.label(name: String, description: String = "") {
    this.name = literal(name)
    this.description = literal(description)
}

/** Label for a setting that is saved now but not used by the mod yet. */
fun TypeBuilder.planned(name: String, description: String) {
    label("$name (planned)", "$description\n\nNot used yet: saved now for an upcoming feature.")
}

/** Label for an old setting that is kept in the file but no longer read. */
fun TypeBuilder.notUsed(name: String, description: String) {
    label("$name (not used)", "$description\n\nKept for old configs; changing it does nothing.")
}
