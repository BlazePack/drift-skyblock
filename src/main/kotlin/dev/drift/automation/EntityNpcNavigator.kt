package dev.drift.automation

import dev.drift.automation.nav.PathGoal
import dev.drift.automation.nav.PathWalker
import dev.drift.core.ModConstants
import dev.drift.data.pricing.ItemAnalyzer
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.Entity
import org.slf4j.LoggerFactory
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Walk to an NPC by display name, then interact (right-click).
 *
 * [PathWalker] finds the way around obstacles. Until the NPC is in view it heads for the
 * Hub Selector's known position (-9, 70, -67).
 */
object EntityNpcNavigator {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-npc-nav")

    /** Hypixel wiki coords for [Hub Selector](https://hypixel-skyblock.fandom.com/wiki/Hub_Selector). */
    val HUB_SELECTOR_FALLBACK = BlockPos(-9, 70, -67)

    /** Horizontal blocks — must be close on the ground plane before interact. */
    private const val INTERACT_RANGE_HORIZONTAL = 2.5
    private const val MAX_NAV_MS = 45_000L
    private const val GOAL_RADIUS = 2.0
    /** Used when something blocks the view of the NPC from [GOAL_RADIUS] away. */
    private const val CLOSE_GOAL_RADIUS = 1.2
    private const val MAX_ATTEMPTS = 5
    private const val RETRY_WALK_TICKS = 20

    private var active = false
    private var npcName = ""
    private var startedAtMs = 0L
    private var usedFallback = false
    private var walker: PathWalker? = null
    private var goalRadius = GOAL_RADIUS
    private var failedAttempts = 0
    private var retryInTicks = 0

    @Volatile
    var lastSuccess: Boolean = false
        private set

    fun start(npcName: String) {
        this.npcName = npcName
        active = true
        startedAtMs = System.currentTimeMillis()
        usedFallback = false
        walker = null
        goalRadius = GOAL_RADIUS
        failedAttempts = 0
        retryInTicks = 0
        lastSuccess = false
        log.info("Navigating to NPC '{}'", npcName)
    }

    fun isActive(): Boolean = active

    fun reset() {
        if (active) {
            Minecraft.getInstance().player?.let { PlayerMovementController.clearInput(it) }
        }
        active = false
        walker = null
    }

    /**
     * @return true when navigation finished (success, timeout, or missing player).
     */
    fun tick(): Boolean {
        val client = Minecraft.getInstance()
        val player = client.player ?: return finish(false, "No player")
        if (!active) return true

        if (System.currentTimeMillis() - startedAtMs > MAX_NAV_MS) {
            return finish(false, "Timed out reaching $npcName")
        }

        val target = findNpc(npcName)
        if (target == null && !usedFallback) {
            usedFallback = true
            log.info("NPC '{}' not visible yet — walking to fallback {}", npcName, HUB_SELECTOR_FALLBACK)
        }
        val goalX = target?.x ?: (HUB_SELECTOR_FALLBACK.x + 0.5)
        val goalY = target?.y ?: HUB_SELECTOR_FALLBACK.y.toDouble()
        val goalZ = target?.z ?: (HUB_SELECTOR_FALLBACK.z + 0.5)

        if (target != null && playerCanReach(player, target) &&
            PlayerMovementController.horizontalDistance(player.x, player.z, goalX, goalZ) <= INTERACT_RANGE_HORIZONTAL &&
            (player.hasLineOfSight(target) || goalRadius == CLOSE_GOAL_RADIUS)
        ) {
            PlayerMovementController.clearInput(player)
            lookAt(player, target)
            val ok = interactWith(client, player, target)
            log.info("Interacted with {} ({})", npcName, if (ok) "ok" else "no result")
            return finish(true, "Reached $npcName")
        }

        if (retryInTicks > 0) {
            retryInTicks--
            return false
        }
        // Plan again when the NPC comes into view somewhere else than expected.
        val current = walker?.takeIf {
            it.goal.radius == goalRadius &&
                PlayerMovementController.horizontalDistance(it.goal.x, it.goal.z, goalX, goalZ) <= 1.0
        } ?: PathWalker(PathGoal(goalX, goalY, goalZ, goalRadius)).also { walker = it }

        when (current.tick(player)) {
            PathWalker.State.WALKING -> {}
            PathWalker.State.ARRIVED -> {
                walker = null
                if (goalRadius == CLOSE_GOAL_RADIUS || target == null) return retryLater()
                goalRadius = CLOSE_GOAL_RADIUS
            }
            PathWalker.State.FAILED -> return retryLater()
        }
        return false
    }

    /** The world may still be loading or the NPC not spawned yet, so try a few times. */
    private fun retryLater(): Boolean {
        PlayerMovementController.stopWalk()
        walker = null
        if (++failedAttempts >= MAX_ATTEMPTS) return finish(false, "No way to reach $npcName")
        retryInTicks = RETRY_WALK_TICKS
        return false
    }

    private fun playerCanReach(player: net.minecraft.client.player.LocalPlayer, entity: Entity): Boolean {
        val reach = player.entityInteractionRange()
        val dx = entity.x - player.x
        val dy = entity.eyeY - player.eyeY
        val dz = entity.z - player.z
        return sqrt(dx * dx + dy * dy + dz * dz) <= reach + 0.5
    }

    private fun lookAt(player: net.minecraft.client.player.LocalPlayer, entity: Entity) {
        val eye = entity.eyePosition
        val dx = eye.x - player.x
        val dy = eye.y - player.eyeY
        val dz = eye.z - player.z
        val horiz = sqrt(dx * dx + dz * dz)
        val yaw = Math.toDegrees(atan2(-dx, dz)).toFloat()
        val pitch = Math.toDegrees(-atan2(dy, horiz.coerceAtLeast(0.001))).toFloat()
        player.setYRot(yaw)
        player.yRotO = yaw
        player.setXRot(pitch)
        player.xRotO = pitch
    }

    private fun interactWith(
        client: Minecraft,
        player: net.minecraft.client.player.LocalPlayer,
        entity: Entity,
    ): Boolean {
        val gameMode = client.gameMode ?: return false
        val result = gameMode.interact(player, entity, net.minecraft.world.phys.EntityHitResult(entity), InteractionHand.MAIN_HAND)
        return result.consumesAction()
    }

    private fun finish(success: Boolean, message: String): Boolean {
        Minecraft.getInstance().player?.let { PlayerMovementController.clearInput(it) }
        active = false
        walker = null
        lastSuccess = success
        if (!success) log.warn(message)
        else log.info(message)
        return true
    }

    fun findNpc(name: String): Entity? {
        val level = Minecraft.getInstance().level ?: return null
        val needle = ItemAnalyzer.stripColor(name).lowercase()
        val player = Minecraft.getInstance().player ?: return null

        var best: Entity? = null
        var bestDist = Double.MAX_VALUE

        for (entity in level.entitiesForRendering()) {
            if (entity == player) continue
            val labels = buildList {
                add(ItemAnalyzer.stripColor(entity.name.string))
                entity.customName?.string?.let { add(ItemAnalyzer.stripColor(it)) }
            }
            val match = labels.any { label ->
                label.equals(name, ignoreCase = true) ||
                    label.contains(needle, ignoreCase = true)
            }
            if (!match) continue

            val d = player.distanceToSqr(entity)
            if (d < bestDist) {
                bestDist = d
                best = entity
            }
        }
        return best
    }
}
