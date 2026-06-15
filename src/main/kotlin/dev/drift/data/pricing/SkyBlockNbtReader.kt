package dev.drift.data.pricing

import com.google.gson.JsonParser
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NumericTag
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.world.item.ItemStack

/** Reads Hypixel SkyBlock item NBT from CUSTOM_DATA (ExtraAttributes). */
object SkyBlockNbtReader {
    fun extraAttributes(stack: ItemStack): CompoundTag? {
        val root = stack.get(DataComponents.CUSTOM_DATA)?.copyTag() ?: return null
        if (root.isEmpty) return null
        // 1.21+ Hypixel: SkyBlock fields live on CUSTOM_DATA root.
        if (root.contains("id") || root.contains("enchantments") || root.contains("petInfo")) {
            return root
        }
        val nested = root.getCompoundOrEmpty("ExtraAttributes")
        if (!nested.isEmpty) return nested
        return root
    }

    fun internalId(extra: CompoundTag?): String? {
        if (extra == null || !extra.contains("id")) return null
        return extra.getString("id").orElse("").takeIf { it.isNotEmpty() }?.uppercase()
    }

    fun getString(extra: CompoundTag?, key: String): String? =
        extra?.getString(key)?.orElse("")?.takeIf { it.isNotEmpty() }

    fun getInt(extra: CompoundTag?, key: String): Int? =
        extra?.getInt(key)?.orElse(0)?.takeIf { it != 0 }

    fun getLong(extra: CompoundTag?, key: String): Long? =
        extra?.getLong(key)?.orElse(0L)?.takeIf { it != 0L }

    fun getByte(extra: CompoundTag?, key: String): Int? =
        extra?.getByte(key)?.orElse(0)?.toInt()?.takeIf { it != 0 }

    fun getBoolean(extra: CompoundTag?, key: String): Boolean? =
        extra?.getBoolean(key)?.orElse(false)?.takeIf { it }

    fun enchantments(extra: CompoundTag?): List<Pair<String, Int>> {
        val ench = extra?.getCompoundOrEmpty("enchantments") ?: return emptyList()
        if (ench.isEmpty) return emptyList()
        return ench.keySet().mapNotNull { key ->
            val level = ench.getInt(key).orElse(0)
            if (level > 0) key to level else null
        }.sortedByDescending { it.second }
    }

    fun runes(extra: CompoundTag?): List<Pair<String, Int>> {
        val runes = extra?.getCompoundOrEmpty("runes") ?: return emptyList()
        if (runes.isEmpty) return emptyList()
        return runes.keySet().mapNotNull { key ->
            val level = runes.getInt(key).orElse(0)
            if (level > 0) key to level else null
        }
    }

    fun gemstones(extra: CompoundTag?): List<String> {
        val gems = extra?.getCompoundOrEmpty("gems") ?: return emptyList()
        if (!gems.isEmpty) {
            return gems.keySet().map { key -> formatGemKey(key, gems.get(key)) }
        }
        return extra?.keySet().orEmpty()
            .filter { it.startsWith("gemstone_") || it.endsWith("_gem") }
            .map { formatGemKey(it, extra.get(it)) }
    }

    private fun formatGemKey(key: String, tag: Tag?): String {
        val suffix = when (tag) {
            is CompoundTag -> " (${tag.size()} fields)"
            is StringTag -> " ${tag.value}"
            is NumericTag -> " lvl ${tag.asInt()}"
            else -> ""
        }
        return key.replace('_', ' ') + suffix
    }

    fun petInfo(extra: CompoundTag?): PetSummary? {
        val json = getString(extra, "petInfo") ?: return null
        return try {
            val obj = JsonParser.parseString(json).asJsonObject
            PetSummary(
                type = obj.get("type")?.asString,
                tier = obj.get("tier")?.asString,
                exp = obj.get("exp")?.asDouble,
                candyUsed = obj.get("candyUsed")?.asInt,
                skin = obj.get("skin")?.asString,
                heldItem = obj.get("heldItem")?.asString,
            )
        } catch (_: Exception) {
            null
        }
    }

    data class PetSummary(
        val type: String?,
        val tier: String?,
        val exp: Double?,
        val candyUsed: Int?,
        val skin: String?,
        val heldItem: String?,
    )

    /** Known ExtraAttributes keys → display labels (wiki / NEU aligned). */
    val knownAttributeLabels = mapOf(
        "id" to "item id",
        "modifier" to "reforge",
        "hot_potato_count" to "hot potato books",
        "fuming_potato_book_count" to "fuming potato books",
        "farming_for_dummies_count" to "farming for dummies",
        "rarity_upgrades" to "recombobulated",
        "dungeon_item_level" to "stars",
        "upgrade_level" to "stars",
        "ethermerged" to "ethermerged",
        "ethermerge" to "ethermerged",
        "art_of_war_count" to "art of war",
        "mana_disintegrator_count" to "mana disintegrators",
        "tuned_transmission" to "transmission tuners",
        "polarvoid" to "polarvoid books",
        "bookworm_books" to "bookworm books",
        "farmed_cultivating" to "cultivating",
        "mined_crops" to "mined crops",
        "pickup_level" to "pickup level",
        "compact_blocks" to "compact blocks",
        "blocks_walked" to "blocks walked",
        "winning_bid" to "winning bid",
        "auction_id" to "auction id",
        "donated_mana" to "donated mana",
        "mithril_infusion" to "mithril infusion",
        "free_will" to "free will",
        "rift_transferred" to "rift transferred",
        "boss_collection_chests" to "boss collection chests",
        "ability_scroll" to "ability scroll",
        "skin" to "skin",
        "item_skin" to "skin",
        "dye" to "dye",
        "color" to "color",
        "edition" to "edition",
        "drill_fuel" to "drill fuel",
        "stored_energy" to "stored energy",
        "scroll_exp" to "scroll exp",
        "power_ability_scroll" to "power ability scroll",
        "potion" to "potion",
        "potion_name" to "effect",
        "potion_level" to "level",
        "potion_type" to "type",
        "candyUsed" to "pet candy",
        "exp" to "exp",
        "tier" to "tier",
        "type" to "pet",
        "heldItem" to "held item",
    )

