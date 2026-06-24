package dev.drift.config

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dev.drift.core.ModConstants
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory
import java.nio.file.Files
import kotlin.io.path.exists

object ConfigManager {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-config")
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val configDir = FabricLoader.getInstance().configDir.resolve(ModConstants.MOD_ID)
    private val configPath = configDir.resolve("config.json")

    lateinit var config: ModConfigFile
        private set

    fun load() {
        configDir.toFile().mkdirs()
        config = if (configPath.exists()) {
            try {
                gson.fromJson(Files.readString(configPath), ModConfigFile::class.java)
            } catch (e: Exception) {
                log.warn("Failed to read config, using defaults", e)
                ModConfigFile()
            }
        } else {
            ModConfigFile()
        }
        normalizeConfig()
        save()
    }

    /** Ensures new features/settings exist after mod updates. */
    private fun normalizeConfig() {
        val defaults = ModConfigFile()
        for ((id, enabled) in defaults.features) {
            config.features.putIfAbsent(id, enabled)
        }
        if (config.lowball.lowballPercent !in 50..95) {
            config.lowball.lowballPercent = defaults.lowball.lowballPercent
        }
        if (config.lowball.maxNegotiatePercent !in 50..99) {
            config.lowball.maxNegotiatePercent = defaults.lowball.maxNegotiatePercent
        }
        if (config.lowball.maxNegotiatePercent < config.lowball.lowballPercent) {
            config.lowball.maxNegotiatePercent = config.lowball.lowballPercent
        }
        if (config.lowball.buyingStrategy.equals("LIGHT_NEGOTIATION", ignoreCase = true)) {
            config.lowball.buyingStrategy = "LIGHT_LOWBALL"
        }
        if (config.lowball.notableEnchantMinCoins < 0L) {
            config.lowball.notableEnchantMinCoins = defaults.lowball.notableEnchantMinCoins
        }
        if (config.lowball.historicalWindowDays !in 1..30) {
            config.lowball.historicalWindowDays = defaults.lowball.historicalWindowDays
        }
        if (config.lowball.anchorPriceRank !in 1..3) {
            config.lowball.anchorPriceRank = defaults.lowball.anchorPriceRank
        }
        if (config.lowball.compOutlierMinMedianRatio !in 0.02..0.5) {
            config.lowball.compOutlierMinMedianRatio = defaults.lowball.compOutlierMinMedianRatio
        }
        if (config.lowball.compOutlierMinSamples !in 2..20) {
            config.lowball.compOutlierMinSamples = defaults.lowball.compOutlierMinSamples
        }
        if (config.lowball.compMinAttributeMatchPercent !in 50..100) {
            config.lowball.compMinAttributeMatchPercent = defaults.lowball.compMinAttributeMatchPercent
        }
        if (config.lowball.compAttributeMinValueSharePercent !in 1..50) {
            config.lowball.compAttributeMinValueSharePercent = defaults.lowball.compAttributeMinValueSharePercent
        }
        normalizeDynamicOfferSettings(config.lowball, defaults.lowball)
        if (config.aiPricing.topSimilarItems !in 3..20) {
            config.aiPricing.topSimilarItems = defaults.aiPricing.topSimilarItems
        }
        if (config.aiPricing.vectorDimensions !in 64..256) {
            config.aiPricing.vectorDimensions = defaults.aiPricing.vectorDimensions
        }
        migrateAiPricing(config.aiPricing, defaults.aiPricing)
        if (config.islandLowball.targetVisitorCount !in 1..10) {
            config.islandLowball.targetVisitorCount = defaults.islandLowball.targetVisitorCount
        }
        if (config.islandLowball.hubSettleSeconds !in 1..30) {
            config.islandLowball.hubSettleSeconds = defaults.islandLowball.hubSettleSeconds
        }
        migrateIslandLowball(config.islandLowball, defaults.islandLowball)
        // Drop legacy feature flags; only registered features are kept in config.
        val activeIds = setOf("welcome_message")
        config.features.keys.retainAll { it in activeIds }
        for (id in activeIds) {
            config.features.putIfAbsent(id, defaults.features[id] ?: true)
        }
    }

