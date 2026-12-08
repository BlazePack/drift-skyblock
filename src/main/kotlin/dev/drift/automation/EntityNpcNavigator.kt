package dev.drift.automation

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
 * Island navigation graphs (A*, node tags) are a possible future improvement.
 * Drift does not ship hub graph data yet, so step 2 uses **live entity pursuit** toward
 * the NPC (or a wiki fallback position near village portal: -9, 70, -67).
 */
object EntityNpcNavigator {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-npc-nav")

    /** Hypixel wiki coords for [Hub Selector](https://hypixel-skyblock.fandom.com/wiki/Hub_Selector). */
    val HUB_SELECTOR_FALLBACK = BlockPos(-9, 70, -67)

    /** Horizontal blocks — must be close on the ground plane before interact. */
    private const val INTERACT_RANGE_HORIZONTAL = 2.2
    private const val MAX_NAV_MS = 45_000L
    private const val RETRY_INTERACT_TICKS = 8

    private var active = false
    private var npcName = ""
    private var startedAtMs = 0L
    private var interactCooldown = 0
    private var usedFallback = false

    @Volatile
    var lastSuccess: Boolean = false
        private set

    fun start(npcName: String) {
        this.npcName = npcName
        active = true
        startedAtMs = System.currentTimeMillis()
        interactCooldown = 0
        usedFallback = false
        lastSuccess = false
        log.info("Navigating to NPC '{}'", npcName)
    }

    fun isActive(): Boolean = active

    fun reset() {
        if (active) {
            Minecraft.getInstance().player?.let { PlayerMovementController.clearInput(it) }
        }
        active = false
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
        val (goalX, goalZ) = if (target != null) {
            usedFallback = false
            target.x to target.z
        } else {
            if (!usedFallback) {
                usedFallback = true
                log.info("NPC '{}' not visible yet — walking to fallback {}", npcName, HUB_SELECTOR_FALLBACK)
            }
            HUB_SELECTOR_FALLBACK.x + 0.5 to HUB_SELECTOR_FALLBACK.z + 0.5
        }

        val dist = PlayerMovementController.horizontalDistance(player.x, player.z, goalX, goalZ)

        if (target != null && dist <= INTERACT_RANGE_HORIZONTAL && playerCanReach(player, target)) {
            PlayerMovementController.clearInput(player)
            lookAt(player, target)
            if (interactCooldown <= 0) {
                interactCooldown = RETRY_INTERACT_TICKS
                val ok = interactWith(client, player, target)
                log.info("Interacted with {} ({})", npcName, if (ok) "ok" else "no result")
                return finish(true, "Reached $npcName")
            }
            interactCooldown--
            return false
        }

        PlayerMovementController.steerToward(player, goalX, goalZ)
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
