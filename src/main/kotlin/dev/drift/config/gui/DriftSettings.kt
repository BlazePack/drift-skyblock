package dev.drift.config.gui

import com.teamresourceful.resourcefulconfig.api.loader.Configurator
import com.teamresourceful.resourcefulconfig.api.types.options.TranslatableValue
import com.teamresourceful.resourcefulconfigkt.api.CategoryKt
import com.teamresourceful.resourcefulconfigkt.api.ConfigDelegateProvider
import com.teamresourceful.resourcefulconfigkt.api.ConfigKt
import com.teamresourceful.resourcefulconfigkt.api.RConfigKtEntry
import dev.drift.config.AhListingSettings
import dev.drift.config.AiPricingSettings
import dev.drift.config.BudgetSettings
import dev.drift.config.ConfigManager
import dev.drift.config.IslandLowballSettings
import dev.drift.config.LowballSettings
import dev.drift.config.SafetySettings
import dev.drift.core.ModConstants
import kotlin.reflect.KMutableProperty1

/*
 * In-game settings screen, built with Resourceful Config (the same config library SkyOcean uses,
 * so the screen has the same layout: tabs on the left, option rows on the right).
 *
 * Every entry is bound to a field of ConfigManager.config (see SettingsBinding), so the screen,
 * chat commands and the automation all share one config file: config/drift/config.json.
 * Open with /drift config.
 */

private val ISLAND = { ConfigManager.config.islandLowball }
private val LOWBALL = { ConfigManager.config.lowball }
private val AI = { ConfigManager.config.aiPricing }
private val BUDGET = { ConfigManager.config.budget }
private val AH = { ConfigManager.config.ahListing }
private val SAFETY = { ConfigManager.config.safety }

private val D_ISLAND = IslandLowballSettings()
private val D_LOWBALL = LowballSettings()
private val D_AI = AiPricingSettings()
private val D_BUDGET = BudgetSettings()
private val D_AH = AhListingSettings()
private val D_SAFETY = SafetySettings()

private fun <S, T> field(
    owner: () -> S,
    entry: ConfigDelegateProvider<RConfigKtEntry<T>>,
    prop: KMutableProperty1<S, T>,
) = SettingsBinding.bind(entry, { prop.get(owner()) }, { prop.set(owner(), it) })

private fun <S> listField(
    owner: () -> S,
    entry: ConfigDelegateProvider<RConfigKtEntry<Array<out String>>>,
    prop: KMutableProperty1<S, MutableList<String>>,
) = SettingsBinding.bind(
    entry,
    { prop.get(owner()).toTypedArray() },
    { arr -> prop.set(owner(), arr.map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()) },
)

private fun <T> island(e: ConfigDelegateProvider<RConfigKtEntry<T>>, p: KMutableProperty1<IslandLowballSettings, T>) = field(ISLAND, e, p)
private fun <T> lowball(e: ConfigDelegateProvider<RConfigKtEntry<T>>, p: KMutableProperty1<LowballSettings, T>) = field(LOWBALL, e, p)
private fun <T> ai(e: ConfigDelegateProvider<RConfigKtEntry<T>>, p: KMutableProperty1<AiPricingSettings, T>) = field(AI, e, p)
private fun <T> budget(e: ConfigDelegateProvider<RConfigKtEntry<T>>, p: KMutableProperty1<BudgetSettings, T>) = field(BUDGET, e, p)
private fun <T> ah(e: ConfigDelegateProvider<RConfigKtEntry<T>>, p: KMutableProperty1<AhListingSettings, T>) = field(AH, e, p)
private fun <T> safety(e: ConfigDelegateProvider<RConfigKtEntry<T>>, p: KMutableProperty1<SafetySettings, T>) = field(SAFETY, e, p)

enum class TradeModeOption { TEST, LIVE }
enum class OpeningModeOption { OFFER, PRICE_LINE }

object DriftSettings : ConfigKt("drift") {
    override val name: TranslatableValue = literal(ModConstants.MOD_NAME)
    override val description: TranslatableValue = literal("${ModConstants.MOD_NAME} (v${ModConstants.VERSION})")

