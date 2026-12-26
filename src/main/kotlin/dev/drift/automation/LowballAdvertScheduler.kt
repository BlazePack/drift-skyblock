package dev.drift.automation

import dev.drift.core.ModConstants
import org.slf4j.LoggerFactory
import kotlin.random.Random

/** Hub advert timing: first send 3s after taking position in a hub, then every 8–12s. Never moves the player. */
object LowballAdvertScheduler {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-lowball-advert")

    enum class TickResult {
        IDLE,
        WAITING,
        SENT,
        /** Sent, and that was the last one planned for this hub. Keeps running until [reset]. */
        HUB_QUOTA_MET,
    }

    private const val FIRST_DELAY_MS = 3_000L
    private const val MIN_INTERVAL_MS = 8_000L
    private const val MAX_INTERVAL_MS = 12_000L

    private var active = false
    private var nextSendAtMs = 0L

    @Volatile
    private var lastAdvertSentAtMs = 0L

    fun start() {
        active = true
        nextSendAtMs = System.currentTimeMillis() + FIRST_DELAY_MS
        log.info("Advert scheduler started (first send in {}s)", FIRST_DELAY_MS / 1000)
    }

    fun reset() {
        active = false
    }

    fun wasRecentAdvertSend(withinMs: Long = 20_000L): Boolean {
        val sent = lastAdvertSentAtMs
        return sent > 0L && System.currentTimeMillis() - sent <= withinMs
    }

    fun onDuplicateRejected() {
        if (wasRecentAdvertSend()) log.warn("Hub advert rejected as duplicate — the next one is worded differently")
    }

    fun tick(): TickResult {
        if (!active) return TickResult.IDLE
        val now = System.currentTimeMillis()
        if (now < nextSendAtMs) return TickResult.WAITING
        nextSendAtMs = now + Random.nextLong(MIN_INTERVAL_MS, MAX_INTERVAL_MS + 1)

        val purse = HubPurseReader.readPurse()
        if (purse == null) {
            log.warn("Skipping hub advert — purse not found on scoreboard")
            return TickResult.WAITING
        }
        ClientActions.sendChat(LowballAdvertMessages.nextLine(purse))
        lastAdvertSentAtMs = now
        return if (HubAdvertPatrol.onAdvertSent()) TickResult.HUB_QUOTA_MET else TickResult.SENT
    }
}
