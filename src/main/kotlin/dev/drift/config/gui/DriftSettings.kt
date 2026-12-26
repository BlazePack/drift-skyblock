package dev.drift.config.gui

import dev.drift.config.AhListingSettings
import dev.drift.config.AiPricingSettings
import dev.drift.config.BudgetSettings
import dev.drift.config.ConfigManager
import dev.drift.config.IslandLowballSettings
import dev.drift.config.LowballSettings
import dev.drift.config.SafetySettings
import dev.drift.config.gui.SettingStatus.PLANNED
import dev.drift.config.gui.SettingStatus.UNUSED

/**
 * Every tab and setting shown by `/drift config`. Each row reads and writes ConfigManager.config,
 * so the screen, chat commands and the automation share config/drift/config.json.
 */
object DriftSettings {
    private val ISLAND = Owner({ ConfigManager.config.islandLowball }, IslandLowballSettings())
    private val LOWBALL = Owner({ ConfigManager.config.lowball }, LowballSettings())
    private val AI = Owner({ ConfigManager.config.aiPricing }, AiPricingSettings())
    private val BUDGET = Owner({ ConfigManager.config.budget }, BudgetSettings())
    private val AH = Owner({ ConfigManager.config.ahListing }, AhListingSettings())
    private val SAFETY = Owner({ ConfigManager.config.safety }, SafetySettings())

    private const val MAX_COINS = 1_000_000_000_000L

    val tabs: List<SettingsTab> by lazy { build() }

