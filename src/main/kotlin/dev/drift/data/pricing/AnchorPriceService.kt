package dev.drift.data.pricing

import dev.drift.compat.displayClientMessage
import dev.drift.config.ConfigManager
import dev.drift.core.ModConstants
import dev.drift.data.api.CoflSkyApi
import dev.drift.data.api.LowestBinApi
import dev.drift.features.trading.LowballTradePanelState
import dev.drift.util.CoinFormat
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import org.slf4j.LoggerFactory
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tiered attribute matching → top 3 active BIN + top 3 sold → anchor = cheapest of six.
 */
object AnchorPriceService {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-anchor")

    private const val COMP_EACH_SIDE = 3

    /** Anchor can't exceed soldMedian × this when the sold pool is deep (anti-manipulation). */
    private const val SOLD_MEDIAN_CAP_MULTIPLIER = 1.25
    private const val SOLD_MEDIAN_CAP_MIN_SAMPLES = 8

    /** Raise anchor when it's below book value × this — comps clearly priced a clean item. */
    private const val ENCHANT_FLOOR_TRIGGER = 0.9

    /** Books apply into items slightly under raw book price. */
    private const val ENCHANT_VALUE_FACTOR = 0.9

    /** Only big-ticket books count toward the floor; cheap enchants are already in comps. */
    private const val ENCHANT_FLOOR_MIN_BOOK_VALUE = 10_000_000.0

    /** Enchants worth at least this much become Cofl search filters. */
    private const val FILTER_ENCHANT_MIN_BOOK_VALUE = 1_000_000.0

    /** A filter tier is accepted once it returns this many combined comps. */
    private const val MIN_FILTERED_COMPS = 3

    /** Min sold volume before Cofl's filtered median is trusted for caps/anchors. */
    private const val SUMMARY_MEDIAN_MIN_VOLUME = 3.0

    enum class State { IDLE, LOADING, READY, FAILED }

    data class AnchorMatch(
        val priceRank: Int,
        val price: Double,
        val attributeMatchPercent: Int,
        val soldAtMs: Long?,
        val timeToSellMs: Long?,
        val itemName: String,
        val sellerName: String?,
        val differences: String,
        val similarityScore: Double,
        val source: String,
    )

    data class Result(
        val tradeItemName: String,
        val internalId: String,
        val tradeAttributes: Map<String, String>,
        val matches: List<AnchorMatch>,
        val top3ByPrice: List<AnchorMatch>,
        val primaryComps: List<AnchorMatch>,
        val anchorPrice: Double,
        val anchorPriceRank: Int,
        val anchorMatch: AnchorMatch?,
        val anchorSource: String,
        val queryStars: Int,
        val activeBinPoolSize: Int,
        val starMatchedSoldSize: Int,
        val soldPoolSize: Int,
        val windowDays: Int,
        val marketEvidence: MarketEvidence,
        val rankedAttributes: List<AttributeImportanceRanker.RankedAttribute>,
    ) {
        fun anchorSellTimeLabel(): String = formatSellTime(anchorMatch?.timeToSellMs, anchorMatch?.soldAtMs)
    }

    @Volatile
    private var latest: Result? = null

    @Volatile
    private var state: State = State.IDLE

    @Volatile
    private var loadingKey: String? = null

    @Volatile
    private var latestDebug: List<String> = emptyList()

    private val seq = AtomicInteger(0)
    private val loadingKeys = Collections.synchronizedSet(mutableSetOf<String>())

    fun state(): State = state

    fun latest(): Result? = latest

    fun latestDebugLines(): List<String> = latestDebug

    fun request(
        stack: ItemStack,
        details: TradeItemAttributes.ItemDetails,
        onResult: ((Result) -> Unit)? = null,
        onFailed: ((String) -> Unit)? = null,
    ) {
        if (stack.isEmpty) return
        val key = stackKey(stack, details)
        if (!loadingKeys.add(key)) return
        loadingKey = key
        state = State.LOADING
        latest = null
        LowballTradePanelState.setPricingLoading(details.displayName)

        val jobId = seq.incrementAndGet()
        Thread({
            runJob(key, stack, details, onResult, onFailed)
        }, "drift-anchor-$jobId").apply {
            isDaemon = true
            start()
        }
    }