    private val skipStorageKeys = setOf(
        "uuid", "uid", "enchantments", "runes", "gems", "petInfo",
    )

    /** Shard attributes (e.g. lifeline, dominance) stored in ExtraAttributes.attributes. */
    fun shardAttributes(extra: CompoundTag?): List<Pair<String, Int>> {
        val attrs = extra?.getCompoundOrEmpty("attributes") ?: return emptyList()
        if (attrs.isEmpty) return emptyList()
        return attrs.keySet().mapNotNull { key ->
            val level = attrs.getInt(key).orElse(0)
            if (level > 0) formatEnchantKey(key) to level else null
        }.sortedByDescending { it.second }
    }

    /**
     * Every scalar / small compound ExtraAttributes field not already captured.
     * Skips uuid, full enchant list, runes, gems, petInfo (handled elsewhere).
     */
    fun collectRemainingAttributes(
        extra: CompoundTag?,
        existingLabels: Set<String>,
    ): List<Pair<String, String>> {
        if (extra == null) return emptyList()
        val have = existingLabels.map { it.lowercase() }.toMutableSet()
        val out = mutableListOf<Pair<String, String>>()

        for (key in extra.keySet().sorted()) {
            if (key in skipStorageKeys) continue
            val label = knownAttributeLabels[key] ?: key.replace('_', ' ')
            if (label.lowercase() in have) continue

            when (key) {
                "attributes" -> {
                    val shards = shardAttributes(extra)
                    if (shards.isNotEmpty()) {
                        val value = shards.joinToString(", ") { "${it.first} ${it.second}" }
                        out += "shard attributes" to value
                        have += "shard attributes"
                    }
                    continue
                }
                "mithril_infusion", "rift_transferred", "free_will", "ethermerged" -> {
                    if (getBoolean(extra, key) == true) {
                        out += label to "yes"
                        have += label.lowercase()
                    }
                    continue
                }
                "rarity_upgrades" -> {
                    getInt(extra, key)?.let {
                        out += "recombobulated" to "yes"
                        have += "recombobulated"
                    }
                    continue
                }
            }

            val value = formatStorageValue(extra.get(key)) ?: continue
            if (value.isBlank()) continue
            out += label to value
            have += label.lowercase()
        }
        return out
    }

    private fun formatStorageValue(tag: Tag?): String? = when (tag) {
        null -> null
        is StringTag -> {
            val v = tag.value.trim()
            when {
                v.isEmpty() -> null
                v.startsWith("{") && v.length > 80 -> null
                else -> v
            }
        }
        is NumericTag -> {
            val n = tag.asLong().orElse(0L)
            when {
                n == 0L -> null
                n >= 1_000_000 -> String.format("%.2fM", n / 1_000_000.0)
                n >= 1_000 -> String.format("%.1fk", n / 1_000.0)
                else -> n.toString()
            }
        }
        is CompoundTag -> {
            if (tag.isEmpty) return null
            if (tag.size() <= 8) {
                tag.keySet().joinToString(", ") { k ->
                    val v = formatStorageValue(tag.get(k)) ?: "?"
                    "$k=$v"
                }
            } else {
                "${tag.size()} fields"
            }
        }
        is ListTag -> if (tag.isEmpty()) null else "${tag.size} entries"
        else -> tag.toString().take(120)
    }

    private fun formatEnchantKey(key: String): String =
        key.lowercase().split('_').joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }

    fun dumpKnownAttributes(extra: CompoundTag?): List<String> = dumpAllAttributes(extra, knownOnly = true)

    /** Every ExtraAttributes key (sorted), with human labels where known. */
    fun dumpAllAttributes(extra: CompoundTag?, knownOnly: Boolean = false): List<String> {
        if (extra == null) return emptyList()
        val skip = setOf("enchantments", "runes", "gems", "petInfo")
        val lines = mutableListOf<String>()
        for (key in extra.keySet().sorted()) {
            if (key in skip) continue
            if (knownOnly && key !in knownAttributeLabels) continue
            val label = knownAttributeLabels[key] ?: key.replace('_', ' ')
            val value = formatTagValue(extra.get(key)) ?: continue
            lines += "§7$label: §f$value"
        }
        return lines
    }

    private fun formatTagValue(tag: Tag?): String? = when (tag) {
        null -> null
        is StringTag -> tag.value.takeIf { it.isNotEmpty() }
        is NumericTag -> tag.asInt().toString()
        is CompoundTag -> "${tag.size()} entries"
        is ListTag -> "${tag.size} list entries"
        else -> tag.toString()
    }
}
