package dev.drift.automation

import dev.drift.data.pricing.ItemAnalyzer
import dev.drift.features.trading.TradeSessionFeature
import dev.drift.inventory.InventoryUtils
import dev.drift.util.CoinFormat

object TradeGuiAutomation {
    /** Bottom-left control in the 6-row trade chest (row 5, col 0). */
    const val ADD_COINS_SLOT = 45

    /** Bottom row, 4 slots right of add-coins (row 5, col 4). */
    const val ACCEPT_SLOT = 49

    fun isTradeOpen(): Boolean = TradeSessionFeature.isInTrade()

    fun clickAddCoinsButton(): Boolean {
        InventoryUtils.clickSlot(ADD_COINS_SLOT)
        val opened = InventoryUtils.findChestSlot { _, lore ->
            lore.any { ItemAnalyzer.stripColor(it).contains("click to edit", ignoreCase = true) }
        } != null
        if (opened) return true
        return InventoryUtils.findChestSlot { stack, lore ->
            val plain = ItemAnalyzer.stripColor(stack.hoverName.string)
            val lorePlain = lore.joinToString(" ") { ItemAnalyzer.stripColor(it) }
            plain.contains("coin", ignoreCase = true) ||
                lorePlain.contains("add gold", ignoreCase = true) ||
                lorePlain.contains("lump-sum", ignoreCase = true)
        }?.let {
            InventoryUtils.clickSlot(it)
            true
        } ?: false
    }

    fun clickAcceptSlot(): Boolean {
        InventoryUtils.clickSlot(ACCEPT_SLOT)
        return true
    }

    /**
     * Click add-coins (bottom-left), then type amount in chat (e.g. 79m).
     */
    fun enterCoinAmount(targetCoins: Double): Boolean {
        if (targetCoins <= 0.0) return true
        if (!clickAddCoinsButton()) return false
        // Must bypass the trade-menu chat deferral — this IS the coin entry.
        ClientActions.sendChatNow(CoinFormat.formatTradeEntry(targetCoins))
        return true
    }

    fun currentYourCoinOffer(): Double {
        for ((slot, stack) in TradeSessionFeature.yourItems) {
            if (slot !in 0..35) continue
            val lore = stack.components.get(net.minecraft.core.component.DataComponents.LORE)
                ?.lines?.map { ItemAnalyzer.stripColor(it.string) } ?: continue
            if (lore.any { it.contains("lump-sum", ignoreCase = true) }) {
                val last = lore.lastOrNull() ?: continue
                return CoinLoreParser.parse(last) ?: continue
            }
        }
        return 0.0
    }

    fun closeTrade() {
        InventoryUtils.closeOpenScreen()
    }
}

private object CoinLoreParser {
    private val numPattern = Regex("""([\d,]+\.?\d*)\s*([kmb])?""", RegexOption.IGNORE_CASE)

    fun parse(line: String): Double? {
        val match = numPattern.find(line.replace(",", "")) ?: return null
        val base = match.groupValues[1].toDoubleOrNull() ?: return null
        return when (match.groupValues[2].lowercase()) {
            "k" -> base * 1_000.0
            "m" -> base * 1_000_000.0
            "b" -> base * 1_000_000_000.0
            else -> base
        }
    }
}
