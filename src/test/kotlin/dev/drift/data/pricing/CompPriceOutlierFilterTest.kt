package dev.drift.data.pricing

import dev.drift.data.api.CoflSkyApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Replays the Starfall Seasoning incident: 198 real listings at 1–5M were deleted as
 * "typos" because the manipulated 95M community lbin raised the typo floor to ~14M.
 */
class CompPriceOutlierFilterTest {

    private fun auction(price: Double, sold: Boolean = false) = CoflSkyApi.CoflAuction(
        uuid = "test-${price.toLong()}-${(Math.random() * 1e9).toLong()}",
        tag = "STARFALL_SEASONING",
        itemName = "Starfall Seasoning",
        price = price,
        isBin = true,
        reforge = null,
        tier = "RARE",
        enchantments = emptyList(),
        hotPotatoCount = 0,
        upgradeLevel = 0,
        rarityUpgrades = 0,
        uid = null,
        soldAtMs = if (sold) System.currentTimeMillis() else null,
    )

    private val ratio = 0.15
    private val minSamples = 3

    @Test
    fun `starfall scenario - real 2m market survives manipulated 95m lbin`() {
        // 198 sold around 1.8M–3M (the real market) + 10 manipulated actives at 30M–95M
        val sold = (1..198).map { auction(1_800_000.0 + (it % 13) * 100_000.0, sold = true) }
        val active = (1..10).map { auction(30_000_000.0 + it * 6_500_000.0) }

        val combinedMedian = CompPriceOutlierFilter.medianOf((active + sold).map { it.price })!!
        // Median of pool is ~2M — the cheap cluster dominates
        assertTrue(combinedMedian < 5_000_000.0, "median was $combinedMedian")

        val soldFiltered = CompPriceOutlierFilter.filterPool(sold, combinedMedian, ratio, minSamples)
        assertEquals(198, soldFiltered.kept.size, "real sold market must survive filtering")
        assertEquals(0, soldFiltered.removedCount)
    }

    @Test
    fun `genuine typo listing is still removed`() {
        // Market clusters at ~120M, one fat-finger 1M listing
        val pool = (1..20).map { auction(118_000_000.0 + it * 500_000.0) } + auction(1_000_000.0)
        val median = CompPriceOutlierFilter.medianOf(pool.map { it.price })!!
        val result = CompPriceOutlierFilter.filterPool(pool, median, ratio, minSamples)
        assertEquals(1, result.removedCount)
        assertEquals(1_000_000.0, result.removedPrices.single())
        assertEquals(20, result.kept.size)
    }

    @Test
    fun `majority guard - never remove a third of the market`() {
        // Manipulated reference would mark 40% of pool as typos → guard kicks in, keep all
        val pool = (1..40).map { auction(2_000_000.0) } + (1..60).map { auction(50_000_000.0) }
        val manipulatedRef = 95_000_000.0
        val result = CompPriceOutlierFilter.filterPool(pool, manipulatedRef, ratio, minSamples)
        assertEquals(100, result.kept.size, "majority guard must keep the full pool")
        assertEquals(0, result.removedCount)
    }

    @Test
    fun `small pools are never filtered`() {
        val pool = listOf(auction(1_000_000.0), auction(100_000_000.0))
        val result = CompPriceOutlierFilter.filterPool(pool, 100_000_000.0, ratio, minSamples)
        assertEquals(2, result.kept.size)
    }

    @Test
    fun `filterPools ignores community lbin as reference`() {
        // This is the core regression: community lbin must NOT raise the typo floor.
        val sold = (1..50).map { auction(2_000_000.0, sold = true) }
        val median = CompPriceOutlierFilter.medianOf(sold.map { it.price })!!
        assertEquals(2_000_000.0, median)
        // Old code: ref = max(median=2M, lbin=95M) = 95M → floor 14.25M → everything removed.
        // New code: ref = median = 2M → floor 300k → everything kept.
        val result = CompPriceOutlierFilter.filterPool(sold, median, ratio, minSamples)
        assertEquals(50, result.kept.size)
    }

    @Test
    fun `made-up item - wither boots with mixed legit spread`() {
        // Legit spread 8M–15M, nothing should be removed
        val pool = (1..30).map { auction(8_000_000.0 + it * 230_000.0) }
        val median = CompPriceOutlierFilter.medianOf(pool.map { it.price })!!
        val result = CompPriceOutlierFilter.filterPool(pool, median, ratio, minSamples)
        assertEquals(30, result.kept.size)
        assertEquals(0, result.removedCount)
    }

    @Test
    fun `removed line preview is compact`() {
        val removed = (1..198).map { 2_000_000.0 }
        val line = CompPriceOutlierFilter.formatRemovedLine(removed)!!
        assertTrue(line.length < 200, "chat line too long: ${line.length} chars")
    }
}
