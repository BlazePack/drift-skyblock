package dev.drift.data.pricing

import dev.drift.data.api.BazaarApi
import dev.drift.data.api.LowestBinApi
import dev.drift.util.CoinFormat

/** Estimates enchanted-book value via Bazaar / lowest BIN (NEU id format). */
object EnchantBookPricing {
    data class PricedEnchant(val key: String, val level: Int, val display: String, val value: Double)

    fun bookInternalId(enchantKey: String, level: Int): String =
        "ENCHANTMENT_${enchantKey.uppercase()}_$level"

    fun estimateBookValue(enchantKey: String, level: Int): Double? {
        val id = bookInternalId(enchantKey, level)
        // Instant-sell first: that's the liquidation value, the conservative number for
        // a buyer. Bazaar can report 0 when one side of the book is empty — skip those.
        BazaarApi.instantSell(id)?.takeIf { it > 0 }?.let { return it }
        LowestBinApi.lowestBin(id)?.takeIf { it > 0 }?.let { return it.toDouble() }
        BazaarApi.instantBuy(id)?.takeIf { it > 0 }?.let { return it }
        return null
    }

    fun notableEnchants(extra: net.minecraft.nbt.CompoundTag?, minValue: Double): List<PricedEnchant> =
        SkyBlockNbtReader.enchantments(extra).mapNotNull { (key, level) ->
            val value = estimateBookValue(key, level) ?: return@mapNotNull null
            if (value < minValue) return@mapNotNull null
            PricedEnchant(
                key = key,
                level = level,
                display = "${formatEnchantName(key)} $level",
                value = value,
            )
        }.sortedByDescending { it.value }

    fun formatNotableLine(enchants: List<PricedEnchant>): String =
        enchants.joinToString(", ") { "${it.display} (${CoinFormat.formatPlain(it.value)})" }

    fun formatAllEnchantsLine(extra: net.minecraft.nbt.CompoundTag?): String =
        SkyBlockNbtReader.enchantments(extra).joinToString(", ") { (key, level) ->
            "${formatEnchantName(key)} $level"
        }

    fun formatEnchantName(raw: String): String =
        raw.lowercase().split('_').joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }
}
