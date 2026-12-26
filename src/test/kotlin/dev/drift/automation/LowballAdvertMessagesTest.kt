package dev.drift.automation

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LowballAdvertMessagesTest {
    private fun label(coins: Double) = LowballAdvertMessages.fill("{purse}|{coins}", coins)
    private val million = 1_000_000.0

    @Test
    fun `purse is rounded the way Roi asked`() {
        assertEquals("80M|80 million", label(78 * million))
        assertEquals("120M|120 million", label(115 * million))
        assertEquals("70M|70 million", label(74.9 * million))
        assertEquals("490M|490 million", label(493 * million))
        assertEquals("500M|500 million", label(497 * million))
        assertEquals("550M|550 million", label(530 * million))
        assertEquals("650M|650 million", label(655 * million))
        assertEquals("1B|1 bill", label(980 * million))
        assertEquals("1.1B|1.1 bill", label(1_122 * million))
        assertEquals("1.2B|1.2 bill", label(1_150 * million))
        assertEquals("12.3B|12.3 bill", label(12_345 * million))
    }

    @Test
    fun `small purses never show zero`() {
        assertEquals("3M|3 million", label(3.2 * million))
        assertEquals("1M|1 million", label(0.0))
        assertEquals("10M|10 million", label(6 * million))
    }

    @Test
    fun `every wording is used before one repeats, and never twice in a row`() {
        val templates = LowballAdvertMessages.templates("Lowballing {purse}, visit me!!", vary = true)
        val rotation = AdvertRotation(Random(7))
        val lines = List(templates.size * 20) { rotation.next(templates, 78 * million) }
        assertEquals(templates.size, lines.take(templates.size).toSet().size)
        lines.zipWithNext { a, b -> assertNotEquals(a.lowercase(), b.lowercase()) }
    }

    @Test
    fun `a single wording still never repeats back to back`() {
        val rotation = AdvertRotation(Random(1))
        val lines = List(20) { rotation.next(listOf("LB {purse}"), 78 * million) }
        lines.zipWithNext { a, b -> assertNotEquals(a, b) }
    }

    @Test
    fun `every built-in wording names the coins and asks for a visit or sale`() {
        for (template in LowballAdvertMessages.BUILT_IN) {
            val line = LowballAdvertMessages.fill(template, 78 * million)
            assertTrue("80" in line, line)
            assertFalse("{" in line, line)
            assertFalse(line.startsWith("/"), line)
        }
    }

    @Test
    fun `purse line ignores the recent change in brackets`() {
        assertEquals(78_123_456.0, HubPurseReader.parseLine("Purse: 78,123,456 (+5,000)"))
        assertEquals(78_123_456.0, HubPurseReader.parseLine("Piggy: 78,123,456.7"))
        assertEquals(null, HubPurseReader.parseLine("Bits: 1,200"))
    }

    @Test
    fun `hub menu entry gives the player count of exactly that hub`() {
        val lore = listOf("§7Players: 45/80", "§8Server: mega41E", "", "§eClick to connect!")
        val hub = HubMenuAutomation.parse(11, "§aSkyBlock Hub #2", lore, 2)
        assertEquals(HubEntry(11, 45, 80, alreadyHere = false), hub)
        assertEquals(null, HubMenuAutomation.parse(29, "SkyBlock Hub #20", lore, 2))
        assertEquals(null, HubMenuAutomation.parse(10, "Random Hub", lore, 2))
        assertTrue(HubMenuAutomation.parse(10, "§cSkyBlock Hub #1", listOf("§cAlready connected!"), 1)!!.alreadyHere)
    }
}
