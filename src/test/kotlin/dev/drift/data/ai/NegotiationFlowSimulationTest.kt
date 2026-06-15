package dev.drift.data.ai

import dev.drift.data.pricing.LowballOffer
import dev.drift.data.pricing.PricingConfidence
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Drives full multi-turn conversations through the playbook the same way
 * IslandNegotiationChat does (state carried across turns), asserting on
 * message ORDER and final outcome.
 */
class NegotiationFlowSimulationTest {

    private class Sim(first: Double, max: Double, anchor: Double) {
        val offer = LowballOffer(
            suggestedOffer = first,
            maxOffer = max,
            fairValue = anchor,
            lowballPercent = 75,
            maxNegotiatePercent = 85,
            expectedProfitAtSuggested = anchor - first,
            expectedProfitAtMax = anchor - max,
            confidence = PricingConfidence.MEDIUM,
        )
        var ourOffer: Double? = null
        var counterRound = 0
        var maxRounds = 2
        var awaitingCounter = false
        var offerFirstAsks = 0
        val sentLines = mutableListOf<String>()
        var outcome: NegotiatorAction? = null
        var agreedPrice: Double? = null

        fun state() = NegotiationPlaybook.stateFrom(
            firstOffer = offer.suggestedOffer,
            maxOffer = offer.maxOffer,
            anchorPrice = offer.fairValue,
            currentOurOffer = ourOffer,
            counterRound = counterRound,
            maxCounterRounds = maxRounds,
            offerFirstAskCount = offerFirstAsks,
            openingMode = NegotiationPlaybook.OpeningMode.OFFER,
            openingWasPriceLine = ourOffer != null,
            awaitingVisitorCounter = awaitingCounter,
        )

        /** Mirrors IslandNegotiationChat.processVisitorMessage + applyHandleResult. */
        fun visitorSays(text: String): NegotiatorTurn? {
            NegotiationPlaybook.parseCoinsFromText(text)?.let { ask ->
                if (ask > offer.suggestedOffer) {
                    maxRounds = NegotiationPlaybook.maxCounterRoundsForAsk(ask, state())
                }
            }
            awaitingCounter = false
            val result = NegotiationPlaybook.handleVisitorMessage(text, state(), "Starfall Seasoning", offer)
                ?: return null
            result.newOurOffer?.let { ourOffer = it }
            if (result.incrementCounter) counterRound++
            if (result.awaitingCounter) awaitingCounter = true
            if (result.incrementOfferFirstAsk) offerFirstAsks++
            sentLines += result.turn.message
            if (result.turn.action != NegotiatorAction.CHAT) {
                outcome = result.turn.action
                agreedPrice = result.turn.agreedPrice
            }
            return result.turn
        }
    }

    @Test
    fun `starfall incident replay - correct order, no false agreement, no duplicate lines`() {
        // Anchor fixed at ~2.5M now (was 30M) → first 1.9M, max 2.1M
        val sim = Sim(first = 1_900_000.0, max = 2_100_000.0, anchor = 2_500_000.0)

        // Visitor opens with their ask (after our "offer" opener)
        val t1 = sim.visitorSays("83m")
        assertTrue(t1 != null && t1.action == NegotiatorAction.CHAT)

        // Quotes manipulated lbin — hold, don't move, don't agree
        val t2 = sim.visitorSays("bro lbin is 95m")
        assertTrue(t2 != null && t2.action == NegotiatorAction.CHAT)
        assertNotEquals(NegotiatorAction.AGREED, sim.outcome)

        // Refuses our price — must NOT be parsed as agreement (the original bug)
        val t3 = sim.visitorSays("i wont do 2m")
        assertTrue(t3 == null || t3.action != NegotiatorAction.AGREED, "refusal treated as agreement")
        assertNotEquals(NegotiatorAction.AGREED, sim.outcome)

        // No two consecutive identical outgoing lines (Hypixel duplicate filter)
        sim.sentLines.zipWithNext().forEach { (a, b) ->
            assertNotEquals(a, b, "sent the same line twice in a row: $a")
        }
    }

    @Test
    fun `happy path - visitor counters within max and we agree at their number`() {
        val sim = Sim(first = 20_000_000.0, max = 24_000_000.0, anchor = 30_000_000.0)
        sim.ourOffer = 20_000_000.0 // opening price line already sent

        val t1 = sim.visitorSays("30m")
        assertTrue(t1 != null && t1.action == NegotiatorAction.CHAT) // counter, not agree

        val t2 = sim.visitorSays("ok 23m")
        assertTrue(t2 != null && t2.action == NegotiatorAction.AGREED)
        assertEquals(23_000_000.0, sim.agreedPrice)
        assertTrue(sim.agreedPrice!! <= sim.offer.maxOffer)
    }

    @Test
    fun `stubborn visitor - rounds exhaust then clean decline, never above max`() {
        val sim = Sim(first = 10_000_000.0, max = 12_000_000.0, anchor = 15_000_000.0)
        sim.ourOffer = 10_000_000.0

        sim.visitorSays("50m")
        sim.visitorSays("45m")
        sim.visitorSays("40m")
        sim.visitorSays("38m")

        assertEquals(NegotiatorAction.DECLINE, sim.outcome)
        // We never offered above max at any point
        sim.ourOffer?.let { assertTrue(it <= 12_000_000.0) }
    }

    @Test
    fun `offer-first dance - refuse once then give first offer`() {
        val sim = Sim(first = 5_000_000.0, max = 6_000_000.0, anchor = 7_500_000.0)
        // ourOffer null → OFFER mode, no price said yet

        val t1 = sim.visitorSays("you offer")
        assertTrue(t1 != null && t1.action == NegotiatorAction.CHAT)
        assertEquals(1, sim.offerFirstAsks)

        val t2 = sim.visitorSays("no u offer first")
        assertTrue(t2 != null && t2.action == NegotiatorAction.CHAT)
        // Second ask → we reveal first offer
        assertTrue(sim.ourOffer == 5_000_000.0, "expected first offer revealed, got ${sim.ourOffer}")
    }

    @Test
    fun `visitor floor above max - at least 80m ends in decline not agreement`() {
        val sim = Sim(first = 20_000_000.0, max = 24_000_000.0, anchor = 30_000_000.0)
        sim.ourOffer = 20_000_000.0

        sim.visitorSays("at least 80m")   // negated → ask counter
        sim.visitorSays("atleast 80m fr") // still a floor above max
        sim.visitorSays("minimum 80m")

        assertNotEquals(NegotiatorAction.AGREED, sim.outcome)
        sim.ourOffer?.let { assertTrue(it <= 24_000_000.0) }
    }
}
