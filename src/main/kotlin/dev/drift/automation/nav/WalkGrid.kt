package dev.drift.automation.nav

/** Collision box in block-local coordinates (0..1, up to 1.5 high for fences). */
data class BlockBox(
    val minX: Double, val minY: Double, val minZ: Double,
    val maxX: Double, val maxY: Double, val maxZ: Double,
)

/**
 * What the pathfinder needs to know about one block.
 * [hazard] = never touch it or stand on it (lava, fire, portals, launch pads).
 */
class BlockInfo(val boxes: List<BlockBox>, val hazard: Boolean = false, val water: Boolean = false) {
    companion object {
        val AIR = BlockInfo(emptyList())
        val FULL = BlockInfo(listOf(BlockBox(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)))
    }
}

/** Source of blocks: the Minecraft world in game, a drawn map in tests. */
fun interface WalkGrid {
    /** Null when the chunk is not loaded. */
    fun block(x: Int, y: Int, z: Int): BlockInfo?
}
