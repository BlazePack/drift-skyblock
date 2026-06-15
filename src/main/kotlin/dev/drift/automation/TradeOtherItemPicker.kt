package dev.drift.automation

import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.data.pricing.SkyBlockNbtReader
import dev.drift.features.trading.TradeSessionFeature
import dev.drift.inventory.InventoryUtils
import dev.drift.inventory.OtherInventoryData
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * Finds the real SkyBlock item the other player placed in trade (not GUI labels like "Your stuff").
 */
object TradeOtherItemPicker {
    /** Hypixel trade chest indices for the other player's 4×4 offer grid. */
    val otherSlotIndices: Set<Int> = (5..8).flatMap { x ->
        (0..3).map { y -> x + 9 * y }
    }.toSet()

    private val junkNamePattern = Regex(
        """(your stuff|their stuff|accept|cancel|deal|click|add coin|lump-sum|⇦|⇨|->|<-)""",
        RegexOption.IGNORE_CASE,
    )

    fun isRealOfferItem(stack: ItemStack): Boolean {
        if (stack.isEmpty) return false
        if (stack.`is`(Items.AIR)) return false

        val plain = ItemAnalyzer.stripColor(stack.hoverName.string).trim()
        if (plain.isEmpty()) return false
        if (junkNamePattern.containsMatchIn(plain)) return false
        if (plain.equals("minecraft:", ignoreCase = true)) return false

        val extra = SkyBlockNbtReader.extraAttributes(stack) ?: return false
        val id = SkyBlockNbtReader.internalId(extra)
        if (id == "SKYBLOCK_COIN") return true
        if (!id.isNullOrBlank()) return true
        return false
    }

    fun displayName(stack: ItemStack): String =
        ItemAnalyzer.analyze(stack).cleanName.ifBlank {
            ItemAnalyzer.stripColor(stack.hoverName.string)
        }

    /** First real item in the other player's trade grid (legacy). */
    fun pickOtherPlayerItem(): ItemStack? = pickAllOtherPlayerItems().firstOrNull()

    /** Every real item the other player placed in their 4×4 trade slots. */
    fun pickAllOtherPlayerItems(): List<ItemStack> {
        if (!TradeSessionFeature.isInTrade()) return emptyList()
        TradeSessionFeature.refreshTradeItems()

        val bySlot = linkedMapOf<Int, ItemStack>()

        for ((slot, stack) in TradeSessionFeature.otherItems) {
            if (isRealOfferItem(stack)) bySlot[slot] = stack
        }

        for (slot in InventoryUtils.getItemsInOpenChestWithNull()) {
            val idx = slot.containerSlot.takeIf { it >= 0 } ?: slot.index
            if (idx !in otherSlotIndices && slot.index !in otherSlotIndices) continue
            if (isRealOfferItem(slot.item)) bySlot[idx] = slot.item
        }

        for ((index, stack) in OtherInventoryData.currentChestSlotItems) {
            if (index !in otherSlotIndices) continue
            if (isRealOfferItem(stack)) bySlot[index] = stack
        }

        return bySlot.values.toList()
    }
}
