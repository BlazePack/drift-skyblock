package dev.drift.data.pricing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PetLevelNormalizerTest {

    @Test
    fun `general pet below 90 prices as level 1 and announces`() {
        val r = PetLevelNormalizer.normalize(isGoldenDragon = false, actualLevel = 45)
        assertEquals(1, r.pricingLevel)
        assertTrue(r.shouldAnnounce)
        assertTrue(r.normalized)
    }

    @Test
    fun `general pet level 89 prices as level 1`() {
        val r = PetLevelNormalizer.normalize(isGoldenDragon = false, actualLevel = 89)
        assertEquals(1, r.pricingLevel)
        assertTrue(r.shouldAnnounce)
    }

    @Test
    fun `general pet level 90 uses actual level`() {
        val r = PetLevelNormalizer.normalize(isGoldenDragon = false, actualLevel = 90)
        assertEquals(90, r.pricingLevel)
        assertFalse(r.shouldAnnounce)
    }

    @Test
    fun `general pet level 100 uses actual level`() {
        val r = PetLevelNormalizer.normalize(isGoldenDragon = false, actualLevel = 100)
        assertEquals(100, r.pricingLevel)
        assertFalse(r.shouldAnnounce)
    }

    @Test
    fun `golden dragon 0-100 prices as level 0`() {
        for (level in listOf(0, 50, 100)) {
            val r = PetLevelNormalizer.normalize(isGoldenDragon = true, actualLevel = level)
            assertEquals(0, r.pricingLevel, "level $level")
            assertTrue(r.shouldAnnounce)
        }
    }

    @Test
    fun `golden dragon 101-189 prices as level 101`() {
        for (level in listOf(101, 150, 189)) {
            val r = PetLevelNormalizer.normalize(isGoldenDragon = true, actualLevel = level)
            assertEquals(101, r.pricingLevel, "level $level")
            assertTrue(r.shouldAnnounce)
        }
    }

    @Test
    fun `golden dragon 190-200 uses actual level`() {
        for (level in listOf(190, 195, 200)) {
            val r = PetLevelNormalizer.normalize(isGoldenDragon = true, actualLevel = level)
            assertEquals(level, r.pricingLevel)
            assertFalse(r.shouldAnnounce)
        }
    }

    @Test
    fun `visitor notice only when normalized`() {
        val low = PetLevelNormalizer.normalize(false, 50)
        assertEquals(
            "treating ur Ender Dragon as lvl 1 since its under 90",
            PetLevelNormalizer.visitorNotice(low, false, "Ender Dragon"),
        )
        val ok = PetLevelNormalizer.normalize(false, 95)
        assertNull(PetLevelNormalizer.visitorNotice(ok, false, "Ender Dragon"))
    }

    @Test
    fun `detects golden dragon by internal id`() {
        assertTrue(PetLevelNormalizer.isGoldenDragon("PET_GOLDEN_DRAGON", null, "Golden Dragon"))
        assertFalse(PetLevelNormalizer.isGoldenDragon("PET_ENDER_DRAGON", null, "Ender Dragon"))
    }
}