    private fun runJob(
        key: String,
        stack: ItemStack,
        details: TradeItemAttributes.ItemDetails,
        onResult: ((Result) -> Unit)?,
        onFailed: ((String) -> Unit)?,
    ) {
        val debug = mutableListOf<String>()
        try {
            debug += "ITEM_READ_OK name=${details.displayName}"
            val internalId = details.internalId
            if (internalId.isNullOrBlank()) {
                fail(key, "No SkyBlock item id on stack", debug, onFailed)
                return
            }

            val extra = SkyBlockNbtReader.extraAttributes(stack)
            val analyzed = ItemAnalyzer.analyze(stack)
            val tradeAttrs = details.rows.associate { it.label.lowercase() to it.value }
            val queryProfile = AuctionCompMatcher.buildQueryProfile(extra, analyzed, tradeAttrs)
            val ranked = TieredCompMatcher.buildRankedAttributes(extra, queryProfile, tradeAttrs, internalId)
            debug += "QUERY_STARS=${queryProfile.stars} ranked_attrs=${ranked.size}"

            LowestBinApi.refreshIfStale()
            val communityBin = LowestBinApi.lowestBin(internalId)?.toDouble()
            debug += "COMMUNITY_LBIN=${communityBin?.toLong() ?: "none"}"

            // Valuable enchants (e.g. Ultimate Chimera 3 ≈ 160-200M on Bazaar) must be priced even
            // when comps are empty — a base-item lbin anchor would lowball by 10-20x.
            dev.drift.data.api.BazaarApi.refreshIfStale()
            val pricedEnchants = EnchantBookPricing.notableEnchants(
                extra,
                minValue = FILTER_ENCHANT_MIN_BOOK_VALUE,
            )
            val notableEnchants = pricedEnchants.filter { it.value >= ENCHANT_FLOOR_MIN_BOOK_VALUE }
            val notableEnchantValue = notableEnchants.sumOf { it.value }
            if (notableEnchantValue > 0) {
                debug += "NOTABLE_ENCHANTS=${EnchantBookPricing.formatNotableLine(notableEnchants)}"
            }

            // === Cofl server-side attribute search ===
            // Filters (kills, dye, reforge, recomb, stars, enchants) are applied BY COFL,
            // so every comp actually matches the item. Tiers relax until comps are found.
            val supportedFilters = CoflSkyApi.supportedFilters(internalId)
            val petLevel = if (details.category == TradeItemCategory.PET) {
                tradeAttrs["level"]?.toIntOrNull()
            } else {
                null
            }
            val itemAttrs = CoflAttributeFilters.extract(
                extra,
                stars = queryProfile.stars,
                enchants = pricedEnchants.map {
                    CoflAttributeFilters.NotableEnchant(it.key, it.level, it.value)
                },
                petLevel = petLevel,
            )
            val tiers = CoflAttributeFilters.buildTiers(itemAttrs, supportedFilters)
            debug += "FILTERS_SUPPORTED=${supportedFilters.size} tiers=${tiers.size}"

            var tierUsed = tiers.last()
            var activeFiltered: List<CoflSkyApi.CoflAuction> = emptyList()
            var soldFiltered: List<CoflSkyApi.CoflAuction> = emptyList()
            var soldSummary: CoflSkyApi.PriceSummary? = null
            for (tier in tiers) {
                if (tier.filters.isEmpty()) break
                val act = CoflSkyApi.activeBinFiltered(internalId, tier.filters)
                val sold = CoflSkyApi.recentSoldFiltered(internalId, tier.filters)
                val sum = CoflSkyApi.priceSummary(internalId, tier.filters)
                debug += "TIER ${CoflAttributeFilters.describe(tier)} → bin=${act.size} sold=${sold.size} vol=${sum?.volume ?: 0.0}"
                val enough = act.size + sold.size >= MIN_FILTERED_COMPS ||
                    (sum != null && sum.volume >= 2.0 && act.size + sold.size >= 1)
                if (enough) {
                    tierUsed = tier
                    activeFiltered = act
                    soldFiltered = sold
                    soldSummary = sum
                    break
                }
            }
            val usingFiltered = tierUsed.filters.isNotEmpty() &&
                (activeFiltered.isNotEmpty() || soldFiltered.isNotEmpty())
            if (usingFiltered) {
                debug += "USING_FILTERED ${CoflAttributeFilters.describe(tierUsed)}"
            }

            val windowDays = ConfigManager.config.lowball.historicalWindowDays.coerceIn(1, 30)
            val (activeStarRaw, soldStarRaw) = if (usingFiltered) {
                activeFiltered to soldFiltered
            } else {
                // No attribute-matched market — legacy tag pools with client-side matching.
                val activePool = CoflSkyApi.activeBinListings(internalId, 40)
                val a = AuctionCompMatcher.filterByStars(activePool, queryProfile.stars)
                    .let { TieredCompMatcher.filterByMustAttributes(it, queryProfile, ranked) }
                val soldPool = CoflSkyApi.soldWithinDays(internalId, windowDays)
                val s = AuctionCompMatcher.filterByStars(soldPool, queryProfile.stars)
                    .let { TieredCompMatcher.filterByMustAttributes(it, queryProfile, ranked) }
                a to s
            }

            val filtered = CompPriceOutlierFilter.filterPools(
                activeStarRaw,
                soldStarRaw,
                communityBin,
            )
            val activeStar = filtered.active
            val soldStar = filtered.sold
            if (filtered.removedPrices.isNotEmpty()) {
                debug += "OUTLIERS_REMOVED count=${filtered.removedPrices.size} ref=${filtered.referencePrice?.toLong()}"
            }
            val outliersNote = CompPriceOutlierFilter.formatRemovedLine(filtered.removedPrices)

            val topActive = resolveCompSellers(
                if (usingFiltered) {
                    filteredScored(activeStar, tierUsed)
                } else {
                    TieredCompMatcher.pickTopComps(
                        activeStar, extra, queryProfile, tradeAttrs, ranked, COMP_EACH_SIDE,
                    )
                },
            )
            debug += "ACTIVE_BIN_COUNT=${activeStarRaw.size} star=${activeStar.size} top=${topActive.size}"

            val topSold = resolveCompSellers(
                if (usingFiltered) {
                    filteredScored(soldStar, tierUsed)
                } else {
                    TieredCompMatcher.pickTopComps(
                        soldStar, extra, queryProfile, tradeAttrs, ranked, COMP_EACH_SIDE,
                    )
                },
            )
            debug += "SOLD_COUNT=${soldStarRaw.size} star=${soldStar.size} top=${topSold.size}"
            logSellerResolution(topActive + topSold, debug)

            val allSix = mutableListOf<AnchorMatch>()
            topActive.forEach { allSix += scoredToMatch(it, "active_bin") }
            topSold.forEach { allSix += scoredToMatch(it, "sold") }

            val byPrice = filterAnchorOutliers(allSix, communityBin)
                .sortedBy { it.price }
                .mapIndexed { i, m -> m.copy(priceRank = i + 1) }

            // When comps are attribute-filtered, the CLEAN community lbin must not drag the
            // anchor down (an Ancient/recomb/150k-kills piece is worth far more than a clean one).
            val lowestBinFloor = if (usingFiltered) {
                activeStar.minOfOrNull { it.price }?.takeIf { it > 0 }
            } else {
                listOfNotNull(
                    communityBin?.takeIf { it > 0 },
                    activeStar.minOfOrNull { it.price }?.takeIf { it > 0 },
                ).minOrNull()
            }

            // Deep sold market = ground truth. Manipulated/inflated active BINs (e.g. 95M lbin on a
            // 2M item) must never pull the anchor above what the item actually sells for.
            // Cofl's filtered sold summary covers a longer window than the recent rows.
            val summaryMedian = soldSummary?.takeIf { it.volume >= SUMMARY_MEDIAN_MIN_VOLUME }?.median
            val soldMedian = summaryMedian ?: CompPriceOutlierFilter.medianOf(soldStar.map { it.price })
            val soldSamples = if (summaryMedian != null) {
                (soldSummary?.volume ?: 0.0).toInt()
            } else {
                soldStar.size
            }
            val soldMedianCap = soldMedian
                ?.takeIf { summaryMedian != null || soldSamples >= SOLD_MEDIAN_CAP_MIN_SAMPLES }
                ?.let { it * SOLD_MEDIAN_CAP_MULTIPLIER }
            if (soldMedianCap != null) {
                debug += "SOLD_MEDIAN=${soldMedian.toLong()} cap=${soldMedianCap.toLong()} n=$soldSamples src=${if (summaryMedian != null) "summary" else "rows"}"
            }

            val (anchorSource, anchorMatch, anchorPrice) = when {
                byPrice.isNotEmpty() -> {
                    val compAnchor = byPrice.first()
                    if (soldMedianCap != null && compAnchor.price > soldMedianCap) {
                        val capped = AnchorMatch(
                            priceRank = 1,
                            price = soldMedianCap,
                            attributeMatchPercent = compAnchor.attributeMatchPercent,
                            soldAtMs = null,
                            timeToSellMs = null,
                            itemName = details.displayName,
                            sellerName = null,
                            differences = "capped to recent sold median (comp was ${CoinFormat.formatPlain(compAnchor.price)})",
                            similarityScore = compAnchor.similarityScore,
                            source = "sold_median_cap",
                        )
                        debug += "ANCHOR_CAPPED_BY_SOLD_MEDIAN comp=${compAnchor.price.toLong()} cap=${soldMedianCap.toLong()}"
                        Triple("sold_median_cap", capped, CoinFormat.roundTradePrice(soldMedianCap))
                    } else if (lowestBinFloor != null && lowestBinFloor < compAnchor.price) {
                        val source = if (communityBin != null &&
                            kotlin.math.abs(communityBin - lowestBinFloor) < 0.5
                        ) {
                            "community_lbin"
                        } else {
                            "active_bin_floor"
                        }
                        val synthetic = AnchorMatch(
                            priceRank = 1,
                            price = lowestBinFloor,
                            attributeMatchPercent = compAnchor.attributeMatchPercent,
                            soldAtMs = null,
                            timeToSellMs = null,
                            itemName = details.displayName,
                            sellerName = null,
                            differences = "capped to live lowest BIN (comp was ${CoinFormat.formatPlain(compAnchor.price)})",
                            similarityScore = compAnchor.similarityScore,
                            source = source,
                        )
                        debug += "ANCHOR_CAPPED_BY_LBIN comp=${compAnchor.price.toLong()} floor=${lowestBinFloor.toLong()}"
                        Triple(source, synthetic, CoinFormat.roundTradePrice(lowestBinFloor))
                    } else {
                        Triple(compAnchor.source, compAnchor, CoinFormat.roundTradePrice(compAnchor.price))
                    }
                }
                soldSummary != null -> {
                    // No usable comp rows but Cofl has filtered sold stats — use the median.
                    val median = CoinFormat.roundTradePrice(soldSummary!!.median)
                    val synthetic = AnchorMatch(
                        priceRank = 1,
                        price = median,
                        attributeMatchPercent = 100,
                        soldAtMs = null,
                        timeToSellMs = null,
                        itemName = details.displayName,
                        sellerName = null,
                        differences = "Cofl filtered sold median (${CoflAttributeFilters.describe(tierUsed)})",
                        similarityScore = 1.0,
                        source = "filtered_median",
                    )
                    debug += "ANCHOR_FROM_FILTERED_MEDIAN ${median.toLong()} vol=${soldSummary!!.volume}"
                    Triple("filtered_median", synthetic, median)
                }
                lowestBinFloor != null && !hasValueAttributes(itemAttrs) -> {
                    val synthetic = AnchorMatch(
                        priceRank = 1,
                        price = lowestBinFloor,
                        attributeMatchPercent = 100,
                        soldAtMs = null,
                        timeToSellMs = null,
                        itemName = details.displayName,
                        sellerName = null,
                        differences = "community lowest BIN",
                        similarityScore = 1.0,
                        source = "community_lbin",
                    )
                    Triple("community_lbin", synthetic, CoinFormat.roundTradePrice(lowestBinFloor))
                }
                lowestBinFloor != null && notableEnchantValue > 0 -> {
                    // Value is in enchants — clean lbin + book floor (applied below) handles it.
                    val synthetic = AnchorMatch(
                        priceRank = 1,
                        price = lowestBinFloor,
                        attributeMatchPercent = 100,
                        soldAtMs = null,
                        timeToSellMs = null,
                        itemName = details.displayName,
                        sellerName = null,
                        differences = "community lowest BIN (pre enchant floor)",
                        similarityScore = 1.0,
                        source = "community_lbin",
                    )
                    Triple("community_lbin", synthetic, CoinFormat.roundTradePrice(lowestBinFloor))
                }
                lowestBinFloor != null -> {
                    // Dye/kills/stars with no matching market anywhere — a clean-item price
                    // would badly lowball. Refuse instead of guessing.
                    val starLabel = if (queryProfile.stars > 0) "${queryProfile.stars}★" else "0★"
                    fail(
                        key,
                        "No attribute-matched comps for value item at $starLabel",
                        debug,
                        onFailed,
                    )
                    return
                }
                else -> {
                    val starLabel = if (queryProfile.stars > 0) "${queryProfile.stars}★" else "0★"
                    fail(
                        key,
                        "No tiered BIN/sold comps at $starLabel (bin=${topActive.size} sold=${topSold.size})",
                        debug,
                        onFailed,
                    )
                    return
                }
            }

            // Enchant floor: if the anchor is below even the BOOK value of the item's notable
            // enchants, the comps/lbin clearly priced a clean item — raise to base + book value.
            var finalSource = anchorSource
            var finalMatch = anchorMatch
            var finalPrice = anchorPrice
            if (notableEnchantValue > 0 && finalPrice < notableEnchantValue * ENCHANT_FLOOR_TRIGGER) {
                val basePrice = listOfNotNull(communityBin?.takeIf { it > 0 }, finalPrice).min()
                val floor = CoinFormat.roundTradePrice(basePrice + notableEnchantValue * ENCHANT_VALUE_FACTOR)
                finalMatch = AnchorMatch(
                    priceRank = 1,
                    price = floor,
                    attributeMatchPercent = 100,
                    soldAtMs = null,
                    timeToSellMs = null,
                    itemName = details.displayName,
                    sellerName = null,
                    differences = "base ${CoinFormat.formatPlain(basePrice)} + books: " +
                        EnchantBookPricing.formatNotableLine(notableEnchants),
                    similarityScore = 1.0,
                    source = "enchant_floor",
                )
                finalSource = "enchant_floor"
                finalPrice = floor
                debug += "ANCHOR_RAISED_BY_ENCHANTS base=${basePrice.toLong()} books=${notableEnchantValue.toLong()} floor=${floor.toLong()}"
            }

            val primaryComps = byPrice.take(2)
            val top3ByPrice = byPrice.take(COMP_EACH_SIDE)
            val anchorPriceRank = 1

            val evidence = MarketEvidence.fromTieredComps(
                tradeAttrs = tradeAttrs,
                details = details,
                anchorSource = finalSource,
                communityLowestBin = communityBin,
                active = topActive,
                sold = topSold,
                ranked = ranked,
                primaryComps = primaryComps,
                anchorMatch = finalMatch,
                sixCompsByPrice = byPrice,
                outliersFilteredNote = outliersNote,
            )
            debug += "ANCHOR_SOURCE=$finalSource price=${finalPrice.toLong()} six=${byPrice.size}"

            val result = Result(
                tradeItemName = details.displayName,
                internalId = internalId,
                tradeAttributes = tradeAttrs,
                matches = byPrice,
                top3ByPrice = top3ByPrice,
                primaryComps = primaryComps,
                anchorPrice = finalPrice,
                anchorPriceRank = anchorPriceRank,
                anchorMatch = finalMatch,
                anchorSource = finalSource,
                queryStars = queryProfile.stars,
                activeBinPoolSize = activeStar.size,
                starMatchedSoldSize = soldStar.size,
                soldPoolSize = soldStarRaw.size,
                windowDays = windowDays,
                marketEvidence = evidence,
                rankedAttributes = ranked,
            )
            latest = result
            latestDebug = debug.toList()
            state = State.READY
            loadingKeys.remove(key)
            if (loadingKey == key) loadingKey = null

            val mc = Minecraft.getInstance()
            mc.execute {
                LowballTradePanelState.applyAnchorResult(result)
                onResult?.invoke(result)
                for (line in buildChatLines(result)) {
                    mc.player?.displayClientMessage(Component.literal(line), false)
                }
            }
        } catch (e: Exception) {
            log.warn("Anchor pricing failed", e)
            debug += "ERROR ${e.message ?: "unknown"}"
            fail(key, e.message ?: "Anchor pricing failed", debug, onFailed)
        }
    }

