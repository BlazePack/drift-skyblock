package dev.drift.data.api

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.drift.core.ModConstants
import dev.drift.util.HttpFetch
import org.slf4j.LoggerFactory
import java.time.Instant

/**
 * Coflnet Sky API — AH listings and sold history.
 * Docs: https://sky.coflnet.com/wiki/api
 */
object CoflSkyApi {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-cofl")
    private const val BASE = "https://sky.coflnet.com/api"

    private const val CACHE_MS = 90_000L
    private const val MIN_REQUEST_GAP_MS = 400L

    @Volatile
    private var lastRequestMs = 0L

    private data class CacheEntry<T>(val data: T, val atMs: Long)

    private val activeBinCache = mutableMapOf<String, CacheEntry<List<CoflAuction>>>()
    private val soldCache = mutableMapOf<String, CacheEntry<List<CoflAuction>>>()
    private val soldWindowCache = mutableMapOf<String, CacheEntry<List<CoflAuction>>>()

    data class CoflAuction(
        val uuid: String,
        val tag: String,
        val itemName: String,
        val price: Double,
        val isBin: Boolean,
        val reforge: String?,
        val tier: String?,
        val enchantments: List<Pair<String, Int>>,
        val hotPotatoCount: Int,
        val upgradeLevel: Int,
        val rarityUpgrades: Int,
        val uid: String?,
        /** Cofl `auctioneerId` (profile UUID) when name not inline. */
        val auctioneerId: String? = null,
        /** Minecraft IGN of seller (resolved from [auctioneerId] when needed). */
        val sellerName: String? = null,
        /** When the auction ended / sold (epoch ms), if API provides `end`. */
        val soldAtMs: Long? = null,
        /** Listing start time (epoch ms), if API provides `start`. */
        val startedAtMs: Long? = null,
    ) {
        /** Time on AH before sale; null if start time missing. */
        val timeToSellMs: Long?
            get() {
                val end = soldAtMs ?: return null
                val start = startedAtMs ?: return null
                val d = end - start
                return if (d > 0) d else null
            }
    }

    /** Sold price stats from Cofl for a tag + attribute filters. */
    data class PriceSummary(
        val min: Double,
        val median: Double,
        val mean: Double,
        val mode: Double,
        val volume: Double,
        val max: Double,
    )

    private val filterOptionsCache = mutableMapOf<String, CacheEntry<Set<String>>>()
    private val filteredCache = mutableMapOf<String, CacheEntry<List<CoflAuction>>>()
    private val priceSummaryCache = mutableMapOf<String, CacheEntry<PriceSummary?>>()
    private const val FILTER_OPTIONS_CACHE_MS = 600_000L

    /** Filter names Cofl supports for [itemTag] (e.g. Reforge, EmanKills, ultimate_wisdom). */
    fun supportedFilters(itemTag: String): Set<String> {
        val tag = itemTag.uppercase()
        val now = System.currentTimeMillis()
        filterOptionsCache[tag]?.let { if (now - it.atMs < FILTER_OPTIONS_CACHE_MS) return it.data }
        throttle()
        val body = HttpFetch.get("$BASE/filter/options?itemTag=${encodeTag(tag)}", timeoutSeconds = 45)
        val names = parseFilterNames(body)
        if (names.isNotEmpty()) filterOptionsCache[tag] = CacheEntry(names, now)
        return names
    }

    private fun parseFilterNames(body: String?): Set<String> {
        if (body.isNullOrBlank()) return emptySet()
        return try {
            JsonParser.parseString(body).asJsonArray.mapNotNull { el ->
                el.asJsonObject.get("name")?.asString?.takeIf { it.isNotBlank() }
            }.toSet()
        } catch (e: Exception) {
            log.warn("Failed to parse Cofl filter options", e)
            emptySet()
        }
    }

    /** Active BIN listings matching attribute [filters], lowest price first (Cofl order). */
    fun activeBinFiltered(itemTag: String, filters: Map<String, String>): List<CoflAuction> {
        val tag = itemTag.uppercase()
        val key = "bin:$tag:${filterKey(filters)}"
        val now = System.currentTimeMillis()
        filteredCache[key]?.let { if (now - it.atMs < CACHE_MS) return it.data }
        throttle()
        val url = "$BASE/auctions/tag/${encodeTag(tag)}/active/bin${queryString(filters)}"
        val list = parseAuctionArray(HttpFetch.get(url, timeoutSeconds = 45))
        filteredCache[key] = CacheEntry(list, now)
        return list
    }