    private fun build(): List<SettingsTab> = listOf(
        SettingsTab("General", "⚙", 0xFF94A3B8.toInt(), "Basics for the whole mod.").apply {
            toggle(
                "SkyBlock only", "Only run Drift features while you are on SkyBlock.", false,
                { ConfigManager.config.skyblockOnly }, { ConfigManager.config.skyblockOnly = it },
            )
            toggle(
                "Welcome message", "Show the Drift welcome line in chat when you join.", true,
                { ConfigManager.config.features["welcome_message"] ?: true },
                { ConfigManager.config.features["welcome_message"] = it },
            )
        },

        SettingsTab("Adverts & Hub", "✉", 0xFF38BDF8.toInt(), "What Drift says in the hub and how it moves between hubs.").apply {
            section("Advert")
            text(ISLAND, IslandLowballSettings::lowballAdvertMessage, "Advert message",
                "Hub advert line. {purse} = your purse rounded (80M, 1.1B), {coins} = spelled out (80 million). Separate several messages with ;")
            toggle(ISLAND, IslandLowballSettings::varyAdvertMessages, "Vary wording", "Also use built-in ways to say the same thing, so no two adverts in a row match.")
            slider(ISLAND, IslandLowballSettings::hubOneAdvertCount, 1, 10, "Hub 1 adverts", "Advert lines sent in Hub 1 before switching to Hub 2.")
            slider(ISLAND, IslandLowballSettings::hubTwoAdvertCount, 1, 10, "Hub 2 adverts", "Advert lines sent in Hub 2 before switching back to Hub 1.")
            slider(ISLAND, IslandLowballSettings::hubTwoMinPlayers, 0, 80, "Hub 2 minimum players", "Stay in Hub 1 when Hub 2 has fewer players than this. 0 = always switch.")
            section("Movement")
            text(ISLAND, IslandLowballSettings::hubStandSpot, "Standing spot", "Block to stand on while advertising, as x,y,z. Empty = stay where the hub puts you. /drift lowball spot sets it to where you are.")
            slider(ISLAND, IslandLowballSettings::hubSettleSeconds, 1, 30, "Hub settle time", "Seconds to wait after warping before sending the advert.", "s")
            text(ISLAND, IslandLowballSettings::hubWarpCommand, "Hub warp command", "Command used to go to the hub.")
            text(ISLAND, IslandLowballSettings::islandWarpCommand, "Island warp command", "Command used to go back to your private island.")
        },

        SettingsTab("Visitors & Queue", "☺", 0xFF2DD4BF.toInt(), "When to go home and how visitors are handled.").apply {
            slider(ISLAND, IslandLowballSettings::targetVisitorCount, 1, 10, "Visitors before /is",
                "How many players must say they're coming before Drift warps to the island.")
            number(ISLAND, IslandLowballSettings::tradeRequestNudgeDelayMs, 3_000L, 60_000L, "Trade nudge delay",
                "After warping home, wait this long before asking a visitor to trade.", suffix = "ms")
            text(ISLAND, IslandLowballSettings::tradeRequestNudgeTemplate, "Trade nudge line", "Said when a visitor hasn't sent a trade. {player} = their name.")
            text(ISLAND, IslandLowballSettings::queueHoldMessage, "Queue hold message",
                "Sent to queued players while you finish with someone else.", PLANNED)
            toggle(ISLAND, IslandLowballSettings::showTradeOverlay, "Trade overlay", "Show the Drift panel next to the trade window.")
            section("Preview trade length")
            for ((items, name) in listOf(1 to "1 item", 2 to "2 items", 3 to "3 items", 4 to "4+ items")) {
                slider(
                    name, "Seconds to keep the preview trade open with $name.",
                    IslandLowballSettings.defaultTradeOpenSeconds()[items] ?: 9, 1, 30, "s",
                    { ConfigManager.config.islandLowball.tradeOpenSecondsByItemCount[items] ?: 9 },
                    { ConfigManager.config.islandLowball.tradeOpenSecondsByItemCount[items] = it },
                )
            }
        },

        SettingsTab("Trade Mode", "⇄", 0xFFFBBF24.toInt(), "TEST never buys anything. LIVE completes trades.").apply {
            choice(
                "Trade mode",
                "TEST: price, negotiate and type coins, then cancel the trade (no purchase). LIVE: complete the trade and log it.",
                "TEST", listOf("TEST", "LIVE"),
                { if (ConfigManager.config.islandLowball.isLiveTradeMode()) "LIVE" else "TEST" },
                { ConfigManager.config.islandLowball.tradeMode = it },
            )
            toggle(ISLAND, IslandLowballSettings::autoAcceptTrade, "Auto-accept",
                "LIVE only: click accept after the coins are entered. Off = you click accept yourself.")
            number(ISLAND, IslandLowballSettings::acceptDelayAfterCoinsMs, 1_000L, 30_000L, "Accept delay",
                "Wait this long after typing coins before clicking accept.", suffix = "ms")
        },

        SettingsTab("Negotiation", "✎", 0xFF818CF8.toInt(), "What Drift says during a deal and how fast it types.").apply {
            section("Opening")
            choice(
                "Opening style", "OFFER: say the opening word and wait. PRICE: open with a price line.",
                "OFFER", listOf("OFFER", "PRICE"),
                { if (ConfigManager.config.islandLowball.negotiatorOpeningMode.equals("PRICE_LINE", true)) "PRICE" else "OFFER" },
                { ConfigManager.config.islandLowball.negotiatorOpeningMode = if (it == "PRICE") "PRICE_LINE" else "OFFER" },
            )
            text(ISLAND, IslandLowballSettings::negotiatorOpeningWord, "Opening word", "First line in OFFER style.")
            text(ISLAND, IslandLowballSettings::negotiatorOpeningPriceTemplate, "Opening price line", "First line in PRICE style. {price} = your offer.")
            text(ISLAND, IslandLowballSettings::negotiatorOfferFirstRefusal, "\"You offer first\" reply", "Said once when the visitor asks you to offer first.")
            text(ISLAND, IslandLowballSettings::negotiatorAskCounterTemplate, "Ask for counter", "Said when the visitor rejects without a price.")
            toggle(ISLAND, IslandLowballSettings::negotiatorUsePublicChat, "Public chat", "Reply in island chat. Off = /msg the visitor.")
            section("Timing")
            intNumber(ISLAND, IslandLowballSettings::negotiateTimeoutSeconds, 10, 600, "Deal timeout", "Give up on a negotiation after this long.", "s")
            number(ISLAND, IslandLowballSettings::postCloseChatDelayMs, 0L, 120_000L, "First line delay", "Wait after the preview trade closes before speaking.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorOpeningGraceMs, 5_000L, 120_000L, "Opening grace", "After the opening line, wait this long before any ping or follow-up.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::chatPingDelayMs, 0L, 300_000L, "Ping after silence", "Ping the visitor after this long with no reply. 0 = off.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorIdleKickMs, 5_000L, 600_000L, "Move on after", "After asking for a counter with no reply, decline and move on.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorReplyCooldownMs, 500L, 30_000L, "Reply cooldown", "Minimum gap between Drift's replies.", suffix = "ms")
            section("Typing speed")
            number(ISLAND, IslandLowballSettings::negotiatorTypingBaseMs, 0L, 10_000L, "Base delay", "Typing delay before every line.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorTypingMsPerWord, 0L, 500L, "Per word", "Extra delay per word.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorTypingMsPerSentence, 0L, 5_000L, "Per sentence", "Extra delay per sentence.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorTypingMinMs, 0L, 30_000L, "Minimum", "Shortest typing delay.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::negotiatorTypingMaxMs, 0L, 60_000L, "Maximum", "Longest typing delay.", suffix = "ms")
            section("While pricing")
            number(ISLAND, IslandLowballSettings::pricingHoldDelayMs, 0L, 120_000L, "First hold line", "If pricing is slow, send a hold line after this long. 0 = off.", suffix = "ms")
            number(ISLAND, IslandLowballSettings::pricingHoldRepeatMs, 5_000L, 300_000L, "Repeat hold line", "Gap between hold lines while pricing is still running.", suffix = "ms")
            list(ISLAND, IslandLowballSettings::pricingHoldMessages, "Hold lines", "Lines rotated while pricing. Separate with ;")
            section("Bundles")
            slider(ISLAND, IslandLowballSettings::bundleDiscountPerExtraItem, 0, 20, "Discount per extra item", "Offer this % lower on the total for each item after the first.", "%")
            slider(ISLAND, IslandLowballSettings::bundleDiscountMaxPercent, 0, 30, "Max bundle discount", "Cap on the bundle discount.", "%")
        },

        SettingsTab("AI Negotiator", "✦", 0xFFC084FC.toInt(), "Optional LLM fallback for chat the built-in playbook can't handle.").apply {
            toggle(AI, AiPricingSettings::enabled, "Use AI", "Let the LLM answer turns the playbook can't handle.")
            text(AI, AiPricingSettings::apiBaseUrl, "API URL", "OpenAI-compatible endpoint (…/v1).")
            text(AI, AiPricingSettings::apiKey, "API key", "Your own key. Stored only in config/drift/config.json on this computer.")
            text(AI, AiPricingSettings::negotiatorModel, "Model", "Model name sent to the API.")
            text(AI, AiPricingSettings::negotiatorPrompt, "Prompt", "Instructions given to the model.")
        },

        SettingsTab("Pricing", "⚖", 0xFF34D399.toInt(), "How Drift values items and picks offers.").apply {
            section("Offers")
            slider(LOWBALL, LowballSettings::firstOfferPercentMin, 40, 95, "First offer (expensive)", "First offer as % of value for expensive or fast-selling items.", "%")
            slider(LOWBALL, LowballSettings::firstOfferPercentMax, 40, 98, "First offer (cheap)", "First offer as % of value for cheap or slow-selling items.", "%")
            slider(LOWBALL, LowballSettings::maxOfferPercentMin, 45, 98, "Max offer (expensive)", "Highest Drift will go, for expensive or fast items.", "%")
            slider(LOWBALL, LowballSettings::maxOfferPercentMax, 45, 99, "Max offer (cheap)", "Highest Drift will go, for cheap or slow items.", "%")
            number(LOWBALL, LowballSettings::minAcceptAnchorCoins, 0L, MAX_COINS, "Skip items under", "Items worth less than this are declined. 0 = off.", coins = true)
            number(LOWBALL, LowballSettings::maxPayCoins, 0L, MAX_COINS, "Never pay more than", "Coins per deal. 0 = off.", coins = true)
            text(LOWBALL, LowballSettings::belowMinDeclineTemplate, "Too cheap reply", "Said when an item is under the minimum value.")
            text(LOWBALL, LowballSettings::noPriceDeclineLine, "Can't price reply", "Said when an item can't be priced.")
            list(LOWBALL, LowballSettings::excludedItemTerms, "Excluded items", "Items whose name contains any of these are never priced. Separate with ;")
            section("Value scaling")
            number(LOWBALL, LowballSettings::priceAnchorLowCoins, 1L, MAX_COINS, "Cheap item price", "Items at or below this use the cheap-item offer %.", coins = true)
            number(LOWBALL, LowballSettings::priceAnchorHighCoins, 1L, MAX_COINS, "Expensive item price", "Items at or above this use the expensive-item offer %.", coins = true)
            decimal(LOWBALL, LowballSettings::sellTimeFastHours, 0.5, 72.0, 0.5, "Fast seller (hours)", "Comps that sell this fast count as fast.")
            decimal(LOWBALL, LowballSettings::sellTimeSlowHours, 1.0, 336.0, 1.0, "Slow seller (hours)", "Comps that take this long count as slow.")
            section("Comparable sales")
            slider(LOWBALL, LowballSettings::anchorPriceRank, 1, 3, "Anchor rank", "Use the Nth lowest of the top 3 matching listings as the value.")
            slider(LOWBALL, LowballSettings::historicalWindowDays, 1, 30, "Sales history", "How far back to look at sold prices.", "d")
            slider(LOWBALL, LowballSettings::compMinAttributeMatchPercent, 50, 100, "Min attribute match", "Only compare against listings this similar.", "%")
            slider(LOWBALL, LowballSettings::compAttributeMinValueSharePercent, 1, 50, "Ignore small attributes", "Attributes worth less than this % of the item don't count toward match %.", "%")
            decimal(LOWBALL, LowballSettings::compOutlierMinMedianRatio, 0.02, 0.5, 0.01, "Typo listing cutoff", "Drop listings priced below this fraction of the market (0.30 = 30%).")
            slider(LOWBALL, LowballSettings::compOutlierMinSamples, 2, 20, "Min listings for typo filter", "Need this many listings before dropping typo prices.")
            number(LOWBALL, LowballSettings::notableEnchantMinCoins, 0L, MAX_COINS, "Notable enchant value", "Enchants worth at least this are taken into account.", coins = true)
            section("Coming soon")
            decimal(LOWBALL, LowballSettings::confidenceThreshold, 0.0, 1.0, 0.05, "Min confidence", "Decline when the price confidence (0 to 1) is below this.", PLANNED)
            slider(LOWBALL, LowballSettings::minProfitPercent, 0, 50, "Min profit", "Profit floor after AH fees.", "%", PLANNED)
            slider(LOWBALL, LowballSettings::targetSellDays, 1, 14, "Target sell time", "How fast a bought item should sell on the AH.", "d", PLANNED)
            slider(LOWBALL, LowballSettings::lowballPercent, 50, 95, "Old lowball %", "Old flat lowball %. The offer settings above are used instead.", "%", UNUSED)
            slider(LOWBALL, LowballSettings::maxNegotiatePercent, 50, 99, "Old max negotiate %", "Old flat max %. The offer settings above are used instead.", "%", UNUSED)
        },

        SettingsTab("Budget", "⛃", 0xFFF472B6.toInt(), "Spend limits. Saved now, enforced in an upcoming update.").apply {
            slider(BUDGET, BudgetSettings::dailySpendCapPercent, 1, 100, "Daily spend cap", "Never spend more than this % of your purse per day.", "%", PLANNED)
            slider(BUDGET, BudgetSettings::purseReservePercent, 0, 90, "Purse reserve", "Always keep this % of your purse.", "%", PLANNED)
            number(BUDGET, BudgetSettings::maxItemPrice, 0L, MAX_COINS, "Max item price", "Never buy a single item above this.", coins = true, status = PLANNED)
            slider(BUDGET, BudgetSettings::maxConsecutiveFailures, 1, 20, "Max failures in a row", "Stop the loop after this many failed trades in a row.", status = PLANNED)
            toggle(BUDGET, BudgetSettings::allowlistOnly, "Allowlist only", "Only buy items on the allowlist (for first LIVE runs).", PLANNED)
            list(BUDGET, BudgetSettings::allowlist, "Allowlist", "Item names (or parts of names) Drift may buy. Separate with ;", PLANNED)
        },

        SettingsTab("AH Listing", "⚑", 0xFFFB923C.toInt(), "Selling bought items on the auction house. Not active yet.").apply {
            toggle(AH, AhListingSettings::listAfterBuy, "List after buying", "Put bought items on the AH automatically.", PLANNED)
            slider(AH, AhListingSettings::relistAfterDays, 1, 14, "Relist after", "Relist unsold items after this many days.", "d", PLANNED)
            slider(AH, AhListingSettings::relistDropPercent, 0, 30, "Relist price drop", "Lower the price by this much each relist, never below buy price + fees.", "%", PLANNED)
        },

        SettingsTab("Safety", "⚠", 0xFFF87171.toInt(), "Emergency controls.").apply {
            key(SAFETY, SafetySettings::killKeyCode, "Kill key", "Stops the loop and closes any trade or menu.", PLANNED)
        },
    )
}