    /** Dye / kill-count value can't be read off a clean lowest BIN. */
    private fun hasValueAttributes(attrs: CoflAttributeFilters.ItemAttributes): Boolean =
        attrs.dyeItem != null || attrs.kills.any { it.value >= 5_000L }

    /** Server-side filtered comps are exact matches — no client re-scoring needed. */
    private fun filteredScored(
        pool: List<CoflSkyApi.CoflAuction>,
        tier: CoflAttributeFilters.Tier,
    ): List<TieredCompMatcher.ScoredAuction> =
        pool.sortedBy { it.price }.take(COMP_EACH_SIDE).map {
            TieredCompMatcher.ScoredAuction(
                auction = it,
                tierScore = 1.0,
                matchPercent = 100,
                differences = "matched ${tier.label} filters",
                mustMisses = 0,
            )
        }

    private fun scoredToMatch(s: TieredCompMatcher.ScoredAuction, source: String) = AnchorMatch(
        priceRank = 0,
        price = s.auction.price,
        attributeMatchPercent = s.matchPercent,
        soldAtMs = s.auction.soldAtMs,
        timeToSellMs = s.auction.timeToSellMs,
        itemName = s.auction.itemName,
        sellerName = s.auction.sellerName,
        differences = s.differences,
        similarityScore = s.tierScore,
        source = source,
    )