    init {
        category(AdvertsCategory)
        category(VisitorsCategory)
        category(TradeModeCategory)
        category(NegotiationCategory)
        category(AiCategory)
        category(PricingCategory)
        category(BudgetCategory)
        category(AhListingCategory)
        category(SafetyCategory)

        separator { title = "General" }
    }

    val skyblockOnly by SettingsBinding.bind(
        boolean(false) { label("SkyBlock only", "Only run Drift features while you are on SkyBlock.") },
        { ConfigManager.config.skyblockOnly },
        { ConfigManager.config.skyblockOnly = it },
    )

    val welcomeMessage by SettingsBinding.bind(
        boolean(true) { label("Welcome message", "Show the Drift welcome line in chat when you join.") },
        { ConfigManager.config.features["welcome_message"] ?: true },
        { ConfigManager.config.features["welcome_message"] = it },
    )

    private var registered = false

    /** Registers the screen once (after ConfigManager.load) and fills it with the saved values. */
    fun setup() {
        if (registered) return
        registered = true
        // The library also keeps its own copy file; loading it must not overwrite config.json.
        SettingsBinding.quietly { register(Configurator(ModConstants.MOD_ID)) }
        SettingsBinding.pullAll()
    }
}

object AdvertsCategory : CategoryKt("adverts") {
    override val name = literal("Adverts & Hub")
    override val description = literal("What Drift says in the hub and how it moves between hubs.")

    val lowballAdvertMessage by island(string(D_ISLAND.lowballAdvertMessage) {
        label("Advert message", "Hub advert line. {purse} = your purse rounded (e.g. 2.2B). Separate several messages with ;")
    }, IslandLowballSettings::lowballAdvertMessage)

    val hubOneAdvertCount by island(int(D_ISLAND.hubOneAdvertCount) {
        label("Hub 1 adverts", "Advert lines sent in Hub 1 before switching to Hub 2.")
        range = 1..10; slider = true
    }, IslandLowballSettings::hubOneAdvertCount)

    val hubTwoAdvertCount by island(int(D_ISLAND.hubTwoAdvertCount) {
        label("Hub 2 adverts", "Advert lines sent in Hub 2 before switching back to Hub 1.")
        range = 1..10; slider = true
    }, IslandLowballSettings::hubTwoAdvertCount)

    val hubSettleSeconds by island(int(D_ISLAND.hubSettleSeconds) {
        label("Hub settle time (s)", "Seconds to wait after warping before sending the advert.")
        range = 1..30; slider = true
    }, IslandLowballSettings::hubSettleSeconds)

    val hubWarpCommand by island(string(D_ISLAND.hubWarpCommand) {
        label("Hub warp command", "Command used to go to the hub.")
    }, IslandLowballSettings::hubWarpCommand)

    val islandWarpCommand by island(string(D_ISLAND.islandWarpCommand) {
        label("Island warp command", "Command used to go back to your private island.")
    }, IslandLowballSettings::islandWarpCommand)

    val hubWaypoints by listField(ISLAND, strings(*D_ISLAND.hubWaypoints.toTypedArray()) {
        label("Hub patrol waypoints", "Points walked in a loop near hub spawn, as x,y,z (or x,z).")
    }, IslandLowballSettings::hubWaypoints)
}

object VisitorsCategory : CategoryKt("visitors") {
    override val name = literal("Visitors & Queue")
    override val description = literal("When to go back to the island and how visitors are handled.")

    val targetVisitorCount by island(int(D_ISLAND.targetVisitorCount) {
        label("Visitors before /is", "How many players must say they're coming before Drift warps to the island.")
        range = 1..10; slider = true
    }, IslandLowballSettings::targetVisitorCount)

    val tradeRequestNudgeDelayMs by island(long(D_ISLAND.tradeRequestNudgeDelayMs) {
        label("Trade nudge delay (ms)", "After warping home, wait this long before asking a visitor to trade.")
        range = 3_000L..60_000L
    }, IslandLowballSettings::tradeRequestNudgeDelayMs)

