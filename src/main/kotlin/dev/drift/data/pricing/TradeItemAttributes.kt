package dev.drift.data.pricing

import com.google.gson.Gson
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack

/**
 * SkyBlock trade item metadata — structured modifiers, full NBT sweep, lore parsing.
 * All item enchantments from NBT are included in saved attributes (no value filter).
 */
object TradeItemAttributes {
    private val gson = Gson()
    private val petLevelLore = Regex("""\[Lvl\s*(\d+)]""", RegexOption.IGNORE_CASE)
    private val coinLore = Regex("""§.[87]\(?(?<num>[^)]*)\)?""")

    data class DetailRow(val label: String, val value: String)

    data class ItemDetails(
        val category: TradeItemCategory,
        val displayName: String,
        val internalId: String?,
        val rows: List<DetailRow>,
    ) {
        fun toJson(): String = gson.toJson(
            mapOf(
                "internal_id" to internalId,
                "category" to category.name,
                "display_name" to displayName,
                "attributes" to rows.associate { it.label to it.value },
            ),
        )

        /** Attribute map only — used for SQL `attributes_json`. */
        fun attributesJson(): String = gson.toJson(rows.associate { it.label to it.value })

        fun attributeSummary(): String =
            rows.joinToString(" · ") { "${it.label}: ${it.value}" }.take(400)
    }

    fun build(stack: ItemStack): ItemDetails {
        val lore = readLore(stack)
        val extra = SkyBlockNbtReader.extraAttributes(stack)
        val analyzed = ItemAnalyzer.analyze(stack)
        val category = TradeItemClassifier.classify(stack, extra, analyzed, lore)
        val rows = mutableListOf<DetailRow>()

        when (category) {
            TradeItemCategory.COIN -> rows += buildCoin(lore)
            else -> {
                addIdentity(rows, analyzed, stack)
                addUniversalModifiers(rows, extra, analyzed, lore)
                rows += buildCategoryExtras(category, stack, extra, analyzed, lore)
                addShardAttributes(rows, extra)
                addEnchantments(rows, extra)
                addRunes(rows, extra)
                addGemstones(rows, extra)
                addPetDetails(rows, extra, analyzed, lore)
                appendRemainingNbt(rows, extra)
                rows += LoreAttributeParser.parse(lore, analyzed, rows.map { it.label }.toSet())
            }
        }

        return ItemDetails(
            category = category,
            displayName = analyzed.cleanName,
            internalId = analyzed.internalId,
            rows = rows.distinctBy { it.label.lowercase() },
        )
    }

    private fun buildCategoryExtras(
        category: TradeItemCategory,
        stack: ItemStack,
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        lore: List<String>,
    ): List<DetailRow> = when (category) {
        TradeItemCategory.PET -> emptyList()
        TradeItemCategory.WEAPON -> buildWeaponExtras(extra)
        TradeItemCategory.ARMOR -> buildArmorExtras(extra)
        TradeItemCategory.TOOL -> buildToolExtras(extra)
        TradeItemCategory.ACCESSORY -> emptyList()
        TradeItemCategory.CONSUMABLE -> buildConsumable(extra)
        TradeItemCategory.MATERIAL -> buildMaterial(stack)
        TradeItemCategory.MISC -> buildMiscExtras(stack)
        TradeItemCategory.COIN -> emptyList()
    }

    private fun addIdentity(rows: MutableList<DetailRow>, analyzed: AnalyzedItem, stack: ItemStack) {
        analyzed.internalId?.let { rows += row("item id", formatInternalId(it)) }
        if (stack.count > 1) rows += row("amount", stack.count.toString())
    }

    /** Applies to every non-coin item — wiki “what makes an item valuable” baseline. */
    private fun addUniversalModifiers(
        rows: MutableList<DetailRow>,
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        lore: List<String>,
    ) {
        addReforge(rows, extra, analyzed)
        addStars(rows, extra, analyzed)
        addRecomb(rows, extra, lore)
        addHotPotato(rows, extra)
        addFumingPotato(rows, extra)
        addFarmingForDummies(rows, extra)
        addEthermerge(rows, extra)
        addAbilityScroll(rows, extra)
        addSoulbound(rows, analyzed)
    }