    private fun fail(key: String, reason: String, debug: List<String>, onFailed: ((String) -> Unit)?) {
        latestDebug = debug.toList()
        state = State.FAILED
        loadingKeys.remove(key)
        if (loadingKey == key) loadingKey = null
        val mc = Minecraft.getInstance()
        mc.execute {
            LowballTradePanelState.setPricingFailed(reason)
            mc.player?.displayClientMessage(
                Component.literal("§cDrift anchor §7— §f$reason"),
                false,
            )
            onFailed?.invoke(reason)
        }
    }

    fun buildChatLines(result: Result): List<String> {
        val starLabel = if (result.queryStars > 0) "${result.queryStars}★" else "0★"
        val anchorLabel = when (result.anchorMatch?.source) {
            "active_bin" -> "lowest of 6 comps (BIN)"
            "sold" -> "lowest of 6 comps (sold)"
            "community_lbin" -> "community lowest BIN"
            else -> "anchor"
        }
        val lines = mutableListOf<String>()
        lines += "§9Drift §7anchor §f($anchorLabel at $starLabel)§7: §6${CoinFormat.formatPlain(result.anchorPrice)} " +
            "§8| §7${result.activeBinPoolSize} BIN / ${result.starMatchedSoldSize} sold"

        val rankLine = result.rankedAttributes.take(5).joinToString(" · ") { a ->
            val t = when (a.tier) {
                AttributeImportanceRanker.Tier.MUST -> "!"
                AttributeImportanceRanker.Tier.USUALLY -> "~"
                AttributeImportanceRanker.Tier.OPTIONAL -> ""
            }
            "$t${a.display}"
        }
        if (rankLine.isNotBlank()) {
            lines += "§8Priority: $rankLine"
        }

        lines += "§7Trade: §f${result.tradeItemName}"
        val tradeSummary = result.tradeAttributes.entries
            .filter { it.key in summaryKeys }
            .joinToString(" · ") { "${it.key}: ${it.value}" }
            .take(140)
        if (tradeSummary.isNotBlank()) {
            lines += "§8$tradeSummary"
        }
        result.marketEvidence.outliersFilteredNote?.let { lines += it }
        return lines
    }

