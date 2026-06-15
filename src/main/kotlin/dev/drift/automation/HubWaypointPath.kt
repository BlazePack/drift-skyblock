package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hub patrol through configured waypoints (loop). Each leg targets a random 2–3 block offset
 * from the waypoint so the path is not identical every lap.
 */
object HubWaypointPath {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-hub-waypoints")

    private const val PASS_RADIUS = 3.5
    private const val JITTER_MIN = 2.0
    private const val JITTER_MAX = 3.0
    private const val DEFAULT_HUB_Y = 70.0

    private var active = false
    private var movementPaused = false
    private var waypointIndex = 0
    private var ticksUntilSpin = 0
    private var spinJitterYaw = 0f
    private var currentTarget: Waypoint? = null

    fun start() {
        val points = loadWaypoints()
        if (points.size < 2) {
            log.warn("Need at least 2 hub waypoints, got {}", points.size)
            return
        }
        active = true
        movementPaused = false
        waypointIndex = 0
        spinJitterYaw = 0f
        currentTarget = jitteredTarget(points[0])
        scheduleNextSpin()
        log.info("Hub waypoint path started ({} points, loop + jitter)", points.size)
    }

    fun reset() {
        if (active) {
            Minecraft.getInstance().player?.let { PlayerMovementController.clearInput(it) }
        }
        active = false
        movementPaused = false
        currentTarget = null
    }

    fun isActive(): Boolean = active

    fun setMovementPaused(paused: Boolean) {
        movementPaused = paused
        if (paused) {
            PlayerMovementController.stopWalk()
        }
    }

    fun tick() {
        val player = Minecraft.getInstance().player ?: return
        if (!active || movementPaused) {
            if (movementPaused) {
                PlayerMovementController.stopWalk()
            }
            return
        }

        val points = loadWaypoints()
        if (points.isEmpty()) return

        val target = currentTarget ?: jitteredTarget(points[waypointIndex.coerceIn(points.indices)]).also {
            currentTarget = it
        }

        ticksUntilSpin--
        if (ticksUntilSpin <= 0) {
            spinJitterYaw = Random.nextFloat() * 100f - 50f
            scheduleNextSpin()
        } else {
            spinJitterYaw *= 0.85f
        }

        val dist = PlayerMovementController.horizontalDistance(player.x, player.z, target.x, target.z)
        if (dist <= PASS_RADIUS) {
            advanceWaypoint(points)
        }

        val steer = currentTarget ?: return
        steerWithJitter(player, steer.x, steer.z)
    }

    private fun steerWithJitter(player: net.minecraft.client.player.LocalPlayer, tx: Double, tz: Double) {
        val (steerX, steerZ) = HubForbiddenZone.resolveSteerTarget(player.x, player.z, tx, tz)
        val dx = steerX - player.x
        val dz = steerZ - player.z
        val baseYaw = Math.toDegrees(atan2(-dx, dz)).toFloat()
        val yaw = baseYaw + spinJitterYaw
        player.setYRot(yaw)
        player.yRotO = yaw
        PlayerMovementController.steerToward(player, steerX, steerZ)
        if (kotlin.math.abs(spinJitterYaw) > 0.5f) {
            player.setYRot(yaw)
            player.yRotO = yaw
        }
    }

    private fun advanceWaypoint(points: List<Waypoint>) {
        if (points.size <= 1) return
        waypointIndex = (waypointIndex + 1) % points.size
        currentTarget = jitteredTarget(points[waypointIndex])
    }

    private fun jitteredTarget(base: Waypoint): Waypoint {
        val angle = Random.nextDouble(0.0, kotlin.math.PI * 2.0)
        val dist = Random.nextDouble(JITTER_MIN, JITTER_MAX)
        val ox = cos(angle) * dist
        val oz = sin(angle) * dist
        return Waypoint(base.x + ox, base.y, base.z + oz)
    }

    private fun scheduleNextSpin() {
        ticksUntilSpin = Random.nextInt(20, 45)
    }

    fun loadWaypoints(): List<Waypoint> =
        ConfigManager.config.islandLowball.hubWaypoints.mapNotNull { Waypoint.parse(it) }

    data class Waypoint(val x: Double, val y: Double, val z: Double) {
        companion object {
            fun parse(raw: String): Waypoint? {
                val parts = raw.split(',').map { it.trim() }
                return when (parts.size) {
                    3 -> {
                        val x = parts[0].toDoubleOrNull() ?: return null
                        val y = parts[1].toDoubleOrNull() ?: return null
                        val z = parts[2].toDoubleOrNull() ?: return null
                        Waypoint(x + 0.5, y, z + 0.5)
                    }
                    2 -> {
                        val x = parts[0].toDoubleOrNull() ?: return null
                        val z = parts[1].toDoubleOrNull() ?: return null
                        Waypoint(x + 0.5, DEFAULT_HUB_Y, z + 0.5)
                    }
                    else -> null
                }
            }
        }
    }
}
