package dev.drift.automation

import dev.drift.data.pricing.EnchantBookPricing.formatEnchantName
import dev.drift.data.pricing.SessionPricedItem
import dev.drift.data.pricing.TradeItemAttributes
import net.minecraft.world.item.ItemStack

/** Compare trade items against what we priced / agreed on. */
object TradeItemMatcher {
    data class Result(
        val matches: Boolean,
        val summary: String,
    )

    fun verify(expected: List<SessionPricedItem>, stacks: List<ItemStack>): Result {
        if (stacks.isEmpty()) {
            return Result(false, "no items in trade")
        }
        if (expected.size != stacks.size) {
            return Result(false, "need ${expected.size} item(s) like we priced")
        }

        val remaining = stacks.toMutableList()
        for (item in expected) {
            val idx = remaining.indexOfFirst { stack ->
                fingerprintMatches(item, stack)
            }
            if (idx < 0) {
                val hint = remaining.firstOrNull()?.let { mismatchHint(item, it) }
                    ?: "wrong item — need ${item.details.displayName}"
                return Result(false, hint)
            }
            remaining.removeAt(idx)
        }
        return Result(true, "items match")
    }

    private fun fingerprintMatches(expected: SessionPricedItem, stack: ItemStack): Boolean {
        val details = TradeItemAttributes.build(stack)
        if (!TradeItemFingerprint.sameItemType(expected.details, details)) return false
        val fp = TradeItemFingerprint.of(stack, details)
        return TradeItemFingerprint.sameExact(
            expected.fingerprint,
            fp,
            expected.details,
            details,
        )
    }

    private fun mismatchHint(expected: SessionPricedItem, actual: ItemStack): String {
        val expDetails = expected.details
        val actDetails = TradeItemAttributes.build(actual)
        val expId = expDetails.internalId?.lowercase()
        val actId = actDetails.internalId?.lowercase()
        if (expId != null && actId != null && expId != actId) {
            return "wrong item — need ${expDetails.displayName}, not ${actDetails.displayName}"
        }

        val expExtra = expDetails.rows.associate { it.label.lowercase() to it.value }
        val actExtra = actDetails.rows.associate { it.label.lowercase() to it.value }
        compareStars(expExtra, actExtra)?.let { return it }
        compareRow(expExtra, actExtra, "ability")?.let { return it }
        compareRow(expExtra, actExtra, "gem")?.let { return it }
        compareRow(expExtra, actExtra, "reforge")?.let { return it }

        val expEnchants = parseEnchantRow(expExtra["enchantments"])
        val actEnchants = parseEnchantRow(actExtra["enchantments"])
        val enchantDiff = enchantDiffLine(expEnchants, actEnchants)
        if (enchantDiff != null) return enchantDiff

        if (expDetails.displayName.equals(actDetails.displayName, ignoreCase = true)) {
            return "that ${shortName(expDetails.displayName)} isn't the same one we priced"
        }
        return "need ${expDetails.displayName}, not ${actDetails.displayName}"
    }

    private fun compareStars(exp: Map<String, String>, act: Map<String, String>): String? {
        val e = exp["stars"]?.let { Regex("(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
        val a = act["stars"]?.let { Regex("(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
        if (e == a) return null
        return if (e > 0) "need $e★ like we priced, that one is ${a}★" else null
    }

    private fun compareRow(exp: Map<String, String>, act: Map<String, String>, key: String): String? {
        val e = exp[key]?.trim().orEmpty()
        val a = act[key]?.trim().orEmpty()
        if (e.isEmpty() && a.isEmpty()) return null
        if (e.equals(a, ignoreCase = true)) return null
        if (e.isNotEmpty() && a.isEmpty()) {
            return "that one doesn't have ${readableKey(key)} — need $e"
        }
        if (e.isEmpty() && a.isNotEmpty()) {
            return "wrong ${readableKey(key)} — we priced without $a"
        }
        return "need ${readableKey(key)} $e, not $a"
    }

    private fun enchantDiffLine(
        expected: Map<String, Int>,
        actual: Map<String, Int>,
    ): String? {
        val keys = (expected.keys + actual.keys).sorted()
        for (key in keys) {
            val e = expected[key] ?: 0
            val a = actual[key] ?: 0
            if (e == a) continue
            val name = formatEnchantName(key)
            return when {
                e > 0 && a == 0 -> "that one doesn't have $name $e"
                e == 0 && a > 0 -> "we priced without $name — that one has $name $a"
                else -> "need $name $e, that one has $name $a"
            }
        }
        return null
    }

    private fun parseEnchantRow(line: String?): Map<String, Int> {
        if (line.isNullOrBlank()) return emptyMap()
        val map = mutableMapOf<String, Int>()
        for (part in line.split(',')) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val level = trimmed.takeLastWhile { it.isDigit() }.toIntOrNull() ?: continue
            val name = trimmed.dropLastWhile { it.isDigit() }.trim().lowercase().replace(' ', '_')
            if (name.isNotEmpty()) map[name] = level
        }
        return map
    }

    private fun readableKey(key: String): String = when (key) {
        "ability" -> "ability"
        "reforge" -> "reforge"
        else -> key.replace('_', ' ')
    }

    private fun shortName(displayName: String): String {
        val plain = displayName.trim()
        return plain.split(' ').takeLast(2).joinToString(" ").ifBlank { plain }
    }
}
