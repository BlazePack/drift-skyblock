package dev.drift.data.pricing

import net.minecraft.nbt.CompoundTag

/**
 * Normalizes pet levels for Cofl comp search and pricing.
 *
 * General pets: below 90 → level 1; 90–100 → actual level.
 * Golden Dragon: 0–100 → 0; 101–189 → 101; 190–200 → actual level.
 */
object PetLevelNormalizer {
    private val petLevelLore = Regex("""\[Lvl\s*(\d+)]""", RegexOption.IGNORE_CASE)

    data class Result(
        val actualLevel: Int,
        val pricingLevel: Int,
        /** Send a public chat line to the visitor explaining the normalization. */
        val shouldAnnounce: Boolean,
    ) {
        val normalized: Boolean get() = actualLevel != pricingLevel
    }

    fun readActualLevel(
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        lore: List<String>,
        displayName: String = analyzed.cleanName,
    ): Int? {
        petLevelLore.find(displayName)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        for (line in lore) {
            petLevelLore.find(ItemAnalyzer.stripColor(line))?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        }
        return null
    }

    fun isGoldenDragon(internalId: String?, petType: String?, displayName: String?): Boolean {
        val id = (internalId ?: petType ?: "").uppercase()
        if (id.contains("GOLDEN_DRAGON")) return true
        return displayName?.contains("Golden Dragon", ignoreCase = true) == true
    }

    fun petType(extra: CompoundTag?, internalId: String?): String? =
        SkyBlockNbtReader.petInfo(extra)?.type?.uppercase() ?: internalId?.uppercase()

    fun normalize(isGoldenDragon: Boolean, actualLevel: Int): Result {
        if (isGoldenDragon) return normalizeGoldenDragon(actualLevel)
        return when {
            actualLevel < 90 -> Result(actualLevel, 1, shouldAnnounce = true)
            actualLevel in 90..100 -> Result(actualLevel, actualLevel, shouldAnnounce = false)
            else -> Result(actualLevel, actualLevel, shouldAnnounce = false)
        }
    }

    private fun normalizeGoldenDragon(actualLevel: Int): Result = when {
        actualLevel in 0..100 -> Result(actualLevel, 0, shouldAnnounce = true)
        actualLevel in 101..189 -> Result(actualLevel, 101, shouldAnnounce = true)
        actualLevel in 190..200 -> Result(actualLevel, actualLevel, shouldAnnounce = false)
        else -> Result(actualLevel, actualLevel, shouldAnnounce = false)
    }

    fun normalizeFromItem(
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        lore: List<String>,
    ): Result? {
        val actual = readActualLevel(extra, analyzed, lore) ?: return null
        val golden = isGoldenDragon(analyzed.internalId, petType(extra, analyzed.internalId), analyzed.cleanName)
        return normalize(golden, actual)
    }

    /** Public island chat line for the visitor (null = no announcement). */
    fun visitorNotice(result: Result, isGoldenDragon: Boolean, petLabel: String): String? {
        if (!result.shouldAnnounce) return null
        return if (isGoldenDragon) {
            when {
                result.actualLevel in 0..100 ->
                    "treating ur $petLabel as lvl ${result.pricingLevel} for pricing"
                result.actualLevel in 101..189 ->
                    "treating ur $petLabel as lvl ${result.pricingLevel} for pricing"
                else -> null
            }
        } else {
            "treating ur $petLabel as lvl ${result.pricingLevel} since its under 90"
        }
    }

    fun petLabel(displayName: String): String {
        val stripped = displayName.replace(petLevelLore, "").trim()
        return stripped.ifBlank { displayName }
    }

    /** Cofl filter key for pet level, if supported for this tag. */
    fun coflFilterKey(supportedFilters: Set<String>): String? =
        sequenceOf("PetLevel", "Level", "petLevel")
            .firstOrNull { it in supportedFilters }
}
