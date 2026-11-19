package dev.drift.config.gui

import dev.drift.config.ConfigManager
import dev.drift.core.FeatureRegistry

/**
 * Module catalog for the Athen-style config UI.
 * Each category lists modules; selecting one shows settings rows.
 */
object ConfigModules {
    data class Module(
        val id: String,
        val name: String,
        val category: ConfigCategory,
        val description: String,
        /** null = not a simple on/off feature */
        val featureToggleId: String? = null,
        val settings: List<Setting> = emptyList(),
    )

    sealed class Setting {
        abstract val id: String
        abstract val label: String

        data class Toggle(
            override val id: String,
            override val label: String,
            val get: () -> Boolean,
            val set: (Boolean) -> Unit,
        ) : Setting()

        data class IntValue(
            override val id: String,
            override val label: String,
            val get: () -> Int,
            val set: (Int) -> Unit,
            val min: Int,
            val max: Int,
            val step: Int = 1,
        ) : Setting()

        data class LongValue(
            override val id: String,
            override val label: String,
            val get: () -> Long,
            val set: (Long) -> Unit,
            val min: Long,
            val max: Long,
            val step: Long = 1,
        ) : Setting()

        data class Choice(
            override val id: String,
            override val label: String,
            val options: List<String>,
            val get: () -> String,
            val set: (String) -> Unit,
        ) : Setting()

        data class ReadOnly(
            override val id: String,
            override val label: String,
            val get: () -> String,
        ) : Setting()

        data class Action(
            override val id: String,
            override val label: String,
            val button: String,
            val run: () -> Unit,
        ) : Setting()
    }

