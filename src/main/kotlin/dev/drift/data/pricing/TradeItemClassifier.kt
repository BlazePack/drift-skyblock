package dev.drift.data.pricing

import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack

internal object TradeItemClassifier {
    private val petLevelLore = Regex("""\[Lvl\s*(\d+)]""", RegexOption.IGNORE_CASE)

    fun classify(
        stack: ItemStack,
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        lore: List<String>,
    ): TradeItemCategory {
        if (analyzed.isCoins) return TradeItemCategory.COIN

        val id = analyzed.internalId.orEmpty()
        if (SkyBlockNbtReader.petInfo(extra) != null) return TradeItemCategory.PET
        if (id.contains("PET") || lore.any { petLevelLore.containsMatchIn(ItemAnalyzer.stripColor(it)) }) {
            return TradeItemCategory.PET
        }

        if (id.contains("POTION") || id.startsWith("POTION_") ||
            lore.any {
                ItemAnalyzer.stripColor(it).contains("potion", ignoreCase = true) && it.contains("→")
            }
        ) {
            return TradeItemCategory.CONSUMABLE
        }

        if (matchesAny(
                id,
                "SWORD", "BOW", "WAND", "DAGGER", "LONGBOW", "SHORTBOW", "GAUNTLET", "KATANA", "FURY", "BLADE", "SCYTHE",
            )
        ) {
            return TradeItemCategory.WEAPON
        }

        if (matchesAny(
                id,
                "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "GLOVES", "BELT", "NECKLACE",
                "BRACELET", "CLOAK", "CHEST", "HUNTER", "DIVAN",
            ) || id.endsWith("_HELMET") || id.endsWith("_CHESTPLATE") || id.endsWith("_LEGGINGS") ||
            id.endsWith("_BOOTS")
        ) {
            return TradeItemCategory.ARMOR
        }

        if (matchesAny(
                id,
                "DRILL", "PICKAXE", "AXE", "HOE", "ROD", "FISHING", "SPADE", "SHOVEL",
                "TREECAPITATOR", "PROMISING", "EFFICIENT", "COCO_CHOPPER", "DICER",
                "CHOPPER", "GAUNTLET", "SCYTHE", "WAND", "STAFF",
            ) || id.contains("DRILL") || id.contains("_HOE") || id.contains("ROD") ||
            id.contains("DICER") || id.contains("CHOPPER")
        ) {
            return TradeItemCategory.TOOL
        }

        if (matchesAny(id, "TALISMAN", "RING", "ARTIFACT", "RELIC", "ACCESSORY", "BELT", "CLOAK")) {
            return TradeItemCategory.ACCESSORY
        }

        if (stack.count > 1 && extra?.contains("enchantments") != true &&
            SkyBlockNbtReader.enchantments(extra).isEmpty() &&
            (id.isEmpty() || matchesAny(id, "ENCHANTED", "RAW", "BLOCK", "FRAGMENT", "ESSENCE", "GEM", "MUSHROOM"))
        ) {
            return TradeItemCategory.MATERIAL
        }

        if (SkyBlockNbtReader.enchantments(extra).isNotEmpty() ||
            analyzed.dungeonStars > 0 ||
            analyzed.reforge != null
        ) {
            return TradeItemCategory.MISC
        }

        return TradeItemCategory.MISC
    }

    private fun matchesAny(id: String, vararg tokens: String): Boolean =
        tokens.any { token -> id.contains(token, ignoreCase = true) }
}