    val tradeRequestNudgeTemplate by island(string(D_ISLAND.tradeRequestNudgeTemplate) {
        label("Trade nudge line", "Said when a visitor hasn't sent a trade. {player} = their name.")
    }, IslandLowballSettings::tradeRequestNudgeTemplate)

    val queueHoldMessage by island(string(D_ISLAND.queueHoldMessage) {
        planned("Queue hold message", "Sent to queued players while you finish with someone else.")
    }, IslandLowballSettings::queueHoldMessage)

    val showTradeOverlay by island(boolean(D_ISLAND.showTradeOverlay) {
        label("Trade overlay", "Show the Drift panel next to the trade window.")
    }, IslandLowballSettings::showTradeOverlay)

    init {
        separator { title = "Preview trade length" }
    }

    private fun openSeconds(items: Int, name: String) = SettingsBinding.bind(
        int(D_ISLAND.tradeOpenSecondsByItemCount[items] ?: 9) {
            label(name, "Seconds to keep the preview trade open.")
            range = 1..30; slider = true
        },
        { ISLAND().tradeOpenSecondsByItemCount[items] ?: 9 },
        { ISLAND().tradeOpenSecondsByItemCount[items] = it },
    )

    val tradeOpen1 by openSeconds(1, "1 item (s)")
    val tradeOpen2 by openSeconds(2, "2 items (s)")
    val tradeOpen3 by openSeconds(3, "3 items (s)")
    val tradeOpen4 by openSeconds(4, "4+ items (s)")
}

object TradeModeCategory : CategoryKt("trade_mode") {
    override val name = literal("Trade Mode")
    override val description = literal("TEST never buys. LIVE completes trades.")

    val tradeMode by SettingsBinding.bind(
        enum(TradeModeOption.TEST) {
            label(
                "Trade mode",
                "TEST: price, negotiate and type coins, then cancel the trade (no purchase).\n" +
                    "LIVE: complete the trade and log it.",
            )
        },
        { if (ISLAND().isLiveTradeMode()) TradeModeOption.LIVE else TradeModeOption.TEST },
        { ISLAND().tradeMode = it.name },
    )

    val autoAcceptTrade by island(boolean(D_ISLAND.autoAcceptTrade) {
        label("Auto-accept", "LIVE only: click accept after the coins are entered. Off = you click accept yourself.")
    }, IslandLowballSettings::autoAcceptTrade)

    val acceptDelayAfterCoinsMs by island(long(D_ISLAND.acceptDelayAfterCoinsMs) {
        label("Accept delay (ms)", "Wait this long after typing coins before clicking accept.")
        range = 1_000L..30_000L
    }, IslandLowballSettings::acceptDelayAfterCoinsMs)
}

object NegotiationCategory : CategoryKt("negotiation") {
    override val name = literal("Negotiation")
    override val description = literal("What Drift says during a deal and how fast it types.")

    init {
        separator { title = "Opening" }
    }

    val openingMode by SettingsBinding.bind(
        enum(OpeningModeOption.OFFER) {
            label("Opening style", "OFFER: say the opening word and wait. PRICE_LINE: open with a price.")
        },
        { if (ISLAND().negotiatorOpeningMode.equals("PRICE_LINE", true)) OpeningModeOption.PRICE_LINE else OpeningModeOption.OFFER },
        { ISLAND().negotiatorOpeningMode = it.name },
    )

    val negotiatorOpeningWord by island(string(D_ISLAND.negotiatorOpeningWord) {
        label("Opening word", "First line in OFFER style.")
    }, IslandLowballSettings::negotiatorOpeningWord)

    val negotiatorOpeningPriceTemplate by island(string(D_ISLAND.negotiatorOpeningPriceTemplate) {
        label("Opening price line", "First line in PRICE_LINE style. {price} = your offer.")
    }, IslandLowballSettings::negotiatorOpeningPriceTemplate)

    val negotiatorOfferFirstRefusal by island(string(D_ISLAND.negotiatorOfferFirstRefusal) {
        label("\"You offer first\" reply", "Said once when the visitor asks you to offer first.")
    }, IslandLowballSettings::negotiatorOfferFirstRefusal)

