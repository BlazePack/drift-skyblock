package dev.drift.data.pricing

import dev.drift.data.ai.ItemFeatureEncoder
import dev.drift.data.ai.VectorMath
import dev.drift.data.api.CoflSkyApi
import net.minecraft.nbt.CompoundTag

/** Rank Cofl active/sold auctions vs a trade item (stars, enchants, reforge). */
object AuctionCompMatcher {
    data class QueryProfile(
        val stars: Int,
        val hotPotatoCount: Int,
        val recombobulated: Boolean,
        val reforge: String?,
        val enchants: Map<String, Int>,
    )

    data class ScoredAuction(
        val auction: CoflSkyApi.CoflAuction,
        val similarity: Double,
        val matchPercent: Int,
        val differences: String,
    )

    fun buildQueryProfile(
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        tradeAttrs: Map<String, String>,
    ): QueryProfile {
        val fromNbt = SkyBlockNbtReader.getInt(extra, "dungeon_item_level")
            ?: SkyBlockNbtReader.getInt(extra, "upgrade_level")
            ?: analyzed.dungeonStars
        val fromRows = tradeAttrs["stars"]?.let { row ->
            Regex("(\\d+)").find(row)?.groupValues?.get(1)?.toIntOrNull()
        } ?: 0
        return QueryProfile(
            stars = maxOf(fromNbt, fromRows),
            hotPotatoCount = SkyBlockNbtReader.getInt(extra, "hot_potato_count") ?: 0,
            recombobulated = (SkyBlockNbtReader.getInt(extra, "rarity_upgrades") ?: 0) > 0,
            reforge = (SkyBlockNbtReader.getString(extra, "modifier") ?: analyzed.reforge)?.lowercase(),
            enchants = SkyBlockNbtReader.enchantments(extra).associate { it.first.lowercase() to it.second },
        )
    }

    fun filterByStars(pool: List<CoflSkyApi.CoflAuction>, queryStars: Int): List<CoflSkyApi.CoflAuction> =
        pool.filter { it.upgradeLevel == queryStars }

    fun rankSimilar(
        pool: List<CoflSkyApi.CoflAuction>,
        internalId: String,
        extra: CompoundTag?,
        profile: QueryProfile,
        tradeAttrs: Map<String, String>,
        limit: Int = 3,
    ): List<ScoredAuction> {
        if (pool.isEmpty()) return emptyList()
        val ranked = AttributeImportanceRanker.rank(extra, profile, internalId)
        val queryVector = ItemFeatureEncoder.encode(
            internalId,
            extra,
            profile.reforge,
            profile.stars,
        )
        return pool
            .map { auction ->
                val cosine = VectorMath.cosineSimilarity(
                    queryVector,
                    ItemFeatureEncoder.encodeCoflAuction(auction),
                )
                val sim = tunedSimilarity(profile, auction, cosine)
                ScoredAuction(
                    auction = auction,
                    similarity = sim,
                    matchPercent = CompAttributeDiff.attributeMatchPercent(tradeAttrs, auction, ranked, profile),
                    differences = CompAttributeDiff.explain(tradeAttrs, auction, ranked, profile),
                )
            }
            .sortedByDescending { it.similarity }
            .take(limit.coerceIn(1, 10))
    }

    fun attributesSummary(auction: CoflSkyApi.CoflAuction): String {
        val parts = mutableListOf<String>()
        auction.reforge?.let { parts += "reforge: $it" }
        if (auction.upgradeLevel > 0) parts += "stars: ${auction.upgradeLevel}"
        if (auction.hotPotatoCount > 0) parts += "hpb: ${auction.hotPotatoCount}"
        if (auction.rarityUpgrades > 0) parts += "recombobulated"
        val ench = auction.enchantments.take(8).joinToString(", ") { "${it.first} ${it.second}" }
        if (ench.isNotBlank()) parts += "enchants: $ench"
        return parts.joinToString(" · ").ifBlank { auction.itemName }
    }

    private fun tunedSimilarity(
        query: QueryProfile,
        auction: CoflSkyApi.CoflAuction,
        cosine: Double,
    ): Double {
        val structural = structuralScore(query, auction)
        return (0.15 * cosine + 0.85 * structural).coerceIn(0.0, 1.0)
    }

    private fun structuralScore(query: QueryProfile, auction: CoflSkyApi.CoflAuction): Double {
        var score = 0.0
        if (kotlin.math.abs(query.stars - auction.upgradeLevel) == 0) score += 0.40
        if (!query.reforge.isNullOrBlank() && !auction.reforge.isNullOrBlank()) {
            if (query.reforge == auction.reforge.lowercase()) score += 0.10
        }
        val hpbDiff = kotlin.math.abs(query.hotPotatoCount - auction.hotPotatoCount)
        score += when {
            hpbDiff == 0 -> 0.12
            hpbDiff <= 2 -> 0.07
            hpbDiff <= 5 -> 0.03
            else -> 0.0
        }
        if (query.recombobulated == (auction.rarityUpgrades > 0)) score += 0.08
        score += 0.30 * enchantSimilarity(query.enchants, auction.enchantments)
        return score.coerceIn(0.0, 1.0)
    }

    private fun enchantSimilarity(
        queryEnchants: Map<String, Int>,
        compEnchants: List<Pair<String, Int>>,
    ): Double {
        if (queryEnchants.isEmpty() && compEnchants.isEmpty()) return 1.0
        val compMap = compEnchants.associate { it.first.lowercase() to it.second }
        val keys = (queryEnchants.keys + compMap.keys).toSet()
        if (keys.isEmpty()) return 1.0
        var total = 0.0
        for (key in keys) {
            val q = queryEnchants[key] ?: 0
            val c = compMap[key] ?: 0
            val part = when {
                q == 0 && c == 0 -> 1.0
                q == 0 || c == 0 -> 0.0
                else -> {
                    val diff = kotlin.math.abs(q - c)
                    when {
                        diff == 0 -> 1.0
                        diff == 1 -> 0.82
                        diff == 2 -> 0.55
                        else -> 0.20
                    }
                }
            }
            total += part
        }
        return (total / keys.size.toDouble()).coerceIn(0.0, 1.0)
    }
}
