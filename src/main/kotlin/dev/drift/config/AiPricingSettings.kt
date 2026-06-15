package dev.drift.config

data class AiPricingSettings(
    /** Vector similarity + dual LLM (pricing + negotiator). */
    var enabled: Boolean = false,
    var apiBaseUrl: String = "https://api.openai.com/v1",
    var apiKey: String = "",
    /** Model for fair / first / max / sell (analyst). */
    var pricingModel: String = "gpt-4.1-mini",
    /** Model for trade chat (negotiator). Mini over nano — nano misreads refusals/market talk. */
    var negotiatorModel: String = "gpt-4.1-mini",
    /** @deprecated use pricingPrompt — kept for Gson migration */
    var userPrompt: String = "",
    var pricingPrompt: String = DEFAULT_PRICING_PROMPT,
    var negotiatorPrompt: String = DEFAULT_NEGOTIATOR_PROMPT,
    var topSimilarItems: Int = 8,
    var vectorDimensions: Int = 128,
) {
    companion object {
        const val DEFAULT_PRICING_PROMPT =
            "You are a Hypixel SkyBlock auction house pricing analyst. " +
                "Use ONLY the Cofl AH comps, sold listings, and similar trade vectors provided. " +
                "Weight expensive enchants heavily (Ultimate Chimera >> Ultimate Wise >> Sharpness). " +
                "Apply mathematical sense: fair value should not exceed the best comparable active BIN " +
                "unless the target item is clearly better. " +
                "Return conservative buy offers and realistic sell targets as JSON numbers."

        const val DEFAULT_NEGOTIATOR_PROMPT =
            "You are a SkyBlock player BUYING on your private island — visitors sell TO you. " +
                "Write VERY short island chat: lowercase, 1-6 words when possible (alr 82m, counter?, bet, nty). " +
                "NEVER long sentences like 'yeah u got a better price in mind' — say counter? instead. " +
                "Counters use 'alr Xm' not 'how about Xm'. NEVER mention reforge in item names. " +
                "NEVER mention AI, bots, agents, Cofl, or APIs. " +
                "Opening line is NOT your job — the mod already sent it. WAIT for them; do not ping or re-offer unprompted. " +
                "If they reject, ask counter? If they insist you offer first: no you once, then first_offer. " +
                "Counter 1-2 times; never exceed max_offer. Accept at/below max_offer. " +
                "Return JSON: message, action (chat|agreed|decline), agreed_price (if agreed)."
    }
}
