package dev.drift.automation

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ChatLineVariatorTest {

    @BeforeTest
    fun setUp() = ChatLineVariator.reset()

    @Test
    fun `first send passes through unchanged`() {
        assertEquals("offer", ChatLineVariator.nextSendable("offer"))
    }

    @Test
    fun `repeating the same raw line never produces two identical consecutive sends`() {
        // Daedalus incident: the same fallback line repeated 6+ times got every send
        // after the first blocked with "You cannot say the same message twice!".
        val raw = "ill do 9.6m for withered daedalus blade"
        var previous = ChatLineVariator.nextSendable(raw)
        repeat(10) {
            val next = ChatLineVariator.nextSendable(raw)
            assertNotEquals(previous.lowercase(), next.lowercase(), "consecutive sends must differ")
            assertTrue(next.startsWith(raw), "variant should keep the original text")
            previous = next
        }
    }

    @Test
    fun `opener can be reused across sessions`() {
        assertEquals("offer", ChatLineVariator.nextSendable("offer"))
        val second = ChatLineVariator.nextSendable("offer")
        assertNotEquals("offer", second)
        // A different line in between resets the comparison naturally.
        ChatLineVariator.nextSendable("gotta hop")
        assertEquals("offer", ChatLineVariator.nextSendable("offer"))
    }

    @Test
    fun `different lines are untouched`() {
        assertEquals("a", ChatLineVariator.nextSendable("a"))
        assertEquals("b", ChatLineVariator.nextSendable("b"))
        assertEquals("a", ChatLineVariator.nextSendable("a"))
    }

    @Test
    fun `case-insensitive comparison like hypixel`() {
        ChatLineVariator.nextSendable("Offer")
        assertNotEquals("offer", ChatLineVariator.nextSendable("offer"))
    }

    @Test
    fun `variant after server block always differs from the blocked line`() {
        val blocked = "ill do 9.6m for daedalus blade"
        val variant = ChatLineVariator.variantAfterBlock(blocked)
        assertNotEquals(blocked.lowercase(), variant.lowercase())
        assertTrue(variant.startsWith(blocked))
    }

    @Test
    fun `variant after block does not stack suffixes`() {
        val variant = ChatLineVariator.variantAfterBlock("offer fr")
        assertNotEquals("offer fr", variant.lowercase())
        assertTrue(!variant.contains("fr fr"), "suffixes must not stack: $variant")
        assertTrue(variant.startsWith("offer"))
    }

    @Test
    fun `next send after a block-variant is not blocked either`() {
        val variant = ChatLineVariator.variantAfterBlock("offer")
        val next = ChatLineVariator.nextSendable(variant)
        assertNotEquals(variant.lowercase(), next.lowercase())
    }
}
