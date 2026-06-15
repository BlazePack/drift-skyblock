package dev.drift.data.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import dev.drift.data.pricing.BundleOfferResult
import dev.drift.data.pricing.LowballOffer
import dev.drift.data.pricing.MarketEvidence
import dev.drift.data.pricing.PriceEstimate
import dev.drift.util.HttpFetch
import org.slf4j.LoggerFactory

object NegotiatorAiClient {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-ai-negotiator")

    data class ChatMessage(val role: String, val content: String)

    fun chatLine(itemName: String, estimate: PriceEstimate, offer: LowballOffer?): String? =
        converse(itemName, estimate, offer, emptyList(), opening = true)?.message

    fun converse(
        itemName: String,
        estimate: PriceEstimate,
        offer: LowballOffer?,
        history: List<ChatMessage>,
        opening: Boolean,
        recentChat: List<String> = emptyList(),
        bundle: BundleOfferResult? = null,
        revealBundleDiscount: Boolean = false,
        ping: Boolean = false,
        visitorName: String? = null,
        negotiation: NegotiationPlaybook.State? = null,
        marketEvidence: MarketEvidence? = null,
    ): NegotiatorTurn? {
        if (opening && offer != null) {
            return NegotiationPlaybook.openingTurn(itemName, offer).turn
        }
        if (offer != null && negotiation != null) {
            val lastUser = history.lastOrNull { it.role == "user" }?.content.orEmpty()
            NegotiationPlaybook.handleVisitorMessage(lastUser, negotiation, itemName, offer)?.let { handled ->
                return NegotiationPlaybook.postProcessTurn(handled.turn, negotiation, offer)
            }
        }
        val cfg = ConfigManager.config.aiPricing
        if (!cfg.enabled || cfg.apiKey.isBlank() || offer == null || negotiation == null) {
            return fallbackTurn(itemName, estimate, offer, history, negotiation)
        }

        val url = cfg.apiBaseUrl.trimEnd('/') + "/chat/completions"
        val payload = buildConversePayload(
            itemName, estimate, offer, history, recentChat, cfg.negotiatorModel,
            cfg.negotiatorPrompt, bundle, revealBundleDiscount, ping, visitorName, negotiation, marketEvidence,
        )
        val response = HttpFetch.post(
            url,
            payload,
            mapOf("Authorization" to "Bearer ${cfg.apiKey}"),
            timeoutSeconds = 90,
        )
        val raw = response?.let { parseTurn(it) }
            ?: fallbackTurn(itemName, estimate, offer, history, negotiation)
            ?: return null
        return NegotiationPlaybook.postProcessTurn(raw, negotiation, offer)
    }

    fun converseInterrupt(
        waitingPlayer: String,
        activePlayer: String,
        visitorMessage: String,
        recentChat: List<String> = emptyList(),
    ): NegotiatorTurn? {
        val cfg = ConfigManager.config.aiPricing
        if (!cfg.enabled || cfg.apiKey.isBlank()) {
            return NegotiatorTurn("one sec still with $activePlayer", NegotiatorAction.CHAT)
        }
        val messages = JsonArray()
        messages.add(msg("system", "You are a SkyBlock player. One short public line. No AI talk."))
        messages.add(
            msg(
                "user",
                "Visitor $waitingPlayer said: \"$visitorMessage\" while you negotiate with $activePlayer. " +
                    "Tell them to wait briefly.",
            ),
        )
        val root = JsonObject().apply {
            addProperty("model", cfg.negotiatorModel)
            add("messages", messages)
            addProperty("temperature", 0.4)
            add("response_format", jsonSchema())
        }
        val body = HttpFetch.post(
            url = cfg.apiBaseUrl.trimEnd('/') + "/chat/completions",
            body = root.toString(),
            headers = mapOf("Authorization" to "Bearer ${cfg.apiKey}"),
            timeoutSeconds = 45,
        ) ?: return NegotiatorTurn("one sec", NegotiatorAction.CHAT)
        return parseTurn(body) ?: NegotiatorTurn("one sec", NegotiatorAction.CHAT)
    }

    fun visitorMessageForHistory(
        text: String,
        ourOffer: Double?,
        marketEvidence: MarketEvidence?,
    ): String {
        val offerNote = ourOffer?.let { " (our last offer ~${it.toLong()})" }.orEmpty()
        return text.trim() + offerNote
    }

    fun looksLikeSoftAgreement(text: String): Boolean = NegotiationPlaybook.looksLikeSoftAgreement(text)

    fun fallbackLine(itemName: String, estimate: PriceEstimate, offer: LowballOffer?): String {
        if (offer == null) return "nty"
        return NegotiationPlaybook.formatOpeningPriceLine(itemName, offer.suggestedOffer)
    }

    private fun fallbackTurn(
        itemName: String,
        estimate: PriceEstimate,
        offer: LowballOffer?,
        history: List<ChatMessage>,
        negotiation: NegotiationPlaybook.State?,
    ): NegotiatorTurn? {
        if (offer == null) return NegotiatorTurn("nty", NegotiatorAction.DECLINE)
        val state = negotiation ?: NegotiationPlaybook.stateFrom(
            firstOffer = offer.suggestedOffer,
            maxOffer = offer.maxOffer,
            anchorPrice = estimate.anchorPrice ?: offer.fairValue,
        )
        val lastUser = history.lastOrNull { it.role == "user" }?.content.orEmpty()
        NegotiationPlaybook.handleVisitorMessage(lastUser, state, itemName, offer)?.let { return it.turn }
        return NegotiationPlaybook.fallbackCounterTurn(itemName, offer, history, state)
    }

