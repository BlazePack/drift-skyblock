package dev.drift.config

data class AiPricingSettings(
    /** LLM fallback for the negotiator (playbook handles most turns without it). */
    var enabled: Boolean = false,
    var apiBaseUrl: String = "https://api.openai.com/v1",
    var apiKey: String = "",
    /** Model for trade chat (negotiator). Mini over nano — nano misreads refusals/market talk. */
    var negotiatorModel: String = "gpt-4.1-mini",
    var negotiatorPrompt: String = DEFAULT_NEGOTIATOR_PROMPT,
) {
    companion object {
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
