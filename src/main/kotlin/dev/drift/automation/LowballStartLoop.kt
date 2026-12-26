package dev.drift.automation

import dev.drift.automation.nav.PathGoal
import dev.drift.automation.nav.PathWalker
import dev.drift.compat.displayClientMessage
import dev.drift.config.ConfigManager
import dev.drift.config.IslandLowballSettings
import dev.drift.core.ModConstants
import dev.drift.data.pricing.IslandSessionLogDatabase
import dev.drift.hypixel.SkyBlockLocationDetector
import dev.drift.inventory.InventoryUtils
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import org.slf4j.LoggerFactory

/**
 * Lowball start flow:
 * 1. `/hub` → Hub Selector → Hub 1
 * 2. Stand still and send timed adverts. After the message quota, walk to the Hub Selector and move
 *    to the other hub; Hub 2 only if enough players are there.
 */
object LowballStartLoop {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-lowball")

    enum class Phase(val label: String) {
        IDLE("Idle"),
        WARP_HUB("Warping to hub"),
        WAIT_SETTLE("Waiting after hub warp"),
        NAVIGATE_HUB_SELECTOR("Walking to Hub Selector"),
        WAIT_HUB_MENU("Waiting for Hub Selector menu"),
        CLICK_HUB("Selecting hub"),
        WAIT_AFTER_HUB("Warping to the chosen hub"),
        WARP_SETTLE("Arriving in the hub"),
        WALK_TO_SPOT("Walking to your spot"),
        HUB_PATROL("Hub adverts"),
        ON_ISLAND("On island"),
        DONE("Done"),
    }

    @Volatile
    var phase: Phase = Phase.IDLE
        private set

    @Volatile
    var statusMessage: String = "Stopped"
        private set

    private var running = false
    private var phaseEnteredMs = 0L
    /** True after `/is` (or if lowball started already on island). */
    private var islandWarpDone = false
    private var hubFullWaiting = false
    private var hubFullRetryAtMs = 0L
    private var islandVisitLogOpen = false
    /** Hub menu target: 1 or 2. */
    private var targetHubNumber = 1
    /** True once Drift has picked a hub, so a later failure can keep advertising where it stands. */
    private var hubReached = false
    private var levelBeforeWarp: Any? = null
    private var hubMenuOpenAttempts = 0
    /** Don't walk to the Hub Selector again before this time. */
    private var stayInHubUntilMs = 0L
    private var spotWalker: PathWalker? = null

    /** After Hub 2 turned out too quiet (or a switch failed), stay put this long before looking again. */
    private const val STAY_IN_HUB_MS = 120_000L

    private const val HUB_WARP_SETTLE_MS = 3_000L
    private const val HUB_WARP_TIMEOUT_MS = 8_000L
    private const val WALK_TO_SPOT_TIMEOUT_MS = 45_000L
    /** When the island first became fully idle (no session/queue/trade GUI). */
    private var islandIdleSinceMs = 0L

    /** Empty island + nothing in flight for this long → back to hub. */
    private const val ISLAND_CLEAR_RETURN_MS = 15_000L

    /** Visitors present but nobody trading for this long → back to hub anyway. */
    private const val ISLAND_VISITOR_STALL_MS = 120_000L

    private val hubPatrolPhases = setOf(
        Phase.WARP_HUB,
        Phase.WAIT_SETTLE,
        Phase.NAVIGATE_HUB_SELECTOR,
        Phase.WAIT_HUB_MENU,
        Phase.CLICK_HUB,
        Phase.WAIT_AFTER_HUB,
        Phase.WARP_SETTLE,
        Phase.WALK_TO_SPOT,
        Phase.HUB_PATROL,
    )

    fun isRunning(): Boolean = running

