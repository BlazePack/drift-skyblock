package dev.drift.automation.nav

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Reach any spot within [radius] blocks of this point (and roughly on its level). */
data class PathGoal(val x: Double, val y: Double, val z: Double, val radius: Double) {
    fun reachedAt(spot: Spot): Boolean =
        hypot(spot.centerX - x, spot.centerZ - z) <= radius && abs(spot.height - y) <= MAX_HEIGHT_GAP

    /** Never more than the real remaining cost, so A* returns the cheapest path. */
    fun estimate(spot: Spot): Double {
        val dx = abs(spot.centerX - x)
        val dz = abs(spot.centerZ - z)
        return max(0.0, max(dx, dz) + 0.4142 * min(dx, dz) - radius * 1.0824)
    }

    private companion object {
        const val MAX_HEIGHT_GAP = 3.5
    }
}

class FoundPath(val spots: List<Spot>, val reachesGoal: Boolean)

/**
 * A* over standable spots, the approach Baritone uses. Runs in slices ([run]) so a long search never
 * freezes a frame. If the goal is out of reach or in unloaded chunks, the path leads to the closest
 * spot found, and the caller searches again from there.
 */
class PathSearch(
    private val space: WalkSpace,
    private val start: Spot,
    private val goal: PathGoal,
    /** Extra cost for cells where the player got stuck before. */
    private val penalties: Map<Long, Double> = emptyMap(),
) {
    private class Node(val spot: Spot, val estimate: Double) {
        var cost = Double.MAX_VALUE
        var previous: Node? = null
        var closed = false
    }

    private class Entry(val node: Node, val total: Double) : Comparable<Entry> {
        override fun compareTo(other: Entry) = total.compareTo(other.total)
    }

    private val nodes = HashMap<Long, Node>()
    private val open = PriorityQueue<Entry>()
    private var closest: Node
    private var expanded = 0

    var finished = false
        private set

    /** Null after [finished] means there is no way to get meaningfully closer. */
    var result: FoundPath? = null
        private set

    init {
        closest = nodeAt(start).apply { cost = 0.0 }
        open += Entry(closest, closest.estimate)
    }

    fun run(outOfTime: () -> Boolean) {
        while (!finished) {
            val node = open.poll()?.node
            if (node == null || expanded >= MAX_NODES) {
                finish(closest, false)
                return
            }
            if (node.closed) continue
            node.closed = true
            expanded++
            if (goal.reachedAt(node.spot)) {
                finish(node, true)
                return
            }
            if (node.estimate < closest.estimate) closest = node
            space.forEachMove(node.spot) { to, moveCost ->
                val next = nodeAt(to)
                val cost = node.cost + moveCost + (penalties[to.key] ?: 0.0)
                if (!next.closed && cost < next.cost) {
                    next.cost = cost
                    next.previous = node
                    open += Entry(next, cost + next.estimate)
                }
            }
            if (expanded % 16 == 0 && outOfTime()) return
        }
    }

    private fun nodeAt(spot: Spot): Node = nodes.getOrPut(spot.key) { Node(spot, goal.estimate(spot)) }

    private fun finish(end: Node, reachesGoal: Boolean) {
        finished = true
        if (!reachesGoal && goal.estimate(start) - end.estimate < MIN_PROGRESS) return
        val spots = generateSequence(end) { it.previous }.map { it.spot }.toList().asReversed()
        result = FoundPath(spots, reachesGoal)
    }

    private companion object {
        const val MAX_NODES = 40_000
        const val MIN_PROGRESS = 2.0
    }
}
