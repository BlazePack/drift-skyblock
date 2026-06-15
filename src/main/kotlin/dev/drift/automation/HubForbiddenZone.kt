package dev.drift.automation

import kotlin.math.sqrt

/**
 * Hub area the path must not enter (x/z bounds near spawn).
 * Corners: (-4, -22) and (4, -32).
 */
object HubForbiddenZone {
    const val MIN_X = -4.0
    const val MAX_X = 4.0
    const val MIN_Z = -32.0
    const val MAX_Z = -22.0

    /** Stay this far outside the rectangle while detouring. */
    private const val BUFFER = 2.5

    private val bufMinX: Double get() = MIN_X - BUFFER
    private val bufMaxX: Double get() = MAX_X + BUFFER
    private val bufMinZ: Double get() = MIN_Z - BUFFER
    private val bufMaxZ: Double get() = MAX_Z + BUFFER

    fun isInside(x: Double, z: Double): Boolean =
        x in MIN_X..MAX_X && z in MIN_Z..MAX_Z

    /** Steering target that avoids entering the forbidden rectangle. */
    fun resolveSteerTarget(px: Double, pz: Double, tx: Double, tz: Double): Pair<Double, Double> {
        if (isInside(px, pz)) {
            return nearestEscape(px, pz)
        }
        if (isInside(tx, tz)) {
            return bestDetour(px, pz, tx, tz)
        }
        if (segmentCrossesForbidden(px, pz, tx, tz)) {
            return bestDetour(px, pz, tx, tz)
        }
        return tx to tz
    }

    private fun nearestEscape(x: Double, z: Double): Pair<Double, Double> {
        val options = listOf(
            bufMinX to z.coerceIn(bufMinZ, bufMaxZ),
            bufMaxX to z.coerceIn(bufMinZ, bufMaxZ),
            x.coerceIn(bufMinX, bufMaxX) to bufMinZ,
            x.coerceIn(bufMinX, bufMaxX) to bufMaxZ,
        )
        return options.minByOrNull { (ex, ez) -> horizDist(x, z, ex, ez) } ?: (bufMinX to z)
    }

    private fun bestDetour(px: Double, pz: Double, tx: Double, tz: Double): Pair<Double, Double> {
        val corners = listOf(
            bufMinX to bufMinZ,
            bufMaxX to bufMinZ,
            bufMinX to bufMaxZ,
            bufMaxX to bufMaxZ,
        )
        return corners.minByOrNull { (cx, cz) ->
            horizDist(px, pz, cx, cz) + horizDist(cx, cz, tx, tz)
        } ?: (tx to tz)
    }

    private fun segmentCrossesForbidden(x1: Double, z1: Double, x2: Double, z2: Double): Boolean {
        if (isInside(x1, z1) || isInside(x2, z2)) return true
        return segmentIntersectsRect(x1, z1, x2, z2, MIN_X, MAX_X, MIN_Z, MAX_Z)
    }

    private fun segmentIntersectsRect(
        x1: Double,
        z1: Double,
        x2: Double,
        z2: Double,
        minX: Double,
        maxX: Double,
        minZ: Double,
        maxZ: Double,
    ): Boolean {
        val out1 = outcode(x1, z1, minX, maxX, minZ, maxZ)
        val out2 = outcode(x2, z2, minX, maxX, minZ, maxZ)
        if (out1 == 0 || out2 == 0) return true
        if (out1 and out2 != 0) return false
        return lineIntersectsRectEdges(x1, z1, x2, z2, minX, maxX, minZ, maxZ)
    }

    private fun outcode(x: Double, z: Double, minX: Double, maxX: Double, minZ: Double, maxZ: Double): Int {
        var code = 0
        when {
            x < minX -> code = code or 1
            x > maxX -> code = code or 2
        }
        when {
            z < minZ -> code = code or 4
            z > maxZ -> code = code or 8
        }
        return code
    }

    private fun lineIntersectsRectEdges(
        x1: Double,
        z1: Double,
        x2: Double,
        z2: Double,
        minX: Double,
        maxX: Double,
        minZ: Double,
        maxZ: Double,
    ): Boolean {
        val dx = x2 - x1
        val dz = z2 - z1
        if (dx == 0.0 && dz == 0.0) return false

        fun hitsVertical(edgeX: Double): Boolean {
            if (dx == 0.0) return false
            val t = (edgeX - x1) / dx
            if (t !in 0.0..1.0) return false
            val z = z1 + t * dz
            return z in minZ..maxZ
        }

        fun hitsHorizontal(edgeZ: Double): Boolean {
            if (dz == 0.0) return false
            val t = (edgeZ - z1) / dz
            if (t !in 0.0..1.0) return false
            val x = x1 + t * dx
            return x in minX..maxX
        }

        return hitsVertical(minX) || hitsVertical(maxX) ||
            hitsHorizontal(minZ) || hitsHorizontal(maxZ)
    }

    private fun horizDist(x1: Double, z1: Double, x2: Double, z2: Double): Double {
        val dx = x1 - x2
        val dz = z1 - z2
        return sqrt(dx * dx + dz * dz)
    }
}