    fun start() {
        if (running) {
            statusMessage = "Already running"
            return
        }
        running = true
        islandWarpDone = false
        islandIdleSinceMs = 0L
        stayInHubUntilMs = 0L
        LowballIslandTradeHandler.reset()
        IslandTradeSessionManager.reset()
        IslandVisitorTracker.reset()
        resetHubWork()
        IslandTradeRequestNudge.reset()
        when {
            SkyBlockLocationDetector.isOnPrivateIsland() -> {
                islandWarpDone = true
                IslandChatMonitor.clearIslandChatBuffer()
                enterPhase(Phase.ON_ISLAND)
                LowballIslandTradeHandler.onArrivedOnIsland()
                if (IslandVisitorTracker.visitorCount() > 0) {
                    IslandTradeRequestNudge.armAfterGuestWarp()
                }
                log.info("Lowball start loop began (already on island)")
            }
            SkyBlockLocationDetector.isInHub() -> {
                enterPhase(Phase.WAIT_SETTLE)
                log.info("Lowball start loop began (already on hub)")
            }
            else -> {
                enterPhase(Phase.WARP_HUB)
                log.info("Lowball start loop began")
            }
        }
    }

    fun stop() {
        running = false
        islandWarpDone = false
        islandIdleSinceMs = 0L
        LowballIslandTradeHandler.reset()
        IslandTradeSessionManager.reset()
        IslandVisitorTracker.reset()
        resetHubWork()
        IslandTradeRequestNudge.reset()
        phase = Phase.IDLE
        statusMessage = "Stopped"
        log.info("Lowball start loop stopped")
    }

    /** Stops walking and advertising and forgets which hub we are in. */
    private fun resetHubWork() {
        EntityNpcNavigator.reset()
        PlayerMovementController.stopWalk()
        spotWalker = null
        HubAdvertPatrol.reset()
        LowballAdvertScheduler.reset()
        hubFullWaiting = false
        hubFullRetryAtMs = 0L
        hubMenuOpenAttempts = 0
        hubReached = false
        targetHubNumber = 1
    }

    /** Hypixel could not warp to hub (SERVER_FULL) — retry selector → hub on an interval. */
    fun onHubServerFull() {
        if (!running) return
        if (phase == Phase.ON_ISLAND || phase == Phase.IDLE || phase == Phase.DONE) return
        if (targetHubNumber == 2) {
            log.info("Hub 2 is full — staying in Hub 1")
            stayInHubUntilMs = System.currentTimeMillis() + STAY_IN_HUB_MS
            takePosition(1)
            return
        }
        hubFullWaiting = true
        hubFullRetryAtMs = System.currentTimeMillis() + 30_000L
        spotWalker = null
        PlayerMovementController.stopWalk()
        LowballAdvertScheduler.reset()
        log.warn("Hub {} warp failed (SERVER_FULL) — will retry in 30s", targetHubNumber)
        statusMessage = "Hub $targetHubNumber full — retry in 30s…"
    }

    /** Someone visited your island (chat) while lowball is running on hub — warp immediately. */
    fun onVisitorJoinedIsland(visitorName: String) {
        if (!running) return
        val cfg = ConfigManager.config.islandLowball
        tryWarpToIsland(cfg, "visit:$visitorName", minVisitors = 1)
    }

