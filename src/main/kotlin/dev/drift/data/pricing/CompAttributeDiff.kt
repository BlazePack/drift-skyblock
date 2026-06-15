package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.data.api.CoflSkyApi
import dev.drift.data.pricing.EnchantBookPricing.formatEnchantName
import kotlin.math.abs

/** Rule-based notable differences between trade item and a Cofl sold comp. */
object CompAttributeDiff {
    fun explain(
        tradeAttrs: Map<String, String>,
        auction: CoflSkyApi.CoflAuction,
        ranked: List<AttributeImportanceRanker.RankedAttribute> = emptyList(),
        profile: AuctionCompMatcher.QueryProfile? = null,
    ): String {
        val notes = mutableListOf<String>()

        if (ranked.isNotEmpty() && profile != null) {
            for (attr in significantAttributes(ranked)) {
                when {
                    attr.key == "recombobulated" ->
                        compareRecomb(tradeAttrs, auction.rarityUpgrades)?.let { notes += it }
                    attr.key.startsWith("stars:") ->
                        compareStars(tradeAttrs, auction.upgradeLevel)?.let { notes += it }
                    attr.key.startsWith("hpb:") ->
                        compareHpb(tradeAttrs, auction.hotPotatoCount)?.let { notes += it }
                    attr.key.startsWith("reforge:") ->
                        compareReforge(tradeAttrs, auction.reforge)?.let { notes += it }
                    attr.key.startsWith("enchant:") ->
                        notes += compareEnchantKey(attr, profile, auction)
                }
            }
        } else {
            compareReforge(tradeAttrs, auction.reforge)?.let { notes += it }
            compareStars(tradeAttrs, auction.upgradeLevel)?.let { notes += it }
            compareRecomb(tradeAttrs, auction.rarityUpgrades)?.let { notes += it }
            compareHpb(tradeAttrs, auction.hotPotatoCount)?.let { notes += it }
            notes += compareEnchants(tradeAttrs, auction.enchantments)
        }

        return if (notes.isEmpty()) "Very similar attributes" else notes.take(4).joinToString("; ")
    }

    /**
     * 0–100 match from Bazaar-ranked attributes only.
     * Modifiers worth less than [LowballSettings.compAttributeMinValueSharePercent] of total
     * estimated item value are ignored (do not help or hurt the %).
     */
    fun attributeMatchPercent(
        tradeAttrs: Map<String, String>,
        auction: CoflSkyApi.CoflAuction,
        ranked: List<AttributeImportanceRanker.RankedAttribute> = emptyList(),
        profile: AuctionCompMatcher.QueryProfile? = null,
    ): Int {
        if (ranked.isEmpty() || profile == null) {
            return legacyAttributeMatchPercent(tradeAttrs, auction)
        }

        val significant = significantAttributes(ranked)
        if (significant.isEmpty()) return 100

        val recombInPool = significant.any { it.key == "recombobulated" }
        if (recombInPool && profile.recombobulated != (auction.rarityUpgrades > 0)) {
            return 15
        }

        var matchedWeight = 0.0
        var totalWeight = 0.0
        for (attr in significant) {
            val weight = attr.estimatedValue.coerceAtLeast(1.0)
            totalWeight += weight
            matchedWeight += weight * matchScoreForAttribute(attr, profile, auction)
        }
        if (totalWeight <= 0.0) return 100
        return (matchedWeight / totalWeight * 100.0).toInt().coerceIn(0, 100)
    }

    fun significantAttributes(
        ranked: List<AttributeImportanceRanker.RankedAttribute>,
    ): List<AttributeImportanceRanker.RankedAttribute> {
        if (ranked.isEmpty()) return emptyList()
        val itemValue = ranked.sumOf { it.estimatedValue }.coerceAtLeast(1.0)
        val minShare = ConfigManager.config.lowball.compAttributeMinValueSharePercent.coerceIn(1, 50) / 100.0
        val floor = itemValue * minShare
        return ranked.filter { attr ->
            attr.key != "base_item" && attr.estimatedValue >= floor
        }
    }

    private fun legacyAttributeMatchPercent(
        tradeAttrs: Map<String, String>,
        auction: CoflSkyApi.CoflAuction,
    ): Int {
        val tradeRecomb = tradeAttrs["recombobulated"]?.equals("yes", true) == true
        val compRecomb = auction.rarityUpgrades > 0
        if (tradeRecomb != compRecomb) return 20

        val diff = explain(tradeAttrs, auction)
        if (diff == "Very similar attributes") return 100
        var score = 100
        if (diff.contains("Stars:", ignoreCase = true)) score -= 40
        if (diff.contains("reforge", ignoreCase = true) && !diff.contains("Same reforge", ignoreCase = true)) score -= 18
        if (diff.contains("recombobulated", ignoreCase = true)) score -= 55
        if (diff.contains("HPB:", ignoreCase = true)) score -= 10
        if (diff.contains("vs comp", ignoreCase = true) || diff.contains("lacks", ignoreCase = true)) score -= 15
        return score.coerceIn(15, 99)
    }

