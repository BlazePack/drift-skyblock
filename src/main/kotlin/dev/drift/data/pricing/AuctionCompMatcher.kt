package dev.drift.data.pricing

import dev.drift.data.api.CoflSkyApi
import net.minecraft.nbt.CompoundTag

/** Builds the query profile (stars, HPB, recomb, reforge, enchants) used to match Cofl comps. */
object AuctionCompMatcher {
    data class QueryProfile(
        val stars: Int,
        val hotPotatoCount: Int,
        val recombobulated: Boolean,
        val reforge: String?,
        val enchants: Map<String, Int>,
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
}
