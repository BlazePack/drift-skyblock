package dev.drift.data.ai

import dev.drift.config.ConfigManager
import dev.drift.data.pricing.LowballOffer
import dev.drift.util.CoinFormat

/** Deterministic negotiator flow (Negotiator Agent Path.drawio). LLM fills gaps only. */
object NegotiationPlaybook {
    enum class OpeningMode { OFFER, PRICE_LINE }

    data class State(
        val firstOffer: Double,
        val maxOffer: Double,
        val anchorPrice: Double,
        val currentOurOffer: Double?,
        val counterRound: Int,
        val maxCounterRounds: Int,
        val offerFirstAskCount: Int,
        val openingMode: OpeningMode,
        val openingWasPriceLine: Boolean,
        val awaitingVisitorCounter: Boolean,
    )

    data class HandleResult(
        val turn: NegotiatorTurn,
        val newOurOffer: Double? = null,
        val incrementCounter: Boolean = false,
        val awaitingCounter: Boolean = false,
        val incrementOfferFirstAsk: Boolean = false,
    )

    fun openingModeFromConfig(): OpeningMode = runCatching {
        when (ConfigManager.config.islandLowball.negotiatorOpeningMode.trim().uppercase()) {
            "PRICE", "PRICE_LINE", "PRICE LINE" -> OpeningMode.PRICE_LINE
            else -> OpeningMode.OFFER
        }
    }.getOrDefault(OpeningMode.OFFER)

    fun stateFrom(
        firstOffer: Double,
        maxOffer: Double,
        anchorPrice: Double,
        currentOurOffer: Double? = null,
        counterRound: Int = 0,
        maxCounterRounds: Int = 2,
        offerFirstAskCount: Int = 0,
        openingMode: OpeningMode = openingModeFromConfig(),
        openingWasPriceLine: Boolean = openingMode == OpeningMode.PRICE_LINE,
        awaitingVisitorCounter: Boolean = false,
    ): State = State(
        firstOffer = firstOffer,
        maxOffer = maxOffer.coerceAtLeast(firstOffer),
        anchorPrice = anchorPrice,
        currentOurOffer = currentOurOffer ?: if (openingWasPriceLine) firstOffer else null,
        counterRound = counterRound,
        maxCounterRounds = maxCounterRounds.coerceIn(1, 4),
        offerFirstAskCount = offerFirstAskCount,
        openingMode = openingMode,
        openingWasPriceLine = openingWasPriceLine,
        awaitingVisitorCounter = awaitingVisitorCounter,
    )

    fun maxCounterRoundsForAsk(visitorAsk: Double, state: State): Int {
        val span = (state.maxOffer - state.firstOffer).coerceAtLeast(1.0)
        val gap = (visitorAsk - state.firstOffer).coerceAtLeast(0.0)
        return if (gap / span > 0.45) 2 else 1
    }

    fun openingTurn(itemName: String, offer: LowballOffer): HandleResult {
        val mode = openingModeFromConfig()
        val line = when (mode) {
            OpeningMode.OFFER -> runCatching {
                ConfigManager.config.islandLowball.negotiatorOpeningWord.trim().ifBlank { "offer" }
            }.getOrDefault("offer")
            OpeningMode.PRICE_LINE -> formatOpeningPriceLine(itemName, offer.suggestedOffer)
        }
        val newOffer = if (mode == OpeningMode.PRICE_LINE) offer.suggestedOffer else null
        return HandleResult(
            turn = NegotiatorTurn(line, NegotiatorAction.CHAT),
            newOurOffer = newOffer,
        )
    }

    fun formatOpeningPriceLine(itemName: String, price: Double): String {
        val template = runCatching {
            ConfigManager.config.islandLowball.negotiatorOpeningPriceTemplate
        }.getOrDefault("ill do {price} for the {item}")
        return formatTemplate(template, price, chatItemLabel(itemName))
    }