    val negotiatorAskCounterTemplate by island(string(D_ISLAND.negotiatorAskCounterTemplate) {
        label("Ask for counter", "Said when the visitor rejects without a price.")
    }, IslandLowballSettings::negotiatorAskCounterTemplate)

    val negotiatorUsePublicChat by island(boolean(D_ISLAND.negotiatorUsePublicChat) {
        label("Public chat", "Reply in island chat. Off = /msg the visitor.")
    }, IslandLowballSettings::negotiatorUsePublicChat)

    init {
        separator { title = "Timing" }
    }

    val negotiateTimeoutSeconds by island(int(D_ISLAND.negotiateTimeoutSeconds) {
        label("Deal timeout (s)", "Give up on a negotiation after this long.")
        range = 10..600
    }, IslandLowballSettings::negotiateTimeoutSeconds)

    val postCloseChatDelayMs by island(long(D_ISLAND.postCloseChatDelayMs) {
        label("First line delay (ms)", "Wait after the preview trade closes before speaking.")
        range = 0L..120_000L
    }, IslandLowballSettings::postCloseChatDelayMs)

    val negotiatorOpeningGraceMs by island(long(D_ISLAND.negotiatorOpeningGraceMs) {
        label("Opening grace (ms)", "After the opening line, wait this long before any ping or follow-up.")
        range = 5_000L..120_000L
    }, IslandLowballSettings::negotiatorOpeningGraceMs)

    val chatPingDelayMs by island(long(D_ISLAND.chatPingDelayMs) {
        label("Ping after silence (ms)", "Ping the visitor after this long with no reply. 0 = off.")
        range = 0L..300_000L
    }, IslandLowballSettings::chatPingDelayMs)

    val negotiatorIdleKickMs by island(long(D_ISLAND.negotiatorIdleKickMs) {
        label("Move on after (ms)", "After asking for a counter with no reply, decline and move on.")
        range = 5_000L..600_000L
    }, IslandLowballSettings::negotiatorIdleKickMs)

    val negotiatorReplyCooldownMs by island(long(D_ISLAND.negotiatorReplyCooldownMs) {
        label("Reply cooldown (ms)", "Minimum gap between Drift's replies.")
        range = 500L..30_000L
    }, IslandLowballSettings::negotiatorReplyCooldownMs)

    init {
        separator { title = "Typing speed" }
    }

    val negotiatorTypingBaseMs by island(long(D_ISLAND.negotiatorTypingBaseMs) {
        label("Base delay (ms)", "Typing delay before every line.")
        range = 0L..10_000L
    }, IslandLowballSettings::negotiatorTypingBaseMs)

    val negotiatorTypingMsPerWord by island(long(D_ISLAND.negotiatorTypingMsPerWord) {
        label("Per word (ms)", "Extra delay per word.")
        range = 0L..500L
    }, IslandLowballSettings::negotiatorTypingMsPerWord)

    val negotiatorTypingMsPerSentence by island(long(D_ISLAND.negotiatorTypingMsPerSentence) {
        label("Per sentence (ms)", "Extra delay per sentence.")
        range = 0L..5_000L
    }, IslandLowballSettings::negotiatorTypingMsPerSentence)

    val negotiatorTypingMinMs by island(long(D_ISLAND.negotiatorTypingMinMs) {
        label("Minimum (ms)", "Shortest typing delay.")
        range = 0L..30_000L
    }, IslandLowballSettings::negotiatorTypingMinMs)

    val negotiatorTypingMaxMs by island(long(D_ISLAND.negotiatorTypingMaxMs) {
        label("Maximum (ms)", "Longest typing delay.")
        range = 0L..60_000L
    }, IslandLowballSettings::negotiatorTypingMaxMs)

    init {
        separator { title = "While pricing" }
    }

    val pricingHoldDelayMs by island(long(D_ISLAND.pricingHoldDelayMs) {
        label("First hold line (ms)", "If pricing is slow, send a hold line after this long. 0 = off.")
        range = 0L..120_000L
    }, IslandLowballSettings::pricingHoldDelayMs)

