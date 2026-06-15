package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.data.api.CoflSkyApi
import net.minecraft.nbt.CompoundTag

/**
 * Finds BIN/sold comps by tiered attribute importance (expensive enchants/stars first).
 */
object TieredCompMatcher {
    data class ScoredAuction(
        val auction: CoflSkyApi.CoflAuction,
        val tierScore: Double,
        val matchPercent: Int,
        val differences: String,
        val mustMisses: Int,
    )

    fun buildRankedAttributes(
        extra: CompoundTag?,
        profile: AuctionCompMatcher.QueryProfile,
        tradeAttrs: Map<String, String>,
        internalId: String? = null,
    ): List<AttributeImportanceRanker.RankedAttribute> {
        val ranked = AttributeImportanceRanker.rank(extra, profile, internalId)
        return ranked.ifEmpty {
            listOf(
                AttributeImportanceRanker.RankedAttribute(
                    key = "base",
                    display = "item",
                    estimatedValue = 1.0,
                    tier = AttributeImportanceRanker.Tier.OPTIONAL,
                ),
            )
        }
    }

    fun filterByMustAttributes(
        pool: List<CoflSkyApi.CoflAuction>,
        profile: AuctionCompMatcher.QueryProfile,
        ranked: List<AttributeImportanceRanker.RankedAttribute>,
    ): List<CoflSkyApi.CoflAuction> {
        if (pool.isEmpty()) return pool
        return pool.filter { auction -> passesMustAttributes(profile, auction, ranked) }
    }

    fun pickTopComps(
        pool: List<CoflSkyApi.CoflAuction>,
        extra: CompoundTag?,
        profile: AuctionCompMatcher.QueryProfile,
        tradeAttrs: Map<String, String>,
        ranked: List<AttributeImportanceRanker.RankedAttribute>,
        limit: Int = 3,
    ): List<ScoredAuction> {
        if (pool.isEmpty()) return emptyList()
        val minMatch = ConfigManager.config.lowball.compMinAttributeMatchPercent.coerceIn(50, 100)
        val scored = pool.mapNotNull { auction ->
            scoreAuction(auction, profile, tradeAttrs, ranked)?.let { (tierScore, mustMisses) ->
                ScoredAuction(
                    auction = auction,
                    tierScore = tierScore,
                    matchPercent = CompAttributeDiff.attributeMatchPercent(tradeAttrs, auction, ranked, profile),
                    differences = CompAttributeDiff.explain(tradeAttrs, auction, ranked, profile),
                    mustMisses = mustMisses,
                )
            }
        }
        return scored
            .filter { it.matchPercent >= minMatch && it.mustMisses == 0 }
            .sortedWith(
                compareBy<ScoredAuction> { it.mustMisses }
                    .thenByDescending { it.tierScore }
                    .thenBy { it.auction.price },
            )
            .take(limit.coerceIn(1, 10))
    }

    private fun passesMustAttributes(
        profile: AuctionCompMatcher.QueryProfile,
        auction: CoflSkyApi.CoflAuction,
        ranked: List<AttributeImportanceRanker.RankedAttribute>,
    ): Boolean {
        for (attr in ranked) {
            if (attr.tier != AttributeImportanceRanker.Tier.MUST) continue
            when {
                attr.key == "recombobulated" -> {
                    val compHas = auction.rarityUpgrades > 0
                    if (profile.recombobulated != compHas) return false
                }
                attr.key.startsWith("stars:") -> {
                    if (profile.stars > 0 && auction.upgradeLevel != profile.stars) return false
                }
                attr.key.startsWith("enchant:") -> {
                    if (!attributeMatches(attr, profile, auction)) return false
                }
            }
        }
        return true
    }

    private fun scoreAuction(
        auction: CoflSkyApi.CoflAuction,
        profile: AuctionCompMatcher.QueryProfile,
        tradeAttrs: Map<String, String>,
        ranked: List<AttributeImportanceRanker.RankedAttribute>,
    ): Pair<Double, Int>? {
        if (profile.stars > 0 && auction.upgradeLevel != profile.stars) return null
        if (profile.recombobulated && auction.rarityUpgrades == 0) return null

        var tierScore = 0.0
        var mustMisses = 0
        val compEnchants = auction.enchantments.associate { it.first.lowercase() to it.second }

        for (attr in ranked) {
            val matched = attributeMatches(attr, profile, compEnchants, auction)
            when (attr.tier) {
                AttributeImportanceRanker.Tier.MUST -> {
                    if (!matched) {
                        mustMisses++
                        tierScore -= attr.estimatedValue * 2.0
                    } else {
                        tierScore += attr.estimatedValue
                    }
                }
                AttributeImportanceRanker.Tier.USUALLY -> {
                    if (matched) tierScore += attr.estimatedValue * 0.75
                    else tierScore -= attr.estimatedValue * 0.35
                }
                AttributeImportanceRanker.Tier.OPTIONAL -> {
                    if (matched) tierScore += attr.estimatedValue * 0.15
                }
            }
        }

        if (mustMisses > 2) return null
        return tierScore to mustMisses
    }

    private fun attributeMatches(
        attr: AttributeImportanceRanker.RankedAttribute,
        profile: AuctionCompMatcher.QueryProfile,
        auction: CoflSkyApi.CoflAuction,
    ): Boolean {
        val compEnchants = auction.enchantments.associate { it.first.lowercase() to it.second }
        return attributeMatches(attr, profile, compEnchants, auction)
    }

    private fun attributeMatches(
        attr: AttributeImportanceRanker.RankedAttribute,
        profile: AuctionCompMatcher.QueryProfile,
        compEnchants: Map<String, Int>,
        auction: CoflSkyApi.CoflAuction,
    ): Boolean = when {
        attr.key.startsWith("stars:") -> auction.upgradeLevel == profile.stars
        attr.key.startsWith("enchant:") -> {
            val parts = attr.key.removePrefix("enchant:").split(':')
            if (parts.size < 2) return false
            val key = parts[0]
            val level = parts[1].toIntOrNull() ?: return false
            compEnchants[key] == level
        }
        attr.key == "recombobulated" -> auction.rarityUpgrades > 0
        attr.key.startsWith("hpb:") -> {
            val want = attr.key.removePrefix("hpb:").toIntOrNull() ?: 0
            kotlin.math.abs(auction.hotPotatoCount - want) <= 2
        }
        attr.key.startsWith("reforge:") -> {
            val want = attr.key.removePrefix("reforge:")
            auction.reforge?.lowercase() == want
        }
        else -> true
    }
}