    fun tick() {
        if (!running) return

        val cfg = ConfigManager.config.islandLowball
        val now = System.currentTimeMillis()

        if (hubFullWaiting && now >= hubFullRetryAtMs) {
            retryHubAfterFull()
        }

        when (phase) {
            Phase.WARP_HUB -> {
                ClientActions.runCommand(cfg.hubWarpCommand)
                statusMessage = "Step 1: sent ${cfg.hubWarpCommand}"
                enterPhase(Phase.WAIT_SETTLE)
            }

            Phase.WAIT_SETTLE -> {
                statusMessage = "Step 1: settling on hub (${cfg.hubSettleSeconds}s)…"
                if (now - phaseEnteredMs >= cfg.hubSettleSeconds * 1000L) {
                    walkToHubSelector(1)
                }
            }

            Phase.NAVIGATE_HUB_SELECTOR -> {
                statusMessage = "Step 2: walking to Hub Selector…"
                if (EntityNpcNavigator.tick()) {
                    if (EntityNpcNavigator.lastSuccess) {
                        enterPhase(Phase.WAIT_HUB_MENU)
                    } else {
                        onHubSwitchFailed("couldn't reach the Hub Selector")
                    }
                }
            }

            Phase.WAIT_HUB_MENU -> {
                statusMessage = "Step 2: waiting for hub menu…"
                if (HubMenuAutomation.isHubSelectorOpen()) {
                    hubMenuOpenAttempts = 0
                    enterPhase(Phase.CLICK_HUB)
                    return
                }
                if (now - phaseEnteredMs >= 2_000L) {
                    log.warn("Hub Selector menu not open after 2s (screen={})", screenName())
                    if (++hubMenuOpenAttempts < 3) {
                        walkToHubSelector(targetHubNumber)
                    } else {
                        hubMenuOpenAttempts = 0
                        onHubSwitchFailed("the Hub Selector menu did not open")
                    }
                }
            }

            Phase.CLICK_HUB -> {
                statusMessage = "Step 2: picking Hub $targetHubNumber…"
                pickHub(now, cfg)
            }

            Phase.WAIT_AFTER_HUB -> {
                if (hubFullWaiting) {
                    statusMessage = "Hub $targetHubNumber full — retry in ${secsUntil(hubFullRetryAtMs)}s…"
                    return
                }
                statusMessage = "Warping to Hub $targetHubNumber…"
                val level = Minecraft.getInstance().level
                val waited = now - phaseEnteredMs
                if (level != null && level !== levelBeforeWarp) {
                    // Arrived: give the new hub a moment to load around us.
                    levelBeforeWarp = level
                    enterPhase(Phase.WARP_SETTLE)
                } else if (waited >= HUB_WARP_TIMEOUT_MS) {
                    log.warn("No world change after picking Hub {} — advertising where we are", targetHubNumber)
                    takePosition(if (targetHubNumber == 2) 1 else targetHubNumber)
                }
            }

            Phase.WARP_SETTLE -> {
                if (now - phaseEnteredMs >= HUB_WARP_SETTLE_MS) takePosition(targetHubNumber)
            }

            Phase.WALK_TO_SPOT -> {
                val player = Minecraft.getInstance().player ?: return
                val state = spotWalker?.tick(player) ?: PathWalker.State.FAILED
                val timedOut = now - phaseEnteredMs >= WALK_TO_SPOT_TIMEOUT_MS
                if (state != PathWalker.State.WALKING || timedOut) {
                    if (state != PathWalker.State.ARRIVED) {
                        log.warn("Could not reach the standing spot — advertising from here")
                    }
                    startAdverts()
                }
            }

            Phase.HUB_PATROL -> {
                if (hubFullWaiting) {
                    statusMessage = "Hub $targetHubNumber full — retry in ${secsUntil(hubFullRetryAtMs)}s…"
                } else {
                    val hub = HubAdvertPatrol.currentHub()
                    when (LowballAdvertScheduler.tick()) {
                        LowballAdvertScheduler.TickResult.HUB_QUOTA_MET ->
                            if (now < stayInHubUntilMs) {
                                HubAdvertPatrol.start(hub)
                            } else {
                                LowballAdvertScheduler.reset()
                                walkToHubSelector(if (hub == 1) 2 else 1)
                            }
                        LowballAdvertScheduler.TickResult.SENT -> statusMessage = "Hub $hub advert sent"
                        LowballAdvertScheduler.TickResult.WAITING -> statusMessage = "Hub $hub — standing still, advertising"
                        LowballAdvertScheduler.TickResult.IDLE -> statusMessage = "Hub adverts idle"
                    }
                }
            }

            Phase.ON_ISLAND -> {
                if (SkyBlockLocationDetector.isOnPrivateIsland()) {
                    LowballIslandTradeHandler.onArrivedOnIsland()
                    islandVisitLogOpen = true
                    val nudgeStatus = IslandTradeRequestNudge.tick()
                    val tradeStatus = LowballIslandTradeHandler.tick()
                    val logged = LowballIslandTradeHandler.tradesLoggedCount()
                    statusMessage = tradeStatus ?: nudgeStatus ?: "On island — $logged trade(s) logged"
                    checkIslandFinished(now)
                } else if (islandVisitLogOpen) {
                    // We left the island some other way — restart the hub/advert cycle.
                    returnToHub("left_island")
                }
            }

            Phase.DONE, Phase.IDLE -> {}
        }

        tryReturnToIsland(cfg)
    }

