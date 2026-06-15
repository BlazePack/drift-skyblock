package dev.drift.data.pricing

/**
 * Pulls structured SkyBlock facts from item lore when NBT is missing or incomplete
 * (common in trade GUI snapshots).
 */
internal object LoreAttributeParser {
    private val cultivating = Regex("""Cultivating\s*[:：]?\s*([\d,.]+[kmbKMB]?)""", RegexOption.IGNORE_CASE)
    private val compactBlocks = Regex("""Compact Blocks\s*[:：]?\s*([\d,.]+[kmbKMB]?)""", RegexOption.IGNORE_CASE)
    private val blocksWalked = Regex("""Blocks Walked\s*[:：]?\s*([\d,.]+[kmbKMB]?)""", RegexOption.IGNORE_CASE)
    private val minedCrops = Regex("""Crops Mined\s*[:：]?\s*([\d,.]+[kmbKMB]?)""", RegexOption.IGNORE_CASE)
    private val dungeonStar = Regex("""(\d+)\s*Dungeon\s*Star""", RegexOption.IGNORE_CASE)
    private val petLevel = Regex("""\[Lvl\s*(\d+)]""", RegexOption.IGNORE_CASE)
    private val hotPotato = Regex("""Hot Potato Book(?:s)?(?:\s+Applied)?\s*[:：]?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val fumingPotato = Regex("""Fuming Potato Book(?:s)?(?:\s+Applied)?\s*[:：]?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val farmingDummies = Regex("""Farming for Dummies\s*[:：]?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val gemstoneSlots = Regex("""Gemstone Slots?\s*[:：]?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val skinLine = Regex("""Skin\s*[:：]\s*(.+)""", RegexOption.IGNORE_CASE)
    private val rarityLine = Regex("""^(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY SPECIAL)""", RegexOption.IGNORE_CASE)
    private val reforgeLine = Regex("""^(.+?)\s+Reforge$""", RegexOption.IGNORE_CASE)
    private val abilityLine = Regex("""^Ability\s*[:：]\s*(.+)""", RegexOption.IGNORE_CASE)
    private val editionLine = Regex("""Edition\s*[#:]?\s*(.+)""", RegexOption.IGNORE_CASE)

    fun parse(
        lore: List<String>,
        analyzed: AnalyzedItem,
        existingLabels: Set<String>,
    ): List<TradeItemAttributes.DetailRow> {
        val rows = mutableListOf<TradeItemAttributes.DetailRow>()
        val have = existingLabels.map { it.lowercase() }.toMutableSet()

        fun add(label: String, value: String) {
            val key = label.lowercase()
            if (key in have || value.isBlank()) return
            have += key
            rows += TradeItemAttributes.DetailRow(label, value)
        }

        if (analyzed.dungeonStars > 0 && "stars" !in have) {
            add("stars", "${analyzed.dungeonStars} starred")
        }
        analyzed.reforge?.let { add("reforge", titleCase(it)) }

        for (line in lore) {
            val plain = ItemAnalyzer.stripColor(line).trim()
            if (plain.isEmpty()) continue

            cultivating.find(plain)?.groupValues?.get(1)?.let { add("cultivating", it) }
            compactBlocks.find(plain)?.groupValues?.get(1)?.let { add("compact blocks", it) }
            blocksWalked.find(plain)?.groupValues?.get(1)?.let { add("blocks walked", it) }
            minedCrops.find(plain)?.groupValues?.get(1)?.let { add("mined crops", it) }
            dungeonStar.find(plain)?.groupValues?.get(1)?.let { add("stars", "$it starred") }
            petLevel.find(plain)?.groupValues?.get(1)?.let { add("level", it) }
            hotPotato.find(plain)?.groupValues?.get(1)?.let { add("hot potato books", it) }
            fumingPotato.find(plain)?.groupValues?.get(1)?.let { add("fuming potato books", it) }
            farmingDummies.find(plain)?.groupValues?.get(1)?.let { add("farming for dummies", it) }
            gemstoneSlots.find(plain)?.groupValues?.get(1)?.let { add("gemstone slots", it) }
            skinLine.find(plain)?.groupValues?.get(1)?.trim()?.let { add("skin", it) }
            rarityLine.find(plain)?.groupValues?.get(1)?.let { add("rarity", titleCase(it)) }
            reforgeLine.find(plain)?.groupValues?.get(1)?.trim()?.let { add("reforge", titleCase(it)) }
            abilityLine.find(plain)?.groupValues?.get(1)?.trim()?.let { add("ability", it) }
            editionLine.find(plain)?.groupValues?.get(1)?.trim()?.let { add("edition", it) }

            if (plain.contains("Recombobulated", ignoreCase = true)) {
                add("recombobulated", "yes")
            }
            if (plain.contains("Ethermerged", ignoreCase = true)) {
                add("ethermerged", "yes")
            }
            if (plain.contains("Soulbound", ignoreCase = true)) {
                add("soulbound", "yes")
            }
            if (plain.contains("Mithril Infused", ignoreCase = true)) {
                add("mithril infusion", "yes")
            }
            if (plain.contains("Rift Transfer", ignoreCase = true)) {
                add("rift transferred", "yes")
            }
        }

        return rows
    }

    private fun titleCase(raw: String): String =
        raw.lowercase().split('_', ' ').joinToString(" ") { w ->
            w.replaceFirstChar { c -> c.uppercase() }
        }
}
