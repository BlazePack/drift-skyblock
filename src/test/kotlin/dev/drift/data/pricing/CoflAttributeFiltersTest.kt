package dev.drift.data.pricing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Pins the Final Destination incident (Jun 11): an Ancient, recombed, 15-HPB,
 * dyed FD piece with eman kills was priced like a clean one because attributes
 * never reached the Cofl search.
 */
class CoflAttributeFiltersTest {

    private val fdSupported = setOf(
        "EmanKills", "Rarity", "Bin", "ultimate_wisdom", "Recombobulated", "growth",
        "protection", "Reforge", "HotPotatoCount", "DyeItem", "feather_falling",
    )

    private fun fdLeggings(dye: String? = "DYE_NADESHIKO") = CoflAttributeFilters.ItemAttributes(
        reforge = "ancient",
        recombobulated = true,
        stars = 0,
        hotPotatoCount = 15,
        dyeItem = dye,
        kills = mapOf("eman_kills" to 150_000L),
        enchants = listOf(
            CoflAttributeFilters.NotableEnchant("feather_falling", 10, 25_000_000.0),
            CoflAttributeFilters.NotableEnchant("ultimate_wisdom", 5, 8_000_000.0),
            CoflAttributeFilters.NotableEnchant("growth", 6, 400_000.0),
        ),
    )

    @Test
    fun `tier 1 includes reforge recomb dye kills and notable enchants`() {
        val tiers = CoflAttributeFilters.buildTiers(fdLeggings(), fdSupported)
        val t1 = tiers.first().filters
        assertEquals("ancient", t1["Reforge"])
        assertEquals("true", t1["Recombobulated"])
        assertEquals("15", t1["HotPotatoCount"])
        assertEquals("DYE_NADESHIKO", t1["DyeItem"])
        assertEquals("75000-300000", t1["EmanKills"])
        assertEquals("10", t1["feather_falling"])
        assertEquals("5", t1["ultimate_wisdom"])
        // 400k growth is below the 1M notable bar
        assertTrue("growth" !in t1)
    }

    @Test
    fun `unsupported filters are dropped`() {
        val tiers = CoflAttributeFilters.buildTiers(fdLeggings(), setOf("Reforge", "Recombobulated"))
        val t1 = tiers.first().filters
        assertEquals(setOf("Reforge", "Recombobulated"), t1.keys)
    }

    @Test
    fun `tier 2 keeps value drivers and drops reforge and hpb`() {
        val tiers = CoflAttributeFilters.buildTiers(fdLeggings(), fdSupported)
        val t2 = tiers[1].filters
        assertTrue("Reforge" !in t2)
        assertTrue("HotPotatoCount" !in t2)
        assertEquals("DYE_NADESHIKO", t2["DyeItem"])
        assertEquals("75000-300000", t2["EmanKills"])
        assertEquals("10", t2["feather_falling"])
        // 8M wisdom is below the 10M driver bar
        assertTrue("ultimate_wisdom" !in t2)
    }

    @Test
    fun `tier 3 is the single biggest driver - dye wins`() {
        val tiers = CoflAttributeFilters.buildTiers(fdLeggings(), fdSupported)
        val t3 = tiers[2].filters
        assertEquals(mapOf("DyeItem" to "DYE_NADESHIKO"), t3)
    }

    @Test
    fun `tier 3 without dye falls to the biggest enchant then kills`() {
        val noDye = CoflAttributeFilters.buildTiers(fdLeggings(dye = null), fdSupported)
        assertEquals(mapOf("feather_falling" to "10"), noDye[2].filters)

        val killsOnly = CoflAttributeFilters.ItemAttributes(
            recombobulated = true,
            kills = mapOf("eman_kills" to 80_000L),
        )
        val tiers = CoflAttributeFilters.buildTiers(killsOnly, fdSupported)
        val primary = tiers.first { it.label == "primary" }.filters
        assertEquals(mapOf("EmanKills" to "40000-160000"), primary)
    }

    @Test
    fun `last tier is always unfiltered`() {
        val tiers = CoflAttributeFilters.buildTiers(fdLeggings(), fdSupported)
        assertTrue(tiers.last().filters.isEmpty())
    }

    @Test
    fun `clean item produces only the unfiltered tier`() {
        val tiers = CoflAttributeFilters.buildTiers(CoflAttributeFilters.ItemAttributes(), fdSupported)
        assertEquals(1, tiers.size)
        assertTrue(tiers.single().filters.isEmpty())
    }

    @Test
    fun `tiny kill counts are not filtered`() {
        val attrs = CoflAttributeFilters.ItemAttributes(kills = mapOf("eman_kills" to 1_200L))
        val tiers = CoflAttributeFilters.buildTiers(attrs, fdSupported)
        assertTrue(tiers.all { "EmanKills" !in it.filters })
    }

    @Test
    fun `kill filter names are pascal cased from nbt keys`() {
        assertEquals("EmanKills", CoflAttributeFilters.killFilterName("eman_kills"))
        assertEquals("ZombieKills", CoflAttributeFilters.killFilterName("zombie_kills"))
        assertEquals("RaiderKills", CoflAttributeFilters.killFilterName("raider_kills"))
    }

    @Test
    fun `duplicate tiers are collapsed`() {
        // Only recomb set — tiers 1/2 would be identical.
        val attrs = CoflAttributeFilters.ItemAttributes(recombobulated = true)
        val tiers = CoflAttributeFilters.buildTiers(attrs, fdSupported)
        assertEquals(tiers.map { it.filters }.distinct().size, tiers.size)
    }
}