    fun all(): List<Module> = listOf(
        Module(
            id = "welcome",
            name = "Welcome Message",
            category = ConfigCategory.DISPLAY,
            description = "Chat line when you enter SkyBlock.",
            featureToggleId = "welcome_message",
        ),
        Module(
            id = "trade_overlay",
            name = "Trade Overlay",
            category = ConfigCategory.DISPLAY,
            description = "Pricing panel beside the trade GUI.",
            settings = listOf(
                Setting.Toggle(
                    "show_trade_overlay",
                    "Show trade overlay",
                    { ConfigManager.config.islandLowball.showTradeOverlay },
                    {
                        ConfigManager.config.islandLowball.showTradeOverlay = it
                        ConfigManager.save()
                    },
                ),
                Setting.Toggle(
                    "show_incoming_hud",
                    "Incoming trade HUD",
                    { ConfigManager.config.islandLowball.showIncomingTradeHud },
                    {
                        ConfigManager.config.islandLowball.showIncomingTradeHud = it
                        ConfigManager.save()
                    },
                ),
                Setting.Toggle(
                    "show_session_hud",
                    "Session HUD",
                    { ConfigManager.config.lowball.showSessionHud },
                    {
                        ConfigManager.config.lowball.showSessionHud = it
                        ConfigManager.save()
                    },
                ),
            ),
        ),
        Module(
            id = "visitor_offers",
            name = "Visitor Offers",
            category = ConfigCategory.DISPLAY,
            description = "Browse logged visitor offers from island trades.",
            settings = listOf(
                Setting.Action(
                    "open_history",
                    "Open visitor offers log",
                    "Open",
                    { /* wired by ConfigScreen */ },
                ),
            ),
        ),
        Module(
            id = "island_loop",
            name = "Island Lowball",
            category = ConfigCategory.AUTOMATION,
            description = "Hub ads → island hosting → trade loop.",
            settings = listOf(
                Setting.Toggle(
                    "island_enabled",
                    "Enable island loop",
                    { ConfigManager.config.islandLowball.enabled },
                    {
                        ConfigManager.config.islandLowball.enabled = it
                        ConfigManager.save()
                    },
                ),
                Setting.IntValue(
                    "guests",
                    "Guests before /is",
                    { ConfigManager.config.islandLowball.targetVisitorCount },
                    {
                        ConfigManager.config.islandLowball.targetVisitorCount = it
                        ConfigManager.save()
                    },
                    1,
                    10,
                ),
                Setting.IntValue(
                    "advert_interval",
                    "Advert interval (s)",
                    { ConfigManager.config.islandLowball.hubAdvertIntervalSeconds },
                    {
                        ConfigManager.config.islandLowball.hubAdvertIntervalSeconds = it
                        ConfigManager.save()
                    },
                    3,
                    120,
                ),
                Setting.ReadOnly(
                    "advert_msg",
                    "Advert message",
                    {
                        ConfigManager.config.islandLowball.lowballAdvertMessage
                            .take(28)
                            .ifBlank { "(set with /drift lowball msg)" }
                    },
                ),
                Setting.Choice(
                    "mode",
                    "Trade mode",
                    listOf("TEST", "LIVE"),
                    { ConfigManager.config.islandLowball.tradeMode.uppercase() },
                    {
                        ConfigManager.config.islandLowball.tradeMode = it
                        ConfigManager.save()
                    },
                ),
                Setting.Toggle(
                    "auto_accept",
                    "Auto-accept (LIVE)",
                    { ConfigManager.config.islandLowball.autoAcceptTrade },
                    {
                        ConfigManager.config.islandLowball.autoAcceptTrade = it
                        ConfigManager.save()
                    },
                ),
            ),
        ),
        Module(
            id = "offers",
            name = "Offer Bounds",
            category = ConfigCategory.PRICING,
            description = "First / max offer percent ranges and pay caps.",
            settings = listOf(
                Setting.IntValue(
                    "first_min",
                    "First offer min %",
                    { ConfigManager.config.lowball.firstOfferPercentMin },
                    {
                        ConfigManager.config.lowball.firstOfferPercentMin = it
                        ConfigManager.save()
                    },
                    40,
                    99,
                ),
                Setting.IntValue(
                    "first_max",
                    "First offer max %",
                    { ConfigManager.config.lowball.firstOfferPercentMax },
                    {
                        ConfigManager.config.lowball.firstOfferPercentMax = it
                        ConfigManager.save()
                    },
                    40,
                    99,
                ),
                Setting.IntValue(
                    "max_min",
                    "Max offer min %",
                    { ConfigManager.config.lowball.maxOfferPercentMin },
                    {
                        ConfigManager.config.lowball.maxOfferPercentMin = it
                        ConfigManager.save()
                    },
                    40,
                    99,
                ),
                Setting.IntValue(
                    "max_max",
                    "Max offer max %",
                    { ConfigManager.config.lowball.maxOfferPercentMax },
                    {
                        ConfigManager.config.lowball.maxOfferPercentMax = it
                        ConfigManager.save()
                    },
                    40,
                    99,
                ),
                Setting.IntValue(
                    "anchor_rank",
                    "Anchor price rank",
                    { ConfigManager.config.lowball.anchorPriceRank },
                    {
                        ConfigManager.config.lowball.anchorPriceRank = it
                        ConfigManager.save()
                    },
                    1,
                    10,
                ),
                Setting.Choice(
                    "buy_strategy",
                    "Buying strategy",
                    listOf("AGGRESSIVE_LOWBALL", "MODERATE_LOWBALL", "CONSERVATIVE_LOWBALL"),
                    { ConfigManager.config.lowball.buyingStrategy },
                    {
                        ConfigManager.config.lowball.buyingStrategy = it
                        ConfigManager.save()
                    },
                ),
                Setting.Choice(
                    "sell_strategy",
                    "Selling strategy",
                    listOf("FAST_SALE", "BALANCED_SALE", "MAX_VALUE"),
                    { ConfigManager.config.lowball.sellingStrategy },
                    {
                        ConfigManager.config.lowball.sellingStrategy = it
                        ConfigManager.save()
                    },
                ),
            ),
        ),
        Module(
            id = "excludes",
            name = "Exclusions",
            category = ConfigCategory.PRICING,
            description = "Item name terms Drift will not buy.",
            settings = listOf(
                Setting.ReadOnly(
                    "terms",
                    "Excluded terms",
                    {
                        ConfigManager.config.lowball.excludedItemTerms
                            .joinToString(", ")
                            .ifBlank { "(none)" }
                            .take(32)
                    },
                ),
                Setting.ReadOnly(
                    "hint",
                    "Edit via command",
                    { "/drift lowball exclude set …" },
                ),
            ),
        ),
        Module(
            id = "chat_agent",
            name = "Chat Agent",
            category = ConfigCategory.NEGOTIATOR,
            description = "Public chat, timeouts, and reply pacing.",
            settings = listOf(
                Setting.Toggle(
                    "public_chat",
                    "Public island chat",
                    { ConfigManager.config.islandLowball.negotiatorUsePublicChat },
                    {
                        ConfigManager.config.islandLowball.negotiatorUsePublicChat = it
                        ConfigManager.save()
                    },
                ),
                Setting.IntValue(
                    "timeout",
                    "Negotiate timeout (s)",
                    { ConfigManager.config.islandLowball.negotiateTimeoutSeconds },
                    {
                        ConfigManager.config.islandLowball.negotiateTimeoutSeconds = it
                        ConfigManager.save()
                    },
                    15,
                    600,
                    5,
                ),
                Setting.LongValue(
                    "cooldown",
                    "Reply cooldown (ms)",
                    { ConfigManager.config.islandLowball.negotiatorReplyCooldownMs },
                    {
                        ConfigManager.config.islandLowball.negotiatorReplyCooldownMs = it
                        ConfigManager.save()
                    },
                    500,
                    30_000,
                    250,
                ),
                Setting.ReadOnly(
                    "queue",
                    "Queue hold line",
                    {
                        ConfigManager.config.islandLowball.queueHoldMessage.take(28)
                    },
                ),
            ),
        ),
        Module(
            id = "ai_pricing",
            name = "AI Pricing",
            category = ConfigCategory.NEGOTIATOR,
            description = "LLM models for pricing and negotiation.",
            settings = listOf(
                Setting.Toggle(
                    "ai_enabled",
                    "Enable AI pricing",
                    { ConfigManager.config.aiPricing.enabled },
                    {
                        ConfigManager.config.aiPricing.enabled = it
                        ConfigManager.save()
                    },
                ),
                Setting.ReadOnly(
                    "pricing_model",
                    "Pricing model",
                    { ConfigManager.config.aiPricing.pricingModel },
                ),
                Setting.ReadOnly(
                    "nego_model",
                    "Negotiator model",
                    { ConfigManager.config.aiPricing.negotiatorModel },
                ),
                Setting.ReadOnly(
                    "key_hint",
                    "API key",
                    {
                        if (ConfigManager.config.aiPricing.apiKey.isBlank()) {
                            "(set in config.json)"
                        } else {
                            "•••• configured"
                        }
                    },
                ),
            ),
        ),
    )

    fun forCategory(category: ConfigCategory, query: String = ""): List<Module> {
        val q = query.trim()
        return all()
            .filter { it.category == category }
            .filter {
                q.isEmpty() ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.description.contains(q, ignoreCase = true)
            }
            .sortedBy { it.name }
    }

    fun featureEnabled(module: Module): Boolean? {
        val id = module.featureToggleId ?: return null
        return FeatureRegistry.isFeatureEnabled(id) ||
            ConfigManager.config.features.getOrDefault(id, true)
    }

    fun setFeatureEnabled(module: Module, enabled: Boolean) {
        val id = module.featureToggleId ?: return
        FeatureRegistry.setEnabled(id, enabled)
    }
}
