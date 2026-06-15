package dev.drift.config

import dev.drift.data.pricing.LowballExcludeList

data class LowballSettings(
    var lowballPercent: Int = 75,
    var maxNegotiatePercent: Int = 85,
    var showHeldItemPanel: Boolean = false,
    var showSessionHud: Boolean = true,
    var notableEnchantMinCoins: Long = 1_000_000L,
    var fullyAutomaticModeEnabled: Boolean = false,
    var automaticModeTestingOverride: Boolean = false,
    var sellingStrategy: String = "BALANCED_SALE",
    var buyingStrategy: String = "MODERATE_LOWBALL",
    var historicalWindowDays: Int = 7,
    /** Nth lowest price among top-3 same-star comps (1–3); default 3rd. */
    var anchorPriceRank: Int = 3,
    /** Drop comps priced below this fraction of market reference (typo BINs). */
    var compOutlierMinMedianRatio: Double = 0.30,
    /** Need at least this many same-star listings before typo filtering runs. */
    var compOutlierMinSamples: Int = 3,
    /** Min attribute match % to include a comp (recomb/star mismatches score much lower). */
    var compMinAttributeMatchPercent: Int = 92,
    /** Bazaar-valued attrs below this % of total item value are excluded from match %. */
    var compAttributeMinValueSharePercent: Int = 10,
    /** Dynamic offer: first-offer % range (cheap/slow → max, expensive/fast → min). */
    var firstOfferPercentMin: Int = 55,
    var firstOfferPercentMax: Int = 72,
    var maxOfferPercentMin: Int = 65,
    var maxOfferPercentMax: Int = 82,
    /** Log-scale anchor bounds for price factor (coins). */
    var priceAnchorLowCoins: Long = 5_000_000L,
    var priceAnchorHighCoins: Long = 150_000_000L,
    /** Sell-time factor: fast vs slow comp sell times (hours). */
    var sellTimeFastHours: Double = 6.0,
    var sellTimeSlowHours: Double = 72.0,
    /** Absolute bounds: skip items below min anchor; cap offers at max pay (0 = off). */
    var minAcceptAnchorCoins: Long = 0L,
    var maxPayCoins: Long = 0L,
    var belowMinDeclineTemplate: String = "too low sorry",
    /** Item name substrings that skip pricing (minions, dyes, etc.). */
    var excludedItemTerms: MutableList<String> = mutableListOf("minion", "dye"),
    /** Chat line when an excluded item has no price path. */
    var noPriceDeclineLine: String = "nty",
)

data class ModConfigFile(
    var skyblockOnly: Boolean = false,
    var lowball: LowballSettings = LowballSettings(),
    var islandLowball: IslandLowballSettings = IslandLowballSettings(),
    var aiPricing: AiPricingSettings = AiPricingSettings(),
    var features: MutableMap<String, Boolean> = mutableMapOf(
        "welcome_message" to true,
    ),
)