    private fun migrateIslandLowball(island: IslandLowballSettings, defaults: IslandLowballSettings) {
        if (island.hubAdvertTemplates.isEmpty()) {
            island.hubAdvertTemplates = mutableListOf(island.hubAdvertTemplate)
        }
        if (island.hubAdvertTemplates.size < 2 && defaults.hubAdvertTemplates.isNotEmpty()) {
            for (line in defaults.hubAdvertTemplates) {
                if (line !in island.hubAdvertTemplates) {
                    island.hubAdvertTemplates.add(line)
                }
            }
        }
        if (island.hubAdvertIntervalSeconds !in 3..120) {
            island.hubAdvertIntervalSeconds = defaults.hubAdvertIntervalSeconds
        }
        if (island.hubMinWalkBlocks !in 4.0..64.0) {
            island.hubMinWalkBlocks = defaults.hubMinWalkBlocks
        }
        if (island.hubMaxWalkBlocks < island.hubMinWalkBlocks) {
            island.hubMaxWalkBlocks = defaults.hubMaxWalkBlocks
        }
        if (island.lowballAdvertMessage.isBlank()) {
            island.lowballAdvertMessage = defaults.lowballAdvertMessage
        }
        if (island.hubWaypoints.size < 2) {
            island.hubWaypoints = defaults.hubWaypoints.toMutableList()
        }
        val legacyHubDefaults = setOf(
            "-5,70,-72", "2,70,-68", "8,70,-78", "-12,70,-82", "-8,70,-58",
        )
        if (island.hubWaypoints.toSet() == legacyHubDefaults) {
            island.hubWaypoints = defaults.hubWaypoints.toMutableList()
        }
        if (island.tradeOpenSecondsByItemCount.isEmpty()) {
            island.tradeOpenSecondsByItemCount = defaults.tradeOpenSecondsByItemCount
        }
        for (key in listOf(1, 2, 3, 4)) {
            if (!island.tradeOpenSecondsByItemCount.containsKey(key)) {
                island.tradeOpenSecondsByItemCount[key] = defaults.tradeOpenSecondsByItemCount[key] ?: 9
            }
        }
        if (island.pricingHoldDelayMs !in 0L..120_000L) {
            island.pricingHoldDelayMs = defaults.pricingHoldDelayMs
        }
        if (island.pricingHoldRepeatMs !in 5_000L..300_000L) {
            island.pricingHoldRepeatMs = defaults.pricingHoldRepeatMs
        }
        if (island.pricingHoldMessages.isEmpty()) {
            island.pricingHoldMessages = defaults.pricingHoldMessages.toMutableList()
        }
        if (island.hubAdvertInitialLeftBlocks !in 0.5..20.0) {
            island.hubAdvertInitialLeftBlocks = defaults.hubAdvertInitialLeftBlocks
        }
        if (island.hubAdvertStepBlocks !in 0.5..20.0) {
            island.hubAdvertStepBlocks = defaults.hubAdvertStepBlocks
        }
        if (island.hubOneAdvertCount !in 1..10) {
            island.hubOneAdvertCount = defaults.hubOneAdvertCount
        }
        if (island.hubTwoAdvertCount !in 1..10) {
            island.hubTwoAdvertCount = defaults.hubTwoAdvertCount
        }
        if (island.hubAdvertInitialLeftBlocks !in 0.5..20.0) {
            island.hubAdvertInitialLeftBlocks = defaults.hubAdvertInitialLeftBlocks
        }
        if (island.hubAdvertStepBlocks !in 0.5..20.0) {
            island.hubAdvertStepBlocks = defaults.hubAdvertStepBlocks
        }
        if (island.hubOneAdvertCount !in 1..10) {
            island.hubOneAdvertCount = defaults.hubOneAdvertCount
        }
        if (island.hubTwoAdvertCount !in 1..10) {
            island.hubTwoAdvertCount = defaults.hubTwoAdvertCount
        }
        if (island.hubAdvertInitialLeftBlocks !in 0.5..20.0) {
            island.hubAdvertInitialLeftBlocks = defaults.hubAdvertInitialLeftBlocks
        }
        if (island.hubAdvertStepBlocks !in 0.5..20.0) {
            island.hubAdvertStepBlocks = defaults.hubAdvertStepBlocks
        }
        if (island.hubOneAdvertCount !in 1..10) {
            island.hubOneAdvertCount = defaults.hubOneAdvertCount
        }
        if (island.hubTwoAdvertCount !in 1..10) {
            island.hubTwoAdvertCount = defaults.hubTwoAdvertCount
        }
        if (island.hubAdvertInitialLeftBlocks !in 0.5..20.0) {
            island.hubAdvertInitialLeftBlocks = defaults.hubAdvertInitialLeftBlocks
        }
        if (island.hubAdvertStepBlocks !in 0.5..20.0) {
            island.hubAdvertStepBlocks = defaults.hubAdvertStepBlocks
        }
        if (island.hubOneAdvertCount !in 1..10) {
            island.hubOneAdvertCount = defaults.hubOneAdvertCount
        }
        if (island.hubTwoAdvertCount !in 1..10) {
            island.hubTwoAdvertCount = defaults.hubTwoAdvertCount
        }
        if (island.bundleDiscountPerExtraItem !in 0..20) {
            island.bundleDiscountPerExtraItem = defaults.bundleDiscountPerExtraItem
        }
        if (island.bundleDiscountMaxPercent !in 0..30) {
            island.bundleDiscountMaxPercent = defaults.bundleDiscountMaxPercent
        }
        if (island.tradeRequestNudgeDelayMs !in 3_000L..60_000L) {
            island.tradeRequestNudgeDelayMs = defaults.tradeRequestNudgeDelayMs
        }
        if (island.tradeRequestNudgeTemplate.isBlank()) {
            island.tradeRequestNudgeTemplate = defaults.tradeRequestNudgeTemplate
        }
        if (island.acceptDelayAfterCoinsMs !in 1_000L..30_000L) {
            island.acceptDelayAfterCoinsMs = defaults.acceptDelayAfterCoinsMs
        }
        if (island.postCloseChatDelayMs !in 0L..120_000L) {
            island.postCloseChatDelayMs = defaults.postCloseChatDelayMs
        }
        if (island.negotiatorReplyCooldownMs !in 500L..30_000L) {
            island.negotiatorReplyCooldownMs = defaults.negotiatorReplyCooldownMs
        }
        if (island.negotiatorTypingBaseMs !in 0L..10_000L) {
            island.negotiatorTypingBaseMs = defaults.negotiatorTypingBaseMs
        }
        if (island.negotiatorTypingMsPerWord !in 0L..500L) {
            island.negotiatorTypingMsPerWord = defaults.negotiatorTypingMsPerWord
        }
        if (island.negotiatorTypingMinMs !in 0L..30_000L) {
            island.negotiatorTypingMinMs = defaults.negotiatorTypingMinMs
        }
        if (island.negotiatorTypingMaxMs !in island.negotiatorTypingMinMs..60_000L) {
            island.negotiatorTypingMaxMs = defaults.negotiatorTypingMaxMs
        }
        if (island.isLiveTradeMode()) {
            island.autoAcceptTrade = true
        }
        val tradeMode = island.tradeMode.trim().uppercase()
        if (tradeMode !in setOf("TEST", "LIVE")) {
            island.tradeMode = defaults.tradeMode
        } else {
            island.tradeMode = tradeMode
        }
        migratePatienceDefaults(island)
    }