    val pricingHoldRepeatMs by island(long(D_ISLAND.pricingHoldRepeatMs) {
        label("Repeat hold line (ms)", "Gap between hold lines while pricing is still running.")
        range = 5_000L..300_000L
    }, IslandLowballSettings::pricingHoldRepeatMs)

    val pricingHoldMessages by listField(ISLAND, strings(*D_ISLAND.pricingHoldMessages.toTypedArray()) {
        label("Hold lines", "Lines rotated while pricing.")
    }, IslandLowballSettings::pricingHoldMessages)

    init {
        separator { title = "Bundles" }
    }

    val bundleDiscountPerExtraItem by island(int(D_ISLAND.bundleDiscountPerExtraItem) {
        label("Discount per extra item (%)", "Offer this % lower on the total for each item after the first.")
        range = 0..20; slider = true
    }, IslandLowballSettings::bundleDiscountPerExtraItem)

    val bundleDiscountMaxPercent by island(int(D_ISLAND.bundleDiscountMaxPercent) {
        label("Max bundle discount (%)", "Cap on the bundle discount.")
        range = 0..30; slider = true
    }, IslandLowballSettings::bundleDiscountMaxPercent)
}

object AiCategory : CategoryKt("ai") {
    override val name = literal("AI Negotiator")
    override val description = literal("Optional LLM fallback for chat the built-in playbook can't handle.")

    val enabled by ai(boolean(D_AI.enabled) {
        label("Use AI", "Let the LLM answer turns the playbook can't handle.")
    }, AiPricingSettings::enabled)

    val apiBaseUrl by ai(string(D_AI.apiBaseUrl) {
        label("API URL", "OpenAI-compatible endpoint (…/v1).")
    }, AiPricingSettings::apiBaseUrl)

    val apiKey by ai(string(D_AI.apiKey) {
        label("API key", "Your own key. Stored only in config/drift/config.json on this computer.")
    }, AiPricingSettings::apiKey)

    val negotiatorModel by ai(string(D_AI.negotiatorModel) {
        label("Model", "Model name sent to the API.")
    }, AiPricingSettings::negotiatorModel)

    val negotiatorPrompt by ai(string(D_AI.negotiatorPrompt) {
        label("Prompt", "Instructions given to the model.")
        multiline = true
    }, AiPricingSettings::negotiatorPrompt)
}

object PricingCategory : CategoryKt("pricing") {
    override val name = literal("Pricing")
    override val description = literal("How Drift values items and picks offers.")

    init {
        separator { title = "Offers" }
    }

    val firstOfferPercentMin by lowball(int(D_LOWBALL.firstOfferPercentMin) {
        label("First offer min (%)", "First offer as % of value for expensive or fast-selling items.")
        range = 40..95; slider = true
    }, LowballSettings::firstOfferPercentMin)

    val firstOfferPercentMax by lowball(int(D_LOWBALL.firstOfferPercentMax) {
        label("First offer max (%)", "First offer as % of value for cheap or slow-selling items.")
        range = 40..98; slider = true
    }, LowballSettings::firstOfferPercentMax)

    val maxOfferPercentMin by lowball(int(D_LOWBALL.maxOfferPercentMin) {
        label("Max offer min (%)", "Highest Drift will go, for expensive or fast items.")
        range = 45..98; slider = true
    }, LowballSettings::maxOfferPercentMin)

    val maxOfferPercentMax by lowball(int(D_LOWBALL.maxOfferPercentMax) {
        label("Max offer max (%)", "Highest Drift will go, for cheap or slow items.")
        range = 45..99; slider = true
    }, LowballSettings::maxOfferPercentMax)

    val minAcceptAnchorCoins by lowball(long(D_LOWBALL.minAcceptAnchorCoins) {
        label("Skip items worth less than", "Coins. 0 = off.")
        range = 0L..Long.MAX_VALUE
    }, LowballSettings::minAcceptAnchorCoins)

    val maxPayCoins by lowball(long(D_LOWBALL.maxPayCoins) {
        label("Never pay more than", "Coins per deal. 0 = off.")
        range = 0L..Long.MAX_VALUE
    }, LowballSettings::maxPayCoins)