    private fun buildWeaponExtras(extra: CompoundTag?): List<DetailRow> {
        val rows = mutableListOf<DetailRow>()
        SkyBlockNbtReader.getInt(extra, "art_of_war_count")?.let { rows += row("art of war", it.toString()) }
        SkyBlockNbtReader.getInt(extra, "mana_disintegrator_count")?.let { rows += row("mana disintegrators", it.toString()) }
        SkyBlockNbtReader.getInt(extra, "tuned_transmission")?.let { rows += row("transmission tuners", it.toString()) }
        SkyBlockNbtReader.getInt(extra, "polarvoid")?.let { rows += row("polarvoid books", it.toString()) }
        SkyBlockNbtReader.getInt(extra, "bookworm_books")?.let { rows += row("bookworm books", it.toString()) }
        return rows
    }

    private fun buildArmorExtras(extra: CompoundTag?): List<DetailRow> = buildWeaponExtras(extra)

    private fun buildToolExtras(extra: CompoundTag?): List<DetailRow> {
        val rows = mutableListOf<DetailRow>()
        SkyBlockNbtReader.getInt(extra, "farmed_cultivating")?.let { rows += row("cultivating", formatNum(it)) }
        SkyBlockNbtReader.getInt(extra, "mined_crops")?.let { rows += row("mined crops", formatNum(it)) }
        SkyBlockNbtReader.getInt(extra, "pickup_level")?.let { rows += row("pickup level", it.toString()) }
        SkyBlockNbtReader.getInt(extra, "compact_blocks")?.let { rows += row("compact blocks", formatNum(it)) }
        SkyBlockNbtReader.getInt(extra, "blocks_walked")?.let { rows += row("blocks walked", formatNum(it)) }
        SkyBlockNbtReader.getString(extra, "drill_fuel")?.let { rows += row("drill fuel", it) }
        SkyBlockNbtReader.getInt(extra, "stored_energy")?.let { rows += row("stored energy", formatNum(it)) }
        return rows
    }

    private fun buildMiscExtras(stack: ItemStack): List<DetailRow> =
        if (stack.count > 1) listOf(row("amount", stack.count.toString())) else emptyList()

    private fun buildConsumable(extra: CompoundTag?): List<DetailRow> {
        val rows = mutableListOf<DetailRow>()
        SkyBlockNbtReader.getString(extra, "potion")?.let { rows += row("potion", it) }
        SkyBlockNbtReader.getString(extra, "potion_name")?.let { rows += row("effect", it) }
        SkyBlockNbtReader.getInt(extra, "potion_level")?.let { rows += row("level", it.toString()) }
        SkyBlockNbtReader.getString(extra, "potion_type")?.let { rows += row("type", it) }
        return rows
    }

    private fun buildMaterial(stack: ItemStack): List<DetailRow> =
        if (stack.count > 1) listOf(row("amount", stack.count.toString())) else emptyList()

    private fun buildCoin(lore: List<String>): List<DetailRow> {
        for (line in lore) {
            coinLore.find(line)?.groupValues?.get(1)?.let { num ->
                return listOf(row("amount", ItemAnalyzer.stripColor(num)))
            }
        }
        return emptyList()
    }

    private fun addPetDetails(
        rows: MutableList<DetailRow>,
        extra: CompoundTag?,
        analyzed: AnalyzedItem,
        lore: List<String>,
    ) {
        val normalization = PetLevelNormalizer.normalizeFromItem(extra, analyzed, lore)
        if (normalization != null) {
            rows += row("level", normalization.pricingLevel.toString())
            if (normalization.normalized) {
                rows += row("actual level", normalization.actualLevel.toString())
            }
        } else {
            readPetLevel(extra, analyzed, lore)?.let { rows += row("level", it) }
        }
        SkyBlockNbtReader.petInfo(extra)?.let { pet ->
            pet.type?.let { rows += row("pet", formatInternalId(it)) }
            pet.tier?.let { rows += row("tier", titleCase(it)) }
            pet.exp?.let { rows += row("exp", formatExp(it)) }
            pet.candyUsed?.takeIf { it > 0 }?.let { rows += row("pet candy", it.toString()) }
            pet.skin?.let { rows += row("skin", formatInternalId(it)) }
            pet.heldItem?.let { rows += row("held item", formatInternalId(it)) }
        }
    }

    private fun addShardAttributes(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        val shards = SkyBlockNbtReader.shardAttributes(extra)
        if (shards.isEmpty()) return
        val line = shards.joinToString(", ") { "${it.first} ${it.second}" }
        rows += row("shard attributes", line)
    }

    private fun appendRemainingNbt(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        val labels = rows.map { it.label }.toSet()
        for ((label, value) in SkyBlockNbtReader.collectRemainingAttributes(extra, labels)) {
            rows += row(label, value)
        }
    }

    private fun row(label: String, value: String) = DetailRow(label, value)

