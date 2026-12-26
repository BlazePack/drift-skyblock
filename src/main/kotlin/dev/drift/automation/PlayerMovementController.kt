package dev.drift.automation

import dev.drift.mixin.ClientInputAccessor
import net.minecraft.client.player.ClientInput
import net.minecraft.client.player.LocalPlayer
import net.minecraft.util.Mth
import net.minecraft.world.entity.player.Input
import net.minecraft.world.phys.Vec2
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Automated walking: set [automatedWalk] during navigation; a [KeyboardInputMixin] applies
 * movement on the tail of [net.minecraft.client.player.KeyboardInput.tick].
 */
object PlayerMovementController {
    /** Degrees per tick. */
    private const val MIN_TURN = 4f
    private const val MAX_TURN = 40f
    private const val WALK_ANGLE = 25f

    @Volatile
    private var automatedWalk = false

    private var forward = false
    private var jump = false
    private var sprint = false

    /** Turns smoothly toward the point and walks; waits for the turn first when facing well away from it. */
    fun steerToward(player: LocalPlayer, targetX: Double, targetZ: Double, jump: Boolean = false, sprint: Boolean = true) {
        val yaw = Math.toDegrees(atan2(player.x - targetX, targetZ - player.z)).toFloat()
        val off = Mth.wrapDegrees(yaw - player.yRot)
        val maxTurn = (abs(off) * 0.5f).coerceIn(MIN_TURN, MAX_TURN)
        player.setYRot(player.yRot + off.coerceIn(-maxTurn, maxTurn))
        val left = abs(off) - maxTurn
        automatedWalk = true
        forward = left < WALK_ANGLE || !player.onGround()
        this.jump = jump && left < WALK_ANGLE
        this.sprint = sprint
    }

    fun stopWalk() {
        automatedWalk = false
        forward = false
        jump = false
        sprint = false
    }

    /** Called from mixin at TAIL of KeyboardInput.tick — do not call elsewhere. */
    @JvmStatic
    fun applyAfterKeyboardTick(input: ClientInput) {
        if (!automatedWalk) return
        (input as ClientInputAccessor).driftSetMoveVector(if (forward) Vec2(0f, 1f) else Vec2.ZERO)
        input.keyPresses = Input(forward, false, false, false, jump, false, forward && sprint)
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
