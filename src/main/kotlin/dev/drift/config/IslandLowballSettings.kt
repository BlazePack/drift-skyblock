package dev.drift.config

/**
 * Full AFK island lowball loop (14-step flow). When [enabled], legacy held-item HUD paths are off.
 */
data class IslandLowballSettings(
    var enabled: Boolean = false,
    /** Hub chat template (legacy). Used if [hubAdvertTemplates] is empty. %PURSE% = purse ~100M. */
    var hubAdvertTemplate: String = "Lowballing with %PURSE%, Visit Me!!",
    /**
     * `/drift lowball msg` — use `{purse}` for purse (100M rounded, e.g. 2.2B).
     * Separate multiple messages with `;`.
     */
    var lowballAdvertMessage: String = "Lowballing {purse}, visit me!!",
    /** Rotating hub adverts (%PURSE%). Legacy island loop. */
    var hubAdvertTemplates: MutableList<String> = defaultHubAdverts(),
    /** Five (x,y,z) waypoints near hub spawn — ping-pong path, pass-through. */
    var hubWaypoints: MutableList<String> = defaultHubWaypoints(),
    /** Seconds between hub advert chat lines while waiting for visitors. */
    var hubAdvertIntervalSeconds: Int = 10,
    /** Walk at least this many blocks from hub spawn before first advert. */
    var hubMinWalkBlocks: Double = 10.0,
    /** Random walk target distance cap from spawn. */
    var hubMaxWalkBlocks: Double = 18.0,
    /** Guests needed before `/is` during `/drift lowball start` (`/drift lowball guests`). */
    var targetVisitorCount: Int = 2,
    /** Blocks to strafe left once when entering a hub (before any advert; no look change). */
    var hubAdvertInitialLeftBlocks: Double = 5.0,
    /** @deprecated No longer used — movement only happens once on lobby join. */
    var hubAdvertStepBlocks: Double = 3.0,
    /** Hub 1 advert lines before switching to Hub 2. */
    var hubOneAdvertCount: Int = 3,
    /** Hub 2 advert lines before switching back to Hub 1. */
    var hubTwoAdvertCount: Int = 2,
    /** Command to reach hub (Hypixel: often /hub). */
    var hubWarpCommand: String = "/hub",
    /** Command to return to private island. */
    var islandWarpCommand: String = "/is",
    /** Seconds to wait after warp before sending hub advert. */
    var hubSettleSeconds: Int = 2,
    /** Max seconds to wait for enough visitors before retrying hub advert. */
    var visitorWaitTimeoutSeconds: Int = 300,
    /** Message sent to queued players while negotiating with someone else. */
    var queueHoldMessage: String = "one sec, finishing with someone else — you're next",
    /** Seconds to wait for visitor chat agreement during negotiation. */
    var negotiateTimeoutSeconds: Int = 120,
    /** Agent 1 replies in public island chat (false = /msg visitor only). */
    var negotiatorUsePublicChat: Boolean = true,
    /** Minimum ms between negotiator LLM replies (avoids spam). */
    var negotiatorReplyCooldownMs: Long = 3000L,
    /** Base typing delay before sending a negotiator line. */
    var negotiatorTypingBaseMs: Long = 1200L,
    /** Extra ms per word in the outgoing message (natural pacing). */
    var negotiatorTypingMsPerWord: Long = 120L,
    /** Extra ms per sentence in the outgoing message. */
    var negotiatorTypingMsPerSentence: Long = 380L,
    /** Floor for typing delay (short lines still feel human). */
    var negotiatorTypingMinMs: Long = 2600L,
    /** Cap for typing delay on long explanations. */
    var negotiatorTypingMaxMs: Long = 14_000L,
    /** Stacked HUD panels for each incoming trade / queued visitor. */
    var showIncomingTradeHud: Boolean = true,
    /** Panel beside trade GUI during `/drift lowball start` island phase. */
    var showTradeOverlay: Boolean = true,
    var tradeActionDelayTicks: Int = 10,
    var ahOpenCommand: String = "/ah",
    /** After buy, stash item in inventory before listing (seconds to wait). */
    var postTradeSettleSeconds: Int = 2,
    /** Seconds to keep trade open by item count (keys 1–3, key 4 = 4+ items). */
    var tradeOpenSecondsByItemCount: MutableMap<Int, Int> = defaultTradeOpenSeconds(),
    /** Ms after trade closes before negotiator speaks (~2s default per flowchart). */
    var postCloseChatDelayMs: Long = 2_000L,
    /**
     * Ms after preview trade closes before first "still pricing" hold line (0 = off).
     * Repeats every [pricingHoldRepeatMs] while anchor pricing is still running.
     */
    var pricingHoldDelayMs: Long = 5_000L,
    /** Ms between repeated pricing hold lines while pricing is still pending. */
    var pricingHoldRepeatMs: Long = 30_000L,
    /** Rotating hold lines while pricing (semicolon-separated in commands). */
    var pricingHoldMessages: MutableList<String> = defaultPricingHoldMessages(),
    /** Ms without visitor reply before a ping message (disabled when 0). */
    var chatPingDelayMs: Long = 45_000L,
    /** After the opening line, wait this long before any ping or LLM follow-up. */
    var negotiatorOpeningGraceMs: Long = 30_000L,
    /** Extra % lower on bundle total per item above the first (capped by [bundleDiscountMaxPercent]). */
    var bundleDiscountPerExtraItem: Int = 2,
    var bundleDiscountMaxPercent: Int = 6,
    /** Ms after guest-triggered `/is` before public chat asks for a trade if none received. */
    var tradeRequestNudgeDelayMs: Long = 10_000L,
    /** Public chat if visitor has not sent trade after `/is`. Use `{player}` for IGN. Never uses LLM. */
    var tradeRequestNudgeTemplate: String = "trade me",
    /**
     * `TEST` — full price + negotiate + enter coins, then cancel trade and stop (no purchase).
     * `LIVE` — complete the trade and log to DB (use with `/drift lowball accept true` for auto-accept).
     */
    var tradeMode: String = "TEST",
    /** Click accept after coins entered (`/drift lowball accept true/false`). Default off. LIVE mode only. */
    var autoAcceptTrade: Boolean = false,
    /** Ms to wait after typing coins before clicking accept (when enabled). */
    var acceptDelayAfterCoinsMs: Long = 4_000L,
    /**
     * First negotiator line after preview trade closes.
     * OFFER = say [negotiatorOpeningWord] (default "offer"); PRICE_LINE = [negotiatorOpeningPriceTemplate].
     */
    var negotiatorOpeningMode: String = "OFFER",
    var negotiatorOpeningWord: String = "offer",
    var negotiatorOpeningPriceTemplate: String = "alr {price}",
    /** When visitor asks us to offer first (OFFER mode): say this once, then offer on second ask. */
    var negotiatorOfferFirstRefusal: String = "no you",
    var negotiatorAskCounterTemplate: String = "counter?",
    /** After asking for counter with no reply, decline and move on. */
    var negotiatorIdleKickMs: Long = 60_000L,
) {
    fun isLiveTradeMode(): Boolean = tradeMode.equals("LIVE", ignoreCase = true)

    fun isTestTradeMode(): Boolean = !isLiveTradeMode()

    companion object {
        fun defaultHubAdverts(): MutableList<String> = mutableListOf(
            "Lowballing with %PURSE%, Visit Me!!",
            "Buying AH items — %PURSE% purse, visit my island!",
            "Quick lowballs / fair flips — %PURSE%, warp me!",
        )

        /** Near Hub Selector / village portal (Hypixel hub spawn area). */
        fun defaultTradeOpenSeconds(): MutableMap<Int, Int> = mutableMapOf(
            1 to 3,
            2 to 5,
            3 to 7,
            4 to 9,
        )

        fun defaultPricingHoldMessages(): MutableList<String> = mutableListOf(
            "gimme a sec",
            "still pricing one sec",
            "almost",
        )

        /** Hub patrol (x,z or x,y,z). Y defaults to 70 for x,z pairs. */
        fun defaultHubWaypoints(): MutableList<String> = mutableListOf(
            "-13,70,-12",
            "-18,70,-27",
            "-15,70,-41",
            "0,70,-46",
            "17,70,-42",
            "16,70,-12",
            "0,70,-12",
        )
    }
}
