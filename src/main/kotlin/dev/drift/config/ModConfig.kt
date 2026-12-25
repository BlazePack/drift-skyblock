package dev.drift.config

import com.mojang.blaze3d.platform.InputConstants

data class LowballSettings(
    var lowballPercent: Int = 75,
    var maxNegotiatePercent: Int = 85,
    var notableEnchantMinCoins: Long = 1_000_000L,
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
    // --- Planned (PLAN.md phase 2), stored now, not read by pricing yet ---
    /** PLANNED: quotes below this confidence (0–1) are declined. */
    var confidenceThreshold: Double = 0.6,
    /** PLANNED: minimum profit after AH fees, in percent. */
    var minProfitPercent: Int = 8,
    /** PLANNED: target days to sell a bought item on the AH. */
    var targetSellDays: Int = 2,
)

/** PLANNED (PLAN.md 1E): spend limits. Stored now, not enforced yet. */
data class BudgetSettings(
    /** Max spend per day, as % of purse. */
    var dailySpendCapPercent: Int = 20,
    /** Always keep this % of purse unspent. */
    var purseReservePercent: Int = 10,
    /** Never pay more than this for one item (coins). */
    var maxItemPrice: Long = 5_000_000L,
    /** Stop the loop after this many failed trades in a row. */
    var maxConsecutiveFailures: Int = 3,
    /** Only buy items on [allowlist] (first LIVE runs). */
    var allowlistOnly: Boolean = true,
    /** Item name substrings allowed when [allowlistOnly] is on. */
    var allowlist: MutableList<String> = mutableListOf(),
)

/** PLANNED (PLAN.md phase 3): auction house listing after a buy. Stored now, not used yet. */
data class AhListingSettings(
    var listAfterBuy: Boolean = false,
    /** Relist unsold items after this many days. */
    var relistAfterDays: Int = 3,
    /** Lower the price by this % on each relist. */
    var relistDropPercent: Int = 5,
)

/** Safety controls. */
data class SafetySettings(
    /**
     * PLANNED (PLAN.md 1.18): key that stops the loop, as an [InputConstants] `KEY_*` code. Default K.
     * Replaces `killKey`, which held GLFW codes; Minecraft 26.3 numbers keys differently.
     */
    var killKeyCode: Int = InputConstants.KEY_K,
)

data class ModConfigFile(
    var skyblockOnly: Boolean = false,
    var lowball: LowballSettings = LowballSettings(),
    var islandLowball: IslandLowballSettings = IslandLowballSettings(),
    var aiPricing: AiPricingSettings = AiPricingSettings(),
    var budget: BudgetSettings = BudgetSettings(),
    var ahListing: AhListingSettings = AhListingSettings(),
    var safety: SafetySettings = SafetySettings(),
    var features: MutableMap<String, Boolean> = mutableMapOf(
        "welcome_message" to true,
    ),
)