    /** Recently sold matching attribute [filters] (price/end/seller only — already filtered server-side). */
    fun recentSoldFiltered(itemTag: String, filters: Map<String, String>): List<CoflAuction> {
        val tag = itemTag.uppercase()
        val key = "sold:$tag:${filterKey(filters)}"
        val now = System.currentTimeMillis()
        filteredCache[key]?.let { if (now - it.atMs < CACHE_MS) return it.data }
        throttle()
        val url = "$BASE/auctions/tag/${encodeTag(tag)}/recent/overview${queryString(filters)}"
        val list = parseRecentOverview(tag, HttpFetch.get(url, timeoutSeconds = 45))
        filteredCache[key] = CacheEntry(list, now)
        return list
    }

    /** Sold min/median/mean/volume for tag + filters (Cofl aggregates a longer window). */
    fun priceSummary(itemTag: String, filters: Map<String, String>): PriceSummary? {
        val tag = itemTag.uppercase()
        val key = "$tag:${filterKey(filters)}"
        val now = System.currentTimeMillis()
        priceSummaryCache[key]?.let { if (now - it.atMs < CACHE_MS) return it.data }
        throttle()
        val url = "$BASE/item/price/${encodeTag(tag)}${queryString(filters)}"
        val summary = parsePriceSummary(HttpFetch.get(url, timeoutSeconds = 45))
        priceSummaryCache[key] = CacheEntry(summary, now)
        return summary
    }

    private fun parsePriceSummary(body: String?): PriceSummary? {
        if (body.isNullOrBlank()) return null
        return try {
            val o = JsonParser.parseString(body).asJsonObject
            val summary = PriceSummary(
                min = o.get("min")?.asDouble ?: 0.0,
                median = o.get("median")?.asDouble ?: 0.0,
                mean = o.get("mean")?.asDouble ?: 0.0,
                mode = o.get("mode")?.asDouble ?: 0.0,
                volume = o.get("volume")?.asDouble ?: 0.0,
                max = o.get("max")?.asDouble ?: 0.0,
            )
            summary.takeIf { it.median > 0 && it.volume > 0 }
        } catch (e: Exception) {
            log.warn("Failed to parse Cofl price summary", e)
            null
        }
    }

    /** `recent/overview` rows: {seller, price, end, uuid, playerName}. */
    private fun parseRecentOverview(tag: String, body: String?): List<CoflAuction> {
        if (body.isNullOrBlank()) return emptyList()
        return try {
            JsonParser.parseString(body).asJsonArray.mapNotNull { el ->
                val o = el.asJsonObject
                val price = o.get("price")?.asDouble ?: return@mapNotNull null
                if (price <= 0) return@mapNotNull null
                CoflAuction(
                    uuid = o.get("uuid")?.asString ?: "",
                    tag = tag,
                    itemName = tag.lowercase().replace('_', ' '),
                    price = price,
                    isBin = true,
                    reforge = null,
                    tier = null,
                    enchantments = emptyList(),
                    hotPotatoCount = 0,
                    upgradeLevel = 0,
                    rarityUpgrades = 0,
                    uid = null,
                    auctioneerId = o.get("seller")?.asString,
                    sellerName = o.get("playerName")?.asString?.takeIf { it.isNotBlank() },
                    soldAtMs = parseIsoMs(o.get("end")?.asString),
                )
            }
        } catch (e: Exception) {
            log.warn("Failed to parse Cofl recent overview", e)
            emptyList()
        }
    }

    private fun queryString(filters: Map<String, String>): String {
        if (filters.isEmpty()) return ""
        return "?" + filters.entries.joinToString("&") { (k, v) ->
            "${encodeTag(k)}=${encodeTag(v)}"
        }
    }

