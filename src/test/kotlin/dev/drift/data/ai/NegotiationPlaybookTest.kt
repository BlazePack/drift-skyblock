package dev.drift.data.ai

import dev.drift.data.pricing.LowballOffer
import dev.drift.data.pricing.PricingConfidence
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Replays the real Starfall Seasoning incident (Jun 11) plus made-up scenarios.
 * The bot offered 23m, the visitor said "i wont do 23m" and the bot AGREED — these
 * tests pin the corrected behavior.
 */
class NegotiationPlaybookTest {

    private fun offer(
        first: Double = 22_000_000.0,
        max: Double = 24_000_000.0,
        fair: Double = 30_000_000.0,
    ) = LowballOffer(
        suggestedOffer = first,
        maxOffer = max,
        fairValue = fair,
        lowballPercent = 75,
        maxNegotiatePercent = 85,
        expectedProfitAtSuggested = fair - first,
        expectedProfitAtMax = fair - max,
        confidence = PricingConfidence.MEDIUM,
    )

    private fun state(
        first: Double = 22_000_000.0,
        max: Double = 24_000_000.0,
        ourOffer: Double? = 23_000_000.0,
        counterRound: Int = 1,
        maxRounds: Int = 2,
        awaitingCounter: Boolean = false,
    ) = NegotiationPlaybook.stateFrom(
        firstOffer = first,
        maxOffer = max,
        anchorPrice = 30_000_000.0,
        currentOurOffer = ourOffer,
        counterRound = counterRound,
        maxCounterRounds = maxRounds,
        openingMode = NegotiationPlaybook.OpeningMode.OFFER,
        openingWasPriceLine = ourOffer != null,
        awaitingVisitorCounter = awaitingCounter,
    )

    @Test
    fun `shouldEngageLlm ignores filler after offer opening`() {
        val state = state(ourOffer = null, counterRound = 0).copy(
            openingMode = NegotiationPlaybook.OpeningMode.OFFER,
            openingWasPriceLine = false,
        )
        assertFalse(NegotiationPlaybook.shouldEngageLlm("?", state))
        assertFalse(NegotiationPlaybook.shouldEngageLlm("hi", state))
        assertTrue(NegotiationPlaybook.shouldEngageLlm("nty", state))
        assertTrue(NegotiationPlaybook.shouldEngageLlm("you offer", state))
    }

    @Test
    fun `counter line is short alr format`() {
        assertEquals("alr 82m", NegotiationPlaybook.counterLine(82_000_000.0))
    }

    // === Daedalus incident (Jun 11): visitor said "170" meaning 170m, parsed as nothing ===

    @Test
    fun `bare number 170 with 13m anchor parses as 170m`() {
        assertEquals(170_000_000.0, NegotiationPlaybook.parseCoinsWithContext("170", 13_000_000.0))
        assertEquals(170_000_000.0, NegotiationPlaybook.parseCoinsWithContext("yes 170", 13_000_000.0))
        assertEquals(170_000_000.0, NegotiationPlaybook.parseCoinsWithContext("how 170", 13_000_000.0))
    }

    @Test
    fun `bare number scales to k or b by reference price`() {
        assertEquals(500_000.0, NegotiationPlaybook.parseCoinsWithContext("500", 800_000.0))
        assertEquals(1_500_000_000.0, NegotiationPlaybook.parseCoinsWithContext("1.5", 2_000_000_000.0))
        assertEquals(8_000_000.0, NegotiationPlaybook.parseCoinsWithContext("8", 10_000_000.0))
    }

    @Test
    fun `bare number ignores non-price chatter`() {
        assertNull(NegotiationPlaybook.parseCoinsWithContext("2 low", 13_000_000.0))
        assertNull(NegotiationPlaybook.parseCoinsWithContext("gimme 1 sec", 13_000_000.0))
        assertNull(NegotiationPlaybook.parseCoinsWithContext("ill think about it 4 a min", 13_000_000.0))
        assertNull(NegotiationPlaybook.parseCoinsWithContext("it has 10 hpb", 13_000_000.0))
        assertNull(NegotiationPlaybook.parseCoinsWithContext("hello", 13_000_000.0))
    }

    @Test
    fun `suffixed prices still take priority over context scaling`() {
        assertEquals(170_000_000.0, NegotiationPlaybook.parseCoinsWithContext("170m", 13_000_000.0))
        assertEquals(950_000.0, NegotiationPlaybook.parseCoinsWithContext("950k", 13_000_000.0))
    }