    /** Bump old fast-reply defaults to the more patient ones (only if user never changed them). */
    private fun migratePatienceDefaults(island: IslandLowballSettings) {
        if (island.negotiatorReplyCooldownMs == 1500L) island.negotiatorReplyCooldownMs = 3000L
        if (island.negotiatorTypingBaseMs == 700L) island.negotiatorTypingBaseMs = 1200L
        if (island.negotiatorTypingMsPerWord == 95L) island.negotiatorTypingMsPerWord = 120L
        if (island.negotiatorTypingMinMs == 1400L) island.negotiatorTypingMinMs = 2600L
        if (island.chatPingDelayMs == 15_000L) island.chatPingDelayMs = 45_000L
        if (island.negotiatorOpeningGraceMs !in 5_000L..120_000L) {
            island.negotiatorOpeningGraceMs = IslandLowballSettings().negotiatorOpeningGraceMs
        }
        if (island.negotiatorAskCounterTemplate == "what's your counter") {
            island.negotiatorAskCounterTemplate = "counter?"
        }
        if (island.negotiatorOpeningPriceTemplate == "ill do {price} for the {item}") {
            island.negotiatorOpeningPriceTemplate = "alr {price}"
        }
    }

    private fun normalizeDynamicOfferSettings(lowball: LowballSettings, defaults: LowballSettings) {
        if (lowball.firstOfferPercentMin !in 40..95) {
            lowball.firstOfferPercentMin = defaults.firstOfferPercentMin
        }
        if (lowball.firstOfferPercentMax !in 40..98) {
            lowball.firstOfferPercentMax = defaults.firstOfferPercentMax
        }
        if (lowball.maxOfferPercentMin !in 45..98) {
            lowball.maxOfferPercentMin = defaults.maxOfferPercentMin
        }
        if (lowball.maxOfferPercentMax !in 45..99) {
            lowball.maxOfferPercentMax = defaults.maxOfferPercentMax
        }
        if (lowball.firstOfferPercentMax < lowball.firstOfferPercentMin) {
            lowball.firstOfferPercentMax = lowball.firstOfferPercentMin
        }
        if (lowball.maxOfferPercentMax < lowball.maxOfferPercentMin) {
            lowball.maxOfferPercentMax = lowball.maxOfferPercentMin
        }
        if (lowball.maxOfferPercentMin < lowball.firstOfferPercentMin) {
            lowball.maxOfferPercentMin = lowball.firstOfferPercentMin
        }
        if (lowball.priceAnchorLowCoins < 1L) {
            lowball.priceAnchorLowCoins = defaults.priceAnchorLowCoins
        }
        if (lowball.priceAnchorHighCoins <= lowball.priceAnchorLowCoins) {
            lowball.priceAnchorHighCoins = defaults.priceAnchorHighCoins
        }
        if (lowball.sellTimeFastHours < 0.5) {
            lowball.sellTimeFastHours = defaults.sellTimeFastHours
        }
        if (lowball.sellTimeSlowHours <= lowball.sellTimeFastHours) {
            lowball.sellTimeSlowHours = defaults.sellTimeSlowHours
        }
        if (lowball.minAcceptAnchorCoins < 0L) {
            lowball.minAcceptAnchorCoins = 0L
        }
        if (lowball.maxPayCoins < 0L) {
            lowball.maxPayCoins = 0L
        }
        if (lowball.maxPayCoins > 0L && lowball.minAcceptAnchorCoins > lowball.maxPayCoins) {
            lowball.minAcceptAnchorCoins = lowball.maxPayCoins
        }
        if (lowball.belowMinDeclineTemplate.isBlank()) {
            lowball.belowMinDeclineTemplate = defaults.belowMinDeclineTemplate
        }
        if (lowball.excludedItemTerms.isEmpty()) {
            lowball.excludedItemTerms = defaults.excludedItemTerms
        }
        if (lowball.noPriceDeclineLine.isBlank()) {
            lowball.noPriceDeclineLine = defaults.noPriceDeclineLine
        }
    }

