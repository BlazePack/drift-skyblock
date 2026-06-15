package dev.drift.data.ai

import dev.drift.config.ConfigManager
import dev.drift.data.api.CoflSkyApi
import dev.drift.data.pricing.SkyBlockNbtReader
import net.minecraft.nbt.CompoundTag
import kotlin.math.abs

/**
 * Weighted feature vectors — expensive attributes (Chimera, etc.) dominate similarity.
 * Not neural embeddings; deterministic vectors for fast local cosine search.
 */
object ItemFeatureEncoder {
    /** Per-level enchant weight; ultimate tier enchants weighted much higher. */
    private val ENCHANT_WEIGHTS = mapOf(
        "ultimate_chimera" to 12.0,
        "ultimate_wise" to 5.0,
        "ultimate_jerry" to 4.0,
        "ultimate_bank" to 4.0,
        "ultimate_hollow" to 4.0,
        "ultimate_last_stand" to 4.0,
        "ultimate_soul_eater" to 4.0,
        "ultimate_swarm" to 4.0,
        "ultimate_rend" to 4.0,
        "ultimate_one_for_all" to 6.0,
        "sharpness" to 0.45,
        "critical" to 0.4,
        "syphon" to 0.35,
        "looting" to 0.3,
        "scavenger" to 0.3,
        "vampirism" to 0.35,
        "life_steal" to 0.35,
        "prosperity" to 0.5,
        "efficiency" to 0.25,
        "fortune" to 0.3,
    )

    private const val RECOMB_WEIGHT = 8.0
    private const val HPB_WEIGHT = 0.35
    private const val STAR_WEIGHT = 2.0
    private const val REFORGE_WEIGHT = 1.5

    fun encode(internalId: String?, extra: CompoundTag?, reforge: String?, dungeonStars: Int): FloatArray {
        val dims = ConfigManager.config.aiPricing.vectorDimensions.coerceIn(64, 256)
        val vector = FloatArray(dims)

        hashInto(vector, 0, 16, internalId?.uppercase() ?: "UNKNOWN")

        var slot = 16
        for ((key, level) in SkyBlockNbtReader.enchantments(extra)) {
            val base = ENCHANT_WEIGHTS[key.lowercase()] ?: 0.2
            val contribution = base * level
            hashInto(vector, slot, 32, "ench:$key")
            val idx = (slot + abs(key.hashCode()) % 16).coerceIn(0, vector.lastIndex)
            vector[idx] += contribution.toFloat()
            slot = (slot + 1) % (dims - 32).coerceAtLeast(1) + 32
        }

        if (SkyBlockNbtReader.getInt(extra, "rarity_upgrades")?.takeIf { it > 0 } != null) {
            vector[48] += RECOMB_WEIGHT.toFloat()
        }

        SkyBlockNbtReader.getInt(extra, "hot_potato_count")?.let {
            vector[49] += (it * HPB_WEIGHT).toFloat()
        }

        val stars = SkyBlockNbtReader.getInt(extra, "dungeon_item_level")
            ?: SkyBlockNbtReader.getInt(extra, "upgrade_level")
            ?: dungeonStars
        if (stars > 0) vector[50] += (stars * STAR_WEIGHT).toFloat()

        reforge?.let {
            hashInto(vector, 51, 8, "ref:$it")
            vector[51] += REFORGE_WEIGHT.toFloat()
        }

        hashInto(vector, 60, 8, internalId?.uppercase() ?: "")

        return VectorMath.normalize(vector)
    }

    /** Same feature space as [encode] for Cofl sold/active comps. */
    fun encodeCoflAuction(auction: CoflSkyApi.CoflAuction): FloatArray {
        val dims = ConfigManager.config.aiPricing.vectorDimensions.coerceIn(64, 256)
        val vector = FloatArray(dims)

        hashInto(vector, 0, 16, auction.tag.uppercase())

        var slot = 16
        for ((key, level) in auction.enchantments) {
            val base = ENCHANT_WEIGHTS[key.lowercase()] ?: 0.2
            val contribution = base * level
            hashInto(vector, slot, 32, "ench:$key")
            val idx = (slot + abs(key.hashCode()) % 16).coerceIn(0, vector.lastIndex)
            vector[idx] += contribution.toFloat()
            slot = (slot + 1) % (dims - 32).coerceAtLeast(1) + 32
        }

        if (auction.rarityUpgrades > 0) {
            vector[48] += RECOMB_WEIGHT.toFloat()
        }
        if (auction.hotPotatoCount > 0) {
            vector[49] += (auction.hotPotatoCount * HPB_WEIGHT).toFloat()
        }
        if (auction.upgradeLevel > 0) {
            vector[50] += (auction.upgradeLevel * STAR_WEIGHT).toFloat()
        }
        auction.reforge?.let {
            hashInto(vector, 51, 8, "ref:$it")
            vector[51] += REFORGE_WEIGHT.toFloat()
        }

        hashInto(vector, 60, 8, auction.tag.uppercase())
        return VectorMath.normalize(vector)
    }

    private fun hashInto(vector: FloatArray, offset: Int, length: Int, key: String) {
        if (key.isEmpty()) return
        for (i in 0 until length) {
            val idx = offset + i
            if (idx >= vector.size) break
            vector[idx] += ((key.hashCode() ushr (i * 3)) and 0xFF) / 255.0f
        }
    }
}
