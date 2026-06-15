package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.util.CoinFormat
import kotlin.math.ln

/**
 * First / max offer % of anchor from item price + how fast similar items sell on AH.
 * Cheaper + slower sell → higher offer %; expensive + fast sell → lower offer %.
 */
object DynamicOfferCalculator {
    data class Result(
        val firstOfferPercent: Int,
        val maxOfferPercent: Int,
        val firstOffer: Double,
        val maxOffer: Double,
        val priceFactor: Double,
        val sellTimeFactor: Double,
    )

    fun compute(anchorPrice: Double, sellTimeMs: Long?): Result {
        val cfg = ConfigManager.config.lowball
        val priceT = priceFactor(anchorPrice, cfg.priceAnchorLowCoins, cfg.priceAnchorHighCoins)
        val sellT = sellTimeFactor(sellTimeMs, cfg.sellTimeFastHours, cfg.sellTimeSlowHours)
        val blend = ((priceT + sellT) / 2.0).coerceIn(0.0, 1.0)

        val firstPct = lerp(cfg.firstOfferPercentMin, cfg.firstOfferPercentMax, blend).toInt()
        var maxPct = lerp(cfg.maxOfferPercentMin, cfg.maxOfferPercentMax, blend).toInt()
        if (maxPct < firstPct) maxPct = firstPct

        val first = CoinFormat.roundTradePrice(anchorPrice * firstPct / 100.0)
        val max = CoinFormat.roundTradePrice(anchorPrice * maxPct / 100.0).coerceAtLeast(first)

        return Result(
            firstOfferPercent = firstPct,
            maxOfferPercent = maxPct,
            firstOffer = first,
            maxOffer = max,
            priceFactor = priceT,
            sellTimeFactor = sellT,
        )
    }

    fun describe(result: Result): String =
        "first ${result.firstOfferPercent}% max ${result.maxOfferPercent}% " +
            "(price ${pct(result.priceFactor)} sell ${pct(result.sellTimeFactor)})"

    private fun pct(v: Double): String = "${(v * 100).toInt()}%"

    private fun lerp(min: Int, max: Int, t: Double): Double = min + (max - min) * t

    /** 1 = cheap anchor, 0 = expensive anchor (log scale). */
    private fun priceFactor(anchor: Double, lowCoins: Long, highCoins: Long): Double {
        val low = lowCoins.toDouble().coerceAtLeast(1.0)
        val high = highCoins.toDouble().coerceAtLeast(low + 1.0)
        val logA = ln(anchor.coerceAtLeast(1.0))
        val logLow = ln(low)
        val logHigh = ln(high)
        if (logHigh <= logLow) return 0.5
        return (1.0 - ((logA - logLow) / (logHigh - logLow))).coerceIn(0.0, 1.0)
    }

    /** 0 = fast sell, 1 = slow sell (hours on AH). */
    private fun sellTimeFactor(sellTimeMs: Long?, fastHours: Double, slowHours: Double): Double {
        if (sellTimeMs == null || sellTimeMs <= 0L) return 0.5
        val hours = sellTimeMs / 3_600_000.0
        val fast = fastHours.coerceAtLeast(0.1)
        val slow = slowHours.coerceAtLeast(fast + 0.1)
        return ((hours - fast) / (slow - fast)).coerceIn(0.0, 1.0)
    }
}