    private fun migrateLegacyNegotiatorPrompt(ai: AiPricingSettings, defaults: AiPricingSettings) {
        val p = ai.negotiatorPrompt
        val legacyMarkers = listOf(
            "1-3 sentences",
            "1-2 sentences",
            "What do you think",
            "looking to sell",
            "politely decline the trade",
            "no quotes around the message",
            "Write short in-game Minecraft trade chat messages",
            "Stay friendly and professional",
            "nah too high gl",
            "best i can do is",
        )
        if (legacyMarkers.any { p.contains(it, ignoreCase = true) } &&
            !p.contains("gradual", ignoreCase = true) &&
            !p.contains("uhh can you do", ignoreCase = true)
        ) {
            ai.negotiatorPrompt = defaults.negotiatorPrompt
        }
    }

    private fun migrateAiPricing(ai: AiPricingSettings, defaults: AiPricingSettings) {
        if (ai.pricingPrompt.isBlank() && ai.userPrompt.isNotBlank()) {
            ai.pricingPrompt = ai.userPrompt
        }
        if (ai.pricingPrompt.isBlank()) {
            ai.pricingPrompt = defaults.pricingPrompt
        }
        if (ai.pricingModel.isBlank()) {
            ai.pricingModel = defaults.pricingModel
        }
        if (ai.pricingModel == "gpt-4o-mini") {
            ai.pricingModel = defaults.pricingModel
        }
        if (ai.negotiatorModel.isBlank()) {
            ai.negotiatorModel = defaults.negotiatorModel
        }
        if (ai.negotiatorModel == "gpt-4o-mini" || ai.negotiatorModel == "gpt-4.1-nano") {
            // nano misreads refusals ("i wont do 23m") and market talk ("lbin is 95m") — needs mini.
            ai.negotiatorModel = defaults.negotiatorModel
        }
        if (ai.negotiatorPrompt.isBlank()) {
            ai.negotiatorPrompt = defaults.negotiatorPrompt
        } else {
            migrateLegacyNegotiatorPrompt(ai, defaults)
        }
        if (ai.apiKey.isNotBlank() && !ai.enabled) {
            ai.enabled = true
        }
    }

    fun ensureFeatureRegistered(featureId: String, defaultEnabled: Boolean) {
        if (!config.features.containsKey(featureId)) {
            config.features[featureId] = defaultEnabled
            save()
        }
    }

    fun save() {
        Files.writeString(configPath, gson.toJson(config))
    }

    fun isFeatureEnabled(featureId: String, default: Boolean = true): Boolean =
        config.features.getOrDefault(featureId, default)
}