    private fun addSoulbound(rows: MutableList<DetailRow>, analyzed: AnalyzedItem) {
        if (analyzed.isSoulbound) rows += row("soulbound", "yes")
    }

    private fun addReforge(rows: MutableList<DetailRow>, extra: CompoundTag?, analyzed: AnalyzedItem) {
        val raw = SkyBlockNbtReader.getString(extra, "modifier") ?: analyzed.reforge ?: return
        rows += row("reforge", titleCase(raw))
    }

    private fun addStars(rows: MutableList<DetailRow>, extra: CompoundTag?, analyzed: AnalyzedItem) {
        val stars = SkyBlockNbtReader.getInt(extra, "dungeon_item_level")
            ?: SkyBlockNbtReader.getInt(extra, "upgrade_level")
            ?: analyzed.dungeonStars.takeIf { it > 0 }
            ?: return
        rows += row("stars", "$stars starred")
    }

    private fun addRecomb(rows: MutableList<DetailRow>, extra: CompoundTag?, lore: List<String>) {
        val nbt = SkyBlockNbtReader.getInt(extra, "rarity_upgrades")?.takeIf { it > 0 } != null
        val loreHit = lore.any {
            ItemAnalyzer.stripColor(it).contains("Recombobulated", ignoreCase = true)
        }
        if (nbt || loreHit) rows += row("recombobulated", "yes")
    }

    private fun addHotPotato(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        SkyBlockNbtReader.getInt(extra, "hot_potato_count")?.let {
            rows += row("hot potato books", it.toString())
        }
    }

    private fun addFumingPotato(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        SkyBlockNbtReader.getInt(extra, "fuming_potato_book_count")?.let {
            rows += row("fuming potato books", it.toString())
        }
    }

    private fun addFarmingForDummies(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        SkyBlockNbtReader.getInt(extra, "farming_for_dummies_count")?.let {
            rows += row("farming for dummies", it.toString())
        }
    }

    private fun addEnchantments(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        val line = EnchantBookPricing.formatAllEnchantsLine(extra)
        if (line.isBlank()) return
        rows += row("enchantments", line)
    }

    private fun addRunes(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        SkyBlockNbtReader.runes(extra).forEach { (name, lvl) ->
            rows += row("rune", "${EnchantBookPricing.formatEnchantName(name)} $lvl")
        }
    }

    private fun addGemstones(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        val gems = SkyBlockNbtReader.gemstones(extra)
        if (gems.isEmpty()) return
        if (gems.size <= 4) {
            gems.forEach { rows += row("gemstone", it) }
        } else {
            rows += row("gemstones", gems.joinToString("; "))
        }
    }

    private fun addAbilityScroll(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        SkyBlockNbtReader.getString(extra, "ability_scroll")?.let {
            rows += row("ability scroll", formatInternalId(it))
        }
        SkyBlockNbtReader.getString(extra, "power_ability_scroll")?.let {
            rows += row("power ability scroll", formatInternalId(it))
        }
    }

    private fun addEthermerge(rows: MutableList<DetailRow>, extra: CompoundTag?) {
        if (SkyBlockNbtReader.getBoolean(extra, "ethermerged") == true ||
            SkyBlockNbtReader.getByte(extra, "ethermerge") != null
        ) {
            rows += row("ethermerged", "yes")
        }
    }

    private fun readPetLevel(extra: CompoundTag?, analyzed: AnalyzedItem, lore: List<String>): String? {
        petLevelLore.find(analyzed.cleanName)?.groupValues?.get(1)?.let { return it }
        for (line in lore) {
            petLevelLore.find(ItemAnalyzer.stripColor(line))?.groupValues?.get(1)?.let { return it }
        }
        return null
    }

    private fun titleCase(raw: String): String =
        raw.lowercase().split('_', ' ').joinToString(" ") { w ->
            w.replaceFirstChar { c -> c.uppercase() }
        }

    private fun formatInternalId(raw: String): String = titleCase(raw.replace('_', ' '))

    private fun formatExp(exp: Double): String = when {
        exp >= 1_000_000 -> String.format("%.2fM", exp / 1_000_000)
        exp >= 1_000 -> String.format("%.1fk", exp / 1_000)
        else -> String.format("%.0f", exp)
    }

    private fun formatNum(n: Int): String = when {
        n >= 1_000_000 -> String.format("%.2fM", n / 1_000_000.0)
        n >= 1_000 -> String.format("%.1fk", n / 1_000.0)
        else -> n.toString()
    }

    private fun readLore(stack: ItemStack): List<String> =
        stack.get(DataComponents.LORE)?.lines?.map { it.string } ?: emptyList()
}