    private fun filterKey(filters: Map<String, String>): String =
        filters.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }

    fun activeBinListings(itemTag: String, limit: Int = 40): List<CoflAuction> {
        val tag = itemTag.uppercase()
        val now = System.currentTimeMillis()
        activeBinCache[tag]?.let { if (now - it.atMs < CACHE_MS) return it.data }
        throttle()
        val url = "$BASE/auctions/tag/${encodeTag(tag)}/active/bin"
        val list = parseAuctionArray(HttpFetch.get(url, timeoutSeconds = 45))
            .take(limit.coerceIn(1, 80))
        activeBinCache[tag] = CacheEntry(list, now)
        return list
    }

    fun recentlySold(itemTag: String, limit: Int = 40): List<CoflAuction> =
        soldPage(itemTag, page = 0, pageSize = limit.coerceIn(1, 80))

    fun soldPage(itemTag: String, page: Int, pageSize: Int = 100): List<CoflAuction> {
        val tag = itemTag.uppercase()
        val size = pageSize.coerceIn(1, 1000)
        throttle()
        val url = "$BASE/auctions/tag/${encodeTag(tag)}/sold?page=${page.coerceAtLeast(0)}&pageSize=$size"
        return parseAuctionArray(HttpFetch.get(url, timeoutSeconds = 45))
    }

    /**
     * Paginated sold history for [itemTag], filtered to [windowDays].
     * Cofl free tier returns roughly the last week per tag; older days need Premium archive.
     */
    fun soldWithinDays(itemTag: String, windowDays: Int, maxPages: Int = 3): List<CoflAuction> {
        val tag = itemTag.uppercase()
        val days = windowDays.coerceIn(1, 30)
        val cacheKey = "$tag:$days"
        val now = System.currentTimeMillis()
        soldWindowCache[cacheKey]?.let { if (now - it.atMs < CACHE_MS) return it.data }

        val cutoff = now - days * 86_400_000L
        val seen = mutableSetOf<String>()
        val acc = mutableListOf<CoflAuction>()

        for (page in 0 until maxPages.coerceIn(1, 12)) {
            val batch = soldPage(tag, page, pageSize = 100)
            if (batch.isEmpty()) break

            var addedOnPage = 0
            for (auction in batch) {
                val soldAt = auction.soldAtMs
                if (soldAt != null && soldAt < cutoff) continue
                if (auction.uuid.isNotBlank() && !seen.add(auction.uuid)) continue
                acc += auction
                addedOnPage++
            }

            if (batch.size < 100) break
            val oldestOnPage = batch.mapNotNull { it.soldAtMs }.minOrNull()
            if (oldestOnPage != null && oldestOnPage < cutoff && addedOnPage == 0) break
            // If soldAt is absent for most rows, Cofl still returns recent-ish sold data on early pages.
            // In that case, stop after first non-empty page to avoid pulling very deep with weak time bounds.
            if (oldestOnPage == null && page >= 1) break
        }

        // Fallback path: some tags return data on plain /sold but empty with pagination params.
        if (acc.isEmpty()) {
            val fallback = parseAuctionArray(
                HttpFetch.get("$BASE/auctions/tag/${encodeTag(tag)}/sold", timeoutSeconds = 45),
            ).take(120)
            for (auction in fallback) {
                val soldAt = auction.soldAtMs
                if (soldAt != null && soldAt < cutoff) continue
                if (auction.uuid.isNotBlank() && !seen.add(auction.uuid)) continue
                acc += auction
            }
        }

        soldWindowCache[cacheKey] = CacheEntry(acc, now)
        soldCache[tag] = CacheEntry(acc.take(80), now)
        return acc
    }

    fun invalidate(tag: String) {
        val key = tag.uppercase()
        activeBinCache.remove(key)
        soldCache.remove(key)
        soldWindowCache.keys.removeIf { it.startsWith("$key:") }
        filteredCache.keys.removeIf { it.contains(":$key:") }
        priceSummaryCache.keys.removeIf { it.startsWith("$key:") }
    }

    fun cacheStatus(): String {
        val active = activeBinCache.size
        val sold = soldCache.size
        return "Cofl AH cache: $active tags (active), $sold (sold)"
    }

    private fun throttle() {
        synchronized(this) {
            val now = System.currentTimeMillis()
            val wait = MIN_REQUEST_GAP_MS - (now - lastRequestMs)
            if (wait > 0) Thread.sleep(wait)
            lastRequestMs = System.currentTimeMillis()
        }
    }

    private fun encodeTag(tag: String): String =
        java.net.URLEncoder.encode(tag, Charsets.UTF_8)

    private fun parseAuctionArray(body: String?): List<CoflAuction> {
        if (body.isNullOrBlank()) return emptyList()
        return try {
            val root = JsonParser.parseString(body)
            val array = when {
                root.isJsonArray -> root.asJsonArray
                root.isJsonObject && root.asJsonObject.has("auctions") ->
                    root.asJsonObject.getAsJsonArray("auctions")
                else -> JsonArray()
            }
            buildList {
                for (el in array) {
                    parseAuction(el.asJsonObject)?.let { add(it) }
                }
            }
        } catch (e: Exception) {
            log.warn("Failed to parse Cofl auction response", e)
            emptyList()
        }
    }

    private fun parseAuction(obj: JsonObject): CoflAuction? {
        val tag = obj.get("tag")?.asString ?: return null
        val name = obj.get("itemName")?.asString ?: tag
        val bin = obj.get("bin")?.asBoolean == true
        val price = when {
            obj.has("highestBidAmount") && obj.get("highestBidAmount").asDouble > 0.0 ->
                obj.get("highestBidAmount").asDouble
            obj.has("startingBid") -> obj.get("startingBid").asDouble
            else -> 0.0
        }
        if (price <= 0.0) return null

        val enchants = mutableListOf<Pair<String, Int>>()
        obj.getAsJsonArray("enchantments")?.forEach { el ->
            val e = el.asJsonObject
            val type = e.get("type")?.asString ?: return@forEach
            val level = e.get("level")?.asInt ?: 1
            enchants += type.lowercase() to level
        }

        val flat = obj.getAsJsonObject("flatNbt")
            ?: obj.getAsJsonObject("flattenedNbt")
        val nbt = obj.getAsJsonObject("nbtData")?.getAsJsonObject("data")

        fun nbtInt(key: String): Int {
            flat?.get(key)?.let {
                return when {
                    it.isJsonPrimitive && it.asJsonPrimitive.isNumber -> it.asInt
                    it.isJsonPrimitive -> it.asString.toIntOrNull() ?: 0
                    else -> 0
                }
            }
            return nbt?.get(key)?.asInt ?: 0
        }

        val hpc = nbtInt("hpc").takeIf { it > 0 }
            ?: nbtInt("hot_potato_count")
        val upgrade = nbtInt("upgrade_level").takeIf { it > 0 }
            ?: nbtInt("dungeon_item_level")
        val recomb = nbtInt("rarity_upgrades")

        return CoflAuction(
            uuid = obj.get("uuid")?.asString ?: "",
            tag = tag.uppercase(),
            itemName = name,
            price = price,
            isBin = bin,
            reforge = obj.get("reforge")?.asString?.takeIf { it.isNotBlank() && !it.equals("none", true) },
            tier = obj.get("tier")?.asString,
            enchantments = enchants,
            hotPotatoCount = hpc,
            upgradeLevel = upgrade,
            rarityUpgrades = recomb,
            uid = flat?.get("uid")?.asString ?: nbt?.get("uid")?.asString,
            auctioneerId = parseAuctioneerId(obj),
            sellerName = parseInlineSellerName(obj),
            soldAtMs = parseIsoMs(obj.get("end")?.asString),
            startedAtMs = parseIsoMs(obj.get("start")?.asString),
        )
    }

    private fun parseAuctioneerId(obj: JsonObject): String? =
        obj.get("auctioneerId")?.asString?.takeIf { it.isNotBlank() }
            ?: obj.get("profileId")?.asString?.takeIf { it.isNotBlank() && it.replace("-", "").length >= 32 }
            ?: obj.get("auctioneer")?.asString?.takeIf { it.isNotBlank() && it.replace("-", "").length >= 32 }

    /** Legacy/plain-text seller fields (rare on list endpoints). */
    private fun parseInlineSellerName(obj: JsonObject): String? {
        obj.get("sellerName")?.asString?.takeIf { it.isNotBlank() }?.let { return it }
        obj.get("seller")?.asString?.takeIf { it.isNotBlank() && it.length < 32 }?.let { return it }
        obj.getAsJsonObject("seller")?.get("name")?.asString?.takeIf { it.isNotBlank() }?.let { return it }
        obj.getAsJsonObject("auctioneer")?.get("name")?.asString?.takeIf { it.isNotBlank() }?.let { return it }
        val auctioneer = obj.get("auctioneer")?.asString
        if (!auctioneer.isNullOrBlank() && auctioneer.length < 32) return auctioneer
        return null
    }

    /** Batch-resolve seller IGNs for display comps only (avoids hundreds of per-listing lookups). */
    fun resolveSellerNamesBatch(auctions: List<CoflAuction>): List<CoflAuction> {
        if (auctions.isEmpty()) return auctions
        val ids = auctions.mapNotNull { auction ->
            if (!auction.sellerName.isNullOrBlank()) null else auction.auctioneerId
        }.distinct()
        if (ids.isEmpty()) return auctions
        val names = CoflPlayerNames.resolveBatch(ids)
        return auctions.map { auction ->
            if (!auction.sellerName.isNullOrBlank()) return@map auction
            val id = auction.auctioneerId ?: return@map auction
            val key = id.trim().lowercase().replace("-", "")
            names[key]?.let { auction.copy(sellerName = it) } ?: auction
        }
    }

    /** Resolve seller IGN when Cofl only sends [CoflAuction.auctioneerId]. */
    fun ensureSellerName(auction: CoflAuction): CoflAuction {
        if (!auction.sellerName.isNullOrBlank()) return auction
        val id = auction.auctioneerId ?: return auction
        val ign = CoflPlayerNames.resolve(id) ?: return auction
        return auction.copy(sellerName = ign)
    }

    private fun parseIsoMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return try {
            Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }
}
