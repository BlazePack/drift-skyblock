package dev.drift.automation

import dev.drift.data.pricing.LowballOffer
import dev.drift.data.pricing.PriceEstimate

/** Legacy orchestrator helper — unused by `/drift lowball start`. */
object NegotiatorAgent {
    fun toLowballOffer(estimate: PriceEstimate, anchorPrice: Double, firstOffer: Double, maxOffer: Double): LowballOffer =
        LowballOffer(
            suggestedOffer = firstOffer,
            maxOffer = maxOffer,
            fairValue = anchorPrice,
            lowballPercent = pct(firstOffer, anchorPrice),
            maxNegotiatePercent = pct(maxOffer, anchorPrice),
            recommendedSellPrice = anchorPrice,
            expectedProfitAtSuggested = anchorPrice - firstOffer,
            expectedProfitAtMax = anchorPrice - maxOffer,
            confidence = estimate.confidence,
            riskTier = "REGULAR",
            aiReasoning = "",
        )

    fun negotiateLine(itemName: String, estimate: PriceEstimate, firstOffer: Double): String = ""

    fun declineLine(itemName: String, estimate: PriceEstimate): String = ""

    fun queueHoldLine(template: String): String = template.trim()

    private fun pct(offer: Double, fair: Double): Int {
        if (fair <= 0.0) return 0
        return (offer / fair * 100.0).toInt().coerceIn(0, 99)
    }
}
