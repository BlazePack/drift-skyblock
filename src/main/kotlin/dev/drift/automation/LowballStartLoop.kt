package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.config.IslandLowballSettings
import dev.drift.core.ModConstants
import dev.drift.data.pricing.IslandSessionLogDatabase
import dev.drift.hypixel.SkyBlockLocationDetector
import dev.drift.inventory.InventoryUtils
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

/**
 * Lowball start flow:
 * 1. `/hub` → Hub Selector → Hub 1 or 2
 * 2. Waypoint patrol + timed adverts; switch hub after message quota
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
        WAIT_AFTER_HUB("Waiting after hub warp"),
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
    private var hubMenuClickAttempts = 0
    /** True after `/is` (or if lowball started already on island). */
    private var islandWarpDone = false
    private var hubFullWaiting = false
    private var hubFullRetryAtMs = 0L
    private var islandVisitLogOpen = false
    /** Hub menu target: 1 or 2. */
    private var targetHubNumber = 1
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
        Phase.HUB_PATROL,
    )

    fun isRunning(): Boolean = running

    fun start() {
        if (running) {
            statusMessage = "Already running"
            return
        }
        running = true
        hubMenuClickAttempts = 0
        islandWarpDone = false
        hubFullWaiting = false
        hubFullRetryAtMs = 0L
        islandIdleSinceMs = 0L
        targetHubNumber = 1
        LowballIslandTradeHandler.reset()
        IslandTradeSessionManager.reset()
        IslandVisitorTracker.reset()
        EntityNpcNavigator.reset()
        HubWaypointPath.reset()
        HubAdvertPatrol.reset()
        LowballAdvertScheduler.reset()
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
        hubFullWaiting = false
        hubFullRetryAtMs = 0L
        islandIdleSinceMs = 0L
        LowballIslandTradeHandler.reset()
        IslandTradeSessionManager.reset()
        IslandVisitorTracker.reset()
        EntityNpcNavigator.reset()
        HubWaypointPath.reset()
        HubAdvertPatrol.reset()
        LowballAdvertScheduler.reset()
        IslandTradeRequestNudge.reset()
        phase = Phase.IDLE
        statusMessage = "Stopped"
        log.info("Lowball start loop stopped")
    }

    /** Hypixel could not warp to hub (SERVER_FULL) — retry selector → hub on an interval. */
    fun onHubServerFull() {
        if (!running) return
        if (phase == Phase.ON_ISLAND || phase == Phase.IDLE || phase == Phase.DONE) return
        hubFullWaiting = true
        hubFullRetryAtMs = System.currentTimeMillis() + 30_000L
        HubWaypointPath.setMovementPaused(true)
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
                    EntityNpcNavigator.start("Hub Selector")
                    enterPhase(Phase.NAVIGATE_HUB_SELECTOR)
                }
            }

            Phase.NAVIGATE_HUB_SELECTOR -> {
                statusMessage = "Step 2: walking to Hub Selector…"
                if (EntityNpcNavigator.tick()) {
                    if (EntityNpcNavigator.lastSuccess) {
                        enterPhase(Phase.WAIT_HUB_MENU)
                    } else {
                        statusMessage = "Step 2: failed to reach Hub Selector (see log)"
                        enterPhase(Phase.DONE)
                        finish()
                    }
                }
            }

            Phase.WAIT_HUB_MENU -> {
                statusMessage = "Step 2: waiting for hub menu…"
                if (HubMenuAutomation.isChestMenuOpen()) {
                    enterPhase(Phase.CLICK_HUB)
                    return
                }
                if (now - phaseEnteredMs >= 2_000L) {
                    statusMessage = "Step 2: hub menu did not open (see log)"
                    log.warn("Hub Selector menu not open after 2s (screen={})", screenName())
                    enterPhase(Phase.DONE)
                    finish()
                }
            }

            Phase.CLICK_HUB -> {
                statusMessage = "Step 2: clicking Hub $targetHubNumber…"
                if (HubMenuAutomation.clickHub(targetHubNumber)) {
                    if (HubMenuAutomation.isChestMenuOpen()) {
                        InventoryUtils.closeOpenScreen()
                    }
                    statusMessage = "Step 2: Hub $targetHubNumber selected — patrol in 3s"
                    enterPhase(Phase.WAIT_AFTER_HUB)
                    return
                }
                hubMenuClickAttempts++
                if (hubMenuClickAttempts >= 20 || now - phaseEnteredMs >= 3_000L) {
                    statusMessage = "Step 2: could not click Hub $targetHubNumber (see log)"
                    log.warn("Failed to click Hub {} after {} attempts", targetHubNumber, hubMenuClickAttempts)
                    enterPhase(Phase.DONE)
                    finish()
                }
            }

            Phase.WAIT_AFTER_HUB -> {
                if (hubFullWaiting) {
                    statusMessage = "Hub $targetHubNumber full — retry in ${secsUntil(hubFullRetryAtMs)}s…"
                    return
                }
                statusMessage = "Hub $targetHubNumber — starting path in 3s…"
                if (now - phaseEnteredMs >= 3_000L) {
                    HubWaypointPath.start()
                    LowballAdvertScheduler.startPatrol()
                    HubAdvertPatrol.start(targetHubNumber)
                    enterPhase(Phase.HUB_PATROL)
                }
            }

            Phase.HUB_PATROL -> {
                if (!hubFullWaiting) {
                    HubWaypointPath.tick()
                    when (LowballAdvertScheduler.tick()) {
                        LowballAdvertScheduler.TickResult.NEED_HUB_SWITCH -> {
                            HubWaypointPath.reset()
                            LowballAdvertScheduler.reset()
                            targetHubNumber = if (targetHubNumber == 1) 2 else 1
                            hubMenuClickAttempts = 0
                            EntityNpcNavigator.start("Hub Selector")
                            enterPhase(Phase.NAVIGATE_HUB_SELECTOR)
                            statusMessage = "Switching to Hub $targetHubNumber…"
                        }
                        LowballAdvertScheduler.TickResult.SENT -> {
                            val hub = HubAdvertPatrol.currentHub()
                            statusMessage = "Hub $hub advert sent"
                        }
                        LowballAdvertScheduler.TickResult.WAITING -> {
                            statusMessage = when {
                                LowballAdvertScheduler.isPausedForSend() ->
                                    "Hub ${HubAdvertPatrol.currentHub()} — sending advert…"
                                else ->
                                    "Hub ${HubAdvertPatrol.currentHub()} — waypoint patrol"
                            }
                        }
                        LowballAdvertScheduler.TickResult.IDLE -> {
                            statusMessage = "Hub patrol idle"
                        }
                    }
                } else {
                    statusMessage = "Hub $targetHubNumber full — retry in ${secsUntil(hubFullRetryAtMs)}s…"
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
        hubMenuClickAttempts = 0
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
        EntityNpcNavigator.reset()
        HubWaypointPath.reset()
        HubAdvertPatrol.reset()
        LowballAdvertScheduler.reset()
        PlayerMovementController.stopWalk()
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
        HubWaypointPath.reset()
        HubAdvertPatrol.reset()
        LowballAdvertScheduler.reset()
        phase = Phase.IDLE
    }

    private fun retryHubAfterFull() {
        hubFullWaiting = false
        hubMenuClickAttempts = 0
        EntityNpcNavigator.reset()
        HubWaypointPath.setMovementPaused(true)
        EntityNpcNavigator.start("Hub Selector")
        enterPhase(Phase.NAVIGATE_HUB_SELECTOR)
        statusMessage = "Hub $targetHubNumber full — walking to Hub Selector to retry…"
        log.info("Retrying Hub {} after SERVER_FULL", targetHubNumber)
    }

    private fun secsUntil(atMs: Long): Long =
        ((atMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)

    private fun enterPhase(next: Phase) {
        phase = next
        phaseEnteredMs = System.currentTimeMillis()
        if (next == Phase.CLICK_HUB) {
            hubMenuClickAttempts = 0
        }
        if (next == Phase.HUB_PATROL) {
            hubFullWaiting = false
        }
        if (next != Phase.IDLE) {
            statusMessage = next.label
        }
    }
}
