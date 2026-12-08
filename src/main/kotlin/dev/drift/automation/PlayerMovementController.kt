package dev.drift.automation

import dev.drift.mixin.ClientInputAccessor
import net.minecraft.client.player.ClientInput
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.player.Input
import net.minecraft.world.phys.Vec2
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Automated walking: set [automatedWalk] during navigation; a [KeyboardInputMixin] applies
 * movement on the tail of [net.minecraft.client.player.KeyboardInput.tick].
 */
object PlayerMovementController {
    @Volatile
    private var automatedWalk = false

    private var moveForward = 1f
    private var moveStrafe = 0f

    fun steerToward(player: LocalPlayer, targetX: Double, targetZ: Double) {
        val dx = targetX - player.x
        val dz = targetZ - player.z
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 0.35) {
            stopWalk()
            return
        }
        automatedWalk = true
        val yaw = Math.toDegrees(atan2(-dx, dz)).toFloat()
        player.setYRot(yaw)
        player.yRotO = yaw
        player.yHeadRot = yaw
        player.yHeadRotO = yaw
        moveForward = 1f
        moveStrafe = 0f
    }

    fun stopWalk() {
        automatedWalk = false
        moveForward = 0f
        moveStrafe = 0f
    }

    /** Called from mixin at TAIL of KeyboardInput.tick — do not call elsewhere. */
    @JvmStatic
    fun applyAfterKeyboardTick(input: ClientInput) {
        if (!automatedWalk) return

        var forward = moveForward
        var strafe = moveStrafe
        val len = sqrt(forward * forward + strafe * strafe)
        if (len > 0.001f) {
            forward /= len
            strafe /= len
        } else {
            forward = 1f
            strafe = 0f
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
