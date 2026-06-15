package dev.drift.data.pricing

import dev.drift.config.ConfigManager
import dev.drift.data.api.BazaarApi
import dev.drift.data.api.LowestBinApi
import dev.drift.util.CoinFormat
import net.minecraft.nbt.CompoundTag

/**
 * Ranks item attributes by estimated Bazaar value (most expensive first).
 * Drives tiered comp matching (MUST / USUALLY / OPTIONAL) — not stored in trade DB.
 */
object AttributeImportanceRanker {
    enum class Tier { MUST, USUALLY, OPTIONAL }

    data class RankedAttribute(
        val key: String,
        val display: String,
        val estimatedValue: Double,
        val tier: Tier,
        val bazaarProductId: String? = null,
    )

    fun rank(
        extra: CompoundTag?,
        profile: AuctionCompMatcher.QueryProfile,
        internalId: String? = null,
    ): List<RankedAttribute> {
        BazaarApi.refreshIfStale()
        val minNotable = ConfigManager.config.lowball.notableEnchantMinCoins.toDouble()
        val raw = mutableListOf<RankedAttribute>()

        if (!internalId.isNullOrBlank()) {
            LowestBinApi.refreshIfStale()
            LowestBinApi.lowestBin(internalId)?.toDouble()?.takeIf { it > 0.0 }?.let { base ->
                raw += RankedAttribute(
                    key = "base_item",
                    display = "base item (community BIN)",
                    estimatedValue = base,
                    tier = Tier.OPTIONAL,
                )
            }
        }

        if (profile.stars > 0) {
            val starValue = estimateStarValue(profile.stars)
            raw += RankedAttribute(
                key = "stars:${profile.stars}",
                display = "${profile.stars}★",
                estimatedValue = starValue,
                tier = Tier.MUST,
            )
        }

        for ((enchKey, level) in profile.enchants) {
            val value = EnchantBookPricing.estimateBookValue(enchKey, level) ?: continue
            if (value < minNotable * 0.05) continue
            raw += RankedAttribute(
                key = "enchant:$enchKey:$level",
                display = "${EnchantBookPricing.formatEnchantName(enchKey)} $level",
                estimatedValue = value,
                tier = Tier.OPTIONAL,
                bazaarProductId = EnchantBookPricing.bookInternalId(enchKey, level),
            )
        }

        if (profile.recombobulated) {
            val recomb = AttributeBazaarValues.recombValue() ?: (minNotable * 0.5)
            raw += RankedAttribute(
                key = "recombobulated",
                display = "recombobulated",
                estimatedValue = recomb,
                tier = Tier.OPTIONAL,
                bazaarProductId = "RECOMBOBULATOR_3000",
            )
        }

        if (profile.hotPotatoCount > 0) {
            val hpbEach = AttributeBazaarValues.hotPotatoBookValue()
                ?: BazaarApi.instantBuy("HOT_POTATO_BOOK")
                ?: 60_000.0
            raw += RankedAttribute(
                key = "hpb:${profile.hotPotatoCount}",
                display = "${profile.hotPotatoCount} HPB",
                estimatedValue = hpbEach * profile.hotPotatoCount,
                tier = Tier.OPTIONAL,
                bazaarProductId = "HOT_POTATO_BOOK",
            )
        }

        if (!profile.reforge.isNullOrBlank()) {
            raw += RankedAttribute(
                key = "reforge:${profile.reforge}",
                display = "reforge ${profile.reforge}",
                estimatedValue = minNotable * 0.08,
                tier = Tier.OPTIONAL,
            )
        }

        val sorted = raw.sortedByDescending { it.estimatedValue }
        return assignTiers(sorted, minNotable)
    }

    fun toPromptLines(ranked: List<RankedAttribute>): List<String> =
        ranked.map { a ->
            val tag = when (a.tier) {
                Tier.MUST -> "must_match"
                Tier.USUALLY -> "usually_match"
                Tier.OPTIONAL -> "optional"
            }
            val bazaar = a.bazaarProductId?.let { " bazaar=$it" }.orEmpty()
            "$tag: ${a.display} (~${CoinFormat.formatPlain(a.estimatedValue)}$bazaar)"
        }

    private fun assignTiers(sorted: List<RankedAttribute>, minNotable: Double): List<RankedAttribute> {
        if (sorted.isEmpty()) return sorted
        val top = sorted.first().estimatedValue.coerceAtLeast(1.0)
        return sorted.map { attr ->
            val tier = when {
                attr.key.startsWith("stars:") -> Tier.MUST
                attr.key == "recombobulated" && attr.estimatedValue >= 500_000.0 -> Tier.MUST
                attr.key == "recombobulated" && attr.estimatedValue >= top * 0.35 -> Tier.MUST
                attr.estimatedValue >= minNotable && attr.estimatedValue >= top * 0.45 -> Tier.MUST
                attr.estimatedValue >= minNotable * 0.2 && attr.estimatedValue >= top * 0.12 -> Tier.USUALLY
                attr.key.startsWith("enchant:") && attr.estimatedValue >= minNotable -> Tier.USUALLY
                else -> Tier.OPTIONAL
            }
            attr.copy(tier = tier)
        }
    }

    /** Rough star premium for matching priority (not a live AH price). */
    private fun estimateStarValue(stars: Int): Double {
        val base = ConfigManager.config.lowball.notableEnchantMinCoins.toDouble()
        return base * when {
            stars >= 10 -> 8.0
            stars >= 8 -> 4.0
            stars >= 5 -> 2.0
            else -> 1.0 + stars * 0.15
        }
    }
}