    private fun resolveCompSellers(
        comps: List<TieredCompMatcher.ScoredAuction>,
    ): List<TieredCompMatcher.ScoredAuction> {
        if (comps.isEmpty()) return comps
        val resolved = CoflSkyApi.resolveSellerNamesBatch(comps.map { it.auction })
        return comps.mapIndexed { index, scored ->
            val auction = resolved[index]
            if (auction === scored.auction) scored else scored.copy(auction = auction)
        }
    }

    private fun logSellerResolution(
        comps: List<TieredCompMatcher.ScoredAuction>,
        debug: MutableList<String>,
    ) {
        val missing = comps.count { it.auction.sellerName.isNullOrBlank() }
        if (missing > 0) {
            debug += "SELLER_NAMES unresolved=$missing/${comps.size}"
        }
    }

    private val summaryKeys = setOf(
        "reforge", "stars", "enchantments", "recombobulated", "hot potato books",
    )

    fun formatSellTime(timeToSellMs: Long?, soldAtMs: Long?): String {
        timeToSellMs?.let {
            val hours = it / 3_600_000.0
            return when {
                hours < 1.0 -> "${(it / 60_000).coerceAtLeast(1)}m on AH"
                hours < 48.0 -> String.format("%.1fh on AH", hours)
                else -> String.format("%.1fd on AH", hours / 24.0)
            }
        }
        soldAtMs?.let {
            val agoHours = (System.currentTimeMillis() - it) / 3_600_000.0
            return when {
                agoHours < 24.0 -> String.format("%.0fh ago", agoHours.coerceAtLeast(1.0))
                else -> String.format("%.1fd ago", agoHours / 24.0)
            }
        }
        return "unknown"
    }

    /** Second pass: drop typo comps that slipped through tier pick (anchor = lowest valid of six). */
    private fun filterAnchorOutliers(matches: List<AnchorMatch>, communityBin: Double?): List<AnchorMatch> {
        if (matches.size < ConfigManager.config.lowball.compOutlierMinSamples) return matches
        val prices = matches.map { it.price }
        val med = prices.sorted().let { sorted ->
            val mid = sorted.size / 2
            if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid]
        }
        val ref = listOfNotNull(med.takeIf { it > 0 }, communityBin?.takeIf { it > 0 }).maxOrNull() ?: return matches
        val floor = ref * ConfigManager.config.lowball.compOutlierMinMedianRatio.coerceIn(0.02, 0.5)
        val kept = matches.filter { it.price >= floor }
        return kept.ifEmpty { matches }
    }

    private fun stackKey(stack: ItemStack, details: TradeItemAttributes.ItemDetails): String =
        "${details.internalId}|${stack.count}|${details.attributesJson().hashCode()}"
}