    fun handleVisitorMessage(text: String, state: State, itemName: String, offer: LowballOffer): HandleResult? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        if (state.openingMode == OpeningMode.OFFER && !state.openingWasPriceLine && state.currentOurOffer == null) {
            if (isOfferFirstRequest(trimmed)) {
                return if (state.offerFirstAskCount < 1) {
                    HandleResult(
                        turn = NegotiatorTurn(offerFirstRefusalLine(), NegotiatorAction.CHAT),
                        incrementOfferFirstAsk = true,
                    )
                } else {
                    priceOfferTurn(itemName, offer.suggestedOffer)
                }
            }
        }

        val parsedPrice = parseCoinsWithContext(trimmed, state.anchorPrice)

        if (isHardDecline(trimmed)) {
            return HandleResult(NegotiatorTurn("alr", NegotiatorAction.DECLINE))
        }

        if (parsedPrice != null) {
            return when (classifyPriceMention(trimmed)) {
                PriceMention.NEGATED -> handleNegatedPrice(parsedPrice, state, offer)
                PriceMention.MARKET_REF -> handleMarketReference(state, offer)
                PriceMention.PLAIN -> handleVisitorPrice(parsedPrice, trimmed, state, offer)
            }
        }

        if (isAcceptance(trimmed, state)) {
            val agreed = (state.currentOurOffer ?: offer.suggestedOffer).coerceAtMost(offer.maxOffer)
            return HandleResult(NegotiatorTurn("bet", NegotiatorAction.AGREED, CoinFormat.roundTradePrice(agreed)))
        }

        if (isRejection(trimmed) && !state.awaitingVisitorCounter) {
            return HandleResult(
                turn = NegotiatorTurn(askCounterLine(), NegotiatorAction.CHAT),
                awaitingCounter = true,
            )
        }

