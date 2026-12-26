package dev.drift.automation.nav

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/** A place the player can stand: the centre of a block column, with feet at [height]. */
class Spot(val x: Int, val y: Int, val z: Int, val height: Double, val water: Boolean) {
    val centerX get() = x + 0.5
    val centerZ get() = z + 0.5
    val key get() = cellKey(x, y, z)
}

internal fun cellKey(x: Int, y: Int, z: Int): Long =
    ((x.toLong() and 0x3FFFFFF) shl 38) or ((z.toLong() and 0x3FFFFFF) shl 12) or (y.toLong() and 0xFFF)

/**
 * Answers "can a player stand here" and "can a player get from here to there" using real collision
 * boxes, so slabs, stairs, carpets, fences and walls all count as what they are.
 */
class WalkSpace(private val grid: WalkGrid) {
    private val blocks = HashMap<Long, BlockInfo?>()
    private val spots = HashMap<Long, Spot?>()

    private fun block(x: Int, y: Int, z: Int): BlockInfo? {
        val key = cellKey(x, y, z)
        if (!blocks.containsKey(key)) blocks[key] = grid.block(x, y, z)
        return blocks[key]
    }

    fun spot(x: Int, y: Int, z: Int): Spot? {
        val key = cellKey(x, y, z)
        if (!spots.containsKey(key)) spots[key] = findSpot(x, y, z)
        return spots[key]
    }

    private fun findSpot(x: Int, y: Int, z: Int): Spot? {
        val feet = block(x, y, z) ?: return null
        val head = block(x, y + 1, z) ?: return null
        val below = block(x, y - 1, z) ?: return null
        if (head.water) return null

        val height = support(x + 0.5, z + 0.5, y + 1 - EPS, depth = 1) ?: return null
        if (height < y - EPS) return null
        // Standing directly on the block below, so what that block is matters too.
        if (height < y + 0.01 && below.hazard) return null
        if (!clear(x + 0.5, z + 0.5, height, height + BODY_HEIGHT)) return null
        return Spot(x, y, z, height, feet.water)
    }

    /** Highest surface at or below [maxHeight] under the player's feet, looking [depth] blocks down. */
    private fun support(px: Double, pz: Double, maxHeight: Double, depth: Int): Double? {
        val top = floor(maxHeight).toInt()
        var best: Double? = null
        for (x in cells(px)) for (z in cells(pz)) for (y in top - depth..top) {
            for (box in block(x, y, z)?.boxes.orEmpty()) {
                if (!overlaps(px, x + box.minX, x + box.maxX) || !overlaps(pz, z + box.minZ, z + box.maxZ)) continue
                val surface = y + box.maxY
                if (surface <= maxHeight + EPS && surface > (best ?: Double.NEGATIVE_INFINITY)) best = surface
            }
        }
        return best
    }

    /** True when the player's body fits at this point between the two heights without touching a hazard. */
    private fun clear(px: Double, pz: Double, bottom: Double, top: Double, half: Double = HALF_WIDTH): Boolean {
        // One block lower as well: fences and walls reach 1.5 blocks up.
        for (y in floor(bottom + EPS).toInt() - 1..floor(top - EPS).toInt()) {
            for (x in cells(px, half)) for (z in cells(pz, half)) {
                val info = block(x, y, z) ?: return false
                if (info.hazard && y + 1 > bottom + EPS) return false
                for (box in info.boxes) {
                    if (y + box.maxY > bottom + EPS && y + box.minY < top - EPS &&
                        overlaps(px, x + box.minX, x + box.maxX, half) &&
                        overlaps(pz, z + box.minZ, z + box.maxZ, half)
                    ) return false
                }
            }
        }
        return true
    }

    /** Every spot reachable in one move from [from], with its cost (1.0 = one block of walking). */
    fun forEachMove(from: Spot, visit: (Spot, Double) -> Unit) {
        val highest = floor(from.height + MAX_RISE).toInt()
        val lowest = floor(from.height - MAX_DROP).toInt()
        for (dx in -1..1) for (dz in -1..1) {
            if (dx == 0 && dz == 0) continue
            for (y in highest downTo lowest) {
                val to = spot(from.x + dx, y, from.z + dz) ?: continue
                val cost = moveCost(from, to) ?: continue
                visit(to, cost)
            }
        }
    }

