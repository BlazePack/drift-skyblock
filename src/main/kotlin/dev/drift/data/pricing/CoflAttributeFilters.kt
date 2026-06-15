package dev.drift.data.pricing

import net.minecraft.nbt.CompoundTag

/**
 * Builds Cofl server-side attribute filters from an item's real NBT so price
 * searches only return auctions that actually match the item (kills, dye,
 * reforge, recomb, stars, valuable enchants). Tiers relax progressively when
 * the strictest search finds too few comps.
 */
object CoflAttributeFilters {

    data class NotableEnchant(val key: String, val level: Int, val bookValue: Double)

    /** Plain-data view of the item — keeps tier building testable without Minecraft. */
    data class ItemAttributes(
        val reforge: String? = null,
        val recombobulated: Boolean = false,
        val stars: Int = 0,
        val hotPotatoCount: Int = 0,
        val dyeItem: String? = null,
        /** Normalized pet level for Cofl comp search (pets only). */
        val petLevel: Int? = null,
        /** NBT kill-count keys → counts, e.g. "eman_kills" → 150000. */
        val kills: Map<String, Long> = emptyMap(),
        val enchants: List<NotableEnchant> = emptyList(),
    )

    data class Tier(val label: String, val filters: Map<String, String>)

    /** Enchants worth at least this much (book value) participate in tier 1. */
    private const val TIER1_ENCHANT_MIN = 1_000_000.0

    /** Enchants worth at least this much are "value drivers" kept in tier 2. */
    private const val DRIVER_ENCHANT_MIN = 10_000_000.0

    /** Kill counts below this don't move price enough to filter by. */
    private const val MIN_KILLS_TO_FILTER = 5_000L

    fun extract(
        extra: CompoundTag?,
        stars: Int,
        enchants: List<NotableEnchant>,
        petLevel: Int? = null,
    ): ItemAttributes {
        if (extra == null) return ItemAttributes(stars = stars, enchants = enchants, petLevel = petLevel)
        val kills = extra.keySet()
            .filter { it.endsWith("_kills") }
            .mapNotNull { key ->
                val v = SkyBlockNbtReader.getLong(extra, key)
                    ?: SkyBlockNbtReader.getInt(extra, key)?.toLong()
                v?.takeIf { it > 0 }?.let { key to it }
            }.toMap()
        return ItemAttributes(
            reforge = SkyBlockNbtReader.getString(extra, "modifier"),
            recombobulated = (SkyBlockNbtReader.getInt(extra, "rarity_upgrades") ?: 0) > 0,
            stars = stars,
            hotPotatoCount = SkyBlockNbtReader.getInt(extra, "hot_potato_count") ?: 0,
            dyeItem = SkyBlockNbtReader.getString(extra, "dye_item"),
            petLevel = petLevel,
            kills = kills,
            enchants = enchants,
        )
    }

    /**
     * Strict → loose filter tiers, each restricted to filters Cofl actually
     * supports for this item tag. The last tier is always unfiltered.
     */
    fun buildTiers(attrs: ItemAttributes, supportedFilters: Set<String>): List<Tier> {
        fun supported(map: Map<String, String>): Map<String, String> =
            map.filterKeys { it in supportedFilters }

        val killFilters = attrs.kills
            .filterValues { it >= MIN_KILLS_TO_FILTER }
            .map { (key, count) -> killFilterName(key) to killRange(count) }
            .toMap()

        val dyeFilter = attrs.dyeItem?.let { mapOf("DyeItem" to it.uppercase()) } ?: emptyMap()
        val recombFilter = if (attrs.recombobulated) mapOf("Recombobulated" to "true") else emptyMap()
        val reforgeFilter = attrs.reforge?.let { mapOf("Reforge" to it.lowercase()) } ?: emptyMap()
        val starsFilter = if (attrs.stars > 0) mapOf("Stars" to attrs.stars.toString()) else emptyMap()
        val hpbFilter = if (attrs.hotPotatoCount > 0) {
            mapOf("HotPotatoCount" to attrs.hotPotatoCount.toString())
        } else {
            emptyMap()
        }
        val petLevelFilter = attrs.petLevel?.let { level ->
            PetLevelNormalizer.coflFilterKey(supportedFilters)?.let { key -> mapOf(key to level.toString()) }
        } ?: emptyMap()

        fun enchantFilters(minValue: Double, limit: Int): Map<String, String> =
            attrs.enchants
                .filter { it.bookValue >= minValue }
                .sortedByDescending { it.bookValue }
                .take(limit)
                .associate { it.key.lowercase() to it.level.toString() }

        val tier1 = supported(
            reforgeFilter + recombFilter + starsFilter + hpbFilter + dyeFilter +
                petLevelFilter + killFilters + enchantFilters(TIER1_ENCHANT_MIN, 3),
        )
        val tier2 = supported(
            recombFilter + starsFilter + dyeFilter + petLevelFilter + killFilters +
                enchantFilters(DRIVER_ENCHANT_MIN, 2),
        )
        val tier3 = supported(biggestDriver(attrs, dyeFilter, killFilters, recombFilter, starsFilter))

        val tiers = mutableListOf<Tier>()
        fun addTier(label: String, filters: Map<String, String>) {
            if (filters.isEmpty()) return
            if (tiers.any { it.filters == filters }) return
            tiers += Tier(label, filters)
        }
        addTier("exact", tier1)
        addTier("drivers", tier2)
        addTier("primary", tier3)
        tiers += Tier("any", emptyMap())
        return tiers
    }

    /** The single attribute most likely to dominate price. */
    private fun biggestDriver(
        attrs: ItemAttributes,
        dye: Map<String, String>,
        kills: Map<String, String>,
        recomb: Map<String, String>,
        stars: Map<String, String>,
    ): Map<String, String> {
        if (dye.isNotEmpty()) return dye
        val topEnchant = attrs.enchants
            .filter { it.bookValue >= DRIVER_ENCHANT_MIN }
            .maxByOrNull { it.bookValue }
        if (topEnchant != null) return mapOf(topEnchant.key.lowercase() to topEnchant.level.toString())
        if (kills.isNotEmpty()) return kills
        if (stars.isNotEmpty()) return stars
        return recomb
    }

    /** "eman_kills" → "EmanKills" (Cofl pascal-cases NBT kill keys). */
    fun killFilterName(nbtKey: String): String =
        nbtKey.split('_').joinToString("") { part ->
            part.replaceFirstChar { it.uppercase() }
        }

    /** Comparable kill bracket: same order of magnitude, not exact match. */
    fun killRange(count: Long): String {
        val low = (count * 0.5).toLong()
        val high = (count * 2.0).toLong().coerceAtLeast(count + 1_000)
        return "$low-$high"
    }

    fun describe(tier: Tier): String =
        if (tier.filters.isEmpty()) {
            "${tier.label}: no filters"
        } else {
            "${tier.label}: " + tier.filters.entries.joinToString(", ") { "${it.key}=${it.value}" }
        }
}
