package dev.drift.data.pricing

enum class PriceSource {
    BAZAAR_INSTANT_BUY,
    BAZAAR_INSTANT_SELL,
    AUCTION_LOWEST_BIN,
    AI_VECTOR,
    UNKNOWN,
}

enum class PricingBlockReason {
    NONE,
    BAZAAR_ITEM,
    NO_AH_DATA,
    SOULBOUND,
    NO_ITEM_ID,
    AI_UNAVAILABLE,
    BELOW_MIN_VALUE,
}

enum class PricingConfidence {
    HIGH,
    MEDIUM,
    LOW,
    UNKNOWN,
}

data class PriceEstimate(
    val fairValue: Double,
    val source: PriceSource,
    val confidence: PricingConfidence,
    val internalId: String?,
    val notes: List<String> = emptyList(),
    val anchorPrice: Double = fairValue,
    val weeklyAvgPrice: Double? = null,
    val avgStock24h: Double? = null,
    val snapshotPoints7d: Int = 0,
    val blockReason: PricingBlockReason = PricingBlockReason.NONE,
    val ahCompCount: Int = 0,
    val ahCompLow: Double? = null,
    val ahCompHigh: Double? = null,
) {
    val isActionable: Boolean
        get() = blockReason == PricingBlockReason.NONE &&
            confidence != PricingConfidence.UNKNOWN &&
            fairValue > 0.0
}

data class LowballOffer(
    val suggestedOffer: Double,
    val maxOffer: Double,
    val fairValue: Double,
    val lowballPercent: Int,
    val maxNegotiatePercent: Int,
    val recommendedSellPrice: Double = fairValue,
    val expectedProfitAtSuggested: Double,
    val expectedProfitAtMax: Double,
    val confidence: PricingConfidence,
    val riskTier: String = "REGULAR",
    val reasonFlags: List<String> = emptyList(),
    val aiReasoning: String = "",
) {
    val profitMarginSuggested: Double
        get() = if (fairValue <= 0.0) 0.0 else (fairValue - suggestedOffer) / fairValue * 100.0
}

data class AnalyzedItem(
    val displayName: String,
    val cleanName: String,
    val internalId: String?,
    val dungeonStars: Int,
    val reforge: String?,
    val isSoulbound: Boolean,
    val isCoins: Boolean,
    val modifierFlags: List<String>,
    val stackSize: Int,
)