    val belowMinDeclineTemplate by lowball(string(D_LOWBALL.belowMinDeclineTemplate) {
        label("Too cheap reply", "Said when an item is under the minimum value.")
    }, LowballSettings::belowMinDeclineTemplate)

    val noPriceDeclineLine by lowball(string(D_LOWBALL.noPriceDeclineLine) {
        label("Can't price reply", "Said when an item can't be priced.")
    }, LowballSettings::noPriceDeclineLine)

    val excludedItemTerms by listField(LOWBALL, strings(*D_LOWBALL.excludedItemTerms.toTypedArray()) {
        label("Excluded items", "Items whose name contains any of these are never priced.")
    }, LowballSettings::excludedItemTerms)

    init {
        separator { title = "Value scaling" }
    }

    val priceAnchorLowCoins by lowball(long(D_LOWBALL.priceAnchorLowCoins) {
        label("Cheap item price", "Coins. Items at or below this use the cheap-item offer %.")
        range = 1L..Long.MAX_VALUE
    }, LowballSettings::priceAnchorLowCoins)

    val priceAnchorHighCoins by lowball(long(D_LOWBALL.priceAnchorHighCoins) {
        label("Expensive item price", "Coins. Items at or above this use the expensive-item offer %.")
        range = 1L..Long.MAX_VALUE
    }, LowballSettings::priceAnchorHighCoins)

    val sellTimeFastHours by lowball(double(D_LOWBALL.sellTimeFastHours) {
        label("Fast seller (hours)", "Comps that sell this fast count as fast.")
        range = 0.5..720.0
    }, LowballSettings::sellTimeFastHours)

    val sellTimeSlowHours by lowball(double(D_LOWBALL.sellTimeSlowHours) {
        label("Slow seller (hours)", "Comps that take this long count as slow.")
        range = 0.5..720.0
    }, LowballSettings::sellTimeSlowHours)

    init {
        separator { title = "Comparable sales" }
    }

    val anchorPriceRank by lowball(int(D_LOWBALL.anchorPriceRank) {
        label("Anchor rank", "Use the Nth lowest of the top 3 matching listings as the value.")
        range = 1..3; slider = true
    }, LowballSettings::anchorPriceRank)

    val historicalWindowDays by lowball(int(D_LOWBALL.historicalWindowDays) {
        label("Sales history (days)", "How far back to look at sold prices.")
        range = 1..30; slider = true
    }, LowballSettings::historicalWindowDays)

    val compMinAttributeMatchPercent by lowball(int(D_LOWBALL.compMinAttributeMatchPercent) {
        label("Min attribute match (%)", "Only compare against listings this similar.")
        range = 50..100; slider = true
    }, LowballSettings::compMinAttributeMatchPercent)

    val compAttributeMinValueSharePercent by lowball(int(D_LOWBALL.compAttributeMinValueSharePercent) {
        label("Ignore small attributes (%)", "Attributes worth less than this % of the item don't count toward match %.")
        range = 1..50; slider = true
    }, LowballSettings::compAttributeMinValueSharePercent)

    val compOutlierMinMedianRatio by lowball(double(D_LOWBALL.compOutlierMinMedianRatio) {
        label("Typo listing cutoff", "Drop listings priced below this fraction of the market (0.30 = 30%).")
        range = 0.02..0.5; slider = true
    }, LowballSettings::compOutlierMinMedianRatio)

    val compOutlierMinSamples by lowball(int(D_LOWBALL.compOutlierMinSamples) {
        label("Min listings for typo filter", "Need this many listings before dropping typo prices.")
        range = 2..20; slider = true
    }, LowballSettings::compOutlierMinSamples)

    val notableEnchantMinCoins by lowball(long(D_LOWBALL.notableEnchantMinCoins) {
        label("Notable enchant value", "Coins. Enchants worth at least this are taken into account.")
        range = 0L..Long.MAX_VALUE
    }, LowballSettings::notableEnchantMinCoins)

    init {
        separator { title = "Planned / not used" }
    }