    private fun walkToHubSelector(hubNumber: Int) {
        targetHubNumber = hubNumber
        EntityNpcNavigator.start("Hub Selector")
        enterPhase(Phase.NAVIGATE_HUB_SELECTOR)
    }

    /** Hub Selector is open: go to the target hub, or stay in Hub 1 when Hub 2 isn't worth it. */
    private fun pickHub(now: Long, cfg: IslandLowballSettings) {
        val hub = HubMenuAutomation.findHub(targetHubNumber)
        if (hub == null || (targetHubNumber == 2 && hub.players == null)) {
            // The items arrive a moment after the window opens.
            if (now - phaseEnteredMs < 3_000L) return
            if (targetHubNumber == 2) {
                stayInHubOne(now, "Hub 2 is not listed with a player count")
            } else {
                InventoryUtils.closeOpenScreen()
                onHubSwitchFailed("Hub $targetHubNumber was not in the menu")
            }
            return
        }
        if (targetHubNumber == 2) {
            val players = hub.players ?: 0
            if (players < cfg.hubTwoMinPlayers || hub.isFull) {
                stayInHubOne(now, "Hub 2 has $players/${hub.maxPlayers} players")
                return
            }
            log.info("Hub 2 has {} players — switching", players)
        }
        if (hub.alreadyHere) {
            InventoryUtils.closeOpenScreen()
            takePosition(targetHubNumber)
            return
        }
        levelBeforeWarp = Minecraft.getInstance().level
        HubMenuAutomation.click(hub)
        if (HubMenuAutomation.isHubSelectorOpen()) InventoryUtils.closeOpenScreen()
        enterPhase(Phase.WAIT_AFTER_HUB)
    }

    private fun stayInHubOne(now: Long, reason: String) {
        log.info("{} — sticking with Hub 1", reason)
        stayInHubUntilMs = now + STAY_IN_HUB_MS
        InventoryUtils.closeOpenScreen()
        takePosition(1)
    }

    /** Settle where the adverts are sent from: the player's chosen block, or right here. */
    private fun takePosition(hubNumber: Int) {
        hubReached = true
        targetHubNumber = hubNumber
        HubAdvertPatrol.start(hubNumber)
        EntityNpcNavigator.reset()
        PlayerMovementController.stopWalk()
        val spot = IslandLowballSettings.parseSpot(ConfigManager.config.islandLowball.hubStandSpot)
        if (spot == null) {
            startAdverts()
            return
        }
        val (x, y, z) = spot
        spotWalker = PathWalker(PathGoal(x + 0.5, y.toDouble(), z + 0.5, radius = 0.1))
        enterPhase(Phase.WALK_TO_SPOT)
    }

    private fun startAdverts() {
        spotWalker = null
        PlayerMovementController.stopWalk()
        LowballAdvertScheduler.start()
        enterPhase(Phase.HUB_PATROL)
    }

    /** Keep advertising in the current hub if we have one; otherwise there is nothing to do but stop. */
    private fun onHubSwitchFailed(reason: String) {
        if (hubReached) {
            log.warn("Hub switch failed ({}) — staying in Hub {}", reason, HubAdvertPatrol.currentHub())
            stayInHubUntilMs = System.currentTimeMillis() + STAY_IN_HUB_MS
            takePosition(HubAdvertPatrol.currentHub())
            return
        }
        log.warn("Lowball stopped: {}", reason)
        finish()
        statusMessage = "Stopped: $reason"
        Minecraft.getInstance().player
            ?.displayClientMessage(Component.literal("§cDrift stopped lowballing: $reason."), false)
    }

    private fun tryReturnToIsland(cfg: IslandLowballSettings) {
        tryWarpToIsland(cfg, "guest-count", minVisitors = cfg.targetVisitorCount)
    }