    @Test
    fun `visitor saying 170 above max gets a counter not silence`() {
        val result = NegotiationPlaybook.handleVisitorMessage(
            "170", state(ourOffer = 22_000_000.0, counterRound = 0), "Daedalus Blade", offer(),
        )
        assertNotNull(result, "bare-number ask must be handled by the playbook")
        assertEquals(NegotiatorAction.CHAT, result.turn.action)
    }

    @Test
    fun `fallback counter rotates phrasing across turns`() {
        val lines = (0 until 4).map { turns ->
            val history = List(turns) { NegotiatorAiClient.ChatMessage("assistant", "x$it") }
            NegotiationPlaybook.fallbackCounterTurn("Daedalus Blade", offer(), history, state()).message
        }
        assertEquals(lines.size, lines.distinct().size, "fallback lines must not repeat: $lines")
    }

    // === The exact incident ===

    @Test
    fun `i wont do 23m is never an agreement`() {
        val result = NegotiationPlaybook.handleVisitorMessage(
            "i wont do 23m", state(), "Starfall Seasoning", offer(),
        )
        assertNotNull(result)
        assertNotEquals(NegotiatorAction.AGREED, result.turn.action)
    }

    @Test
    fun `bro lbin is 95m is market info not a counter offer`() {
        assertEquals(
            NegotiationPlaybook.PriceMention.MARKET_REF,
            NegotiationPlaybook.classifyPriceMention("bro lbin is 95m"),
        )
        val result = NegotiationPlaybook.handleVisitorMessage(
            "bro lbin is 95m", state(), "Starfall Seasoning", offer(),
        )
        assertNotNull(result)
        assertEquals(NegotiatorAction.CHAT, result.turn.action)
        // Holds position — message references our current offer, not the 95m.
        assertTrue(result.turn.message.contains("23m"))
        assertNotEquals(NegotiatorAction.AGREED, result.turn.action)
    }

    @Test
    fun `repeated high ask does not produce identical counter line`() {
        // First counter from 83m ask
        val s1 = state(ourOffer = 23_000_000.0, counterRound = 1, maxRounds = 2)
        val r1 = NegotiationPlaybook.handleVisitorMessage("83m", s1, "Starfall Seasoning", offer())
        assertNotNull(r1)
        // nextCounterOffer(23m, 83m, 24m) rounds back to 23m → must NOT say "hmm could do 23m" again
        assertFalse(r1.turn.message.startsWith("hmm could do"), "got: ${r1.turn.message}")
        assertTrue(r1.turn.message.contains("23m"))
    }

    // === Classification ===

    @Test
    fun `plain price is a counter offer`() {
        assertEquals(NegotiationPlaybook.PriceMention.PLAIN, NegotiationPlaybook.classifyPriceMention("83m"))
        assertEquals(NegotiationPlaybook.PriceMention.PLAIN, NegotiationPlaybook.classifyPriceMention("ill take 20m"))
    }

    @Test
    fun `negated prices are refusals`() {
        listOf(
            "i wont do 23m",
            "won't take 23m",
            "cant do 23m",
            "no way im selling for 23m",
            "at least 80m",
            "atleast 80m",
            "minimum 80m",
            "i want 90m",
            "im asking 75m",
            "more than 50m",
        ).forEach {
            assertEquals(
                NegotiationPlaybook.PriceMention.NEGATED,
                NegotiationPlaybook.classifyPriceMention(it),
                "should be NEGATED: $it",
            )
        }
    }

    @Test
    fun `market references are not offers`() {
        listOf(
            "lbin is 95m",
            "lowest bin is 95m",
            "its worth 95m",
            "it sells for 90m on ah",
            "this goes for like 88m",
        ).forEach {
            assertEquals(
                NegotiationPlaybook.PriceMention.MARKET_REF,
                NegotiationPlaybook.classifyPriceMention(it),
                "should be MARKET_REF: $it",
            )
        }
    }

    // === Acceptance / rejection ===

    @Test
    fun `legit counter at or below max is accepted`() {
        val result = NegotiationPlaybook.handleVisitorMessage(
            "ok 23m", state(), "Starfall Seasoning", offer(),
        )
        assertNotNull(result)
        assertEquals(NegotiatorAction.AGREED, result.turn.action)
        assertEquals(23_000_000.0, result.turn.agreedPrice)
    }

    @Test
    fun `bare agreement after our offer is accepted`() {
        val result = NegotiationPlaybook.handleVisitorMessage(
            "deal", state(), "Starfall Seasoning", offer(),
        )
        assertNotNull(result)
        assertEquals(NegotiatorAction.AGREED, result.turn.action)
    }