    val confidenceThreshold by lowball(double(D_LOWBALL.confidenceThreshold) {
        planned("Min confidence", "Decline when the price confidence (0–1) is below this.")
        range = 0.0..1.0; slider = true
    }, LowballSettings::confidenceThreshold)

    val minProfitPercent by lowball(int(D_LOWBALL.minProfitPercent) {
        planned("Min profit (%)", "Profit floor after AH fees.")
        range = 0..50; slider = true
    }, LowballSettings::minProfitPercent)

    val targetSellDays by lowball(int(D_LOWBALL.targetSellDays) {
        planned("Target sell time (days)", "How fast a bought item should sell on the AH.")
        range = 1..14; slider = true
    }, LowballSettings::targetSellDays)

    val lowballPercent by lowball(int(D_LOWBALL.lowballPercent) {
        notUsed("Old lowball %", "Old flat lowball %. The offer % settings above are used instead.")
        range = 50..95; slider = true
    }, LowballSettings::lowballPercent)

    val maxNegotiatePercent by lowball(int(D_LOWBALL.maxNegotiatePercent) {
        notUsed("Old max negotiate %", "Old flat max %. The offer % settings above are used instead.")
        range = 50..99; slider = true
    }, LowballSettings::maxNegotiatePercent)
}

object BudgetCategory : CategoryKt("budget") {
    override val name = literal("Budget")
    override val description = literal("Spend limits. Planned: saved now, enforced in an upcoming update.")

    val dailySpendCapPercent by budget(int(D_BUDGET.dailySpendCapPercent) {
        planned("Daily spend cap (% of purse)", "Never spend more than this per day.")
        range = 1..100; slider = true
    }, BudgetSettings::dailySpendCapPercent)

    val purseReservePercent by budget(int(D_BUDGET.purseReservePercent) {
        planned("Purse reserve (%)", "Always keep this much of your purse.")
        range = 0..90; slider = true
    }, BudgetSettings::purseReservePercent)

    val maxItemPrice by budget(long(D_BUDGET.maxItemPrice) {
        planned("Max item price", "Coins. Never buy a single item above this.")
        range = 0L..Long.MAX_VALUE
    }, BudgetSettings::maxItemPrice)

    val maxConsecutiveFailures by budget(int(D_BUDGET.maxConsecutiveFailures) {
        planned("Max failures in a row", "Stop the loop after this many failed trades in a row.")
        range = 1..20; slider = true
    }, BudgetSettings::maxConsecutiveFailures)

    val allowlistOnly by budget(boolean(D_BUDGET.allowlistOnly) {
        planned("Allowlist only", "Only buy items on the allowlist (for first LIVE runs).")
    }, BudgetSettings::allowlistOnly)

    val allowlist by listField(BUDGET, strings(*D_BUDGET.allowlist.toTypedArray()) {
        planned("Allowlist", "Item names (or parts of names) Drift may buy.")
    }, BudgetSettings::allowlist)
}

object AhListingCategory : CategoryKt("ah_listing") {
    override val name = literal("AH Listing")
    override val description = literal("Selling bought items on the auction house. Planned: not active yet.")

    val listAfterBuy by ah(boolean(D_AH.listAfterBuy) {
        planned("List after buying", "Put bought items on the AH automatically.")
    }, AhListingSettings::listAfterBuy)

    val relistAfterDays by ah(int(D_AH.relistAfterDays) {
        planned("Relist after (days)", "Relist unsold items after this many days.")
        range = 1..14; slider = true
    }, AhListingSettings::relistAfterDays)

    val relistDropPercent by ah(int(D_AH.relistDropPercent) {
        planned("Relist price drop (%)", "Lower the price by this much each relist, never below buy price + fees.")
        range = 0..30; slider = true
    }, AhListingSettings::relistDropPercent)
}

object SafetyCategory : CategoryKt("safety") {
    override val name = literal("Safety")
    override val description = literal("Emergency controls.")

    val killKey by safety(key(D_SAFETY.killKey) {
        planned("Kill key", "Stops the loop and closes any trade or menu.")
    }, SafetySettings::killKey)
}