    /**
     * Once everything on the island is finished (no negotiation, no queued visitors, no
     * trade GUI, no pending request) head back to the hub and start advertising again.
     */
    private fun checkIslandFinished(now: Long) {
        val busy = IslandTradeSessionManager.activeSession != null ||
            IslandTradeSessionManager.queuedCount() > 0 ||
            IslandTradeCompletion.isBusy() ||
            TradeGuiAutomation.isTradeOpen() ||
            IslandChatMonitor.peekPendingTradeFrom() != null
        if (busy) {
            islandIdleSinceMs = 0L
            return
        }
        if (islandIdleSinceMs == 0L) {
            islandIdleSinceMs = now
            return
        }
        val visitors = IslandVisitorTracker.visitorCount()
        val idleFor = now - islandIdleSinceMs
        when {
            // Island empty and nothing in flight — done here, go advertise.
            visitors <= 0 && idleFor >= ISLAND_CLEAR_RETURN_MS -> returnToHub("island_clear")
            // Visitors lingering but nobody trading — don't wait forever.
            visitors > 0 && idleFor >= ISLAND_VISITOR_STALL_MS -> returnToHub("visitors_inactive")
        }
    }

    /** Island empty or session over — head back to hub and restart adverts (no chat). */
    fun requestReturnToHub(reason: String) {
        if (!running || phase != Phase.ON_ISLAND) return
        returnToHub(reason)
    }

    private fun returnToHub(reason: String) {
        if (!running) return
        if (islandVisitLogOpen) {
            IslandSessionLogDatabase.endIslandBlock(reason)
            islandVisitLogOpen = false
        }
        LowballIslandTradeHandler.onLeftIsland()
        IslandTradeCompletion.reset()
        IslandTradeSessionManager.reset()
        IslandVisitorTracker.reset()
        IslandTradeRequestNudge.reset()
        islandWarpDone = false
        islandIdleSinceMs = 0L
        statusMessage = "Island done ($reason) — heading back to hub"
        log.info("Island session over ({}) — returning to hub to advertise", reason)
        enterPhase(Phase.WARP_HUB)
    }

    private fun tryWarpToIsland(
        cfg: IslandLowballSettings,
        reason: String,
        minVisitors: Int = cfg.targetVisitorCount,
    ) {
        if (!running) return
        if (phase == Phase.ON_ISLAND) return
        if (islandWarpDone) return
        if (phase !in hubPatrolPhases && !SkyBlockLocationDetector.isInHub()) return
        if (IslandVisitorTracker.visitorCount() < minVisitors.coerceAtLeast(1)) return

        islandWarpDone = true
        IslandChatMonitor.clearIslandChatBuffer()
        resetHubWork()
        Minecraft.getInstance().player?.let { PlayerMovementController.clearInput(it) }

        ClientActions.runCommand(cfg.islandWarpCommand)
        val count = IslandVisitorTracker.visitorCount()
        statusMessage = "Step 4: $count guest(s) — sent ${cfg.islandWarpCommand}"
        log.info(
            "Guest warp ({}) — {}/{} visitor(s), sent {}",
            reason,
            count,
            minVisitors,
            cfg.islandWarpCommand,
        )
        enterPhase(Phase.ON_ISLAND)
        IslandTradeRequestNudge.armAfterGuestWarp()
        LowballIslandTradeHandler.onArrivedOnIsland()
    }

    private fun screenName(): String =
        Minecraft.getInstance().gui.screen()?.javaClass?.simpleName ?: "null"

    private fun finish() {
        running = false
        resetHubWork()
        phase = Phase.IDLE
    }

    private fun retryHubAfterFull() {
        hubFullWaiting = false
        log.info("Retrying Hub {} after SERVER_FULL", targetHubNumber)
        walkToHubSelector(targetHubNumber)
    }

    private fun secsUntil(atMs: Long): Long =
        ((atMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)

    private fun enterPhase(next: Phase) {
        phase = next
        phaseEnteredMs = System.currentTimeMillis()
        if (next == Phase.HUB_PATROL) {
            hubFullWaiting = false
        }
        if (next != Phase.IDLE) {
            statusMessage = next.label
        }
    }
}
