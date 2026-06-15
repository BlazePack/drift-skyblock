package dev.drift.data.api

import com.google.gson.reflect.TypeToken
import dev.drift.util.HttpFetch

/**
 * Community lowest-BIN map keyed by NEU internal item id.
 * Hypixel lowest-BIN price source.
 */
object LowestBinApi {
    private const val URL = "https://api.eliteskyblock.com/resources/auctions/neu"

    @Volatile
    private var lowestBins: Map<String, Long> = emptyMap()

    @Volatile
    private var lastFetchMs: Long = 0L

    private const val REFRESH_MS = 120_000L

    fun refreshIfStale(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFetchMs < REFRESH_MS) return
        val json = HttpFetch.get(URL) ?: return
        val type = object : TypeToken<Map<String, Long>>() {}.type
        val parsed: Map<String, Long> = com.google.gson.Gson().fromJson(json, type)
        lowestBins = parsed
        lastFetchMs = now
    }

    fun lowestBin(internalId: String): Long? {
        val value = lowestBins[internalId.uppercase()] ?: return null
        return if (value <= 0L) null else value
    }

    fun isLoaded(): Boolean = lowestBins.isNotEmpty()

    fun itemCount(): Int = lowestBins.size
}