        return null
    }

    enum class PriceMention { PLAIN, NEGATED, MARKET_REF }

    /**
     * "i wont do 23m" is a refusal of our offer, NOT them offering 23m.
     * "bro lbin is 95m" is market info, NOT a counter-offer.
     */
    fun classifyPriceMention(text: String): PriceMention {
        val t = text.lowercase().trim()
        val negations = listOf(
            "wont", "won't", "will not", "cant", "can't", "cannot", "not doing",
            "not gonna", "not selling for", "never", "no way", "not for",
            "more than", "at least", "atleast", "minimum", "lowest i", "lowest ill",
            "lowest i'll", "im asking", "i'm asking", "asking for", "i want", "need",
        )
        if (negations.any { t.contains(it) }) return PriceMention.NEGATED

        val marketRefs = listOf(
            "lbin", "lowest bin", "low bin", "bin is", "bin's", "ah is", "auction is",
            "worth", "goes for", "going for", "sells for", "sold for", "sell for", "price is",
            "valued", "value is", "npc", "on ah", "on the ah",
        )
        if (marketRefs.any { t.contains(it) }) return PriceMention.MARKET_REF

        return PriceMention.PLAIN
    }

    /** Refusal containing a price ("i wont do 23m") — never agree; ask their number or decline. */
    private fun handleNegatedPrice(price: Double, state: State, offer: LowballOffer): HandleResult {
        if (!state.awaitingVisitorCounter) {
            return HandleResult(
                turn = NegotiatorTurn(askCounterLine(), NegotiatorAction.CHAT),
                awaitingCounter = true,
            )
        }
        // Already asked for a counter — "at least 80m" style floor above our max means no deal.
        if (price > offer.maxOffer && state.counterRound >= state.maxCounterRounds) {
            return HandleResult(NegotiatorTurn("cant do that sry", NegotiatorAction.DECLINE))
        }
        val current = state.currentOurOffer ?: offer.suggestedOffer
        val next = nextCounterOffer(current, price, offer.maxOffer)
        if (next <= current) {
            return HandleResult(NegotiatorTurn(counterLine(current), NegotiatorAction.CHAT))
        }
        return HandleResult(
            turn = NegotiatorTurn(counterLine(next), NegotiatorAction.CHAT),
            newOurOffer = next,
            incrementCounter = true,
        )
    }

    /** "lbin is 95m" — market talk, not an offer. Hold position briefly. */
    private fun handleMarketReference(state: State, offer: LowballOffer): HandleResult {
        val current = state.currentOurOffer ?: offer.suggestedOffer
        return HandleResult(
            turn = NegotiatorTurn("max ${casualCoins(current)}", NegotiatorAction.CHAT),
        )
    }

    private fun handleVisitorPrice(
        price: Double,
        text: String,
        state: State,
        offer: LowballOffer,
    ): HandleResult {
        if (price <= offer.maxOffer) {
            return HandleResult(
                NegotiatorTurn("ok", NegotiatorAction.AGREED, CoinFormat.roundTradePrice(price)),
            )
        }

        if (isRejection(text)) {
            return HandleResult(
                turn = NegotiatorTurn(askCounterLine(), NegotiatorAction.CHAT),
                awaitingCounter = true,
            )
        }

        if (state.counterRound >= state.maxCounterRounds) {
            return HandleResult(NegotiatorTurn("cant do that sry", NegotiatorAction.DECLINE))
        }

        val current = state.currentOurOffer ?: offer.suggestedOffer
        val next = nextCounterOffer(current, price, offer.maxOffer)
        if (state.currentOurOffer != null && next <= current) {
            return HandleResult(
                turn = NegotiatorTurn(counterLine(current), NegotiatorAction.CHAT),
                incrementCounter = true,
            )
        }
        return HandleResult(
            turn = NegotiatorTurn(counterLine(next), NegotiatorAction.CHAT),
            newOurOffer = next,
            incrementCounter = true,
        )
    }

    /** Short counter phrasing — "alr 82m" not "ok ok how about 82m". */
    fun counterLine(price: Double): String = "alr ${casualCoins(price)}"

    /**
     * After "offer" with no price yet, ignore filler ("?", "hi") — wait for a real counter
     * or offer-first ask instead of spamming the LLM.
     */
    fun shouldEngageLlm(text: String, state: State): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (isHardDecline(trimmed) || isOfferFirstRequest(trimmed)) return true
        if (parseCoinsWithContext(trimmed, state.anchorPrice) != null) return true
        if (isAcceptance(trimmed, state) || isRejection(trimmed)) return true
        if (state.currentOurOffer == null && state.openingMode == OpeningMode.OFFER) {
            return false
        }
        val t = trimmed.lowercase()
        if (t.length <= 3) return false
        val filler = setOf("?", "??", "hi", "hey", "yo", "ok", "k", "lol", "hm", "hmm")
        if (filler.contains(t)) return false
        return true
    }

    fun fallbackCounterTurn(
        itemName: String,
        offer: LowballOffer,
        history: List<NegotiatorAiClient.ChatMessage>,
        state: State,
    ): NegotiatorTurn {
        val lastUser = history.lastOrNull { it.role == "user" }?.content.orEmpty()
        handleVisitorMessage(lastUser, state, itemName, offer)?.let { return it.turn }
        val our = state.currentOurOffer ?: offer.suggestedOffer
        // Rotate phrasing so repeated fallbacks never produce the same chat line.
        val templates = listOf(
            "alr {price}",
            "{price}",
            "can do {price}",
            "max {price}",
        )
        val idx = history.count { it.role == "assistant" } % templates.size
        return NegotiatorTurn(formatTemplate(templates[idx], our, chatItemLabel(itemName)), NegotiatorAction.CHAT)
    }

    fun postProcessTurn(raw: NegotiatorTurn, state: State, offer: LowballOffer): NegotiatorTurn {
        var message = raw.message.trim()
        var action = raw.action
        var agreed = raw.agreedPrice

        if (action == NegotiatorAction.AGREED) {
            val p = (agreed ?: state.currentOurOffer ?: offer.suggestedOffer)
                .coerceIn(offer.suggestedOffer, offer.maxOffer)
            agreed = CoinFormat.roundTradePrice(p)
            if (message.isBlank()) message = "bet"
        }

        if (action == NegotiatorAction.CHAT && message.isBlank()) message = "?"

        return NegotiatorTurn(message, action, agreed)
    }

    fun nextCounterOffer(current: Double, visitorAsk: Double, maxOffer: Double): Double {
        val target = if (visitorAsk <= maxOffer) {
            (current + visitorAsk) / 2.0
        } else {
            current + (maxOffer - current) * 0.35
        }
        return CoinFormat.roundTradePrice(target.coerceIn(current, maxOffer))
    }

    private fun priceOfferTurn(itemName: String, firstOffer: Double): HandleResult =
        HandleResult(
            turn = NegotiatorTurn(formatOpeningPriceLine(itemName, firstOffer), NegotiatorAction.CHAT),
            newOurOffer = firstOffer,
        )

    fun offerFirstRefusalLine(): String = runCatching {
        ConfigManager.config.islandLowball.negotiatorOfferFirstRefusal.trim().ifBlank { "no you" }
    }.getOrDefault("no you")

    fun askCounterLine(): String = runCatching {
        ConfigManager.config.islandLowball.negotiatorAskCounterTemplate.trim().ifBlank { "counter?" }
    }.getOrDefault("counter?")

    fun isOfferFirstRequest(text: String): Boolean {
        val t = text.lowercase().trim()
        if (t.contains("wont offer") || t.contains("won't offer") || t.contains("not offer")) return false
        return listOf(
            "you offer", "u offer", "offer first", "your offer", "you go first",
            "u go first", "whats your offer", "what's your offer", "wya offer",
        ).any { t.contains(it) } || t == "offer?"
    }

    fun isAcceptance(text: String, state: State): Boolean {
        val t = text.lowercase().trim()
        if (t.length > 120) return false
        if (hasAcceptanceBlockers(t)) return false
        if (!canAcceptWithoutExplicitPrice(state) && NegotiationPlaybook.parseCoinsFromText(t) == null) {
            return false
        }
        if (looksLikeSoftAgreement(t)) return true
        return listOf(
            "deal", "ok deal", "sure", "works for me", "bet", "aight", "alright",
            "ye", "yeah", "yep", "yes", "fine", "good", "send trade",
        ).any { t == it || t.endsWith(" $it") }
    }

    /** Standalone ok/okay/trade me — not prefix-matched to avoid "ok but too low". */
    private fun hasAcceptanceBlockers(text: String): Boolean {
        if (text.contains("no deal") || text.contains("doesn't work") || text.contains("doesnt work")) {
            return true
        }
        return listOf(
            "but", "tho", "though", "however", "nty", "pass", "too low", "nah", "nope",
            "can't", "cant", "not enough", "no ty", "no thanks", "wont", "won't",
            "i dont", "i don't", "never",
        ).any { text.contains(it) }
    }

    private fun canAcceptWithoutExplicitPrice(state: State): Boolean =
        state.openingWasPriceLine || state.currentOurOffer != null

    fun isAcceptance(text: String): Boolean = isAcceptance(text, stateFrom(
        firstOffer = 1.0,
        maxOffer = 1.0,
        anchorPrice = 1.0,
        openingWasPriceLine = true,
    ))

    fun isRejection(text: String): Boolean {
        val t = text.lowercase()
        return listOf(
            "nty", "no ty", "no thanks", "too low", "pass", "nah", "nope", "no way",
            "cant do", "can't do", "not enough", "wont do", "won't do", "i wont", "i won't",
        ).any { t.contains(it) }
    }

    fun isHardDecline(text: String): Boolean {
        val t = text.lowercase()
        return listOf("leave", "get out", "stop", "report").any { t.contains(it) }
    }

    fun looksLikeSoftAgreement(text: String): Boolean {
        val t = text.lowercase()
        return (t.contains("deal") || t.contains("works") || t.contains("sure")) &&
            !t.contains("no deal") && !t.contains("doesn't work")
    }

    fun parseCoinsFromText(text: String): Double? {
        val lower = text.lowercase()
        Regex("""(\d+(?:\.\d+)?)\s*([kmb])\b""").findAll(lower).forEach { m ->
            CoinFormat.parse(m.groupValues[1] + m.groupValues[2])?.let { if (it >= 1_000) return it }
        }
        Regex("""(\d{1,3}(?:,\d{3})+(?:\.\d+)?)""").findAll(lower).forEach { m ->
            CoinFormat.parse(m.groupValues[1])?.let { if (it >= 1_000) return it }
        }
        return null
    }

    /**
     * Also handles suffix-less prices like "170" / "yes 170" (the Daedalus incident:
     * visitor said "170" meaning 170m and it parsed as nothing). The scale (k/m/b) is
     * inferred from [referencePrice] — whichever magnitude lands closest in log-space.
     */
    fun parseCoinsWithContext(text: String, referencePrice: Double): Double? {
        parseCoinsFromText(text)?.let { return it }
        if (referencePrice <= 0) return null
        val words = text.lowercase().trim().split(Regex("""\s+"""))
        // Only short messages — a bare number in a long sentence is rarely a price.
        if (words.isEmpty() || words.size > 4) return null
        val stopFollowers = setOf(
            "low", "high", "u", "you", "me", "sec", "secs", "min", "mins",
            "star", "stars", "hpb", "hpbs",
        )
        for ((i, w) in words.withIndex()) {
            val n = Regex("""^(\d{1,3}(?:\.\d+)?)$""").find(w)?.groupValues?.get(1)?.toDoubleOrNull()
                ?: continue
            if (n <= 0) continue
            if (words.size > 1 && n < 10) continue
            if (words.getOrNull(i + 1) in stopFollowers) continue
            val candidate = listOf(n * 1_000, n * 1_000_000, n * 1_000_000_000)
                .minByOrNull { kotlin.math.abs(kotlin.math.ln(it / referencePrice)) }
                ?: continue
            if (candidate < 10_000) continue
            if (candidate < referencePrice * 0.05 || candidate > referencePrice * 60) continue
            return candidate
        }
        return null
    }

    fun chatItemLabel(itemName: String): String {
        val words = itemName.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        val drop = setOf(
            "shiny", "heroic", "fierce", "heated", "ancient", "legendary", "epic", "rare",
            "uncommon", "common", "special", "very", "highly",
        )
        return words.dropWhile { it.lowercase() in drop }.joinToString(" ").ifBlank { itemName }.lowercase()
    }

    fun casualCoins(value: Double): String = CoinFormat.formatTradeEntry(value)

    fun formatTemplate(template: String, price: Double, itemLabel: String): String =
        template
            .replace("{price}", casualCoins(price), ignoreCase = true)
            .replace("{item}", itemLabel, ignoreCase = true)

    fun buildContextSection(state: State, itemName: String, offer: LowballOffer): String = buildString {
        appendLine("negotiation_state:")
        appendLine("  opening_mode: ${state.openingMode}")
        appendLine("  first_offer: ${offer.suggestedOffer.toLong()}")
        appendLine("  max_offer: ${offer.maxOffer.toLong()}")
        appendLine("  anchor_price: ${state.anchorPrice.toLong()}")
        appendLine("  current_our_offer: ${(state.currentOurOffer ?: 0).toLong()}")
        appendLine("  counter_round: ${state.counterRound}/${state.maxCounterRounds}")
        appendLine("  offer_first_ask_count: ${state.offerFirstAskCount}")
        appendLine("  awaiting_visitor_counter: ${state.awaitingVisitorCounter}")
        appendLine("  chat_item_name: ${chatItemLabel(itemName)}")
    }
}