    private fun matchScoreForAttribute(
        attr: AttributeImportanceRanker.RankedAttribute,
        profile: AuctionCompMatcher.QueryProfile,
        auction: CoflSkyApi.CoflAuction,
    ): Double = when {
        attr.key.startsWith("stars:") ->
            if (auction.upgradeLevel == profile.stars) 1.0 else 0.0
        attr.key == "recombobulated" ->
            if ((auction.rarityUpgrades > 0) == profile.recombobulated) 1.0 else 0.0
        attr.key.startsWith("enchant:") -> enchantMatchScore(attr, profile, auction)
        attr.key.startsWith("hpb:") -> {
            val want = attr.key.removePrefix("hpb:").toIntOrNull() ?: profile.hotPotatoCount
            val diff = abs(auction.hotPotatoCount - want)
            when {
                diff == 0 -> 1.0
                diff <= 2 -> 0.85
                diff <= 5 -> 0.5
                else -> 0.0
            }
        }
        attr.key.startsWith("reforge:") -> {
            val want = attr.key.removePrefix("reforge:")
            if (auction.reforge?.lowercase() == want) 1.0 else 0.0
        }
        else -> 1.0
    }

    private fun enchantMatchScore(
        attr: AttributeImportanceRanker.RankedAttribute,
        profile: AuctionCompMatcher.QueryProfile,
        auction: CoflSkyApi.CoflAuction,
    ): Double {
        val parts = attr.key.removePrefix("enchant:").split(':')
        if (parts.size < 2) return 0.0
        val key = parts[0]
        val wantLevel = parts[1].toIntOrNull() ?: return 0.0
        val compMap = auction.enchantments.associate { it.first.lowercase() to it.second }
        val compLevel = compMap[key] ?: 0
        val tradeLevel = profile.enchants[key] ?: 0
        val q = tradeLevel.coerceAtLeast(wantLevel)
        val c = compLevel
        return when {
            q == 0 && c == 0 -> 1.0
            q == 0 || c == 0 -> 0.0
            q == c -> 1.0
            abs(q - c) == 1 -> 0.82
            abs(q - c) == 2 -> 0.55
            else -> 0.2
        }
    }

    private fun compareEnchantKey(
        attr: AttributeImportanceRanker.RankedAttribute,
        profile: AuctionCompMatcher.QueryProfile,
        auction: CoflSkyApi.CoflAuction,
    ): List<String> {
        val parts = attr.key.removePrefix("enchant:").split(':')
        if (parts.size < 2) return emptyList()
        val key = parts[0]
        val level = parts[1].toIntOrNull() ?: return emptyList()
        val compMap = auction.enchantments.associate { it.first.lowercase() to it.second }
        val tradeLevel = profile.enchants[key] ?: level
        val compLevel = compMap[key] ?: 0
        return when {
            tradeLevel == compLevel -> emptyList()
            tradeLevel > 0 && compLevel == 0 ->
                listOf("You have ${formatEnchantName(key)} $tradeLevel, comp lacks it")
            tradeLevel == 0 && compLevel > 0 ->
                listOf("Comp has ${formatEnchantName(key)} $compLevel, you lack it")
            else -> listOf("${formatEnchantName(key)}: yours $tradeLevel vs comp $compLevel")
        }
    }

    private fun compareReforge(trade: Map<String, String>, compReforge: String?): String? {
        val tradeRef = trade["reforge"]?.lowercase() ?: return compReforge?.let { "Comp reforge: ${title(it)}" }
        val comp = compReforge?.lowercase()
        return when {
            comp == null -> null
            tradeRef == comp -> "Same reforge"
            else -> "Reforge: yours ${title(tradeRef)} vs comp ${title(comp)}"
        }
    }

    private fun compareStars(trade: Map<String, String>, compStars: Int): String? {
        val tradeStars = trade["stars"]?.let { Regex("(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
        if (tradeStars == 0 && compStars == 0) return null
        return when {
            tradeStars == compStars -> "Same stars ($tradeStars)"
            else -> "Stars: yours $tradeStars vs comp $compStars"
        }
    }

    private fun compareRecomb(trade: Map<String, String>, compRecomb: Int): String? {
        val tradeHas = trade["recombobulated"]?.equals("yes", true) == true
        val compHas = compRecomb > 0
        return when {
            tradeHas == compHas -> null
            compHas && !tradeHas -> "Comp is recombobulated"
            !compHas && tradeHas -> "Yours is recombobulated, comp is not"
            else -> null
        }
    }

    private fun compareHpb(trade: Map<String, String>, compHpb: Int): String? {
        val tradeHpb = trade["hot potato books"]?.toIntOrNull() ?: 0
        if (tradeHpb == 0 && compHpb == 0) return null
        val diff = abs(tradeHpb - compHpb)
        return when {
            diff == 0 -> null
            diff <= 2 -> "HPB close (yours $tradeHpb, comp $compHpb)"
            else -> "HPB: yours $tradeHpb vs comp $compHpb"
        }
    }

    private fun compareEnchants(
        trade: Map<String, String>,
        compEnchants: List<Pair<String, Int>>,
    ): List<String> {
        val tradeLine = trade["enchantments"] ?: return emptyList()
        val tradeMap = parseEnchantLine(tradeLine)
        val compMap = compEnchants.associate { it.first.lowercase() to it.second }
        val keys = (tradeMap.keys + compMap.keys).toSet()
        val diffs = mutableListOf<String>()

        for (key in keys.sorted()) {
            val t = tradeMap[key] ?: 0
            val c = compMap[key] ?: 0
            if (t == 0 && c == 0) continue
            when {
                t > 0 && c == 0 -> diffs += "You have ${formatEnchantName(key)} $t, comp lacks it"
                t == 0 && c > 0 -> diffs += "Comp has ${formatEnchantName(key)} $c, you lack it"
                t != c -> diffs += "${formatEnchantName(key)}: yours $t vs comp $c"
            }
        }
        return diffs.take(2)
    }

    private fun parseEnchantLine(line: String): Map<String, Int> {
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

    private fun title(raw: String): String =
        raw.split('_', ' ').joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
}
