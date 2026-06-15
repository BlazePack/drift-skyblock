package dev.drift.core.feature

/**
 * Features driven by game logic (ticks, chat, commands, pathfinding, etc.).
 */
abstract class GameplayFeature : ModFeature {
    /** Called every client tick when enabled and [dev.drift.hypixel.SkyBlockDetector.shouldRunFeatures] is true. */
    open fun onClientTick() {}
}
