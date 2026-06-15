package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.util.CoinFormat
import kotlin.math.min

/** Per-item priced row + bundle totals for negotiator / DB. */
data class SessionPricedItem(
    val details: TradeItemAttributes.ItemDetails,
    val fingerprint: String,
    val dbRowId: Long?,
    val anchorPrice: Double,
    val firstOffer: Double,
    val maxOffer: Double,
    val sellTimeMs: Long?,
    val firstOfferPercent: Int,
    val maxOfferPercent: Int,
    val marketEvidence: MarketEvidence? = null,
)

data class BundleOfferResult(
    val items: List<SessionPricedItem>,
    val totalAnchor: Double,
    val totalFirstOffer: Double,
    val totalMaxOffer: Double,
    val bundleDiscountPercent: Int,
    val sellTimeMs: Long?,
    val itemLabel: String,
) {
    fun toLowballOffer(): LowballOffer {
        val fair = totalAnchor.coerceAtLeast(1.0)
        val first = totalFirstOffer
        val max = totalMaxOffer.coerceAtLeast(first)
        return LowballOffer(
            suggestedOffer = first,
            maxOffer = max,
            fairValue = fair,
            lowballPercent = pct(first, fair),
            maxNegotiatePercent = pct(max, fair),
            recommendedSellPrice = fair * 1.05,
            expectedProfitAtSuggested = fair - first,
            expectedProfitAtMax = fair - max,
            confidence = PricingConfidence.MEDIUM,
            aiReasoning = describe(),
        )
    }

    fun describe(): String =
        "bundle ${items.size} items · first ${CoinFormat.formatPlain(totalFirstOffer)} " +
            "max ${CoinFormat.formatPlain(totalMaxOffer)} · set disc ${bundleDiscountPercent}%"

    private fun pct(offer: Double, fair: Double): Int =
        if (fair <= 0.0) 0 else (offer / fair * 100.0).toInt().coerceIn(0, 99)
}

object BundleOfferCalculator {
    fun computeFromItems(
        rows: List<SessionPricedItem>,
    ): BundleOfferResult? {
        if (rows.isEmpty()) return null
        val cfg = ConfigManager.config.islandLowball
        var sumAnchor = 0.0
        var sumFirst = 0.0
        var sumMax = 0.0
        var slowestSell: Long? = null
        for (row in rows) {
            sumAnchor += row.anchorPrice
            sumFirst += row.firstOffer
            sumMax += row.maxOffer
            val st = row.sellTimeMs
            if (st != null && (slowestSell == null || st > slowestSell)) slowestSell = st
        }
        val extraItems = (rows.size - 1).coerceAtLeast(0)
        val discountPct = if (extraItems == 0) {
            0
        } else {
            min(
                extraItems * cfg.bundleDiscountPerExtraItem,
                cfg.bundleDiscountMaxPercent,
            )
        }
        val factor = 1.0 - discountPct / 100.0
        val totalFirst = CoinFormat.roundTradePrice(sumFirst * factor)
        val totalMax = CoinFormat.roundTradePrice(sumMax * factor).coerceAtLeast(totalFirst)
        val label = when (rows.size) {
            1 -> rows.first().details.displayName
            else -> "${rows.size}-item bundle"
        }
        return BundleOfferResult(
            items = rows,
            totalAnchor = CoinFormat.roundTradePrice(sumAnchor),
            totalFirstOffer = totalFirst,
            totalMaxOffer = totalMax,
            bundleDiscountPercent = discountPct,
            sellTimeMs = slowestSell,
            itemLabel = label,
        )
    }

    fun splitPaidByAnchor(agreedTotal: Double, rows: List<SessionPricedItem>): List<Double> {
        if (rows.isEmpty()) return emptyList()
        val sumAnchor = rows.sumOf { it.anchorPrice }.coerceAtLeast(1.0)
        val raw = rows.map { agreedTotal * (it.anchorPrice / sumAnchor) }
        val rounded = raw.map { CoinFormat.roundTradePrice(it) }.toMutableList()
        val diff = CoinFormat.roundTradePrice(agreedTotal) - rounded.sum()
        if (rounded.isNotEmpty() && kotlin.math.abs(diff) > 0.01) {
            rounded[rounded.lastIndex] = CoinFormat.roundTradePrice(rounded.last() + diff)
        }
        return rounded
    }
}
