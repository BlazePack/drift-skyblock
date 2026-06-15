package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.util.CoinFormat

/** AH + sold context for negotiator (IGNs, attributes, price justification). */
data class MarketCompReference(
    val source: String,
    val price: Double,
    val sellerName: String?,
    val attributesSummary: String,
    val differencesFromTrade: String,
    val matchPercent: Int,
)

data class MarketEvidence(
    val tradeAttributesSummary: String,
    val communityLowestBin: Double?,
    val anchorSource: String,
    val topActiveBins: List<MarketCompReference>,
    val topSold: List<MarketCompReference>,
    val rankedAttributes: List<AttributeImportanceRanker.RankedAttribute> = emptyList(),
    val primaryComps: List<MarketCompReference> = emptyList(),
    /** Six tier-matched comps (3 BIN + 3 sold) sorted by price — negotiator step 1. */
    val sixCompsByPrice: List<MarketCompReference> = emptyList(),
    val outliersFilteredNote: String? = null,
) {
    fun lowestActiveBin(): MarketCompReference? = topActiveBins.minByOrNull { it.price }

    fun toPromptSection(): String {
        val sb = StringBuilder()
        sb.appendLine("=== market evidence (cite when they ask where your price came from) ===")
        sb.appendLine("trade_item_attributes: $tradeAttributesSummary")
        communityLowestBin?.let {
            sb.appendLine("community_lowest_bin: ${it.toLong()} (${CoinFormat.formatTradeEntry(it)})")
        }
        sb.appendLine("anchor_source: $anchorSource (anchor = cheapest of top-3 BIN + top-3 sold tiered comps)")
        if (sixCompsByPrice.isNotEmpty()) {
            sb.appendLine("six_lowest_comps (price, seller, attrs, diff from trade item):")
            sixCompsByPrice.forEachIndexed { i, c ->
                val who = c.sellerName ?: "unknown"
                val label = if (c.source == "active_bin") "BIN" else "sold"
                sb.appendLine(
                    "  comp_${i + 1}: ${CoinFormat.formatTradeEntry(c.price)} ($label) by $who | " +
                        "${c.matchPercent}% match | ${c.attributesSummary} | diff: ${c.differencesFromTrade}",
                )
            }
        }
        if (rankedAttributes.isNotEmpty()) {
            sb.appendLine("attribute_priority (bazaar $, must > usually > optional):")
            AttributeImportanceRanker.toPromptLines(rankedAttributes).forEach { sb.appendLine(it) }
            val sig = CompAttributeDiff.significantAttributes(rankedAttributes)
            if (sig.isNotEmpty()) {
                val pct = ConfigManager.config.lowball.compAttributeMinValueSharePercent
                sb.appendLine(
                    "match_percent_counts_only: ${sig.joinToString(", ") { it.display }} " +
                        "(each >= $pct% of estimated item value; minor attrs ignored)",
                )
            }
            val bazaarMods = AttributeBazaarValues.snapshotForPrompt()
            if (bazaarMods.isNotEmpty()) {
                sb.appendLine("bazaar_modifier_prices: ${bazaarMods.joinToString(", ")}")
            }
        }
        outliersFilteredNote?.let {
            sb.appendLine("outliers_removed: $it (do not use typo listings as price justification)")
        }
        if (primaryComps.isNotEmpty()) {
            sb.appendLine("primary_negotiation_comps (2 cheapest of six):")
            primaryComps.forEachIndexed { i, c ->
                sb.appendLine("  primary_${i + 1}: ${formatCompLine(c)}")
            }
        }
        if (topActiveBins.isEmpty()) {
            sb.appendLine("active_bin_similar: none at same stars")
        } else {
            topActiveBins.forEachIndexed { i, c ->
                val seller = c.sellerName ?: "unknown"
                sb.appendLine(
                    "active_bin_${i + 1}: ${CoinFormat.formatTradeEntry(c.price)} by $seller | " +
                        "${c.matchPercent}% match | attrs: ${c.attributesSummary} | diff: ${c.differencesFromTrade}",
                )
            }
        }
        if (topSold.isEmpty()) {
            sb.appendLine("sold_similar: none listed")
        } else {
            topSold.forEachIndexed { i, c ->
                val seller = c.sellerName ?: "unknown"
                sb.appendLine(
                    "sold_${i + 1}: ${CoinFormat.formatTradeEntry(c.price)} by $seller | " +
                        "${c.matchPercent}% match | attrs: ${c.attributesSummary} | diff: ${c.differencesFromTrade}",
                )
            }
        }
        sb.appendLine("justification_example: ${justificationLine()}")
        sb.appendLine(
            "If they ask why/where price: use real IGNs from active_bin_* and sold_* plus attributes. " +
                "e.g. \"on ah rn Player1 has it for 100m and Player2 sold one similar for 105m\"",
        )
        return sb.toString()
    }

    fun justificationLine(): String {
        val primary = primaryComps.firstOrNull()
        if (primary != null) {
            val who = primary.sellerName ?: "someone"
            val whence = if (primary.source == "active_bin") "has it up for" else "sold one similar for"
            return "on ah rn $who $whence ${CoinFormat.formatTradeEntry(primary.price)}"
        }
        val bin = lowestActiveBin()
        val sold = topSold.firstOrNull()
        val parts = mutableListOf<String>()
        bin?.let { b ->
            val who = b.sellerName ?: "someone"
            parts += "${who} has one up for ${CoinFormat.formatTradeEntry(b.price)} rn"
        }
        sold?.let { s ->
            val who = s.sellerName ?: "someone"
            parts += "${who} sold one similar for like ${CoinFormat.formatTradeEntry(s.price)}"
        }
        communityLowestBin?.let { lb ->
            if (bin == null) parts += "lowest bin on ah is around ${CoinFormat.formatTradeEntry(lb)}"
        }
        return when {
            parts.isEmpty() -> "similar stuff on ah has been around market value"
            parts.size == 1 -> "on ah rn ${parts[0]}"
            else -> "on ah rn ${parts[0]} and ${parts[1]}"
        }
    }

    companion object {
        fun mergeForBundle(items: List<SessionPricedItem>): MarketEvidence? {
            val parts = items.mapNotNull { it.marketEvidence }
            if (parts.isEmpty()) return null
            if (parts.size == 1) return parts.first()
            return MarketEvidence(
                tradeAttributesSummary = parts.joinToString(" || ") { it.tradeAttributesSummary },
                communityLowestBin = parts.mapNotNull { it.communityLowestBin }.minOrNull(),
                anchorSource = parts.first().anchorSource,
                topActiveBins = parts.flatMap { it.topActiveBins }.sortedBy { it.price }.take(3),
                topSold = parts.flatMap { it.topSold }.sortedBy { it.price }.take(3),
                rankedAttributes = parts.flatMap { it.rankedAttributes }.distinctBy { it.key },
                primaryComps = parts.flatMap { it.primaryComps }.sortedBy { it.price }.take(2),
                sixCompsByPrice = parts.flatMap { it.sixCompsByPrice }
                    .distinctBy { "${it.source}:${it.price}:${it.sellerName}" }
                    .sortedBy { it.price }
                    .take(6),
            )
        }

        fun fromTieredComps(
            tradeAttrs: Map<String, String>,
            details: TradeItemAttributes.ItemDetails,
            anchorSource: String,
            communityLowestBin: Double?,
            active: List<TieredCompMatcher.ScoredAuction>,
            sold: List<TieredCompMatcher.ScoredAuction>,
            ranked: List<AttributeImportanceRanker.RankedAttribute>,
            primaryComps: List<AnchorPriceService.AnchorMatch>,
            anchorMatch: AnchorPriceService.AnchorMatch?,
            sixCompsByPrice: List<AnchorPriceService.AnchorMatch> = emptyList(),
            outliersFilteredNote: String? = null,
        ): MarketEvidence {
            val tradeSummary = details.rows.joinToString(" · ") { "${it.label}: ${it.value}" }
                .ifBlank { details.displayName }
            val primaryRefs = primaryComps.map { anchorMatchToRef(it) }
            val sixRefs = sixCompsByPrice.map { anchorMatchToRef(it) }
            return MarketEvidence(
                tradeAttributesSummary = tradeSummary,
                communityLowestBin = communityLowestBin,
                anchorSource = anchorSource,
                topActiveBins = active.map { tieredToRef(it, "active_bin") },
                topSold = sold.map { tieredToRef(it, "sold") },
                rankedAttributes = ranked,
                primaryComps = primaryRefs,
                sixCompsByPrice = sixRefs.ifEmpty { (primaryRefs + active.map { tieredToRef(it, "active_bin") } +
                    sold.map { tieredToRef(it, "sold") }).distinctBy { "${it.source}:${it.price}" }.sortedBy { it.price }.take(6) },
                outliersFilteredNote = outliersFilteredNote,
            )
        }

        private fun formatCompLine(c: MarketCompReference): String {
            val who = c.sellerName ?: "unknown"
            val label = if (c.source == "active_bin") "BIN" else "sold"
            return "${CoinFormat.formatTradeEntry(c.price)} ($label) by $who — ${c.differencesFromTrade}"
        }

        private fun tieredToRef(s: TieredCompMatcher.ScoredAuction, source: String) = MarketCompReference(
            source = source,
            price = s.auction.price,
            sellerName = s.auction.sellerName,
            attributesSummary = AuctionCompMatcher.attributesSummary(s.auction),
            differencesFromTrade = s.differences,
            matchPercent = s.matchPercent,
        )

        private fun anchorMatchToRef(m: AnchorPriceService.AnchorMatch) = MarketCompReference(
            source = m.source,
            price = m.price,
            sellerName = m.sellerName,
            attributesSummary = m.itemName,
            differencesFromTrade = m.differences,
            matchPercent = m.attributeMatchPercent,
        )
    }
}