    private fun buildConversePayload(
        itemName: String,
        estimate: PriceEstimate,
        offer: LowballOffer,
        history: List<ChatMessage>,
        recentChat: List<String>,
        model: String,
        systemPrompt: String,
        bundle: BundleOfferResult?,
        revealBundleDiscount: Boolean,
        ping: Boolean,
        visitorName: String?,
        negotiation: NegotiationPlaybook.State,
        marketEvidence: MarketEvidence?,
    ): String {
        val sb = StringBuilder()
        sb.appendLine(systemPrompt.ifBlank { dev.drift.config.AiPricingSettings.DEFAULT_NEGOTIATOR_PROMPT })
        sb.appendLine()
        sb.appendLine("=== hard rules (always apply) ===")
        sb.appendLine("- NEVER action=agreed when their message contains wont/won't/cant/can't/no/not/never near a price — that is a REFUSAL.")
        sb.appendLine("- 'lbin is X' / 'lowest bin is X' / 'worth X' is market info, NOT their offer. AH lbins are often manipulated; trust the sold comps you were given.")
        sb.appendLine("- never go above max_offer for any reason.")
        sb.appendLine("- never repeat your previous chat line word-for-word (server blocks duplicates).")
        sb.appendLine("- be patient: wait for them; never ping or re-offer unprompted; hold your offer instead of moving.")
        sb.appendLine("- rejections → counter? (never 'better price in mind' or long questions). counters → alr Xm.")
        sb.appendLine()
        sb.appendLine("=== pricing (step 1 inputs) ===")
        sb.appendLine("anchor_price: ${(estimate.anchorPrice ?: offer.fairValue).toLong()}")
        sb.appendLine("ideal_lowball / first_offer: ${offer.suggestedOffer.toLong()}")
        sb.appendLine("max_offer: ${offer.maxOffer.toLong()}")
        sb.appendLine("fair_value: ${offer.fairValue.toLong()}")
        marketEvidence?.toPromptSection()?.let { sb.appendLine(it) }
        sb.appendLine(NegotiationPlaybook.buildContextSection(negotiation, itemName, offer))
        if (bundle != null && bundle.items.size > 1) {
            sb.appendLine("bundle: ${bundle.items.size} items, total first ${bundle.totalFirstOffer.toLong()}, max ${bundle.totalMaxOffer.toLong()}")
            if (revealBundleDiscount) {
                sb.appendLine("bundle_discount_percent: ${bundle.bundleDiscountPercent}")
            }
        }
        if (recentChat.isNotEmpty()) {
            sb.appendLine("recent_island_chat:")
            recentChat.takeLast(16).forEach { sb.appendLine("  $it") }
        }
        if (ping) sb.appendLine("instruction: visitor silent — say nothing or a single ? only. NEVER include a price.")
        visitorName?.let { sb.appendLine("visitor_ign: $it") }

        val messages = JsonArray()
        messages.add(msg("system", sb.toString()))
        for (h in history.takeLast(24)) {
            messages.add(msg(h.role, h.content))
        }
        if (history.isEmpty()) {
            messages.add(msg("user", "(visitor has not typed yet — wait for their message)"))
        }

        val root = JsonObject().apply {
            addProperty("model", model)
            add("messages", messages)
            addProperty("temperature", 0.35)
            add("response_format", jsonSchema())
        }
        return root.toString()
    }

    private fun jsonSchema(): JsonObject = JsonObject().apply {
        addProperty("type", "json_schema")
        add("json_schema", JsonObject().apply {
            addProperty("name", "negotiator_turn")
            addProperty("strict", true)
            add("schema", JsonObject().apply {
                addProperty("type", "object")
                add("properties", JsonObject().apply {
                    add("message", JsonObject().apply { addProperty("type", "string") })
                    add("action", JsonObject().apply {
                        addProperty("type", "string")
                        add("enum", JsonArray().apply {
                            add("chat")
                            add("agreed")
                            add("decline")
                        })
                    })
                    add("agreed_price", JsonObject().apply {
                        add("type", JsonArray().apply {
                            add("number")
                            add("null")
                        })
                    })
                })
                // OpenAI strict mode requires EVERY property in `required` (caused HTTP 400s).
                add("required", JsonArray().apply {
                    add("message")
                    add("action")
                    add("agreed_price")
                })
                addProperty("additionalProperties", false)
            })
        })
    }

    private fun parseTurn(body: String): NegotiatorTurn? = try {
        val content = JsonParser.parseString(body).asJsonObject
            .getAsJsonArray("choices")?.get(0)?.asJsonObject
            ?.getAsJsonObject("message")?.get("content")?.asString ?: return null
        val json = JsonParser.parseString(content).asJsonObject
        val message = json.get("message")?.asString.orEmpty()
        val action = when (json.get("action")?.asString?.lowercase()) {
            "agreed" -> NegotiatorAction.AGREED
            "decline" -> NegotiatorAction.DECLINE
            else -> NegotiatorAction.CHAT
        }
        val agreed = json.get("agreed_price")?.let { el ->
            when {
                el.isJsonNull -> null
                el.isJsonPrimitive && el.asJsonPrimitive.isNumber -> el.asDouble
                el.isJsonArray && el.asJsonArray.size() > 0 -> el.asJsonArray[0].asDouble
                else -> null
            }
        }
        NegotiatorTurn(message, action, agreed)
    } catch (e: Exception) {
        log.warn("Failed to parse negotiator response", e)
        null
    }

    private fun msg(role: String, content: String): JsonObject = JsonObject().apply {
        addProperty("role", role)
        addProperty("content", content)
    }
}
