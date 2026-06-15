package dev.drift.automation

import dev.drift.data.pricing.AnalyzedItem
import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.data.pricing.SkyBlockNbtReader
import dev.drift.data.pricing.TradeItemAttributes
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack

/**
 * Fingerprints for intake + final trade verify.
 * Same item type = [sameItemType] (e.g. Heroic Hyperion vs Shiny Hyperion).
 * Exact same item = [sameExact] (attributes + uid when present).
 */
object TradeItemFingerprint {
    fun of(stack: ItemStack, details: TradeItemAttributes.ItemDetails): String {
        val extra = SkyBlockNbtReader.extraAttributes(stack)
        return attributeSignature(details, extra, ItemAnalyzer.analyze(stack))
    }

    fun sameItemType(a: TradeItemAttributes.ItemDetails, b: TradeItemAttributes.ItemDetails): Boolean {
        val idA = a.internalId?.uppercase()?.takeIf { it.isNotBlank() }
        val idB = b.internalId?.uppercase()?.takeIf { it.isNotBlank() }
        if (idA != null && idB != null) return idA == idB
        return normalizeItemName(a.displayName) == normalizeItemName(b.displayName)
    }

    fun sameExact(
        expectedFp: String,
        actualFp: String,
        expected: TradeItemAttributes.ItemDetails? = null,
        actual: TradeItemAttributes.ItemDetails? = null,
    ): Boolean {
        if (expectedFp == actualFp) return true
        if (expected != null && actual != null) {
            return attributeBody(expected) == attributeBody(actual)
        }
        return false
    }

    fun matches(a: String, b: String): Boolean = a == b

    private fun attributeSignature(
        details: TradeItemAttributes.ItemDetails,
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
    ): String = buildString {
        append(details.internalId?.uppercase() ?: "?")
        append('|')
        val uid = SkyBlockNbtReader.getString(extra, "uid")
        if (!uid.isNullOrBlank()) {
            append("uid:")
            append(uid)
            return@buildString
        }
        append(analyzed.reforge ?: "")
        append('|')
        append(analyzed.dungeonStars)
        append('|')
        append(
            SkyBlockNbtReader.enchantments(extra).joinToString(",") { "${it.first}:${it.second}" },
        )
        append('|')
        append(attributeBody(details))
    }

    private fun attributeBody(details: TradeItemAttributes.ItemDetails): String =
        details.rows
            .filter { it.label.lowercase() !in cosmeticLabels }
            .sortedBy { it.label.lowercase() }
            .joinToString(";") { "${it.label.lowercase()}=${it.value.trim()}" }

    private val cosmeticLabels = setOf(
        "display name",
        "item name",
        "skin",
        "skin display",
        "dye",
        "color",
    )

    /** Strip reforge/skin adjectives so display variants group together when id is missing. */
    private fun normalizeItemName(displayName: String): String {
        val words = displayName.lowercase()
            .replace(Regex("""[§\[\]]"""), "")
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
        val skip = setOf(
            "shiny", "heroic", "fierce", "heated", "auspicious", "blessed", "bountiful",
            "brilliant", "coldfused", "dirty", "fabled", "famous", "gilded", "godly",
            "grand", "great", "hasty", "honored", "illustrious", "keen", "light", "lucky",
            "magnetic", "manic", "odd", "perfect", "pleasant", "precise", "pure", "rapid",
            "rich", "suspicious", "unreal", "vivid", "warped", "waxed", "withered",
            "moil", "toil", "spiritual", "headstrong", "jaded", "submerged", "renowned",
        )
        val core = words.dropWhile { it in skip }
        return core.joinToString(" ").ifBlank { displayName.lowercase().trim() }
    }
}
