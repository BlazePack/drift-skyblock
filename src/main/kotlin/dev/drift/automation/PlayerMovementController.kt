package dev.drift.automation

import dev.drift.core.ModConstants
import dev.drift.mixin.ClientInputAccessor
import net.minecraft.client.player.ClientInput
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.player.Input
import net.minecraft.world.phys.Vec2
import org.slf4j.LoggerFactory
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Automated walking: set [automatedWalk] during navigation; a [KeyboardInputMixin] applies
 * movement on the tail of [net.minecraft.client.player.KeyboardInput.tick].
 */
object PlayerMovementController {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-move")

    const val DEFAULT_REACH_HORIZONTAL = 2.8

    @Volatile
    private var automatedWalk = false

    private var moveForward = 1f
    private var moveStrafe = 0f

    private var strafeLeftActive = false
    private var lockedYaw = 0f
    private var lockedPitch = 0f
    private var lockedHeadYaw = 0f
    private var strafeLeftDirX = 0.0
    private var strafeLeftDirZ = 0.0
    private var strafeLeftStartProj = 0.0
    private var strafeLeftGoalDist = 0.0
    private var strafeLeftBestTraveled = 0.0
    private var strafeLeftStuckSinceMs = 0L

    fun isAutomatedWalk(): Boolean = automatedWalk

    fun steerToward(player: LocalPlayer, targetX: Double, targetZ: Double) {
        val dx = targetX - player.x
        val dz = targetZ - player.z
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 0.35) {
            stopWalk()
            return
        }
        automatedWalk = true
        strafeLeftActive = false
        val yaw = Math.toDegrees(atan2(-dx, dz)).toFloat()
        player.setYRot(yaw)
        player.yRotO = yaw
        player.yHeadRot = yaw
        player.yHeadRotO = yaw
        moveForward = 1f
        moveStrafe = 0f
    }

    /**
     * Strafe left [blocks] like holding A — camera/yaw/pitch stay locked.
     * Use once when entering a hub lobby before adverts.
     */
    fun beginStrafeLeftWalk(player: LocalPlayer, blocks: Double) {
        val distance = blocks.coerceAtLeast(0.1)
        lockedYaw = player.yRot
        lockedPitch = player.xRot
        lockedHeadYaw = player.yHeadRot
        val rad = Math.toRadians(lockedYaw.toDouble())
        strafeLeftDirX = -cos(rad)
        strafeLeftDirZ = -sin(rad)
        strafeLeftStartProj = player.x * strafeLeftDirX + player.z * strafeLeftDirZ
        strafeLeftGoalDist = distance
        strafeLeftBestTraveled = 0.0
        strafeLeftStuckSinceMs = 0L
        strafeLeftActive = true
        lockLook(player)
        moveForward = 0f
        moveStrafe = -1f
        automatedWalk = true
    }

    /** @return true when the strafe-left leg is complete. */
    fun tickStrafeLeftWalk(player: LocalPlayer): Boolean {
        if (!strafeLeftActive) return true

        lockLook(player)

        val proj = player.x * strafeLeftDirX + player.z * strafeLeftDirZ
        val traveled = proj - strafeLeftStartProj
        if (traveled >= strafeLeftGoalDist - 0.35) {
            finishStrafeLeftWalk()
            return true
        }

        if (traveled > strafeLeftBestTraveled + 0.06) {
            strafeLeftBestTraveled = traveled
            strafeLeftStuckSinceMs = 0L
        } else {
            val now = System.currentTimeMillis()
            if (strafeLeftStuckSinceMs == 0L) {
                strafeLeftStuckSinceMs = now
            } else if (now - strafeLeftStuckSinceMs >= 5_000L) {
                log.warn("Strafe-left stuck at {:.2f}/{:.2f} blocks — continuing", traveled, strafeLeftGoalDist)
                finishStrafeLeftWalk()
                return true
            }
        }

        moveForward = 0f
        moveStrafe = -1f
        automatedWalk = true
        return false
    }

    private fun finishStrafeLeftWalk() {
        strafeLeftActive = false
        strafeLeftStuckSinceMs = 0L
        stopWalk()
    }

    private fun lockLook(player: LocalPlayer) {
        player.setYRot(lockedYaw)
        player.yRotO = lockedYaw
        player.setXRot(lockedPitch)
        player.xRotO = lockedPitch
        player.yHeadRot = lockedHeadYaw
        player.yHeadRotO = lockedHeadYaw
    }

    fun stopWalk() {
        automatedWalk = false
        strafeLeftActive = false
        strafeLeftStuckSinceMs = 0L
        moveForward = 0f
        moveStrafe = 0f
    }

    /** Called from mixin at TAIL of KeyboardInput.tick — do not call elsewhere. */
    @JvmStatic
    fun applyAfterKeyboardTick(input: ClientInput) {
        if (!automatedWalk) return

        val forward: Float
        val strafe: Float
        if (strafeLeftActive) {
            forward = 0f
            strafe = -1f
        } else {
            var f = moveForward
            var s = moveStrafe
            val len = sqrt(f * f + s * s)
            if (len > 0.001f) {
                f /= len
                s /= len
            } else {
                f = 1f
                s = 0f
            }
            forward = f
            strafe = s
        }

        (input as ClientInputAccessor).driftSetMoveVector(Vec2(strafe, forward))
        val fwd = forward > 0.01f
        val back = forward < -0.01f
        val left = strafe < -0.01f
        val right = strafe > 0.01f
        val moving = fwd || back || left || right
        input.keyPresses = Input(fwd, back, left, right, false, false, moving)
    }

    fun clearInput(player: LocalPlayer) {
        stopWalk()
        val input = player.input
        input.keyPresses = Input.EMPTY
        (input as ClientInputAccessor).driftSetMoveVector(Vec2.ZERO)
    }

    fun horizontalDistance(x1: Double, z1: Double, x2: Double, z2: Double): Double {
        val dx = x1 - x2
        val dz = z1 - z2
        return sqrt(dx * dx + dz * dz)
    }
}
