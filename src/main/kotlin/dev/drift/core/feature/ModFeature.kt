package dev.drift.core.feature

/**
 * Base contract for every optional feature. Core code never depends on concrete features —
 * only on this interface and [dev.drift.core.FeatureRegistry].
 */
interface ModFeature {
    /** Unique, stable id used in config and logging. */
    val id: String

    /** Human-readable name shown in menus and chat. */
    val displayName: String

    /** Short description shown in the config GUI. */
    val description: String get() = ""

    fun isEnabled(): Boolean

    /** Register event listeners, commands, etc. Called once when the feature is enabled. */
    fun onEnable() {}

    /** Tear down listeners. Called when disabled or on shutdown. Safe to call multiple times. */
    fun onDisable() {}
}
