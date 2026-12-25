package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import dev.drift.util.backgroundWorker
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

/**
 * After warping to the island because a guest arrived, nudge visitors who have not sent a trade request.
 */
object IslandTradeRequestNudge {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-trade-nudge")
    private val executor = backgroundWorker("drift-trade-nudge")

    private var armed = false
    private var armedAtMs = 0L
    private val targets = linkedSetOf<String>()
    private val tradeRequested = mutableSetOf<String>()
    private val nudged = mutableSetOf<String>()
    private val nudgeInFlight = mutableSetOf<String>()

    fun shutDown() {
        reset()
        executor.shutdownNow()
    }

    fun reset() {
        armed = false
        armedAtMs = 0L
        targets.clear()
        tradeRequested.clear()
        nudged.clear()
        nudgeInFlight.clear()
    }

    /** Call when guest target triggers `/is` from hub. */
    fun armAfterGuestWarp() {
        val visitors = IslandVisitorTracker.allVisitors()
        if (visitors.isEmpty()) return
        armed = true
        armedAtMs = System.currentTimeMillis()
        targets.clear()
        targets.addAll(visitors)
        tradeRequested.clear()
        nudged.clear()
        nudgeInFlight.clear()
        IslandChatMonitor.clearIslandChatBuffer()
        log.info("Trade nudge armed for {} visitor(s): {}", targets.size, targets.joinToString())
    }

    fun onTradeRequestFrom(playerName: String) {
        val name = PlayerNameSanitizer.sanitize(playerName) ?: return
        tradeRequested.add(name)
    }

    fun onTradeOpened() {
        armed = false
    }

    fun tick(): String? {
        if (!armed || !LowballStartLoop.isRunning()) return null
        if (TradeGuiAutomation.isTradeOpen()) {
            armed = false
            return null
        }
        if (IslandChatMonitor.peekPendingTradeFrom() != null) {
            return "Trade request received…"
        }

        val cfg = ConfigManager.config.islandLowball
        val delayMs = cfg.tradeRequestNudgeDelayMs.coerceIn(3_000L, 60_000L)
        val elapsed = System.currentTimeMillis() - armedAtMs
        if (elapsed < delayMs) {
            val sec = ((delayMs - elapsed) / 1000L).coerceAtLeast(0L)
            return "Waiting for trade… nudge in ${sec}s"
        }

        val stillOnIsland = IslandVisitorTracker.allVisitors().map { it.lowercase() }.toSet()
        val pending = targets.filter { name ->
            name.lowercase() in stillOnIsland &&
                !tradeRequested.any { it.equals(name, ignoreCase = true) } &&
                !nudged.any { it.equals(name, ignoreCase = true) } &&
                !nudgeInFlight.any { it.equals(name, ignoreCase = true) }
        }
        if (pending.isEmpty()) {
            armed = false
            return null
        }

        for (name in pending) {
            nudgeInFlight.add(name)
            sendNudgeAsync(name)
        }
        return "Asking ${pending.joinToString()} to send trade…"
    }

    private fun sendNudgeAsync(visitorName: String) {
        executor.execute {
            try {
                val line = buildNudgeLine(visitorName)
                if (line.isBlank()) return@execute
                Minecraft.getInstance().execute {
                    ClientActions.sendChat(PlayerFacingChat.publicLine(line))
                    nudged.add(visitorName)
                    log.info("Trade nudge sent for {}", visitorName)
                }
            } catch (e: Exception) {
                log.warn("Trade nudge failed for {}", visitorName, e)
            } finally {
                nudgeInFlight.remove(visitorName)
            }
        }
    }

    private fun buildNudgeLine(visitorName: String): String =
        TradeRequestNudgeLines.build(visitorName)
}
