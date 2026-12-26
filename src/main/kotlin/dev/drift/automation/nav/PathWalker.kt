package dev.drift.automation.nav

import dev.drift.automation.PlayerMovementController
import dev.drift.core.ModConstants
import net.minecraft.client.player.LocalPlayer
import org.slf4j.LoggerFactory
import kotlin.math.hypot

/**
 * Walks the player to [goal]: finds a path around obstacles, follows it (jumping where needed), and
 * finds a new one when the player is stuck, pushed off it, or at the edge of the loaded world.
 */
class PathWalker(val goal: PathGoal) {
    enum class State { WALKING, ARRIVED, FAILED }

    private var space: WalkSpace? = null
    private var search: PathSearch? = null
    private var path: FoundPath? = null
    private var index = 0
    private var legStartX = 0.0
    private var legStartZ = 0.0

    private var closestToTarget = Double.MAX_VALUE
    private var ticksWithoutProgress = 0
    private var timesStuck = 0
    private val penalties = HashMap<Long, Double>()

    fun tick(player: LocalPlayer): State {
        val current = path ?: return continueSearch(player)
        val space = space ?: return continueSearch(player)
        val spots = current.spots
        val grounded = player.onGround()

        if (grounded) skipAhead(player, space, spots)
        while (index < spots.lastIndex && isAt(player, spots[index], PASS_DISTANCE)) advanceTo(player, index + 1)

        val target = spots[index]
        if (index == spots.lastIndex && isAt(player, target, ARRIVE_DISTANCE)) {
            PlayerMovementController.stopWalk()
            if (current.reachesGoal) return State.ARRIVED
            restart() // End of a partial path: look further from here.
            return State.WALKING
        }

        if (grounded && isOffPath(player, target)) {
            log.info("Off the path, finding a new one")
            return giveUpOrRetry(target)
        }
        if (isStuck(player, target)) {
            log.info("Stuck near {} {} {}, finding another way", target.x, target.y, target.z)
            penalties.merge(target.key, STUCK_PENALTY, Double::plus)
            return giveUpOrRetry(target)
        }

        val distance = distanceTo(player, target)
        val jump = when {
            player.isInWater -> target.height > player.y - 0.2
            !grounded || distance > JUMP_DISTANCE -> false
            else -> space.needsJump(player.x, player.z, player.y, target)
        }
        val sprint = distance > SPRINT_DISTANCE || spots.lastIndex - index > SPRINT_SPOTS_LEFT
        PlayerMovementController.steerToward(player, target.centerX, target.centerZ, jump, sprint)
        return State.WALKING
    }

    private fun continueSearch(player: LocalPlayer): State {
        PlayerMovementController.stopWalk()
        val running = search ?: run {
            if (!player.onGround() && !player.isInWater) return State.WALKING // Land first.
            val fresh = WalkSpace(MinecraftWalkGrid(player.level()))
            val start = fresh.nearestSpot(player.x, player.y, player.z) ?: run {
                log.warn("No standable block at the player's position")
                return State.FAILED
            }
            space = fresh
            PathSearch(fresh, start, goal, penalties).also { search = it }
        }
        val deadline = System.nanoTime() + SEARCH_NANOS_PER_TICK
        running.run { System.nanoTime() >= deadline }
        if (!running.finished) return State.WALKING

        search = null
        val found = running.result ?: run {
            log.warn("No path to {}", goal)
            return State.FAILED
        }
        log.info("Path found: {} blocks{}", found.spots.size, if (found.reachesGoal) "" else " (part of the way)")
        path = found
        advanceTo(player, 0)
        return State.WALKING
    }

    /** Cuts straight across open floor instead of walking block by block. */
    private fun skipAhead(player: LocalPlayer, space: WalkSpace, spots: List<Spot>) {
        for (i in minOf(index + LOOK_AHEAD, spots.lastIndex) downTo index + 1) {
            if (space.straightWalk(player.x, player.z, player.y, spots[i])) {
                advanceTo(player, i)
                return
            }
        }
    }

    private fun advanceTo(player: LocalPlayer, next: Int) {
        index = next
        legStartX = player.x
        legStartZ = player.z
        closestToTarget = Double.MAX_VALUE
        ticksWithoutProgress = 0
    }

    private fun isOffPath(player: LocalPlayer, target: Spot): Boolean {
        if (target.height - player.y > MAX_CLIMB) return true
        val legX = target.centerX - legStartX
        val legZ = target.centerZ - legStartZ
        val length = legX * legX + legZ * legZ
        val t = if (length < 1e-6) 1.0 else
            (((player.x - legStartX) * legX + (player.z - legStartZ) * legZ) / length).coerceIn(0.0, 1.0)
        return hypot(player.x - (legStartX + legX * t), player.z - (legStartZ + legZ * t)) > MAX_DRIFT
    }

    private fun isStuck(player: LocalPlayer, target: Spot): Boolean {
        val distance = distanceTo(player, target)
        if (distance < closestToTarget - 0.1) {
            closestToTarget = distance
            ticksWithoutProgress = 0
        } else {
            ticksWithoutProgress++
        }
        return ticksWithoutProgress > STUCK_TICKS
    }

    private fun giveUpOrRetry(target: Spot): State {
        PlayerMovementController.stopWalk()
        if (++timesStuck > MAX_TIMES_STUCK) {
            log.warn("Giving up near {} {} {}", target.x, target.y, target.z)
            return State.FAILED
        }
        restart()
        return State.WALKING
    }

    private fun restart() {
        path = null
        search = null
        space = null
    }

    private fun isAt(player: LocalPlayer, spot: Spot, within: Double): Boolean =
        distanceTo(player, spot) <= within && kotlin.math.abs(player.y - spot.height) < 0.7

    private fun distanceTo(player: LocalPlayer, spot: Spot): Double =
        hypot(spot.centerX - player.x, spot.centerZ - player.z)

    private companion object {
        val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-path")

        const val SEARCH_NANOS_PER_TICK = 8_000_000L
        const val LOOK_AHEAD = 14
        const val PASS_DISTANCE = 0.45
        const val ARRIVE_DISTANCE = 0.35
        const val JUMP_DISTANCE = 1.45
        const val SPRINT_DISTANCE = 3.0
        const val SPRINT_SPOTS_LEFT = 4
        const val MAX_CLIMB = 1.3
        const val MAX_DRIFT = 1.5
        const val STUCK_TICKS = 30
        const val STUCK_PENALTY = 12.0
        const val MAX_TIMES_STUCK = 8
    }
}
