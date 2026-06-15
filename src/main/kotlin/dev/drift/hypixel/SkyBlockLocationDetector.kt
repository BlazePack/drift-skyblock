package dev.drift.hypixel

import dev.drift.automation.IslandGuestScanner
import dev.drift.automation.IslandVisitorTracker
import dev.drift.automation.LowballStartLoop
import dev.drift.core.ModConstants
import org.slf4j.LoggerFactory

/** Detects hub vs private island from the SkyBlock scoreboard. */
object SkyBlockLocationDetector {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-location")

    enum class LocationKind(val label: String) {
        UNKNOWN("Unknown"),
        HUB("Hub"),
        PRIVATE_ISLAND("Private Island"),
        ELSEWHERE("Elsewhere"),
    }

    var current: LocationKind = LocationKind.UNKNOWN
        private set

    private var lastResyncClientTick = 0L
    private const val ISLAND_RESYNC_INTERVAL_TICKS = 40L

    fun tick(clientTick: Long) {
        if (!SkyBlockDetector.inSkyBlock) {
            if (current != LocationKind.UNKNOWN) {
                onLocationChanged(current, LocationKind.UNKNOWN)
            }
            current = LocationKind.UNKNOWN
            return
        }

        val detected = detectLocation()
        if (detected != current) {
            onLocationChanged(current, detected)
            current = detected
        } else if (LowballStartLoop.isRunning() && detected == LocationKind.PRIVATE_ISLAND) {
            if (clientTick - lastResyncClientTick >= ISLAND_RESYNC_INTERVAL_TICKS) {
                resyncIslandGuests("periodic")
                lastResyncClientTick = clientTick
            }
        }
    }

    fun isOnPrivateIsland(): Boolean = current == LocationKind.PRIVATE_ISLAND

    fun isInHub(): Boolean = current == LocationKind.HUB

    private fun detectLocation(): LocationKind {
        val text = SkyBlockScoreboard.sidebarTextLowercase()
        if (text.isBlank()) return LocationKind.UNKNOWN

        if (isPrivateIslandArea(text)) return LocationKind.PRIVATE_ISLAND
        if (isHubArea(text)) return LocationKind.HUB

        return LocationKind.ELSEWHERE
    }

    private fun isPrivateIslandArea(text: String): Boolean =
        text.contains("private island") ||
            text.contains("your island") ||
            text.contains("builder's island") ||
            text.contains("builders island")

    private fun isHubArea(text: String): Boolean =
        text.contains(" hub") ||
            text.contains("hub ") ||
            text.endsWith("hub") ||
            text.contains("⏣ hub")

    private fun onLocationChanged(from: LocationKind, to: LocationKind) {
        log.debug("SkyBlock location {} → {}", from.label, to.label)
        if (!LowballStartLoop.isRunning()) return

        when (to) {
            LocationKind.PRIVATE_ISLAND -> {
                lastResyncClientTick = 0L
                resyncIslandGuests("arrived-island")
            }
            LocationKind.HUB -> {
                if (from == LocationKind.PRIVATE_ISLAND) {
                    log.info("Guest tracking: at hub — using chat visit/leave (island scan paused)")
                }
            }
            LocationKind.UNKNOWN, LocationKind.ELSEWHERE -> {
                if (from == LocationKind.PRIVATE_ISLAND) {
                    log.info("Guest tracking: left private island — using chat visit/leave")
                }
            }
        }
    }

    private fun resyncIslandGuests(reason: String) {
        val guests = IslandGuestScanner.scanPlayersOnIsland()
        IslandVisitorTracker.replaceVisitors(guests)
        log.debug("Guest resync ({}) — {} player(s) on island", reason, guests.size)
    }
}
