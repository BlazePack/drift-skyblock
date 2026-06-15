package dev.drift.data.pricing

import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.ItemStack

/**
 * Parses Hypixel SkyBlock item stacks from NBT + lore.
 * Phase A: internal id from ExtraAttributes; stars/reforge from lore.
 * Future: NEU-style item repo for pet levels, enchants, attributes.
 */
object ItemAnalyzer {
    private val starPattern = Regex("""(§.)?✪+(?:\s*§.)?✪*""")
    private val dungeonStarCount = Regex("""(\d+)\s*Dungeon\s*Star""", RegexOption.IGNORE_CASE)

    fun analyze(stack: ItemStack): AnalyzedItem {
        val displayName = stack.hoverName.string
        val cleanName = stripColor(displayName)
        val lore = readLore(stack)
        val internalId = readInternalId(stack)
        val stars = readDungeonStars(lore, displayName)
        val reforge = readReforge(lore)
        val soulbound = lore.any { stripColor(it).contains("Soulbound", ignoreCase = true) }
        val coins = internalId == "SKYBLOCK_COIN" || lore.firstOrNull()?.contains("Lump-sum amount") == true
        val modifiers = buildList {
            if (stars > 0) add("$stars dungeon stars")
            if (reforge != null) add("reforge: $reforge")
            if (soulbound) add("soulbound")
            if (stack.count > 1) add("stack x${stack.count}")
        }

        return AnalyzedItem(
            displayName = displayName,
            cleanName = cleanName,
            internalId = internalId,
            dungeonStars = stars,
            reforge = reforge,
            isSoulbound = soulbound,
            isCoins = coins,
            modifierFlags = modifiers,
            stackSize = stack.count,
        )
    }

    private fun readInternalId(stack: ItemStack): String? =
        SkyBlockNbtReader.internalId(SkyBlockNbtReader.extraAttributes(stack))

    private fun readLore(stack: ItemStack): List<String> {
        return stack.get(DataComponents.LORE)?.lines?.map { it.string } ?: emptyList()
    }

    private fun readDungeonStars(lore: List<String>, displayName: String): Int {
        for (line in lore) {
            val plain = stripColor(line)
            dungeonStarCount.find(plain)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        }
        val starsInName = starPattern.find(displayName)?.value?.count { it == '✪' } ?: 0
        return starsInName
    }

    private fun readReforge(lore: List<String>): String? {
        for (line in lore) {
            val plain = stripColor(line)
            if (plain.endsWith(" Reforge") || plain.endsWith(" reforge")) {
                return plain.substringBeforeLast(" Reforge").substringBeforeLast(" reforge").trim()
            }
        }
        return null
    }

    fun stripColor(text: String): String = text.replace(Regex("§."), "")
}