    @Test
    fun `wont-style messages are rejections not acceptances`() {
        assertFalse(NegotiationPlaybook.isAcceptance("i wont do that"))
        assertFalse(NegotiationPlaybook.isAcceptance("never"))
        assertFalse(NegotiationPlaybook.isAcceptance("ok but too low"))
        assertTrue(NegotiationPlaybook.isRejection("i wont do 23m"))
        assertTrue(NegotiationPlaybook.isRejection("nty"))
    }

    @Test
    fun `agreement price never exceeds max offer`() {
        // Visitor "agrees" but at 30m which is above our 24m max — playbook caps via postProcessTurn
        val turn = NegotiationPlaybook.postProcessTurn(
            NegotiatorTurn("bet", NegotiatorAction.AGREED, 30_000_000.0),
            state(),
            offer(),
        )
        assertNotNull(turn.agreedPrice)
        assertTrue(turn.agreedPrice!! <= 24_000_000.0, "agreed ${turn.agreedPrice} > max 24m")
    }

    // === Made-up scenarios: cheap item (real value ~2m, manipulated lbin 95m) ===

    @Test
    fun `cheap item scenario - visitor quotes manipulated lbin`() {
        val cheapOffer = offer(first = 1_500_000.0, max = 1_800_000.0, fair = 2_000_000.0)
        val cheapState = state(first = 1_500_000.0, max = 1_800_000.0, ourOffer = 1_500_000.0)
        val result = NegotiationPlaybook.handleVisitorMessage(
            "lowest bin is 95m bro", cheapState, "Starfall Seasoning", cheapOffer,
        )
        assertNotNull(result)
        assertNotEquals(NegotiatorAction.AGREED, result.turn.action)
        assertFalse(result.turn.message.contains("95"))
    }

    @Test
    fun `expensive item scenario - hyperion haggling`() {
        val hypOffer = offer(first = 800_000_000.0, max = 900_000_000.0, fair = 1_050_000_000.0)
        val hypState = state(
            first = 800_000_000.0, max = 900_000_000.0,
            ourOffer = 800_000_000.0, counterRound = 0, maxRounds = 2,
        )
        // Visitor counters at 850m (within max) → agree at 850m
        val result = NegotiationPlaybook.handleVisitorMessage("850m", hypState, "Hyperion", hypOffer)
        assertNotNull(result)
        assertEquals(NegotiatorAction.AGREED, result.turn.action)
        assertEquals(850_000_000.0, result.turn.agreedPrice)
    }

    @Test
    fun `visitor asks way above max then declines after rounds exhausted`() {
        val s = state(ourOffer = 23_000_000.0, counterRound = 2, maxRounds = 2)
        val result = NegotiationPlaybook.handleVisitorMessage("80m", s, "Starfall Seasoning", offer())
        assertNotNull(result)
        assertEquals(NegotiatorAction.DECLINE, result.turn.action)
    }

    @Test
    fun `hard decline phrases end the session`() {
        val result = NegotiationPlaybook.handleVisitorMessage(
            "stop wasting my time", state(), "Starfall Seasoning", offer(),
        )
        assertNotNull(result)
        assertEquals(NegotiatorAction.DECLINE, result.turn.action)
    }

    // === Coin parsing ===

    @Test
    fun `coin parsing handles common formats`() {
        assertEquals(23_000_000.0, NegotiationPlaybook.parseCoinsFromText("i wont do 23m"))
        assertEquals(95_000_000.0, NegotiationPlaybook.parseCoinsFromText("bro lbin is 95m"))
        assertEquals(1_500_000_000.0, NegotiationPlaybook.parseCoinsFromText("1.5b"))
        assertEquals(2_000_000.0, NegotiationPlaybook.parseCoinsFromText("2,000,000"))
        assertEquals(500_000.0, NegotiationPlaybook.parseCoinsFromText("500k pls"))
        assertNull(NegotiationPlaybook.parseCoinsFromText("hi how are you"))
    }

    // === Counter math ===

    @Test
    fun `counter offers never exceed max`() {
        val next = NegotiationPlaybook.nextCounterOffer(22_000_000.0, 83_000_000.0, 24_000_000.0)
        assertTrue(next <= 24_000_000.0)
        assertTrue(next >= 22_000_000.0)
    }

    @Test
    fun `counter offers move toward visitor ask when within max`() {
        val next = NegotiationPlaybook.nextCounterOffer(20_000_000.0, 24_000_000.0, 24_000_000.0)
        assertTrue(next in 20_000_000.0..24_000_000.0)
    }
}
