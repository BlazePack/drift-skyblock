package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.data.api.CoflSkyApi
import dev.drift.util.CoinFormat

/**
 * Drops accidental typo BIN/sold listings (e.g. 100k when the market cluster is ~120M).
 *
 * Safety rules learned from the Starfall Seasoning incident (manipulated 95M lbin vs 2M real market):
 * - Reference price is the POOL MEDIAN only. Community lowest BIN must never raise the reference,
 *   because a manipulated/withheld lbin (e.g. 95M when the item sells for 2M) would make the entire
 *   real market look like "typos" and leave only inflated listings.
 * - Majority guard: if filtering would remove more than [MAX_REMOVED_FRACTION] of the pool, the
 *   "outliers" ARE the market — skip filtering entirely.
 */
object CompPriceOutlierFilter {
    /** Never remove more than this fraction of a pool — a third of the market is not typos. */
    const val MAX_REMOVED_FRACTION = 0.30

    data class Result(
        val kept: List<CoflSkyApi.CoflAuction>,
        val removedPrices: List<Double>,
        val referencePrice: Double?,
    ) {
        val removedCount: Int get() = removedPrices.size
    }

    data class PoolsFiltered(
        val active: List<CoflSkyApi.CoflAuction>,
        val sold: List<CoflSkyApi.CoflAuction>,
        val removedPrices: List<Double>,
        val referencePrice: Double?,
    )

    fun filterPools(
        active: List<CoflSkyApi.CoflAuction>,
        sold: List<CoflSkyApi.CoflAuction>,
        communityLowestBin: Double?,
    ): PoolsFiltered {
        val cfg = ConfigManager.config.lowball
        val combined = (active + sold).map { it.price }.filter { it > 0.0 }
        // Median of the combined pool is the market. Community lbin intentionally ignored —
        // it is manipulable and must never raise the typo floor above the real cluster.
        val ref = medianOf(combined)
        val ratioFloor = cfg.compOutlierMinMedianRatio.coerceIn(0.02, 0.5)
        val minSamples = cfg.compOutlierMinSamples.coerceIn(2, 20)
        val activeResult = filterPool(active, ref, ratioFloor, minSamples)
        val soldResult = filterPool(sold, ref, ratioFloor, minSamples)
        return PoolsFiltered(
            active = activeResult.kept,
            sold = soldResult.kept,
            removedPrices = activeResult.removedPrices + soldResult.removedPrices,
            referencePrice = ref,
        )
    }

    fun filterPool(
        pool: List<CoflSkyApi.CoflAuction>,
        referencePrice: Double?,
    ): Result {
        val cfg = ConfigManager.config.lowball
        return filterPool(
            pool,
            referencePrice,
            cfg.compOutlierMinMedianRatio.coerceIn(0.02, 0.5),
            cfg.compOutlierMinSamples.coerceIn(2, 20),
        )
    }

    /** Pure core — no config access, used directly by tests. */
    fun filterPool(
        pool: List<CoflSkyApi.CoflAuction>,
        referencePrice: Double?,
        ratioFloor: Double,
        minSamples: Int,
    ): Result {
        if (pool.isEmpty()) return Result(pool, emptyList(), referencePrice)
        if (pool.size < minSamples) return Result(pool, emptyList(), referencePrice)

        val ref = referencePrice ?: medianOf(pool.map { it.price }) ?: return Result(pool, emptyList(), null)
        if (ref <= 0.0) return Result(pool, emptyList(), ref)

        val priceFloor = ref * ratioFloor.coerceIn(0.02, 0.5)

        val kept = mutableListOf<CoflSkyApi.CoflAuction>()
        val removed = mutableListOf<Double>()
        for (auction in pool) {
            if (auction.price < priceFloor) {
                removed += auction.price
            } else {
                kept += auction
            }
        }

        if (kept.isEmpty()) return Result(pool, emptyList(), ref)
        // Majority guard: if we'd throw away a big chunk of the pool, the reference is wrong —
        // the cheap cluster IS the market (manipulated lbin / event price drop). Keep everything.
        if (removed.size.toDouble() / pool.size > MAX_REMOVED_FRACTION) {
            return Result(pool, emptyList(), ref)
        }
        return Result(kept, removed, ref)
    }

    fun formatRemovedLine(removed: List<Double>): String? {
        if (removed.isEmpty()) return null
        val sorted = removed.sorted()
        val preview = sorted.take(6).joinToString(", ") { CoinFormat.formatPlain(it) }
        val suffix = if (sorted.size > 6) " … ${CoinFormat.formatPlain(sorted.last())}" else ""
        return "§8Filtered ${removed.size} typo listing(s): $preview$suffix"
    }

    fun medianOf(prices: List<Double>): Double? {
        val sorted = prices.filter { it > 0.0 }.sorted()
        if (sorted.isEmpty()) return null
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }
}