    private fun moveCost(from: Spot, to: Spot): Double? {
        val rise = to.height - from.height
        if (rise > MAX_RISE || rise < -MAX_DROP) return null
        val diagonal = from.x != to.x && from.z != to.z
        if (diagonal && abs(rise) > STEP_HEIGHT) return null

        val top = max(from.height, to.height)
        // Up: room to rise before moving. Down: nothing in the way of the fall.
        if (!clear(from.centerX, from.centerZ, from.height, top + BODY_HEIGHT)) return null
        if (!clear(to.centerX, to.centerZ, to.height, top + BODY_HEIGHT)) return null
        for (i in 1..3) {
            val t = i / 4.0
            val px = from.centerX + (to.centerX - from.centerX) * t
            val pz = from.centerZ + (to.centerZ - from.centerZ) * t
            if (!clear(px, pz, top, top + BODY_HEIGHT)) return null
        }

        var cost = if (diagonal) SQRT2 else 1.0
        if (rise > STEP_HEIGHT && needsJump(from.centerX, from.centerZ, from.height, to)) cost += JUMP_COST
        if (rise < -STEP_HEIGHT) cost += FALL_COST * -rise
        if (to.water) cost += WATER_COST
        if (besideWall(to)) cost += WALL_COST
        return cost
    }

    /** Keeps paths off walls and corners when there is open floor next to them. */
    private fun besideWall(spot: Spot): Boolean =
        !clear(spot.centerX, spot.centerZ, spot.height + STEP_HEIGHT, spot.height + BODY_HEIGHT, WALL_MARGIN)

    /** False for stairs and slabs, which the player walks up without jumping. */
    fun needsJump(px: Double, pz: Double, height: Double, to: Spot): Boolean {
        if (to.height - height <= STEP_HEIGHT) return false
        var current = height
        for (i in 1..10) {
            val t = i / 10.0
            val surface = support(
                px + (to.centerX - px) * t, pz + (to.centerZ - pz) * t, to.height, depth = 2,
            ) ?: continue
            if (surface - current > STEP_HEIGHT) return true
            current = surface
        }
        return false
    }

    /** True when the player can walk a straight line over level ground from a point to [to]. */
    fun straightWalk(px: Double, pz: Double, height: Double, to: Spot): Boolean {
        if (abs(to.height - height) > LEVEL || to.water) return false
        val dx = to.centerX - px
        val dz = to.centerZ - pz
        val steps = ceil(sqrt(dx * dx + dz * dz) / 0.2).toInt().coerceAtLeast(1)
        for (i in 1..steps) {
            val t = i.toDouble() / steps
            val x = px + dx * t
            val z = pz + dz * t
            val under = spot(floor(x).toInt(), to.y, floor(z).toInt()) ?: return false
            if (under.water || abs(under.height - to.height) > LEVEL) return false
            if (!clear(x, z, to.height, to.height + BODY_HEIGHT, SMOOTH_HALF_WIDTH)) return false
        }
        return true
    }

    /** The spot a player at this exact position is standing on, or would land on. */
    fun nearestSpot(px: Double, py: Double, pz: Double): Spot? {
        var best: Spot? = null
        var bestScore = Double.MAX_VALUE
        for (x in floor(px).toInt() - 1..floor(px).toInt() + 1) {
            for (z in floor(pz).toInt() - 1..floor(pz).toInt() + 1) {
                for (y in floor(py + STEP_HEIGHT).toInt() downTo floor(py - MAX_DROP).toInt()) {
                    val spot = spot(x, y, z) ?: continue
                    val dx = spot.centerX - px
                    val dz = spot.centerZ - pz
                    val score = sqrt(dx * dx + dz * dz) + 2 * abs(spot.height - py)
                    if (score < bestScore) {
                        bestScore = score
                        best = spot
                    }
                }
            }
        }
        return best
    }

    private fun cells(p: Double, half: Double = HALF_WIDTH): IntRange =
        floor(p - half + EPS).toInt()..floor(p + half - EPS).toInt()

    private fun overlaps(p: Double, min: Double, max: Double, half: Double = HALF_WIDTH): Boolean =
        p + half > min + EPS && p - half < max - EPS

    companion object {
        const val STEP_HEIGHT = 0.6
        private const val HALF_WIDTH = 0.3
        private const val SMOOTH_HALF_WIDTH = 0.4
        private const val WALL_MARGIN = 0.7
        private const val BODY_HEIGHT = 1.8
        /** A jump reaches 1.25 blocks. */
        private const val MAX_RISE = 1.2
        /** Falls up to 3 blocks do no damage. */
        private const val MAX_DROP = 3.05
        private const val LEVEL = 0.07
        private const val EPS = 1e-4
        private const val JUMP_COST = 1.0
        private const val FALL_COST = 0.3
        private const val WATER_COST = 4.0
        private const val WALL_COST = 0.4
        private val SQRT2 = sqrt(2.0)
    }
}
