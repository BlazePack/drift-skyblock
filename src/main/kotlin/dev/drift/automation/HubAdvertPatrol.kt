package dev.drift.automation

import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import org.slf4j.LoggerFactory

/** Tracks how many adverts were sent on the current hub before switching lobbies. */
object HubAdvertPatrol {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-hub-patrol")

    private var hubNumber = 1
    private var messagesSentThisHub = 0

    fun reset() {
        hubNumber = 1
        messagesSentThisHub = 0
    }

    fun start(hub: Int) {
        hubNumber = hub.coerceIn(1, 2)
        messagesSentThisHub = 0
        log.info("Hub {} patrol — {} advert(s) before switch", hubNumber, messageQuota(hubNumber))
    }

    fun currentHub(): Int = hubNumber

    /** Call after each advert is sent. Returns true when it's time to switch hub. */
    fun onAdvertSent(): Boolean {
        messagesSentThisHub++
        val quota = messageQuota(hubNumber)
        if (messagesSentThisHub >= quota) {
            log.info("Hub {} quota met ({}/{}) — switch hub", hubNumber, messagesSentThisHub, quota)
            return true
        }
        return false
    }

    private fun messageQuota(hub: Int): Int {
        val cfg = ConfigManager.config.islandLowball
        return when (hub) {
            1 -> cfg.hubOneAdvertCount.coerceIn(1, 10)
            else -> cfg.hubTwoAdvertCount.coerceIn(1, 10)
        }
    }
}
